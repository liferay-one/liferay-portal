/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.LicenseVersion;
import com.liferay.one.constants.ProductVersion;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Project;
import com.liferay.one.util.CommerceProductUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.kernel.util.Validator;

import java.nio.charset.StandardCharsets;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * @author Amos Fong
 */
@Component
public class DXPManifestService {

	public Entitlement getDXPEntitlement(
		List<Entitlement> entitlements, String type) {

		Entitlement dxpEntitlement = null;

		for (Entitlement entitlement : entitlements) {
			if (!EnvironmentQuotaService.isDXPEntitlementType(
					entitlement, type) ||
				((dxpEntitlement != null) &&
				 !_isPreferredEntitlement(entitlement, dxpEntitlement))) {

				continue;
			}

			dxpEntitlement = entitlement;
		}

		return dxpEntitlement;
	}

	public JSONObject getManifestJSONObject(
			String activationMode, String dxpVersion, Environment environment,
			String installationId, JSONObject logJSONObject)
		throws Exception {

		List<Entitlement> entitlements = _getEntitlements(environment);

		Entitlement dxpEntitlement = getDXPEntitlement(
			entitlements, environment.getType());

		if (dxpEntitlement == null) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Environment ", environment.getExternalReferenceCode(),
						" does not have a ", environment.getType(),
						" DXP entitlement"));
			}

			return null;
		}

		Instant nowInstant = Instant.now();

		Date expirationDate = _toDate(
			dxpEntitlement.getEffectiveEndDateInstant(),
			nowInstant.plusMillis(Time.YEAR));

		if (environment.isDeveloper()) {
			long duration = _DEVELOPER_ONLINE_LICENSE_DURATION;

			if (Objects.equals(
					activationMode,
					EnvironmentConstants.ACTIVATION_MODE_OFFLINE)) {

				duration = _DEVELOPER_OFFLINE_LICENSE_DURATION;
			}

			Date maxExpirationDate = Date.from(nowInstant.plusMillis(duration));

			if (expirationDate.after(maxExpirationDate)) {
				expirationDate = maxExpirationDate;
			}
		}

		Date startDate = _toDate(
			dxpEntitlement.getStartDateInstant(), nowInstant);

		String projectName = _getProjectName(environment);

		List<App> apps = _getApps(entitlements);

		JSONArray appsJSONArray = _getAppsJSONArray(
			apps, ProductVersion.extractQuarterlyPatchRelease(dxpVersion));

		Map<String, Entitlement> appEntitlements = new HashMap<>();

		for (App app : apps) {
			appEntitlements.put(app._productId, app._entitlement);
		}

		List<Map<String, String>> appsProperties = new ArrayList<>();

		for (int i = 0; i < appsJSONArray.length(); i++) {
			JSONObject appJSONObject = appsJSONArray.getJSONObject(i);

			String productId = appJSONObject.getString("productId");

			appsProperties.add(
				_getAppProperties(
					expirationDate,
					_getLicenseStatus(
						appEntitlements.get(productId), environment),
					false, productId, appJSONObject.getString("productName"),
					startDate));
		}

		int licenseRank = _getLicenseRank(dxpEntitlement);

		List<Entitlement> dxpLicenseEntitlements = ListUtil.filter(
			entitlements,
			entitlement -> _getLicenseRank(entitlement) == licenseRank);

		int maxClusterNodes = EnvironmentQuotaService.getDXPMaxClusterNodes(
			dxpLicenseEntitlements, environment.getType());

		int maxHttpSessions = 0;

		if (environment.isDeveloper()) {
			maxHttpSessions =
				LicenseKeyGenerationConstants.DEVELOPER_MAX_HTTP_SESSIONS;
		}

		String licenseStatus = _getLicenseStatus(dxpEntitlement, environment);

		String licenseXML = _generateLicenseXML(
			projectName, appsProperties, environment.getType(), expirationDate,
			installationId, licenseStatus, maxClusterNodes, maxHttpSessions,
			false, ProductVersion.extractQuarterlyRelease(dxpVersion),
			_getSizing(dxpLicenseEntitlements, environment.getType()),
			startDate);

		logJSONObject.put("licenseStatus", licenseStatus);

		Base64.Encoder encoder = Base64.getEncoder();

		return new JSONObject(
		).put(
			"apps", appsJSONArray
		).put(
			"licenseXML",
			encoder.encodeToString(licenseXML.getBytes(StandardCharsets.UTF_8))
		).put(
			"maxClusterNodes", maxClusterNodes
		);
	}

	public boolean hasApp(Environment environment, Product product)
		throws Exception {

		for (App app : _getApps(_getEntitlements(environment))) {
			Product appProduct = app._product;

			if (Objects.equals(
					appProduct.getExternalReferenceCode(),
					product.getExternalReferenceCode())) {

				return true;
			}
		}

		return false;
	}

	private boolean _endsAfter(
		Entitlement entitlement1, Entitlement entitlement2) {

		Instant effectiveEndDateInstant2 =
			entitlement2.getEffectiveEndDateInstant();

		if (effectiveEndDateInstant2 == null) {
			return false;
		}

		Instant effectiveEndDateInstant1 =
			entitlement1.getEffectiveEndDateInstant();

		if (effectiveEndDateInstant1 == null) {
			return true;
		}

		return effectiveEndDateInstant1.isAfter(effectiveEndDateInstant2);
	}

	private Product _fetchProduct(Entitlement entitlement) throws Exception {
		Long productId = _commerceSkuService.fetchProductId(
			entitlement.getSkuExternalReferenceCode());

		if (productId == null) {
			return null;
		}

		return _commerceProductService.fetchProduct(productId);
	}

	private String _generateLicenseXML(
			String accountName, List<Map<String, String>> appsProperties,
			String environmentType, Date expirationDate, String installationId,
			String licenseStatus, int maxClusterNodes, int maxHttpSessions,
			boolean perpetual, String productVersion, String sizing,
			Date startDate)
		throws Exception {

		return _licenseKeyExporter.toXMLVersion7(
			HashMapBuilder.put(
				"accountEntryName", accountName
			).put(
				"description", "DXP Self-Hosted"
			).put(
				"expirationDate", String.valueOf(expirationDate.getTime())
			).put(
				"installationId", installationId
			).put(
				"instanceSize", sizing
			).put(
				"maxClusterNodes", String.valueOf(maxClusterNodes)
			).put(
				"maxHttpSessions", String.valueOf(maxHttpSessions)
			).put(
				"perpetual", String.valueOf(perpetual)
			).put(
				"productEntryName", _productNames.get(environmentType)
			).put(
				"productVersion", productVersion
			).put(
				"startDate", String.valueOf(startDate.getTime())
			).put(
				"status", licenseStatus
			).put(
				"version",
				String.valueOf(LicenseVersion.getInstallationLicenseVersion())
			).build(),
			appsProperties);
	}

	private Map<String, String> _getAppProperties(
		Date expirationDate, String licenseStatus, boolean perpetual,
		String productId, String productName, Date startDate) {

		return HashMapBuilder.put(
			"expirationDate", String.valueOf(expirationDate.getTime())
		).put(
			"perpetual", String.valueOf(perpetual)
		).put(
			"productEntryName", productName
		).put(
			"productId", productId
		).put(
			"startDate", String.valueOf(startDate.getTime())
		).put(
			"status", licenseStatus
		).build();
	}

	private List<App> _getApps(List<Entitlement> entitlements)
		throws Exception {

		Map<String, App> apps = new LinkedHashMap<>();

		for (Entitlement entitlement : entitlements) {
			if (LicenseKeyGenerateFormService.isLeadingLicenseKeyFamily(
					entitlement.getLicenseKeyFamily())) {

				continue;
			}

			Product product = _fetchProduct(entitlement);

			if (product == null) {
				continue;
			}

			String productId = LicenseKeyGenerateFormService.getProductId(
				entitlement, product);

			if (Objects.equals(productId, LicenseConstants.PRODUCT_ID_PORTAL)) {
				continue;
			}

			App app = apps.get(product.getExternalReferenceCode());

			if ((app != null) &&
				!_isPreferredEntitlement(entitlement, app._entitlement)) {

				continue;
			}

			apps.put(
				product.getExternalReferenceCode(),
				new App(entitlement, product, productId));
		}

		return new ArrayList<>(apps.values());
	}

	private JSONArray _getAppsJSONArray(
			List<App> apps, String dxpPatchProductVersion)
		throws Exception {

		JSONArray jsonArray = new JSONArray();

		for (App app : apps) {
			Product product = app._product;

			ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
				_commerceProductVirtualSettingsService.
					fetchProductVirtualSettingsFileEntry(
						product.getProductId(), dxpPatchProductVersion);

			if (productVirtualSettingsFileEntry == null) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"No package of product ",
							product.getExternalReferenceCode(),
							" is available for DXP ", dxpPatchProductVersion));
				}

				continue;
			}

			jsonArray.put(
				new JSONObject(
				).put(
					"downloadURL",
					ServletUriComponentsBuilder.fromCurrentContextPath(
					).path(
						"/dxp/products/{externalReferenceCode}/virtual-entry" +
							"/{virtualEntryId}/download"
					).buildAndExpand(
						product.getExternalReferenceCode(),
						productVirtualSettingsFileEntry.getId()
					).toUriString()
				).put(
					"productExternalReferenceCode",
					product.getExternalReferenceCode()
				).put(
					"productId", app._productId
				).put(
					"productName", CommerceProductUtil.getName(product)
				).put(
					"sha256Checksum",
					_commerceProductVirtualSettingsService.getSHA256Checksum(
						productVirtualSettingsFileEntry)
				).put(
					"version", productVirtualSettingsFileEntry.getVersion()
				).put(
					"virtualEntryId", productVirtualSettingsFileEntry.getId()
				));
		}

		return jsonArray;
	}

	private List<Entitlement> _getEntitlements(Environment environment)
		throws Exception {

		if (Validator.isNull(environment.getProjectExternalReferenceCode())) {
			return Collections.emptyList();
		}

		return _entitlementService.getProjectEntitlements(
			environment.getProjectExternalReferenceCode());
	}

	private int _getLicenseRank(Entitlement entitlement) {
		if (!Objects.equals(
				entitlement.getTerminationStatus(),
				EntitlementConstants.TERMINATION_STATUS_ACTIVE)) {

			return 2;
		}

		if (!entitlement.isInTerm()) {
			return 1;
		}

		return 0;
	}

	private String _getLicenseStatus(
		Entitlement entitlement, Environment environment) {

		if (environment.isDeactivated()) {
			return EnvironmentConstants.LICENSE_STATUS_DEACTIVATED;
		}

		if (entitlement.isTerminated()) {
			return EnvironmentConstants.LICENSE_STATUS_TERMINATED;
		}

		if (!Objects.equals(
				entitlement.getTerminationStatus(),
				EntitlementConstants.TERMINATION_STATUS_ACTIVE)) {

			return EnvironmentConstants.LICENSE_STATUS_SUSPENDED;
		}

		return EnvironmentConstants.LICENSE_STATUS_ACTIVE;
	}

	private String _getProjectName(Environment environment) throws Exception {
		if (Validator.isNull(environment.getProjectExternalReferenceCode())) {
			return StringPool.BLANK;
		}

		Project project = _projectService.fetchProject(
			environment.getProjectExternalReferenceCode());

		if (project == null) {
			return StringPool.BLANK;
		}

		return project.getName();
	}

	private String _getSizing(
		List<Entitlement> entitlements, String environmentType) {

		int instanceSize = 0;

		for (Entitlement entitlement : entitlements) {
			if (!EnvironmentQuotaService.isDXPEntitlementType(
					entitlement, environmentType)) {

				continue;
			}

			instanceSize = Math.max(
				instanceSize,
				LicenseKeyGenerateFormService.getInstanceSize(entitlement));
		}

		return "Sizing " + instanceSize;
	}

	private boolean _isPreferredEntitlement(
		Entitlement entitlement1, Entitlement entitlement2) {

		int licenseRank1 = _getLicenseRank(entitlement1);
		int licenseRank2 = _getLicenseRank(entitlement2);

		if (licenseRank1 != licenseRank2) {
			if (licenseRank1 < licenseRank2) {
				return true;
			}

			return false;
		}

		return _endsAfter(entitlement1, entitlement2);
	}

	private Date _toDate(Instant instant, Instant defaultInstant) {
		if (instant == null) {
			instant = defaultInstant;
		}

		return Date.from(instant.truncatedTo(ChronoUnit.SECONDS));
	}

	private static final long _DEVELOPER_OFFLINE_LICENSE_DURATION =
		30 * Time.DAY;

	private static final long _DEVELOPER_ONLINE_LICENSE_DURATION = 7 * Time.DAY;

	private static final Log _log = LogFactory.getLog(DXPManifestService.class);

	private static final Map<String, String> _productNames = Map.of(
		EnvironmentConstants.TYPE_BACKUP, "DXP Backup",
		EnvironmentConstants.TYPE_DEVELOPER, "DXP Development",
		EnvironmentConstants.TYPE_NONPRODUCTION, "DXP Non-Production",
		EnvironmentConstants.TYPE_PRODUCTION, "DXP Production");

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private LicenseKeyExporter _licenseKeyExporter;

	@Autowired
	private ProjectService _projectService;

	private static class App {

		public App(Entitlement entitlement, Product product, String productId) {
			_entitlement = entitlement;
			_product = product;
			_productId = productId;
		}

		private final Entitlement _entitlement;
		private final Product _product;
		private final String _productId;

	}

}