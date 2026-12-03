/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.exception.SalesforceOpportunityException;
import com.liferay.one.exception.SubscriptionUpgradeException;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Project;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.math.BigDecimal;

import java.time.LocalDate;
import java.time.ZoneOffset;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ricardo Mariz
 */
@Component
public class SubscriptionUpgradeOrderService {

	/**
	 * Turns an order that a customer placed for an upgrade in the middle of a
	 * contract into the order of that upgrade. The customer checks the order
	 * out like any other purchase, with the project and the key of the upgrade
	 * in the order metadata, and the order arrives here Pending. An order that
	 * the project cannot buy is canceled. Any other order gets the prorated
	 * price and the contract, becomes Processing, and is sent to Salesforce. It
	 * stays Processing, with no payment, until Salesforce closes the
	 * opportunity. An order that fails for any other reason stays Pending, and
	 * the team is told through a Jira issue, because nothing writes to the
	 * order after checkout to process it again. The orders of one upgrade are
	 * processed one at a time for each account. The lock is keyed by the
	 * account of the order and not by the project that the customer wrote,
	 * because the same project can be written in more than one way.
	 */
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

		if (_hasProcessingOrder(
				order, orderTypeExternalReferenceCode, project,
				subscriptionUpgrade)) {

			throw new SubscriptionUpgradeException(
				StringBundler.concat(
					"Project ", project.getExternalReferenceCode(),
					" already has an order for the upgrade ",
					subscriptionUpgrade.getKey()));
		}
	}

	/**
	 * Sends the order to Salesforce with the term that was priced. Only a
	 * request that was answered with a 429 status is sent again. Any other 4xx
	 * answer would repeat. A 408 or 5xx status, a timeout, or a failure after
	 * the request may have left an opportunity behind, and a second request
	 * would create another one. The order is kept when every
	 * attempt fails, and the team is told through a Jira issue.
	 */
	private void _createSubscriptionUpgradeOpportunity(
		LocalDate endLocalDate, long orderId,
		String projectExternalReferenceCode, LocalDate startLocalDate) {

		for (int i = 1; i <= _OPPORTUNITY_MAX_ATTEMPTS; i++) {
			try {
				_commerceOrderService.createSubscriptionUpgradeOpportunity(
					endLocalDate, orderId, startLocalDate);

				return;
			}
			catch (Exception exception) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to create the Salesforce opportunity of ",
							"subscription upgrade order ", orderId,
							" on attempt ", i),
						exception);
				}

				if ((i < _OPPORTUNITY_MAX_ATTEMPTS) &&
					_isRetriable(exception)) {

					try {
						Thread.sleep(_opportunityRetryMillis * i);

						continue;
					}
					catch (InterruptedException interruptedException) {
						if (_log.isDebugEnabled()) {
							_log.debug(interruptedException);
						}

						_provisioningIssueService.
							addSubscriptionUpgradeOpportunityErrorIssue(
								exception, orderId,
								projectExternalReferenceCode);

						Thread thread = Thread.currentThread();

						thread.interrupt();

						return;
					}
				}

				_provisioningIssueService.
					addSubscriptionUpgradeOpportunityErrorIssue(
						exception, orderId, projectExternalReferenceCode);

				return;
			}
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

	/**
	 * Returns the project that the order names. The external reference code
	 * comes from the customer and becomes part of a request path, so only a
	 * code made of letters, digits, hyphens, and underscores is looked up.
	 */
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

	/**
	 * Returns the reason that the customer can read in the order when the
	 * project does not exist or the creator has no role in it. The two cases
	 * get the same reason, so an order cannot be used to find out which
	 * projects exist.
	 */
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

	/**
	 * Returns whether another order of the project is Processing for the same
	 * upgrade. The orders are found through the search index, which shows a
	 * new status only about a second after it is written, so an order that
	 * the previous run just set to Processing can still be indexed as Pending.
	 * The search filters only on the account and the order type, which do not
	 * change after checkout, and the status is read from each order, which
	 * the portal loads from the database.
	 */
	private boolean _hasProcessingOrder(
			Order order, String orderTypeExternalReferenceCode, Project project,
			SubscriptionUpgrade subscriptionUpgrade)
		throws Exception {

		for (Order accountOrder :
				_commerceOrderService.getOrders(
					StringBundler.concat(
						"accountId/any(x:x eq ", project.getAccountId(),
						") and orderTypeExternalReferenceCode eq '",
						orderTypeExternalReferenceCode, "'"))) {

			if (Objects.equals(accountOrder.getId(), order.getId()) ||
				!Objects.equals(
					accountOrder.getOrderStatus(),
					CommerceOrderConstants.ORDER_STATUS_PROCESSING)) {

				continue;
			}

			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(accountOrder);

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

	private boolean _isRetriable(Exception exception) {
		if (exception instanceof SalesforceOpportunityException) {
			SalesforceOpportunityException salesforceOpportunityException =
				(SalesforceOpportunityException)exception;

			return salesforceOpportunityException.isRetriable();
		}

		return false;
	}

	/**
	 * Returns the upgrade of the order when the order became Processing, or
	 * <code>null</code> otherwise. The order is read again under the lock,
	 * because each write to it runs the order update action again, and only
	 * the first run may find it Pending. The portal sends that action from
	 * its own executor and does not wait for the answer, so a write made under
	 * the lock returns while the run it caused waits for the lock, and that
	 * run then finds the order Processing or canceled. An order that already
	 * has a Salesforce opportunity is skipped, because Salesforce completes
	 * the order through Pending when it closes the opportunity, and a run that
	 * found it Pending then would send it again. The project, the key, and the
	 * cart come from the customer, so each of them is checked here.
	 */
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
				_userAccountService.getUserAccountByEmailAddress(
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

	/**
	 * Writes the prorated price, the contract, the term that was priced, and
	 * the Processing status. A customer cannot set them, and the order was
	 * checked out at the list price. The upgrade has no tax on the order, so
	 * the subtotal, the total, and the amounts with tax all get the prorated
	 * price, none of them stays at the list price, and the tax is zero even if
	 * the cart was taxed before checkout. The order metadata is
	 * written anew with only the keys of an upgrade, because the customer
	 * wrote it at checkout, and an opportunity ID or a provisioning form in it
	 * would change what is sent to Salesforce. An item that already has the
	 * price is not written again, because each write runs the order update
	 * action again. An order that cannot be written is canceled, so it does
	 * not stay Pending with a price that nobody confirmed.
	 */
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

	private static final int _OPPORTUNITY_MAX_ATTEMPTS = 3;

	private static final Log _log = LogFactory.getLog(
		SubscriptionUpgradeOrderService.class);

	private static final Map<String, String> _orderTypeExternalReferenceCodes =
		Map.of(
			ProductSpecificationConstants.SOLUTION_TYPE_AI_HUB, "AI_HUB",
			ProductSpecificationConstants.SOLUTION_TYPE_CMP,
			CommerceOrderConstants.ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP);
	private static final Pattern _projectExternalReferenceCodePattern =
		Pattern.compile("[A-Za-z0-9_-]+");

	@Autowired
	private CommerceOrderItemService _commerceOrderItemService;

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private ContractService _contractService;

	@Autowired
	private KeyedLock _keyedLock;

	@Value("${liferay.one.subscription.upgrade.opportunity.retry.millis:1000}")
	private long _opportunityRetryMillis;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private ProvisioningIssueService _provisioningIssueService;

	@Autowired
	private SubscriptionUpgradeService _subscriptionUpgradeService;

	@Autowired
	private UserAccountService _userAccountService;

}