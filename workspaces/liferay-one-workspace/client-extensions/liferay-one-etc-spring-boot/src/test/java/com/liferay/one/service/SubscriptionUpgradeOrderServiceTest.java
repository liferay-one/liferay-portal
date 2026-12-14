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
import com.liferay.one.exception.SalesforceOpportunityException;
import com.liferay.one.exception.SubscriptionUpgradeException;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Project;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.subscription.upgrade.SubscriptionUpgradeCheckerTestUtil;
import com.liferay.one.util.KeyedLock;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ricardo Mariz
 */
@DisplayName(
	"[SVC-SUBSCRIPTIONUPGRADEORDERSERVICE] SubscriptionUpgradeOrderService"
)
public class SubscriptionUpgradeOrderServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_cmpSkuExternalReferenceCode",
			"SKU_CMP");
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_commerceOrderItemService",
			_commerceOrderItemService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_commerceOrderService",
			_commerceOrderService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_contractService",
			_contractService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_keyedLock", new KeyedLock());
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_projectService",
			_projectService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_provisioningIssueService",
			_provisioningIssueService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_subscriptionUpgradeService",
			_subscriptionUpgradeService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_userAccountService",
			_userAccountService);

		_order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		Mockito.when(
			_commerceOrderService.fetchCommerceOrder(_ORDER_ID)
		).thenReturn(
			_order
		);

		Contract contract = Mockito.mock(Contract.class);

		Mockito.when(
			contract.getExternalReferenceCode()
		).thenReturn(
			"CONTRACT"
		);

		Mockito.when(
			contract.getId()
		).thenReturn(
			_CONTRACT_ID
		);

		Mockito.when(
			_contractService.fetchContract(_CONTRACT_ID)
		).thenReturn(
			contract
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_project
		);

		Mockito.when(
			_subscriptionUpgradeService.getSubscriptionUpgrade(
				_KEY, _project, _userAccount)
		).thenReturn(
			_subscriptionUpgrade
		);

		Mockito.when(
			_subscriptionUpgradeService.getSubscriptionUpgradePrice(
				ArgumentMatchers.any(LocalDate.class),
				ArgumentMatchers.eq(_project),
				ArgumentMatchers.eq(_subscriptionUpgrade))
		).thenReturn(
			new SubscriptionUpgradePrice(
				Instant.parse("2027-09-30T00:00:00Z"),
				new BigDecimal("-1750.00"), "USD", null, _KEY, 0, 7,
				new BigDecimal("58.33"), new BigDecimal("10000"), null, null,
				new BigDecimal("5833.33"))
		);

		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(
				"buyer@liferay.com")
		).thenReturn(
			_userAccount
		);
	}

	@Test
	public void testOnApplicationReadyReportsProcessingOrdersWithoutOpportunity()
		throws Exception {

		Order opportunityOrder = _createProcessingOrder(
			80,
			"{\"salesforceOpportunityId\": \"006TEST\", " +
				"\"salesforceProjectId\": \"PROJECT\", " +
					"\"subscriptionUpgradeKey\": \"liferay-platform-cmp\"}");
		Order purchaseOrder = _createProcessingOrder(
			81, "{\"salesforceProjectId\": \"PROJECT\"}");
		Order stoppedOrder = _createProcessingOrder(
			82,
			"{\"salesforceProjectId\": \"PROJECT\", " +
				"\"subscriptionUpgradeKey\": \"liferay-platform-cmp\"}");

		Mockito.when(
			_commerceOrderService.getOrders(
				"orderStatus/any(x:(x eq 10)) and " +
					"orderTypeExternalReferenceCode in ('AI_HUB', 'CMP')",
				"customFields")
		).thenReturn(
			List.of(opportunityOrder, purchaseOrder, stoppedOrder)
		);

		_subscriptionUpgradeOrderService.onApplicationReady();

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeOrderWithoutOpportunityIssue(
			82, _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Mockito.verifyNoMoreInteractions(_provisioningIssueService);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testOnApplicationReadySwallowsFailure() throws Exception {
		Mockito.when(
			_commerceOrderService.getOrders(
				ArgumentMatchers.anyString(), ArgumentMatchers.anyString())
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		_subscriptionUpgradeOrderService.onApplicationReady();

		Mockito.verifyNoInteractions(_provisioningIssueService);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrder() throws Exception {
		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		ArgumentCaptor<OrderItem> orderItemArgumentCaptor =
			ArgumentCaptor.forClass(OrderItem.class);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItem(
			ArgumentMatchers.eq(_ORDER_ITEM_ID),
			orderItemArgumentCaptor.capture()
		);

		OrderItem patchOrderItem = orderItemArgumentCaptor.getValue();

		Assertions.assertEquals(
			new BigDecimal("5833.33"), patchOrderItem.getFinalPrice());
		Assertions.assertEquals(
			new BigDecimal("5833.33"),
			patchOrderItem.getFinalPriceWithTaxAmount());
		Assertions.assertTrue(patchOrderItem.getPriceManuallyAdjusted());
		Assertions.assertEquals(
			new BigDecimal("5833.33"), patchOrderItem.getUnitPrice());
		Assertions.assertEquals(
			new BigDecimal("5833.33"),
			patchOrderItem.getUnitPriceWithTaxAmount());

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrder(
			orderArgumentCaptor.capture(), ArgumentMatchers.eq(_ORDER_ID)
		);

		Order patchOrder = orderArgumentCaptor.getValue();

		Assertions.assertEquals(
			CommerceOrderConstants.ORDER_STATUS_PROCESSING,
			patchOrder.getOrderStatus());
		Assertions.assertNull(patchOrder.getPaymentStatus());
		Assertions.assertEquals(
			new BigDecimal("5833.33"), patchOrder.getSubtotal());
		Assertions.assertEquals(
			new BigDecimal("5833.33"), patchOrder.getSubtotalWithTaxAmount());
		Assertions.assertEquals(BigDecimal.ZERO, patchOrder.getTaxAmount());
		Assertions.assertEquals(
			new BigDecimal("5833.33"), patchOrder.getTotal());
		Assertions.assertEquals(
			new BigDecimal("5833.33"), patchOrder.getTotalWithTaxAmount());

		Map<String, Object> customFields =
			(Map<String, Object>)patchOrder.getCustomFields();

		Assertions.assertEquals(_CONTRACT_ID, customFields.get("contractId"));
		Assertions.assertEquals("Project", customFields.get("projectName"));
		Assertions.assertEquals(
			_PROJECT_EXTERNAL_REFERENCE_CODE,
			customFields.get("salesforceProjectId"));

		JSONObject orderMetadataJSONObject = new JSONObject(
			(String)customFields.get("order-metadata"));

		Assertions.assertEquals(
			"CONTRACT",
			orderMetadataJSONObject.getString("salesforceContractId"));
		Assertions.assertEquals(
			_PROJECT_EXTERNAL_REFERENCE_CODE,
			orderMetadataJSONObject.getString("salesforceProjectId"));
		Assertions.assertEquals(
			"2027-09-30",
			orderMetadataJSONObject.getString("subscriptionUpgradeEndDate"));
		Assertions.assertEquals(
			0,
			new BigDecimal(
				"-1750.00"
			).compareTo(
				orderMetadataJSONObject.getBigDecimal(
					"subscriptionUpgradeCredit")
			));
		Assertions.assertEquals(
			"SKU_PLATFORM",
			orderMetadataJSONObject.getString(
				"subscriptionUpgradeCurrentSkuExternalReferenceCode"));
		Assertions.assertEquals(
			_KEY, orderMetadataJSONObject.getString("subscriptionUpgradeKey"));

		ArgumentCaptor<LocalDate> priceLocalDateArgumentCaptor =
			ArgumentCaptor.forClass(LocalDate.class);

		Mockito.verify(
			_subscriptionUpgradeService
		).getSubscriptionUpgradePrice(
			priceLocalDateArgumentCaptor.capture(),
			ArgumentMatchers.eq(_project),
			ArgumentMatchers.eq(_subscriptionUpgrade)
		);

		LocalDate startLocalDate = priceLocalDateArgumentCaptor.getValue();

		Assertions.assertEquals(
			String.valueOf(startLocalDate),
			orderMetadataJSONObject.getString("subscriptionUpgradeStartDate"));

		Mockito.verify(
			_commerceOrderService
		).createSubscriptionUpgradeOpportunity(
			_END_LOCAL_DATE, _ORDER_ID, startLocalDate
		);

		Mockito.verifyNoInteractions(_provisioningIssueService);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsACartWithAnotherSku()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
				"SKU_OTHER"));

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("must have one unit of SKU SKU_CMP");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsACartWithMoreThanOneUnit()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 2,
				"SKU_CMP"));

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("must have one unit of SKU SKU_CMP");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderInAnotherCurrency()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		order.setCurrencyCode(() -> "EUR");

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled(
			"Order 55 is in EUR and the upgrade liferay-platform-cmp is " +
				"priced in USD");

		Mockito.verifyNoInteractions(_commerceOrderItemService);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderOfAProjectWithAnInvalidExternalReferenceCode()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				new JSONObject(
				).put(
					"salesforceProjectId", "../accounts/9"
				).put(
					"subscriptionUpgradeKey", _KEY
				).toString()));

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(order);

		_verifyCanceled(
			"The creator of order 55 cannot upgrade project ../accounts/9");

		Mockito.verifyNoInteractions(_projectService);
		Mockito.verifyNoInteractions(_subscriptionUpgradeService);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderOfAnUnknownProject()
		throws Exception {

		Mockito.when(
			_projectService.fetchProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			null
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled(
			"The creator of order 55 cannot upgrade project PROJECT");

		Mockito.verifyNoInteractions(_subscriptionUpgradeService);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderOfAnotherAccount()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				10, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
				"SKU_CMP"));

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("does not belong to the account of order");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderThatCannotBeWritten()
		throws Exception {

		Mockito.doThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		).when(
			_commerceOrderService
		).patchOrder(
			ArgumentMatchers.any(Order.class), ArgumentMatchers.eq(_ORDER_ID)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		String subscriptionUpgradeError = _getSubscriptionUpgradeError();

		Assertions.assertTrue(
			subscriptionUpgradeError.contains(
				"Unable to write the upgrade to order 55"));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderWhoseCreatorIsNotAUser()
		throws Exception {

		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(
				"buyer@liferay.com")
		).thenReturn(
			null
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("No user exists for the creator of order 55");

		Mockito.verifyNoInteractions(_subscriptionUpgradeService);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderWhoseItemCannotBeWritten()
		throws Exception {

		Mockito.doThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		).when(
			_commerceOrderItemService
		).patchOrderItem(
			ArgumentMatchers.eq(_ORDER_ITEM_ID),
			ArgumentMatchers.any(OrderItem.class)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("Unable to write the upgrade to order 55");

		Mockito.verifyNoInteractions(_provisioningIssueService);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderWithAPaymentMethod()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		order.setPaymentMethod(() -> "paypal-integration");

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("has the payment method paypal-integration");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderWithAnotherOrderType()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				9, CommerceOrderConstants.ORDER_STATUS_PENDING, "AI_HUB", 1,
				"SKU_CMP"));

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("needs CMP");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnOrderWithoutABillingAddressCountry()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		order.setBillingAddress(BillingAddress::new);

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("has no billing address country");

		Mockito.clearInvocations(_commerceOrderService);

		order.setBillingAddress(() -> null);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("has no billing address country");

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnUpgradeThatTheProjectCannotBuy()
		throws Exception {

		Mockito.when(
			_subscriptionUpgradeService.getSubscriptionUpgrade(
				_KEY, _project, _userAccount)
		).thenThrow(
			new SubscriptionUpgradeException("cannot buy the upgrade")
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("cannot buy the upgrade");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnUpgradeWhoseContractEnded()
		throws Exception {

		Mockito.when(
			_subscriptionUpgradeService.getSubscriptionUpgrade(
				_KEY, _project, _userAccount)
		).thenReturn(
			new SubscriptionUpgrade(
				SubscriptionUpgradeCheckerTestUtil.createEntitlement(
					_CONTRACT_ID, 1, "SKU_PLATFORM"),
				null, null, Instant.parse("2020-09-30T00:00:00Z"),
				"SKU_PLATFORM", _KEY, "CMP", 100, "SKU_CMP", "cmp")
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled(
			"The contract of the upgrade liferay-platform-cmp ended on " +
				"2020-09-30");

		Mockito.verify(
			_subscriptionUpgradeService, Mockito.never()
		).getSubscriptionUpgradePrice(
			ArgumentMatchers.any(LocalDate.class), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnUpgradeWithoutContract()
		throws Exception {

		Mockito.when(
			_contractService.fetchContract(_CONTRACT_ID)
		).thenReturn(
			null
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("has no contract for the upgrade");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsAnUpgradeWithoutPrice()
		throws Exception {

		Mockito.when(
			_subscriptionUpgradeService.getSubscriptionUpgradePrice(
				ArgumentMatchers.any(LocalDate.class),
				ArgumentMatchers.eq(_project),
				ArgumentMatchers.eq(_subscriptionUpgrade))
		).thenThrow(
			new ResponseStatusException(HttpStatus.NOT_FOUND)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("No price is available for the upgrade");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsTheOrderOfAUserWithoutRole()
		throws Exception {

		Mockito.when(
			_subscriptionUpgradeService.getSubscriptionUpgrade(
				_KEY, _project, _userAccount)
		).thenThrow(
			new PrincipalException(String.valueOf(UUID.randomUUID()))
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled(
			"The creator of order 55 cannot upgrade project PROJECT");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsTheSecondOrderOfAnUpgrade()
		throws Exception {

		Order processingOrder = _createProcessingOrder(
			72, _getOrderMetadataJSON("CONTRACT", null));

		Mockito.when(
			_commerceOrderService.getOrders(
				"accountId/any(x:x eq 9) and orderTypeExternalReferenceCode " +
					"eq 'CMP'",
				"customFields")
		).thenReturn(
			List.of(processingOrder)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("already has an order for the upgrade");

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.eq(_END_LOCAL_DATE),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.any(LocalDate.class)
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsTheSecondOrderOfAnUpgradeThatHasAnOpportunity()
		throws Exception {

		for (int orderStatus :
				new int[] {
					CommerceOrderConstants.ORDER_STATUS_COMPLETED,
					CommerceOrderConstants.ORDER_STATUS_PENDING
				}) {

			Mockito.clearInvocations(_commerceOrderService);

			Order opportunityOrder = _createProcessingOrder(
				72, _getOrderMetadataJSON("CONTRACT", "006TEST"));

			opportunityOrder.setOrderStatus(() -> orderStatus);

			Mockito.when(
				_commerceOrderService.getOrders(
					ArgumentMatchers.anyString(),
					ArgumentMatchers.eq("customFields"))
			).thenReturn(
				List.of(opportunityOrder)
			);

			_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
				_order);

			_verifyCanceled("already has an order for the upgrade");

			Mockito.verify(
				_commerceOrderService, Mockito.never()
			).createSubscriptionUpgradeOpportunity(
				ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
				ArgumentMatchers.any()
			);
		}
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderCancelsTheSecondOrderOfAnUpgradeWithoutAContractInItsMetadata()
		throws Exception {

		Mockito.when(
			_commerceOrderService.getOrders(
				ArgumentMatchers.anyString(),
				ArgumentMatchers.eq("customFields"))
		).thenReturn(
			List.of(
				_createProcessingOrder(72, _getOrderMetadataJSON(null, null)))
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		_verifyCanceled("already has an order for the upgrade");
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderDoesNotSendAgainWhenSalesforceFails()
		throws Exception {

		SalesforceOpportunityException salesforceOpportunityException =
			new SalesforceOpportunityException(
				String.valueOf(UUID.randomUUID()), 429, null);

		Mockito.doThrow(
			salesforceOpportunityException
		).when(
			_commerceOrderService
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.eq(_END_LOCAL_DATE),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.any(LocalDate.class)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verify(
			_commerceOrderService
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.eq(_END_LOCAL_DATE),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.any(LocalDate.class)
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeOpportunityErrorIssue(
			salesforceOpportunityException, _ORDER_ID,
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderDoesNotWriteAnItemThatHasThePrice()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		OrderItem orderItem = order.getOrderItems()[0];

		orderItem.setFinalPrice(() -> new BigDecimal("5833.33"));
		orderItem.setFinalPriceWithTaxAmount(() -> new BigDecimal("5833.33"));
		orderItem.setPriceManuallyAdjusted(() -> true);
		orderItem.setUnitPrice(() -> new BigDecimal("5833.33"));
		orderItem.setUnitPriceWithTaxAmount(() -> new BigDecimal("5833.33"));

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verifyNoInteractions(_commerceOrderItemService);

		Mockito.verify(
			_commerceOrderService
		).patchOrder(
			ArgumentMatchers.any(Order.class), ArgumentMatchers.eq(_ORDER_ID)
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderIgnoresOrdersThatDoNotHoldTheUpgrade()
		throws Exception {

		Order canceledOrder = _createProcessingOrder(
			73, _getOrderMetadataJSON("CONTRACT", "006TEST"));

		canceledOrder.setOrderStatus(
			() -> CommerceOrderConstants.ORDER_STATUS_CANCELLED);

		Order earlierContractOrder = _createProcessingOrder(
			75, _getOrderMetadataJSON("EARLIER_CONTRACT", "006TEST"));

		earlierContractOrder.setOrderStatus(
			() -> CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		Order pendingOrder = _createProcessingOrder(
			74,
			"{\"salesforceProjectId\": \"PROJECT\", " +
				"\"subscriptionUpgradeKey\": \"liferay-platform-cmp\"}");

		pendingOrder.setOrderStatus(
			() -> CommerceOrderConstants.ORDER_STATUS_PENDING);

		Mockito.when(
			_commerceOrderService.getOrders(
				ArgumentMatchers.anyString(),
				ArgumentMatchers.eq("customFields"))
		).thenReturn(
			List.of(canceledOrder, earlierContractOrder, pendingOrder)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verify(
			_commerceOrderService
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.eq(_END_LOCAL_DATE),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.any(LocalDate.class)
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderIgnoresOtherProcessingOrders()
		throws Exception {

		Order otherProjectOrder = _createProcessingOrder(
			70,
			"{\"salesforceProjectId\": \"OTHER\", " +
				"\"subscriptionUpgradeKey\": \"liferay-platform-cmp\"}");
		Order purchaseOrder = _createProcessingOrder(
			71, "{\"salesforceProjectId\": \"PROJECT\"}");
		Order sameOrder = _createProcessingOrder(
			_ORDER_ID,
			"{\"salesforceProjectId\": \"PROJECT\", " +
				"\"subscriptionUpgradeKey\": \"liferay-platform-cmp\"}");

		Mockito.when(
			_commerceOrderService.getOrders(
				ArgumentMatchers.anyString(),
				ArgumentMatchers.eq("customFields"))
		).thenReturn(
			List.of(otherProjectOrder, purchaseOrder, sameOrder)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verify(
			_commerceOrderService
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.eq(_END_LOCAL_DATE),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.any(LocalDate.class)
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderKeepsTheOrderAndOpensAnIssueWhenItFails()
		throws Exception {

		ResponseStatusException responseStatusException =
			new ResponseStatusException(HttpStatus.BAD_GATEWAY);

		Mockito.when(
			_subscriptionUpgradeService.getSubscriptionUpgradePrice(
				ArgumentMatchers.any(LocalDate.class),
				ArgumentMatchers.eq(_project),
				ArgumentMatchers.eq(_subscriptionUpgrade))
		).thenThrow(
			responseStatusException
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeOrderErrorIssue(
			responseStatusException, _ORDER_ID, _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.anyMap(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrder(
			ArgumentMatchers.any(Order.class), ArgumentMatchers.anyLong()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderOpensAnIssueWhenTheOrderCannotBeCanceled()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 2,
				"SKU_CMP"));

		IllegalStateException illegalStateException = new IllegalStateException(
			String.valueOf(UUID.randomUUID()));

		Mockito.doThrow(
			illegalStateException
		).when(
			_commerceOrderService
		).updateOrder(
			ArgumentMatchers.anyMap(), ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(CommerceOrderConstants.ORDER_STATUS_CANCELLED)
		);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeOrderErrorIssue(
			illegalStateException, _ORDER_ID, _PROJECT_EXTERNAL_REFERENCE_CODE
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderSkipsAnOrderThatHasAnOpportunity()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				new JSONObject(
				).put(
					"salesforceOpportunityId", String.valueOf(UUID.randomUUID())
				).put(
					"salesforceProjectId", _PROJECT_EXTERNAL_REFERENCE_CODE
				).put(
					"subscriptionUpgradeKey", _KEY
				).toString()));

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(order);

		Mockito.verifyNoInteractions(_commerceOrderItemService);
		Mockito.verifyNoInteractions(_provisioningIssueService);
		Mockito.verifyNoInteractions(_subscriptionUpgradeService);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrder(
			ArgumentMatchers.any(Order.class), ArgumentMatchers.anyLong()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderSkipsAnOrderThatIsNoLongerPending()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				9, CommerceOrderConstants.ORDER_STATUS_PROCESSING, "CMP", 1,
				"SKU_CMP"));

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verifyNoInteractions(_commerceOrderItemService);
		Mockito.verifyNoInteractions(_subscriptionUpgradeService);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrder(
			ArgumentMatchers.any(Order.class), ArgumentMatchers.anyLong()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createSubscriptionUpgradeOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderWritesAnItemWhoseAmountsWithTaxAreAtTheListPrice()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		OrderItem orderItem = order.getOrderItems()[0];

		orderItem.setFinalPrice(() -> new BigDecimal("5833.33"));
		orderItem.setFinalPriceWithTaxAmount(() -> new BigDecimal("10000"));
		orderItem.setPriceManuallyAdjusted(() -> true);
		orderItem.setUnitPrice(() -> new BigDecimal("5833.33"));
		orderItem.setUnitPriceWithTaxAmount(() -> new BigDecimal("10000"));

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(
			_order);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItem(
			ArgumentMatchers.eq(_ORDER_ITEM_ID),
			ArgumentMatchers.any(OrderItem.class)
		);
	}

	@Test
	public void testProcessSubscriptionUpgradeOrderWritesOnlyTheKeysOfAnUpgradeToTheOrderMetadata()
		throws Exception {

		Order order = _createOrder(
			9, CommerceOrderConstants.ORDER_STATUS_PENDING, "CMP", 1,
			"SKU_CMP");

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				new JSONObject(
				).put(
					"aiHubForm",
					new JSONObject(
					).put(
						"administratorEmailAddress",
						String.valueOf(UUID.randomUUID())
					)
				).put(
					"provisioningForm",
					new JSONObject(
					).put(
						"ownerEmailAddress", String.valueOf(UUID.randomUUID())
					)
				).put(
					"salesforceProjectId", _PROJECT_EXTERNAL_REFERENCE_CODE
				).put(
					"subscriptionUpgradeKey", _KEY
				).toString()));

		_whenFetchCommerceOrder(order);

		_subscriptionUpgradeOrderService.processSubscriptionUpgradeOrder(order);

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrder(
			orderArgumentCaptor.capture(), ArgumentMatchers.eq(_ORDER_ID)
		);

		Order patchOrder = orderArgumentCaptor.getValue();

		Map<String, Object> customFields =
			(Map<String, Object>)patchOrder.getCustomFields();

		JSONObject orderMetadataJSONObject = new JSONObject(
			(String)customFields.get("order-metadata"));

		Assertions.assertEquals(
			Set.of(
				"salesforceContractId", "salesforceProjectId",
				"subscriptionUpgradeCredit",
				"subscriptionUpgradeCurrentSkuExternalReferenceCode",
				"subscriptionUpgradeEndDate", "subscriptionUpgradeKey",
				"subscriptionUpgradeStartDate"),
			orderMetadataJSONObject.keySet());
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsBuildsTheFilter()
		throws Exception {

		Instant before = Instant.now();

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Instant after = Instant.now();

		ArgumentCaptor<String> stringArgumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_commerceOrderService
		).getOrders(
			stringArgumentCaptor.capture(), ArgumentMatchers.eq("customFields")
		);

		String filter = stringArgumentCaptor.getValue();

		String prefix =
			"orderStatus/any(x:(x eq 0)) and orderTypeExternalReferenceCode " +
				"eq 'CMP' and modifiedDate ge ";

		Assertions.assertTrue(filter.startsWith(prefix), filter);

		Instant instant = Instant.parse(filter.substring(prefix.length()));

		Assertions.assertFalse(
			instant.isBefore(
				before.minus(
					7, ChronoUnit.DAYS
				).truncatedTo(
					ChronoUnit.SECONDS
				)));
		Assertions.assertFalse(
			instant.isAfter(after.minus(7, ChronoUnit.DAYS)));
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsDoesNotGenerateWhenNothingIsMissing()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		Mockito.when(
			_entitlementService.getOrderItemsWithoutEntitlements(
				_ORDER_ID, "SKU_CMP")
		).thenReturn(
			List.of()
		);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_entitlementService, Mockito.never()
		).generateOrderEntitlements(
			ArgumentMatchers.anyLong()
		);

		Mockito.verifyNoInteractions(_provisioningIssueService);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsDoesNotOverlapARunInProgress()
		throws Exception {

		ReflectionTestUtils.setField(
			_subscriptionUpgradeOrderService, "_reconciling",
			new AtomicBoolean(true));

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verifyNoInteractions(_commerceOrderService);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsDoesNotReportWhenTheGenerationFixedIt()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		Mockito.when(
			_entitlementService.getOrderItemsWithoutEntitlements(
				_ORDER_ID, "SKU_CMP")
		).thenReturn(
			List.of(_createOrderItem())
		).thenReturn(
			List.of()
		);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_entitlementService
		).generateOrderEntitlements(
			_ORDER_ID
		);

		Mockito.verifyNoInteractions(_provisioningIssueService);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsGeneratesButDoesNotReportAnOrderThatWasReported()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, true));

		_whenGetOrderItemsWithoutEntitlements();

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_entitlementService
		).generateOrderEntitlements(
			_ORDER_ID
		);

		Mockito.verifyNoInteractions(_provisioningIssueService);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsGeneratesOnceAndReportsWhenAnOrderItemIsStillMissing()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		_whenGetOrderItemsWithoutEntitlements();

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_entitlementService
		).generateOrderEntitlements(
			_ORDER_ID
		);

		InOrder inOrder = Mockito.inOrder(
			_commerceOrderService, _provisioningIssueService);

		inOrder.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeEntitlementErrorIssue(
			null, _ORDER_ID, List.of(_ORDER_ITEM_ID),
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);

		_verifyFlagWritten(inOrder);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsGoesOnWhenAnOrderThrows()
		throws Exception {

		Order brokenOrder = _createUpgradeOrder(78, false);

		brokenOrder.setCustomFields(() -> Map.of("order-metadata", "{"));

		_whenGetOrders(brokenOrder, _createUpgradeOrder(_ORDER_ID, false));

		_whenGetOrderItemsWithoutEntitlements();

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeEntitlementErrorIssue(
			null, _ORDER_ID, List.of(_ORDER_ITEM_ID),
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsKeepsTheGenerationExceptionWhenAnOrderItemIsStillMissing()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		_whenGetOrderItemsWithoutEntitlements();

		RuntimeException runtimeException = new RuntimeException(
			String.valueOf(UUID.randomUUID()));

		Mockito.doThrow(
			runtimeException
		).when(
			_entitlementService
		).generateOrderEntitlements(
			_ORDER_ID
		);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeEntitlementErrorIssue(
			runtimeException, _ORDER_ID, List.of(_ORDER_ITEM_ID),
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsKeepsTheGenerationExceptionWhenTheCheckFailsToo()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		RuntimeException runtimeException = new RuntimeException(
			String.valueOf(UUID.randomUUID()));

		Mockito.doThrow(
			runtimeException
		).when(
			_entitlementService
		).generateOrderEntitlements(
			_ORDER_ID
		);

		Mockito.when(
			_entitlementService.getOrderItemsWithoutEntitlements(
				_ORDER_ID, "SKU_CMP")
		).thenThrow(
			new RuntimeException(String.valueOf(UUID.randomUUID()))
		);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeEntitlementErrorIssue(
			runtimeException, _ORDER_ID, List.of(),
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsOpensAnIssueWithNoOrderItemIdsWhenTheOrderItemsCannotBeRead()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		RuntimeException runtimeException = new RuntimeException(
			String.valueOf(UUID.randomUUID()));

		Mockito.when(
			_entitlementService.getOrderItemsWithoutEntitlements(
				_ORDER_ID, "SKU_CMP")
		).thenThrow(
			new RuntimeException(String.valueOf(UUID.randomUUID()))
		).thenThrow(
			runtimeException
		);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_entitlementService
		).generateOrderEntitlements(
			_ORDER_ID
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeEntitlementErrorIssue(
			runtimeException, _ORDER_ID, List.of(),
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsReportsOnceWhenTheFlagCannotBeWritten()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		_whenGetOrderItemsWithoutEntitlements();

		Mockito.doThrow(
			new RuntimeException()
		).when(
			_commerceOrderService
		).patchOrderCustomFields(
			Mockito.anyLong(), Mockito.anyMap()
		);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();
		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_entitlementService, Mockito.times(2)
		).generateOrderEntitlements(
			_ORDER_ID
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeEntitlementErrorIssue(
			null, _ORDER_ID, List.of(_ORDER_ITEM_ID),
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsSkipsOrdersThatFailTheGuards()
		throws Exception {

		Order aiHubOrder = _createUpgradeOrder(_ORDER_ID, false);

		aiHubOrder.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"salesforceProjectId\": \"PROJECT\", " +
					"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}"));

		Order otherOrder = _createUpgradeOrder(79, false);

		otherOrder.setExternalReferenceCode(() -> "OTHER");

		_whenGetOrders(aiHubOrder, otherOrder);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verifyNoInteractions(_entitlementService);
		Mockito.verifyNoInteractions(_provisioningIssueService);
	}

	@Test
	public void testReconcileSubscriptionUpgradeOrderEntitlementsWritesNoFlagWhenJiraRefuses()
		throws Exception {

		_whenGetOrders(_createUpgradeOrder(_ORDER_ID, false));

		_whenGetOrderItemsWithoutEntitlements();

		Mockito.doThrow(
			new RuntimeException()
		).when(
			_provisioningIssueService
		).addSubscriptionUpgradeEntitlementErrorIssue(
			null, _ORDER_ID, List.of(_ORDER_ITEM_ID),
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);

		_subscriptionUpgradeOrderService.
			reconcileSubscriptionUpgradeOrderEntitlements();

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyMap()
		);
	}

	private Order _createOrder(
		long accountId, int orderStatus, String orderTypeExternalReferenceCode,
		int quantity, String skuExternalReferenceCode) {

		Order order = new Order();

		OrderItem orderItem = new OrderItem();

		orderItem.setId(() -> _ORDER_ITEM_ID);
		orderItem.setQuantity(() -> BigDecimal.valueOf(quantity));
		orderItem.setSkuExternalReferenceCode(() -> skuExternalReferenceCode);

		BillingAddress billingAddress = new BillingAddress();

		billingAddress.setCountryISOCode(() -> "US");

		order.setAccountId(() -> accountId);
		order.setBillingAddress(() -> billingAddress);
		order.setCreatorEmailAddress(() -> "buyer@liferay.com");
		order.setCurrencyCode(() -> "USD");
		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"salesforceProjectId\": \"PROJECT\", " +
					"\"subscriptionUpgradeKey\": \"liferay-platform-cmp\"}"));
		order.setId(() -> _ORDER_ID);
		order.setOrderItems(() -> new OrderItem[] {orderItem});
		order.setOrderStatus(() -> orderStatus);
		order.setOrderTypeExternalReferenceCode(
			() -> orderTypeExternalReferenceCode);

		return order;
	}

	private OrderItem _createOrderItem() {
		OrderItem orderItem = new OrderItem();

		orderItem.setId(() -> _ORDER_ITEM_ID);

		return orderItem;
	}

	private Order _createProcessingOrder(
		long orderId, String orderMetadataJSON) {

		Order order = new Order();

		order.setCustomFields(
			() -> Map.of("order-metadata", orderMetadataJSON));
		order.setId(() -> orderId);
		order.setOrderStatus(
			() -> CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		return order;
	}

	private Order _createUpgradeOrder(long orderId, boolean reported) {
		Order order = _createProcessingOrder(
			orderId,
			new JSONObject(
			).put(
				"salesforceOpportunityId", "OPPORTUNITY"
			).put(
				"salesforceProjectId", _PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"subscriptionUpgradeEntitlementIssueReported", reported
			).put(
				"subscriptionUpgradeKey", _KEY
			).toString());

		order.setExternalReferenceCode(() -> "OPPORTUNITY");
		order.setOrderStatus(
			() -> CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		return order;
	}

	private String _getOrderMetadataJSON(
		String salesforceContractId, String salesforceOpportunityId) {

		return new JSONObject(
		).put(
			"salesforceContractId", salesforceContractId
		).put(
			"salesforceOpportunityId", salesforceOpportunityId
		).put(
			"salesforceProjectId", _PROJECT_EXTERNAL_REFERENCE_CODE
		).put(
			"subscriptionUpgradeKey", _KEY
		).toString();
	}

	private String _getSubscriptionUpgradeError() throws Exception {
		ArgumentCaptor<Map<String, ?>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).updateOrder(
			mapArgumentCaptor.capture(), ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(CommerceOrderConstants.ORDER_STATUS_CANCELLED)
		);

		Map<String, ?> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			(String)customFields.get("order-metadata"));

		return orderMetadataJSONObject.getString("subscriptionUpgradeError");
	}

	private void _verifyCanceled(String message) throws Exception {
		String subscriptionUpgradeError = _getSubscriptionUpgradeError();

		Assertions.assertTrue(subscriptionUpgradeError.contains(message));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrder(
			ArgumentMatchers.any(Order.class), ArgumentMatchers.eq(_ORDER_ID)
		);
	}

	private void _verifyFlagWritten(InOrder inOrder) throws Exception {
		ArgumentCaptor<Map<String, ?>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		inOrder.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, ?> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			(String)customFields.get("order-metadata"));

		Assertions.assertTrue(
			orderMetadataJSONObject.getBoolean(
				"subscriptionUpgradeEntitlementIssueReported"));
		Assertions.assertEquals(
			_PROJECT_EXTERNAL_REFERENCE_CODE,
			orderMetadataJSONObject.getString("salesforceProjectId"));
	}

	private void _whenFetchCommerceOrder(Order order) throws Exception {
		Mockito.when(
			_commerceOrderService.fetchCommerceOrder(_ORDER_ID)
		).thenReturn(
			order
		);
	}

	private void _whenGetOrderItemsWithoutEntitlements() throws Exception {
		Mockito.when(
			_entitlementService.getOrderItemsWithoutEntitlements(
				_ORDER_ID, "SKU_CMP")
		).thenReturn(
			List.of(_createOrderItem())
		);
	}

	private void _whenGetOrders(Order... orders) throws Exception {
		Mockito.when(
			_commerceOrderService.getOrders(
				ArgumentMatchers.anyString(),
				ArgumentMatchers.eq("customFields"))
		).thenReturn(
			List.of(orders)
		);
	}

	private static final long _CONTRACT_ID = 8;

	private static final LocalDate _END_LOCAL_DATE = LocalDate.of(2027, 9, 30);

	private static final String _KEY = "liferay-platform-cmp";

	private static final long _ORDER_ID = 55;

	private static final long _ORDER_ITEM_ID = 56;

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PROJECT";

	private final CommerceOrderItemService _commerceOrderItemService =
		Mockito.mock(CommerceOrderItemService.class);
	private final CommerceOrderService _commerceOrderService = Mockito.mock(
		CommerceOrderService.class);
	private final ContractService _contractService = Mockito.mock(
		ContractService.class);
	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);
	private Order _order;
	private final Project _project = new Project(
		new JSONObject(
		).put(
			"externalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
		).put(
			"name", "Project"
		).put(
			"r_accountEntryToProject_accountEntryERC", "ACCOUNT"
		).put(
			"r_accountEntryToProject_accountEntryId", 9L
		));
	private final ProjectService _projectService = Mockito.mock(
		ProjectService.class);
	private final ProvisioningIssueService _provisioningIssueService =
		Mockito.mock(ProvisioningIssueService.class);
	private final SubscriptionUpgrade _subscriptionUpgrade =
		new SubscriptionUpgrade(
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				_CONTRACT_ID, 1, "SKU_PLATFORM"),
			null, null, Instant.parse("2027-09-30T00:00:00Z"), "SKU_PLATFORM",
			_KEY, "CMP", 100, "SKU_CMP", "cmp");
	private final SubscriptionUpgradeOrderService
		_subscriptionUpgradeOrderService =
			new SubscriptionUpgradeOrderService();
	private final SubscriptionUpgradeService _subscriptionUpgradeService =
		Mockito.mock(SubscriptionUpgradeService.class);
	private final UserAccount _userAccount = new UserAccount();
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}