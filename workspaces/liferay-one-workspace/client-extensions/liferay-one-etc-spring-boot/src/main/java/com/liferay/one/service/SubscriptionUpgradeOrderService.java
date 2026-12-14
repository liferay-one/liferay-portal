/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.BillingAddress;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.exception.SubscriptionUpgradeException;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Project;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.subscription.upgrade.CMPSubscriptionUpgradeChecker;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ricardo Mariz
 */
@Component
public class SubscriptionUpgradeOrderService {

	@Async
	@EventListener(ApplicationReadyEvent.class)
	public void onApplicationReady() {
		try {
			for (Order order :
					_commerceOrderService.getOrders(
						StringBundler.concat(
							"orderStatus/any(x:(x eq ",
							CommerceOrderConstants.ORDER_STATUS_PROCESSING,
							")) and orderTypeExternalReferenceCode in ",
							"('AI_HUB', '",
							CommerceOrderConstants.
								ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP,
							"')"),
						"customFields")) {

				JSONObject orderMetadataJSONObject =
					CommerceOrderUtil.getOrderMetadataJSONObject(order);

				if (!orderMetadataJSONObject.has("subscriptionUpgradeKey") ||
					Validator.isNotNull(
						orderMetadataJSONObject.optString(
							"salesforceOpportunityId"))) {

					continue;
				}

				_provisioningIssueService.
					addSubscriptionUpgradeOrderWithoutOpportunityIssue(
						order.getId(),
						orderMetadataJSONObject.optString(
							"salesforceProjectId"));
			}
		}
		catch (Exception exception) {
			_log.error(
				"Unable to report subscription upgrade orders without a " +
					"Salesforce opportunity on application startup",
				exception);
		}
	}

	public void processSubscriptionUpgradeOrder(Order order) {
		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		String key = orderMetadataJSONObject.optString(
			"subscriptionUpgradeKey");
		String projectExternalReferenceCode = orderMetadataJSONObject.optString(
			"salesforceProjectId");

		long orderId = order.getId();
		LocalDate startLocalDate = LocalDate.now(ZoneOffset.UTC);

		SubscriptionUpgrade subscriptionUpgrade = null;

		try {
			subscriptionUpgrade = _keyedLock.withLock(
				StringBundler.concat(
					"subscription-upgrade-order#", order.getAccountId(), "#",
					key),
				() -> _processSubscriptionUpgradeOrder(
					key, orderId, projectExternalReferenceCode,
					startLocalDate));
		}
		catch (Exception exception) {
			_log.error(
				"Unable to process subscription upgrade order " + orderId,
				exception);

			_provisioningIssueService.addSubscriptionUpgradeOrderErrorIssue(
				exception, orderId, projectExternalReferenceCode);

			return;
		}

		if (subscriptionUpgrade != null) {
			_createSubscriptionUpgradeOpportunity(
				_getEndLocalDate(subscriptionUpgrade), orderId,
				projectExternalReferenceCode, startLocalDate);
		}
	}

	@Scheduled(
		cron = "${liferay.one.subscription.upgrade.entitlement.reconcile.cron}"
	)
	public void reconcileSubscriptionUpgradeOrderEntitlements() {
		if (!_reconciling.compareAndSet(false, true)) {
			return;
		}

		try {
			Instant instant = Instant.now(
			).minus(
				_RECONCILE_LOOKBACK_DAYS, ChronoUnit.DAYS
			).truncatedTo(
				ChronoUnit.SECONDS
			);

			for (Order order :
					_commerceOrderService.getOrders(
						StringBundler.concat(
							"orderStatus/any(x:(x eq ",
							CommerceOrderConstants.ORDER_STATUS_COMPLETED,
							")) and orderTypeExternalReferenceCode eq '",
							CommerceOrderConstants.
								ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP,
							"' and modifiedDate ge ", instant),
						"customFields")) {

				try {
					JSONObject orderMetadataJSONObject =
						CommerceOrderUtil.getOrderMetadataJSONObject(order);

					if (!_isSubscriptionUpgradeCMPOrder(
							order, orderMetadataJSONObject)) {

						continue;
					}

					_reconcileEntitlements(order, orderMetadataJSONObject);
				}
				catch (Exception exception) {
					_log.error(
						"Unable to reconcile the entitlements of " +
							"subscription upgrade order " + order.getId(),
						exception);
				}
			}
		}
		catch (Exception exception) {
			_log.error(
				"Unable to reconcile the entitlements of subscription " +
					"upgrade orders",
				exception);
		}
		finally {
			_reconciling.set(false);
		}
	}

	private void _cancelOrder(
		String message, Order order, String projectExternalReferenceCode) {

		long orderId = order.getId();

		try {
			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(order);

			_commerceOrderService.updateOrder(
				Map.of(
					"order-metadata",
					orderMetadataJSONObject.put(
						"subscriptionUpgradeError", message
					).toString()),
				orderId, CommerceOrderConstants.ORDER_STATUS_CANCELLED);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to cancel subscription upgrade order " + orderId,
				exception);

			_provisioningIssueService.addSubscriptionUpgradeOrderErrorIssue(
				exception, orderId, projectExternalReferenceCode);
		}
	}

	private void _checkOrder(
			Order order, String orderTypeExternalReferenceCode, Project project,
			SubscriptionUpgrade subscriptionUpgrade)
		throws Exception {

		if (!Objects.equals(order.getAccountId(), project.getAccountId())) {
			throw new SubscriptionUpgradeException(
				StringBundler.concat(
					"Project ", project.getExternalReferenceCode(),
					" does not belong to the account of order ",
					order.getId()));
		}

		BillingAddress billingAddress = order.getBillingAddress();

		if ((billingAddress == null) ||
			Validator.isNull(billingAddress.getCountryISOCode())) {

			throw new SubscriptionUpgradeException(
				StringBundler.concat(
					"Order ", order.getId(),
					" has no billing address country, and the Salesforce ",
					"opportunity needs one"));
		}

		if (!Objects.equals(
				order.getOrderTypeExternalReferenceCode(),
				orderTypeExternalReferenceCode)) {

			throw new SubscriptionUpgradeException(
				StringBundler.concat(
					"Order ", order.getId(), " has the order type ",
					order.getOrderTypeExternalReferenceCode(),
					" and the upgrade ", subscriptionUpgrade.getKey(),
					" needs ", orderTypeExternalReferenceCode));
		}

		if (Validator.isNotNull(order.getPaymentMethod())) {
			throw new SubscriptionUpgradeException(
				StringBundler.concat(
					"Order ", order.getId(), " has the payment method ",
					order.getPaymentMethod(),
					" and an upgrade is paid through Salesforce"));
		}

		OrderItem[] orderItems = order.getOrderItems();

		if ((orderItems == null) || (orderItems.length != 1) ||
			!Objects.equals(
				orderItems[0].getSkuExternalReferenceCode(),
				subscriptionUpgrade.getTargetSkuExternalReferenceCode()) ||
			(orderItems[0].getQuantity() == null) ||
			(BigDecimal.ONE.compareTo(orderItems[0].getQuantity()) != 0)) {

			throw new SubscriptionUpgradeException(
				StringBundler.concat(
					"Order ", order.getId(), " must have one unit of SKU ",
					subscriptionUpgrade.getTargetSkuExternalReferenceCode(),
					" and nothing else"));
		}
	}

	private void _createSubscriptionUpgradeOpportunity(
		LocalDate endLocalDate, long orderId,
		String projectExternalReferenceCode, LocalDate startLocalDate) {

		try {
			_commerceOrderService.createSubscriptionUpgradeOpportunity(
				endLocalDate, orderId, startLocalDate);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to create the Salesforce opportunity of subscription " +
					"upgrade order " + orderId,
				exception);

			_provisioningIssueService.
				addSubscriptionUpgradeOpportunityErrorIssue(
					exception, orderId, projectExternalReferenceCode);
		}
	}

	private Contract _fetchContract(SubscriptionUpgrade subscriptionUpgrade)
		throws Exception {

		Entitlement baseEntitlement = subscriptionUpgrade.getBaseEntitlement();

		if ((baseEntitlement == null) ||
			(baseEntitlement.getContractId() <= 0)) {

			return null;
		}

		return _contractService.fetchContract(baseEntitlement.getContractId());
	}

	private LocalDate _getEndLocalDate(
		SubscriptionUpgrade subscriptionUpgrade) {

		return LocalDate.ofInstant(
			subscriptionUpgrade.getContractEndDateInstant(), ZoneOffset.UTC);
	}

	private List<Long> _getOrderItemIds(long orderId) throws Exception {
		return TransformUtil.transform(
			_entitlementService.getOrderItemsWithoutEntitlements(
				orderId, _cmpSkuExternalReferenceCode),
			OrderItem::getId);
	}

	private Project _getProject(
			long orderId, String projectExternalReferenceCode)
		throws Exception {

		Matcher matcher = _projectExternalReferenceCodePattern.matcher(
			projectExternalReferenceCode);

		if (!matcher.matches()) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Order " + orderId +
						" has an invalid project external reference code");
			}

			throw new SubscriptionUpgradeException(
				_getRefusedMessage(orderId, projectExternalReferenceCode));
		}

		Project project = _projectService.fetchProject(
			projectExternalReferenceCode);

		if (project == null) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"No project exists with the external reference code of " +
						"order " + orderId);
			}

			throw new SubscriptionUpgradeException(
				_getRefusedMessage(orderId, projectExternalReferenceCode));
		}

		return project;
	}

	private String _getRefusedMessage(
		long orderId, String projectExternalReferenceCode) {

		return StringBundler.concat(
			"The creator of order ", orderId, " cannot upgrade project ",
			projectExternalReferenceCode);
	}

	private SubscriptionUpgradePrice _getSubscriptionUpgradePrice(
			Project project, LocalDate startLocalDate,
			SubscriptionUpgrade subscriptionUpgrade)
		throws Exception {

		try {
			return _subscriptionUpgradeService.getSubscriptionUpgradePrice(
				startLocalDate, project, subscriptionUpgrade);
		}
		catch (ResponseStatusException responseStatusException) {
			if (!Objects.equals(
					responseStatusException.getStatusCode(),
					HttpStatus.NOT_FOUND)) {

				throw responseStatusException;
			}

			throw new SubscriptionUpgradeException(
				"No price is available for the upgrade " +
					subscriptionUpgrade.getKey(),
				responseStatusException);
		}
	}

	private boolean _hasBlockingOrder(
			Contract contract, Order order,
			String orderTypeExternalReferenceCode, Project project,
			SubscriptionUpgrade subscriptionUpgrade)
		throws Exception {

		for (Order accountOrder :
				_commerceOrderService.getOrders(
					StringBundler.concat(
						"accountId/any(x:x eq ", project.getAccountId(),
						") and orderTypeExternalReferenceCode eq '",
						orderTypeExternalReferenceCode, "'"),
					"customFields")) {

			if (Objects.equals(accountOrder.getId(), order.getId()) ||
				Objects.equals(
					accountOrder.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_CANCELLED)) {

				continue;
			}

			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(accountOrder);

			if (!Objects.equals(
					accountOrder.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_PROCESSING) &&
				Validator.isNull(
					orderMetadataJSONObject.optString(
						"salesforceOpportunityId"))) {

				continue;
			}

			String salesforceContractId = orderMetadataJSONObject.optString(
				"salesforceContractId");

			if (Validator.isNotNull(salesforceContractId) &&
				!Objects.equals(
					salesforceContractId,
					contract.getExternalReferenceCode())) {

				continue;
			}

			if (Objects.equals(
					orderMetadataJSONObject.optString("salesforceProjectId"),
					project.getExternalReferenceCode()) &&
				Objects.equals(
					orderMetadataJSONObject.optString("subscriptionUpgradeKey"),
					subscriptionUpgrade.getKey())) {

				return true;
			}
		}

		return false;
	}

	private boolean _hasPrice(OrderItem orderItem, BigDecimal price) {
		if (!Objects.equals(orderItem.getPriceManuallyAdjusted(), true)) {
			return false;
		}

		BigDecimal[] orderItemPrices = {
			orderItem.getFinalPrice(), orderItem.getFinalPriceWithTaxAmount(),
			orderItem.getUnitPrice(), orderItem.getUnitPriceWithTaxAmount()
		};

		for (BigDecimal orderItemPrice : orderItemPrices) {
			if ((orderItemPrice == null) ||
				(price.compareTo(orderItemPrice) != 0)) {

				return false;
			}
		}

		return true;
	}

	private boolean _isSubscriptionUpgradeCMPOrder(
		Order order, JSONObject orderMetadataJSONObject) {

		if (Objects.equals(
				orderMetadataJSONObject.optString("subscriptionUpgradeKey"),
				CMPSubscriptionUpgradeChecker.KEY) &&
			CommerceOrderUtil.isSubscriptionUpgradeOrder(
				order, orderMetadataJSONObject)) {

			return true;
		}

		return false;
	}

	private SubscriptionUpgrade _processSubscriptionUpgradeOrder(
			String key, long orderId, String projectExternalReferenceCode,
			LocalDate startLocalDate)
		throws Exception {

		Order order = _commerceOrderService.fetchCommerceOrder(orderId);

		if ((order == null) ||
			!Objects.equals(
				order.getOrderStatus(),
				CommerceOrderConstants.ORDER_STATUS_PENDING)) {

			return null;
		}

		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		if (Validator.isNotNull(
				orderMetadataJSONObject.optString("salesforceOpportunityId"))) {

			if (_log.isInfoEnabled()) {
				_log.info(
					"Skipping subscription upgrade order " + orderId +
						" that already has a Salesforce opportunity");
			}

			return null;
		}

		try {
			UserAccount userAccount =
				_userAccountService.fetchUserAccountByEmailAddress(
					order.getCreatorEmailAddress());

			if (userAccount == null) {
				throw new SubscriptionUpgradeException(
					"No user exists for the creator of order " + orderId);
			}

			Project project = _getProject(
				orderId, projectExternalReferenceCode);

			SubscriptionUpgrade subscriptionUpgrade =
				_subscriptionUpgradeService.getSubscriptionUpgrade(
					key, project, userAccount);

			String orderTypeExternalReferenceCode =
				_orderTypeExternalReferenceCodes.get(
					subscriptionUpgrade.getType());

			if (orderTypeExternalReferenceCode == null) {
				throw new SubscriptionUpgradeException(
					"No order type exists for the upgrade " + key);
			}

			_checkOrder(
				order, orderTypeExternalReferenceCode, project,
				subscriptionUpgrade);

			Contract contract = _fetchContract(subscriptionUpgrade);

			if (contract == null) {
				throw new SubscriptionUpgradeException(
					StringBundler.concat(
						"Project ", projectExternalReferenceCode,
						" has no contract for the upgrade ", key));
			}

			if (_hasBlockingOrder(
					contract, order, orderTypeExternalReferenceCode, project,
					subscriptionUpgrade)) {

				throw new SubscriptionUpgradeException(
					StringBundler.concat(
						"Project ", projectExternalReferenceCode,
						" already has an order for the upgrade ", key));
			}

			LocalDate endLocalDate = _getEndLocalDate(subscriptionUpgrade);

			if (startLocalDate.isAfter(endLocalDate)) {
				throw new SubscriptionUpgradeException(
					StringBundler.concat(
						"The contract of the upgrade ", key, " ended on ",
						endLocalDate));
			}

			SubscriptionUpgradePrice subscriptionUpgradePrice =
				_getSubscriptionUpgradePrice(
					project, startLocalDate, subscriptionUpgrade);

			if (!StringUtil.equalsIgnoreCase(
					order.getCurrencyCode(),
					subscriptionUpgradePrice.getCurrencyCode())) {

				throw new SubscriptionUpgradeException(
					StringBundler.concat(
						"Order ", orderId, " is in ", order.getCurrencyCode(),
						" and the upgrade ", key, " is priced in ",
						subscriptionUpgradePrice.getCurrencyCode()));
			}

			_updateOrder(
				contract, order, project, startLocalDate, subscriptionUpgrade,
				subscriptionUpgradePrice);

			return subscriptionUpgrade;
		}
		catch (PrincipalException | SubscriptionUpgradeException exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to process subscription upgrade order " + orderId,
					exception);
			}

			String message = exception.getMessage();

			if (exception instanceof PrincipalException) {
				message = _getRefusedMessage(
					orderId, projectExternalReferenceCode);
			}

			_cancelOrder(message, order, projectExternalReferenceCode);

			return null;
		}
	}

	private void _reconcileEntitlements(
		Order order, JSONObject orderMetadataJSONObject) {

		long orderId = order.getId();

		try {
			List<Long> orderItemIds = _getOrderItemIds(orderId);

			if (orderItemIds.isEmpty()) {
				return;
			}
		}
		catch (Exception exception) {
			if (_log.isDebugEnabled()) {
				_log.debug(exception);
			}
		}

		Exception exception1 = null;

		try {
			_entitlementService.generateOrderEntitlements(orderId);
		}
		catch (Exception exception2) {
			exception1 = exception2;
		}

		List<Long> orderItemIds = new ArrayList<>();

		try {
			orderItemIds = _getOrderItemIds(orderId);

			if (orderItemIds.isEmpty()) {
				return;
			}
		}
		catch (Exception exception2) {
			if (exception1 == null) {
				exception1 = exception2;
			}
		}

		_reportIssue(exception1, order, orderItemIds, orderMetadataJSONObject);
	}

	private void _reportIssue(
		Exception exception1, Order order, List<Long> orderItemIds,
		JSONObject orderMetadataJSONObject) {

		long orderId = order.getId();

		String message = StringBundler.concat(
			"Unable to generate the entitlements of order items ", orderItemIds,
			" of subscription upgrade order ", orderId);

		if (orderMetadataJSONObject.optBoolean(
				"subscriptionUpgradeEntitlementIssueReported") ||
			_reportedOrderIds.contains(orderId)) {

			if (_log.isWarnEnabled()) {
				_log.warn(message, exception1);
			}

			return;
		}

		_log.error(message, exception1);

		try {
			_provisioningIssueService.
				addSubscriptionUpgradeEntitlementErrorIssue(
					exception1, orderId, orderItemIds,
					orderMetadataJSONObject.optString("salesforceProjectId"));
		}
		catch (Exception exception2) {
			_log.error(
				"Unable to add the Jira issue for subscription upgrade order " +
					orderId,
				exception2);

			return;
		}

		_reportedOrderIds.add(orderId);

		try {
			_commerceOrderService.patchOrderCustomFields(
				orderId,
				Map.of(
					"order-metadata",
					orderMetadataJSONObject.put(
						"subscriptionUpgradeEntitlementIssueReported", true
					).toString()));
		}
		catch (Exception exception2) {
			_log.error(
				"Unable to remember the Jira issue of subscription upgrade " +
					"order " + orderId,
				exception2);
		}
	}

	private void _updateOrder(
			Contract contract, Order order, Project project,
			LocalDate startLocalDate, SubscriptionUpgrade subscriptionUpgrade,
			SubscriptionUpgradePrice subscriptionUpgradePrice)
		throws Exception {

		Order patchOrder = new Order();

		Map<String, Object> customFields = new HashMap<>();

		customFields.put("contractId", contract.getId());
		customFields.put(
			"order-metadata",
			new JSONObject(
			).put(
				"salesforceContractId", contract.getExternalReferenceCode()
			).put(
				"salesforceProjectId", project.getExternalReferenceCode()
			).put(
				"subscriptionUpgradeCredit",
				subscriptionUpgradePrice.getCredit()
			).put(
				"subscriptionUpgradeCurrentSkuExternalReferenceCode",
				subscriptionUpgrade.getCurrentSkuExternalReferenceCode()
			).put(
				"subscriptionUpgradeEndDate",
				String.valueOf(_getEndLocalDate(subscriptionUpgrade))
			).put(
				"subscriptionUpgradeKey", subscriptionUpgrade.getKey()
			).put(
				"subscriptionUpgradeStartDate", String.valueOf(startLocalDate)
			).toString());
		customFields.put("projectName", project.getName());
		customFields.put(
			"salesforceProjectId", project.getExternalReferenceCode());

		BigDecimal total = subscriptionUpgradePrice.getTotal();

		patchOrder.setCustomFields(() -> customFields);
		patchOrder.setOrderStatus(
			() -> CommerceOrderConstants.ORDER_STATUS_PROCESSING);
		patchOrder.setSubtotal(() -> total);
		patchOrder.setSubtotalWithTaxAmount(() -> total);
		patchOrder.setTaxAmount(() -> BigDecimal.ZERO);
		patchOrder.setTotal(() -> total);
		patchOrder.setTotalWithTaxAmount(() -> total);

		try {
			for (OrderItem orderItem : order.getOrderItems()) {
				if (_hasPrice(orderItem, total)) {
					continue;
				}

				OrderItem patchOrderItem = new OrderItem();

				patchOrderItem.setFinalPrice(() -> total);
				patchOrderItem.setFinalPriceWithTaxAmount(() -> total);
				patchOrderItem.setPriceManuallyAdjusted(() -> true);
				patchOrderItem.setUnitPrice(() -> total);
				patchOrderItem.setUnitPriceWithTaxAmount(() -> total);

				_commerceOrderItemService.patchOrderItem(
					orderItem.getId(), patchOrderItem);
			}

			_commerceOrderService.patchOrder(patchOrder, order.getId());
		}
		catch (Exception exception) {
			throw new SubscriptionUpgradeException(
				"Unable to write the upgrade to order " + order.getId(),
				exception);
		}
	}

	private static final int _RECONCILE_LOOKBACK_DAYS = 7;

	private static final Log _log = LogFactory.getLog(
		SubscriptionUpgradeOrderService.class);

	private static final Map<String, String> _orderTypeExternalReferenceCodes =
		Map.of(
			ProductSpecificationConstants.SOLUTION_TYPE_AI_HUB, "AI_HUB",
			ProductSpecificationConstants.SOLUTION_TYPE_CMP,
			CommerceOrderConstants.ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP);
	private static final Pattern _projectExternalReferenceCodePattern =
		Pattern.compile("[A-Za-z0-9_-]+");

	@Value(
		"${liferay.one.subscription.upgrade.cmp.sku.external.reference.code}"
	)
	private String _cmpSkuExternalReferenceCode;

	@Autowired
	private CommerceOrderItemService _commerceOrderItemService;

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private ContractService _contractService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private KeyedLock _keyedLock;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private ProvisioningIssueService _provisioningIssueService;

	private final AtomicBoolean _reconciling = new AtomicBoolean();
	private final Set<Long> _reportedOrderIds = ConcurrentHashMap.newKeySet();

	@Autowired
	private SubscriptionUpgradeService _subscriptionUpgradeService;

	@Autowired
	private UserAccountService _userAccountService;

}