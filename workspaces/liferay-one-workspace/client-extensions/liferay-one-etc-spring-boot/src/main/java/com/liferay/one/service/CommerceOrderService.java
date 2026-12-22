/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.address.client.dto.v1_0.Country;
import com.liferay.headless.admin.user.client.dto.v1_0.PostalAddress;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Catalog;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Currency;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.channel.client.dto.v1_0.Channel;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.BillingAddress;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.headless.commerce.admin.order.client.pagination.Page;
import com.liferay.headless.commerce.admin.order.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.order.client.problem.Problem;
import com.liferay.headless.commerce.admin.order.client.resource.v1_0.OrderResource;
import com.liferay.one.constants.CommerceCurrencyConstants;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.constants.SkuOptionConstants;
import com.liferay.one.exception.SEOStudioEligibilityException;
import com.liferay.one.model.AccountSupportInfo;
import com.liferay.one.model.Contract;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Project;
import com.liferay.one.model.UsageReport;
import com.liferay.one.salesforce.model.SalesforceOpportunity;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;
import com.liferay.one.salesforce.model.SalesforceProject;
import com.liferay.one.salesforce.model.SalesforceProjectContactRole;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.one.util.CommerceProductUtil;
import com.liferay.one.util.OverageOrderUtil;
import com.liferay.one.util.SupportLanguageUtil;
import com.liferay.one.util.SupportRegionUtil;
import com.liferay.one.util.UserAgentUtil;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Felipe Veloso
 */
@Component
public class CommerceOrderService extends OneBaseService {

	public Order addOverageOrder(
			com.liferay.headless.admin.user.client.dto.v1_0.Account account,
			Contract contract, String contractCurrencyCode,
			String externalReferenceCode, String name, String overageTotals,
			Project project, List<UsageReport> usageReports)
		throws Exception {

		Order existingOrder = fetchOrderByExternalReferenceCode(
			externalReferenceCode);

		if (existingOrder != null) {
			Set<String> orderItemExternalReferenceCodes = new HashSet<>();

			List<OrderItem> orderItems =
				_commerceOrderItemService.getCommerceOrderItems(
					existingOrder.getId());

			for (OrderItem orderItem : orderItems) {
				orderItemExternalReferenceCodes.add(
					orderItem.getExternalReferenceCode());
			}

			List<UsageReport> newUsageReports = new ArrayList<>();

			for (UsageReport usageReport : usageReports) {
				if (orderItemExternalReferenceCodes.contains(
						usageReport.getExternalReferenceCode())) {

					continue;
				}

				newUsageReports.add(usageReport);
			}

			boolean pending = Objects.equals(
				existingOrder.getOrderStatus(),
				CommerceOrderConstants.ORDER_STATUS_PENDING);

			if (newUsageReports.isEmpty()) {
				if (pending) {
					_patchOverageTotals(existingOrder, overageTotals);
				}

				return existingOrder;
			}

			if (!pending) {
				_log.error(
					StringBundler.concat(
						"Unable to add usage reports to overage order ",
						existingOrder.getId(), " because it is not pending"));

				return null;
			}

			if ((contractCurrencyCode != null) &&
				!Objects.equals(
					contractCurrencyCode, existingOrder.getCurrencyCode())) {

				_log.error(
					StringBundler.concat(
						"Unable to add usage reports to overage order ",
						existingOrder.getId(), " because its currency ",
						existingOrder.getCurrencyCode(),
						" is not the contract currency ",
						contractCurrencyCode));

				return null;
			}

			for (UsageReport usageReport : newUsageReports) {
				if (_hasOverageOrderItem(orderItems, usageReport)) {
					_log.error(
						StringBundler.concat(
							"Unable to add usage report ",
							usageReport.getExternalReferenceCode(),
							" to overage order ", existingOrder.getId(),
							" because the order already has SKU ",
							usageReport.getSkuExternalReferenceCode(),
							" for the same month"));

					return null;
				}
			}

			for (UsageReport usageReport : newUsageReports) {
				_commerceOrderItemService.addOrderItem(
					existingOrder.getId(),
					_toOverageOrderItem(contract, usageReport));
			}

			_patchOverageTotals(existingOrder, overageTotals);

			return existingOrder;
		}

		Order order = new Order();

		order.setAccountExternalReferenceCode(
			account::getExternalReferenceCode);
		order.setAccountId(account::getId);

		if (account.getDefaultBillingAddressId() != null) {
			order.setBillingAddressId(account::getDefaultBillingAddressId);
		}

		Channel channel = _commerceChannelService.fetchChannel(
			_commerceChannelExternalReferenceCode);

		order.setChannelId(channel::getId);

		String currencyCode = _getOverageOrderCurrencyCode(
			account.getExternalReferenceCode(), contract, contractCurrencyCode,
			externalReferenceCode);

		order.setCurrencyCode(() -> currencyCode);

		order.setCustomFields(
			() -> _getOverageOrderCustomFields(
				contract, overageTotals, project));

		order.setExternalReferenceCode(() -> externalReferenceCode);
		order.setName(() -> name);

		OrderItem[] orderItems = new OrderItem[usageReports.size()];

		for (int i = 0; i < usageReports.size(); i++) {
			orderItems[i] = _toOverageOrderItem(contract, usageReports.get(i));
		}

		order.setOrderItems(() -> orderItems);

		order.setOrderStatus(() -> CommerceOrderConstants.ORDER_STATUS_PENDING);
		order.setOrderTypeExternalReferenceCode(
			() ->
				CommerceOrderConstants.
					ORDER_TYPE_EXTERNAL_REFERENCE_CODE_SALESFORCE);

		if (account.getDefaultShippingAddressId() != null) {
			order.setShippingAddressId(account::getDefaultShippingAddressId);
		}

		order.setTotal(() -> BigDecimal.ZERO);

		OrderResource orderResource = _buildOrderResource();

		return orderResource.postOrder(order);
	}

	public void calculateTax(long commerceOrderId) throws Exception {
		OrderResource orderResource = _buildOrderResource();

		Order order = orderResource.getOrder(commerceOrderId);

		if (!Objects.equals(
				order.getOrderStatus(),
				CommerceOrderConstants.ORDER_STATUS_OPEN)) {

			return;
		}

		BillingAddress billingAddress = order.getBillingAddress();

		if ((billingAddress == null) ||
			!_isTaxApplicable(order.getAccount(), billingAddress)) {

			return;
		}

		Map<String, String> customFields = _getCustomFields(order);

		BigDecimal subtotalAmount = BigDecimal.valueOf(
			order.getSubtotalAmount());

		BigDecimal taxAmount = subtotalAmount.multiply(
			BigDecimal.valueOf(_TAX_PERCENTAGE));

		BigDecimal total = subtotalAmount.add(taxAmount);

		Order taxedOrder = new Order();

		taxedOrder.setCustomFields(() -> customFields);
		taxedOrder.setTaxAmount(() -> taxAmount);
		taxedOrder.setTotal(() -> total);

		orderResource.patchOrder(commerceOrderId, taxedOrder);

		for (OrderItem orderItem : order.getOrderItems()) {
			BigDecimal finalPrice = orderItem.getFinalPrice();

			OrderItem taxedOrderItem = new OrderItem();

			taxedOrderItem.setFinalPrice(() -> finalPrice);
			taxedOrderItem.setFinalPriceWithTaxAmount(
				() -> finalPrice.add(
					finalPrice.multiply(BigDecimal.valueOf(_TAX_PERCENTAGE))));
			taxedOrderItem.setPriceManuallyAdjusted(() -> true);

			_commerceOrderItemService.patchOrderItem(
				orderItem.getId(), taxedOrderItem);
		}
	}

	public void completeOrder(long orderId, int paymentStatus)
		throws Exception {

		completeOrder(null, orderId, paymentStatus);
	}

	public void completeOrder(
			Map<String, ?> customFields, long orderId, int paymentStatus)
		throws Exception {

		updateOrder(
			customFields, orderId, CommerceOrderConstants.ORDER_STATUS_PENDING);

		updateOrder(
			null, orderId, CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		updateOrder(
			null, orderId, CommerceOrderConstants.ORDER_STATUS_COMPLETED,
			paymentStatus);

		Order order = fetchCommerceOrder(orderId);

		if ((order != null) &&
			Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "AI_HUB")) {

			_provisionAiHub(order);
		}
	}

	public void completeSettledOrder(long orderId) throws Exception {
		completeSettledOrder(fetchCommerceOrder(orderId));
	}

	public void completeSettledOrder(Order order) throws Exception {
		if (order == null) {
			return;
		}

		long orderId = order.getId();

		if (!_inFlightOrderIds.add(orderId)) {
			return;
		}

		try {
			String orderTypeExternalReferenceCode =
				order.getOrderTypeExternalReferenceCode();

			if (CommerceOrderConstants.
					selfServiceTrialOrderTypeExternalReferenceCodes.contains(
						orderTypeExternalReferenceCode)) {

				if (_isCompletableSelfServiceTrialOrder(order)) {
					completeOrder(
						orderId,
						CommerceOrderConstants.
							ORDER_PAYMENT_STATUS_NOT_REQUIRED);
				}

				return;
			}

			if ((orderTypeExternalReferenceCode == null) ||
				!_completableOrderTypeExternalReferenceCodes.contains(
					orderTypeExternalReferenceCode)) {

				if (_log.isDebugEnabled()) {
					_log.debug(
						StringBundler.concat(
							"Unable to complete order ", orderId,
							" because its order type does not complete on ",
							"payment"));
				}

				return;
			}

			Integer paymentStatus = _getSettledPaymentStatus(order);

			if ((paymentStatus == null) || !_isCompletableOrderStatus(order)) {
				return;
			}

			if (Objects.equals(
					orderTypeExternalReferenceCode, "AI_HUB_TOKEN")) {

				_completeAIHubTokenOrder(order, paymentStatus);

				return;
			}

			completeOrder(orderId, paymentStatus);
		}
		finally {
			_inFlightOrderIds.remove(orderId);
		}
	}

	@Scheduled(cron = "0 0 0 * * *")
	public void completeSettledOrders() throws Exception {
		List<Order> orders = new ArrayList<>();

		orders.addAll(
			getOrders(
				StringBundler.concat(
					"(orderStatus/any(x:x eq ",
					CommerceOrderConstants.ORDER_STATUS_PENDING,
					") or orderStatus/any(x:x eq ",
					CommerceOrderConstants.ORDER_STATUS_PROCESSING,
					")) and ((paymentStatus eq ",
					CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED,
					") or (paymentStatus eq ",
					CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED,
					"))")));

		orders.addAll(_getAbandonedSelfServiceTrialOrders());

		for (Order order : orders) {
			try {
				if (Objects.equals(
						order.getOrderTypeExternalReferenceCode(),
						"SEO_STUDIO")) {

					provisionSEOStudio(order);

					continue;
				}

				completeSettledOrder(order.getId());
			}
			catch (Exception exception) {
				_log.error(
					"Unable to complete order " + order.getId(), exception);
			}
		}
	}

	public void createAIHubOpportunity(long orderId) throws Exception {
		Order order = fetchCommerceOrder(orderId);

		if (order == null) {
			throw new IllegalArgumentException(
				"No order exists with ID " + orderId);
		}

		createAIHubOpportunity(order);
	}

	public void createAIHubOpportunity(Order order) throws Exception {
		long orderId = order.getId();

		if (!_inFlightAIHubOpportunityOrderIds.add(orderId)) {
			return;
		}

		try {
			if (!Objects.equals(
					order.getOrderTypeExternalReferenceCode(), "AI_HUB")) {

				throw new IllegalArgumentException(
					"Unsupported order type " +
						order.getOrderTypeExternalReferenceCode());
			}

			if (!_isCompletableOrderStatus(order)) {
				if (_log.isInfoEnabled()) {
					_log.info(
						StringBundler.concat(
							"Skipping the Salesforce opportunity for order ",
							orderId, " with order status ",
							order.getOrderStatus()));
				}

				return;
			}

			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(order);

			Map<String, String> pendingCustomFields = new HashMap<>();

			if (_normalizeAIHubOrderMetadata(order, orderMetadataJSONObject)) {
				pendingCustomFields.put(
					"order-metadata", orderMetadataJSONObject.toString());

				// The Salesforce opportunity reads the order metadata from the
				// order, so the order must hold the normalized AI Hub region

				Map<String, Object> customFields = new HashMap<>(
					(Map<String, Object>)order.getCustomFields());

				customFields.put(
					"order-metadata", orderMetadataJSONObject.toString());

				order.setCustomFields(() -> customFields);
			}

			String salesforceProjectId = orderMetadataJSONObject.optString(
				"salesforceProjectId");

			String projectName = _getProjectName(order, salesforceProjectId);

			Map<String, String> orderCustomFields =
				(Map<String, String>)order.getCustomFields();

			if (Validator.isNotNull(projectName) &&
				((orderCustomFields == null) ||
				 !Objects.equals(
					 orderCustomFields.get("projectName"), projectName))) {

				pendingCustomFields.put("projectName", projectName);
			}

			if (!pendingCustomFields.isEmpty()) {
				patchOrderCustomFields(orderId, pendingCustomFields);
			}

			if (!_createSalesforceOpportunity(order, orderMetadataJSONObject)) {
				return;
			}

			Map<String, Object> customFields = new HashMap<>();

			long contractEntityId = orderMetadataJSONObject.optLong(
				"contractEntityId");

			if (contractEntityId > 0) {
				customFields.put("contractId", contractEntityId);
			}

			customFields.put(
				"order-metadata", orderMetadataJSONObject.toString());
			customFields.put("salesforceProjectId", salesforceProjectId);

			updateOrder(
				customFields, orderId,
				CommerceOrderConstants.ORDER_STATUS_PROCESSING);
		}
		finally {
			_inFlightAIHubOpportunityOrderIds.remove(orderId);
		}
	}

	public void createSubscriptionUpgradeOpportunity(
			LocalDate endLocalDate, long orderId, LocalDate startLocalDate)
		throws Exception {

		Order order = fetchCommerceOrder(orderId);

		if (order == null) {
			throw new IllegalArgumentException(
				"No order exists with ID " + orderId);
		}

		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		String salesforceOpportunityId = orderMetadataJSONObject.optString(
			"salesforceOpportunityId");

		if (Validator.isNotNull(salesforceOpportunityId)) {
			_patchOrderExternalReferenceCode(order, salesforceOpportunityId);

			return;
		}

		JSONObject salesforceOpportunityJSONObject = _postSalesforceOpportunity(
			endLocalDate, "Subscription", order, startLocalDate, true);

		JSONObject dataJSONObject =
			salesforceOpportunityJSONObject.getJSONObject("data");

		salesforceOpportunityId = dataJSONObject.getString("opportunityId");

		orderMetadataJSONObject.put(
			"salesforceOpportunityId", salesforceOpportunityId);

		patchOrderCustomFields(
			orderId,
			Map.of("order-metadata", orderMetadataJSONObject.toString()));

		_patchOrderExternalReferenceCode(order, salesforceOpportunityId);

		_patchOrderItemExternalReferenceCodes(dataJSONObject, order);
	}

	public void dispatchOrderUpdate(long orderId) throws Exception {
		Order order = fetchCommerceOrder(orderId);

		if (order == null) {
			return;
		}

		_assignDefaultCurrency(order);

		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		if (orderMetadataJSONObject.has("subscriptionUpgradeKey")) {
			if (Objects.equals(
					order.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_PENDING)) {

				_subscriptionUpgradeOrderService.
					processSubscriptionUpgradeOrder(order);
			}

			return;
		}

		_sendInvoiceNotification(order);

		if (OverageOrderUtil.isOverageOrder(order)) {
			if (Objects.equals(
					order.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_CANCELLED)) {

				_updateUsageReportsReviewStatus(
					orderId, UsageReportService.REVIEW_STATUS_COMPLETED);
			}
			else if (Objects.equals(
						order.getOrderStatus(),
						CommerceOrderConstants.ORDER_STATUS_COMPLETED)) {

				_updateUsageReportsReviewStatus(
					orderId, UsageReportService.REVIEW_STATUS_APPROVED);
			}
			else if (Objects.equals(
						order.getOrderStatus(),
						CommerceOrderConstants.ORDER_STATUS_PROCESSING)) {

				try {
					_createOverageOpportunity(order);
				}
				catch (Exception exception) {
					_log.error(
						"Unable to create a Salesforce opportunity for order " +
							orderId,
						exception);
				}
			}

			return;
		}

		if (Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "AI_HUB")) {

			if (Objects.equals(
					order.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_PENDING)) {

				try {
					createAIHubOpportunity(order);
				}
				catch (Exception exception) {
					_log.error(
						"Unable to create a Salesforce opportunity for order " +
							orderId,
						exception);
				}
			}

			return;
		}

		if (Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "SEO_STUDIO")) {

			provisionSEOStudio(order);

			return;
		}

		completeSettledOrder(order);
	}

	public String fetchAccountPlacedOrder(long accountId, long placedOrderId)
		throws Exception {

		String response = null;

		try {
			response = get(
				getAuthorization(),
				UriComponentsBuilder.fromPath(
					"/o/headless-commerce-delivery-order/v1.0/placed-orders" +
						"/{placedOrderId}"
				).queryParam(
					"nestedFields", "placedOrderItems"
				).queryParam(
					"placedOrderItems.pageSize",
					_PLACED_ORDER_ITEMS_PAGE_SIZE_ALL
				).buildAndExpand(
					placedOrderId
				).toUri());
		}
		catch (WebClientResponseException webClientResponseException) {
			int statusCode = webClientResponseException.getStatusCode(
			).value();

			if (statusCode == HttpStatus.NOT_FOUND.value()) {
				return null;
			}

			throw webClientResponseException;
		}

		JSONObject jsonObject = new JSONObject(response);

		if (jsonObject.optLong("accountId") != accountId) {
			return null;
		}

		return response;
	}

	public Order fetchCommerceOrder(long commerceOrderId) throws Exception {
		return fetchCommerceOrder(commerceOrderId, _NESTED_FIELDS_ORDER);
	}

	public Order fetchCommerceOrder(long commerceOrderId, String nestedFields)
		throws Exception {

		OrderResource orderResource = _buildOrderResource(nestedFields);

		try {
			return orderResource.getOrder(commerceOrderId);
		}
		catch (Problem.ProblemException problemException) {
			Problem problem = problemException.getProblem();

			if ((problem != null) && isNotFound(problem.getStatus())) {
				return null;
			}

			throw problemException;
		}
	}

	public String fetchContractCurrencyCode(Contract contract)
		throws Exception {

		if ((contract == null) ||
			Validator.isNull(contract.getOpportunityId())) {

			return null;
		}

		Order order = fetchOrderByExternalReferenceCode(
			contract.getOpportunityId());

		if ((order == null) || Validator.isNull(order.getCurrencyCode())) {
			return null;
		}

		return order.getCurrencyCode();
	}

	public Order fetchOrderByExternalReferenceCode(String externalReferenceCode)
		throws Exception {

		OrderResource orderResource = _buildOrderResource();

		try {
			return orderResource.getOrderByExternalReferenceCode(
				externalReferenceCode);
		}
		catch (Problem.ProblemException problemException) {
			Problem problem = problemException.getProblem();

			if ((problem != null) && isNotFound(problem.getStatus())) {
				return null;
			}

			throw problemException;
		}
	}

	public Map<Long, String> getAccountOrderDates(long accountId)
		throws Exception {

		Map<Long, String> orderDates = new TreeMap<>();

		OrderResource orderResource = OrderResource.builder(
		).endpoint(
			getDXPEndpointAddress(), lxcDXPServerProtocol
		).header(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).header(
			HttpHeaders.USER_AGENT,
			UserAgentUtil.getUserAgent(OrderResource.class)
		).parameters(
			"fields", _FIELDS_ORDER_DATES
		).build();

		int page = 1;

		while (true) {
			Page<Order> ordersPage = orderResource.getOrdersPage(
				null, "accountId/any(x:x eq " + accountId + ")",
				Pagination.of(page, _PAGE_SIZE), null);

			for (Order order : ordersPage.getItems()) {
				Date orderDate = order.getOrderDate();

				if (orderDate == null) {
					continue;
				}

				orderDates.put(
					order.getId(),
					DateTimeFormatter.ISO_INSTANT.format(
						orderDate.toInstant()));
			}

			if (page >= ordersPage.getLastPage()) {
				break;
			}

			page++;
		}

		return orderDates;
	}

	public List<OrderItem> getAccountOrderItems(long accountId)
		throws Exception {

		OrderResource orderResource = OrderResource.builder(
		).endpoint(
			getDXPEndpointAddress(), lxcDXPServerProtocol
		).header(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).header(
			HttpHeaders.USER_AGENT,
			UserAgentUtil.getUserAgent(OrderResource.class)
		).parameters(
			"fields", _FIELDS_ORDER_ITEMS, "nestedFields", "orderItems"
		).build();

		List<OrderItem> orderItems = new ArrayList<>();

		int page = 1;

		while (true) {
			Page<Order> ordersPage = orderResource.getOrdersPage(
				null, "accountId/any(x:x eq " + accountId + ")",
				Pagination.of(page, _PAGE_SIZE), null);

			for (Order order : ordersPage.getItems()) {
				if (order.getOrderItems() == null) {
					continue;
				}

				Collections.addAll(orderItems, order.getOrderItems());
			}

			if (page >= ordersPage.getLastPage()) {
				break;
			}

			page++;
		}

		return orderItems;
	}

	public List<Order> getAccountOrders(long accountId) throws Exception {
		OrderResource orderResource = _buildOrderResource();

		List<Order> orders = new ArrayList<>();

		int page = 1;

		while (true) {
			Page<Order> ordersPage = orderResource.getOrdersPage(
				null, "accountId/any(x:x eq " + accountId + ")",
				Pagination.of(page, _PAGE_SIZE), null);

			orders.addAll(ordersPage.getItems());

			if (page >= ordersPage.getLastPage()) {
				break;
			}

			page++;
		}

		return orders;
	}

	public String getAccountPlacedOrders(
			long accountId, long channelId,
			String orderTypeExternalReferenceCode, int page, int pageSize,
			String restrictFields)
		throws Exception {

		UriComponentsBuilder uriComponentsBuilder =
			UriComponentsBuilder.fromPath(
				"/o/headless-commerce-delivery-order/v1.0/channels" +
					"/{channelId}/accounts/{accountId}/placed-orders"
			).queryParam(
				"nestedFields", "placedOrderItems"
			).queryParam(
				"page", page
			).queryParam(
				"pageSize", pageSize
			).queryParam(
				"placedOrderItems.pageSize", _PLACED_ORDER_ITEMS_PAGE_SIZE_ALL
			).queryParam(
				"sort", "createDate:desc"
			);

		if (Validator.isNotNull(orderTypeExternalReferenceCode)) {
			uriComponentsBuilder.queryParam(
				"filter",
				"orderTypeExternalReferenceCode eq '" +
					escapeODataString(orderTypeExternalReferenceCode) + "'");
		}

		if (Validator.isNotNull(restrictFields)) {
			uriComponentsBuilder.queryParam("restrictFields", restrictFields);
		}

		return get(
			getAuthorization(),
			uriComponentsBuilder.buildAndExpand(
				channelId, accountId
			).toUri());
	}

	public AccountSupportInfo getAccountSupportInfo(
			long accountId, Long defaultBillingAddressId)
		throws Exception {

		String opportunitySoldBy = _getOpportunitySoldBy(accountId);
		String addressCountry = _getAddressCountry(defaultBillingAddressId);

		return new AccountSupportInfo(
			SupportLanguageUtil.getLanguage(opportunitySoldBy, addressCountry),
			SupportRegionUtil.getSupportRegion(
				opportunitySoldBy, addressCountry));
	}

	public Order getCommerceOrder(long commerceOrderId) throws Exception {
		OrderResource orderResource = _buildOrderResource();

		return orderResource.getOrder(commerceOrderId);
	}

	public List<Order> getLatestOrders(String filterString, int maxCount)
		throws Exception {

		return _getOrders(
			filterString, maxCount, _NESTED_FIELDS_ORDER, "createDate:desc");
	}

	public List<Order> getOrders(String filterString) throws Exception {
		return getOrders(filterString, _NESTED_FIELDS_ORDER);
	}

	public List<Order> getOrders(String filterString, String nestedFields)
		throws Exception {

		return _getOrders(filterString, Integer.MAX_VALUE, nestedFields, null);
	}

	@Async
	@EventListener(ApplicationReadyEvent.class)
	public void onApplicationReady() {
		try {
			completeSettledOrders();
		}
		catch (Exception exception) {
			_log.error(
				"Unable to complete settled orders on application startup",
				exception);
		}
	}

	public void patchOrder(Order order, long orderId) throws Exception {
		OrderResource orderResource = _buildOrderResource();

		orderResource.patchOrder(orderId, order);
	}

	public void patchOrderCustomFields(
			long commerceOrderId, Map<String, ?> customFields)
		throws Exception {

		OrderResource orderResource = _buildOrderResource();

		Order order = new Order();

		order.setCustomFields(() -> customFields);

		orderResource.patchOrder(commerceOrderId, order);
	}

	public void patchOrderExternalReferenceCode(
			long orderId, String externalReferenceCode)
		throws Exception {

		OrderResource orderResource = _buildOrderResource();

		Order order = new Order();

		order.setExternalReferenceCode(() -> externalReferenceCode);

		orderResource.patchOrder(orderId, order);
	}

	public void provisionSEOStudio(Order order) throws Exception {
		long orderId = order.getId();

		if (!_inFlightOrderIds.add(orderId)) {
			return;
		}

		try {
			Integer paymentStatus = _getSettledPaymentStatus(order);

			if (paymentStatus == null) {
				return;
			}

			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(order);

			if (orderMetadataJSONObject.has("seoStudio")) {
				if (!_isCompletableOrderStatus(order)) {
					return;
				}

				if (_log.isInfoEnabled()) {
					_log.info(
						"Completing order " + orderId +
							" because it was already provisioned");
				}

				completeOrder(orderId, paymentStatus);

				return;
			}

			if (!Objects.equals(
					order.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_PENDING)) {

				return;
			}

			JSONObject aiHubOrderMetadataJSONObject = null;
			Map<String, String> customFields = new HashMap<>();
			JSONObject provisionJSONObject = null;

			try {
				Project project = _getSEOStudioProject(
					order, orderMetadataJSONObject);

				if (Validator.isNotNull(project.getName())) {
					customFields.put("projectName", project.getName());
				}

				aiHubOrderMetadataJSONObject = _getAIHubOrderMetadataJSONObject(
					order,
					orderMetadataJSONObject.getString("salesforceProjectId"));

				provisionJSONObject = _getSEOStudioProvisionJSONObject(
					aiHubOrderMetadataJSONObject, order,
					orderMetadataJSONObject);
			}
			catch (SEOStudioEligibilityException
						seoStudioEligibilityException) {

				if (_log.isWarnEnabled()) {
					_log.warn(
						"Unable to provision AEO and SEO Studio for order " +
							orderId,
						seoStudioEligibilityException);
				}

				customFields.put(
					"order-metadata",
					orderMetadataJSONObject.put(
						"seoStudioError",
						seoStudioEligibilityException.getMessage()
					).toString());

				updateOrder(
					customFields, orderId,
					CommerceOrderConstants.ORDER_STATUS_CANCELLED);

				return;
			}

			String aiHubRegion = null;

			try {
				aiHubRegion = _getAIHubRegion(
					aiHubOrderMetadataJSONObject.optString("aiHubRegion"));

				// Fails when the region has no AI Hub home page URL

				_aiHubService.getAIHubURL(aiHubRegion);
			}
			catch (IllegalArgumentException | IllegalStateException exception) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to provision AEO and SEO Studio for order ",
							orderId, " in the region of its AI Hub so it ",
							"stays pending until the next run"),
						exception);
				}

				return;
			}

			JSONObject aiHubJSONObject = _aiHubService.patchProvisioning(
				aiHubRegion,
				orderMetadataJSONObject.getString("salesforceProjectId"),
				provisionJSONObject);

			if (aiHubJSONObject == null) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to provision AEO and SEO Studio for order ",
							orderId,
							" so it stays pending until the next run"));
				}

				return;
			}

			customFields.put(
				"order-metadata",
				orderMetadataJSONObject.put(
					"aiHubRegion", aiHubRegion
				).put(
					"seoStudio", aiHubJSONObject
				).toString());

			completeOrder(customFields, orderId, paymentStatus);
		}
		finally {
			_inFlightOrderIds.remove(orderId);
		}
	}

	/**
	 * Writes the AI Hub provisioning data of an AI Hub sale that started in
	 * Salesforce, so that completing the order provisions the AI Hub tenant.
	 * The checkout writes the same data for a purchase in One, so an order
	 * that already has an AI Hub form keeps it.
	 *
	 * <p>
	 * The Salesforce opportunity ID is always written, which stops the order
	 * update from creating a second opportunity for the same sale. The AI Hub
	 * form is written only when the project, the AI Hub account name, and the
	 * administrator are known, because the provisioning cannot create a tenant
	 * of the right project without them.
	 * </p>
	 *
	 * <p>
	 * The AI Hub form always has an AI Hub region. A missing or unsupported
	 * region is written as the US region. An order that already has an AI Hub
	 * form keeps the region of its checkout, and gets the region only when its
	 * form has none. A warning is added only when this update writes the US
	 * region because the region is missing or unsupported.
	 * </p>
	 *
	 * @return <code>true</code> when the order has an AI Hub form after the
	 *         update
	 */
	public boolean updateAIHubOrderMetadata(
			String aiHubAccountName, String aiHubRegion, long orderId,
			SalesforceOpportunity salesforceOpportunity,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems,
			SalesforceProjectContactRole salesforceProjectContactRole,
			List<String> warningMessages)
		throws Exception {

		Order order = fetchCommerceOrder(orderId);

		if ((order == null) ||
			!Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "AI_HUB")) {

			return false;
		}

		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		String normalizedAIHubRegion = _aiHubService.getAIHubRegion(
			aiHubRegion);

		boolean defaultAIHubRegion = false;

		if (normalizedAIHubRegion == null) {
			defaultAIHubRegion = true;
			normalizedAIHubRegion = EnvironmentConstants.AI_HUB_REGION_US;
		}

		JSONObject aiHubFormJSONObject = orderMetadataJSONObject.optJSONObject(
			"aiHubForm");

		if (aiHubFormJSONObject != null) {
			String aiHubFormAIHubRegion = aiHubFormJSONObject.optString(
				"aiHubRegion");

			if (Validator.isNull(aiHubFormAIHubRegion)) {
				aiHubFormJSONObject.put("aiHubRegion", normalizedAIHubRegion);

				if (defaultAIHubRegion) {
					_addAIHubRegionWarning(
						salesforceOpportunity, warningMessages);
				}

				patchOrderCustomFields(
					orderId,
					Map.of(
						"order-metadata", orderMetadataJSONObject.toString()));
			}
			else if (Validator.isNotNull(aiHubRegion) &&
					 !Objects.equals(
						 aiHubFormAIHubRegion, normalizedAIHubRegion) &&
					 _log.isWarnEnabled()) {

				_log.warn(
					StringBundler.concat(
						"Order ", orderId, " keeps the AI Hub region ",
						aiHubFormAIHubRegion, " of its checkout and ignores ",
						"the AI Hub region ", aiHubRegion,
						" of its Salesforce project"));
			}

			return true;
		}

		String projectId = salesforceOpportunity.getProjectId();

		if ((salesforceProjectContactRole != null) &&
			Validator.isNotNull(aiHubAccountName) &&
			Validator.isNotNull(projectId)) {

			aiHubFormJSONObject = new JSONObject(
			).put(
				"administratorEmailAddress",
				salesforceProjectContactRole.getEmailAddress()
			).put(
				"aiHubAccountName", aiHubAccountName
			).put(
				"aiHubRegion", normalizedAIHubRegion
			).put(
				"salesforceProjectId", projectId
			);

			if (defaultAIHubRegion) {
				_addAIHubRegionWarning(salesforceOpportunity, warningMessages);
			}

			if (Validator.isNotNull(
					salesforceProjectContactRole.getFirstName())) {

				aiHubFormJSONObject.put(
					"administratorFirstName",
					salesforceProjectContactRole.getFirstName());
			}

			if (Validator.isNotNull(
					salesforceProjectContactRole.getLastName())) {

				aiHubFormJSONObject.put(
					"administratorLastName",
					salesforceProjectContactRole.getLastName());
			}

			orderMetadataJSONObject.put("aiHubForm", aiHubFormJSONObject);
		}

		orderMetadataJSONObject.put(
			"salesforceOpportunityId", salesforceOpportunity.getId());

		if (Validator.isNotNull(projectId)) {
			orderMetadataJSONObject.put("salesforceProjectId", projectId);
		}

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			String aiHubTier = _commerceSkuService.fetchAIHubTier(
				salesforceOpportunityLineItem.getProduct2Id());

			if (aiHubTier != null) {
				orderMetadataJSONObject.put("tier", aiHubTier);

				break;
			}
		}

		patchOrderCustomFields(
			orderId,
			Map.of("order-metadata", orderMetadataJSONObject.toString()));

		return orderMetadataJSONObject.has("aiHubForm");
	}

	public void updateOrder(
			Map<String, ?> customFields, long orderId, int orderStatus)
		throws Exception {

		OrderResource orderResource = _buildOrderResource();

		Order order = new Order();

		order.setCustomFields(() -> customFields);
		order.setOrderStatus(() -> orderStatus);

		orderResource.patchOrder(orderId, order);
	}

	public void updateOrder(
			Map<String, ?> customFields, long orderId, int orderStatus,
			int paymentStatus)
		throws Exception {

		OrderResource orderResource = _buildOrderResource();

		Order order = new Order();

		order.setCustomFields(() -> customFields);
		order.setOrderStatus(() -> orderStatus);
		order.setPaymentStatus(() -> paymentStatus);

		orderResource.patchOrder(orderId, order);
	}

	public Order upsertOrder(
			com.liferay.headless.admin.user.client.dto.v1_0.Account account,
			String currencyCode, SalesforceOpportunity salesforceOpportunity,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems,
			SalesforceProject salesforceProject)
		throws Exception {

		return upsertOrder(
			account, currencyCode, salesforceOpportunity.getId(),
			salesforceOpportunity.getProjectId(), salesforceOpportunity,
			salesforceOpportunityLineItems, salesforceProject);
	}

	public Order upsertOrder(
			com.liferay.headless.admin.user.client.dto.v1_0.Account account,
			String currencyCode, String externalReferenceCode,
			String projectExternalReferenceCode,
			SalesforceOpportunity salesforceOpportunity,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems,
			SalesforceProject salesforceProject)
		throws Exception {

		Order order = new Order();

		order.setAccountExternalReferenceCode(
			account::getExternalReferenceCode);
		order.setAccountId(account::getId);

		Channel channel = _commerceChannelService.fetchChannel(
			_commerceChannelExternalReferenceCode);

		order.setChannelId(channel::getId);

		order.setExternalReferenceCode(() -> externalReferenceCode);

		if (account.getDefaultBillingAddressId() != null) {
			order.setBillingAddressId(account::getDefaultBillingAddressId);
		}

		if (account.getDefaultShippingAddressId() != null) {
			order.setShippingAddressId(account::getDefaultShippingAddressId);
		}

		order.setCurrencyCode(() -> currencyCode);

		BigDecimal total = _getTotal(salesforceOpportunityLineItems);

		if (total != null) {
			order.setTotal(() -> total);
		}

		UserAccount userAccount = null;

		if (Validator.isNotNull(salesforceOpportunity.getOwnerEmailAddress())) {
			userAccount = _userAccountService.fetchUserAccountByEmailAddress(
				salesforceOpportunity.getOwnerEmailAddress());
		}

		if (userAccount != null) {
			order.setCreatorEmailAddress(
				salesforceOpportunity::getOwnerEmailAddress);
		}

		Map<String, Object> customFields = _getCustomFields(
			projectExternalReferenceCode, salesforceOpportunity,
			salesforceProject);

		order.setCustomFields(() -> customFields);

		Order existingOrder = fetchOrderByExternalReferenceCode(
			externalReferenceCode);

		if (!OverageOrderUtil.isOverageOrder(existingOrder)) {
			String orderTypeExternalReferenceCode =
				_getOrderTypeExternalReferenceCode(
					externalReferenceCode, salesforceOpportunityLineItems);

			if (orderTypeExternalReferenceCode != null) {
				order.setOrderTypeExternalReferenceCode(
					() -> orderTypeExternalReferenceCode);
			}
			else if (existingOrder == null) {
				order.setOrderTypeExternalReferenceCode(
					() ->
						CommerceOrderConstants.
							ORDER_TYPE_EXTERNAL_REFERENCE_CODE_SALESFORCE);
			}
		}

		return _upsertOrder(existingOrder, order);
	}

	public Order upsertProjectEntitlementOrder(
			String externalReferenceCode, String projectExternalReferenceCode,
			Order sourceOrder)
		throws Exception {

		Project project = _projectService.fetchProject(
			projectExternalReferenceCode);

		if (project == null) {
			throw new Exception(
				StringBundler.concat(
					"Unable to find project ", projectExternalReferenceCode,
					" for order ", externalReferenceCode));
		}

		Order order = new Order();

		order.setAccountExternalReferenceCode(
			sourceOrder::getAccountExternalReferenceCode);
		order.setAccountId(sourceOrder::getAccountId);

		if (sourceOrder.getBillingAddressId() != null) {
			order.setBillingAddressId(sourceOrder::getBillingAddressId);
		}

		order.setChannelId(sourceOrder::getChannelId);
		order.setCurrencyCode(sourceOrder::getCurrencyCode);
		order.setExternalReferenceCode(() -> externalReferenceCode);

		if (sourceOrder.getShippingAddressId() != null) {
			order.setShippingAddressId(sourceOrder::getShippingAddressId);
		}

		Map<String, Object> customFields = new HashMap<>();

		Map<String, Object> sourceCustomFields =
			(Map<String, Object>)sourceOrder.getCustomFields();

		if (sourceCustomFields != null) {
			customFields.putAll(sourceCustomFields);
		}

		customFields.put("projectName", project.getName());
		customFields.put(
			"salesforceOpportunityId", sourceOrder.getExternalReferenceCode());
		customFields.put("salesforceProjectId", projectExternalReferenceCode);

		order.setCustomFields(() -> customFields);

		Order existingOrder = fetchOrderByExternalReferenceCode(
			externalReferenceCode);

		if (existingOrder == null) {
			order.setOrderTypeExternalReferenceCode(
				() ->
					CommerceOrderConstants.
						ORDER_TYPE_EXTERNAL_REFERENCE_CODE_SALESFORCE);
		}

		return _upsertOrder(existingOrder, order);
	}

	private void _addAIHubRegionWarning(
		SalesforceOpportunity salesforceOpportunity,
		List<String> warningMessages) {

		String warningMessage = StringBundler.concat(
			"Opportunity ", salesforceOpportunity.getId(),
			" has no valid AI Hub region, so AI Hub uses the US region");

		warningMessages.add(warningMessage);

		if (_log.isWarnEnabled()) {
			_log.warn(warningMessage);
		}
	}

	private void _assignDefaultCurrency(Order order) throws Exception {
		com.liferay.headless.admin.user.client.dto.v1_0.Account account =
			_accountService.fetchAccount(order.getAccountId());

		if (account == null) {
			return;
		}

		String countryName = null;

		Long defaultBillingAddressId = account.getDefaultBillingAddressId();

		if (Validator.isNotNull(defaultBillingAddressId)) {
			PostalAddress postalAddress =
				_postalAddressService.getPostalAddress(defaultBillingAddressId);

			countryName = postalAddress.getAddressCountry();
		}

		if (Validator.isNull(countryName)) {
			BillingAddress billingAddress = order.getBillingAddress();

			if ((billingAddress != null) &&
				Validator.isNotNull(billingAddress.getCountryISOCode())) {

				Country country = _countryService.getCountryByA2(
					billingAddress.getCountryISOCode());

				if (country != null) {
					countryName = CommerceOrderUtil.getDefaultLocale(
						country.getTitle_i18n());
				}
			}
		}

		if (Validator.isNull(countryName)) {
			if (_log.isInfoEnabled()) {
				_log.info(
					"Billing address or country name is missing for account: " +
						account.getExternalReferenceCode());
			}

			return;
		}

		_commerceAccountCurrencyService.assignDefaultCurrency(
			account, countryName);
	}

	private OrderResource _buildOrderResource() {
		return _buildOrderResource(_NESTED_FIELDS_ORDER);
	}

	private OrderResource _buildOrderResource(String nestedFields) {
		return OrderResource.builder(
		).endpoint(
			getDXPEndpointAddress(), lxcDXPServerProtocol
		).header(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).header(
			HttpHeaders.USER_AGENT,
			UserAgentUtil.getUserAgent(OrderResource.class)
		).parameters(
			"nestedFields", nestedFields, "orderItems.pageSize", "-1"
		).build();
	}

	private void _changeAIHubTier(
		Order order, JSONObject orderMetadataJSONObject) {

		long orderId = order.getId();

		if (orderMetadataJSONObject.has("aiHubTierChangeDate")) {
			if (_log.isInfoEnabled()) {
				_log.info(
					"Skipping the AI Hub tier change of order " + orderId +
						" because it already changed the tier");
			}

			return;
		}

		String salesforceProjectId = orderMetadataJSONObject.optString(
			"salesforceProjectId");
		String tier = orderMetadataJSONObject.optString("tier");

		try {
			if (Validator.isNull(salesforceProjectId)) {
				throw new IllegalStateException(
					"Order " + orderId + " has no Salesforce project ID");
			}

			if (!Objects.equals(tier, SkuOptionConstants.AI_HUB_TIER_STUDIO)) {
				throw new IllegalStateException(
					StringBundler.concat(
						"Order ", orderId, " has the AI Hub tier \"", tier,
						"\" and not \"", SkuOptionConstants.AI_HUB_TIER_STUDIO,
						"\""));
			}

			JSONObject aiHubOrderMetadataJSONObject =
				_getAIHubOrderMetadataJSONObject(order, salesforceProjectId);

			if (aiHubOrderMetadataJSONObject == null) {
				throw new IllegalStateException(
					"No AI Hub exists for project " + salesforceProjectId);
			}

			JSONObject aiHubJSONObject = _aiHubService.patchProvisioningTier(
				_getAIHubRegion(
					aiHubOrderMetadataJSONObject.optString("aiHubRegion")),
				salesforceProjectId, tier);

			String aiHubTier = aiHubJSONObject.optString("tier");

			if (Validator.isNotNull(aiHubTier) &&
				!Objects.equals(aiHubTier, tier)) {

				throw new IllegalStateException(
					StringBundler.concat(
						"AI Hub set the tier of project ", salesforceProjectId,
						" to \"", aiHubTier, "\" and not \"", tier, "\""));
			}
		}
		catch (Exception exception) {
			_log.error(
				"Unable to change the AI Hub tier of order " + orderId,
				exception);

			_provisioningIssueService.
				addSubscriptionUpgradeTierChangeErrorIssue(
					exception, orderId, salesforceProjectId);

			return;
		}

		try {
			patchOrderCustomFields(
				orderId,
				Map.of(
					"order-metadata",
					orderMetadataJSONObject.put(
						"aiHubTierChangeDate",
						Instant.now(
						).toString()
					).toString()));
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to record the AI Hub tier change of order ",
					orderId, " after AI Hub set the tier of project ",
					salesforceProjectId, " to ", tier),
				exception);
		}
	}

	private void _completeAIHubTokenOrder(Order order, int paymentStatus)
		throws Exception {

		long orderId = order.getId();

		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		if (!orderMetadataJSONObject.has("aiHubQuotaBlockSize")) {
			Environment environment = _getAIHubEnvironment(
				order,
				orderMetadataJSONObject.optString("salesforceProjectId"));

			Long quotaBlockSize = _getAIHubQuotaBlockSize(order);

			if (quotaBlockSize == null) {
				return;
			}

			_aiHubService.purchaseQuotaPrepaidBlock(
				GetterUtil.getLong(environment.getExternalEnvironmentId()),
				environment.getRegion(),
				new JSONObject(
				).put(
					"size", quotaBlockSize
				).put(
					"transactionId", orderId
				));

			orderMetadataJSONObject.put("aiHubQuotaBlockSize", quotaBlockSize);

			patchOrderCustomFields(
				orderId,
				Map.of("order-metadata", orderMetadataJSONObject.toString()));
		}

		if (_createSalesforceOpportunity(order, orderMetadataJSONObject)) {
			patchOrderCustomFields(
				orderId,
				Map.of("order-metadata", orderMetadataJSONObject.toString()));
		}

		completeOrder(orderId, paymentStatus);
	}

	private void _createOverageOpportunity(Order order) throws Exception {
		long orderId = order.getId();

		if (!_inFlightOrderIds.add(orderId)) {
			return;
		}

		try {
			Map<String, String> customFields =
				(Map<String, String>)order.getCustomFields();

			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(order);

			String salesforceOpportunityId = customFields.get(
				"salesforceOpportunityId");

			if (Validator.isNull(salesforceOpportunityId)) {
				salesforceOpportunityId = orderMetadataJSONObject.optString(
					"salesforceOpportunityId");

				if (Validator.isNotNull(salesforceOpportunityId)) {
					patchOrderCustomFields(
						orderId,
						Map.of(
							"salesforceOpportunityId",
							salesforceOpportunityId));
				}
			}

			if (Validator.isNotNull(salesforceOpportunityId)) {
				_patchOrderExternalReferenceCode(
					order, salesforceOpportunityId);

				_updateUsageReportsReviewStatus(
					orderId, UsageReportService.REVIEW_STATUS_APPROVED);

				return;
			}

			if (Validator.isNull(
					orderMetadataJSONObject.optString("salesforceProjectId"))) {

				_log.error(
					StringBundler.concat(
						"Unable to create a Salesforce opportunity for ",
						"overage order ", orderId));

				return;
			}

			JSONObject salesforceOpportunityJSONObject =
				_postSalesforceOpportunity(
					null, "Subscription", order, null, false);

			if (salesforceOpportunityJSONObject == null) {
				throw new IllegalStateException(
					"Unable to create a Salesforce opportunity for order " +
						orderId);
			}

			JSONObject dataJSONObject =
				salesforceOpportunityJSONObject.getJSONObject("data");

			salesforceOpportunityId = dataJSONObject.getString("opportunityId");

			orderMetadataJSONObject.put(
				"salesforceOpportunityId", salesforceOpportunityId);

			patchOrderCustomFields(
				orderId,
				HashMapBuilder.put(
					"order-metadata", orderMetadataJSONObject.toString()
				).put(
					"salesforceOpportunityId", salesforceOpportunityId
				).build());

			_patchOrderExternalReferenceCode(order, salesforceOpportunityId);

			_updateUsageReportsReviewStatus(
				orderId, UsageReportService.REVIEW_STATUS_APPROVED);
		}
		finally {
			_inFlightOrderIds.remove(orderId);
		}
	}

	private boolean _createSalesforceOpportunity(
			Order order, JSONObject orderMetadataJSONObject)
		throws Exception {

		long orderId = order.getId();

		String salesforceOpportunityId = orderMetadataJSONObject.optString(
			"salesforceOpportunityId");

		if (Validator.isNotNull(salesforceOpportunityId)) {
			_patchOrderExternalReferenceCode(order, salesforceOpportunityId);

			return false;
		}

		if (Validator.isNull(
				orderMetadataJSONObject.optString("salesforceProjectId"))) {

			if (_log.isInfoEnabled()) {
				_log.info(
					StringBundler.concat(
						"Skipping the Salesforce opportunity for order ",
						orderId, " because it has no Salesforce project"));
			}

			return false;
		}

		JSONObject salesforceOpportunityJSONObject = _postSalesforceOpportunity(
			null, "Subscription", order, null, false);

		if (salesforceOpportunityJSONObject == null) {
			throw new IllegalStateException(
				"Unable to create a Salesforce opportunity for order " +
					orderId);
		}

		JSONObject dataJSONObject =
			salesforceOpportunityJSONObject.getJSONObject("data");

		salesforceOpportunityId = dataJSONObject.getString("opportunityId");

		_patchOrderExternalReferenceCode(order, salesforceOpportunityId);

		_patchOrderItemExternalReferenceCodes(dataJSONObject, order);

		orderMetadataJSONObject.put(
			"salesforceOpportunityId", salesforceOpportunityId);

		return true;
	}

	private String _formatBillingAddress(BillingAddress billingAddress) {
		if (billingAddress == null) {
			return "";
		}

		List<String> addressParts = new ArrayList<>();

		if (Validator.isNotNull(billingAddress.getStreet1())) {
			addressParts.add(billingAddress.getStreet1());
		}

		if (Validator.isNotNull(billingAddress.getCity())) {
			addressParts.add(billingAddress.getCity());
		}

		if (Validator.isNotNull(billingAddress.getRegionISOCode())) {
			addressParts.add(billingAddress.getRegionISOCode());
		}

		if (Validator.isNotNull(billingAddress.getCountryISOCode())) {
			addressParts.add(billingAddress.getCountryISOCode());
		}

		return String.join(", ", addressParts);
	}

	private String _formatDate(Date date) {
		if (date == null) {
			return "";
		}

		return date.toInstant(
		).atZone(
			ZoneId.of("UTC")
		).format(
			DateTimeFormatter.ofPattern("MMMM d, yyyy")
		);
	}

	private Environment _getAIHubEnvironment(
			Order order, String salesforceProjectId)
		throws Exception {

		String externalReferenceCode =
			_getAIHubEnvironmentExternalReferenceCode(
				order, salesforceProjectId);

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				externalReferenceCode);

		if ((environment == null) ||
			!Objects.equals(
				environment.getAccountEntryId(), order.getAccountId())) {

			throw new IllegalStateException(
				StringBundler.concat(
					"Unable to complete order ", order.getId(),
					" because no AI Hub environment ", externalReferenceCode,
					" exists for account ",
					order.getAccountExternalReferenceCode()));
		}

		long accountEntryId = GetterUtil.getLong(
			environment.getExternalEnvironmentId());

		if (accountEntryId <= 0) {
			throw new IllegalStateException(
				StringBundler.concat(
					"Unable to complete order ", order.getId(),
					" because AI Hub environment ",
					environment.getExternalReferenceCode(),
					" has no external environment ID"));
		}

		return environment;
	}

	private String _getAIHubEnvironmentExternalReferenceCode(
		Order order, String salesforceProjectId) {

		if (Validator.isNull(salesforceProjectId)) {
			return "AI-HUB-" + order.getAccountExternalReferenceCode();
		}

		return "AI-HUB-" + salesforceProjectId;
	}

	private JSONObject _getAIHubOrderMetadataJSONObject(
			Order order, String salesforceProjectId)
		throws Exception {

		JSONObject aiHubOrderMetadataJSONObject = null;

		// The project of an AI Hub order is only in its order metadata, and
		// renewals and amendments have no AI Hub form, so the filter cannot
		// select one order. One filtered call reads the completed AI Hub
		// orders of the account, and the newest order of the project wins.

		List<Order> aiHubOrders = getOrders(
			StringBundler.concat(
				"accountId/any(x:x eq ", order.getAccountId(),
				") and orderStatus/any(x:x eq ",
				CommerceOrderConstants.ORDER_STATUS_COMPLETED,
				") and orderTypeExternalReferenceCode eq 'AI_HUB'"));

		long aiHubOrderId = 0;
		Set<String> aiHubRegions = new TreeSet<>();
		String tier = null;
		long tierOrderId = 0;

		for (Order aiHubOrder : aiHubOrders) {
			JSONObject orderMetadataJSONObject = null;

			try {
				orderMetadataJSONObject =
					CommerceOrderUtil.getOrderMetadataJSONObject(aiHubOrder);
			}
			catch (Exception exception) {
				_log.error(
					"Unable to read the order metadata of order " +
						aiHubOrder.getId(),
					exception);

				continue;
			}

			if (!Objects.equals(
					orderMetadataJSONObject.optString("salesforceProjectId"),
					salesforceProjectId)) {

				continue;
			}

			String aiHubOrderTier = orderMetadataJSONObject.optString("tier");

			if (Validator.isNotNull(aiHubOrderTier) &&
				(aiHubOrder.getId() > tierOrderId)) {

				tier = aiHubOrderTier;
				tierOrderId = aiHubOrder.getId();
			}

			if (!orderMetadataJSONObject.has("aiHubForm") ||
				(orderMetadataJSONObject.optLong("aiHubAccountEntryId") <= 0)) {

				continue;
			}

			String aiHubRegion = orderMetadataJSONObject.optString(
				"aiHubRegion");

			if (Validator.isNull(aiHubRegion)) {
				aiHubRegion = EnvironmentConstants.AI_HUB_REGION_US;
			}

			aiHubRegions.add(aiHubRegion);

			if (aiHubOrder.getId() <= aiHubOrderId) {
				continue;
			}

			aiHubOrderMetadataJSONObject = orderMetadataJSONObject;
			aiHubOrderId = aiHubOrder.getId();
		}

		if ((aiHubRegions.size() > 1) && _log.isWarnEnabled()) {
			_log.warn(
				StringBundler.concat(
					"The AI Hub orders of project ", salesforceProjectId,
					" have the AI Hub regions ", aiHubRegions, " so order ",
					aiHubOrderId, " is used"));
		}

		if ((aiHubOrderMetadataJSONObject != null) && (tier != null)) {
			aiHubOrderMetadataJSONObject.put("tier", tier);
		}

		return aiHubOrderMetadataJSONObject;
	}

	private Long _getAIHubQuotaBlockSize(Order order) throws Exception {
		long orderId = order.getId();

		OrderItem[] orderItems = order.getOrderItems();

		if (ArrayUtil.isEmpty(orderItems)) {
			_log.error(
				StringBundler.concat(
					"Unable to complete order ", orderId,
					" because it has no order items"));

			return null;
		}

		long quotaBlockSize = 0;

		for (OrderItem orderItem : orderItems) {
			Double tokenBlockSize = _getAIHubTokenBlockSize(
				orderItem.getSkuExternalReferenceCode());

			if (tokenBlockSize == null) {
				continue;
			}

			long quantity = 1;

			BigDecimal orderItemQuantity = orderItem.getQuantity();

			if ((orderItemQuantity != null) &&
				(orderItemQuantity.signum() > 0)) {

				quantity = orderItemQuantity.longValue();
			}

			quotaBlockSize += tokenBlockSize.longValue() * quantity;
		}

		if (quotaBlockSize == 0) {
			_log.error(
				StringBundler.concat(
					"Unable to complete order ", orderId,
					" because it has no Liferay tokens order item"));

			return null;
		}

		return quotaBlockSize;
	}

	private String _getAIHubRegion(String value) {
		if (Validator.isNull(value)) {
			return EnvironmentConstants.AI_HUB_REGION_US;
		}

		String aiHubRegion = _aiHubService.getAIHubRegion(value);

		if (aiHubRegion == null) {
			throw new IllegalArgumentException(
				"Unsupported AI Hub region " + value);
		}

		return aiHubRegion;
	}

	private Double _getAIHubTokenBlockSize(String skuExternalReferenceCode)
		throws Exception {

		for (EntitlementDefinition entitlementDefinition :
				_entitlementDefinitionService.getSkuEntitlementDefinitions(
					skuExternalReferenceCode)) {

			if (entitlementDefinition.isActive() &&
				Objects.equals(
					EntitlementConstants.NAME_AI_TOKEN_BLOCK,
					entitlementDefinition.getName())) {

				return entitlementDefinition.getDefaultQuantity();
			}
		}

		return null;
	}

	/**
	 * Returns the self service trial orders that stayed Open for more than an
	 * hour. The browser completes a trial order once its entitlements exist,
	 * so an order whose buyer closed the page first is completed here.
	 */
	private List<Order> _getAbandonedSelfServiceTrialOrders() throws Exception {
		List<String> statements = TransformUtil.transform(
			CommerceOrderConstants.
				selfServiceTrialOrderTypeExternalReferenceCodes,
			orderTypeExternalReferenceCode ->
				"orderTypeExternalReferenceCode eq '" +
					orderTypeExternalReferenceCode + "'");

		Instant instant = Instant.now(
		).minus(
			1, ChronoUnit.HOURS
		).truncatedTo(
			ChronoUnit.MILLIS
		);

		return getOrders(
			StringBundler.concat(
				"(createDate lt ", instant, ") and (orderStatus/any(x:x eq ",
				CommerceOrderConstants.ORDER_STATUS_OPEN, ")) and (",
				StringUtil.merge(statements, " or "), ")"));
	}

	private Map<String, String> _getAccountPlaceholders(Order order) {
		String accountId = "";
		String accountName = "";
		String taxId = "";

		Account account = order.getAccount();

		if (account != null) {
			accountId = GetterUtil.getString(account.getId());
			accountName = GetterUtil.getString(account.getName());
			taxId = GetterUtil.getString(account.getTaxId());
		}

		String billingAddressName = "";
		String billingAddressPhone = "";

		BillingAddress billingAddress = order.getBillingAddress();

		if (billingAddress != null) {
			billingAddressName = GetterUtil.getString(billingAddress.getName());
			billingAddressPhone = GetterUtil.getString(
				billingAddress.getPhoneNumber());
		}

		return HashMapBuilder.put(
			"ACCOUNT_ID", accountId
		).put(
			"ACCOUNT_NAME", accountName
		).put(
			"BILLING_ADDRESS_FORMATTED", _formatBillingAddress(billingAddress)
		).put(
			"BILLING_ADDRESS_NAME", billingAddressName
		).put(
			"BILLING_ADDRESS_PHONE", billingAddressPhone
		).put(
			"TAX_ID", taxId
		).put(
			"VAT_NUMBER", taxId
		).build();
	}

	private String _getAddressCountry(Long defaultBillingAddressId)
		throws Exception {

		if (Validator.isNull(defaultBillingAddressId)) {
			return null;
		}

		PostalAddress postalAddress = _postalAddressService.getPostalAddress(
			defaultBillingAddressId);

		return postalAddress.getAddressCountry();
	}

	private String _getCatalogName(Product product) {
		if (product == null) {
			return "";
		}

		Catalog catalog = product.getCatalog();

		if (catalog == null) {
			return "";
		}

		return GetterUtil.getString(catalog.getName());
	}

	private Map<String, String> _getCustomFields(Order order) throws Exception {
		Map<String, String> customFields =
			(Map<String, String>)order.getCustomFields();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.getOrDefault("order-metadata", "{}"));

		if (orderMetadataJSONObject.has("exchangeRate")) {
			return customFields;
		}

		Currency currency = _commerceCurrencyService.fetchCurrency("EUR");

		if (currency == null) {
			return customFields;
		}

		customFields.put(
			"order-metadata",
			orderMetadataJSONObject.put(
				"exchangeRate", currency.getRate()
			).toString());

		return customFields;
	}

	private Map<String, Object> _getCustomFields(
		String projectExternalReferenceCode,
		SalesforceOpportunity salesforceOpportunity,
		SalesforceProject salesforceProject) {

		Map<String, Object> customFields = new HashMap<>();

		if (Validator.isNotNull(salesforceOpportunity.getOwnerEmailAddress())) {
			customFields.put(
				"accountOwnerEmailAddress",
				salesforceOpportunity.getOwnerEmailAddress());
		}

		if (Validator.isNotNull(salesforceOpportunity.getOwnerFirstName())) {
			customFields.put(
				"accountOwnerFirstName",
				salesforceOpportunity.getOwnerFirstName());
		}

		if (Validator.isNotNull(salesforceOpportunity.getOwnerLastName())) {
			customFields.put(
				"accountOwnerLastName",
				salesforceOpportunity.getOwnerLastName());
		}

		if ((salesforceProject != null) &&
			Validator.isNotNull(salesforceProject.getLDPWorkspaceName())) {

			customFields.put(
				"ldpWorkspaceName", salesforceProject.getLDPWorkspaceName());
		}

		if (Validator.isNotNull(salesforceOpportunity.getProductFamily())) {
			customFields.put(
				"opportunityProductFamily",
				salesforceOpportunity.getProductFamily());
		}

		if (Validator.isNotNull(salesforceOpportunity.getSoldBy())) {
			customFields.put(
				"opportunitySoldBy", salesforceOpportunity.getSoldBy());
		}

		if (Validator.isNotNull(salesforceOpportunity.getStageName())) {
			customFields.put(
				"opportunityStageName", salesforceOpportunity.getStageName());
		}

		if (Validator.isNotNull(salesforceOpportunity.getType())) {
			customFields.put(
				"opportunityType", salesforceOpportunity.getType());
		}

		if (Validator.isNotNull(
				salesforceOpportunity.getAmendedContractOpportunityId())) {

			customFields.put(
				"parentOpportunityId",
				salesforceOpportunity.getAmendedContractOpportunityId());
		}

		if (Validator.isNotNull(salesforceOpportunity.getResellerName())) {
			customFields.put(
				"partnerAccount", salesforceOpportunity.getResellerName());
		}

		customFields.put(
			"partnerFirstLineSupport",
			String.valueOf(salesforceOpportunity.isFirstLineSupport()));

		if ((salesforceProject != null) &&
			Validator.isNotNull(salesforceProject.getName())) {

			customFields.put("projectName", salesforceProject.getName());
		}

		customFields.put("renewal", salesforceOpportunity.isRenewal());
		customFields.put(
			"salesforceOpportunityId", salesforceOpportunity.getId());

		if (Validator.isNotNull(salesforceOpportunity.getPricebook2Id())) {
			customFields.put(
				"salesforcePricebookId",
				salesforceOpportunity.getPricebook2Id());
		}

		if (Validator.isNotNull(projectExternalReferenceCode)) {
			customFields.put(
				"salesforceProjectId", projectExternalReferenceCode);
		}

		return customFields;
	}

	private Map<String, String> _getInvoiceOrderPlaceholders(
			Order order, JSONObject orderMetadataJSONObject)
		throws Exception {

		Map<String, String> productPlaceholders = _getProductPlaceholders(
			order.getOrderItems());

		return HashMapBuilder.putAll(
			_getAccountPlaceholders(order)
		).putAll(
			_getOrderPaymentPlaceholders(
				productPlaceholders.getOrDefault("LICENSE_TYPE", ""), order,
				orderMetadataJSONObject)
		).putAll(
			productPlaceholders
		).build();
	}

	private String _getOpportunitySoldBy(long accountId) throws Exception {
		OrderResource orderResource = _buildOrderResource();

		Page<Order> ordersPage = orderResource.getOrdersPage(
			null, "accountId/any(x:x eq " + accountId + ")", null, null);

		for (Order order : ordersPage.getItems()) {
			Map<String, String> customFields =
				(Map<String, String>)order.getCustomFields();

			if (customFields == null) {
				continue;
			}

			String opportunitySoldBy = customFields.get("opportunitySoldBy");

			if (Validator.isNotNull(opportunitySoldBy)) {
				return opportunitySoldBy;
			}
		}

		return null;
	}

	private Map<String, String> _getOrderPaymentPlaceholders(
		String licenseType, Order order, JSONObject orderMetadataJSONObject) {

		String exchangeRate = "Not applicable";

		if (!Objects.equals(order.getCurrencyCode(), "USD") &&
			orderMetadataJSONObject.has("exchangeRate")) {

			exchangeRate = orderMetadataJSONObject.optString("exchangeRate");
		}

		String orderStatus = "Completed";

		if (Objects.equals(
				order.getOrderStatus(),
				CommerceOrderConstants.ORDER_STATUS_PENDING)) {

			orderStatus = "Pending";
		}
		else if (Objects.equals(
					order.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_PROCESSING)) {

			orderStatus = "Processing";
		}

		String paymentMethod = "PayPal";

		if (Objects.equals(order.getPaymentMethod(), "money-order")) {
			paymentMethod = "Money Order / Wire";
		}

		String paymentTerms = GetterUtil.getString(
			order.getPaymentTermDescription());

		return HashMapBuilder.put(
			"EMAIL_ADDRESS",
			GetterUtil.getString(order.getCreatorEmailAddress())
		).put(
			"EXCHANGE_RATE", exchangeRate
		).put(
			"NET_PRICE_FORMATTED",
			GetterUtil.getString(order.getSubtotalFormatted())
		).put(
			"ORDER_DATE", _formatDate(order.getCreateDate())
		).put(
			"ORDER_ID", String.valueOf(order.getId())
		).put(
			"ORDER_PAYMENT_METHOD", paymentMethod
		).put(
			"ORDER_STATUS", orderStatus
		).put(
			"PAYMENT_TERM_DESCRIPTION", paymentTerms
		).put(
			"PAYMENT_TERMS", paymentTerms
		).put(
			"SUBSCRIPTION_EXPIRATION_DATE",
			_formatDate(
				CommerceOrderUtil.getOrderPurchaseEndDate(licenseType, null))
		).put(
			"SUBSCRIPTION_STARTING_DATE", _formatDate(new Date())
		).put(
			"SUBTOTAL_FORMATTED",
			GetterUtil.getString(order.getSubtotalFormatted())
		).put(
			"TAX_AMOUNT_FORMATTED",
			GetterUtil.getString(order.getTaxAmountFormatted())
		).put(
			"TOTAL_FORMATTED", GetterUtil.getString(order.getTotalFormatted())
		).put(
			"VAT_FORMATTED", GetterUtil.getString(order.getTaxAmountFormatted())
		).build();
	}

	private String _getOrderTypeExternalReferenceCode(
			String externalReferenceCode,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems)
		throws Exception {

		Set<String> orderTypeExternalReferenceCodes = new TreeSet<>();

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			String product2Id = salesforceOpportunityLineItem.getProduct2Id();

			if (Validator.isNull(product2Id)) {
				continue;
			}

			Long productId = _commerceSkuService.fetchProductId(product2Id);

			if (productId == null) {
				continue;
			}

			Product product = _commerceProductService.fetchProduct(productId);

			String solutionType = CommerceProductUtil.getSpecificationValue(
				product, ProductSpecificationConstants.KEY_SOLUTION_TYPE);

			if (Objects.equals(
					solutionType,
					ProductSpecificationConstants.SOLUTION_TYPE_AI_HUB)) {

				if (_commerceSkuService.fetchAIHubTier(product2Id) != null) {
					orderTypeExternalReferenceCodes.add("AI_HUB");
				}

				continue;
			}

			String orderTypeExternalReferenceCode =
				_orderTypeExternalReferenceCodes.get(solutionType);

			if (orderTypeExternalReferenceCode == null) {
				continue;
			}

			orderTypeExternalReferenceCodes.add(orderTypeExternalReferenceCode);
		}

		if (orderTypeExternalReferenceCodes.size() == 1) {
			Iterator<String> iterator =
				orderTypeExternalReferenceCodes.iterator();

			return iterator.next();
		}

		if ((orderTypeExternalReferenceCodes.size() > 1) &&
			_log.isWarnEnabled()) {

			_log.warn(
				StringBundler.concat(
					"Unable to set a single order type on order ",
					externalReferenceCode, " with the order types ",
					orderTypeExternalReferenceCodes));
		}

		return null;
	}

	private List<Order> _getOrders(
			String filterString, int maxCount, String nestedFields,
			String sortString)
		throws Exception {

		Map<Long, Order> orders = new LinkedHashMap<>();

		OrderResource orderResource = _buildOrderResource(nestedFields);

		int page = 1;
		int pageSize = Math.min(maxCount, _PAGE_SIZE);

		while (true) {
			Page<Order> ordersPage = orderResource.getOrdersPage(
				null, filterString, Pagination.of(page, pageSize), sortString);

			// An order created while the pages are read shifts every later
			// page by one, so the same order can come back twice.

			for (Order order : ordersPage.getItems()) {
				orders.putIfAbsent(order.getId(), order);
			}

			if (page >= ordersPage.getLastPage()) {
				break;
			}

			if (orders.size() >= maxCount) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Returning the latest ", maxCount, " of ",
							ordersPage.getTotalCount(), " orders"));
				}

				break;
			}

			page++;
		}

		List<Order> ordersList = new ArrayList<>(orders.values());

		if (ordersList.size() > maxCount) {
			return ordersList.subList(0, maxCount);
		}

		return ordersList;
	}

	private String _getOverageOrderCurrencyCode(
			String accountExternalReferenceCode, Contract contract,
			String contractCurrencyCode, String externalReferenceCode)
		throws Exception {

		if (contractCurrencyCode != null) {
			return contractCurrencyCode;
		}

		if (_log.isWarnEnabled()) {
			String opportunityId = null;

			if (contract != null) {
				opportunityId = contract.getOpportunityId();
			}

			_log.warn(
				StringBundler.concat(
					"Unable to find the contract currency of overage order ",
					externalReferenceCode, " in opportunity order \"",
					opportunityId, "\". The overage order uses the currency ",
					"of account ", accountExternalReferenceCode, "."));
		}

		String currencyCode =
			_commerceAccountCurrencyService.getAccountCurrencyCode(
				accountExternalReferenceCode);

		if (Validator.isNotNull(currencyCode)) {
			return currencyCode;
		}

		return CommerceCurrencyConstants.CODE_DEFAULT;
	}

	private Map<String, Object> _getOverageOrderCustomFields(
		Contract contract, String overageTotals, Project project) {

		Map<String, Object> customFields = new HashMap<>();

		JSONObject orderMetadataJSONObject = new JSONObject(
		).put(
			"salesforceProjectId", project.getExternalReferenceCode()
		);

		if (contract != null) {
			customFields.put("contractId", contract.getId());

			orderMetadataJSONObject.put(
				"salesforceContractId", contract.getExternalReferenceCode());
		}

		customFields.put(
			"marketplaceOrderType",
			CommerceOrderConstants.MARKETPLACE_ORDER_TYPE_OVERAGE);
		customFields.put("order-metadata", orderMetadataJSONObject.toString());
		customFields.put("overageTotals", overageTotals);

		if (Validator.isNotNull(project.getName())) {
			customFields.put("projectName", project.getName());
		}

		customFields.put(
			"salesforceProjectId", project.getExternalReferenceCode());

		return customFields;
	}

	private String _getProductName(OrderItem orderItem, Product product) {
		if (product != null) {
			String productName = CommerceProductUtil.getName(product);

			if (Validator.isNotNull(productName)) {
				return productName;
			}
		}

		if (orderItem.getName() != null) {
			return GetterUtil.getString(
				orderItem.getName(
				).get(
					"en_US"
				));
		}

		return "";
	}

	private Map<String, String> _getProductPlaceholders(OrderItem[] orderItems)
		throws Exception {

		if (ArrayUtil.isEmpty(orderItems)) {
			return Collections.emptyMap();
		}

		OrderItem orderItem = orderItems[0];

		Product product = null;

		if (orderItem.getProductId() != null) {
			product = _commerceProductService.fetchProduct(
				orderItem.getProductId());
		}

		return HashMapBuilder.put(
			"CATALOG_NAME", _getCatalogName(product)
		).put(
			"LICENSE_TYPE", _getSpecificationValue(product, "license-type")
		).put(
			"PRODUCT_NAME", _getProductName(orderItem, product)
		).put(
			"PRODUCT_THUMBNAIL", _getProductThumbnail(product)
		).put(
			"PRODUCT_TYPE", _getSpecificationValue(product, "type")
		).build();
	}

	private String _getProductThumbnail(Product product) {
		if (product == null) {
			return "";
		}

		return getAbsoluteURL(product.getThumbnail());
	}

	private String _getProjectName(Order order, String salesforceProjectId) {
		if (Validator.isNull(salesforceProjectId)) {
			return null;
		}

		try {
			Project project = _projectService.fetchProject(salesforceProjectId);

			if ((project != null) &&
				Objects.equals(project.getAccountId(), order.getAccountId())) {

				return project.getName();
			}
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to get the name of project ", salesforceProjectId,
					" for order ", order.getId()),
				exception);
		}

		return null;
	}

	private Project _getSEOStudioProject(
			Order order, JSONObject orderMetadataJSONObject)
		throws Exception {

		String salesforceProjectId = orderMetadataJSONObject.optString(
			"salesforceProjectId");

		if (Validator.isNull(salesforceProjectId)) {
			throw new SEOStudioEligibilityException(
				"No project exists for order " + order.getId());
		}

		Project project = _projectService.fetchProject(salesforceProjectId);

		if ((project == null) ||
			!Objects.equals(project.getAccountId(), order.getAccountId())) {

			throw new SEOStudioEligibilityException(
				StringBundler.concat(
					"Project ", salesforceProjectId,
					" does not belong to the account of order ",
					order.getId()));
		}

		return project;
	}

	private JSONObject _getSEOStudioProvisionJSONObject(
			JSONObject aiHubOrderMetadataJSONObject, Order order,
			JSONObject orderMetadataJSONObject)
		throws Exception {

		String salesforceProjectId = orderMetadataJSONObject.getString(
			"salesforceProjectId");

		if (aiHubOrderMetadataJSONObject == null) {
			throw new SEOStudioEligibilityException(
				"No AI Hub exists for project " + salesforceProjectId);
		}

		JSONObject aiHubFormJSONObject =
			aiHubOrderMetadataJSONObject.getJSONObject("aiHubForm");

		String aiHubAccountName = aiHubFormJSONObject.optString(
			"aiHubAccountName");

		if (Validator.isNull(aiHubAccountName)) {
			throw new SEOStudioEligibilityException(
				"No AI Hub exists for project " + salesforceProjectId);
		}

		String administratorEmailAddress = null;

		JSONObject seoStudioFormJSONObject =
			orderMetadataJSONObject.optJSONObject("seoStudioForm");

		if (seoStudioFormJSONObject != null) {
			administratorEmailAddress = seoStudioFormJSONObject.optString(
				"administratorEmailAddress");
		}

		if (Validator.isNull(administratorEmailAddress)) {
			administratorEmailAddress = aiHubFormJSONObject.optString(
				"administratorEmailAddress");
		}

		if (Validator.isNull(administratorEmailAddress)) {
			throw new SEOStudioEligibilityException(
				"No administrator email address exists for order " +
					order.getId());
		}

		JSONObject provisionJSONObject = new JSONObject(
		).put(
			"accountEntryExternalReferenceCode", salesforceProjectId
		).put(
			"accountEntryName", aiHubAccountName
		).put(
			"addOns",
			new JSONArray(
			).put(
				"seoStudio"
			)
		).put(
			"userAccounts",
			new JSONArray(
			).put(
				_getUserAccountJSONObject(administratorEmailAddress)
			)
		);

		String tier = aiHubOrderMetadataJSONObject.optString("tier");

		if (Validator.isNotNull(tier)) {
			provisionJSONObject.put("tier", tier);
		}

		return provisionJSONObject;
	}

	private Integer _getSettledPaymentStatus(Order order) {
		Integer paymentStatus = order.getPaymentStatus();

		if (Objects.equals(
				paymentStatus,
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED) ||
			Objects.equals(
				paymentStatus,
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED)) {

			return paymentStatus;
		}

		return null;
	}

	private String _getSpecificationValue(Product product, String key) {
		if (product == null) {
			return "";
		}

		return GetterUtil.getString(
			CommerceProductUtil.getSpecificationValue(product, key));
	}

	private BigDecimal _getTotal(
		List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems) {

		BigDecimal total = null;

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			Double totalPrice = salesforceOpportunityLineItem.getTotalPrice();

			if (totalPrice == null) {
				continue;
			}

			if (total == null) {
				total = BigDecimal.valueOf(totalPrice);
			}
			else {
				total = total.add(BigDecimal.valueOf(totalPrice));
			}
		}

		if ((total != null) && (total.compareTo(BigDecimal.ZERO) < 0)) {
			return null;
		}

		return total;
	}

	private JSONObject _getUserAccountJSONObject(String emailAddress) {
		return _getUserAccountJSONObject(
			emailAddress, "AI Hub", "Administrator");
	}

	private JSONObject _getUserAccountJSONObject(
		String emailAddress, String firstName, String lastName) {

		try {
			UserAccount userAccount =
				_userAccountService.getUserAccountByEmailAddress(emailAddress);

			if (userAccount != null) {
				if (Validator.isNotNull(userAccount.getGivenName())) {
					firstName = userAccount.getGivenName();
				}

				if (Validator.isNotNull(userAccount.getFamilyName())) {
					lastName = userAccount.getFamilyName();
				}
			}
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to fetch user account details for " + emailAddress,
					exception);
			}
		}

		return new JSONObject(
		).put(
			"emailAddress", emailAddress
		).put(
			"firstName", firstName
		).put(
			"lastName", lastName
		);
	}

	private boolean _hasOverageOrderItem(
		List<OrderItem> orderItems, UsageReport usageReport) {

		for (OrderItem orderItem : orderItems) {
			if (!Objects.equals(
					orderItem.getSkuExternalReferenceCode(),
					usageReport.getSkuExternalReferenceCode())) {

				continue;
			}

			Instant startDateInstant =
				CommerceOrderItemUtil.getStartDateInstant(orderItem);

			if ((startDateInstant == null) ||
				Objects.equals(
					YearMonth.from(startDateInstant.atZone(ZoneOffset.UTC)),
					YearMonth.from(
						usageReport.getDateFromInstant(
						).atZone(
							ZoneOffset.UTC
						)))) {

				return true;
			}
		}

		return false;
	}

	private boolean _isCompletableOrderStatus(Order order) {
		Integer orderStatus = order.getOrderStatus();

		if (Objects.equals(
				orderStatus, CommerceOrderConstants.ORDER_STATUS_PENDING) ||
			Objects.equals(
				orderStatus, CommerceOrderConstants.ORDER_STATUS_PROCESSING)) {

			return true;
		}

		return false;
	}

	/**
	 * Returns whether a self service trial order may complete without a
	 * payment. The checkout of a trial for an account with no billing address
	 * leaves the order Open, so an Open order completes as well as a Pending or
	 * Processing one. A canceled order stays canceled, and an order that costs
	 * anything goes through payment like any other order.
	 */
	private boolean _isCompletableSelfServiceTrialOrder(Order order) {
		Integer orderStatus = order.getOrderStatus();

		if (!_isCompletableOrderStatus(order) &&
			!Objects.equals(
				orderStatus, CommerceOrderConstants.ORDER_STATUS_OPEN)) {

			if (_log.isInfoEnabled()) {
				_log.info(
					StringBundler.concat(
						"Skipping self service trial order ", order.getId(),
						" with order status ", orderStatus));
			}

			return false;
		}

		Double totalAmount = order.getTotalAmount();

		if ((totalAmount == null) || (totalAmount != 0)) {
			_log.error(
				StringBundler.concat(
					"Unable to complete self service trial order ",
					order.getId(), " with total ", totalAmount,
					" without a payment"));

			return false;
		}

		return true;
	}

	private boolean _isTaxApplicable(
		Account account, BillingAddress billingAddress) {

		String countryISOCode = billingAddress.getCountryISOCode();

		if (Objects.equals(account.getType(), _ACCOUNT_TYPE_BUSINESS)) {
			return Objects.equals(countryISOCode, "IE");
		}

		if ((countryISOCode != null) &&
			Objects.equals(account.getType(), _ACCOUNT_TYPE_PERSON)) {

			return _europeanCountryISOCodes.contains(countryISOCode);
		}

		return false;
	}

	private boolean _normalizeAIHubOrderMetadata(
		Order order, JSONObject orderMetadataJSONObject) {

		boolean modified = false;

		// Only the provisioning writes these keys at the root of the order
		// metadata, so drop the values that the browser sent

		for (String key : _AI_HUB_ORDER_METADATA_KEYS) {
			if (!orderMetadataJSONObject.has(key)) {
				continue;
			}

			orderMetadataJSONObject.remove(key);

			modified = true;
		}

		JSONObject aiHubFormJSONObject = orderMetadataJSONObject.optJSONObject(
			"aiHubForm");

		if (aiHubFormJSONObject == null) {
			return modified;
		}

		String value = aiHubFormJSONObject.optString("aiHubRegion");

		String aiHubRegion = _aiHubService.getAIHubRegion(value);

		if (aiHubRegion == null) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Order ", order.getId(),
						" has no valid AI Hub region, so AI Hub uses the US ",
						"region"));
			}

			aiHubRegion = EnvironmentConstants.AI_HUB_REGION_US;
		}

		if (!Objects.equals(aiHubRegion, value)) {
			aiHubFormJSONObject.put("aiHubRegion", aiHubRegion);

			modified = true;
		}

		return modified;
	}

	private void _patchOrderExternalReferenceCode(
			Order order, String externalReferenceCode)
		throws Exception {

		if (Objects.equals(
				order.getExternalReferenceCode(), externalReferenceCode)) {

			return;
		}

		patchOrderExternalReferenceCode(order.getId(), externalReferenceCode);
	}

	private void _patchOrderItemExternalReferenceCodes(
			JSONObject dataJSONObject, Order order)
		throws Exception {

		JSONArray lineItemsJSONArray = dataJSONObject.optJSONArray(
			"opportunityLineItems");

		if ((lineItemsJSONArray == null) ||
			(lineItemsJSONArray.length() == 0)) {

			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to stamp the order items of order ",
						order.getId(),
						" because the Salesforce opportunity response has no ",
						"line items"));
			}

			return;
		}

		OrderItem[] orderItems = order.getOrderItems();

		if (ArrayUtil.isEmpty(orderItems)) {
			_log.error(
				StringBundler.concat(
					"Unable to stamp the order items of order ", order.getId(),
					" because it has no order items"));

			return;
		}

		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		String currentSkuExternalReferenceCode =
			orderMetadataJSONObject.optString(
				"subscriptionUpgradeCurrentSkuExternalReferenceCode");

		Map<String, String> lineItemIdsByProductId = new HashMap<>();

		for (int i = 0; i < lineItemsJSONArray.length(); i++) {
			JSONObject lineItemJSONObject = lineItemsJSONArray.getJSONObject(i);

			String id = lineItemJSONObject.optString("id");
			String productId = lineItemJSONObject.optString("productId");

			if (Validator.isNull(id) || Validator.isNull(productId)) {
				_log.error(
					StringBundler.concat(
						"Unable to stamp the order items of order ",
						order.getId(),
						" because a Salesforce line item has no ID or no ",
						"product ID"));

				return;
			}

			if (Objects.equals(productId, currentSkuExternalReferenceCode)) {
				continue;
			}

			if (lineItemIdsByProductId.put(productId, id) != null) {
				_log.error(
					StringBundler.concat(
						"Unable to stamp the order items of order ",
						order.getId(),
						" because the Salesforce opportunity has more than ",
						"one line item for SKU ", productId));

				return;
			}
		}

		Map<String, OrderItem> orderItemsBySku = new HashMap<>();

		for (OrderItem orderItem : orderItems) {
			String sku = orderItem.getSkuExternalReferenceCode();

			if (Validator.isNull(sku)) {
				_log.error(
					StringBundler.concat(
						"Unable to stamp the order items of order ",
						order.getId(), " because order item ",
						orderItem.getId(), " has no SKU"));

				return;
			}

			if (orderItemsBySku.put(sku, orderItem) != null) {
				_log.error(
					StringBundler.concat(
						"Unable to stamp the order items of order ",
						order.getId(),
						" because it has more than one order item for SKU ",
						sku));

				return;
			}
		}

		if (!Objects.equals(
				lineItemIdsByProductId.keySet(), orderItemsBySku.keySet())) {

			_log.error(
				StringBundler.concat(
					"Unable to stamp the order items of order ", order.getId(),
					" because its order item SKUs ", orderItemsBySku.keySet(),
					" do not match the Salesforce line item SKUs ",
					lineItemIdsByProductId.keySet()));

			return;
		}

		boolean stamped = false;

		for (Map.Entry<String, OrderItem> entry : orderItemsBySku.entrySet()) {
			OrderItem orderItem = entry.getValue();

			String externalReferenceCode = lineItemIdsByProductId.get(
				entry.getKey());

			if (Objects.equals(
					orderItem.getExternalReferenceCode(),
					externalReferenceCode)) {

				continue;
			}

			orderItem.setExternalReferenceCode(() -> externalReferenceCode);

			stamped = true;
		}

		if (!stamped) {
			return;
		}

		try {
			_commerceOrderItemService.patchOrderItems(order, orderItems);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to stamp the order items of order " + order.getId(),
				exception);
		}
	}

	private void _patchOverageTotals(Order order, String overageTotals)
		throws Exception {

		Map<String, Object> customFields =
			(Map<String, Object>)order.getCustomFields();

		if ((customFields != null) &&
			Objects.equals(customFields.get("overageTotals"), overageTotals)) {

			return;
		}

		patchOrderCustomFields(
			order.getId(), Map.of("overageTotals", overageTotals));
	}

	private JSONObject _postSalesforceOpportunity(
			LocalDate endLocalDate, String licenseType, Order order,
			LocalDate startLocalDate,
			boolean throwSalesforceOpportunityException)
		throws Exception {

		BillingAddress billingAddress = order.getBillingAddress();

		if ((billingAddress == null) ||
			Validator.isNull(billingAddress.getCountryISOCode())) {

			throw new IllegalStateException(
				StringBundler.concat(
					"Unable to create a Salesforce opportunity for order ",
					order.getId(), " because it has no billing address ",
					"country"));
		}

		Country country = _countryService.getCountryByA2(
			billingAddress.getCountryISOCode());
		UserAccount userAccount =
			_userAccountService.getUserAccountByEmailAddress(
				order.getCreatorEmailAddress());

		if (throwSalesforceOpportunityException) {
			return _salesforceService.postSalesforceOpportunityOrThrow(
				country, endLocalDate, licenseType, order, startLocalDate,
				userAccount);
		}

		return _salesforceService.postSalesforceOpportunity(
			country, licenseType, order, userAccount);
	}

	private void _provisionAiHub(Order order) throws Exception {
		Map<String, String> customFields =
			(Map<String, String>)order.getCustomFields();

		if ((customFields == null) ||
			!customFields.containsKey("order-metadata")) {

			return;
		}

		try {
			JSONObject orderMetadataJSONObject = new JSONObject(
				customFields.get("order-metadata"));

			if (orderMetadataJSONObject.has("subscriptionUpgradeKey")) {
				_changeAIHubTier(order, orderMetadataJSONObject);

				return;
			}

			if (!orderMetadataJSONObject.has("aiHubForm")) {
				return;
			}

			JSONObject aiHubFormJSONObject =
				orderMetadataJSONObject.getJSONObject("aiHubForm");

			String aiHubRegion = _getAIHubRegion(
				aiHubFormJSONObject.optString("aiHubRegion"));

			JSONObject userAccountJSONObject = _getUserAccountJSONObject(
				aiHubFormJSONObject.getString("administratorEmailAddress"),
				aiHubFormJSONObject.optString(
					"administratorFirstName", "AI Hub"),
				aiHubFormJSONObject.optString(
					"administratorLastName", "Administrator"));

			JSONObject provisionJSONObject = new JSONObject(
			).put(
				"accountEntryName",
				aiHubFormJSONObject.getString("aiHubAccountName")
			).put(
				"addOns", new JSONArray()
			).put(
				"userAccounts",
				new JSONArray(
				).put(
					userAccountJSONObject
				)
			);

			String salesforceProjectId = orderMetadataJSONObject.optString(
				"salesforceProjectId");

			if (Validator.isNotNull(salesforceProjectId)) {
				Project project = _projectService.fetchProject(
					salesforceProjectId);

				if ((project == null) ||
					!Objects.equals(
						project.getAccountId(), order.getAccountId())) {

					_log.error(
						StringBundler.concat(
							"Unable to provision AI Hub for order ",
							order.getId(), " because project ",
							salesforceProjectId,
							" does not belong to its account"));

					return;
				}

				provisionJSONObject.put(
					"accountEntryExternalReferenceCode", salesforceProjectId);
			}

			String tier = orderMetadataJSONObject.optString("tier");

			if (Validator.isNotNull(tier)) {
				provisionJSONObject.put("tier", tier);
			}

			Environment environment =
				_environmentService.fetchEnvironmentByExternalReferenceCode(
					_getAIHubEnvironmentExternalReferenceCode(
						order, salesforceProjectId));

			if (environment != null) {
				String environmentAIHubRegion = _getAIHubRegion(
					environment.getRegion());

				if (!environmentAIHubRegion.equals(aiHubRegion)) {
					_log.error(
						StringBundler.concat(
							"Unable to provision AI Hub for order ",
							order.getId(), " in region ", aiHubRegion,
							" because AI Hub environment ",
							environment.getExternalReferenceCode(),
							" is in region ", environmentAIHubRegion));

					return;
				}
			}

			JSONObject aiHubJSONObject = _aiHubService.provision(
				aiHubRegion, provisionJSONObject);

			if (aiHubJSONObject != null) {
				long accountEntryId = aiHubJSONObject.getLong("accountEntryId");

				try {
					_putAIHubEnvironment(
						accountEntryId, aiHubFormJSONObject, aiHubRegion, order,
						orderMetadataJSONObject, userAccountJSONObject);
				}
				catch (Exception exception) {
					_log.error(
						StringBundler.concat(
							"Unable to record AI Hub account ", accountEntryId,
							" of order ", order.getId()),
						exception);
				}

				orderMetadataJSONObject.put(
					"aiHubAccountEntryId", accountEntryId
				).put(
					"aiHubRegion", aiHubRegion
				).put(
					"aiHubURL", _aiHubService.getAIHubURL(aiHubRegion)
				);

				patchOrderCustomFields(
					order.getId(),
					Map.of(
						"order-metadata", orderMetadataJSONObject.toString()));
			}
		}
		catch (Exception exception) {
			_log.error(
				"Unable to provision AI Hub for order: " + order.getId(),
				exception);
		}
	}

	private void _putAIHubEnvironment(
			long accountEntryId, JSONObject aiHubFormJSONObject,
			String aiHubRegion, Order order, JSONObject orderMetadataJSONObject,
			JSONObject userAccountJSONObject)
		throws Exception {

		JSONObject environmentJSONObject = new JSONObject(
		).put(
			"activationStatus", EnvironmentConstants.ACTIVATION_STATUS_ACTIVE
		).put(
			"adminEmailAddress", userAccountJSONObject.getString("emailAddress")
		).put(
			"adminFirstName", userAccountJSONObject.getString("firstName")
		).put(
			"adminLastName", userAccountJSONObject.getString("lastName")
		).put(
			"externalEnvironmentId", String.valueOf(accountEntryId)
		).put(
			"name", aiHubFormJSONObject.getString("aiHubAccountName")
		).put(
			"offering", EnvironmentConstants.OFFERING_AI_HUB
		).put(
			"ownerEmailAddress", userAccountJSONObject.getString("emailAddress")
		).put(
			"r_accountEntryToEnvironment_accountEntryId", order.getAccountId()
		);

		String salesforceProjectId = orderMetadataJSONObject.optString(
			"salesforceProjectId");

		if (Validator.isNotNull(salesforceProjectId)) {
			environmentJSONObject.put(
				"r_projectToEnvironment_c_projectERC", salesforceProjectId);

			String salesforceContractId = orderMetadataJSONObject.optString(
				"salesforceContractId");

			if (Validator.isNotNull(salesforceContractId)) {
				Contract contract =
					_contractService.fetchContractByExternalReferenceCode(
						salesforceContractId);

				if ((contract != null) &&
					Objects.equals(
						contract.getProjectExternalReferenceCode(),
						salesforceProjectId)) {

					environmentJSONObject.put(
						"r_contractToEnvironment_c_contractERC",
						salesforceContractId);
				}
			}
		}

		String externalReferenceCode =
			_getAIHubEnvironmentExternalReferenceCode(
				order, salesforceProjectId);

		JSONObject jsonObject = _aiHubService.putAIHubEnvironment(
			aiHubRegion, externalReferenceCode, environmentJSONObject);

		if (jsonObject == null) {
			_log.error(
				StringBundler.concat(
					"Unable to record AI Hub account ", accountEntryId,
					" of order ", order.getId(), " on environment ",
					externalReferenceCode));
		}
	}

	private void _sendInvoiceNotification(Order order) {
		String paymentMethod = order.getPaymentMethod();
		Integer paymentStatus = order.getPaymentStatus();

		if ((paymentMethod == null) || (paymentStatus == null)) {
			return;
		}

		boolean moneyOrderPending = false;

		if (StringUtil.equalsIgnoreCase(paymentMethod, "money-order") &&
			(paymentStatus ==
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_PENDING)) {

			moneyOrderPending = true;
		}

		boolean payPalCompleted = false;

		if ((StringUtil.equalsIgnoreCase(paymentMethod, "paypal") ||
			 StringUtil.equalsIgnoreCase(
				 paymentMethod, "paypal-integration")) &&
			(paymentStatus ==
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED)) {

			payPalCompleted = true;
		}

		if (!moneyOrderPending && !payPalCompleted) {
			return;
		}

		long orderId = order.getId();

		if (!_inFlightInvoiceOrderIds.add(orderId)) {
			return;
		}

		try {
			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(order);

			if (orderMetadataJSONObject.optBoolean(
					"invoiceNotificationSent", false)) {

				return;
			}

			Map<String, String> placeholders = _getInvoiceOrderPlaceholders(
				order, orderMetadataJSONObject);

			JSONObject processedTemplateJSONObject =
				_notificationTemplateService.getAndProcessTemplateJSONObject(
					"MARKETPLACE-INVOICE-ORDER-SUBMIT-TEMPLATE",
					_LANGUAGE_ID_DEFAULT, placeholders);

			_notificationQueueEntryService.addNotificationQueueEntry(
				processedTemplateJSONObject.optString(
					"from", "do-not-reply@liferay.com"),
				processedTemplateJSONObject.optString(
					"fromName", "One Liferay"),
				processedTemplateJSONObject.optString(
					"to", "accounts-receivables-intl@liferay.com"),
				processedTemplateJSONObject.getString("subject"),
				processedTemplateJSONObject.getString("body"));

			orderMetadataJSONObject.put("invoiceNotificationSent", true);

			patchOrderCustomFields(
				orderId,
				Collections.singletonMap(
					"order-metadata", orderMetadataJSONObject.toString()));
		}
		catch (Exception exception) {
			_log.error(
				"Unable to send invoice notification for order " + orderId,
				exception);
		}
		finally {
			_inFlightInvoiceOrderIds.remove(orderId);
		}
	}

	private OrderItem _toOverageOrderItem(
		Contract contract, UsageReport usageReport) {

		OrderItem orderItem = new OrderItem();

		Map<String, Object> customFieldValues = new HashMap<>();

		customFieldValues.put(
			"aggregateQuantity", usageReport.getAggregateQuantity());

		if (contract != null) {
			customFieldValues.put("contractId", contract.getId());
		}

		YearMonth yearMonth = YearMonth.from(
			usageReport.getDateFromInstant(
			).atZone(
				ZoneOffset.UTC
			));

		customFieldValues.put(
			"endDate",
			String.valueOf(
				yearMonth.plusMonths(
					1
				).atDay(
					1
				).atStartOfDay(
					ZoneOffset.UTC
				).toInstant()));

		customFieldValues.put(
			"entitledQuantity", usageReport.getEntitledQuantity());
		customFieldValues.put(
			"overageQuantity", usageReport.getOverageQuantity());

		customFieldValues.put(
			"startDate",
			String.valueOf(
				yearMonth.atDay(
					1
				).atStartOfDay(
					ZoneOffset.UTC
				).toInstant()));

		orderItem.setCustomFields(
			() -> CommerceOrderItemUtil.toCustomFields(customFieldValues));

		orderItem.setExternalReferenceCode(
			usageReport::getExternalReferenceCode);

		orderItem.setQuantity(
			() -> BigDecimal.valueOf(usageReport.getOverageSkuQuantity()));

		orderItem.setSkuExternalReferenceCode(
			usageReport::getSkuExternalReferenceCode);
		orderItem.setUnitPrice(() -> BigDecimal.ZERO);

		return orderItem;
	}

	private void _updateUsageReportsReviewStatus(
			long commerceOrderId, String reviewStatus)
		throws Exception {

		for (UsageReport usageReport :
				_usageReportService.getCommerceOrderUsageReports(
					commerceOrderId)) {

			if (Objects.equals(
					usageReport.getReviewStatus(),
					UsageReportService.REVIEW_STATUS_COMPLETED) ||
				Objects.equals(usageReport.getReviewStatus(), reviewStatus)) {

				continue;
			}

			_usageReportService.patchReviewStatus(
				reviewStatus, usageReport.getUsageReportId());
		}
	}

	private Order _upsertOrder(Order existingOrder, Order order)
		throws Exception {

		OrderResource orderResource = _buildOrderResource();

		if (existingOrder != null) {
			return orderResource.patchOrder(existingOrder.getId(), order);
		}

		return orderResource.postOrder(order);
	}

	private static final int _ACCOUNT_TYPE_BUSINESS = 2;

	private static final int _ACCOUNT_TYPE_PERSON = 1;

	private static final String[] _AI_HUB_ORDER_METADATA_KEYS = {
		"aiHubAccountEntryId", "aiHubRegion", "aiHubURL"
	};

	private static final String _FIELDS_ORDER_DATES = "id,orderDate";

	private static final String _FIELDS_ORDER_ITEMS =
		"id,orderItems.productId,orderItems.skuExternalReferenceCode";

	private static final String _LANGUAGE_ID_DEFAULT = "en_US";

	private static final String _NESTED_FIELDS_ORDER =
		"account,billingAddress,customFields,orderItems," +
			"orderItems.customFields";

	private static final int _PAGE_SIZE = 500;

	private static final int _PLACED_ORDER_ITEMS_PAGE_SIZE_ALL = -1;

	private static final double _TAX_PERCENTAGE = 0.20;

	private static final Log _log = LogFactory.getLog(
		CommerceOrderService.class);

	private static final Set<String>
		_completableOrderTypeExternalReferenceCodes = Set.of(
			"AI_HUB_TOKEN", "CLIENT_EXTENSION", "CLOUDAPP", "CLOUD_APP",
			"COMPOSITE_APP", "DXP_APP", "LOW_CODE_CONFIGURATION", "OTHER");
	private static final Set<String> _europeanCountryISOCodes = Set.of(
		"AT", "BE", "BG", "CY", "CZ", "DE", "DK", "EE", "ES", "FI", "FR", "GR",
		"HR", "HU", "IE", "IT", "LT", "LU", "LV", "MT", "NL", "PL", "PT", "RO",
		"SE", "SI", "SK");
	private static final Map<String, String> _orderTypeExternalReferenceCodes =
		HashMapBuilder.put(
			ProductSpecificationConstants.SOLUTION_TYPE_CMP,
			CommerceOrderConstants.ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP
		).put(
			ProductSpecificationConstants.SOLUTION_TYPE_DSR,
			CommerceOrderConstants.ORDER_TYPE_EXTERNAL_REFERENCE_CODE_DSR
		).put(
			ProductSpecificationConstants.SOLUTION_TYPE_LIFERAY_DATA_PLATFORM,
			CommerceOrderConstants.ORDER_TYPE_EXTERNAL_REFERENCE_CODE_LDP
		).build();

	@Autowired
	private AccountService _accountService;

	@Autowired
	private AIHubService _aiHubService;

	@Autowired
	private CommerceAccountCurrencyService _commerceAccountCurrencyService;

	@Value("${liferay.one.commerce.channel.external.reference.code}")
	private String _commerceChannelExternalReferenceCode;

	@Autowired
	private CommerceChannelService _commerceChannelService;

	@Autowired
	private CommerceCurrencyService _commerceCurrencyService;

	@Autowired
	private CommerceOrderItemService _commerceOrderItemService;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	@Lazy
	private ContractService _contractService;

	@Autowired
	private CountryService _countryService;

	@Autowired
	private EntitlementDefinitionService _entitlementDefinitionService;

	@Autowired
	private EnvironmentService _environmentService;

	private final Set<Long> _inFlightAIHubOpportunityOrderIds =
		ConcurrentHashMap.newKeySet();
	private final Set<Long> _inFlightInvoiceOrderIds =
		ConcurrentHashMap.newKeySet();
	private final Set<Long> _inFlightOrderIds = ConcurrentHashMap.newKeySet();

	@Autowired
	private NotificationQueueEntryService _notificationQueueEntryService;

	@Autowired
	private NotificationTemplateService _notificationTemplateService;

	@Autowired
	private PostalAddressService _postalAddressService;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private ProvisioningIssueService _provisioningIssueService;

	@Autowired
	private SalesforceService _salesforceService;

	@Autowired
	@Lazy
	private SubscriptionUpgradeOrderService _subscriptionUpgradeOrderService;

	@Autowired
	private UsageReportService _usageReportService;

	@Autowired
	private UserAccountService _userAccountService;

}