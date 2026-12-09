/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.LicenseVersion;
import com.liferay.one.exception.NoSuchLicenseKeyException;
import com.liferay.one.license.LicenseEntry;
import com.liferay.one.license.LicenseEntryService;
import com.liferay.one.license.LicenseKeyGenerator;
import com.liferay.one.license.LicenseKeyValidator;
import com.liferay.one.model.ActivationKeyScope;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.LicenseKey;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.text.DateFormat;
import java.text.SimpleDateFormat;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Amos Fong
 * @author Allen Ziegenfus
 */
@Component
public class LicenseKeyService extends OneBaseService {

	public LicenseKey addLicenseKey(
			long accountEntryId, String accountName, long activationKeyId,
			boolean active, String additionalInfo, boolean complimentary,
			String description, String domains, long entitlementDefinitionId,
			long entitlementId, Date expirationDate, String hostName,
			String ipAddresses, String key, String licenseKeyFamily,
			String licenseName, String licenseType, int licenseVersion,
			String macAddresses, int maxClusterNodes, long maxConcurrentUsers,
			int maxHttpSessions, int maxServers, long maxUsers, String name,
			String orderId, String owner, String productExternalId,
			String productName, String productVersion,
			String projectExternalReferenceCode, String serverId, String sizing,
			Date startDate)
		throws Exception {

		_licenseKeyValidator.validateMetadata(
			description, licenseType, maxClusterNodes, name, owner,
			productVersion);

		_licenseKeyValidator.validateDates(
			expirationDate, hostName, ipAddresses, licenseType, macAddresses,
			startDate);

		maxServers = LicenseKeyGenerationConstants.getMaxServers(
			licenseType, maxServers);

		if (Validator.isNull(key)) {
			key = _licenseKeyGenerator.generateKey(
				accountName, licenseName, licenseType, licenseVersion,
				productName, productExternalId, productVersion, owner,
				maxClusterNodes, maxServers, maxHttpSessions,
				maxConcurrentUsers, maxUsers, sizing, description, domains,
				hostName, ipAddresses, macAddresses, serverId, startDate,
				expirationDate);
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"accountName", accountName
		).put(
			"active", active
		).put(
			"additionalInfo", additionalInfo
		).put(
			"complimentary", complimentary
		).put(
			"customExpirationDate", _toISO8601(expirationDate)
		).put(
			"description", description
		).put(
			"domains", domains
		).put(
			"entitlementDefinitionId", entitlementDefinitionId
		).put(
			"entitlementId", entitlementId
		).put(
			"hostName", hostName
		).put(
			"ipAddresses", ipAddresses
		).put(
			"key", key
		).put(
			"licenseKeyFamily", licenseKeyFamily
		).put(
			"licenseName", licenseName
		).put(
			"licenseType", licenseType
		).put(
			"licenseVersion", licenseVersion
		).put(
			"macAddresses", macAddresses
		).put(
			"maxClusterNodes", maxClusterNodes
		).put(
			"maxConcurrentUsers", maxConcurrentUsers
		).put(
			"maxHttpSessions", maxHttpSessions
		).put(
			"maxServers", maxServers
		).put(
			"maxUsers", maxUsers
		).put(
			"name", name
		).put(
			"orderId", orderId
		).put(
			"owner", owner
		).put(
			"productExternalId", productExternalId
		).put(
			"productName", productName
		).put(
			"productVersion", productVersion
		).put(
			"r_accountEntryToLicenseKey_accountEntryId", accountEntryId
		).put(
			"r_activationKeyToLicenseKey_c_activationKeyId", activationKeyId
		).put(
			"r_projectToLicenseKey_c_projectERC", projectExternalReferenceCode
		).put(
			"serverId", serverId
		).put(
			"sizing", sizing
		).put(
			"startDate", _toISO8601(startDate)
		);

		String response = post(
			getAuthorization(), jsonObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/licensekeys"
			).build(
			).toUri());

		return new LicenseKey(new JSONObject(response));
	}

	public LicenseKey addLicenseKeyTypeFree(
			long accountEntryId, long activationKeyId, String domains,
			long entitlementDefinitionId, long entitlementId,
			Date expirationDate, String name, String orderId, String owner,
			String productVersion, String projectExternalReferenceCode,
			Date startDate)
		throws Exception {

		domains = _toFreeTierDomains(domains);

		LicenseEntry licenseEntry = _licenseEntryService.getLicenseEntry(
			_FREE_TIER_PRODUCT_KEY, LicenseConstants.TYPE_FREE);

		String productName = licenseEntry.getProductName();

		int licenseVersion = LicenseVersion.getLicenseVersion(
			productName, productVersion);

		String key = _licenseKeyGenerator.generateKey(
			LicenseKeyGenerationConstants.FREE_TIER_NAME,
			licenseEntry.getName(), LicenseConstants.TYPE_FREE, licenseVersion,
			productName, LicenseConstants.PRODUCT_ID_PORTAL, productVersion,
			owner, _FREE_TIER_MAX_CLUSTER_NODES, 0, 0, 0L, 0L,
			_FREE_TIER_SIZING, LicenseKeyGenerationConstants.FREE_TIER_NAME,
			domains, StringPool.BLANK, StringPool.BLANK, StringPool.BLANK,
			StringPool.BLANK, startDate, expirationDate);

		JSONObject jsonObject = new JSONObject(
		).put(
			"accountName", LicenseKeyGenerationConstants.FREE_TIER_NAME
		).put(
			"active", true
		).put(
			"complimentary", false
		).put(
			"customExpirationDate", _toISO8601(expirationDate)
		).put(
			"description", LicenseKeyGenerationConstants.FREE_TIER_NAME
		).put(
			"domains", domains
		).put(
			"entitlementDefinitionId", entitlementDefinitionId
		).put(
			"entitlementId", entitlementId
		).put(
			"key", key
		).put(
			"licenseKeyFamily",
			LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP
		).put(
			"licenseName", licenseEntry.getName()
		).put(
			"licenseType", LicenseConstants.TYPE_FREE
		).put(
			"licenseVersion", licenseVersion
		).put(
			"maxClusterNodes", _FREE_TIER_MAX_CLUSTER_NODES
		).put(
			"name", name
		).put(
			"orderId", orderId
		).put(
			"owner", owner
		).put(
			"productExternalId", LicenseConstants.PRODUCT_ID_PORTAL
		).put(
			"productName", productName
		).put(
			"productVersion", productVersion
		).put(
			"r_accountEntryToLicenseKey_accountEntryId", accountEntryId
		).put(
			"r_activationKeyToLicenseKey_c_activationKeyId", activationKeyId
		).put(
			"r_projectToLicenseKey_c_projectERC", projectExternalReferenceCode
		).put(
			"sizing", _FREE_TIER_SIZING
		).put(
			"startDate", _toISO8601(startDate)
		);

		String response = post(
			getAuthorization(), jsonObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/licensekeys"
			).build(
			).toUri());

		return new LicenseKey(new JSONObject(response));
	}

	public LicenseKey fetchActiveLicenseKeyTypeFree(
			long accountEntryId, String domains, long excludedLicenseKeyId)
		throws Exception {

		StringBundler sb = new StringBundler(13);

		sb.append("(active eq true) and ((customExpirationDate eq null) or ");
		sb.append("(customExpirationDate gt ");
		sb.append(_toISO8601(new Date()));
		sb.append(")) and (domains eq '");
		sb.append(escapeODataString(_toFreeTierDomains(domains)));
		sb.append("') and (licenseType eq '");
		sb.append(LicenseConstants.TYPE_FREE);
		sb.append("') and (r_accountEntryToLicenseKey_accountEntryId eq '");
		sb.append(accountEntryId);
		sb.append("')");

		if (excludedLicenseKeyId > 0) {
			sb.append(" and (id ne '");
			sb.append(excludedLicenseKeyId);
			sb.append("')");
		}

		List<LicenseKey> licenseKeys = getLicenseKeys(sb.toString(), 1);

		if (licenseKeys.isEmpty()) {
			return null;
		}

		return licenseKeys.get(0);
	}

	public LicenseKey fetchLicenseKeyTypeFree(String domains, String owner)
		throws Exception {

		List<LicenseKey> licenseKeys = getLicenseKeys(
			_toFreeTierDomains(domains), LicenseConstants.TYPE_FREE, owner);

		if (licenseKeys.isEmpty()) {
			return null;
		}

		for (LicenseKey licenseKey : licenseKeys) {
			if (licenseKey.isActive()) {
				return licenseKey;
			}
		}

		return licenseKeys.get(0);
	}

	public Map<Long, Integer> getActiveLicenseKeyCounts(
			ActivationKeyScope activationKeyScope,
			List<Entitlement> entitlements,
			Collection<Long> excludedActivationKeyIds)
		throws Exception {

		if (activationKeyScope.isProject()) {
			return getActiveLicenseKeyCounts(
				entitlements, excludedActivationKeyIds,
				activationKeyScope.getProjectExternalReferenceCode());
		}

		return getActiveUnassignedLicenseKeyCounts(
			activationKeyScope.getAccountId(), excludedActivationKeyIds);
	}

	public Map<Long, Integer> getActiveLicenseKeyCounts(
			List<Entitlement> entitlements,
			Collection<Long> excludedActivationKeyIds,
			String projectExternalReferenceCode)
		throws Exception {

		List<LicenseKey> unlinkedLicenseKeys = new ArrayList<>();

		Map<Long, Integer> counts = _getActiveLicenseKeyCounts(
			entitlements, excludedActivationKeyIds,
			_getProjectFilterString(projectExternalReferenceCode),
			unlinkedLicenseKeys);

		if (unlinkedLicenseKeys.isEmpty()) {
			return counts;
		}

		Instant nowInstant = Instant.now();

		List<Entitlement> startedEntitlements = ListUtil.filter(
			entitlements,
			entitlement ->
				(entitlement.getStartDateInstant() == null) ||
				!nowInstant.isBefore(entitlement.getStartDateInstant()));

		for (LicenseKey licenseKey : unlinkedLicenseKeys) {
			_addUnlinkedLicenseKeyCount(
				counts, startedEntitlements, licenseKey);
		}

		return counts;
	}

	public Map<Long, Integer> getActiveLicenseKeyCounts(
			String projectExternalReferenceCode)
		throws Exception {

		return _getActiveLicenseKeyCounts(
			null, Collections.emptyList(),
			_getProjectFilterString(projectExternalReferenceCode), null);
	}

	public Map<Long, Integer> getActiveUnassignedLicenseKeyCounts(
			long accountEntryId, Collection<Long> excludedActivationKeyIds)
		throws Exception {

		return _getActiveLicenseKeyCounts(
			null, excludedActivationKeyIds,
			StringBundler.concat(
				"(r_accountEntryToLicenseKey_accountEntryId eq '",
				accountEntryId,
				"') and (r_projectToLicenseKey_c_projectId eq '0')"),
			null);
	}

	public List<LicenseKey> getAssetReceiptLicenseLicenseKeys(
			boolean active, boolean complimentary, String orderId)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"(active eq ", active, ") and (complimentary eq ",
				complimentary, ") and (orderId eq '",
				escapeODataString(orderId), "')"));
	}

	public int getAssetReceiptLicenseLicenseKeysCount(
			boolean active, boolean complimentary, String orderId)
		throws Exception {

		return _getCount(
			StringBundler.concat(
				"(active eq ", active, ") and (complimentary eq ",
				complimentary, ") and (orderId eq '",
				escapeODataString(orderId), "')"));
	}

	public LicenseKey getLicenseKey(Jwt jwt, long licenseKeyId)
		throws Exception {

		try {
			String response = get(
				getAuthorization(jwt),
				UriComponentsBuilder.fromPath(
					"/o/c/licensekeys/{licenseKeyId}"
				).buildAndExpand(
					licenseKeyId
				).toUri());

			return new LicenseKey(new JSONObject(response));
		}
		catch (WebClientResponseException webClientResponseException) {
			int statusCode = webClientResponseException.getStatusCode(
			).value();

			if (statusCode == HttpStatus.NOT_FOUND.value()) {
				throw new NoSuchLicenseKeyException(
					"No license key exists with ID " + licenseKeyId);
			}

			throw webClientResponseException;
		}
	}

	public LicenseKey getLicenseKey(long licenseKeyId) throws Exception {
		try {
			String response = get(
				getAuthorization(),
				UriComponentsBuilder.fromPath(
					"/o/c/licensekeys/{id}"
				).buildAndExpand(
					licenseKeyId
				).toUri());

			return new LicenseKey(new JSONObject(response));
		}
		catch (WebClientResponseException webClientResponseException) {
			int statusCode = webClientResponseException.getStatusCode(
			).value();

			if (statusCode == HttpStatus.NOT_FOUND.value()) {
				throw new NoSuchLicenseKeyException(
					"No license key exists with ID " + licenseKeyId);
			}

			throw webClientResponseException;
		}
	}

	public LicenseKey getLicenseKeyByExternalReferenceCode(
			String externalReferenceCode)
		throws Exception {

		List<LicenseKey> licenseKeys = getLicenseKeys(
			StringBundler.concat(
				"externalReferenceCode eq '",
				escapeODataString(externalReferenceCode), "'"));

		if (licenseKeys.isEmpty()) {
			throw new NoSuchLicenseKeyException(
				"{externalReferenceCode=" + externalReferenceCode + "}");
		}

		return licenseKeys.get(0);
	}

	public List<LicenseKey> getLicenseKeys(
			boolean active, boolean complimentary, long entitlementId)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"(active eq ", active, ") and (complimentary eq ",
				complimentary, ") and (entitlementId eq '", entitlementId,
				"')"));
	}

	public List<LicenseKey> getLicenseKeys(
			boolean active, String orderId, String productExternalId,
			String serverId)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"(active eq ", active, ") and (orderId eq '",
				escapeODataString(orderId), "') and (productExternalId eq '",
				escapeODataString(productExternalId), "') and (serverId eq '",
				escapeODataString(serverId), "')"));
	}

	public List<LicenseKey> getLicenseKeys(String filterString)
		throws Exception {

		return getAllItems("/o/c/licensekeys", filterString, LicenseKey::new);
	}

	public List<LicenseKey> getLicenseKeys(String filterString, int limit)
		throws Exception {

		String response = get(
			getAuthorization(),
			UriComponentsBuilder.fromPath(
				"/o/c/licensekeys"
			).queryParam(
				"filter", filterString
			).queryParam(
				"page", 1
			).queryParam(
				"pageSize", limit
			).build(
			).toUri());

		if (Validator.isNull(response)) {
			return new ArrayList<>();
		}

		JSONObject jsonObject = new JSONObject(response);

		JSONArray jsonArray = jsonObject.getJSONArray("items");

		List<LicenseKey> licenseKeys = new ArrayList<>();

		for (int i = 0; i < jsonArray.length(); i++) {
			licenseKeys.add(new LicenseKey(jsonArray.getJSONObject(i)));
		}

		return licenseKeys;
	}

	public List<LicenseKey> getLicenseKeys(
			String productExternalId, String serverId)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"(productExternalId eq '", escapeODataString(productExternalId),
				"') and (serverId eq '", escapeODataString(serverId), "')"));
	}

	public List<LicenseKey> getLicenseKeys(
			String domains, String licenseType, String owner)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"(domains eq '", escapeODataString(domains),
				"') and (licenseType eq '", escapeODataString(licenseType),
				"') and (owner eq '", escapeODataString(owner), "')"));
	}

	public List<LicenseKey> getLicenseKeysByAccountEntryId(long accountEntryId)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"r_accountEntryToLicenseKey_accountEntryId eq '",
				accountEntryId, "'"));
	}

	public List<LicenseKey> getLicenseKeysByActivationKeyId(
			long activationKeyId)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"r_activationKeyToLicenseKey_c_activationKeyId eq '",
				activationKeyId, "'"));
	}

	public List<LicenseKey> getLicenseKeysByIds(Jwt jwt, long[] licenseKeyIds)
		throws Exception {

		if (licenseKeyIds.length == 0) {
			return Collections.emptyList();
		}

		return getAllItems(
			"/o/c/licensekeys", _toIdFilterString(licenseKeyIds),
			LicenseKey::new, jwt);
	}

	public List<LicenseKey> getLicenseKeysByName(
			boolean active, String productName, String serverId)
		throws Exception {

		return getLicenseKeys(
			StringBundler.concat(
				"(active eq ", active, ") and (productName eq '",
				escapeODataString(productName), "') and (serverId eq '",
				escapeODataString(serverId), "')"));
	}

	public List<LicenseKey> search(
			Boolean active, String description, String hostName,
			String ipAddress, String licenseType, String macAddress,
			String owner, String productExternalId, String productName,
			String serverId)
		throws Exception {

		return getLicenseKeys(
			_buildSearchFilter(
				active, description, hostName, ipAddress, licenseType,
				macAddress, owner, productExternalId, productName, serverId));
	}

	public int searchCount(
			Boolean active, String description, String hostName,
			String ipAddress, String licenseType, String macAddress,
			String owner, String productExternalId, String productName,
			String serverId)
		throws Exception {

		return _getCount(
			_buildSearchFilter(
				active, description, hostName, ipAddress, licenseType,
				macAddress, owner, productExternalId, productName, serverId));
	}

	public LicenseKey updateLicenseKey(
			boolean active, boolean complimentary, long licenseKeyId)
		throws Exception {

		JSONObject jsonObject = new JSONObject(
		).put(
			"active", active
		).put(
			"complimentary", complimentary
		);

		String response = patch(
			getAuthorization(), jsonObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/licensekeys/{id}"
			).buildAndExpand(
				licenseKeyId
			).toUri());

		return new LicenseKey(new JSONObject(response));
	}

	public LicenseKey updateLicenseKeyActive(boolean active, long licenseKeyId)
		throws Exception {

		JSONObject jsonObject = new JSONObject(
		).put(
			"active", active
		);

		String response = patch(
			getAuthorization(), jsonObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/licensekeys/{id}"
			).buildAndExpand(
				licenseKeyId
			).toUri());

		return new LicenseKey(new JSONObject(response));
	}

	private void _addRenewedEntitlementCounts(
		int activationCount, Map<Long, Integer> counts,
		List<Entitlement> entitlements, LicenseKey licenseKey) {

		Instant startDateInstant = licenseKey.getStartDateInstant();

		if (startDateInstant == null) {
			return;
		}

		for (Entitlement entitlement : entitlements) {
			Instant entitlementStartDateInstant =
				entitlement.getStartDateInstant();

			if ((entitlement.getEntitlementDefinitionId() !=
					licenseKey.getEntitlementDefinitionId()) ||
				(entitlement.getEntitlementId() ==
					licenseKey.getEntitlementId()) ||
				(entitlementStartDateInstant == null) ||
				!entitlementStartDateInstant.isAfter(startDateInstant)) {

				continue;
			}

			counts.merge(
				entitlement.getEntitlementId(), activationCount, Integer::sum);
		}
	}

	private void _addUnlinkedLicenseKeyCount(
		Map<Long, Integer> counts, List<Entitlement> entitlements,
		LicenseKey licenseKey) {

		// The key counts against an entitlement of its definition whose dates
		// overlap the dates of the key. The entitlement whose dates include
		// the start date of the key comes first, because that entitlement
		// granted the key. The other entitlements follow from the latest end
		// date, so a key that a renewed subscription carries over counts
		// against the current term.

		Instant expirationDateInstant =
			licenseKey.getCustomExpirationDateInstant();
		Instant startDateInstant = licenseKey.getStartDateInstant();

		List<Entitlement> definitionEntitlements = new ArrayList<>();

		for (Entitlement entitlement : entitlements) {
			if ((entitlement.getEntitlementDefinitionId() !=
					licenseKey.getEntitlementDefinitionId()) ||
				!_overlaps(
					entitlement, expirationDateInstant, startDateInstant)) {

				continue;
			}

			definitionEntitlements.add(entitlement);
		}

		if (definitionEntitlements.isEmpty()) {
			return;
		}

		definitionEntitlements.sort(
			Comparator.comparing(
				(Entitlement entitlement) -> !_coversStartDate(
					entitlement, startDateInstant)
			).thenComparing(
				Entitlement::getEndDateInstant,
				Comparator.nullsFirst(Comparator.reverseOrder())
			));

		int remainingCount = LicenseKeyGenerationConstants.getActivationCount(
			licenseKey.getLicenseType(), licenseKey.getMaxClusterNodes());

		for (Entitlement entitlement : definitionEntitlements) {
			long entitlementId = entitlement.getEntitlementId();

			int availableCount =
				LicenseKeyGenerateFormService.getTotalCount(entitlement) -
					counts.getOrDefault(entitlementId, 0);

			int count = Math.min(remainingCount, Math.max(0, availableCount));

			if (count > 0) {
				counts.merge(entitlementId, count, Integer::sum);

				remainingCount -= count;
			}

			if (remainingCount == 0) {
				return;
			}
		}

		Entitlement firstEntitlement = definitionEntitlements.get(0);

		counts.merge(
			firstEntitlement.getEntitlementId(), remainingCount, Integer::sum);
	}

	private String _buildSearchFilter(
		Boolean active, String description, String hostName, String ipAddress,
		String licenseType, String macAddress, String owner,
		String productExternalId, String productName, String serverId) {

		List<String> conditions = new ArrayList<>();

		if (active != null) {
			conditions.add("(active eq " + active + ")");
		}

		if (Validator.isNotNull(description)) {
			conditions.add(
				"(description eq '" + escapeODataString(description) + "')");
		}

		if (Validator.isNotNull(hostName)) {
			conditions.add(
				"(hostName eq '" + escapeODataString(hostName) + "')");
		}

		if (Validator.isNotNull(ipAddress)) {
			conditions.add(
				"(ipAddresses eq '" + escapeODataString(ipAddress) + "')");
		}

		if (Validator.isNotNull(licenseType)) {
			conditions.add(
				"(licenseType eq '" + escapeODataString(licenseType) + "')");
		}

		if (Validator.isNotNull(macAddress)) {
			conditions.add(
				"(macAddresses eq '" + escapeODataString(macAddress) + "')");
		}

		if (Validator.isNotNull(owner)) {
			conditions.add("(owner eq '" + escapeODataString(owner) + "')");
		}

		if (Validator.isNotNull(productExternalId)) {
			conditions.add(
				"(productExternalId eq '" +
					escapeODataString(productExternalId) + "')");
		}

		if (Validator.isNotNull(productName)) {
			conditions.add(
				"(productName eq '" + escapeODataString(productName) + "')");
		}

		if (Validator.isNotNull(serverId)) {
			conditions.add(
				"(serverId eq '" + escapeODataString(serverId) + "')");
		}

		if (conditions.isEmpty()) {
			return null;
		}

		return String.join(" and ", conditions);
	}

	private boolean _coversStartDate(
		Entitlement entitlement, Instant startDateInstant) {

		if (startDateInstant == null) {
			return false;
		}

		Instant entitlementEndDateInstant =
			entitlement.getEffectiveEndDateInstant();
		Instant entitlementStartDateInstant = entitlement.getStartDateInstant();

		if (((entitlementStartDateInstant == null) ||
			 !entitlementStartDateInstant.isAfter(startDateInstant)) &&
			((entitlementEndDateInstant == null) ||
			 !entitlementEndDateInstant.isBefore(startDateInstant))) {

			return true;
		}

		return false;
	}

	private Map<Long, Integer> _getActiveLicenseKeyCounts(
			List<Entitlement> entitlements,
			Collection<Long> excludedActivationKeyIds, String filterString,
			List<LicenseKey> unlinkedLicenseKeys)
		throws Exception {

		Map<Long, Integer> counts = new HashMap<>();

		// A complimentary key counts against nothing. That covers a key that
		// Liferay gave for free in provisioning, such as a temporary or an
		// upgrade key, and a key of the complimentary key type, which a
		// project can generate only while its complimentary setting is on.
		// Inactive keys are dropped by the query and again by the loop, so
		// the tally stays right whatever the query returns. Only the
		// fields the tally reads are projected, since a project can hold
		// thousands of keys and each one otherwise serializes thirty five
		// fields plus its action envelope. A key linked to an entitlement
		// counts against that entitlement only, also when the entitlement
		// ended or has not started. When the caller asks, a key without an
		// entitlement is returned to the caller, which counts it against an
		// entitlement of its definition whose dates overlap the dates of the
		// key. That covers a migrated key that no entitlement granted. Such a
		// key counts only until it expires.

		Instant nowInstant = Instant.now();

		for (LicenseKey licenseKey :
				getAllProjectedItems(
					"/o/c/licensekeys", _FIELDS_ACTIVE_LICENSE_KEY_COUNT,
					"(active eq true) and (" + filterString + ")",
					LicenseKey::new)) {

			if (!licenseKey.isActive() || licenseKey.isComplimentary() ||
				excludedActivationKeyIds.contains(
					licenseKey.getActivationKeyId())) {

				continue;
			}

			long entitlementDefinitionId =
				licenseKey.getEntitlementDefinitionId();
			long entitlementId = licenseKey.getEntitlementId();

			if ((unlinkedLicenseKeys != null) &&
				(entitlementDefinitionId > 0) && (entitlementId <= 0)) {

				Instant expirationDateInstant =
					licenseKey.getCustomExpirationDateInstant();

				if ((expirationDateInstant == null) ||
					!expirationDateInstant.isBefore(nowInstant)) {

					unlinkedLicenseKeys.add(licenseKey);
				}

				continue;
			}

			if (entitlementId <= 0) {
				continue;
			}

			int activationCount =
				LicenseKeyGenerationConstants.getActivationCount(
					licenseKey.getLicenseType(),
					licenseKey.getMaxClusterNodes());

			counts.merge(entitlementId, activationCount, Integer::sum);

			if ((entitlements == null) || !licenseKey.isPermanent()) {
				continue;
			}

			_addRenewedEntitlementCounts(
				activationCount, counts, entitlements, licenseKey);
		}

		return counts;
	}

	private int _getCount(String filterString) throws Exception {
		UriComponentsBuilder uriComponentsBuilder =
			UriComponentsBuilder.fromPath(
				"/o/c/licensekeys"
			).queryParam(
				"pageSize", 1
			);

		Map<String, Object> uriVariables = new HashMap<>();

		if (filterString != null) {
			uriComponentsBuilder.queryParam("filter", "{filter}");

			uriVariables.put("filter", filterString);
		}

		String response = get(
			getAuthorization(),
			uriComponentsBuilder.encode(
			).buildAndExpand(
				uriVariables
			).toUri());

		JSONObject jsonObject = new JSONObject(response);

		return jsonObject.optInt("totalCount");
	}

	private String _getProjectFilterString(
		String projectExternalReferenceCode) {

		return "r_projectToLicenseKey_c_projectERC eq '" +
			escapeODataString(projectExternalReferenceCode) + "'";
	}

	private boolean _overlaps(
		Entitlement entitlement, Instant expirationDateInstant,
		Instant startDateInstant) {

		Instant entitlementEndDateInstant =
			entitlement.getEffectiveEndDateInstant();
		Instant entitlementStartDateInstant = entitlement.getStartDateInstant();

		if (((entitlementStartDateInstant == null) ||
			 (expirationDateInstant == null) ||
			 !entitlementStartDateInstant.isAfter(expirationDateInstant)) &&
			((entitlementEndDateInstant == null) ||
			 (startDateInstant == null) ||
			 !entitlementEndDateInstant.isBefore(startDateInstant))) {

			return true;
		}

		return false;
	}

	private String _toFreeTierDomains(String domains) {
		String[] domainsArray = domains.split(StringPool.COMMA);

		String domain = StringUtil.toLowerCase(domainsArray[0].trim());

		if (domain.equals(_FREE_TIER_DOMAIN_LOCALHOST)) {
			return domain;
		}

		return domain + StringPool.COMMA + _FREE_TIER_DOMAIN_LOCALHOST;
	}

	private String _toISO8601(Date date) {
		if (date == null) {
			return null;
		}

		DateFormat dateFormat = new SimpleDateFormat(
			"yyyy-MM-dd'T'HH:mm:ss'Z'");

		dateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));

		return dateFormat.format(date);
	}

	private String _toIdFilterString(long[] licenseKeyIds) {
		StringBundler sb = new StringBundler(licenseKeyIds.length * 4);

		for (int i = 0; i < licenseKeyIds.length; i++) {
			if (i > 0) {
				sb.append(" or ");
			}

			sb.append("(id eq '");
			sb.append(licenseKeyIds[i]);
			sb.append("')");
		}

		return sb.toString();
	}

	private static final String _FIELDS_ACTIVE_LICENSE_KEY_COUNT =
		"active,complimentary,customExpirationDate,entitlementDefinitionId," +
			"entitlementId,id,licenseType,maxClusterNodes," +
				"r_activationKeyToLicenseKey_c_activationKeyId,startDate";

	private static final String _FREE_TIER_DOMAIN_LOCALHOST = "localhost";

	private static final int _FREE_TIER_MAX_CLUSTER_NODES = 3;

	private static final String _FREE_TIER_PRODUCT_KEY = "KOR-36354";

	private static final String _FREE_TIER_SIZING = "Sizing 4";

	@Autowired
	private LicenseEntryService _licenseEntryService;

	@Autowired
	private LicenseKeyGenerator _licenseKeyGenerator;

	@Autowired
	private LicenseKeyValidator _licenseKeyValidator;

}