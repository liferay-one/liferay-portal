/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.order.client.custom.field.CustomField;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.headless.commerce.admin.order.client.pagination.Page;
import com.liferay.headless.commerce.admin.order.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.order.client.problem.Problem;
import com.liferay.headless.commerce.admin.order.client.resource.v1_0.OrderItemResource;
import com.liferay.headless.commerce.admin.order.client.resource.v1_0.OrderResource;
import com.liferay.one.model.Contract;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.one.util.ContractUtil;
import com.liferay.one.util.UserAgentUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.math.BigDecimal;

import java.time.Instant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * @author Felipe Veloso
 */
@Component
public class CommerceOrderItemService extends OneBaseService {

	public OrderItem fetchCommerceOrderItem(long commerceOrderItemId)
		throws Exception {

		OrderItemResource orderItemResource = _buildOrderItemResource();

		try {
			return orderItemResource.getOrderItem(commerceOrderItemId);
		}
		catch (Problem.ProblemException problemException) {
			Problem problem = problemException.getProblem();

			if ((problem != null) && isNotFound(problem.getStatus())) {
				return null;
			}

			throw problemException;
		}
	}

	public List<OrderItem> getCommerceOrderItems(long orderId)
		throws Exception {

		List<OrderItem> orderItems = new ArrayList<>();

		OrderItemResource orderItemResource = _buildOrderItemResource();

		int page = 1;

		while (true) {
			Page<OrderItem> orderItemsPage =
				orderItemResource.getOrderIdOrderItemsPage(
					orderId, Pagination.of(page, _PAGE_SIZE));

			orderItems.addAll(orderItemsPage.getItems());

			if (page >= orderItemsPage.getLastPage()) {
				break;
			}

			page++;
		}

		return orderItems;
	}

	public void patchOrderItem(Long orderItemId, OrderItem orderItem)
		throws Exception {

		OrderItemResource orderItemResource = _buildOrderItemResource();

		orderItemResource.patchOrderItem(orderItemId, orderItem);
	}

	public void patchOrderItemCustomFields(
			Map<Long, Map<String, Object>> customFieldValuesMap, Order order)
		throws Exception {

		OrderItem[] orderItems = order.getOrderItems();

		boolean patched = false;

		for (OrderItem orderItem : orderItems) {
			Map<String, Object> customFieldValues = customFieldValuesMap.get(
				orderItem.getId());

			if (customFieldValues == null) {
				continue;
			}

			CustomField[] customFields = CommerceOrderItemUtil.toCustomFields(
				customFieldValues);

			orderItem.setCustomFields(() -> customFields);

			patched = true;
		}

		if (!patched) {
			return;
		}

		patchOrderItems(order, orderItems);
	}

	public void patchOrderItems(Order order, OrderItem[] orderItems)
		throws Exception {

		_patchOrder(null, order, orderItems);
	}

	public void upsertOrderItems(
			List<Contract> contracts, Order order,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems,
			String stageName, boolean unlinkUnmatched)
		throws Exception {

		Map<String, OrderItem> orderItemsMap = new LinkedHashMap<>();

		long orderContractId = 0;

		if (unlinkUnmatched) {
			orderContractId = CommerceOrderUtil.getContractId(order);
		}

		Set<String> salesforceOpportunityLineItemIds = new HashSet<>();

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			salesforceOpportunityLineItemIds.add(
				salesforceOpportunityLineItem.getId());
		}

		boolean subscriptionUpgrade =
			CommerceOrderUtil.isSubscriptionUpgradeOrder(order);

		for (OrderItem orderItem : order.getOrderItems()) {
			if ((orderContractId > 0) &&
				(CommerceOrderItemUtil.getContractId(orderItem) <= 0) &&
				!salesforceOpportunityLineItemIds.contains(
					orderItem.getExternalReferenceCode())) {

				CustomField[] customFields =
					CommerceOrderItemUtil.toCustomFields(
						Map.of("contractId", orderContractId));

				orderItem.setCustomFields(() -> customFields);
			}

			orderItemsMap.put(orderItem.getExternalReferenceCode(), orderItem);
		}

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			orderItemsMap.put(
				salesforceOpportunityLineItem.getId(),
				_toOrderItem(
					contracts, order, salesforceOpportunityLineItem, stageName,
					subscriptionUpgrade, unlinkUnmatched));
		}

		Map<String, Object> orderCustomFields = null;

		if (orderContractId > 0) {
			orderCustomFields = Map.of("contractId", 0L);
		}

		_patchOrder(
			orderCustomFields, order,
			orderItemsMap.values(
			).toArray(
				new OrderItem[0]
			));

		_patchOrderItemMachineTypes(order, salesforceOpportunityLineItems);
	}

	private OrderItemResource _buildOrderItemResource() {
		return OrderItemResource.builder(
		).endpoint(
			getDXPEndpointAddress(), lxcDXPServerProtocol
		).header(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).header(
			HttpHeaders.USER_AGENT,
			UserAgentUtil.getUserAgent(OrderItemResource.class)
		).parameters(
			"nestedFields", "customFields"
		).build();
	}

	private OrderResource _buildOrderResource() {
		return OrderResource.builder(
		).endpoint(
			getDXPEndpointAddress(), lxcDXPServerProtocol
		).header(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).header(
			HttpHeaders.USER_AGENT,
			UserAgentUtil.getUserAgent(OrderResource.class)
		).parameters(
			"nestedFields", "orderItems,orderItems.customFields",
			"orderItems.pageSize", "-1"
		).build();
	}

	private OrderItem _fetchSubscriptionUpgradeOrderItem(
		Order order,
		SalesforceOpportunityLineItem salesforceOpportunityLineItem) {

		OrderItem orderItem = CommerceOrderItemUtil.fetchOrderItem(
			salesforceOpportunityLineItem.getId(), order);

		if (orderItem != null) {
			if (orderItem.getUnitPrice() == null) {
				return null;
			}

			return orderItem;
		}

		if (order.getOrderItems() == null) {
			return null;
		}

		for (OrderItem skuOrderItem : order.getOrderItems()) {
			if (Objects.equals(
					skuOrderItem.getSkuExternalReferenceCode(),
					salesforceOpportunityLineItem.getProduct2Id()) &&
				(skuOrderItem.getUnitPrice() != null)) {

				return skuOrderItem;
			}
		}

		return null;
	}

	private Map<String, Object> _getCustomFieldValues(
		List<Contract> contracts,
		SalesforceOpportunityLineItem salesforceOpportunityLineItem,
		String stageName, boolean unlinkUnmatched) {

		Map<String, Object> customFieldValues = new HashMap<>();

		if (Validator.isNotNull(
				salesforceOpportunityLineItem.getCloudRegion())) {

			customFieldValues.put(
				"cloudRegion", salesforceOpportunityLineItem.getCloudRegion());
		}

		Contract contract = ContractUtil.fetchContract(
			contracts, salesforceOpportunityLineItem.getEndDateInstant(),
			salesforceOpportunityLineItem.getServiceDateInstant());

		if (contract != null) {
			customFieldValues.put("contractId", contract.getId());
		}
		else if (unlinkUnmatched) {
			customFieldValues.put("contractId", 0L);
		}

		customFieldValues.put("customStatus", _getCustomStatus(stageName));

		Instant endDateInstant =
			salesforceOpportunityLineItem.getEndDateInstant();

		if (endDateInstant != null) {
			customFieldValues.put(
				"effectiveEndDate",
				String.valueOf(
					CommerceOrderItemUtil.getEffectiveEndDateInstant(
						endDateInstant,
						salesforceOpportunityLineItem.getProductType())));

			customFieldValues.put("endDate", endDateInstant.toString());
		}

		if (Validator.isNotNull(
				salesforceOpportunityLineItem.getProductType())) {

			customFieldValues.put(
				"orderType", salesforceOpportunityLineItem.getProductType());
		}

		if (salesforceOpportunityLineItem.getNumberOfPods() != null) {
			customFieldValues.put(
				"sizing", salesforceOpportunityLineItem.getNumberOfPods());
		}

		Instant serviceDateInstant =
			salesforceOpportunityLineItem.getServiceDateInstant();

		if (serviceDateInstant != null) {
			customFieldValues.put("startDate", serviceDateInstant.toString());
		}

		return customFieldValues;
	}

	private String _getCustomStatus(String stageName) {
		String customStatus = _stageNameCustomStatuses.get(stageName);

		if (customStatus != null) {
			return customStatus;
		}

		if (_log.isWarnEnabled()) {
			_log.warn(
				"Unable to map stage name " + stageName +
					" to a custom status");
		}

		return "On Hold";
	}

	private void _patchOrder(
			Map<String, Object> customFields, Order order,
			OrderItem[] orderItems)
		throws Exception {

		Order patchedOrder = new Order();

		if (customFields != null) {
			patchedOrder.setCustomFields(() -> customFields);
		}

		patchedOrder.setOrderItems(() -> orderItems);

		OrderResource orderResource = _buildOrderResource();

		Order updatedOrder = orderResource.patchOrder(
			order.getId(), patchedOrder);

		if (customFields != null) {
			Map<String, Object> orderCustomFields = new HashMap<>();

			Map<String, ?> existingCustomFields = order.getCustomFields();

			if (existingCustomFields != null) {
				orderCustomFields.putAll(existingCustomFields);
			}

			orderCustomFields.putAll(customFields);

			order.setCustomFields(() -> orderCustomFields);
		}

		order.setOrderItems(updatedOrder::getOrderItems);
	}

	private void _patchOrderItemMachineTypes(
			Order order,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems)
		throws Exception {

		boolean patched = false;

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			if (Validator.isNull(
					salesforceOpportunityLineItem.getMachineType())) {

				continue;
			}

			String machineType = StringUtil.toLowerCase(
				salesforceOpportunityLineItem.getMachineType(), Locale.ROOT);

			OrderItem orderItem = CommerceOrderItemUtil.fetchOrderItem(
				salesforceOpportunityLineItem.getId(), order);

			Map<String, String> productOptions =
				CommerceOrderItemUtil.getProductOptions(orderItem);

			if (machineType.equals(productOptions.get("machinetype"))) {
				continue;
			}

			String options = CommerceOrderItemUtil.toOptionsJSON(
				"machinetype", orderItem, machineType);

			orderItem.setOptions(() -> options);

			patched = true;
		}

		if (!patched) {
			return;
		}

		patchOrderItems(order, order.getOrderItems());
	}

	private OrderItem _toOrderItem(
		List<Contract> contracts, Order order,
		SalesforceOpportunityLineItem salesforceOpportunityLineItem,
		String stageName, boolean subscriptionUpgrade,
		boolean unlinkUnmatched) {

		OrderItem orderItem = new OrderItem();

		orderItem.setExternalReferenceCode(
			salesforceOpportunityLineItem::getId);
		orderItem.setSkuExternalReferenceCode(
			salesforceOpportunityLineItem::getProduct2Id);

		if (Validator.isNotNull(
				salesforceOpportunityLineItem.getProductName())) {

			Map<String, String> name = Map.of(
				"en_US", salesforceOpportunityLineItem.getProductName());

			orderItem.setName(() -> name);
		}

		if (salesforceOpportunityLineItem.getQuantity() != null) {
			BigDecimal quantity = BigDecimal.valueOf(
				salesforceOpportunityLineItem.getQuantity());

			orderItem.setQuantity(() -> quantity);
		}

		OrderItem subscriptionUpgradeOrderItem = null;

		if (subscriptionUpgrade) {
			subscriptionUpgradeOrderItem = _fetchSubscriptionUpgradeOrderItem(
				order, salesforceOpportunityLineItem);
		}

		if (subscriptionUpgradeOrderItem != null) {
			BigDecimal unitPrice = subscriptionUpgradeOrderItem.getUnitPrice();

			Double quantity = salesforceOpportunityLineItem.getQuantity();

			BigDecimal finalPrice = unitPrice.multiply(
				BigDecimal.valueOf((quantity == null) ? 1 : quantity));

			orderItem.setFinalPrice(() -> finalPrice);

			orderItem.setUnitPrice(() -> unitPrice);
		}
		else {
			if (salesforceOpportunityLineItem.getUnitPrice() != null) {
				BigDecimal unitPrice = BigDecimal.valueOf(
					salesforceOpportunityLineItem.getUnitPrice());

				orderItem.setUnitPrice(() -> unitPrice);
			}

			if (salesforceOpportunityLineItem.getTotalPrice() != null) {
				BigDecimal finalPrice = BigDecimal.valueOf(
					salesforceOpportunityLineItem.getTotalPrice());

				orderItem.setFinalPrice(() -> finalPrice);
			}
		}

		Map<String, Object> customFieldValues = _getCustomFieldValues(
			contracts, salesforceOpportunityLineItem, stageName,
			unlinkUnmatched);

		OrderItem existingOrderItem = CommerceOrderItemUtil.fetchOrderItem(
			salesforceOpportunityLineItem.getId(), order);

		if (existingOrderItem != null) {
			if (CommerceOrderItemUtil.isCanceled(existingOrderItem)) {
				customFieldValues.remove("customStatus");
			}

			if (!CommerceOrderItemUtil.isUpdateEffectiveEndDate(
					existingOrderItem,
					salesforceOpportunityLineItem.getEndDateInstant(),
					salesforceOpportunityLineItem.getProductType())) {

				customFieldValues.remove("effectiveEndDate");
			}
		}

		CustomField[] customFields = CommerceOrderItemUtil.toCustomFields(
			customFieldValues);

		orderItem.setCustomFields(() -> customFields);

		if (existingOrderItem != null) {
			orderItem.setId(existingOrderItem::getId);
		}

		return orderItem;
	}

	private static final int _PAGE_SIZE = 500;

	private static final Log _log = LogFactory.getLog(
		CommerceOrderItemService.class);

	private static final Map<String, String> _stageNameCustomStatuses = Map.of(
		"Closed", "Canceled", "Closed Lost", "Canceled", "Closed Won",
		"Approved", "Disqualified", "Canceled", "Rejected", "Canceled");

}