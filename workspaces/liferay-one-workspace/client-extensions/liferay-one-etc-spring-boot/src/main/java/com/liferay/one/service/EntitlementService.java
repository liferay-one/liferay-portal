/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.exception.DuplicateEntitlementException;
import com.liferay.one.exception.NoSuchEntitlementException;
import com.liferay.one.model.ActivationKeyScope;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.one.model.OveragePricing;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.one.util.KeyedLock;
import com.liferay.one.util.OverageOrderUtil;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Felipe Veloso
 */
@Component
public class EntitlementService extends OneBaseService {

	public Entitlement addEntitlement(
			long accountEntryId, long commerceOrderItemId, long contractId,
			long entitlementDefinitionId, String effectiveEndDate,
			String endDate, boolean generatesActivationKey, String grantType,
			int licenseKeyDurationDays, String licenseKeyFamily,
			String licenseKeyType, Double maxQuantity, String name,
			String orderType, OveragePricing overagePricing,
			Map<String, String> productOptions,
			String projectExternalReferenceCode, Double quantity,
			String skuExternalReferenceCode, String startDate)
		throws Exception {

		Entitlement entitlement = fetchEntitlement(
			commerceOrderItemId, entitlementDefinitionId);

		if (entitlement != null) {
			throw new DuplicateEntitlementException(
				StringBundler.concat(
					"Duplicate entitlement with order item ",
					commerceOrderItemId, " and entitlement definition ",
					entitlementDefinitionId));
		}

		JSONObject entitlementJSONObject = new JSONObject(
		).put(
			"effectiveEndDate", effectiveEndDate
		).put(
			"endDate", endDate
		).put(
			"externalReferenceCode",
			StringBundler.concat(
				commerceOrderItemId, "-", entitlementDefinitionId)
		).put(
			"generatesActivationKey", generatesActivationKey
		).put(
			"grantType", grantType
		).put(
			"licenseKeyFamily", licenseKeyFamily
		).put(
			"licenseKeyType", licenseKeyType
		).put(
			"maxQuantity", maxQuantity
		).put(
			"name", name
		).put(
			"orderType", orderType
		).put(
			"quantity", quantity
		).put(
			"r_commerceOrderItemToEntitlement_commerceOrderItemId",
			commerceOrderItemId
		).put(
			"r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId",
			entitlementDefinitionId
		).put(
			"skuExternalReferenceCode", skuExternalReferenceCode
		).put(
			"startDate", startDate
		);

		if (accountEntryId > 0) {
			entitlementJSONObject.put(
				"r_accountEntryToEntitlement_accountEntryId", accountEntryId);
		}

		if (contractId > 0) {
			entitlementJSONObject.put(
				"r_contractToEntitlement_c_contractId", contractId);
		}

		if (licenseKeyDurationDays > 0) {
			entitlementJSONObject.put(
				"licenseKeyDurationDays", licenseKeyDurationDays);
		}

		if (overagePricing != null) {
			JSONObject overagePricingJSONObject = overagePricing.toJSONObject();

			for (String key : overagePricingJSONObject.keySet()) {
				entitlementJSONObject.put(
					key, overagePricingJSONObject.get(key));
			}
		}

		if ((productOptions != null) && !productOptions.isEmpty()) {
			entitlementJSONObject.put(
				"productOptions",
				String.valueOf(new JSONObject(productOptions)));
		}

		if (Validator.isNotNull(projectExternalReferenceCode)) {
			entitlementJSONObject.put(
				"r_projectToEntitlement_c_projectERC",
				projectExternalReferenceCode);
		}

		String response = post(
			getAuthorization(), entitlementJSONObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/entitlements"
			).build(
			).toUri());

		return new Entitlement(new JSONObject(response));
	}

	public Entitlement fetchEntitlement(long entitlementId) throws Exception {
		try {
			String response = get(
				getAuthorization(),
				UriComponentsBuilder.fromPath(
					"/o/c/entitlements/{id}"
				).buildAndExpand(
					entitlementId
				).toUri());

			return new Entitlement(new JSONObject(response));
		}
		catch (WebClientResponseException webClientResponseException) {
			int statusCode = webClientResponseException.getStatusCode(
			).value();

			if (statusCode == HttpStatus.NOT_FOUND.value()) {
				return null;
			}

			throw webClientResponseException;
		}
	}

	public Entitlement fetchEntitlement(
			long commerceOrderItemId, long entitlementDefinitionId)
		throws Exception {

		List<Entitlement> entitlements = getEntitlements(
			StringBundler.concat(
				"(r_commerceOrderItemToEntitlement_commerceOrderItemId eq '",
				commerceOrderItemId, "') and ",
				"(r_entitlementDefinitionToEntitlement_c_",
				"entitlementDefinitionId eq '", entitlementDefinitionId, "')"));

		if (entitlements.isEmpty()) {
			return null;
		}

		return entitlements.get(0);
	}

	public void generateEntitlements(long commerceOrderItemId)
		throws Exception {

		OrderItem orderItem = _commerceOrderItemService.fetchCommerceOrderItem(
			commerceOrderItemId);

		if (orderItem == null) {
			_log.error(
				"Unable to find commerce order item " + commerceOrderItemId);

			return;
		}

		Order order = _commerceOrderService.fetchCommerceOrder(
			orderItem.getOrderId(), _NESTED_FIELDS_ORDER);

		if (!CommerceOrderUtil.isCompleted(order)) {
			if (_log.isInfoEnabled()) {
				_log.info(
					StringBundler.concat(
						"Skipping entitlement generation for order item ",
						commerceOrderItemId, " because order ",
						orderItem.getOrderId(), " is not completed"));
			}

			return;
		}

		_generateEntitlements(order, orderItem);
	}

	public void generateOrderEntitlements(long commerceOrderId)
		throws Exception {

		Order order = _commerceOrderService.fetchCommerceOrder(
			commerceOrderId, _NESTED_FIELDS_ORDER);

		if (!CommerceOrderUtil.isCompleted(order)) {
			return;
		}

		// Each order item has its own SKU and options, so each order item
		// needs its own entitlement definitions lookup

		for (OrderItem orderItem :
				_commerceOrderItemService.getCommerceOrderItems(
					commerceOrderId)) {

			_generateEntitlements(order, orderItem);
		}
	}

	public List<EntitlementDefinition> getActiveEntitlementDefinitions(
			Collection<Long> accountEntryIds)
		throws Exception {

		return getEntitlementDefinitions(
			getActiveEntitlements(accountEntryIds));
	}

	public List<EntitlementDefinition> getActiveEntitlementDefinitions(
			String projectExternalReferenceCode)
		throws Exception {

		return getEntitlementDefinitions(
			getActiveEntitlements(projectExternalReferenceCode));
	}

	public List<EntitlementDefinition>
			getActiveEntitlementDefinitionsExcludingSelfServiceTrials(
				long accountEntryId)
		throws Exception {

		return getEntitlementDefinitions(
			ListUtil.filter(
				getActiveEntitlements(accountEntryId),
				entitlement -> !entitlement.isSelfServiceTrial()));
	}

	public List<Entitlement> getActiveEntitlements(
			ActivationKeyScope activationKeyScope)
		throws Exception {

		if (activationKeyScope.isProject()) {
			return getActiveEntitlements(
				activationKeyScope.getProjectExternalReferenceCode());
		}

		List<Entitlement> entitlements = new ArrayList<>(
			getActiveSelfServiceTrialEntitlements(
				activationKeyScope.getAccountId()));

		entitlements.addAll(
			ListUtil.filter(
				getActiveUnassignedEntitlements(
					activationKeyScope.getAccountId()),
				entitlement -> Objects.equals(
					LicenseConstants.TYPE_FREE,
					LicenseKeyGenerateFormService.getLicenseKeyType(
						entitlement))));

		return entitlements;
	}

	public List<Entitlement> getActiveEntitlements(
			Collection<Long> accountEntryIds)
		throws Exception {

		if (accountEntryIds.isEmpty()) {
			return Collections.emptyList();
		}

		List<String> statements = TransformUtil.transform(
			accountEntryIds,
			accountEntryId ->
				"r_accountEntryToEntitlement_accountEntryId eq '" +
					accountEntryId + "'");

		return _getActiveEntitlements(StringUtil.merge(statements, " or "));
	}

	public List<Entitlement> getActiveEntitlements(
			Collection<Long> accountEntryIds, List<String> names,
			Collection<String> projectExternalReferenceCodes)
		throws Exception {

		if (names.isEmpty()) {
			return Collections.emptyList();
		}

		List<Entitlement> entitlements = new ArrayList<>(
			_getActiveEntitlements(
				"r_accountEntryToEntitlement_accountEntryId", names,
				TransformUtil.transform(
					accountEntryIds,
					accountEntryId -> String.valueOf(accountEntryId))));

		entitlements.addAll(
			_getActiveEntitlements(
				"r_projectToEntitlement_c_projectERC", names,
				TransformUtil.transform(
					projectExternalReferenceCodes,
					projectExternalReferenceCode -> escapeODataString(
						projectExternalReferenceCode))));

		Map<Long, Entitlement> entitlementsMap = new LinkedHashMap<>();

		for (Entitlement entitlement : entitlements) {
			entitlementsMap.put(entitlement.getEntitlementId(), entitlement);
		}

		return new ArrayList<>(entitlementsMap.values());
	}

	public List<Entitlement> getActiveEntitlements(long accountEntryId)
		throws Exception {

		return _getActiveEntitlements(
			"r_accountEntryToEntitlement_accountEntryId eq '" + accountEntryId +
				"'");
	}

	public List<Entitlement> getActiveEntitlements(
			String projectExternalReferenceCode)
		throws Exception {

		return _getActiveEntitlements(
			"r_projectToEntitlement_c_projectERC eq '" +
				escapeODataString(projectExternalReferenceCode) + "'");
	}

	public List<Entitlement> getActiveEntitlementsByNames(List<String> names)
		throws Exception {

		if (names.isEmpty()) {
			return Collections.emptyList();
		}

		return getAllProjectedItems(
			"/o/c/entitlements", _FIELDS_ACTIVE_ENTITLEMENTS_BY_NAMES,
			_getActiveFilterString(
				StringUtil.merge(
					TransformUtil.transform(
						names,
						name -> "name eq '" + escapeODataString(name) + "'"),
					" or ")),
			Entitlement::new);
	}

	public List<Entitlement> getActiveSelfServiceTrialEntitlements(
			long accountEntryId)
		throws Exception {

		return ListUtil.filter(
			_getActiveEntitlements(
				StringBundler.concat(
					"(r_accountEntryToEntitlement_accountEntryId eq '",
					accountEntryId,
					"') and (r_contractToEntitlement_c_contractId eq '0') and ",
					"(r_projectToEntitlement_c_projectId eq '0')")),
			Entitlement::isSelfServiceTrial);
	}

	public List<Entitlement> getActiveUnassignedEntitlements(
			long accountEntryId)
		throws Exception {

		return _getActiveEntitlements(
			StringBundler.concat(
				"(r_accountEntryToEntitlement_accountEntryId eq '",
				accountEntryId,
				"') and (r_projectToEntitlement_c_projectId eq '0')"));
	}

	public List<Entitlement> getChangedEntitlements(
			Instant endInstant, List<String> names, Instant startInstant)
		throws Exception {

		if (names.isEmpty()) {
			return Collections.emptyList();
		}

		return getEntitlements(
			_getEntitlementNamesFilterString(
				StringBundler.concat(
					"dateModified ge ", startInstant,
					" or (effectiveEndDate ge ", startInstant,
					" and effectiveEndDate le ", endInstant,
					") or (endDate ge ", startInstant, " and endDate le ",
					endInstant, ") or (startDate ge ", startInstant,
					" and startDate le ", endInstant, ")"),
				names));
	}

	public Entitlement getEntitlement(long entitlementId) throws Exception {
		Entitlement entitlement = fetchEntitlement(entitlementId);

		if (entitlement == null) {
			throw new NoSuchEntitlementException(
				"No entitlement exists with ID " + entitlementId);
		}

		return entitlement;
	}

	public List<EntitlementDefinition> getEntitlementDefinitions(
		List<Entitlement> entitlements) {

		Map<Long, EntitlementDefinition> entitlementDefinitions =
			new LinkedHashMap<>();

		for (Entitlement entitlement : entitlements) {
			EntitlementDefinition entitlementDefinition =
				entitlement.getEntitlementDefinition();

			if (entitlementDefinition == null) {
				continue;
			}

			entitlementDefinitions.put(
				entitlementDefinition.getEntitlementDefinitionId(),
				entitlementDefinition);
		}

		return new ArrayList<>(entitlementDefinitions.values());
	}

	public List<Entitlement> getEntitlements(
			Instant endInstant, Collection<String> names, Instant startInstant)
		throws Exception {

		if (names.isEmpty()) {
			return Collections.emptyList();
		}

		List<String> statements = TransformUtil.transform(
			names, name -> "name eq '" + escapeODataString(name) + "'");

		return getEntitlements(
			StringBundler.concat(
				"(endDate eq null or endDate ge ", startInstant, ") and (",
				StringUtil.merge(statements, " or "),
				") and (startDate eq null or startDate lt ", endInstant, ")"));
	}

	public List<Entitlement> getEntitlements(long commerceOrderItemId)
		throws Exception {

		return getEntitlements(
			StringBundler.concat(
				"r_commerceOrderItemToEntitlement_commerceOrderItemId eq '",
				commerceOrderItemId, "'"));
	}

	public List<Entitlement> getEntitlements(
			long accountEntryId, long entitlementDefinitionId)
		throws Exception {

		return getEntitlements(
			StringBundler.concat(
				"(r_accountEntryToEntitlement_accountEntryId eq '",
				accountEntryId, "') and ",
				"(r_entitlementDefinitionToEntitlement_c_",
				"entitlementDefinitionId eq '", entitlementDefinitionId, "')"));
	}

	public List<Entitlement> getEntitlements(String filterString)
		throws Exception {

		return getAllItems(
			"/o/c/entitlements", filterString, Entitlement::new,
			_NESTED_FIELDS_ENTITLEMENT_DEFINITION);
	}

	public List<Entitlement> getOrderItemEntitlements(
			List<Long> commerceOrderItemIds)
		throws Exception {

		List<Entitlement> entitlements = new ArrayList<>();

		for (int i = 0; i < commerceOrderItemIds.size();
			 i += _FILTER_BATCH_SIZE) {

			List<Long> batchCommerceOrderItemIds = commerceOrderItemIds.subList(
				i,
				Math.min(i + _FILTER_BATCH_SIZE, commerceOrderItemIds.size()));

			entitlements.addAll(
				getEntitlements(
					StringBundler.concat(
						"r_commerceOrderItemToEntitlement_commerceOrderItemId ",
						"in ('",
						StringUtil.merge(batchCommerceOrderItemIds, "','"),
						"')")));
		}

		return entitlements;
	}

	public List<OrderItem> getOrderItemsWithoutEntitlements(
			long orderId, String skuExternalReferenceCode)
		throws Exception {

		List<OrderItem> orderItems = ListUtil.filter(
			_commerceOrderItemService.getCommerceOrderItems(orderId),
			orderItem ->
				!CommerceOrderItemUtil.isCanceled(orderItem) &&
				Objects.equals(
					skuExternalReferenceCode,
					orderItem.getSkuExternalReferenceCode()));

		if (orderItems.isEmpty()) {
			return orderItems;
		}

		Map<Long, List<Entitlement>> entitlementsMap = new HashMap<>();

		for (Entitlement entitlement :
				getOrderItemEntitlements(
					TransformUtil.transform(orderItems, OrderItem::getId))) {

			List<Entitlement> entitlements = entitlementsMap.computeIfAbsent(
				entitlement.getCommerceOrderItemId(),
				commerceOrderItemId -> new ArrayList<>());

			entitlements.add(entitlement);
		}

		List<OrderItem> orderItemsWithoutEntitlements = new ArrayList<>();

		for (OrderItem orderItem : orderItems) {
			List<EntitlementDefinition> entitlementDefinitions =
				_entitlementDefinitionService.getEntitlementDefinitions(
					CommerceOrderItemUtil.getProductOptions(orderItem),
					orderItem.getSkuExternalReferenceCode());

			if (!entitlementDefinitions.isEmpty()) {
				List<EntitlementDefinition> missingEntitlementDefinitions =
					_getMissingEntitlementDefinitions(
						entitlementDefinitions,
						entitlementsMap.getOrDefault(
							orderItem.getId(), Collections.emptyList()));

				if (missingEntitlementDefinitions.isEmpty()) {
					continue;
				}
			}

			orderItemsWithoutEntitlements.add(orderItem);
		}

		return orderItemsWithoutEntitlements;
	}

	public List<Entitlement> getProjectEntitlements(
			String projectExternalReferenceCode)
		throws Exception {

		return getEntitlements(
			"r_projectToEntitlement_c_projectERC eq '" +
				escapeODataString(projectExternalReferenceCode) + "'");
	}

	public Set<String> getSkuExternalReferenceCodes(
			long accountEntryId, List<Long> contractIds)
		throws Exception {

		Set<String> skuExternalReferenceCodes = new TreeSet<>(
			_getSkuExternalReferenceCodes(
				StringBundler.concat(
					"r_accountEntryToEntitlement_accountEntryId eq '",
					accountEntryId, "'")));

		for (int i = 0; i < contractIds.size(); i += _FILTER_BATCH_SIZE) {
			List<Long> batchContractIds = contractIds.subList(
				i, Math.min(i + _FILTER_BATCH_SIZE, contractIds.size()));

			skuExternalReferenceCodes.addAll(
				_getSkuExternalReferenceCodes(
					StringBundler.concat(
						"r_contractToEntitlement_c_contractId in ('",
						StringUtil.merge(batchContractIds, "','"), "')")));
		}

		return skuExternalReferenceCodes;
	}

	public String getSubscriptionState(long accountEntryId) throws Exception {
		String state = StringPool.BLANK;

		List<Entitlement> entitlements = getEntitlements(
			"r_accountEntryToEntitlement_accountEntryId eq '" + accountEntryId +
				"'");

		for (Entitlement entitlement : entitlements) {
			String curState = _getEntitlementState(entitlement);

			if (_getStateRank(curState) <= _getStateRank(state)) {
				continue;
			}

			state = curState;
		}

		return state;
	}

	public List<Entitlement> getUnexpiredEntitlements(
			String projectExternalReferenceCode)
		throws Exception {

		Instant instant = Instant.now(
		).truncatedTo(
			ChronoUnit.MILLIS
		);

		return getEntitlements(
			StringBundler.concat(
				_getUnexpiredFilterString(instant),
				" and (r_projectToEntitlement_c_projectERC eq '",
				escapeODataString(projectExternalReferenceCode), "')"));
	}

	public List<Entitlement> getUsageDefinitionEntitlements(
			Instant endInstant, Instant startInstant,
			String usageDefinitionExternalReferenceCode)
		throws Exception {

		List<EntitlementDefinition> entitlementDefinitions =
			_entitlementDefinitionService.getEntitlementDefinitions(
				StringBundler.concat(
					"r_usageDefinitionToEntitlementDefinition_c_",
					"usageDefinitionERC eq '",
					escapeODataString(usageDefinitionExternalReferenceCode),
					"'"));

		if (entitlementDefinitions.isEmpty()) {
			return Collections.emptyList();
		}

		List<String> statements = TransformUtil.transform(
			entitlementDefinitions,
			entitlementDefinition -> StringBundler.concat(
				"r_entitlementDefinitionToEntitlement_c_",
				"entitlementDefinitionERC eq '",
				escapeODataString(
					entitlementDefinition.getExternalReferenceCode()),
				"'"));

		return getEntitlements(
			StringBundler.concat(
				"(endDate eq null or endDate ge ", startInstant, ") and (",
				StringUtil.merge(statements, " or "),
				") and (startDate eq null or startDate lt ", endInstant, ")"));
	}

	public boolean hasActiveDXPEntitlement(
			String projectExternalReferenceCode, String type)
		throws Exception {

		List<Entitlement> entitlements = _getActiveEntitlements(
			StringBundler.concat(
				"(licenseKeyFamily eq '",
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP,
				"') and (licenseKeyType eq '", escapeODataString(type),
				"') and (r_projectToEntitlement_c_projectERC eq '",
				escapeODataString(projectExternalReferenceCode), "')"));

		return !entitlements.isEmpty();
	}

	public boolean hasActiveEntitlement(
			Collection<Long> accountEntryIds, List<String> names,
			Collection<String> projectExternalReferenceCodes)
		throws Exception {

		List<Entitlement> entitlements = getActiveEntitlements(
			accountEntryIds, names, projectExternalReferenceCodes);

		return !entitlements.isEmpty();
	}

	public boolean hasActiveEntitlement(
			String projectExternalReferenceCode, String... entitlementNames)
		throws Exception {

		if (entitlementNames.length == 0) {
			return false;
		}

		List<Entitlement> entitlements = _getActiveEntitlements(
			_getEntitlementNamesFilterString(
				"r_projectToEntitlement_c_projectERC eq '" +
					escapeODataString(projectExternalReferenceCode) + "'",
				Arrays.asList(entitlementNames)));

		return !entitlements.isEmpty();
	}

	public boolean hasActiveUnassignedEntitlement(
			long accountEntryId, List<String> names)
		throws Exception {

		if (names.isEmpty()) {
			return false;
		}

		List<Entitlement> entitlements = _getActiveEntitlements(
			_getEntitlementNamesFilterString(
				StringBundler.concat(
					"(r_accountEntryToEntitlement_accountEntryId eq '",
					accountEntryId,
					"') and (r_projectToEntitlement_c_projectId eq '0')"),
				names));

		return !entitlements.isEmpty();
	}

	public boolean hasEntitlement(long accountId, List<String> entitlementNames)
		throws Exception {

		return _hasEntitlement(
			"r_accountEntryToEntitlement_accountEntryId eq '" + accountId + "'",
			entitlementNames);
	}

	public boolean hasEntitlement(long accountId, String... entitlementNames)
		throws Exception {

		return hasEntitlement(accountId, Arrays.asList(entitlementNames));
	}

	public boolean hasEntitlement(
			String projectExternalReferenceCode, String... entitlementNames)
		throws Exception {

		return _hasEntitlement(
			"r_projectToEntitlement_c_projectERC eq '" +
				escapeODataString(projectExternalReferenceCode) + "'",
			Arrays.asList(entitlementNames));
	}

	public boolean isCustomer(long accountEntryId) throws Exception {
		Instant instant = Instant.now(
		).truncatedTo(
			ChronoUnit.MILLIS
		);

		for (Entitlement entitlement :
				getAllProjectedItems(
					"/o/c/entitlements", _FIELDS_CUSTOMER,
					StringBundler.concat(
						_getUnexpiredFilterString(instant),
						" and (r_accountEntryToEntitlement_accountEntryId eq ",
						"'", accountEntryId,
						"') and (r_contractToEntitlement_c_contractId ne '0')"),
					Entitlement::new)) {

			if ((entitlement.getContractId() > 0) &&
				!entitlement.isTerminated()) {

				return true;
			}
		}

		return false;
	}

	public void updateEntitlementContract(long entitlementId, long contractId)
		throws Exception {

		_patchEntitlement(
			entitlementId,
			new JSONObject(
			).put(
				"r_contractToEntitlement_c_contractId", contractId
			));
	}

	public void updateEntitlementDates(
			Instant endDateInstant, long entitlementId,
			Instant startDateInstant)
		throws Exception {

		_patchEntitlement(
			entitlementId,
			new JSONObject(
			).put(
				"effectiveEndDate", _toJSONValue(endDateInstant)
			).put(
				"endDate", _toJSONValue(endDateInstant)
			).put(
				"startDate", _toJSONValue(startDateInstant)
			));
	}

	public void updateEntitlementProject(
			long entitlementId, String projectExternalReferenceCode)
		throws Exception {

		_patchEntitlement(
			entitlementId,
			new JSONObject(
			).put(
				"r_projectToEntitlement_c_projectERC",
				projectExternalReferenceCode
			));
	}

	public void updateEntitlements(long commerceOrderItemId) throws Exception {
		OrderItem orderItem = _commerceOrderItemService.fetchCommerceOrderItem(
			commerceOrderItemId);

		if (orderItem == null) {
			return;
		}

		Instant effectiveEndDateInstant =
			CommerceOrderItemUtil.getEntitlementEffectiveEndDateInstant(
				orderItem);
		Instant endDateInstant =
			CommerceOrderItemUtil.getEntitlementEndDateInstant(orderItem);
		String orderType = CommerceOrderItemUtil.getOrderType(orderItem);
		Instant startDateInstant = CommerceOrderItemUtil.getStartDateInstant(
			orderItem);

		List<Entitlement> entitlements = getEntitlements(commerceOrderItemId);

		for (Entitlement entitlement : entitlements) {
			JSONObject entitlementJSONObject = new JSONObject();

			if ((startDateInstant != null) &&
				!Objects.equals(
					entitlement.getStartDateInstant(), startDateInstant)) {

				entitlementJSONObject.put(
					"startDate", startDateInstant.toString());
			}

			Instant entitlementStartDateInstant = startDateInstant;

			if (entitlementStartDateInstant == null) {
				entitlementStartDateInstant = entitlement.getStartDateInstant();
			}

			if (effectiveEndDateInstant != null) {
				Instant targetEffectiveEndDateInstant = _getLatestInstant(
					effectiveEndDateInstant, entitlementStartDateInstant);

				if (!Objects.equals(
						entitlement.getEffectiveEndDateInstant(),
						targetEffectiveEndDateInstant)) {

					entitlementJSONObject.put(
						"effectiveEndDate",
						targetEffectiveEndDateInstant.toString());
				}
			}

			if (endDateInstant != null) {
				Instant targetEndDateInstant = _getLatestInstant(
					endDateInstant, entitlementStartDateInstant);

				if (!Objects.equals(
						entitlement.getEndDateInstant(),
						targetEndDateInstant)) {

					entitlementJSONObject.put(
						"endDate", targetEndDateInstant.toString());
				}
			}

			if (!Objects.equals(entitlement.getOrderType(), orderType)) {
				entitlementJSONObject.put("orderType", orderType);
			}

			EntitlementDefinition entitlementDefinition =
				entitlement.getEntitlementDefinition();

			if (entitlementDefinition != null) {
				Double maxQuantity = _multiply(
					orderItem.getQuantity(),
					entitlementDefinition.getMaxQuantity());

				if ((maxQuantity != null) &&
					!Objects.equals(
						entitlement.getMaxQuantity(), maxQuantity)) {

					entitlementJSONObject.put("maxQuantity", maxQuantity);
				}

				Double quantity = _multiply(
					orderItem.getQuantity(),
					entitlementDefinition.getDefaultQuantity());

				if ((quantity != null) &&
					!Objects.equals(entitlement.getQuantity(), quantity)) {

					entitlementJSONObject.put("quantity", quantity);
				}
			}

			if (entitlementJSONObject.length() == 0) {
				continue;
			}

			_patchEntitlement(
				entitlement.getEntitlementId(), entitlementJSONObject);
		}
	}

	private void _addEntitlements(
			long accountEntryId, long commerceOrderItemId, long contractId,
			String effectiveEndDate, String endDate,
			List<EntitlementDefinition> entitlementDefinitions,
			BigDecimal orderItemQuantity, String orderType,
			Map<String, String> productOptions,
			String projectExternalReferenceCode, boolean selfServiceTrial,
			String skuExternalReferenceCode, String startDate)
		throws Exception {

		boolean selfServiceTrialCustomer = false;

		if (selfServiceTrial &&
			_hasLicenseKeyDuration(entitlementDefinitions)) {

			selfServiceTrialCustomer = isCustomer(accountEntryId);
		}

		for (EntitlementDefinition entitlementDefinition :
				entitlementDefinitions) {

			try {
				Entitlement entitlement = addEntitlement(
					accountEntryId, commerceOrderItemId, contractId,
					entitlementDefinition.getEntitlementDefinitionId(),
					effectiveEndDate, endDate,
					entitlementDefinition.isGeneratesActivationKey(),
					entitlementDefinition.getGrantType(),
					_getLicenseKeyDurationDays(
						entitlementDefinition, selfServiceTrial,
						selfServiceTrialCustomer),
					entitlementDefinition.getLicenseKeyFamily(),
					entitlementDefinition.getLicenseKeyType(),
					_multiply(
						orderItemQuantity,
						entitlementDefinition.getMaxQuantity()),
					entitlementDefinition.getName(), orderType,
					entitlementDefinition.getOveragePricing(), productOptions,
					projectExternalReferenceCode,
					_multiply(
						orderItemQuantity,
						entitlementDefinition.getDefaultQuantity()),
					skuExternalReferenceCode, startDate);

				if (_log.isInfoEnabled()) {
					_log.info(
						StringBundler.concat(
							"Created entitlement ",
							entitlement.getEntitlementId(), " for order item ",
							commerceOrderItemId));
				}
			}
			catch (Exception exception) {
				_log.error(
					StringBundler.concat(
						"Unable to create entitlement for order item ",
						commerceOrderItemId, " and entitlement definition ",
						entitlementDefinition.getEntitlementDefinitionId()),
					exception);

				if (selfServiceTrial) {
					throw exception;
				}
			}
		}
	}

	private void _generateEntitlements(Order order, OrderItem orderItem)
		throws Exception {

		long commerceOrderItemId = orderItem.getId();

		if (OverageOrderUtil.isOverageOrder(order)) {
			if (_log.isInfoEnabled()) {
				_log.info(
					"Skipping entitlement generation for overage order item " +
						commerceOrderItemId);
			}

			return;
		}

		if (CommerceOrderItemUtil.isCanceled(orderItem)) {
			if (_log.isInfoEnabled()) {
				_log.info(
					"Skipping entitlement generation for canceled order item " +
						commerceOrderItemId);
			}

			return;
		}

		Map<String, String> productOptions =
			CommerceOrderItemUtil.getProductOptions(orderItem);

		String skuExternalReferenceCode =
			orderItem.getSkuExternalReferenceCode();

		List<EntitlementDefinition> entitlementDefinitions =
			_entitlementDefinitionService.getEntitlementDefinitions(
				productOptions, skuExternalReferenceCode);

		if (entitlementDefinitions.isEmpty()) {
			if (_log.isInfoEnabled()) {
				_log.info(
					StringBundler.concat(
						"Skipping order item ", commerceOrderItemId,
						" because no active entitlement definitions matched ",
						"SKU ", skuExternalReferenceCode));
			}

			return;
		}

		long accountEntryId = _getAccountEntryId(order);
		long contractId = CommerceOrderItemUtil.getContractId(order, orderItem);
		String projectExternalReferenceCode = _getProjectExternalReferenceCode(
			order);

		String effectiveEndDate = _toString(
			CommerceOrderItemUtil.getEntitlementEffectiveEndDateInstant(
				orderItem));
		String endDate = _toString(
			CommerceOrderItemUtil.getEntitlementEndDateInstant(orderItem));
		String orderType = CommerceOrderItemUtil.getOrderType(orderItem);
		String startDate = _toString(
			CommerceOrderItemUtil.getStartDateInstant(orderItem));

		boolean selfServiceTrial = _isSelfServiceTrial(order);

		String lockKey = _LOCK_KEY_PREFIX_ORDER + order.getId();

		if (selfServiceTrial) {
			lockKey = _LOCK_KEY_PREFIX_SELF_SERVICE_TRIAL + accountEntryId;
		}

		_keyedLock.withLock(
			lockKey,
			() -> {
				List<EntitlementDefinition> missingEntitlementDefinitions =
					_getMissingEntitlementDefinitions(
						commerceOrderItemId, entitlementDefinitions);

				if (missingEntitlementDefinitions.isEmpty()) {
					return;
				}

				if (!selfServiceTrial) {
					_addEntitlements(
						accountEntryId, commerceOrderItemId, contractId,
						effectiveEndDate, endDate,
						missingEntitlementDefinitions, orderItem.getQuantity(),
						orderType, productOptions, projectExternalReferenceCode,
						false, skuExternalReferenceCode, startDate);

					return;
				}

				if (_hasEarlierSelfServiceTrialOrder(accountEntryId, order)) {
					if (_log.isInfoEnabled()) {
						_log.info(
							StringBundler.concat(
								"Skipping order item ", commerceOrderItemId,
								" because account ", accountEntryId,
								" already started a trial of order type ",
								order.getOrderTypeExternalReferenceCode()));
					}

					return;
				}

				_addEntitlements(
					accountEntryId, commerceOrderItemId, contractId,
					effectiveEndDate, endDate, missingEntitlementDefinitions,
					BigDecimal.ONE, orderType, productOptions,
					projectExternalReferenceCode, true,
					skuExternalReferenceCode, startDate);
			});
	}

	private long _getAccountEntryId(Order order) {
		if (order == null) {
			return 0;
		}

		return order.getAccountId();
	}

	private List<Entitlement> _getActiveEntitlements(String filterString)
		throws Exception {

		return getEntitlements(_getActiveFilterString(filterString));
	}

	private List<Entitlement> _getActiveEntitlements(
			String fieldName, List<String> names, List<String> values)
		throws Exception {

		List<Entitlement> entitlements = new ArrayList<>();

		for (int i = 0; i < values.size(); i += _FILTER_BATCH_SIZE) {
			List<String> batchValues = values.subList(
				i, Math.min(i + _FILTER_BATCH_SIZE, values.size()));

			entitlements.addAll(
				_getActiveEntitlements(
					_getEntitlementNamesFilterString(
						StringBundler.concat(
							fieldName, " in ('",
							StringUtil.merge(batchValues, "','"), "')"),
						names)));
		}

		return entitlements;
	}

	private String _getActiveFilterString(String filterString) {
		return StringBundler.concat(
			_getInTermFilterString(filterString),
			" and (terminationStatus eq null or terminationStatus ne '",
			EntitlementConstants.TERMINATION_STATUS_TERMINATED, "')");
	}

	private String _getEntitlementNamesFilterString(
		String filterString, List<String> entitlementNames) {

		StringBundler sb = new StringBundler((entitlementNames.size() * 3) + 4);

		sb.append("(");
		sb.append(filterString);
		sb.append(") and (");

		for (int i = 0; i < entitlementNames.size(); i++) {
			if (i > 0) {
				sb.append(" or ");
			}

			sb.append("name eq '");
			sb.append(escapeODataString(entitlementNames.get(i)));
			sb.append("'");
		}

		sb.append(")");

		return sb.toString();
	}

	private String _getEntitlementState(Entitlement entitlement) {
		if (entitlement.isExpired()) {
			return EntitlementConstants.STATE_EXPIRED;
		}

		Instant startDateInstant = entitlement.getStartDateInstant();

		if ((startDateInstant != null) &&
			startDateInstant.isAfter(Instant.now())) {

			return EntitlementConstants.STATE_UNACTIVATED;
		}

		return EntitlementConstants.STATE_ACTIVE;
	}

	private String _getInTermFilterString(String filterString) {
		Instant instant = Instant.now(
		).truncatedTo(
			ChronoUnit.MILLIS
		);

		return StringBundler.concat(
			_getUnexpiredFilterString(instant), " and (", filterString,
			") and (startDate eq null or startDate le ", instant, ")");
	}

	private Instant _getLatestInstant(
		Instant endDateInstant, Instant startDateInstant) {

		if ((startDateInstant != null) &&
			startDateInstant.isAfter(endDateInstant)) {

			return startDateInstant;
		}

		return endDateInstant;
	}

	private int _getLicenseKeyDurationDays(
		EntitlementDefinition entitlementDefinition, boolean selfServiceTrial,
		boolean selfServiceTrialCustomer) {

		int licenseKeyDurationDays =
			entitlementDefinition.getLicenseKeyDurationDays();

		if (!selfServiceTrial || (licenseKeyDurationDays <= 0)) {
			return 0;
		}

		if (selfServiceTrialCustomer) {
			return Math.max(
				licenseKeyDurationDays,
				_selfServiceTrialCustomerLicenseKeyDurationDays);
		}

		return licenseKeyDurationDays;
	}

	private List<EntitlementDefinition> _getMissingEntitlementDefinitions(
		List<EntitlementDefinition> entitlementDefinitions,
		List<Entitlement> entitlements) {

		Set<Long> entitlementDefinitionIds = new HashSet<>();

		for (Entitlement entitlement : entitlements) {
			entitlementDefinitionIds.add(
				entitlement.getEntitlementDefinitionId());
		}

		return ListUtil.filter(
			entitlementDefinitions,
			entitlementDefinition -> !entitlementDefinitionIds.contains(
				entitlementDefinition.getEntitlementDefinitionId()));
	}

	private List<EntitlementDefinition> _getMissingEntitlementDefinitions(
			long commerceOrderItemId,
			List<EntitlementDefinition> entitlementDefinitions)
		throws Exception {

		return _getMissingEntitlementDefinitions(
			entitlementDefinitions, getEntitlements(commerceOrderItemId));
	}

	private String _getProjectExternalReferenceCode(Order order) {
		if (order == null) {
			return null;
		}

		Map<String, Object> customFields =
			(Map<String, Object>)order.getCustomFields();

		if (customFields == null) {
			return null;
		}

		return GetterUtil.getString(customFields.get("salesforceProjectId"));
	}

	private List<String> _getSkuExternalReferenceCodes(String filterString)
		throws Exception {

		List<String> skuExternalReferenceCodes = new ArrayList<>();

		for (String skuExternalReferenceCode :
				getAllProjectedItems(
					"/o/c/entitlements", "skuExternalReferenceCode",
					filterString,
					jsonObject -> jsonObject.optString(
						"skuExternalReferenceCode"))) {

			if (Validator.isNull(skuExternalReferenceCode)) {
				continue;
			}

			skuExternalReferenceCodes.add(skuExternalReferenceCode);
		}

		return skuExternalReferenceCodes;
	}

	private int _getStateRank(String state) {
		if (state.equals(EntitlementConstants.STATE_ACTIVE)) {
			return 3;
		}

		if (state.equals(EntitlementConstants.STATE_UNACTIVATED)) {
			return 2;
		}

		if (state.equals(EntitlementConstants.STATE_EXPIRED)) {
			return 1;
		}

		return 0;
	}

	private String _getUnexpiredFilterString(Instant instant) {
		return StringBundler.concat(
			"((effectiveEndDate ge ", instant,
			") or (effectiveEndDate eq null and (endDate eq null or endDate ",
			"ge ", instant, ")))");
	}

	private boolean _hasEarlierSelfServiceTrialOrder(
			long accountEntryId, Order order)
		throws Exception {

		for (Order accountOrder :
				_commerceOrderService.getOrders(
					StringBundler.concat(
						"accountId/any(x:x eq ", accountEntryId,
						") and orderTypeExternalReferenceCode eq '",
						escapeODataString(
							order.getOrderTypeExternalReferenceCode()),
						"'"),
					_NESTED_FIELDS_ORDER)) {

			if ((accountOrder.getId() < order.getId()) &&
				!Objects.equals(
					accountOrder.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_CANCELLED)) {

				return true;
			}
		}

		return false;
	}

	private boolean _hasEntitlement(
			String filterString, List<String> entitlementNames)
		throws Exception {

		if (entitlementNames.isEmpty()) {
			return false;
		}

		List<Entitlement> entitlements = getEntitlements(
			_getEntitlementNamesFilterString(filterString, entitlementNames));

		for (Entitlement entitlement : entitlements) {
			if (!entitlement.isExpired()) {
				return true;
			}
		}

		return false;
	}

	private boolean _hasLicenseKeyDuration(
		List<EntitlementDefinition> entitlementDefinitions) {

		for (EntitlementDefinition entitlementDefinition :
				entitlementDefinitions) {

			if (entitlementDefinition.getLicenseKeyDurationDays() > 0) {
				return true;
			}
		}

		return false;
	}

	private boolean _isSelfServiceTrial(Order order) {
		if ((order != null) &&
			CommerceOrderConstants.
				selfServiceTrialOrderTypeExternalReferenceCodes.contains(
					order.getOrderTypeExternalReferenceCode())) {

			return true;
		}

		return false;
	}

	private Double _multiply(BigDecimal orderItemQuantity, Double quantity) {
		if ((orderItemQuantity == null) || (quantity == null)) {
			return quantity;
		}

		return quantity * orderItemQuantity.doubleValue();
	}

	private void _patchEntitlement(
			long entitlementId, JSONObject entitlementJSONObject)
		throws Exception {

		patch(
			getAuthorization(), entitlementJSONObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/entitlements/" + entitlementId
			).build(
			).toUri());
	}

	private Object _toJSONValue(Instant instant) {
		if (instant == null) {
			return JSONObject.NULL;
		}

		return instant.toString();
	}

	private String _toString(Instant instant) {
		if (instant == null) {
			return null;
		}

		return instant.toString();
	}

	private static final String _FIELDS_ACTIVE_ENTITLEMENTS_BY_NAMES =
		"id,name,r_accountEntryToEntitlement_accountEntryId," +
			"r_projectToEntitlement_c_projectERC";

	private static final String _FIELDS_CUSTOMER =
		"id,r_contractToEntitlement_c_contractId,terminationStatus";

	private static final int _FILTER_BATCH_SIZE = 100;

	private static final String _LOCK_KEY_PREFIX_ORDER = "order-";

	private static final String _LOCK_KEY_PREFIX_SELF_SERVICE_TRIAL =
		"self-service-trial-account-";

	private static final String _NESTED_FIELDS_ENTITLEMENT_DEFINITION =
		"entitlementDefinitionToEntitlement";

	// Entitlements only read the order's custom fields. Requesting the billing
	// address would make DXP look up its country, which fails for an address
	// without one.

	private static final String _NESTED_FIELDS_ORDER = "customFields";

	private static final Log _log = LogFactory.getLog(EntitlementService.class);

	@Autowired
	private CommerceOrderItemService _commerceOrderItemService;

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private EntitlementDefinitionService _entitlementDefinitionService;

	@Autowired
	private KeyedLock _keyedLock;

	@Value(
		"${liferay.one.self.service.trial.customer.license.key.duration.days}"
	)
	private int _selfServiceTrialCustomerLicenseKeyDurationDays;

}