/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.license.LicenseEntry;
import com.liferay.one.license.LicenseEntryService;
import com.liferay.one.license.LicenseKeyType;
import com.liferay.one.license.LicenseKeyTypeService;
import com.liferay.one.model.ActivationKey;
import com.liferay.one.model.ActivationKeyScope;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.one.model.LicenseKey;
import com.liferay.one.model.ProductVersion;
import com.liferay.one.model.Project;
import com.liferay.one.util.CommerceProductUtil;
import com.liferay.one.util.comparator.VersionComparator;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.Validator;

import java.time.Instant;
import java.time.Year;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Pedro Oliveira
 */
@Component
public class LicenseKeyGenerateFormService {

	public static int getInstanceSize(Entitlement entitlement) {
		Matcher matcher = _instanceSizePattern.matcher(entitlement.getName());

		if (!matcher.find()) {
			return _INSTANCE_SIZE_DEFAULT;
		}

		return GetterUtil.getInteger(matcher.group(1), _INSTANCE_SIZE_DEFAULT);
	}

	public static int getLicenseKeyDurationDays(Entitlement entitlement) {
		if (entitlement.getLicenseKeyDurationDays() > 0) {
			return entitlement.getLicenseKeyDurationDays();
		}

		EntitlementDefinition entitlementDefinition =
			entitlement.getEntitlementDefinition();

		if (entitlementDefinition == null) {
			return 0;
		}

		return entitlementDefinition.getLicenseKeyDurationDays();
	}

	/**
	 * Returns when a key generated against the subscription entitlement
	 * expires, following the rules of the legacy provisioning system. An
	 * account that does not allow permanent licenses gets keys that end with
	 * the subscription. An account that allows them gets a permanent key for a
	 * license entry of the production type, which covers the production,
	 * nonproduction, and backup keys, and a key that ends 180 days after the
	 * subscription for every other type. Cloud Native keys always end with the
	 * subscription, since the legacy system never issued them.
	 */
	public static Instant getLicenseKeyExpirationInstant(
		boolean allowPermanentLicenses, Entitlement entitlement,
		String licenseEntryType) {

		if (!allowPermanentLicenses || entitlement.isTemporary() ||
			Objects.equals(
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_CLOUD_NATIVE,
				getLicenseKeyFamily(entitlement))) {

			return entitlement.getEffectiveEndDateInstant();
		}

		if (Objects.equals(
				LicenseConstants.TYPE_PRODUCTION, licenseEntryType)) {

			Instant startDateInstant = entitlement.getStartDateInstant();

			if (startDateInstant == null) {
				startDateInstant = Instant.now();
			}

			return startDateInstant.plus(
				LicenseKeyGenerationConstants.
					PERMANENT_LICENSE_KEY_DURATION_DAYS,
				ChronoUnit.DAYS);
		}

		Instant endDateInstant = entitlement.getEndDateInstant();

		if (endDateInstant == null) {
			return null;
		}

		return endDateInstant.plus(
			LicenseKeyGenerationConstants.TERMED_LICENSE_KEY_EXTENSION_DAYS,
			ChronoUnit.DAYS);
	}

	public static String getLicenseKeyFamily(Entitlement entitlement) {
		return entitlement.getLicenseKeyFamily();
	}

	public static String getLicenseKeyType(Entitlement entitlement) {
		return entitlement.getLicenseKeyType();
	}

	public static String getMinimumVersion(Product product) {
		return CommerceProductUtil.getSpecificationValue(
			product, ProductSpecificationConstants.KEY_MINIMUM_DXP_VERSION);
	}

	public static String getProductId(
		Entitlement entitlement, Product product) {

		if (isLeadingLicenseKeyFamily(getLicenseKeyFamily(entitlement))) {
			return LicenseConstants.PRODUCT_ID_PORTAL;
		}

		String appEntryUuid = CommerceProductUtil.getSpecificationValue(
			product, ProductSpecificationConstants.KEY_APP_ENTRY_UUID);

		if (Validator.isNull(appEntryUuid)) {
			return LicenseConstants.PRODUCT_ID_PORTAL;
		}

		return appEntryUuid;
	}

	public static String getProductName(
		Entitlement entitlement, Product product) {

		String productName =
			LicenseKeyGenerationConstants.leadingLicenseKeyFamilyProductNames.
				get(getLicenseKeyFamily(entitlement));

		if (productName != null) {
			return productName;
		}

		return CommerceProductUtil.getName(product);
	}

	public static int getTotalCount(Entitlement entitlement) {
		Double maxQuantity = entitlement.getMaxQuantity();

		if (maxQuantity == null) {
			return 0;
		}

		return maxQuantity.intValue();
	}

	public static boolean isComplimentaryLicenseKeyFamily(
		String licenseKeyFamily) {

		if (Objects.equals(
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP,
				licenseKeyFamily) ||
			Objects.equals(
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_PORTAL,
				licenseKeyFamily)) {

			return true;
		}

		return false;
	}

	public static boolean isLeadingLicenseKeyFamily(String licenseKeyFamily) {
		if (licenseKeyFamily == null) {
			return false;
		}

		return LicenseKeyGenerationConstants.
			leadingLicenseKeyFamilyProductNames.containsKey(licenseKeyFamily);
	}

	public static boolean isMinimumVersion(
		String minimumVersion, String version) {

		if (Validator.isNull(minimumVersion)) {
			return true;
		}

		if (Validator.isNull(version)) {
			return false;
		}

		VersionComparator versionComparator = new VersionComparator();

		int comparison = versionComparator.compare(
			toComparableVersion(version), minimumVersion);

		if (comparison < 0) {
			return false;
		}

		return true;
	}

	public static String toComparableVersion(String productVersion) {
		if (Validator.isNull(productVersion)) {
			return StringPool.BLANK;
		}

		for (String part : productVersion.split(StringPool.SPACE)) {
			if (part.isEmpty()) {
				continue;
			}

			char c = part.charAt(0);

			if ((c >= CharPool.NUMBER_0) && (c <= CharPool.NUMBER_9)) {
				return part;
			}
		}

		return productVersion;
	}

	public static String toISO8601(Instant instant) {
		if (instant == null) {
			return null;
		}

		return instant.toString();
	}

	public LicenseEntry fetchLicenseEntry(
		String keyTypeKey, String licenseKeyFamily, String version,
		boolean virtualCluster) {

		if (Validator.isNull(keyTypeKey)) {
			return null;
		}

		LicenseKeyType licenseKeyType = LicenseKeyType.fetchLicenseKeyType(
			toLicenseEntryKeyType(keyTypeKey));

		for (LicenseEntry licenseEntry :
				_getLicenseEntries(licenseKeyFamily, version)) {

			if (licenseKeyType == null) {
				if (!virtualCluster &&
					Objects.equals(keyTypeKey, licenseEntry.getName())) {

					return licenseEntry;
				}
			}
			else if (licenseKeyType.matches(licenseEntry, virtualCluster)) {
				return licenseEntry;
			}
		}

		return null;
	}

	public Product fetchProduct(Entitlement entitlement) throws Exception {
		String skuExternalReferenceCode =
			entitlement.getSkuExternalReferenceCode();

		return _fetchProduct(
			entitlement, _commerceSkuService.fetchSku(skuExternalReferenceCode),
			skuExternalReferenceCode);
	}

	/**
	 * Returns the generate form of the account with only its free key
	 * entitlements, for a user who can generate free keys on the account and
	 * no other keys.
	 */
	public JSONObject getFreeGenerateForm(
			Account account, String renewedActivationKeyExternalReferenceCode)
		throws Exception {

		return _getGenerateFormJSONObject(
			false, ActivationKeyScope.of(account), true, true,
			renewedActivationKeyExternalReferenceCode, false);
	}

	public JSONObject getFreeSummary(Account account) throws Exception {
		return _toSummaryJSONObject(
			false, getFreeGenerateForm(account, null), true);
	}

	public JSONObject getGenerateForm(
			boolean admin, Account account, boolean provisionable)
		throws Exception {

		return getGenerateForm(admin, account, provisionable, null);
	}

	public JSONObject getGenerateForm(
			boolean admin, Account account, boolean provisionable,
			String renewedActivationKeyExternalReferenceCode)
		throws Exception {

		return _getGenerateFormJSONObject(
			admin, ActivationKeyScope.of(account), false, provisionable,
			renewedActivationKeyExternalReferenceCode, admin);
	}

	public JSONObject getGenerateForm(
			boolean admin, Project project, boolean provisionable,
			String renewedActivationKeyExternalReferenceCode)
		throws Exception {

		return getGenerateForm(
			admin, project, provisionable,
			renewedActivationKeyExternalReferenceCode, admin);
	}

	/**
	 * Offers the virtual cluster variant of a key type only when
	 * virtualClusterAllowed is true. An admin or a Provisioning Worker can
	 * generate a virtual cluster key. Other users cannot.
	 */
	public JSONObject getGenerateForm(
			boolean admin, Project project, boolean provisionable,
			String renewedActivationKeyExternalReferenceCode,
			boolean virtualClusterAllowed)
		throws Exception {

		return _getGenerateFormJSONObject(
			admin, ActivationKeyScope.of(project), false, provisionable,
			renewedActivationKeyExternalReferenceCode, virtualClusterAllowed);
	}

	/**
	 * Returns the used and the total license key count of each active
	 * entitlement of the account that no project holds, with the rules the
	 * generate form enforces.
	 */
	public JSONObject getLicenseKeyCounts(Account account) throws Exception {
		return _getLicenseKeyCountsJSONObject(ActivationKeyScope.of(account));
	}

	public JSONObject getLicenseKeyCounts(Project project) throws Exception {
		return _getLicenseKeyCountsJSONObject(ActivationKeyScope.of(project));
	}

	/**
	 * Returns only what the activation key list reads off the generate form:
	 * whether anything is left to generate, and the Cloud Native subscription
	 * dates each environment row is stamped with. The list has no use for the
	 * products, bundle products, versions and license entry types the form
	 * also carries.
	 */
	public JSONObject getSummary(
			boolean admin, Account account, boolean provisionable)
		throws Exception {

		return _toSummaryJSONObject(
			admin, getGenerateForm(admin, account, true), provisionable);
	}

	public JSONObject getSummary(
			boolean admin, Project project, boolean provisionable)
		throws Exception {

		return _toSummaryJSONObject(
			admin, getGenerateForm(admin, project, true, null), provisionable);
	}

	public boolean grantsLicense(Entitlement entitlement) {
		return entitlement.isGeneratesActivationKey();
	}

	public boolean isAllowComplimentary(String projectExternalReferenceCode)
		throws Exception {

		Project project = _projectService.getProject(
			projectExternalReferenceCode);

		return project.isAllowComplimentary();
	}

	public boolean isAllowPermanentLicenses(String projectExternalReferenceCode)
		throws Exception {

		Project project = _projectService.getProject(
			projectExternalReferenceCode);

		return project.isAllowPermanentLicenses();
	}

	public boolean isLicensedForVersion(
			String licenseKeyFamily, String minimumVersion, String version)
		throws Exception {

		if (!isMinimumVersion(minimumVersion, version)) {
			return false;
		}

		JSONArray licensedVersionsJSONArray = _getLicensedVersionsJSONArray(
			licenseKeyFamily, _getProductVersions());

		if (licensedVersionsJSONArray.isEmpty()) {
			return true;
		}

		List<Object> licensedVersions = licensedVersionsJSONArray.toList();

		return licensedVersions.contains(version);
	}

	public String toLicenseEntryKeyType(String keyTypeKey) {
		if (Objects.equals(
				LicenseKeyGenerationConstants.KEY_TYPE_COMPLIMENTARY,
				keyTypeKey)) {

			return LicenseKeyGenerationConstants.KEY_TYPE_PRODUCTION;
		}

		return keyTypeKey;
	}

	private LicenseEntry _fetchLicenseEntry(
		String licenseKeyFamily, LicenseKeyType licenseKeyType,
		List<ProductVersion> productVersions, boolean virtualCluster) {

		licenseKeyType = LicenseKeyType.fetchLicenseKeyType(
			toLicenseEntryKeyType(licenseKeyType.getKey()));

		if (licenseKeyType == null) {
			return null;
		}

		for (ProductVersion productVersion : productVersions) {
			for (LicenseEntry licenseEntry :
					_getLicenseEntries(
						licenseKeyFamily,
						productVersion.getProductGroupVersion())) {

				if (licenseKeyType.matches(licenseEntry, virtualCluster)) {
					return licenseEntry;
				}
			}
		}

		return null;
	}

	private Product _fetchProduct(
			Entitlement entitlement, Sku sku, String skuExternalReferenceCode)
		throws Exception {

		Long productId = (sku == null) ? null : sku.getProductId();

		if (productId == null) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to find a SKU with external reference code ",
						skuExternalReferenceCode, " for entitlement ",
						entitlement.getEntitlementId()));
			}

			return null;
		}

		return _commerceProductService.fetchProduct(productId);
	}

	private JSONArray _getCloudNativeKeyTypesJSONArray(
		JSONObject generateFormJSONObject) {

		JSONArray jsonArray = new JSONArray();

		JSONArray productsJSONArray = generateFormJSONObject.getJSONArray(
			"products");

		for (int i = 0; i < productsJSONArray.length(); i++) {
			JSONObject productJSONObject = productsJSONArray.getJSONObject(i);

			if (!Objects.equals(
					LicenseKeyGenerationConstants.
						LICENSE_KEY_FAMILY_CLOUD_NATIVE,
					productJSONObject.optString("licenseKeyFamily"))) {

				continue;
			}

			JSONArray keyTypesJSONArray = productJSONObject.getJSONArray(
				"keyTypes");

			for (int j = 0; j < keyTypesJSONArray.length(); j++) {
				JSONObject keyTypeJSONObject = keyTypesJSONArray.getJSONObject(
					j);

				JSONArray subscriptionsJSONArray =
					keyTypeJSONObject.getJSONArray("subscriptions");

				if (subscriptionsJSONArray.length() == 0) {
					continue;
				}

				JSONObject subscriptionJSONObject =
					subscriptionsJSONArray.getJSONObject(0);

				jsonArray.put(
					new JSONObject(
					).put(
						"endDate", subscriptionJSONObject.opt("endDate")
					).put(
						"key", keyTypeJSONObject.optString("key")
					).put(
						"startDate", subscriptionJSONObject.opt("startDate")
					));
			}
		}

		return jsonArray;
	}

	private JSONArray _getComplimentarySubscriptionsJSONArray(
		List<Entitlement> entitlements) {

		JSONArray jsonArray = new JSONArray();

		for (Entitlement entitlement : entitlements) {
			jsonArray.put(
				new JSONObject(
				).put(
					"availableCount", 1
				).put(
					"endDate", toISO8601(entitlement.getEndDateInstant())
				).put(
					"entitlementId", entitlement.getEntitlementId()
				).put(
					"instanceSize", getInstanceSize(entitlement)
				).put(
					"licenseKeyDurationDays",
					LicenseKeyGenerationConstants.COMPLIMENTARY_DURATION_DAYS
				).put(
					"startDate", toISO8601(entitlement.getStartDateInstant())
				).put(
					"totalCount", 1
				));
		}

		return jsonArray;
	}

	private List<EntitledProduct> _getEntitledProducts(
		List<Entitlement> entitlements,
		Map<Long, ResolvedProduct> resolvedProducts) {

		List<EntitledProduct> entitledProducts = new ArrayList<>();

		Set<String> generatesActivationKeyExternalReferenceCodes =
			_getGeneratesActivationKeyExternalReferenceCodes(
				entitlements, resolvedProducts);
		Set<String> keys = new HashSet<>();

		for (Entitlement entitlement : _orderByLicenseKeyType(entitlements)) {
			ResolvedProduct resolvedProduct = resolvedProducts.get(
				entitlement.getEntitlementId());

			if (resolvedProduct == null) {
				continue;
			}

			Product product = resolvedProduct._getProduct();

			String externalReferenceCode = product.getExternalReferenceCode();

			String licenseKeyFamily = getLicenseKeyFamily(entitlement);

			String key = externalReferenceCode;

			if (isLeadingLicenseKeyFamily(licenseKeyFamily)) {
				key = licenseKeyFamily;
			}

			if (!keys.add(key)) {
				continue;
			}

			entitledProducts.add(
				new EntitledProduct(
					CommerceProductUtil.isApp(product),
					!Objects.equals(
						getProductId(entitlement, product),
						LicenseConstants.PRODUCT_ID_PORTAL),
					entitlement, externalReferenceCode,
					generatesActivationKeyExternalReferenceCodes.contains(
						externalReferenceCode),
					licenseKeyFamily, getMinimumVersion(product),
					getProductName(entitlement, product)));
		}

		return entitledProducts;
	}

	private JSONObject _getGenerateFormJSONObject(
			boolean admin, ActivationKeyScope activationKeyScope,
			boolean freeOnly, boolean provisionable,
			String renewedActivationKeyExternalReferenceCode,
			boolean virtualClusterAllowed)
		throws Exception {

		List<Entitlement> entitlements =
			_entitlementService.getActiveEntitlements(activationKeyScope);

		if (freeOnly) {
			entitlements = ListUtil.filter(
				entitlements,
				entitlement -> Objects.equals(
					LicenseConstants.TYPE_FREE,
					getLicenseKeyType(entitlement)));
		}

		if (entitlements.isEmpty()) {
			return new JSONObject(
			).put(
				"bundleProducts", new JSONArray()
			).put(
				"products", new JSONArray()
			);
		}

		if (!activationKeyScope.isProject()) {
			entitlements = _orderByUnstartedLicenseKeyDuration(entitlements);
		}

		Map<Long, ResolvedProduct> resolvedProducts = _getResolvedProducts(
			entitlements);

		List<EntitledProduct> entitledProducts = _getEntitledProducts(
			entitlements, resolvedProducts);

		List<Long> renewedActivationKeyIds = _getRenewedActivationKeyIds(
			renewedActivationKeyExternalReferenceCode);

		Map<String, Map<String, List<Entitlement>>> licenseKeyTypeEntitlements =
			_getLicenseKeyTypeEntitlements(
				entitlements,
				_getRenewedEntitlementIds(renewedActivationKeyIds),
				resolvedProducts);

		Map<Long, Integer> licenseKeyCounts =
			_licenseKeyService.getActiveLicenseKeyCounts(
				activationKeyScope, entitlements, renewedActivationKeyIds);

		List<ProductVersion> portalProductVersions = _getPortalProductVersions(
			entitledProducts);
		List<ProductVersion> productVersions = _getProductVersions();

		boolean allowComplimentary = false;
		boolean allowPermanentLicenses = false;

		if (activationKeyScope.isProject()) {
			Project project = _projectService.getProject(
				activationKeyScope.getProjectExternalReferenceCode());

			allowComplimentary = project.isAllowComplimentary();
			allowPermanentLicenses = project.isAllowPermanentLicenses();
		}

		JSONArray bundleProductsJSONArray = new JSONArray();
		JSONArray cloudNativeDeveloperVersionsJSONArray =
			_toCloudNativeDeveloperVersionsJSONArray(
				productVersions, Year.now(ZoneOffset.UTC));
		JSONArray productsJSONArray = new JSONArray();
		JSONArray developerVersionsJSONArray = _toDeveloperVersionsJSONArray(
			productVersions);

		for (EntitledProduct entitledProduct : entitledProducts) {
			List<ProductVersion> licenseKeyFamilyProductVersions =
				_getProductVersions(
					entitledProduct.getLicenseKeyFamily(),
					portalProductVersions, productVersions);

			JSONArray licensedVersionsJSONArray = _getLicensedVersionsJSONArray(
				entitledProduct.getLicenseKeyFamily(),
				licenseKeyFamilyProductVersions);

			boolean hasLicenseEntries = !licensedVersionsJSONArray.isEmpty();

			boolean hasMinimumVersion = Validator.isNotNull(
				entitledProduct.getMinimumVersion());

			if (!hasLicenseEntries && hasMinimumVersion) {
				licensedVersionsJSONArray = _toVersionsJSONArray(
					licenseKeyFamilyProductVersions);
			}

			licensedVersionsJSONArray = _toMinimumVersionsJSONArray(
				licensedVersionsJSONArray, entitledProduct.getMinimumVersion());

			JSONArray keyTypesJSONArray = _getKeyTypesJSONArray(
				admin, allowComplimentary, allowPermanentLicenses,
				entitledProduct.isAppLicense(), hasLicenseEntries,
				licenseKeyCounts, entitledProduct.getLicenseKeyFamily(),
				licenseKeyTypeEntitlements, licenseKeyFamilyProductVersions,
				provisionable, virtualClusterAllowed);

			_setUnlimited(keyTypesJSONArray, activationKeyScope.isProject());

			if (entitledProduct.isGeneratesActivationKey()) {
				boolean licensable = false;

				if ((keyTypesJSONArray.length() > 0) || !hasLicenseEntries) {
					licensable = true;
				}

				if (hasMinimumVersion && licensedVersionsJSONArray.isEmpty()) {
					licensable = false;
				}

				bundleProductsJSONArray.put(
					_toBundleProductJSONObject(
						entitledProduct, licensable, licenseKeyCounts,
						licensedVersionsJSONArray));
			}

			if (keyTypesJSONArray.length() == 0) {
				continue;
			}

			JSONArray productDeveloperVersionsJSONArray =
				developerVersionsJSONArray;

			if (Objects.equals(
					LicenseKeyGenerationConstants.
						LICENSE_KEY_FAMILY_CLOUD_NATIVE,
					entitledProduct.getLicenseKeyFamily())) {

				productDeveloperVersionsJSONArray =
					cloudNativeDeveloperVersionsJSONArray;
			}

			JSONArray productVersionsJSONArray = _toSelectableVersionsJSONArray(
				_toVersionsJSONArray(licenseKeyFamilyProductVersions));

			if (hasLicenseEntries) {
				productVersionsJSONArray = _toSelectableVersionsJSONArray(
					licensedVersionsJSONArray);
			}

			productsJSONArray.put(
				new JSONObject(
				).put(
					"appLicense", entitledProduct.isAppLicense()
				).put(
					"developerVersions", productDeveloperVersionsJSONArray
				).put(
					"entitlementId",
					entitledProduct.getEntitlement(
					).getEntitlementId()
				).put(
					"externalReferenceCode",
					entitledProduct.getExternalReferenceCode()
				).put(
					"keyTypes", keyTypesJSONArray
				).put(
					"licenseKeyFamily", entitledProduct.getLicenseKeyFamily()
				).put(
					"name", entitledProduct.getName()
				).put(
					"versions", productVersionsJSONArray
				));
		}

		return new JSONObject(
		).put(
			"bundleProducts", bundleProductsJSONArray
		).put(
			"products", productsJSONArray
		);
	}

	private Set<String> _getGeneratesActivationKeyExternalReferenceCodes(
		List<Entitlement> entitlements,
		Map<Long, ResolvedProduct> resolvedProducts) {

		Set<String> externalReferenceCodes = new HashSet<>();

		for (Entitlement entitlement : entitlements) {
			ResolvedProduct resolvedProduct = resolvedProducts.get(
				entitlement.getEntitlementId());

			if ((resolvedProduct == null) ||
				!entitlement.isGeneratesActivationKey()) {

				continue;
			}

			Product product = resolvedProduct._getProduct();

			externalReferenceCodes.add(product.getExternalReferenceCode());
		}

		return externalReferenceCodes;
	}

	private JSONArray _getKeyTypesJSONArray(
		boolean admin, boolean allowComplimentary,
		boolean allowPermanentLicenses, boolean appLicense,
		boolean hasLicenseEntries, Map<Long, Integer> licenseKeyCounts,
		String licenseKeyFamily,
		Map<String, Map<String, List<Entitlement>>> licenseKeyTypeEntitlements,
		List<ProductVersion> productVersions, boolean provisionable,
		boolean virtualClusterAllowed) {

		JSONArray jsonArray = new JSONArray();

		Map<String, List<Entitlement>> entitlements =
			licenseKeyTypeEntitlements.get(licenseKeyFamily);

		if (entitlements == null) {
			return jsonArray;
		}

		for (LicenseKeyType licenseKeyType :
				_licenseKeyTypeService.getLicenseKeyTypes()) {

			if (!admin && _licenseKeyTypeService.isAdminType(licenseKeyType)) {
				continue;
			}

			if (!provisionable && !_isDownloadable(licenseKeyType.getKey())) {
				continue;
			}

			boolean complimentary = false;

			if (licenseKeyType == LicenseKeyType.COMPLIMENTARY) {
				complimentary = true;
			}

			if (complimentary &&
				(!allowComplimentary || appLicense ||
				 !isComplimentaryLicenseKeyFamily(licenseKeyFamily))) {

				continue;
			}

			String entitlementsKey = licenseKeyType.getKey();

			if (complimentary) {
				entitlementsKey =
					LicenseKeyGenerationConstants.KEY_TYPE_PRODUCTION;
			}

			List<Entitlement> keyTypeEntitlements = entitlements.get(
				entitlementsKey);

			if (complimentary && (keyTypeEntitlements != null)) {
				keyTypeEntitlements = ListUtil.filter(
					keyTypeEntitlements,
					keyTypeEntitlement -> !keyTypeEntitlement.isTemporary());
			}

			if (ListUtil.isEmpty(keyTypeEntitlements)) {
				continue;
			}

			LicenseEntry licenseEntry = null;
			String licenseEntryType = StringPool.BLANK;

			if (appLicense) {
				licenseEntryType = LicenseKeyType.fetchLicenseType(
					licenseKeyType.getKey());

				if (Validator.isNull(licenseEntryType)) {
					continue;
				}
			}
			else {
				licenseEntry = _fetchLicenseEntry(
					licenseKeyFamily, licenseKeyType, productVersions, false);

				if (licenseEntry != null) {
					licenseEntryType = licenseEntry.getType();
				}
				else if (hasLicenseEntries &&
						 licenseKeyType.isLicenseEntryBacked()) {

					continue;
				}
			}

			boolean virtualCluster = false;

			if (virtualClusterAllowed && !complimentary &&
				licenseKeyType.isVirtualClusterSupported()) {

				LicenseEntry virtualClusterLicenseEntry = _fetchLicenseEntry(
					licenseKeyFamily, licenseKeyType, productVersions, true);

				if (virtualClusterLicenseEntry != null) {
					virtualCluster = true;
				}
			}

			JSONArray subscriptionsJSONArray = null;

			if (complimentary) {
				subscriptionsJSONArray =
					_getComplimentarySubscriptionsJSONArray(
						keyTypeEntitlements);
			}
			else {
				subscriptionsJSONArray = _getSubscriptionsJSONArray(
					allowPermanentLicenses, keyTypeEntitlements,
					licenseEntryType, licenseKeyCounts);
			}

			Entitlement entitlement = keyTypeEntitlements.get(0);

			jsonArray.put(
				new JSONObject(
				).put(
					"entitlementId", entitlement.getEntitlementId()
				).put(
					"key", licenseKeyType.getKey()
				).put(
					"licenseEntryType", licenseEntryType
				).put(
					"productKey",
					(licenseEntry == null) ? StringPool.BLANK :
						licenseEntry.getProductKey()
				).put(
					"subscriptions", subscriptionsJSONArray
				).put(
					"virtualCluster", virtualCluster
				));
		}

		return jsonArray;
	}

	private List<LicenseEntry> _getLicenseEntries(
		String licenseKeyFamily, String version) {

		if (Validator.isNull(licenseKeyFamily)) {
			return new ArrayList<>();
		}

		List<LicenseEntry> licenseEntries = new ArrayList<>();

		for (LicenseEntry licenseEntry :
				_licenseEntryService.getLicenseEntriesByNameVersion(
					licenseKeyFamily + "%", toComparableVersion(version))) {

			if (LicenseKeyType.fetchLicenseKeyType(licenseEntry) == null) {
				continue;
			}

			licenseEntries.add(licenseEntry);
		}

		return licenseEntries;
	}

	private JSONObject _getLicenseKeyCountsJSONObject(
			ActivationKeyScope activationKeyScope)
		throws Exception {

		List<Entitlement> entitlements = null;

		if (activationKeyScope.isProject()) {
			entitlements = ListUtil.filter(
				_entitlementService.getUnexpiredEntitlements(
					activationKeyScope.getProjectExternalReferenceCode()),
				entitlement -> !entitlement.isTerminated());
		}
		else {
			entitlements = _entitlementService.getActiveEntitlements(
				activationKeyScope);
		}

		Map<Long, Integer> licenseKeyCounts =
			_licenseKeyService.getActiveLicenseKeyCounts(
				activationKeyScope, entitlements, Collections.emptyList());

		JSONObject jsonObject = new JSONObject();

		for (Entitlement entitlement : entitlements) {
			jsonObject.put(
				String.valueOf(entitlement.getEntitlementId()),
				new JSONObject(
				).put(
					"totalCount", getTotalCount(entitlement)
				).put(
					"usedCount",
					licenseKeyCounts.getOrDefault(
						entitlement.getEntitlementId(), 0)
				));
		}

		for (Map.Entry<Long, Integer> entry : licenseKeyCounts.entrySet()) {
			String entitlementId = String.valueOf(entry.getKey());

			if (jsonObject.has(entitlementId)) {
				continue;
			}

			jsonObject.put(
				entitlementId,
				new JSONObject(
				).put(
					"usedCount", entry.getValue()
				));
		}

		return jsonObject;
	}

	private Map<String, Map<String, List<Entitlement>>>
		_getLicenseKeyTypeEntitlements(
			List<Entitlement> entitlements, Set<Long> renewedEntitlementIds,
			Map<Long, ResolvedProduct> resolvedProducts) {

		Map<String, Map<String, List<Entitlement>>> licenseKeyTypeEntitlements =
			new HashMap<>();

		for (Entitlement entitlement : entitlements) {
			ResolvedProduct resolvedProduct = resolvedProducts.get(
				entitlement.getEntitlementId());

			if (resolvedProduct == null) {
				continue;
			}

			String licenseKeyType = getLicenseKeyType(entitlement);

			if (Validator.isNull(licenseKeyType)) {
				continue;
			}

			String licenseKeyFamily = getLicenseKeyFamily(entitlement);

			if (Validator.isNull(licenseKeyFamily)) {
				continue;
			}

			Map<String, List<Entitlement>> entitlementsMap =
				licenseKeyTypeEntitlements.computeIfAbsent(
					licenseKeyFamily, key -> new HashMap<>());

			List<Entitlement> keyTypeEntitlements =
				entitlementsMap.computeIfAbsent(
					licenseKeyType, key -> new ArrayList<>());

			if (renewedEntitlementIds.contains(
					entitlement.getEntitlementId())) {

				keyTypeEntitlements.add(0, entitlement);
			}
			else {
				keyTypeEntitlements.add(entitlement);
			}
		}

		return licenseKeyTypeEntitlements;
	}

	private JSONArray _getLicensedVersionsJSONArray(
		String licenseKeyFamily, List<ProductVersion> productVersions) {

		JSONArray jsonArray = new JSONArray();

		for (ProductVersion productVersion : productVersions) {
			List<LicenseEntry> licenseEntries = _getLicenseEntries(
				licenseKeyFamily, productVersion.getProductGroupVersion());

			if (licenseEntries.isEmpty()) {
				continue;
			}

			jsonArray.put(productVersion.getProductGroupVersion());
		}

		return jsonArray;
	}

	private List<ProductVersion> _getPortalProductVersions(
		List<EntitledProduct> entitledProducts) {

		for (EntitledProduct entitledProduct : entitledProducts) {
			if (!Objects.equals(
					LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_PORTAL,
					entitledProduct.getLicenseKeyFamily())) {

				continue;
			}

			try {
				return _productVersionService.getPortalProductVersions();
			}
			catch (Exception exception) {
				_log.error("Unable to get Portal product versions", exception);

				return Collections.emptyList();
			}
		}

		return Collections.emptyList();
	}

	private List<ProductVersion> _getProductVersions() throws Exception {
		List<ProductVersion> productVersions = new ArrayList<>(
			_productVersionService.getProductVersions(
				LicenseKeyGenerationConstants.PRODUCT_GROUP_DXP, true));

		productVersions.addAll(
			_productVersionService.getProductVersions(
				LicenseKeyGenerationConstants.PRODUCT_GROUP_DXP, false));

		productVersions.sort(
			Comparator.comparing(
				ProductVersion::getProductGroupVersion,
				Comparator.nullsLast(new VersionComparator(false))));

		return productVersions;
	}

	private List<ProductVersion> _getProductVersions(
		String licenseKeyFamily, List<ProductVersion> portalProductVersions,
		List<ProductVersion> productVersions) {

		if (Objects.equals(
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_PORTAL,
				licenseKeyFamily)) {

			return portalProductVersions;
		}

		return productVersions;
	}

	private List<Long> _getRenewedActivationKeyIds(
			String renewedActivationKeyExternalReferenceCode)
		throws Exception {

		if (Validator.isNull(renewedActivationKeyExternalReferenceCode)) {
			return Collections.emptyList();
		}

		ActivationKey activationKey = _activationKeyService.fetchActivationKey(
			renewedActivationKeyExternalReferenceCode);

		if (activationKey == null) {
			return Collections.emptyList();
		}

		return Collections.singletonList(activationKey.getActivationKeyId());
	}

	private Set<Long> _getRenewedEntitlementIds(
			List<Long> renewedActivationKeyIds)
		throws Exception {

		Set<Long> renewedEntitlementIds = new HashSet<>();

		for (long renewedActivationKeyId : renewedActivationKeyIds) {
			for (LicenseKey licenseKey :
					_licenseKeyService.getLicenseKeysByActivationKeyId(
						renewedActivationKeyId)) {

				if (licenseKey.getEntitlementId() <= 0) {
					continue;
				}

				renewedEntitlementIds.add(licenseKey.getEntitlementId());
			}
		}

		return renewedEntitlementIds;
	}

	private Map<Long, ResolvedProduct> _getResolvedProducts(
			List<Entitlement> entitlements)
		throws Exception {

		Map<Long, ResolvedProduct> resolvedProducts = new HashMap<>();
		Map<String, ResolvedProduct> skuResolvedProducts = new HashMap<>();
		Set<String> skuExternalReferenceCodes = new HashSet<>();

		for (Entitlement entitlement : entitlements) {
			if (!grantsLicense(entitlement)) {
				continue;
			}

			String skuExternalReferenceCode =
				entitlement.getSkuExternalReferenceCode();

			ResolvedProduct resolvedProduct = null;

			if (skuExternalReferenceCodes.add(skuExternalReferenceCode)) {
				Sku sku = _commerceSkuService.fetchSku(
					skuExternalReferenceCode);

				Product product = _fetchProduct(
					entitlement, sku, skuExternalReferenceCode);

				if (product != null) {
					resolvedProduct = new ResolvedProduct(product);

					skuResolvedProducts.put(
						skuExternalReferenceCode, resolvedProduct);
				}
			}
			else {
				resolvedProduct = skuResolvedProducts.get(
					skuExternalReferenceCode);
			}

			if (resolvedProduct == null) {
				continue;
			}

			resolvedProducts.put(
				entitlement.getEntitlementId(), resolvedProduct);
		}

		return resolvedProducts;
	}

	private JSONArray _getRestrictedKeyTypesJSONArray(boolean admin) {
		JSONArray jsonArray = new JSONArray();

		if (admin) {
			return jsonArray;
		}

		for (LicenseKeyType licenseKeyType : LicenseKeyType.values()) {
			if (!_licenseKeyTypeService.isAdminType(licenseKeyType)) {
				continue;
			}

			jsonArray.put(licenseKeyType.getKey());
		}

		return jsonArray;
	}

	private JSONArray _getSubscriptionsJSONArray(
		boolean allowPermanentLicenses, List<Entitlement> entitlements,
		String licenseEntryType, Map<Long, Integer> licenseKeyCounts) {

		JSONArray jsonArray = new JSONArray();

		for (Entitlement entitlement : entitlements) {
			int totalCount = getTotalCount(entitlement);

			int usedCount = licenseKeyCounts.getOrDefault(
				entitlement.getEntitlementId(), 0);

			int availableCount = Math.max(0, totalCount - usedCount);

			JSONObject jsonObject = new JSONObject(
			).put(
				"availableCount", availableCount
			).put(
				"endDate", toISO8601(entitlement.getEndDateInstant())
			).put(
				"entitlementId", entitlement.getEntitlementId()
			).put(
				"instanceSize", getInstanceSize(entitlement)
			).put(
				"licenseKeyDurationDays", getLicenseKeyDurationDays(entitlement)
			).put(
				"licenseKeyExpirationDate",
				toISO8601(
					getLicenseKeyExpirationInstant(
						allowPermanentLicenses, entitlement, licenseEntryType))
			).put(
				"startDate", toISO8601(entitlement.getStartDateInstant())
			).put(
				"totalCount", totalCount
			);

			if (entitlement.isTemporary()) {
				jsonObject.put("temporary", true);
			}

			jsonArray.put(jsonObject);
		}

		return jsonArray;
	}

	private boolean _isDownloadable(String keyType) {
		return LicenseKeyGenerationConstants.downloadableKeyTypes.contains(
			keyType);
	}

	private boolean _isGeneratable(
		JSONObject generateFormJSONObject, boolean provisionable) {

		JSONArray productsJSONArray = generateFormJSONObject.getJSONArray(
			"products");

		for (int i = 0; i < productsJSONArray.length(); i++) {
			JSONObject productJSONObject = productsJSONArray.getJSONObject(i);

			JSONArray keyTypesJSONArray = productJSONObject.getJSONArray(
				"keyTypes");

			for (int j = 0; j < keyTypesJSONArray.length(); j++) {
				JSONObject keyTypeJSONObject = keyTypesJSONArray.getJSONObject(
					j);

				if (!provisionable &&
					!_isDownloadable(keyTypeJSONObject.optString("key"))) {

					continue;
				}

				if (keyTypeJSONObject.optBoolean("unlimited")) {
					return true;
				}

				JSONArray subscriptionsJSONArray =
					keyTypeJSONObject.getJSONArray("subscriptions");

				for (int k = 0; k < subscriptionsJSONArray.length(); k++) {
					JSONObject subscriptionJSONObject =
						subscriptionsJSONArray.getJSONObject(k);

					if (subscriptionJSONObject.optInt("availableCount") > 0) {
						return true;
					}
				}
			}
		}

		return false;
	}

	private List<Entitlement> _orderByLicenseKeyType(
		List<Entitlement> entitlements) {

		List<Entitlement> orderedEntitlements = new ArrayList<>();

		for (Entitlement entitlement : entitlements) {
			if (Validator.isNotNull(getLicenseKeyType(entitlement))) {
				continue;
			}

			orderedEntitlements.add(entitlement);
		}

		for (Entitlement entitlement : entitlements) {
			if (Validator.isNull(getLicenseKeyType(entitlement))) {
				continue;
			}

			orderedEntitlements.add(entitlement);
		}

		return orderedEntitlements;
	}

	private List<Entitlement> _orderByUnstartedLicenseKeyDuration(
		List<Entitlement> entitlements) {

		List<Entitlement> orderedEntitlements = new ArrayList<>(entitlements);

		orderedEntitlements.sort(
			Comparator.comparing(
				entitlement -> entitlement.getEndDateInstant() != null));

		return orderedEntitlements;
	}

	private void _setUnlimited(JSONArray keyTypesJSONArray, boolean project) {

		// A project downloads its developer keys without storing them, so they
		// never spend an activation. Elsewhere they are stored and counted
		// like any other key. A free key never spends an activation.

		for (int i = 0; i < keyTypesJSONArray.length(); i++) {
			JSONObject keyTypeJSONObject = keyTypesJSONArray.getJSONObject(i);

			String key = keyTypeJSONObject.optString("key");

			keyTypeJSONObject.put(
				"unlimited",
				Objects.equals(LicenseConstants.TYPE_FREE, key) ||
				(project && _isDownloadable(key)));
		}
	}

	private JSONObject _toBundleProductJSONObject(
		EntitledProduct entitledProduct, boolean licensable,
		Map<Long, Integer> licenseKeyCounts,
		JSONArray licensedVersionsJSONArray) {

		Entitlement entitlement = entitledProduct.getEntitlement();

		int usedCount = licenseKeyCounts.getOrDefault(
			entitlement.getEntitlementId(), 0);

		return new JSONObject(
		).put(
			"app", entitledProduct.isApp()
		).put(
			"availableCount",
			Math.max(0, getTotalCount(entitlement) - usedCount)
		).put(
			"entitlementId", entitlement.getEntitlementId()
		).put(
			"externalReferenceCode", entitledProduct.getExternalReferenceCode()
		).put(
			"licensable", licensable
		).put(
			"licensedVersions", licensedVersionsJSONArray
		).put(
			"licenseKeyFamily", entitledProduct.getLicenseKeyFamily()
		).put(
			"name", entitledProduct.getName()
		);
	}

	private JSONArray _toCloudNativeDeveloperVersionsJSONArray(
		List<ProductVersion> productVersions, Year year) {

		JSONArray jsonArray = new JSONArray();

		String quarterlyPrefix = year.getValue() + ".Q";

		for (ProductVersion productVersion : productVersions) {
			String productGroupVersion =
				productVersion.getProductGroupVersion();

			if (!productVersion.isSupported() ||
				Validator.isNull(productGroupVersion) ||
				(!productGroupVersion.startsWith(quarterlyPrefix) &&
				 !Objects.equals(
					 productGroupVersion,
					 com.liferay.one.constants.ProductVersion.
						 DXP_VERSION_7_4))) {

				continue;
			}

			jsonArray.put(productGroupVersion);
		}

		return jsonArray;
	}

	private JSONArray _toDeveloperVersionsJSONArray(
		List<ProductVersion> productVersions) {

		List<String> versions = new ArrayList<>();

		for (ProductVersion productVersion : productVersions) {
			if (!productVersion.isSupported()) {
				continue;
			}

			versions.add(productVersion.getProductGroupVersion());
		}

		List<String> latestVersions = new ArrayList<>(versions);

		latestVersions.sort(
			(version1, version2) -> _versionComparator.compare(
				toComparableVersion(version2), toComparableVersion(version1)));

		latestVersions = latestVersions.subList(
			0,
			Math.min(
				latestVersions.size(),
				LicenseKeyGenerationConstants.DEVELOPER_MAJOR_VERSION_COUNT));

		JSONArray jsonArray = new JSONArray();

		for (ProductVersion productVersion : productVersions) {
			String productGroupVersion =
				productVersion.getProductGroupVersion();

			if (!latestVersions.contains(productGroupVersion) &&
				(Validator.isNotNull(
					com.liferay.one.constants.ProductVersion.
						extractQuarterlyRelease(productGroupVersion)) ||
				 !isMinimumVersion(
					 LicenseKeyGenerationConstants.MINIMUM_DEVELOPER_VERSION,
					 productGroupVersion))) {

				continue;
			}

			jsonArray.put(productGroupVersion);
		}

		return jsonArray;
	}

	private JSONArray _toMinimumVersionsJSONArray(
		JSONArray versionsJSONArray, String minimumVersion) {

		if (Validator.isNull(minimumVersion)) {
			return versionsJSONArray;
		}

		JSONArray jsonArray = new JSONArray();

		for (int i = 0; i < versionsJSONArray.length(); i++) {
			String version = versionsJSONArray.getString(i);

			if (!isMinimumVersion(minimumVersion, version)) {
				continue;
			}

			jsonArray.put(version);
		}

		return jsonArray;
	}

	private JSONArray _toSelectableVersionsJSONArray(
		JSONArray versionsJSONArray) {

		JSONArray jsonArray = new JSONArray();

		for (int i = 0; i < versionsJSONArray.length(); i++) {
			String version = versionsJSONArray.optString(i);

			Matcher matcher =
				com.liferay.one.constants.ProductVersion.
					getQuarterlyReleaseMatcher(version);

			int value = _versionComparator.compare(
				version,
				LicenseKeyGenerationConstants.MINIMUM_QUARTERLY_VERSION);

			if (matcher.matches() && (value < 0)) {
				continue;
			}

			jsonArray.put(versionsJSONArray.opt(i));
		}

		return jsonArray;
	}

	private JSONObject _toSummaryJSONObject(
		boolean admin, JSONObject generateFormJSONObject,
		boolean provisionable) {

		return new JSONObject(
		).put(
			"cloudNativeKeyTypes",
			_getCloudNativeKeyTypesJSONArray(generateFormJSONObject)
		).put(
			"generatable", _isGeneratable(generateFormJSONObject, provisionable)
		).put(
			"provisionable", provisionable
		).put(
			"restrictedKeyTypes", _getRestrictedKeyTypesJSONArray(admin)
		);
	}

	private JSONArray _toVersionsJSONArray(
		List<ProductVersion> productVersions) {

		JSONArray jsonArray = new JSONArray();

		for (ProductVersion productVersion : productVersions) {
			jsonArray.put(productVersion.getProductGroupVersion());
		}

		return jsonArray;
	}

	private static final int _INSTANCE_SIZE_DEFAULT = 1;

	private static final Log _log = LogFactory.getLog(
		LicenseKeyGenerateFormService.class);

	private static final Pattern _instanceSizePattern = Pattern.compile(
		"\\bsizing[- ]?(\\d+)\\b", Pattern.CASE_INSENSITIVE);

	@Autowired
	private ActivationKeyService _activationKeyService;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private LicenseEntryService _licenseEntryService;

	@Autowired
	private LicenseKeyService _licenseKeyService;

	@Autowired
	private LicenseKeyTypeService _licenseKeyTypeService;

	@Autowired
	private ProductVersionService _productVersionService;

	@Autowired
	private ProjectService _projectService;

	private final VersionComparator _versionComparator =
		new VersionComparator();

	private static class EntitledProduct {

		public EntitledProduct(
			boolean app, boolean appLicense, Entitlement entitlement,
			String externalReferenceCode, boolean generatesActivationKey,
			String licenseKeyFamily, String minimumVersion, String name) {

			_app = app;
			_appLicense = appLicense;
			_entitlement = entitlement;
			_externalReferenceCode = externalReferenceCode;
			_generatesActivationKey = generatesActivationKey;
			_licenseKeyFamily = licenseKeyFamily;
			_minimumVersion = minimumVersion;
			_name = name;
		}

		public Entitlement getEntitlement() {
			return _entitlement;
		}

		public String getExternalReferenceCode() {
			return _externalReferenceCode;
		}

		public String getLicenseKeyFamily() {
			return _licenseKeyFamily;
		}

		public String getMinimumVersion() {
			return _minimumVersion;
		}

		public String getName() {
			return _name;
		}

		public boolean isApp() {
			return _app;
		}

		public boolean isAppLicense() {
			return _appLicense;
		}

		public boolean isGeneratesActivationKey() {
			return _generatesActivationKey;
		}

		private final boolean _app;
		private final boolean _appLicense;
		private final Entitlement _entitlement;
		private final String _externalReferenceCode;
		private final boolean _generatesActivationKey;
		private final String _licenseKeyFamily;
		private final String _minimumVersion;
		private final String _name;

	}

	private static class ResolvedProduct {

		private ResolvedProduct(Product product) {
			_product = product;
		}

		private Product _getProduct() {
			return _product;
		}

		private final Product _product;

	}

}