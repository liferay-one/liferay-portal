/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.address.client.dto.v1_0.Country;
import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.PostalAddress;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Currency;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.channel.client.dto.v1_0.Channel;
import com.liferay.headless.commerce.admin.order.client.custom.field.CustomField;
import com.liferay.headless.commerce.admin.order.client.custom.field.CustomValue;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.BillingAddress;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.headless.commerce.admin.order.client.pagination.Page;
import com.liferay.headless.commerce.admin.order.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.order.client.resource.v1_0.OrderResource;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.exception.SalesforceOpportunityException;
import com.liferay.one.model.Contract;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Project;
import com.liferay.one.model.UsageReport;
import com.liferay.one.salesforce.model.SalesforceOpportunity;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;
import com.liferay.one.salesforce.model.SalesforceProjectContactRole;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.petra.function.UnsafeRunnable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.math.BigDecimal;

import java.nio.charset.StandardCharsets;

import java.time.LocalDate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * @author Ricardo Mariz
 */
@DisplayName("[SVC-COMMERCEORDERSERVICE] CommerceOrderService")
@ExtendWith(OutputCaptureExtension.class)
public class CommerceOrderServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		_accountService = Mockito.mock(AccountService.class);
		_aiHubService = Mockito.mock(AIHubService.class);
		_commerceAccountCurrencyService = Mockito.mock(
			CommerceAccountCurrencyService.class);
		_commerceCurrencyService = Mockito.mock(CommerceCurrencyService.class);
		_commerceOrderItemService = Mockito.mock(
			CommerceOrderItemService.class);
		_commerceOrderService = Mockito.spy(new CommerceOrderService());
		_commerceProductService = Mockito.mock(CommerceProductService.class);
		_commerceSkuService = Mockito.mock(CommerceSkuService.class);
		_contractService = Mockito.mock(ContractService.class);
		_countryService = Mockito.mock(CountryService.class);
		_entitlementDefinitionService = Mockito.mock(
			EntitlementDefinitionService.class);
		_environmentService = Mockito.mock(EnvironmentService.class);
		_notificationQueueEntryService = Mockito.mock(
			NotificationQueueEntryService.class);
		_notificationTemplateService = Mockito.mock(
			NotificationTemplateService.class);
		_postalAddressService = Mockito.mock(PostalAddressService.class);
		_projectService = Mockito.mock(ProjectService.class);
		_provisioningIssueService = Mockito.mock(
			ProvisioningIssueService.class);
		_salesforceService = Mockito.mock(SalesforceService.class);
		_subscriptionUpgradeOrderService = Mockito.mock(
			SubscriptionUpgradeOrderService.class);
		_usageReportService = Mockito.mock(UsageReportService.class);
		_userAccountService = Mockito.mock(UserAccountService.class);

		ReflectionTestUtils.setField(
			_commerceOrderService, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_aiHubService", _aiHubService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_commerceAccountCurrencyService",
			_commerceAccountCurrencyService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_commerceCurrencyService",
			_commerceCurrencyService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_commerceOrderItemService",
			_commerceOrderItemService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_commerceSkuService", _commerceSkuService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_contractService", _contractService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_countryService", _countryService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_entitlementDefinitionService",
			_entitlementDefinitionService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_environmentService", _environmentService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_notificationQueueEntryService",
			_notificationQueueEntryService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_notificationTemplateService",
			_notificationTemplateService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_postalAddressService",
			_postalAddressService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_projectService", _projectService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_provisioningIssueService",
			_provisioningIssueService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_salesforceService", _salesforceService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_subscriptionUpgradeOrderService",
			_subscriptionUpgradeOrderService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_usageReportService", _usageReportService);
		ReflectionTestUtils.setField(
			_commerceOrderService, "_userAccountService", _userAccountService);

		Mockito.when(
			_aiHubService.getAIHubRegion(ArgumentMatchers.any())
		).thenCallRealMethod();

		Mockito.when(
			_aiHubService.getAIHubURL(ArgumentMatchers.any())
		).thenAnswer(
			invocation -> {
				if (Objects.equals(invocation.getArgument(0), "EU")) {
					return _AI_HUB_EU_URL;
				}

				return _AI_HUB_URL;
			}
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyInt()
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);

		Mockito.doReturn(
			List.of()
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.anyString()
		);

		Mockito.when(
			_entitlementDefinitionService.getSkuEntitlementDefinitions(
				_SKU_EXTERNAL_REFERENCE_CODE_AI_TOKEN_BLOCK)
		).thenReturn(
			List.of(
				new EntitlementDefinition(
					new JSONObject(
					).put(
						"active", true
					).put(
						"defaultQuantity", 5000000
					).put(
						"id", 1L
					).put(
						"name", EntitlementConstants.NAME_AI_TOKEN_BLOCK
					).put(
						"skuExternalReferenceCode",
						_SKU_EXTERNAL_REFERENCE_CODE_AI_TOKEN_BLOCK
					)))
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString()
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	@Test
	public void testAddOverageOrder() throws Exception {
		_setUpCommerceChannelService();

		Account account = new Account();

		account.setExternalReferenceCode(_ACCOUNT_EXTERNAL_REFERENCE_CODE);
		account.setId(_ACCOUNT_ID);

		Mockito.doReturn(
			null
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		OrderResource orderResource = _mockOrderResource(
			() -> _commerceOrderService.addOverageOrder(
				account,
				new Contract(
					new JSONObject(
					).put(
						"externalReferenceCode", "C_CONTRACT_001"
					).put(
						"id", 11
					)),
				null, _OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE,
				_OVERAGE_ORDER_NAME, _OVERAGE_TOTALS,
				new Project(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRJCT-001"
					).put(
						"name", "Test Project"
					)),
				List.of(
					new UsageReport(
						new JSONObject(
						).put(
							"aggregateQuantity", 1400000
						).put(
							"dateFrom", "2026-08-01T00:00:00Z"
						).put(
							"dateTo", "2026-08-31T23:59:59.999Z"
						).put(
							"entitledQuantity", 1000000
						).put(
							"externalReferenceCode",
							"C_USAGE_REPORT_PRJCT_001_EVENTS_MONTHLY_2026_08"
						).put(
							"id", 7
						).put(
							"overageQuantity", 400000
						).put(
							"overageSkuQuantity", 2
						).put(
							"skuExternalReferenceCode",
							"PRDCT-DATA-PLATFORM-EVENTS-OVERAGE-BUCKET"
						)))));

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Mockito.verify(
			orderResource, Mockito.never()
		).patchOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verifyNoInteractions(_commerceOrderItemService);

		Order order = orderArgumentCaptor.getValue();

		Assertions.assertEquals(
			_ACCOUNT_EXTERNAL_REFERENCE_CODE,
			order.getAccountExternalReferenceCode());
		Assertions.assertEquals("USD", order.getCurrencyCode());
		Assertions.assertEquals(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE,
			order.getExternalReferenceCode());
		Assertions.assertEquals(_OVERAGE_ORDER_NAME, order.getName());
		Assertions.assertEquals(
			CommerceOrderConstants.ORDER_STATUS_PENDING,
			order.getOrderStatus());
		Assertions.assertEquals(
			"SALESFORCE", order.getOrderTypeExternalReferenceCode());
		Assertions.assertEquals(BigDecimal.ZERO, order.getTotal());

		Map<String, Object> customFields =
			(Map<String, Object>)order.getCustomFields();

		Assertions.assertEquals(11L, customFields.get("contractId"));
		Assertions.assertEquals(
			"overage", customFields.get("marketplaceOrderType"));
		Assertions.assertEquals(
			_OVERAGE_TOTALS, customFields.get("overageTotals"));
		Assertions.assertEquals(
			"Test Project", customFields.get("projectName"));
		Assertions.assertEquals(
			"PRJCT-001", customFields.get("salesforceProjectId"));

		JSONObject orderMetadataJSONObject = new JSONObject(
			(String)customFields.get("order-metadata"));

		Assertions.assertEquals(
			"C_CONTRACT_001",
			orderMetadataJSONObject.getString("salesforceContractId"));
		Assertions.assertEquals(
			"PRJCT-001",
			orderMetadataJSONObject.getString("salesforceProjectId"));

		OrderItem[] orderItems = order.getOrderItems();

		Assertions.assertEquals(1, orderItems.length);

		OrderItem orderItem = orderItems[0];

		Assertions.assertEquals(
			"C_USAGE_REPORT_PRJCT_001_EVENTS_MONTHLY_2026_08",
			orderItem.getExternalReferenceCode());
		Assertions.assertEquals(
			BigDecimal.valueOf(2.0), orderItem.getQuantity());
		Assertions.assertEquals(
			"PRDCT-DATA-PLATFORM-EVENTS-OVERAGE-BUCKET",
			orderItem.getSkuExternalReferenceCode());
		Assertions.assertEquals(BigDecimal.ZERO, orderItem.getUnitPrice());

		Map<String, Object> orderItemCustomFields = new HashMap<>();

		for (CustomField customField : orderItem.getCustomFields()) {
			CustomValue customValue = customField.getCustomValue();

			orderItemCustomFields.put(
				customField.getName(), customValue.getData());
		}

		Assertions.assertEquals(
			HashMapBuilder.<String, Object>put(
				"aggregateQuantity", 1400000.0
			).put(
				"contractId", 11L
			).put(
				"endDate", "2026-09-01T00:00:00Z"
			).put(
				"entitledQuantity", 1000000.0
			).put(
				"overageQuantity", 400000.0
			).put(
				"startDate", "2026-08-01T00:00:00Z"
			).build(),
			orderItemCustomFields);
	}

	@Test
	public void testAddOverageOrderAddsTheSkuOfAnotherMonthToPendingOrder()
		throws Exception {

		_testAddOverageOrderRepeatedSku(true, "2026-01-01T00:00:00Z");
		_testAddOverageOrderRepeatedSku(false, "2026-02-01T00:00:00Z");
	}

	@Test
	public void testAddOverageOrderAddsUsageReportsToPendingOrder()
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setId(_ORDER_ID);
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		Mockito.doReturn(
			existingOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			List.of(_createOrderItem("C_USAGE_REPORT_ORDERED", 1L, "SKU-1"))
		).when(
			_commerceOrderItemService
		).getCommerceOrderItems(
			_ORDER_ID
		);

		OrderResource orderResource = _mockOrderResource(
			() -> Assertions.assertSame(
				existingOrder,
				_commerceOrderService.addOverageOrder(
					new Account(), null, null,
					_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE, _OVERAGE_ORDER_NAME,
					_OVERAGE_TOTALS, new Project(new JSONObject()),
					List.of(
						_createUsageReport("C_USAGE_REPORT_ORDERED", "SKU-1"),
						_createUsageReport(
							"C_USAGE_REPORT_UNORDERED", "SKU-2")))));

		ArgumentCaptor<OrderItem> orderItemArgumentCaptor =
			ArgumentCaptor.forClass(OrderItem.class);

		Mockito.verify(
			_commerceOrderItemService
		).addOrderItem(
			ArgumentMatchers.eq(_ORDER_ID), orderItemArgumentCaptor.capture()
		);

		OrderItem addedOrderItem = orderItemArgumentCaptor.getValue();

		Assertions.assertEquals(
			"C_USAGE_REPORT_UNORDERED",
			addedOrderItem.getExternalReferenceCode());

		Mockito.verifyNoInteractions(orderResource);

		_verifyPatchOverageTotals(1);
	}

	@Test
	public void testAddOverageOrderDatesItemsByTheMonth() throws Exception {
		_setUpCommerceChannelService();

		Mockito.doReturn(
			null
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Account account = new Account();

		account.setExternalReferenceCode(_ACCOUNT_EXTERNAL_REFERENCE_CODE);
		account.setId(_ACCOUNT_ID);

		OrderResource orderResource = _mockOrderResource(
			() -> _commerceOrderService.addOverageOrder(
				account, null, null, _OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE,
				_OVERAGE_ORDER_NAME, _OVERAGE_TOTALS,
				new Project(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRJCT-001"
					)),
				List.of(
					new UsageReport(
						new JSONObject(
						).put(
							"dateFrom", "2026-02-01T00:00:00Z"
						).put(
							"dateTo", "2026-02-28T23:59:59Z"
						).put(
							"id", 7
						).put(
							"overageSkuQuantity", 1
						)))));

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		OrderItem[] orderItems = order.getOrderItems();

		Map<String, Object> orderItemCustomFields = new HashMap<>();

		for (CustomField customField : orderItems[0].getCustomFields()) {
			CustomValue customValue = customField.getCustomValue();

			orderItemCustomFields.put(
				customField.getName(), customValue.getData());
		}

		Assertions.assertEquals(
			"2026-03-01T00:00:00Z", orderItemCustomFields.get("endDate"));
		Assertions.assertEquals(
			"2026-02-01T00:00:00Z", orderItemCustomFields.get("startDate"));
	}

	@Test
	public void testAddOverageOrderPatchesTheTotalsOfPendingOrder()
		throws Exception {

		_addOrderedUsageReport(
			CommerceOrderConstants.ORDER_STATUS_PENDING, _OVERAGE_TOTALS);

		_verifyPatchOverageTotals(0);

		_addOrderedUsageReport(
			CommerceOrderConstants.ORDER_STATUS_PROCESSING,
			"experience-database: 5.3 GiB");

		_verifyPatchOverageTotals(0);

		_addOrderedUsageReport(
			CommerceOrderConstants.ORDER_STATUS_PENDING,
			"experience-database: 5.3 GiB");

		_verifyPatchOverageTotals(1);
	}

	@Test
	public void testAddOverageOrderReturnsOrderThatIsNotPendingWithEveryUsageReport()
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setId(_ORDER_ID);
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		Mockito.doReturn(
			existingOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			List.of(_createOrderItem("C_USAGE_REPORT_ORDERED", 1L, "SKU-1"))
		).when(
			_commerceOrderItemService
		).getCommerceOrderItems(
			_ORDER_ID
		);

		OrderResource orderResource = _mockOrderResource(
			() -> Assertions.assertSame(
				existingOrder,
				_commerceOrderService.addOverageOrder(
					new Account(), null, null,
					_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE, _OVERAGE_ORDER_NAME,
					_OVERAGE_TOTALS, new Project(new JSONObject()),
					List.of(
						_createUsageReport(
							"C_USAGE_REPORT_ORDERED", "SKU-1")))));

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).addOrderItem(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verifyNoInteractions(orderResource);
	}

	@Test
	public void testAddOverageOrderSetsTheAccountCurrencyCode()
		throws Exception {

		_setUpCommerceChannelService();

		Mockito.doReturn(
			null
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			"EUR"
		).when(
			_commerceAccountCurrencyService
		).getAccountCurrencyCode(
			_ACCOUNT_EXTERNAL_REFERENCE_CODE
		);

		Account account = new Account();

		account.setExternalReferenceCode(_ACCOUNT_EXTERNAL_REFERENCE_CODE);
		account.setId(_ACCOUNT_ID);

		OrderResource orderResource = _mockOrderResource(
			() -> _commerceOrderService.addOverageOrder(
				account, null, null, _OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE,
				_OVERAGE_ORDER_NAME, _OVERAGE_TOTALS,
				new Project(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRJCT-001"
					)),
				List.of(
					new UsageReport(
						new JSONObject(
						).put(
							"dateFrom", "2026-02-01T00:00:00Z"
						).put(
							"dateTo", "2026-02-28T23:59:59Z"
						).put(
							"id", 7
						).put(
							"overageSkuQuantity", 1
						)))));

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		Assertions.assertEquals("EUR", order.getCurrencyCode());
		Assertions.assertNull(order.getCurrencyId());
	}

	@Test
	public void
			testAddOverageOrderSetsTheAccountCurrencyCodeWithoutAContractCurrencyCode(
				CapturedOutput capturedOutput)
		throws Exception {

		_setUpCommerceChannelService();

		Mockito.doReturn(
			"EUR"
		).when(
			_commerceAccountCurrencyService
		).getAccountCurrencyCode(
			_ACCOUNT_EXTERNAL_REFERENCE_CODE
		);

		_testAddOverageOrderCurrencyCode(
			_createContract(""), "EUR", _createCurrencyOrder("GBP"));
		_testAddOverageOrderCurrencyCode(
			_createContract(_OPPORTUNITY_ID), "EUR", null);
		_testAddOverageOrderCurrencyCode(
			_createContract(_OPPORTUNITY_ID), "EUR",
			_createCurrencyOrder(null));

		String out = capturedOutput.getOut();

		Assertions.assertTrue(
			out.contains(
				StringBundler.concat(
					"Unable to find the contract currency of overage order ",
					_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE,
					" in opportunity order \"", _OPPORTUNITY_ID, "\"")));
	}

	@Test
	public void testAddOverageOrderSetsTheContractCurrencyCode()
		throws Exception {

		_setUpCommerceChannelService();

		_testAddOverageOrderCurrencyCode(
			_createContract(_OPPORTUNITY_ID), "GBP",
			_createCurrencyOrder("GBP"));

		Mockito.verifyNoInteractions(_commerceAccountCurrencyService);
	}

	@Test
	public void testAddOverageOrderSkipsOrderThatIsNotPending()
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setId(_ORDER_ID);
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		Mockito.doReturn(
			existingOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			List.of(_createOrderItem("C_USAGE_REPORT_ORDERED", 1L, "SKU-1"))
		).when(
			_commerceOrderItemService
		).getCommerceOrderItems(
			_ORDER_ID
		);

		OrderResource orderResource = _mockOrderResource(
			() -> Assertions.assertNull(
				_commerceOrderService.addOverageOrder(
					new Account(), null, null,
					_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE, _OVERAGE_ORDER_NAME,
					_OVERAGE_TOTALS, new Project(new JSONObject()),
					List.of(
						_createUsageReport("C_USAGE_REPORT_ORDERED", "SKU-1"),
						_createUsageReport(
							"C_USAGE_REPORT_UNORDERED", "SKU-2")))));

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).addOrderItem(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verifyNoInteractions(orderResource);
	}

	@Test
	public void testAddOverageOrderSkipsPendingOrderInAnotherCurrency()
		throws Exception {

		_testAddOverageOrderToPendingOrder("EUR", "EUR", 1);
		_testAddOverageOrderToPendingOrder(null, "USD", 1);
		_testAddOverageOrderToPendingOrder("EUR", "USD", 0);
	}

	@Test
	public void testAddOverageOrderSkipsRepeatedSkuOnPendingOrder()
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setId(_ORDER_ID);
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		Mockito.doReturn(
			existingOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			List.of(_createOrderItem("C_USAGE_REPORT_ORDERED", 1L, "SKU-1"))
		).when(
			_commerceOrderItemService
		).getCommerceOrderItems(
			_ORDER_ID
		);

		OrderResource orderResource = _mockOrderResource(
			() -> Assertions.assertNull(
				_commerceOrderService.addOverageOrder(
					new Account(), null, null,
					_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE, _OVERAGE_ORDER_NAME,
					_OVERAGE_TOTALS, new Project(new JSONObject()),
					List.of(
						_createUsageReport(
							"C_USAGE_REPORT_UNORDERED_SKU_2", "SKU-2"),
						_createUsageReport(
							"C_USAGE_REPORT_UNORDERED_SKU_1", "SKU-1")))));

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).addOrderItem(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verifyNoInteractions(orderResource);
	}

	@Test
	public void testCalculateTaxPatchesOrderAndOrderItems() throws Exception {
		OrderItem firstOrderItem = _createOrderItem("ITEM-1", 11L, "SKU-1");

		firstOrderItem.setFinalPrice(new BigDecimal("60"));

		OrderItem secondOrderItem = _createOrderItem("ITEM-2", 12L, "SKU-2");

		secondOrderItem.setFinalPrice(new BigDecimal("40"));

		Order order = _createTaxableOrder(
			"IE", firstOrderItem, secondOrderItem);

		Currency currency = new Currency();

		currency.setRate(new BigDecimal("0.9"));

		Mockito.when(
			_commerceCurrencyService.fetchCurrency("EUR")
		).thenReturn(
			currency
		);

		OrderResource orderResource = _calculateTax(order);

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).patchOrder(
			ArgumentMatchers.eq(_ORDER_ID), orderArgumentCaptor.capture()
		);

		Order taxedOrder = orderArgumentCaptor.getValue();

		Assertions.assertEquals(
			0,
			new BigDecimal(
				"20"
			).compareTo(
				taxedOrder.getTaxAmount()
			));
		Assertions.assertEquals(
			0,
			new BigDecimal(
				"120"
			).compareTo(
				taxedOrder.getTotal()
			));

		Map<String, String> customFields =
			(Map<String, String>)taxedOrder.getCustomFields();

		Assertions.assertEquals("value", customFields.get("other"));

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			"0.9",
			orderMetadataJSONObject.get(
				"exchangeRate"
			).toString());

		_verifyTaxedOrderItem("60", 11L, "72");
		_verifyTaxedOrderItem("40", 12L, "48");
	}

	@Test
	public void testCalculateTaxSkipsAnOrderThatIsNotOpen() throws Exception {
		OrderItem orderItem = _createOrderItem("ITEM-1", 11L, "SKU-1");

		orderItem.setFinalPrice(new BigDecimal("60"));

		Order order = _createTaxableOrder("IE", orderItem);

		order.setOrderStatus(CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		OrderResource orderResource = _calculateTax(order);

		Mockito.verify(
			orderResource, Mockito.never()
		).patchOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItem(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(OrderItem.class)
		);
	}

	@Test
	public void testCalculateTaxSkipsOrderOfAPersonWithoutACountry()
		throws Exception {

		Order order = _createTaxableOrder(
			null, _createOrderItem("ITEM-1", 11L, "SKU-1"));

		com.liferay.headless.commerce.admin.order.client.dto.v1_0.Account
			account = order.getAccount();

		account.setType(1);

		OrderResource orderResource = _calculateTax(order);

		Mockito.verify(
			orderResource, Mockito.never()
		).patchOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testCalculateTaxSkipsOrderOutsideTaxJurisdiction()
		throws Exception {

		OrderItem orderItem = _createOrderItem("ITEM-1", 11L, "SKU-1");

		orderItem.setFinalPrice(new BigDecimal("60"));

		OrderResource orderResource = _calculateTax(
			_createTaxableOrder("US", orderItem));

		Mockito.verify(
			orderResource, Mockito.never()
		).patchOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItem(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(OrderItem.class)
		);
	}

	@Test
	public void testCompleteOrderChangesTierOfSubscriptionUpgradeOrder()
		throws Exception {

		Mockito.doCallRealMethod(
		).when(
			_commerceOrderService
		).completeOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt()
		);

		_whenFetchCommerceOrder(
			_createSubscriptionUpgradeOrder(new JSONObject()));

		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm", new JSONObject()
			).put(
				"salesforceProjectId", "a1tTEST"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		aiHubOrder.setId(900L);

		_whenGetProvisionedAIHubOrders(aiHubOrder);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"tier", JSONObject.NULL
			)
		).when(
			_aiHubService
		).patchProvisioningTier(
			"US", "a1tTEST", "studio"
		);

		_commerceOrderService.completeOrder(
			null, _ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		Mockito.verify(
			_aiHubService
		).patchProvisioningTier(
			"US", "a1tTEST", "studio"
		);

		Assertions.assertTrue(
			_captureAIHubOrderMetadataJSONObject().has("aiHubTierChangeDate"));
	}

	@Test
	public void testCompleteSettledOrderCompletesAIHubTokenOrder()
		throws Exception {

		_whenFetchCommerceOrder(_createAIHubTokenOrder());

		_whenFetchAIHubEnvironment("4321");

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.eq(4321L), ArgumentMatchers.eq(""),
			jsonObjectArgumentCaptor.capture()
		);

		JSONObject jsonObject = jsonObjectArgumentCaptor.getValue();

		Assertions.assertEquals(5000000L, jsonObject.getLong("size"));
		Assertions.assertEquals(_ORDER_ID, jsonObject.getLong("transactionId"));

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED
		);

		Mockito.verify(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);
	}

	@Test
	public void testCompleteSettledOrderCompletesAIHubTokenOrderForItsProject()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		_setAIHubOrderFields(
			order,
			"{\"aiHubAccountEntryId\": 9999, \"salesforceProjectId\": " +
				"\"a1tTEST\"}");

		_whenFetchCommerceOrder(order);

		_whenFetchAIHubEnvironment("5678");

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			"AI-HUB-a1tTEST"
		);

		Mockito.verify(
			_aiHubService
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.eq(5678L), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testCompleteSettledOrderCompletesAIHubTokenOrderInRegionOfAIHubEnvironment()
		throws Exception {

		_whenFetchCommerceOrder(_createAIHubTokenOrder());

		Mockito.doReturn(
			new Environment(
				new JSONObject(
				).put(
					"externalEnvironmentId", "4321"
				).put(
					"externalReferenceCode", "AI-HUB-a1tTEST"
				).put(
					"id", 1L
				).put(
					"r_accountEntryToEnvironment_accountEntryId", _ACCOUNT_ID
				).put(
					"region", "EU"
				))
		).when(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			"AI-HUB-a1tTEST"
		);

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_aiHubService
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.eq(4321L), ArgumentMatchers.eq("EU"),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testCompleteSettledOrderCompletesAIHubTokenOrderWithoutProject()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		_setAIHubOrderFields(order, "{}");

		_whenFetchCommerceOrder(order);

		Mockito.doReturn(
			_createAIHubEnvironment(_ACCOUNT_ID, "4321", "AI-HUB-ACCNT-TEST")
		).when(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			"AI-HUB-ACCNT-TEST"
		);

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_aiHubService
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.eq(4321L), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED
		);

		Mockito.verify(
			_salesforceService, Mockito.never()
		).postSalesforceOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(Order.class), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCompleteSettledOrderCompletesPaidOrder() throws Exception {
		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED
		);
	}

	@Test
	public void testCompleteSettledOrderCompletesPaymentNotRequiredOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PENDING, "CLOUD_APP",
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);
	}

	@Test
	public void testCompleteSettledOrderCompletesProcessingOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PROCESSING, "DXP_APP",
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED
		);
	}

	@Test
	public void testCompleteSettledOrderCountsAIHubTokenOrderItemQuantity()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		OrderItem orderItem = order.getOrderItems()[0];

		orderItem.setQuantity(() -> BigDecimal.valueOf(3));

		_whenFetchCommerceOrder(order);

		_whenFetchAIHubEnvironment("4321");

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.eq(4321L), ArgumentMatchers.any(),
			jsonObjectArgumentCaptor.capture()
		);

		JSONObject jsonObject = jsonObjectArgumentCaptor.getValue();

		Assertions.assertEquals(15000000L, jsonObject.getLong("size"));
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderOpportunityTwice()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		_setAIHubOrderFields(
			order,
			"{\"aiHubQuotaBlockSize\": 5000000, \"salesforceOpportunityId\": " +
				"\"006TEST\", \"salesforceProjectId\": \"a1tTEST\"}");

		order.setExternalReferenceCode("006TEST");

		_whenFetchCommerceOrder(order);

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_salesforceService, Mockito.never()
		).postSalesforceOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(Order.class), ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderExternalReferenceCode(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString()
		);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED
		);
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderQuotaBlockTwice()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		_setAIHubOrderFields(
			order,
			"{\"aiHubQuotaBlockSize\": 5000000, \"salesforceProjectId\": " +
				"\"a1tTEST\"}");

		_whenFetchCommerceOrder(order);

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED
		);
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWhenQuotaBlockFails()
		throws Exception {

		_whenFetchCommerceOrder(_createAIHubTokenOrder());

		_whenFetchAIHubEnvironment("4321");

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_aiHubService
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.completeSettledOrder(_ORDER_ID));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		_verifyNeverCompleted();
		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithAIHubEnvironmentOfAnotherAccount()
		throws Exception {

		_whenFetchCommerceOrder(_createAIHubTokenOrder());

		Mockito.doReturn(
			_createAIHubEnvironment(_ACCOUNT_ID + 1, "4321", "AI-HUB-a1tTEST")
		).when(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			"AI-HUB-a1tTEST"
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.completeSettledOrder(_ORDER_ID));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithoutAIHubEnvironment()
		throws Exception {

		_whenFetchCommerceOrder(_createAIHubTokenOrder());

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.completeSettledOrder(_ORDER_ID));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithoutAddress()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		order.setBillingAddress((BillingAddress)null);

		_whenFetchCommerceOrder(order);

		_whenFetchAIHubEnvironment("4321");

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.completeSettledOrder(_ORDER_ID));

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithoutCustomFields()
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "AI_HUB_TOKEN",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		_whenFetchCommerceOrder(order);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.completeSettledOrder(_ORDER_ID));

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithoutExternalEnvironmentId()
		throws Exception {

		_whenFetchCommerceOrder(_createAIHubTokenOrder());

		_whenFetchAIHubEnvironment("");

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.completeSettledOrder(_ORDER_ID));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithoutOpportunity()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		_setAIHubOrderFields(
			order,
			"{\"aiHubQuotaBlockSize\": 5000000, \"salesforceProjectId\": " +
				"\"a1tTEST\"}");

		_whenFetchCommerceOrder(order);

		_whenPostSalesforceOpportunity(null);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.completeSettledOrder(_ORDER_ID));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithoutTokenBlockDefinition()
		throws Exception {

		_whenFetchCommerceOrder(_createAIHubTokenOrder());

		Mockito.when(
			_entitlementDefinitionService.getSkuEntitlementDefinitions(
				ArgumentMatchers.anyString())
		).thenReturn(
			List.of()
		);

		_whenFetchAIHubEnvironment("4321");

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_entitlementDefinitionService
		).getSkuEntitlementDefinitions(
			_SKU_EXTERNAL_REFERENCE_CODE_AI_TOKEN_BLOCK
		);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsAIHubTokenOrderWithoutTokens()
		throws Exception {

		Order order = _createAIHubTokenOrder();

		OrderItem orderItem = new OrderItem();

		orderItem.setSkuExternalReferenceCode("AI-HUB-ACTIVATE");

		order.setOrderItems(new OrderItem[] {orderItem});

		_whenFetchCommerceOrder(order);

		_whenFetchAIHubEnvironment("4321");

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).purchaseQuotaPrepaidBlock(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsCanceledOrder() throws Exception {
		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_CANCELLED, "DXP_APP",
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsCompletedOrder() throws Exception {
		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_COMPLETED, "DXP_APP",
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsMissingOrder() throws Exception {
		_whenFetchCommerceOrder(null);

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsOpenCart() throws Exception {
		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_OPEN, "CLOUD_APP",
				_PAYMENT_STATUS_PENDING));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsOrderWithoutOrderType()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PENDING, null,
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsPendingPayment() throws Exception {
		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
				_PAYMENT_STATUS_PENDING));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrderSkipsUnrelatedOrderType()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PENDING, "AI_HUB",
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED));

		_commerceOrderService.completeSettledOrder(_ORDER_ID);

		_verifyNeverCompleted();
	}

	@Test
	public void testCompleteSettledOrdersProvisionsSEOStudioOrder()
		throws Exception {

		Order order = _createSEOStudioOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		Mockito.doReturn(
			List.of(order)
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.anyString()
		);

		Mockito.doReturn(
			Collections.emptyList()
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.startsWith("(createDate lt ")
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).provisionSEOStudio(
			ArgumentMatchers.any(Order.class)
		);

		_commerceOrderService.completeSettledOrders();

		Mockito.verify(
			_commerceOrderService
		).provisionSEOStudio(
			order
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testCompleteSettledOrdersSweepsEveryPendingSettledOrder()
		throws Exception {

		Order order1 = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		order1.setId(_ORDER_ID);

		Order order2 = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "CLOUD_APP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED);

		order2.setId(_ORDER_ID + 1);

		Mockito.doReturn(
			List.of(order1, order2)
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.anyString()
		);

		Mockito.doReturn(
			Collections.emptyList()
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.startsWith("(createDate lt ")
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeSettledOrder(
			ArgumentMatchers.anyLong()
		);

		_commerceOrderService.completeSettledOrders();

		Mockito.verify(
			_commerceOrderService
		).getOrders(
			"(orderStatus/any(x:x eq 1) or orderStatus/any(x:x eq 10)) and " +
				"((paymentStatus eq 0) or (paymentStatus eq 23))"
		);

		Mockito.verify(
			_commerceOrderService
		).completeSettledOrder(
			_ORDER_ID
		);

		Mockito.verify(
			_commerceOrderService
		).completeSettledOrder(
			_ORDER_ID + 1
		);
	}

	@Test
	public void testCompleteSettledOrdersSweepsPastFailingOrder()
		throws Exception {

		Order order1 = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		order1.setId(_ORDER_ID);

		Order order2 = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "CLOUD_APP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED);

		order2.setId(_ORDER_ID + 1);

		Mockito.doReturn(
			List.of(order1, order2)
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.anyString()
		);

		Mockito.doReturn(
			Collections.emptyList()
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.startsWith("(createDate lt ")
		);

		Mockito.doThrow(
			new Exception()
		).when(
			_commerceOrderService
		).completeSettledOrder(
			_ORDER_ID
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeSettledOrder(
			_ORDER_ID + 1
		);

		_commerceOrderService.completeSettledOrders();

		Mockito.verify(
			_commerceOrderService
		).completeSettledOrder(
			_ORDER_ID + 1
		);
	}

	@Test
	public void testCreateAIHubOpportunityContinuesWhenStampingFails()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setOrderItems(
			new OrderItem[] {
				_createOrderItem(null, 1L, "SKU-PLAN"),
				_createOrderItem(null, 2L, "SKU-TOKENS")
			});

		_whenFetchCommerceOrder(order);

		JSONArray lineItemsJSONArray = new JSONArray(
		).put(
			new JSONObject(
			).put(
				"id", "00k-PLAN"
			).put(
				"productId", "SKU-PLAN"
			)
		).put(
			new JSONObject(
			).put(
				"id", "00k-TOKENS"
			).put(
				"productId", "SKU-TOKENS"
			)
		);

		_whenPostSalesforceOpportunity(lineItemsJSONArray, "006TEST");

		Mockito.doThrow(
			new Exception()
		).when(
			_commerceOrderItemService
		).patchOrderItems(
			ArgumentMatchers.eq(order), ArgumentMatchers.any()
		);

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItems(
			ArgumentMatchers.eq(order), ArgumentMatchers.any()
		);

		ArgumentCaptor<Map<String, Object>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).updateOrder(
			mapArgumentCaptor.capture(), ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(CommerceOrderConstants.ORDER_STATUS_PROCESSING)
		);

		Map<String, Object> customFields = mapArgumentCaptor.getValue();

		String orderMetadata = (String)customFields.get("order-metadata");

		JSONObject orderMetadataJSONObject = new JSONObject(orderMetadata);

		Assertions.assertEquals(
			"006TEST",
			orderMetadataJSONObject.getString("salesforceOpportunityId"));
	}

	@Test
	public void testCreateAIHubOpportunityCreatesOpportunity()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"contractEntityId\": 123, \"salesforceContractId\": " +
					"\"800TEST\", \"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_whenFetchProject(_ACCOUNT_ID);

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		_verifyPatchedProjectName("Test Project");

		ArgumentCaptor<Map<String, Object>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).updateOrder(
			mapArgumentCaptor.capture(), ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(CommerceOrderConstants.ORDER_STATUS_PROCESSING)
		);

		Map<String, Object> customFields = mapArgumentCaptor.getValue();

		Assertions.assertEquals(123L, customFields.get("contractId"));
		Assertions.assertEquals(
			"a1tTEST", customFields.get("salesforceProjectId"));

		String orderMetadata = (String)customFields.get("order-metadata");

		Assertions.assertTrue(orderMetadata.contains("006TEST"));

		Mockito.verify(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);
	}

	@Test
	public void testCreateAIHubOpportunityKeepsOpportunityWhenProjectFails()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		Mockito.doThrow(
			new Exception()
		).when(
			_projectService
		).fetchProject(
			"a1tTEST"
		);

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		ArgumentCaptor<Map<String, Object>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).updateOrder(
			mapArgumentCaptor.capture(), ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(CommerceOrderConstants.ORDER_STATUS_PROCESSING)
		);

		Map<String, Object> customFields = mapArgumentCaptor.getValue();

		Assertions.assertFalse(customFields.containsKey("projectName"));

		String orderMetadata = (String)customFields.get("order-metadata");

		Assertions.assertTrue(orderMetadata.contains("006TEST"));
	}

	@Test
	public void testCreateAIHubOpportunityKeepsOrderPendingOnFailure()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_whenPostSalesforceOpportunity(null);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.createAIHubOpportunity(_ORDER_ID));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCreateAIHubOpportunityNormalizesAIHubRegion()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				new JSONObject(
				).put(
					"aiHubForm",
					new JSONObject(
					).put(
						"administratorEmailAddress", "admin@liferay.com"
					).put(
						"aiHubAccountName", "Test"
					).put(
						"aiHubRegion", " eu "
					)
				).put(
					"aiHubRegion", "US"
				).put(
					"aiHubURL", _AI_HUB_URL
				).put(
					"salesforceProjectId", "a1tTEST"
				).toString(),
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertFalse(orderMetadataJSONObject.has("aiHubRegion"));
		Assertions.assertFalse(orderMetadataJSONObject.has("aiHubURL"));
		Assertions.assertEquals(
			"EU",
			orderMetadataJSONObject.getJSONObject(
				"aiHubForm"
			).getString(
				"aiHubRegion"
			));

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			_salesforceService
		).postSalesforceOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			orderArgumentCaptor.capture(), ArgumentMatchers.any()
		);

		JSONObject postedOrderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(
				orderArgumentCaptor.getValue());

		Assertions.assertEquals(
			"EU",
			postedOrderMetadataJSONObject.getJSONObject(
				"aiHubForm"
			).getString(
				"aiHubRegion"
			));
	}

	@Test
	public void testCreateAIHubOpportunityRecordsProjectNameWhenOpportunityFails()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_whenFetchProject(_ACCOUNT_ID);

		_whenPostSalesforceOpportunity(null);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.createAIHubOpportunity(_ORDER_ID));

		_verifyPatchedProjectName("Test Project");
	}

	@Test
	public void testCreateAIHubOpportunityRejectsUnsupportedOrderType()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PENDING, "CLOUD_APP",
				_PAYMENT_STATUS_PENDING));

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _commerceOrderService.createAIHubOpportunity(_ORDER_ID));
	}

	@Test
	public void testCreateAIHubOpportunityRemovesClientAIHubAccountEntryId()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"aiHubAccountEntryId\": 9999, \"salesforceProjectId\": " +
					"\"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertFalse(
			orderMetadataJSONObject.has("aiHubAccountEntryId"));
	}

	@Test
	public void testCreateAIHubOpportunityRepairsExternalReferenceCode()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceOpportunityId\": \"006TEST\", " +
					"\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItems(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testCreateAIHubOpportunitySkipsOpenCart() throws Exception {
		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_OPEN));

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testCreateAIHubOpportunitySkipsOrderWithOpportunity()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceOpportunityId\": \"006TEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testCreateAIHubOpportunitySkipsOrderWithReferenceCode()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceOpportunityId\": \"006TEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setExternalReferenceCode("006TEST");

		_whenFetchCommerceOrder(order);

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderExternalReferenceCode(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString()
		);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testCreateAIHubOpportunitySkipsOrderWithoutProject()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"aiHubForm\": {\"aiHubAccountName\": \"Test\"}}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testCreateAIHubOpportunitySkipsStampingWithDuplicateSku()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setOrderItems(
			new OrderItem[] {
				_createOrderItem(null, 1L, "SKU-PLAN"),
				_createOrderItem(null, 2L, "SKU-PLAN")
			});

		_whenFetchCommerceOrder(order);

		JSONArray lineItemsJSONArray = new JSONArray(
		).put(
			new JSONObject(
			).put(
				"id", "00k-PLAN-1"
			).put(
				"productId", "SKU-PLAN"
			)
		).put(
			new JSONObject(
			).put(
				"id", "00k-PLAN-2"
			).put(
				"productId", "SKU-PLAN"
			)
		);

		_whenPostSalesforceOpportunity(lineItemsJSONArray, "006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItems(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCreateAIHubOpportunitySkipsStampingWithUnmatchedLineItem()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setOrderItems(
			new OrderItem[] {_createOrderItem(null, 1L, "SKU-PLAN")});

		_whenFetchCommerceOrder(order);

		JSONArray lineItemsJSONArray = new JSONArray(
		).put(
			new JSONObject(
			).put(
				"id", "00k-PLAN"
			).put(
				"productId", "SKU-PLAN"
			)
		).put(
			new JSONObject(
			).put(
				"id", "00k-TOKENS"
			).put(
				"productId", "SKU-TOKENS"
			)
		);

		_whenPostSalesforceOpportunity(lineItemsJSONArray, "006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItems(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCreateAIHubOpportunitySkipsStampingWithUnmatchedOrderItem()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setOrderItems(
			new OrderItem[] {
				_createOrderItem(null, 1L, "SKU-PLAN"),
				_createOrderItem(null, 2L, "SKU-TOKENS")
			});

		_whenFetchCommerceOrder(order);

		JSONArray lineItemsJSONArray = new JSONArray(
		).put(
			new JSONObject(
			).put(
				"id", "00k-PLAN"
			).put(
				"productId", "SKU-PLAN"
			)
		);

		_whenPostSalesforceOpportunity(lineItemsJSONArray, "006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItems(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCreateAIHubOpportunitySkipsStampingWithoutLineItems()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setOrderItems(
			new OrderItem[] {_createOrderItem(null, 1L, "SKU-PLAN")});

		_whenFetchCommerceOrder(order);

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItems(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCreateAIHubOpportunityStampsOrderItems() throws Exception {
		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setOrderItems(
			new OrderItem[] {
				_createOrderItem(null, 1L, "SKU-PLAN"),
				_createOrderItem(null, 2L, "SKU-TOKENS")
			});

		_whenFetchCommerceOrder(order);

		JSONArray lineItemsJSONArray = new JSONArray(
		).put(
			new JSONObject(
			).put(
				"id", "00k-TOKENS"
			).put(
				"productId", "SKU-TOKENS"
			)
		).put(
			new JSONObject(
			).put(
				"id", "00k-PLAN"
			).put(
				"productId", "SKU-PLAN"
			)
		);

		_whenPostSalesforceOpportunity(lineItemsJSONArray, "006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		ArgumentCaptor<OrderItem[]> orderItemsArgumentCaptor =
			ArgumentCaptor.forClass(OrderItem[].class);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItems(
			ArgumentMatchers.eq(order), orderItemsArgumentCaptor.capture()
		);

		OrderItem[] orderItems = orderItemsArgumentCaptor.getValue();

		Assertions.assertEquals(2, orderItems.length);
		Assertions.assertEquals(
			"00k-PLAN", orderItems[0].getExternalReferenceCode());
		Assertions.assertEquals(1L, orderItems[0].getId());
		Assertions.assertEquals(
			"00k-TOKENS", orderItems[1].getExternalReferenceCode());
		Assertions.assertEquals(2L, orderItems[1].getId());

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItem(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCreateAIHubOpportunityUsesUSRegionWithoutValidAIHubRegion()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"aiHubForm\": {\"aiHubRegion\": \"BR\"}, " +
					"\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_whenPostSalesforceOpportunity("006TEST");

		_commerceOrderService.createAIHubOpportunity(_ORDER_ID);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			"US",
			orderMetadataJSONObject.getJSONObject(
				"aiHubForm"
			).getString(
				"aiHubRegion"
			));
	}

	@Test
	public void testCreateSubscriptionUpgradeOpportunity() throws Exception {
		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\", " +
					"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		Mockito.doReturn(
			new JSONObject(
			).put(
				"data",
				new JSONObject(
				).put(
					"opportunityId", "006TEST"
				)
			)
		).when(
			_salesforceService
		).postSalesforceOpportunityOrThrow(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.anyString(), ArgumentMatchers.any(Order.class),
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		LocalDate endLocalDate = LocalDate.of(2027, 9, 30);
		LocalDate startLocalDate = LocalDate.of(2026, 12, 3);

		_commerceOrderService.createSubscriptionUpgradeOpportunity(
			endLocalDate, _ORDER_ID, startLocalDate);

		Mockito.verify(
			_salesforceService
		).postSalesforceOpportunityOrThrow(
			ArgumentMatchers.any(), ArgumentMatchers.eq(endLocalDate),
			ArgumentMatchers.anyString(), ArgumentMatchers.any(Order.class),
			ArgumentMatchers.eq(startLocalDate), ArgumentMatchers.any()
		);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		InOrder inOrder = Mockito.inOrder(_commerceOrderService);

		inOrder.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		inOrder.verify(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			"006TEST",
			orderMetadataJSONObject.getString("salesforceOpportunityId"));
		Assertions.assertEquals(
			"ai-hub-studio",
			orderMetadataJSONObject.getString("subscriptionUpgradeKey"));
	}

	@Test
	public void testCreateSubscriptionUpgradeOpportunityFailsWhenSalesforceRefuses()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\", " +
					"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		Mockito.doThrow(
			new SalesforceOpportunityException(
				String.valueOf(UUID.randomUUID()), 400, null)
		).when(
			_salesforceService
		).postSalesforceOpportunityOrThrow(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.anyString(), ArgumentMatchers.any(Order.class),
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Assertions.assertThrows(
			SalesforceOpportunityException.class,
			() -> _commerceOrderService.createSubscriptionUpgradeOpportunity(
				LocalDate.of(2027, 9, 30), _ORDER_ID,
				LocalDate.of(2026, 12, 3)));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderExternalReferenceCode(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString()
		);
	}

	@Test
	public void testCreateSubscriptionUpgradeOpportunityKeepsTheOpportunityWhenTheOrderCannotBeWritten()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\", " +
					"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		Mockito.doReturn(
			new JSONObject(
			).put(
				"data",
				new JSONObject(
				).put(
					"opportunityId", "006TEST"
				)
			)
		).when(
			_salesforceService
		).postSalesforceOpportunityOrThrow(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.anyString(), ArgumentMatchers.any(Order.class),
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		IllegalStateException illegalStateException = new IllegalStateException(
			String.valueOf(UUID.randomUUID()));

		Mockito.doThrow(
			illegalStateException
		).when(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);

		Assertions.assertSame(
			illegalStateException,
			Assertions.assertThrows(
				IllegalStateException.class,
				() ->
					_commerceOrderService.createSubscriptionUpgradeOpportunity(
						LocalDate.of(2027, 9, 30), _ORDER_ID,
						LocalDate.of(2026, 12, 3))));

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			"006TEST",
			orderMetadataJSONObject.getString("salesforceOpportunityId"));
	}

	@Test
	public void testCreateSubscriptionUpgradeOpportunitySkipsOrderWithOpportunity()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceOpportunityId\": \"006TEST\", " +
					"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.createSubscriptionUpgradeOpportunity(
			LocalDate.of(2027, 9, 30), _ORDER_ID, LocalDate.of(2026, 12, 3));

		Mockito.verify(
			_salesforceService, Mockito.never()
		).postSalesforceOpportunityOrThrow(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.anyString(), ArgumentMatchers.any(Order.class),
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testCreateSubscriptionUpgradeOpportunityStampsTheOrderItemWithoutTheCurrentSkuLine()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\", " +
				"\"subscriptionUpgradeCurrentSkuExternalReferenceCode\": " +
					"\"SKU-ACTIVATE\", \"subscriptionUpgradeKey\": " +
						"\"ai-hub-studio\"}",
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		order.setOrderItems(
			new OrderItem[] {_createOrderItem(null, 1L, "SKU-STUDIO")});

		_whenFetchCommerceOrder(order);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"data",
				new JSONObject(
				).put(
					"opportunityId", "006TEST"
				).put(
					"opportunityLineItems",
					new JSONArray(
					).put(
						new JSONObject(
						).put(
							"id", "00k-STUDIO"
						).put(
							"productId", "SKU-STUDIO"
						)
					).put(
						new JSONObject(
						).put(
							"id", "00k-ACTIVATE"
						).put(
							"productId", "SKU-ACTIVATE"
						)
					)
				)
			)
		).when(
			_salesforceService
		).postSalesforceOpportunityOrThrow(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.anyString(), ArgumentMatchers.any(Order.class),
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		_commerceOrderService.createSubscriptionUpgradeOpportunity(
			LocalDate.of(2027, 9, 30), _ORDER_ID, LocalDate.of(2026, 12, 3));

		ArgumentCaptor<OrderItem[]> orderItemsArgumentCaptor =
			ArgumentCaptor.forClass(OrderItem[].class);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItems(
			ArgumentMatchers.eq(order), orderItemsArgumentCaptor.capture()
		);

		OrderItem[] orderItems = orderItemsArgumentCaptor.getValue();

		Assertions.assertEquals(1, orderItems.length);
		Assertions.assertEquals(
			"00k-STUDIO", orderItems[0].getExternalReferenceCode());
	}

	@Test
	public void testDispatchOrderUpdateApprovesUsageReportsOfCompletedOverageOrder()
		throws Exception {

		_setUpCommerceOrderUsageReports(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
			UsageReportService.REVIEW_STATUS_COMPLETED);

		_whenFetchCommerceOrder(
			_createOverageOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_COMPLETED));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_usageReportService
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 1
		);

		Mockito.verify(
			_usageReportService, Mockito.never()
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 2
		);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testDispatchOrderUpdateAssignsCurrencyBasedOnPostalAddress()
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		_whenFetchCommerceOrder(order);

		Account userAccount = new Account();

		userAccount.setExternalReferenceCode("ACC-123");
		userAccount.setDefaultBillingAddressId(456L);

		Mockito.doReturn(
			userAccount
		).when(
			_accountService
		).fetchAccount(
			_ACCOUNT_ID
		);

		PostalAddress postalAddress = new PostalAddress();

		postalAddress.setAddressCountry(() -> "Australia");

		Mockito.doReturn(
			postalAddress
		).when(
			_postalAddressService
		).getPostalAddress(
			456L
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceAccountCurrencyService
		).assignDefaultCurrency(
			userAccount, "Australia"
		);
	}

	@Test
	public void testDispatchOrderUpdateAssignsCurrencyFallbackToOrderBillingAddress()
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		BillingAddress billingAddress = new BillingAddress();

		billingAddress.setCountryISOCode("JP");

		order.setBillingAddress(billingAddress);

		_whenFetchCommerceOrder(order);

		Account userAccount = new Account();

		userAccount.setExternalReferenceCode("ACC-123");

		Mockito.doReturn(
			userAccount
		).when(
			_accountService
		).fetchAccount(
			_ACCOUNT_ID
		);

		Country country = new Country();

		country.setTitle_i18n(() -> Map.of("en_US", "Japan"));

		Mockito.doReturn(
			country
		).when(
			_countryService
		).getCountryByA2(
			"JP"
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceAccountCurrencyService
		).assignDefaultCurrency(
			userAccount, "Japan"
		);
	}

	@Test
	public void testDispatchOrderUpdateCancelsSEOStudioOrderWithProjectOfAnotherAccount()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(456L);
		_whenGetAIHubOrders();

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyCancelledSEOStudioOrder(
			"Project a1tTEST does not belong to the account of order 1000");
	}

	@Test
	public void testDispatchOrderUpdateCancelsSEOStudioOrderWithUnprovisionedAIHub()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);

		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubForm",
				new JSONObject(
				).put(
					"administratorEmailAddress", "admin@liferay.com"
				).put(
					"aiHubAccountName", "Test"
				)
			).put(
				"salesforceProjectId", "a1tTEST"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		Mockito.doReturn(
			List.of(aiHubOrder)
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.contains("'AI_HUB'")
		);

		_whenFetchAIHubEnvironment("4321");

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyCancelledSEOStudioOrder("No AI Hub exists for project a1tTEST");
	}

	@Test
	public void testDispatchOrderUpdateCancelsSEOStudioOrderWithoutAIHub()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyCancelledSEOStudioOrder("No AI Hub exists for project a1tTEST");
	}

	@Test
	public void testDispatchOrderUpdateCompletesProvisionedProcessingSEOStudioOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\", \"seoStudio\": " +
					"{\"accountEntryId\": 4321}}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		_verifyCompletedProvisionedSEOStudioOrder();
	}

	@Test
	public void testDispatchOrderUpdateCompletesProvisionedSEOStudioOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\", \"seoStudio\": " +
					"{\"accountEntryId\": 4321}}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		_verifyCompletedProvisionedSEOStudioOrder();
	}

	@Test
	public void testDispatchOrderUpdateCompletesSettledOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED));

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createAIHubOpportunity(
			ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testDispatchOrderUpdateCompletesUsageReportsOfCancelledOverageOrder()
		throws Exception {

		_setUpCommerceOrderUsageReports(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW);

		_whenFetchCommerceOrder(
			_createOverageOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_CANCELLED));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_usageReportService
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_COMPLETED, 1
		);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testDispatchOrderUpdateCreatesAIHubOpportunity()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).createAIHubOpportunity(
			ArgumentMatchers.any(Order.class)
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).createAIHubOpportunity(
			ArgumentMatchers.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testDispatchOrderUpdateCreatesOverageOpportunity()
		throws Exception {

		_setUpCommerceOrderUsageReports(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
			UsageReportService.REVIEW_STATUS_APPROVED);

		_whenPostSalesforceOpportunity("006TEST");

		_whenFetchCommerceOrder(
			_createOverageOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			"006TEST",
			orderMetadataJSONObject.getString("salesforceOpportunityId"));

		Assertions.assertEquals(
			"006TEST", customFields.get("salesforceOpportunityId"));

		Mockito.verify(
			_usageReportService
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 1
		);

		Mockito.verify(
			_usageReportService, Mockito.never()
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 2
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItems(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testDispatchOrderUpdateDoesNotAssignCurrencyIfCountryNotMapped()
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "DXP_APP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		BillingAddress billingAddress = new BillingAddress();

		billingAddress.setCountryISOCode("XX");

		order.setBillingAddress(billingAddress);

		_whenFetchCommerceOrder(order);

		Account userAccount = new Account();

		userAccount.setExternalReferenceCode("ACC-123");

		Mockito.doReturn(
			userAccount
		).when(
			_accountService
		).fetchAccount(
			_ACCOUNT_ID
		);

		Country country = new Country();

		country.setTitle_i18n(() -> Map.of("en_US", "UnknownCountry"));

		Mockito.doReturn(
			country
		).when(
			_countryService
		).getCountryByA2(
			"XX"
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceAccountCurrencyService
		).assignDefaultCurrency(
			userAccount, "UnknownCountry"
		);
	}

	@Test
	public void testDispatchOrderUpdateLeavesSEOStudioOrderPendingWhenProvisioningFails()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);
		_whenGetAIHubOrders();

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		_verifyPendingSEOStudioOrder();
	}

	@Test
	public void testDispatchOrderUpdateLeavesSEOStudioOrderPendingWhenProvisioningThrows()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);
		_whenGetAIHubOrders();

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceOrderService.dispatchOrderUpdate(_ORDER_ID));

		_verifyPendingSEOStudioOrder();

		_whenProvisionAIHub();

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			ArgumentMatchers.any(), ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED)
		);
	}

	@Test
	public void testDispatchOrderUpdateLogsOverageOrderWithoutProject(
			CapturedOutput capturedOutput)
		throws Exception {

		_whenFetchCommerceOrder(
			_createOverageOrder(
				"{}", CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Assertions.assertTrue(
			capturedOutput.getOut(
			).contains(
				"Unable to create a Salesforce opportunity for overage order " +
					_ORDER_ID
			));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verifyNoInteractions(_usageReportService);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testDispatchOrderUpdatePatchesOverageOpportunityIdFromOrderMetadata()
		throws Exception {

		_setUpCommerceOrderUsageReports(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW);

		_whenFetchCommerceOrder(
			_createOverageOrder(
				"{\"salesforceOpportunityId\": \"006TEST\", " +
					"\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			_ORDER_ID, Map.of("salesforceOpportunityId", "006TEST")
		);

		Mockito.verify(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);

		Mockito.verify(
			_usageReportService
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 1
		);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testDispatchOrderUpdateProcessesPendingSubscriptionUpgradeOrder()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\", " +
				"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		_whenFetchCommerceOrder(order);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_subscriptionUpgradeOrderService
		).processSubscriptionUpgradeOrder(
			order
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createAIHubOpportunity(
			ArgumentMatchers.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testDispatchOrderUpdateProvisionsSEOStudioOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);
		_whenGetAIHubOrders();
		_whenProvisionAIHub();

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		_verifyProvisionedSEOStudioOrder("admin@liferay.com", "Test");
	}

	@Test
	public void testDispatchOrderUpdateProvisionsSEOStudioOrderOnce()
		throws Exception {

		Order order = _createSEOStudioOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		_whenFetchCommerceOrder(order);

		_whenFetchProject(_ACCOUNT_ID);
		_whenGetAIHubOrders();

		Mockito.doAnswer(
			invocation -> {
				_commerceOrderService.provisionSEOStudio(order);

				return new JSONObject(
				).put(
					"accountEntryId", 4321L
				);
			}
		).when(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		_verifyProvisionedSEOStudioOrder("admin@liferay.com", "Test");
	}

	@Test
	public void testDispatchOrderUpdateProvisionsSEOStudioOrderWithDefaultNames()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);
		_whenGetAIHubOrders();
		_whenProvisionAIHub();

		UserAccount userAccount = new UserAccount();

		userAccount.setFamilyName("Ribeiro");

		Mockito.doReturn(
			userAccount
		).when(
			_userAccountService
		).getUserAccountByEmailAddress(
			"admin@liferay.com"
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		ArgumentCaptor<JSONObject> provisionArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("a1tTEST"),
			provisionArgumentCaptor.capture()
		);

		JSONObject provisionJSONObject = provisionArgumentCaptor.getValue();

		JSONObject userAccountJSONObject = provisionJSONObject.getJSONArray(
			"userAccounts"
		).getJSONObject(
			0
		);

		Assertions.assertEquals(
			"AI Hub", userAccountJSONObject.getString("firstName"));
		Assertions.assertEquals(
			"Ribeiro", userAccountJSONObject.getString("lastName"));
	}

	@Test
	public void testDispatchOrderUpdateProvisionsSEOStudioOrderWithSEOStudioAdministrator()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				new JSONObject(
				).put(
					"salesforceProjectId", "a1tTEST"
				).put(
					"seoStudioForm",
					new JSONObject(
					).put(
						"administratorEmailAddress", "seo@liferay.com"
					)
				).toString(),
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);
		_whenGetAIHubOrders();
		_whenProvisionAIHub();

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		_verifyProvisionedSEOStudioOrder("seo@liferay.com", "Test");
	}

	@Test
	public void testDispatchOrderUpdateProvisionsSEOStudioOrderWithTierOfUpgradeOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);

		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm",
				new JSONObject(
				).put(
					"administratorEmailAddress", "admin@liferay.com"
				).put(
					"aiHubAccountName", "Test"
				)
			).put(
				"salesforceProjectId", "a1tTEST"
			).put(
				"tier", "activate"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		aiHubOrder.setId(900L);

		Order subscriptionUpgradeOrder = _createSubscriptionUpgradeOrder(
			new JSONObject());

		subscriptionUpgradeOrder.setId(901L);

		_whenGetProvisionedAIHubOrders(aiHubOrder, subscriptionUpgradeOrder);

		_whenProvisionAIHub();

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		ArgumentCaptor<JSONObject> provisionArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("a1tTEST"),
			provisionArgumentCaptor.capture()
		);

		JSONObject provisionJSONObject = provisionArgumentCaptor.getValue();

		Assertions.assertEquals(
			"studio", provisionJSONObject.getString("tier"));
	}

	@Test
	public void testDispatchOrderUpdateProvisionsSEOStudioOrderWithoutTier()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
		_whenFetchProject(_ACCOUNT_ID);
		_whenGetAIHubOrders(null);
		_whenProvisionAIHub();

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		ArgumentCaptor<JSONObject> provisionArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("a1tTEST"),
			provisionArgumentCaptor.capture()
		);

		JSONObject provisionJSONObject = provisionArgumentCaptor.getValue();

		Assertions.assertFalse(provisionJSONObject.has("tier"));
	}

	@Test
	public void testDispatchOrderUpdateSavesOverageOpportunityIdBeforeExternalReferenceCode()
		throws Exception {

		_setUpCommerceOrderUsageReports(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW);

		_whenPostSalesforceOpportunity("006TEST");

		_whenFetchCommerceOrder(
			_createOverageOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		InOrder inOrder = Mockito.inOrder(_commerceOrderService);

		inOrder.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		inOrder.verify(
			_commerceOrderService
		).patchOrderExternalReferenceCode(
			_ORDER_ID, "006TEST"
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		Assertions.assertEquals(
			"006TEST", customFields.get("salesforceOpportunityId"));

		Mockito.verify(
			_usageReportService, Mockito.never()
		).patchReviewStatus(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testDispatchOrderUpdateSendsInvoiceNotificationForMoneyOrderPending()
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "OTHER",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_PENDING);

		order.setPaymentMethod("money-order");

		Mockito.doReturn(
			order
		).when(
			_commerceOrderService
		).fetchCommerceOrder(
			_ORDER_ID
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeSettledOrder(
			Mockito.any(Order.class)
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).patchOrderCustomFields(
			Mockito.anyLong(), Mockito.anyMap()
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"body", "Test Invoice Body"
		).put(
			"from", "do-not-reply@liferay.com"
		).put(
			"fromName", "One Liferay"
		).put(
			"subject", "One Liferay - Invoice Order"
		).put(
			"to", "accounts-receivables-intl@liferay.com"
		);

		Mockito.doReturn(
			jsonObject
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-INVOICE-ORDER-SUBMIT-TEMPLATE"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			"do-not-reply@liferay.com", "One Liferay",
			"accounts-receivables-intl@liferay.com",
			"One Liferay - Invoice Order", "Test Invoice Body"
		);

		ArgumentCaptor<Map<String, ?>> customFieldsCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			Mockito.eq(_ORDER_ID), customFieldsCaptor.capture()
		);

		Map<String, ?> captured = customFieldsCaptor.getValue();

		JSONObject metadataJSONObject = new JSONObject(
			(String)captured.get("order-metadata"));

		Assertions.assertTrue(
			metadataJSONObject.getBoolean("invoiceNotificationSent"));
	}

	@Test
	public void testDispatchOrderUpdateSendsInvoiceNotificationForPayPalCompleted()
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED, "OTHER",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		order.setPaymentMethod("paypal");

		Mockito.doReturn(
			order
		).when(
			_commerceOrderService
		).fetchCommerceOrder(
			_ORDER_ID
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeSettledOrder(
			Mockito.any(Order.class)
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).patchOrderCustomFields(
			Mockito.anyLong(), Mockito.anyMap()
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"body", "Test Invoice Body"
		).put(
			"from", "do-not-reply@liferay.com"
		).put(
			"fromName", "One Liferay"
		).put(
			"subject", "One Liferay - Invoice Order"
		).put(
			"to", "accounts-receivables-intl@liferay.com"
		);

		Mockito.doReturn(
			jsonObject
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-INVOICE-ORDER-SUBMIT-TEMPLATE"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			"do-not-reply@liferay.com", "One Liferay",
			"accounts-receivables-intl@liferay.com",
			"One Liferay - Invoice Order", "Test Invoice Body"
		);
	}

	@Test
	public void testDispatchOrderUpdateSendsNoInvoiceNotificationForASubscriptionUpgradeOrder()
		throws Exception {

		Order order = _createAIHubOrder(
			"{\"salesforceProjectId\": \"a1tTEST\", " +
				"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setPaymentMethod("money-order");

		_whenFetchCommerceOrder(order);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_subscriptionUpgradeOrderService
		).processSubscriptionUpgradeOrder(
			order
		);

		Mockito.verifyNoInteractions(_notificationTemplateService);
	}

	@Test
	public void testDispatchOrderUpdateSkipsCompletedSEOStudioOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\", \"seoStudio\": " +
					"{\"accountEntryId\": 4321}}",
				CommerceOrderConstants.ORDER_STATUS_COMPLETED));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyInt()
		);
	}

	@Test
	public void testDispatchOrderUpdateSkipsInvoiceNotificationWhenAlreadySent()
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "OTHER",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_PENDING);

		order.setPaymentMethod("money-order");
		order.setCustomFields(
			HashMapBuilder.put(
				"order-metadata",
				new JSONObject(
				).put(
					"invoiceNotificationSent", true
				).toString()
			).build());

		Mockito.doReturn(
			order
		).when(
			_commerceOrderService
		).fetchCommerceOrder(
			_ORDER_ID
		);

		Mockito.doNothing(
		).when(
			_commerceOrderService
		).completeSettledOrder(
			Mockito.any(Order.class)
		);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verifyNoInteractions(_notificationQueueEntryService);
	}

	@Test
	public void testDispatchOrderUpdateSkipsMissingOrder() throws Exception {
		_whenFetchCommerceOrder(null);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createAIHubOpportunity(
			ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testDispatchOrderUpdateSkipsOverageOrderInFlight(
			CapturedOutput capturedOutput)
		throws Exception {

		_setUpCommerceOrderUsageReports(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW);

		Order order = _createOverageOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		Mockito.doAnswer(
			invocation -> {
				_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

				return new JSONObject(
				).put(
					"data",
					new JSONObject(
					).put(
						"opportunityId", "006TEST"
					)
				);
			}
		).when(
			_salesforceService
		).postSalesforceOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(Order.class), ArgumentMatchers.any()
		);

		_whenFetchCommerceOrder(order);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_salesforceService
		).postSalesforceOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(Order.class), ArgumentMatchers.any()
		);

		Mockito.verify(
			_usageReportService
		).getCommerceOrderUsageReports(
			_ORDER_ID
		);

		Mockito.verify(
			_usageReportService
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 1
		);

		Assertions.assertFalse(
			capturedOutput.getOut(
			).contains(
				"Unable to create a Salesforce opportunity"
			));
	}

	@Test
	public void testDispatchOrderUpdateSkipsOverageOrderWithSalesforceOpportunityId()
		throws Exception {

		_setUpCommerceOrderUsageReports(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
			UsageReportService.REVIEW_STATUS_APPROVED);

		Order order = _createOverageOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		Map<String, String> customFields =
			(Map<String, String>)order.getCustomFields();

		customFields.put("salesforceOpportunityId", "006TEST");

		_whenFetchCommerceOrder(order);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_usageReportService
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 1
		);

		Mockito.verify(
			_usageReportService, Mockito.never()
		).patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 2
		);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testDispatchOrderUpdateSkipsPendingOverageOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createOverageOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);

		Mockito.verifyNoInteractions(_usageReportService);

		_verifyNeverPostedOpportunity();
	}

	@Test
	public void testDispatchOrderUpdateSkipsProcessingAIHubOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).createAIHubOpportunity(
			ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testDispatchOrderUpdateSkipsProcessingSEOStudioOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyInt()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	@Test
	public void testDispatchOrderUpdateSkipsProcessingSubscriptionUpgradeOrder()
		throws Exception {

		_whenFetchCommerceOrder(
			_createAIHubOrder(
				"{\"salesforceProjectId\": \"a1tTEST\", " +
					"\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
				CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verifyNoInteractions(_subscriptionUpgradeOrderService);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeSettledOrder(
			ArgumentMatchers.any(Order.class)
		);
	}

	@Test
	public void testDispatchOrderUpdateSkipsUnpaidSEOStudioOrder()
		throws Exception {

		Order order = _createSEOStudioOrder(
			"{\"salesforceProjectId\": \"a1tTEST\"}",
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		order.setPaymentStatus(_PAYMENT_STATUS_PENDING);

		_whenFetchCommerceOrder(order);

		_commerceOrderService.dispatchOrderUpdate(_ORDER_ID);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyPendingSEOStudioOrder();
	}

	@Test
	public void testFetchCommerceOrderRequestsEveryOrderItem()
		throws Exception {

		_mockOrderResource(
			() -> _commerceOrderService.fetchCommerceOrder(_ORDER_ID));

		Mockito.verify(
			_orderResourceBuilder
		).parameters(
			"nestedFields",
			"account,billingAddress,customFields,orderItems," +
				"orderItems.customFields",
			"orderItems.pageSize", "-1"
		);
	}

	@Test
	public void testFetchCommerceOrderRequestsOnlyGivenNestedFields()
		throws Exception {

		_mockOrderResource(
			() -> _commerceOrderService.fetchCommerceOrder(
				_ORDER_ID, "customFields"));

		Mockito.verify(
			_orderResourceBuilder
		).parameters(
			"nestedFields", "customFields", "orderItems.pageSize", "-1"
		);
	}

	@Test
	public void testGetLatestOrdersSkipsDuplicateOrders() throws Exception {
		List<Order> orders = _getLatestOrders(
			10, _createOrdersPage(4, 1L, 2L), _createOrdersPage(4, 2L, 3L));

		Assertions.assertEquals(
			List.of(1L, 2L, 3L),
			orders.stream(
			).map(
				Order::getId
			).toList());
	}

	@Test
	public void testGetLatestOrdersStopsAtTheMaximum() throws Exception {
		List<Order> orders = _getLatestOrders(
			1, _createOrdersPage(6, 1L, 2L), _createOrdersPage(6, 3L, 4L));

		Assertions.assertEquals(
			List.of(1L),
			orders.stream(
			).map(
				Order::getId
			).toList());
	}

	@Test
	public void testGetOrderTypeExternalReferenceCodeForAIHubPlan()
		throws Exception {

		_setUpAIHubSku("01tVO00000TVrljYAD", "activate");

		Assertions.assertEquals(
			"AI_HUB",
			(String)ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getOrderTypeExternalReferenceCode",
				"OPP-1",
				List.of(
					_createSalesforceOpportunityLineItem(
						"01tVO00000TVrljYAD"))));
	}

	@Test
	public void testGetOrderTypeExternalReferenceCodeForAIHubPlanAndCMP()
		throws Exception {

		_setUpAIHubSku("01tVO00000TVrljYAD", "activate");

		Mockito.when(
			_commerceSkuService.fetchProductId("PRDCT-CMP")
		).thenReturn(
			9L
		);

		Mockito.when(
			_commerceProductService.fetchProduct(9L)
		).thenReturn(
			_createProduct("cmp")
		);

		Assertions.assertNull(
			(String)ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getOrderTypeExternalReferenceCode",
				"OPP-1",
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD"),
					_createSalesforceOpportunityLineItem("PRDCT-CMP"))));
	}

	@Test
	public void testGetOrderTypeExternalReferenceCodeForAIHubTokens()
		throws Exception {

		_setUpAIHubSku("01tVO00000TVrlkYAD", null);

		Assertions.assertNull(
			(String)ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getOrderTypeExternalReferenceCode",
				"OPP-1",
				List.of(
					_createSalesforceOpportunityLineItem(
						"01tVO00000TVrlkYAD"))));
	}

	@Test
	public void testGetOrderTypeExternalReferenceCodeFromSolutionType()
		throws Exception {

		Mockito.when(
			_commerceSkuService.fetchProductId("PRDCT-DSR")
		).thenReturn(
			5L
		);

		Mockito.when(
			_commerceProductService.fetchProduct(5L)
		).thenReturn(
			_createProduct("dsr")
		);

		Assertions.assertEquals(
			"DSR",
			(String)ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getOrderTypeExternalReferenceCode",
				"OPP-1",
				List.of(
					_createSalesforceOpportunityLineItem("PRDCT-UNKNOWN"),
					_createSalesforceOpportunityLineItem("PRDCT-DSR"))));
	}

	@Test
	public void testGetOrderTypeExternalReferenceCodeWithMixedSolutionTypes()
		throws Exception {

		Mockito.when(
			_commerceSkuService.fetchProductId("PRDCT-DSR")
		).thenReturn(
			5L
		);

		Mockito.when(
			_commerceSkuService.fetchProductId("PRDCT-LDP")
		).thenReturn(
			6L
		);

		Mockito.when(
			_commerceProductService.fetchProduct(5L)
		).thenReturn(
			_createProduct("dsr")
		);

		Mockito.when(
			_commerceProductService.fetchProduct(6L)
		).thenReturn(
			_createProduct("liferay-data-platform")
		);

		Assertions.assertEquals(
			"DSR",
			(String)ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getOrderTypeExternalReferenceCode",
				"OPP-1",
				List.of(
					_createSalesforceOpportunityLineItem("PRDCT-DSR"),
					_createSalesforceOpportunityLineItem("PRDCT-DSR"))));

		Assertions.assertNull(
			(String)ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getOrderTypeExternalReferenceCode",
				"OPP-1",
				List.of(
					_createSalesforceOpportunityLineItem("PRDCT-DSR"),
					_createSalesforceOpportunityLineItem("PRDCT-LDP"))));
	}

	@Test
	public void testGetOrderTypeExternalReferenceCodeWithoutMappedSolutionType()
		throws Exception {

		Mockito.when(
			_commerceSkuService.fetchProductId("PRDCT-SEO")
		).thenReturn(
			7L
		);

		Mockito.when(
			_commerceProductService.fetchProduct(7L)
		).thenReturn(
			_createProduct("seo-studio")
		);

		Assertions.assertNull(
			(String)ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getOrderTypeExternalReferenceCode",
				"OPP-1",
				List.of(
					_createSalesforceOpportunityLineItem(""),
					_createSalesforceOpportunityLineItem("PRDCT-SEO"))));
	}

	@Test
	public void testGetOrdersRequestsOnlyGivenNestedFields() throws Exception {
		OrderResource orderResource = Mockito.mock(OrderResource.class);

		Mockito.when(
			orderResource.getOrdersPage(
				ArgumentMatchers.isNull(), ArgumentMatchers.eq("status eq 0"),
				ArgumentMatchers.any(Pagination.class),
				ArgumentMatchers.isNull())
		).thenReturn(
			_createOrdersPage(1, 1L)
		);

		_mockOrderResource(
			() -> {
				Mockito.when(
					_orderResourceBuilder.build()
				).thenReturn(
					orderResource
				);

				_commerceOrderService.getOrders("status eq 0", "customFields");
			});

		Mockito.verify(
			_orderResourceBuilder
		).parameters(
			"nestedFields", "customFields", "orderItems.pageSize", "-1"
		);
	}

	@Test
	public void testGetProductPlaceholdersUsesAbsoluteThumbnailURL()
		throws Exception {

		ReflectionTestUtils.setField(
			_commerceOrderService, "lxcDXPMainDomain", "one.liferay.com");
		ReflectionTestUtils.setField(
			_commerceOrderService, "lxcDXPServerProtocol", "https");

		Product product = _createProduct("dxp");

		product.setThumbnail(() -> "/documents/thumb.png");

		Mockito.when(
			_commerceProductService.fetchProduct(9L)
		).thenReturn(
			product
		);

		OrderItem orderItem = new OrderItem();

		orderItem.setProductId(() -> 9L);

		Map<String, String> productPlaceholders =
			ReflectionTestUtils.invokeMethod(
				_commerceOrderService, "_getProductPlaceholders",
				(Object)new OrderItem[] {orderItem});

		Assertions.assertEquals(
			"https://one.liferay.com/documents/thumb.png",
			productPlaceholders.get("PRODUCT_THUMBNAIL"));
	}

	@Test
	public void testOnApplicationReadyCompletesSettledOrders()
		throws Exception {

		Mockito.doThrow(
			new Exception()
		).when(
			_commerceOrderService
		).completeSettledOrders();

		_commerceOrderService.onApplicationReady();

		Mockito.verify(
			_commerceOrderService
		).completeSettledOrders();
	}

	@Test
	public void testProvisionAIHubChangesTierOfSubscriptionUpgradeOrder()
		throws Exception {

		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm", new JSONObject()
			).put(
				"aiHubRegion", "EU"
			).put(
				"salesforceProjectId", "a1tTEST"
			).put(
				"tier", "activate"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		aiHubOrder.setId(900L);

		_whenGetProvisionedAIHubOrders(aiHubOrder);

		Mockito.doReturn(
			new JSONObject()
		).when(
			_aiHubService
		).patchProvisioningTier(
			"EU", "a1tTEST", "studio"
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createSubscriptionUpgradeOrder(new JSONObject()));

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertFalse(orderMetadataJSONObject.has("aiHubRegion"));
		Assertions.assertTrue(
			orderMetadataJSONObject.has("aiHubTierChangeDate"));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addSubscriptionUpgradeTierChangeErrorIssue(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionAIHubIgnoresContractOfAnotherProject()
		throws Exception {

		Order order = _createProvisionableAIHubOrder();

		_whenFetchContract("a1tOTHER");
		_whenFetchProject(_ACCOUNT_ID);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).putAIHubEnvironment(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("AI-HUB-a1tTEST"),
			jsonObjectArgumentCaptor.capture()
		);

		JSONObject jsonObject = jsonObjectArgumentCaptor.getValue();

		Assertions.assertFalse(
			jsonObject.has("r_contractToEnvironment_c_contractERC"));
	}

	@Test
	public void testProvisionAIHubInRegionOfAIHubEnvironment()
		throws Exception {

		Order order = _createProvisionableAIHubOrder("EU");

		_whenFetchAIHubEnvironmentOfRegion("EU");
		_whenFetchProject(_ACCOUNT_ID);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		Mockito.verify(
			_aiHubService
		).provision(
			ArgumentMatchers.eq("EU"), ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionAIHubInRegionOfAIHubForm() throws Exception {
		Order order = _createProvisionableAIHubOrder("EU");

		_whenFetchContract("a1tTEST");
		_whenFetchProject(_ACCOUNT_ID);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.eq("EU"), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertEquals(
			4321L, orderMetadataJSONObject.getLong("aiHubAccountEntryId"));
		Assertions.assertEquals(
			"EU", orderMetadataJSONObject.getString("aiHubRegion"));
		Assertions.assertEquals(
			_AI_HUB_EU_URL, orderMetadataJSONObject.getString("aiHubURL"));

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_aiHubService
		).putAIHubEnvironment(
			ArgumentMatchers.eq("EU"), ArgumentMatchers.eq("AI-HUB-a1tTEST"),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionAIHubKeepsAIHubAccountWhenContractLookupFails()
		throws Exception {

		Order order = _createProvisionableAIHubOrder();

		_whenFetchProject(_ACCOUNT_ID);

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_contractService
		).fetchContractByExternalReferenceCode(
			ArgumentMatchers.anyString()
		);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			4321L, orderMetadataJSONObject.getLong("aiHubAccountEntryId"));
	}

	@Test
	public void testProvisionAIHubKeepsAIHubAccountWhenEnvironmentIsNotSaved()
		throws Exception {

		Order order = _createProvisionableAIHubOrder();

		_whenFetchContract("a1tTEST");
		_whenFetchProject(_ACCOUNT_ID);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Mockito.doReturn(
			null
		).when(
			_aiHubService
		).putAIHubEnvironment(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			4321L, orderMetadataJSONObject.getLong("aiHubAccountEntryId"));
	}

	@Test
	public void testProvisionAIHubKeepsTierChangeWhenOrderMetadataIsNotSaved()
		throws Exception {

		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm", new JSONObject()
			).put(
				"salesforceProjectId", "a1tTEST"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		aiHubOrder.setId(900L);

		_whenGetProvisionedAIHubOrders(aiHubOrder);

		Mockito.doReturn(
			new JSONObject()
		).when(
			_aiHubService
		).patchProvisioningTier(
			"US", "a1tTEST", "studio"
		);

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createSubscriptionUpgradeOrder(new JSONObject()));

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addSubscriptionUpgradeTierChangeErrorIssue(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionAIHubPutsAIHubEnvironment() throws Exception {
		Order order = _createProvisionableAIHubOrder();

		_whenFetchContract("a1tTEST");
		_whenFetchProject(_ACCOUNT_ID);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		JSONObject patchedOrderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			4321L,
			patchedOrderMetadataJSONObject.getLong("aiHubAccountEntryId"));
		Assertions.assertEquals(
			"US", patchedOrderMetadataJSONObject.getString("aiHubRegion"));
		Assertions.assertEquals(
			_AI_HUB_URL, patchedOrderMetadataJSONObject.getString("aiHubURL"));

		Mockito.verify(
			_aiHubService
		).provision(
			ArgumentMatchers.eq("US"), ArgumentMatchers.any()
		);

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).putAIHubEnvironment(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("AI-HUB-a1tTEST"),
			jsonObjectArgumentCaptor.capture()
		);

		JSONObject jsonObject = jsonObjectArgumentCaptor.getValue();

		Assertions.assertEquals(
			"active", jsonObject.getString("activationStatus"));
		Assertions.assertEquals(
			"admin@liferay.com", jsonObject.getString("adminEmailAddress"));
		Assertions.assertEquals(
			"AI Hub", jsonObject.getString("adminFirstName"));
		Assertions.assertEquals(
			"Administrator", jsonObject.getString("adminLastName"));
		Assertions.assertEquals(
			"4321", jsonObject.getString("externalEnvironmentId"));
		Assertions.assertEquals("Test", jsonObject.getString("name"));
		Assertions.assertEquals("AI Hub", jsonObject.getString("offering"));
		Assertions.assertEquals(
			"admin@liferay.com", jsonObject.getString("ownerEmailAddress"));
		Assertions.assertEquals(
			_ACCOUNT_ID,
			jsonObject.getLong("r_accountEntryToEnvironment_accountEntryId"));
		Assertions.assertEquals(
			"800TEST",
			jsonObject.getString("r_contractToEnvironment_c_contractERC"));
		Assertions.assertEquals(
			"a1tTEST",
			jsonObject.getString("r_projectToEnvironment_c_projectERC"));
	}

	@Test
	public void testProvisionAIHubPutsAIHubEnvironmentWhenOrderMetadataIsNotSaved()
		throws Exception {

		Order order = _createProvisionableAIHubOrder();

		_whenFetchContract("a1tTEST");
		_whenFetchProject(_ACCOUNT_ID);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).putAIHubEnvironment(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("AI-HUB-a1tTEST"),
			jsonObjectArgumentCaptor.capture()
		);

		JSONObject jsonObject = jsonObjectArgumentCaptor.getValue();

		Assertions.assertEquals(
			"4321", jsonObject.getString("externalEnvironmentId"));
	}

	@Test
	public void testProvisionAIHubPutsAIHubEnvironmentWithoutProject()
		throws Exception {

		Order order = _createProvisionableAIHubOrder();

		_setAIHubOrderFields(
			order,
			new JSONObject(
			).put(
				"aiHubForm",
				new JSONObject(
				).put(
					"administratorEmailAddress", "admin@liferay.com"
				).put(
					"aiHubAccountName", "Test"
				)
			).toString());

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).putAIHubEnvironment(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("AI-HUB-ACCNT-TEST"),
			jsonObjectArgumentCaptor.capture()
		);

		JSONObject jsonObject = jsonObjectArgumentCaptor.getValue();

		Assertions.assertEquals(
			"4321", jsonObject.getString("externalEnvironmentId"));
		Assertions.assertEquals("Test", jsonObject.getString("name"));
		Assertions.assertEquals(
			_ACCOUNT_ID,
			jsonObject.getLong("r_accountEntryToEnvironment_accountEntryId"));
		Assertions.assertFalse(
			jsonObject.has("r_contractToEnvironment_c_contractERC"));
		Assertions.assertFalse(
			jsonObject.has("r_projectToEnvironment_c_projectERC"));
	}

	@Test
	public void testProvisionAIHubPutsTheAdministratorNamesOfTheAIHubForm()
		throws Exception {

		Order order = _createProvisionableAIHubOrder();

		Map<String, String> customFields =
			(Map<String, String>)order.getCustomFields();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		JSONObject aiHubFormJSONObject = orderMetadataJSONObject.getJSONObject(
			"aiHubForm");

		aiHubFormJSONObject.put(
			"administratorFirstName", "Jane"
		).put(
			"administratorLastName", "Doe"
		);

		customFields.put("order-metadata", orderMetadataJSONObject.toString());

		_whenFetchContract("a1tTEST");
		_whenFetchProject(_ACCOUNT_ID);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).putAIHubEnvironment(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("AI-HUB-a1tTEST"),
			jsonObjectArgumentCaptor.capture()
		);

		JSONObject jsonObject = jsonObjectArgumentCaptor.getValue();

		Assertions.assertEquals("Jane", jsonObject.getString("adminFirstName"));
		Assertions.assertEquals("Doe", jsonObject.getString("adminLastName"));
	}

	@Test
	public void testProvisionAIHubReportsFailedTierChange() throws Exception {
		_whenGetAIHubOrders();

		WebClientResponseException webClientResponseException =
			WebClientResponseException.create(
				500, "Internal Server Error", HttpHeaders.EMPTY, new byte[0],
				StandardCharsets.UTF_8);

		Mockito.doThrow(
			webClientResponseException
		).when(
			_aiHubService
		).patchProvisioningTier(
			"US", "a1tTEST", "studio"
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createSubscriptionUpgradeOrder(new JSONObject()));

		Mockito.verify(
			_aiHubService
		).patchProvisioningTier(
			"US", "a1tTEST", "studio"
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeTierChangeErrorIssue(
			webClientResponseException, _ORDER_ID, "a1tTEST"
		);
	}

	@Test
	public void testProvisionAIHubReportsTierChangeOfAnotherTier()
		throws Exception {

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createAIHubOrder(
				new JSONObject(
				).put(
					"salesforceProjectId", "a1tTEST"
				).put(
					"subscriptionUpgradeKey", "ai-hub-studio"
				).put(
					"tier", "activate"
				).toString(),
				CommerceOrderConstants.ORDER_STATUS_COMPLETED));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioningTier(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeTierChangeErrorIssue(
			ArgumentMatchers.any(IllegalStateException.class),
			ArgumentMatchers.eq(_ORDER_ID), ArgumentMatchers.eq("a1tTEST")
		);
	}

	@Test
	public void testProvisionAIHubReportsTierChangeToAnotherTier()
		throws Exception {

		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm", new JSONObject()
			).put(
				"salesforceProjectId", "a1tTEST"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		aiHubOrder.setId(900L);

		_whenGetProvisionedAIHubOrders(aiHubOrder);

		Mockito.doReturn(
			new JSONObject(
			).put(
				"tier", "activate"
			)
		).when(
			_aiHubService
		).patchProvisioningTier(
			"US", "a1tTEST", "studio"
		);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createSubscriptionUpgradeOrder(new JSONObject()));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeTierChangeErrorIssue(
			ArgumentMatchers.any(IllegalStateException.class),
			ArgumentMatchers.eq(_ORDER_ID), ArgumentMatchers.eq("a1tTEST")
		);
	}

	@Test
	public void testProvisionAIHubReportsTierChangeWithoutAIHub()
		throws Exception {

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createSubscriptionUpgradeOrder(new JSONObject()));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioningTier(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeTierChangeErrorIssue(
			ArgumentMatchers.any(IllegalStateException.class),
			ArgumentMatchers.eq(_ORDER_ID), ArgumentMatchers.eq("a1tTEST")
		);
	}

	@Test
	public void testProvisionAIHubReportsTierChangeWithoutProject()
		throws Exception {

		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm", new JSONObject()
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		aiHubOrder.setId(900L);

		_whenGetProvisionedAIHubOrders(aiHubOrder);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createAIHubOrder(
				new JSONObject(
				).put(
					"subscriptionUpgradeKey", "ai-hub-studio"
				).put(
					"tier", "studio"
				).toString(),
				CommerceOrderConstants.ORDER_STATUS_COMPLETED));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioningTier(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_provisioningIssueService
		).addSubscriptionUpgradeTierChangeErrorIssue(
			ArgumentMatchers.any(IllegalStateException.class),
			ArgumentMatchers.eq(_ORDER_ID), ArgumentMatchers.eq("")
		);
	}

	@Test
	public void testProvisionAIHubSkipsAIHubEnvironmentInAnotherRegion()
		throws Exception {

		Order order = _createProvisionableAIHubOrder("EU");

		_whenFetchAIHubEnvironmentOfRegion(null);
		_whenFetchProject(_ACCOUNT_ID);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).putAIHubEnvironment(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionAIHubSkipsChangedTierOfSubscriptionUpgradeOrder()
		throws Exception {

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub",
			_createSubscriptionUpgradeOrder(
				new JSONObject(
				).put(
					"aiHubTierChangeDate", String.valueOf(UUID.randomUUID())
				)));

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioningTier(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addSubscriptionUpgradeTierChangeErrorIssue(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionAIHubSkipsProjectOfAnotherAccount()
		throws Exception {

		Order order = _createProvisionableAIHubOrder();

		_whenFetchProject(_ACCOUNT_ID + 1);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).putAIHubEnvironment(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionAIHubSkipsUnsupportedAIHubRegion()
		throws Exception {

		Order order = _createProvisionableAIHubOrder("BR");

		_whenFetchContract("a1tTEST");
		_whenFetchProject(_ACCOUNT_ID);

		ReflectionTestUtils.invokeMethod(
			_commerceOrderService, "_provisionAiHub", order);

		Mockito.verify(
			_aiHubService, Mockito.never()
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testProvisionSEOStudioIgnoresAIHubFormRegion()
		throws Exception {

		_whenGetProvisionedAIHubOrders(
			_createProvisionedAIHubOrder("EU", null, 900L));

		_provisionSEOStudio();

		_verifySEOStudioRegion("US");
	}

	@Test
	public void testProvisionSEOStudioStaysPendingWhenRegionFails()
		throws Exception {

		_whenGetProvisionedAIHubOrders(
			_createProvisionedAIHubOrder(null, "BR", 900L));

		_provisionSEOStudio();

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_aiHubService
		).getAIHubURL(
			"EU"
		);

		_whenGetProvisionedAIHubOrders(
			_createProvisionedAIHubOrder(null, "EU", 900L));

		_provisionSEOStudio();

		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		_verifyPendingSEOStudioOrder();
	}

	@Test
	public void testProvisionSEOStudioUsesNewestAIHubOrderOfProject()
		throws Exception {

		Order otherProjectAIHubOrder = _createProvisionedAIHubOrder(
			null, "US", 902L);

		_setAIHubOrderFields(
			otherProjectAIHubOrder,
			CommerceOrderUtil.getOrderMetadataJSONObject(
				otherProjectAIHubOrder
			).put(
				"salesforceProjectId", "a1tOTHER"
			).toString());

		_whenGetProvisionedAIHubOrders(
			_createProvisionedAIHubOrder(null, "EU", 901L),
			_createProvisionedAIHubOrder(null, null, 900L),
			otherProjectAIHubOrder);

		_provisionSEOStudio();

		_verifySEOStudioRegion("EU");
	}

	@Test
	public void testProvisionSEOStudioUsesRegionOfAIHubOrder()
		throws Exception {

		_whenGetProvisionedAIHubOrders(
			_createProvisionedAIHubOrder(null, "EU", 900L));

		_provisionSEOStudio();

		_verifySEOStudioRegion("EU");
	}

	@Test
	public void testProvisionSEOStudioUsesUSWithoutRegion() throws Exception {
		_whenGetProvisionedAIHubOrders(
			_createProvisionedAIHubOrder(null, null, 900L));

		_provisionSEOStudio();

		_verifySEOStudioRegion("US");
	}

	@Test
	public void testUpdateAIHubOrderMetadataKeepsTheAIHubTierChangeDate()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata(
			"{\"aiHubTierChangeDate\": \"2026-12-09T00:00:00Z\"}");

		_commerceOrderService.updateAIHubOrderMetadata(
			"Acme AI", "EU", _ORDER_ID,
			_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
			List.of(_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
			_createAdministratorSalesforceProjectContactRole(),
			_warningMessages);

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertEquals(
			"2026-12-09T00:00:00Z",
			orderMetadataJSONObject.getString("aiHubTierChangeDate"));
	}

	@Test
	public void testUpdateAIHubOrderMetadataKeepsTheCheckoutForm()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata(
			"{\"aiHubForm\": {\"aiHubAccountName\": \"Checkout\"}}");

		Assertions.assertTrue(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", "EU", _ORDER_ID,
				_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
				_createAdministratorSalesforceProjectContactRole(),
				_warningMessages));

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertEquals(
			"{\"aiHubAccountName\":\"Checkout\",\"aiHubRegion\":\"EU\"}",
			orderMetadataJSONObject.getJSONObject(
				"aiHubForm"
			).toString());
		Assertions.assertFalse(
			orderMetadataJSONObject.has("salesforceOpportunityId"));

		Assertions.assertTrue(_warningMessages.isEmpty());
	}

	@Test
	public void testUpdateAIHubOrderMetadataKeepsTheProjectWhenProjectIsNull()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata(
			"{\"salesforceProjectId\": \"a1tTEST\"}");

		_commerceOrderService.updateAIHubOrderMetadata(
			"Acme AI", "EU", _ORDER_ID, _createAIHubSalesforceOpportunity(null),
			List.of(_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
			_createAdministratorSalesforceProjectContactRole(),
			_warningMessages);

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertEquals(
			"a1tTEST",
			orderMetadataJSONObject.getString("salesforceProjectId"));
	}

	@Test
	public void testUpdateAIHubOrderMetadataKeepsTheRegionOfTheCheckoutForm()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata(
			"{\"aiHubForm\": {\"aiHubAccountName\": \"Checkout\", " +
				"\"aiHubRegion\": \"US\"}}");

		Assertions.assertTrue(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", "EU", _ORDER_ID,
				_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
				_createAdministratorSalesforceProjectContactRole(),
				_warningMessages));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);

		Assertions.assertTrue(_warningMessages.isEmpty());
	}

	@Test
	public void testUpdateAIHubOrderMetadataSkipsOtherOrderTypes()
		throws Exception {

		Mockito.doReturn(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_OPEN, "CMP",
				_PAYMENT_STATUS_PENDING)
		).when(
			_commerceOrderService
		).fetchCommerceOrder(
			_ORDER_ID
		);

		Assertions.assertFalse(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", "EU", _ORDER_ID,
				_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
				_createAdministratorSalesforceProjectContactRole(),
				_warningMessages));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testUpdateAIHubOrderMetadataWhenAdministratorIsNull()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata("{}");

		Assertions.assertFalse(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", "EU", _ORDER_ID,
				_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
				null, _warningMessages));

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertFalse(orderMetadataJSONObject.has("aiHubForm"));
		Assertions.assertEquals(
			"006AIHUB",
			orderMetadataJSONObject.getString("salesforceOpportunityId"));
	}

	@Test
	public void testUpdateAIHubOrderMetadataWhenProjectIsNull()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata("{}");

		Assertions.assertFalse(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", "EU", _ORDER_ID,
				_createAIHubSalesforceOpportunity(null),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
				_createAdministratorSalesforceProjectContactRole(),
				_warningMessages));

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertFalse(orderMetadataJSONObject.has("aiHubForm"));
		Assertions.assertEquals(
			"006AIHUB",
			orderMetadataJSONObject.getString("salesforceOpportunityId"));
	}

	@Test
	public void testUpdateAIHubOrderMetadataWhenTierIsNull() throws Exception {
		_setUpUpdateAIHubOrderMetadata("{}");

		_setUpAIHubSku("01tVO00000TVrlkYAD", null);

		Assertions.assertTrue(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", "EU", _ORDER_ID,
				_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrlkYAD")),
				_createAdministratorSalesforceProjectContactRole(),
				_warningMessages));

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertFalse(orderMetadataJSONObject.has("tier"));
	}

	@Test
	public void testUpdateAIHubOrderMetadataWritesTheAIHubForm()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata("{}");

		Assertions.assertTrue(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", "EU", _ORDER_ID,
				_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
				_createAdministratorSalesforceProjectContactRole(),
				_warningMessages));

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		JSONObject aiHubFormJSONObject = orderMetadataJSONObject.getJSONObject(
			"aiHubForm");

		Assertions.assertEquals(
			"admin@acme.com",
			aiHubFormJSONObject.getString("administratorEmailAddress"));
		Assertions.assertEquals(
			"Jane", aiHubFormJSONObject.getString("administratorFirstName"));
		Assertions.assertEquals(
			"Doe", aiHubFormJSONObject.getString("administratorLastName"));
		Assertions.assertEquals(
			"Acme AI", aiHubFormJSONObject.getString("aiHubAccountName"));
		Assertions.assertEquals(
			"EU", aiHubFormJSONObject.getString("aiHubRegion"));
		Assertions.assertEquals(
			"PRJCT-AIHUB",
			aiHubFormJSONObject.getString("salesforceProjectId"));

		Assertions.assertEquals(
			"006AIHUB",
			orderMetadataJSONObject.getString("salesforceOpportunityId"));
		Assertions.assertEquals(
			"PRJCT-AIHUB",
			orderMetadataJSONObject.getString("salesforceProjectId"));
		Assertions.assertEquals(
			"activate", orderMetadataJSONObject.getString("tier"));

		Assertions.assertTrue(_warningMessages.isEmpty());
	}

	@Test
	public void testUpdateAIHubOrderMetadataWritesUSRegionWithoutRegion()
		throws Exception {

		_setUpUpdateAIHubOrderMetadata("{}");

		Assertions.assertTrue(
			_commerceOrderService.updateAIHubOrderMetadata(
				"Acme AI", null, _ORDER_ID,
				_createAIHubSalesforceOpportunity("PRJCT-AIHUB"),
				List.of(
					_createSalesforceOpportunityLineItem("01tVO00000TVrljYAD")),
				_createAdministratorSalesforceProjectContactRole(),
				_warningMessages));

		JSONObject orderMetadataJSONObject =
			_captureAIHubOrderMetadataJSONObject();

		Assertions.assertEquals(
			"US",
			orderMetadataJSONObject.getJSONObject(
				"aiHubForm"
			).getString(
				"aiHubRegion"
			));

		Assertions.assertEquals(
			List.of(
				"Opportunity 006AIHUB has no valid AI Hub region, so AI Hub " +
					"uses the US region"),
			_warningMessages);
	}

	@Test
	public void testUpsertOrderKeepsTheOrderTypeOfAnOverageOrder()
		throws Exception {

		Order order = _upsertOrder(
			_createOverageOrder(
				"{}", CommerceOrderConstants.ORDER_STATUS_PROCESSING));

		Assertions.assertNull(order.getOrderTypeExternalReferenceCode());
	}

	@Test
	public void testUpsertOrderSetsTheOrderTypeOfAnExistingOrder()
		throws Exception {

		Order order = _upsertOrder(
			_createOrder(
				CommerceOrderConstants.ORDER_STATUS_PROCESSING, "SALESFORCE",
				_PAYMENT_STATUS_PENDING));

		Assertions.assertEquals(
			"LDP", order.getOrderTypeExternalReferenceCode());
	}

	@Test
	public void testUpsertOrderSetsTheSalesforceOpportunity() throws Exception {
		_setUpCommerceChannelService();

		Account account = new Account();

		account.setExternalReferenceCode("SF-ACCOUNT-1");
		account.setId(_ACCOUNT_ID);

		OrderResource orderResource = _mockOrderResource(
			() -> _commerceOrderService.upsertOrder(
				account, "USD", "a0P-1", "a1tTEST",
				new SalesforceOpportunity(
					new JSONObject(
					).put(
						"Id", "006-PURCHASING"
					)),
				List.of(), null));

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		Map<String, Object> customFields =
			(Map<String, Object>)order.getCustomFields();

		Assertions.assertEquals(
			"006-PURCHASING", customFields.get("salesforceOpportunityId"));
		Assertions.assertEquals(
			"a1tTEST", customFields.get("salesforceProjectId"));
	}

	@Test
	public void testUpsertOrderSetsTheSalesforceOrderType() throws Exception {
		_setUpCommerceChannelService();

		Account account = new Account();

		account.setExternalReferenceCode("SF-ACCOUNT-1");
		account.setId(_ACCOUNT_ID);

		SalesforceOpportunity salesforceOpportunity = new SalesforceOpportunity(
			new JSONObject(
			).put(
				"Id", "006-PURCHASING"
			));

		OrderResource orderResource = _mockOrderResource(
			() -> _commerceOrderService.upsertOrder(
				account, "USD", "a0P-1", "a1tTEST", salesforceOpportunity,
				List.of(), null));

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		Assertions.assertEquals(
			"SALESFORCE", order.getOrderTypeExternalReferenceCode());

		orderResource = _mockOrderResource(
			() -> {
				Mockito.doReturn(
					_createOrder(
						CommerceOrderConstants.ORDER_STATUS_COMPLETED, "ADDONS",
						CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED)
				).when(
					_commerceOrderService
				).fetchOrderByExternalReferenceCode(
					"a0P-1"
				);

				_commerceOrderService.upsertOrder(
					account, "USD", "a0P-1", "a1tTEST", salesforceOpportunity,
					List.of(), null);
			});

		Mockito.verify(
			orderResource
		).patchOrder(
			ArgumentMatchers.eq(_ORDER_ID), orderArgumentCaptor.capture()
		);

		order = orderArgumentCaptor.getValue();

		Assertions.assertNull(order.getOrderTypeExternalReferenceCode());
	}

	@Test
	public void testUpsertProjectEntitlementOrderSetsTheProjectName()
		throws Exception {

		_whenFetchProject(_ACCOUNT_ID);

		Order sourceOrder = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED, "OTHER",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		sourceOrder.setCustomFields(
			() -> Map.of("projectName", "Purchasing Project", "renewal", "1"));

		OrderResource orderResource = _upsertProjectEntitlementOrder(
			sourceOrder);

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		Map<String, Object> customFields =
			(Map<String, Object>)order.getCustomFields();

		Assertions.assertEquals(
			"Test Project", customFields.get("projectName"));
		Assertions.assertEquals("1", customFields.get("renewal"));
		Assertions.assertEquals(
			"a1tTEST", customFields.get("salesforceProjectId"));
	}

	@Test
	public void testUpsertProjectEntitlementOrderSetsThePurchasingOpportunity()
		throws Exception {

		_whenFetchProject(_ACCOUNT_ID);

		Order sourceOrder = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED, "OTHER",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		sourceOrder.setExternalReferenceCode("006-PURCHASING");

		OrderResource orderResource = _upsertProjectEntitlementOrder(
			sourceOrder);

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		Map<String, Object> customFields =
			(Map<String, Object>)order.getCustomFields();

		Assertions.assertEquals(
			"006-PURCHASING", customFields.get("salesforceOpportunityId"));
	}

	@Test
	public void testUpsertProjectEntitlementOrderSetsTheSalesforceOrderType()
		throws Exception {

		_whenFetchProject(_ACCOUNT_ID);

		Order sourceOrder = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED, "CMP",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		OrderResource orderResource = _upsertProjectEntitlementOrder(
			sourceOrder);

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		Assertions.assertEquals(
			"SALESFORCE", order.getOrderTypeExternalReferenceCode());

		orderResource = _mockOrderResource(
			() -> {
				Mockito.doReturn(
					_createOrder(
						CommerceOrderConstants.ORDER_STATUS_COMPLETED, "ADDONS",
						CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED)
				).when(
					_commerceOrderService
				).fetchOrderByExternalReferenceCode(
					"a0P-1"
				);

				_commerceOrderService.upsertProjectEntitlementOrder(
					"a0P-1", "a1tTEST", sourceOrder);
			});

		Mockito.verify(
			orderResource
		).patchOrder(
			ArgumentMatchers.eq(_ORDER_ID), orderArgumentCaptor.capture()
		);

		order = orderArgumentCaptor.getValue();

		Assertions.assertNull(order.getOrderTypeExternalReferenceCode());
	}

	private void _addOrderedUsageReport(int orderStatus, String overageTotals)
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setCustomFields(Map.of("overageTotals", overageTotals));
		existingOrder.setId(_ORDER_ID);
		existingOrder.setOrderStatus(orderStatus);

		Mockito.doReturn(
			existingOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			List.of(_createOrderItem("C_USAGE_REPORT_ORDERED", 1L, "SKU-1"))
		).when(
			_commerceOrderItemService
		).getCommerceOrderItems(
			_ORDER_ID
		);

		_mockOrderResource(
			() -> Assertions.assertSame(
				existingOrder,
				_commerceOrderService.addOverageOrder(
					new Account(), null, null,
					_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE, _OVERAGE_ORDER_NAME,
					_OVERAGE_TOTALS, new Project(new JSONObject()),
					List.of(
						_createUsageReport(
							"C_USAGE_REPORT_ORDERED", "SKU-1")))));
	}

	private OrderResource _calculateTax(Order order) throws Exception {
		OrderResource orderResource = Mockito.mock(OrderResource.class);

		Mockito.when(
			orderResource.getOrder(_ORDER_ID)
		).thenReturn(
			order
		);

		OrderResource.Builder builder = Mockito.mock(
			OrderResource.Builder.class, Mockito.RETURNS_SELF);

		Mockito.when(
			builder.build()
		).thenReturn(
			orderResource
		);

		Mockito.doReturn(
			"Bearer token"
		).when(
			_commerceOrderService
		).getAuthorization();

		Mockito.doReturn(
			"localhost:8080"
		).when(
			_commerceOrderService
		).getDXPEndpointAddress();

		try (MockedStatic<OrderResource> orderResourceMockedStatic =
				Mockito.mockStatic(OrderResource.class)) {

			orderResourceMockedStatic.when(
				OrderResource::builder
			).thenReturn(
				builder
			);

			_commerceOrderService.calculateTax(_ORDER_ID);
		}

		return orderResource;
	}

	private JSONObject _captureAIHubOrderMetadataJSONObject() throws Exception {
		ArgumentCaptor<Map<String, ?>> customFieldsArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), customFieldsArgumentCaptor.capture()
		);

		Map<String, ?> customFields = customFieldsArgumentCaptor.getValue();

		return new JSONObject((String)customFields.get("order-metadata"));
	}

	private Environment _createAIHubEnvironment(
		long accountEntryId, String externalEnvironmentId,
		String externalReferenceCode) {

		return new Environment(
			new JSONObject(
			).put(
				"externalEnvironmentId", externalEnvironmentId
			).put(
				"externalReferenceCode", externalReferenceCode
			).put(
				"id", 1L
			).put(
				"r_accountEntryToEnvironment_accountEntryId", accountEntryId
			));
	}

	private Order _createAIHubOrder(String orderMetadata, int orderStatus) {
		Order order = _createOrder(
			orderStatus, "AI_HUB", _PAYMENT_STATUS_PENDING);

		_setAIHubOrderFields(order, orderMetadata);

		return order;
	}

	private SalesforceOpportunity _createAIHubSalesforceOpportunity(
		String projectId) {

		return new SalesforceOpportunity(
			new JSONObject(
			).put(
				"Id", "006AIHUB"
			).put(
				"Project__c", projectId
			));
	}

	private Order _createAIHubTokenOrder() {
		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_PENDING, "AI_HUB_TOKEN",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_COMPLETED);

		_setAIHubOrderFields(
			order,
			"{\"salesforceContractId\": \"800TEST\", " +
				"\"salesforceProjectId\": \"a1tTEST\"}");

		OrderItem orderItem = new OrderItem();

		orderItem.setSkuExternalReferenceCode(
			_SKU_EXTERNAL_REFERENCE_CODE_AI_TOKEN_BLOCK);

		order.setOrderItems(new OrderItem[] {orderItem});

		return order;
	}

	private SalesforceProjectContactRole
		_createAdministratorSalesforceProjectContactRole() {

		return new SalesforceProjectContactRole(
			new JSONObject(
			).put(
				"Contact__r.Email", "admin@acme.com"
			).put(
				"Contact__r.FirstName", "Jane"
			).put(
				"Contact__r.LastName", "Doe"
			).put(
				"Contact_Role__c", "AI Hub Administrator"
			));
	}

	private Contract _createContract(String opportunityId) {
		return new Contract(
			new JSONObject(
			).put(
				"externalReferenceCode", "C_CONTRACT_001"
			).put(
				"id", 11
			).put(
				"opportunityId", opportunityId
			));
	}

	private Order _createCurrencyOrder(String currencyCode) {
		Order order = new Order();

		order.setCurrencyCode(currencyCode);

		return order;
	}

	private Order _createOrder(
		int orderStatus, String orderTypeExternalReferenceCode,
		int paymentStatus) {

		Order order = new Order();

		order.setAccountId(_ACCOUNT_ID);
		order.setId(_ORDER_ID);
		order.setOrderStatus(orderStatus);
		order.setOrderTypeExternalReferenceCode(orderTypeExternalReferenceCode);
		order.setPaymentStatus(paymentStatus);

		return order;
	}

	private OrderItem _createOrderItem(
		String externalReferenceCode, Long id,
		String skuExternalReferenceCode) {

		OrderItem orderItem = new OrderItem();

		orderItem.setExternalReferenceCode(externalReferenceCode);
		orderItem.setId(id);
		orderItem.setSkuExternalReferenceCode(skuExternalReferenceCode);

		return orderItem;
	}

	private Page<Order> _createOrdersPage(long totalCount, Long... orderIds) {
		Page<Order> page = new Page<>();

		List<Order> orders = new ArrayList<>();

		for (Long orderId : orderIds) {
			Order order = new Order();

			order.setId(orderId);

			orders.add(order);
		}

		page.setItems(orders);
		page.setPageSize(orderIds.length);
		page.setTotalCount(totalCount);

		return page;
	}

	private Order _createOverageOrder(String orderMetadata, int orderStatus) {
		Order order = _createOrder(
			orderStatus, "SALESFORCE", _PAYMENT_STATUS_PENDING);

		_setAIHubOrderFields(order, orderMetadata);

		Map<String, String> customFields =
			(Map<String, String>)order.getCustomFields();

		customFields.put("marketplaceOrderType", "overage");

		return order;
	}

	private Product _createProduct(String solutionType) {
		Product product = new Product();

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(() -> "solution-type");
		productSpecification.setValue(
			() -> HashMapBuilder.put(
				"en_US", solutionType
			).build());

		product.setProductSpecifications(
			() -> new ProductSpecification[] {productSpecification});

		return product;
	}

	private Order _createProvisionableAIHubOrder() {
		return _createProvisionableAIHubOrder(null);
	}

	private Order _createProvisionableAIHubOrder(String aiHubRegion) {
		JSONObject orderMetadataJSONObject = new JSONObject(
		).put(
			"aiHubForm",
			new JSONObject(
			).put(
				"administratorEmailAddress", "admin@liferay.com"
			).put(
				"aiHubAccountName", "Test"
			).put(
				"aiHubRegion", aiHubRegion
			)
		).put(
			"salesforceContractId", "800TEST"
		).put(
			"salesforceProjectId", "a1tTEST"
		);

		Order order = _createAIHubOrder(
			orderMetadataJSONObject.toString(),
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		com.liferay.headless.commerce.admin.order.client.dto.v1_0.Account
			account =
				new com.liferay.headless.commerce.admin.order.client.dto.v1_0.
					Account();

		account.setExternalReferenceCode("ACCNT-TEST");

		order.setAccount(account);

		return order;
	}

	private Order _createProvisionedAIHubOrder(
		String aiHubFormAIHubRegion, String aiHubRegion, long orderId) {

		Order order = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm",
				new JSONObject(
				).put(
					"administratorEmailAddress", "admin@liferay.com"
				).put(
					"aiHubAccountName", "Test"
				).put(
					"aiHubRegion", aiHubFormAIHubRegion
				)
			).put(
				"aiHubRegion", aiHubRegion
			).put(
				"salesforceProjectId", "a1tTEST"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		order.setId(orderId);

		return order;
	}

	private Order _createSEOStudioOrder(String orderMetadata, int orderStatus) {
		Order order = _createOrder(
			orderStatus, "SEO_STUDIO",
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED);

		_setAIHubOrderFields(order, orderMetadata);

		return order;
	}

	private SalesforceOpportunityLineItem _createSalesforceOpportunityLineItem(
		String product2Id) {

		return new SalesforceOpportunityLineItem(
			new JSONObject(
			).put(
				"Product2Id", product2Id
			));
	}

	private Order _createSubscriptionUpgradeOrder(
		JSONObject orderMetadataJSONObject) {

		return _createAIHubOrder(
			orderMetadataJSONObject.put(
				"salesforceProjectId", "a1tTEST"
			).put(
				"subscriptionUpgradeKey", "ai-hub-studio"
			).put(
				"tier", "studio"
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);
	}

	private Order _createTaxableOrder(
		String countryISOCode, OrderItem... orderItems) {

		com.liferay.headless.commerce.admin.order.client.dto.v1_0.Account
			account =
				new com.liferay.headless.commerce.admin.order.client.dto.v1_0.
					Account();

		account.setType(2);

		BillingAddress billingAddress = new BillingAddress();

		billingAddress.setCountryISOCode(countryISOCode);

		Order order = new Order();

		order.setAccount(account);
		order.setBillingAddress(billingAddress);
		order.setCustomFields(
			HashMapBuilder.put(
				"order-metadata", "{}"
			).put(
				"other", "value"
			).build());
		order.setId(_ORDER_ID);
		order.setOrderItems(orderItems);
		order.setOrderStatus(CommerceOrderConstants.ORDER_STATUS_OPEN);
		order.setSubtotalAmount(100D);

		return order;
	}

	private UsageReport _createUsageReport(
		String externalReferenceCode, String skuExternalReferenceCode) {

		return new UsageReport(
			new JSONObject(
			).put(
				"dateFrom", "2026-02-01T00:00:00Z"
			).put(
				"dateTo", "2026-02-28T23:59:59Z"
			).put(
				"externalReferenceCode", externalReferenceCode
			).put(
				"id", 7
			).put(
				"overageSkuQuantity", 1
			).put(
				"skuExternalReferenceCode", skuExternalReferenceCode
			));
	}

	private List<Order> _getLatestOrders(
			int maxCount, Page<Order> firstPage, Page<Order> secondPage)
		throws Exception {

		OrderResource orderResource = Mockito.mock(OrderResource.class);

		Mockito.when(
			orderResource.getOrdersPage(
				ArgumentMatchers.isNull(), ArgumentMatchers.eq("status eq 0"),
				ArgumentMatchers.any(Pagination.class),
				ArgumentMatchers.eq("createDate:desc"))
		).thenReturn(
			firstPage, secondPage
		);

		OrderResource.Builder builder = Mockito.mock(
			OrderResource.Builder.class, Mockito.RETURNS_SELF);

		Mockito.when(
			builder.build()
		).thenReturn(
			orderResource
		);

		Mockito.doReturn(
			"Bearer token"
		).when(
			_commerceOrderService
		).getAuthorization();

		Mockito.doReturn(
			"localhost:8080"
		).when(
			_commerceOrderService
		).getDXPEndpointAddress();

		try (MockedStatic<OrderResource> orderResourceMockedStatic =
				Mockito.mockStatic(OrderResource.class)) {

			orderResourceMockedStatic.when(
				OrderResource::builder
			).thenReturn(
				builder
			);

			return _commerceOrderService.getLatestOrders(
				"status eq 0", maxCount);
		}
	}

	private OrderResource _mockOrderResource(
			UnsafeRunnable<Exception> unsafeRunnable)
		throws Exception {

		OrderResource orderResource = Mockito.mock(OrderResource.class);

		OrderResource.Builder builder = Mockito.mock(
			OrderResource.Builder.class, Mockito.RETURNS_SELF);

		_orderResourceBuilder = builder;

		Mockito.when(
			builder.build()
		).thenReturn(
			orderResource
		);

		Mockito.doReturn(
			"Bearer token"
		).when(
			_commerceOrderService
		).getAuthorization();

		Mockito.doReturn(
			"localhost:8080"
		).when(
			_commerceOrderService
		).getDXPEndpointAddress();

		Mockito.doReturn(
			null
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			"a0P-1"
		);

		try (MockedStatic<OrderResource> orderResourceMockedStatic =
				Mockito.mockStatic(OrderResource.class)) {

			orderResourceMockedStatic.when(
				OrderResource::builder
			).thenReturn(
				builder
			);

			unsafeRunnable.run();
		}

		return orderResource;
	}

	private void _provisionSEOStudio() throws Exception {
		_whenFetchProject(_ACCOUNT_ID);
		_whenProvisionAIHub();

		_commerceOrderService.provisionSEOStudio(
			_createSEOStudioOrder(
				"{\"salesforceProjectId\": \"a1tTEST\"}",
				CommerceOrderConstants.ORDER_STATUS_PENDING));
	}

	private void _setAIHubOrderFields(Order order, String orderMetadata) {
		order.setAccountExternalReferenceCode("ACCNT-TEST");

		BillingAddress billingAddress = new BillingAddress();

		billingAddress.setCountryISOCode("US");

		order.setBillingAddress(billingAddress);

		order.setCreatorEmailAddress("test@liferay.com");

		Map<String, String> customFields = HashMapBuilder.put(
			"order-metadata", orderMetadata
		).build();

		order.setCustomFields(() -> customFields);
	}

	private void _setUpAIHubSku(String skuExternalReferenceCode, String tier)
		throws Exception {

		Mockito.when(
			_commerceSkuService.fetchProductId(skuExternalReferenceCode)
		).thenReturn(
			8L
		);

		Mockito.when(
			_commerceProductService.fetchProduct(8L)
		).thenReturn(
			_createProduct("ai-hub")
		);

		Mockito.when(
			_commerceSkuService.fetchAIHubTier(skuExternalReferenceCode)
		).thenReturn(
			tier
		);
	}

	private void _setUpCommerceChannelService() throws Exception {
		Channel channel = new Channel();

		channel.setId(1L);

		CommerceChannelService commerceChannelService = Mockito.mock(
			CommerceChannelService.class);

		Mockito.when(
			commerceChannelService.fetchChannel(ArgumentMatchers.any())
		).thenReturn(
			channel
		);

		ReflectionTestUtils.setField(
			_commerceOrderService, "_commerceChannelService",
			commerceChannelService);
	}

	private void _setUpCommerceOrderUsageReports(String... reviewStatuses)
		throws Exception {

		List<UsageReport> usageReports = new ArrayList<>();

		for (int i = 0; i < reviewStatuses.length; i++) {
			usageReports.add(
				new UsageReport(
					new JSONObject(
					).put(
						"id", i + 1
					).put(
						"reviewStatus", reviewStatuses[i]
					)));
		}

		Mockito.when(
			_usageReportService.getCommerceOrderUsageReports(_ORDER_ID)
		).thenReturn(
			usageReports
		);
	}

	private void _setUpUpdateAIHubOrderMetadata(String orderMetadata)
		throws Exception {

		Order order = _createOrder(
			CommerceOrderConstants.ORDER_STATUS_OPEN, "AI_HUB",
			_PAYMENT_STATUS_PENDING);

		_setAIHubOrderFields(order, orderMetadata);

		Mockito.doReturn(
			order
		).when(
			_commerceOrderService
		).fetchCommerceOrder(
			_ORDER_ID
		);

		_setUpAIHubSku("01tVO00000TVrljYAD", "activate");
	}

	private void _testAddOverageOrderCurrencyCode(
			Contract contract, String expectedCurrencyCode,
			Order opportunityOrder)
		throws Exception {

		Mockito.doReturn(
			null
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			opportunityOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OPPORTUNITY_ID
		);

		Account account = new Account();

		account.setExternalReferenceCode(_ACCOUNT_EXTERNAL_REFERENCE_CODE);
		account.setId(_ACCOUNT_ID);

		OrderResource orderResource = _mockOrderResource(
			() -> _commerceOrderService.addOverageOrder(
				account, contract,
				_commerceOrderService.fetchContractCurrencyCode(contract),
				_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE, _OVERAGE_ORDER_NAME,
				_OVERAGE_TOTALS,
				new Project(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRJCT-001"
					)),
				List.of(
					new UsageReport(
						new JSONObject(
						).put(
							"dateFrom", "2026-02-01T00:00:00Z"
						).put(
							"dateTo", "2026-02-28T23:59:59Z"
						).put(
							"id", 7
						).put(
							"overageSkuQuantity", 1
						)))));

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).postOrder(
			orderArgumentCaptor.capture()
		);

		Order order = orderArgumentCaptor.getValue();

		Assertions.assertEquals(expectedCurrencyCode, order.getCurrencyCode());
	}

	private void _testAddOverageOrderRepeatedSku(
			boolean expectedAdded, String startDate)
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setCustomFields(Map.of("overageTotals", _OVERAGE_TOTALS));
		existingOrder.setId(_ORDER_ID);
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		Mockito.doReturn(
			existingOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		OrderItem orderItem = _createOrderItem(
			"C_USAGE_REPORT_ORDERED", 1L, "SKU-1");

		orderItem.setCustomFields(
			CommerceOrderItemUtil.toCustomFields(
				Map.of("startDate", startDate)));

		Mockito.doReturn(
			List.of(orderItem)
		).when(
			_commerceOrderItemService
		).getCommerceOrderItems(
			_ORDER_ID
		);

		Mockito.clearInvocations(_commerceOrderItemService);

		Order order = _commerceOrderService.addOverageOrder(
			new Account(), null, null, _OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE,
			_OVERAGE_ORDER_NAME, _OVERAGE_TOTALS, new Project(new JSONObject()),
			List.of(_createUsageReport("C_USAGE_REPORT_UNORDERED", "SKU-1")));

		if (expectedAdded) {
			Assertions.assertSame(existingOrder, order);
		}
		else {
			Assertions.assertNull(order);
		}

		Mockito.verify(
			_commerceOrderItemService, Mockito.times(expectedAdded ? 1 : 0)
		).addOrderItem(
			ArgumentMatchers.eq(_ORDER_ID), ArgumentMatchers.any()
		);
	}

	private void _testAddOverageOrderToPendingOrder(
			String contractCurrencyCode, String currencyCode, int expectedCount)
		throws Exception {

		Mockito.clearInvocations(_commerceOrderItemService);

		Order existingOrder = _createCurrencyOrder(currencyCode);

		existingOrder.setCustomFields(Map.of("overageTotals", _OVERAGE_TOTALS));
		existingOrder.setId(_ORDER_ID);
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		Mockito.doReturn(
			existingOrder
		).when(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE
		);

		Mockito.doReturn(
			List.of(_createOrderItem("C_USAGE_REPORT_ORDERED", 1L, "SKU-1"))
		).when(
			_commerceOrderItemService
		).getCommerceOrderItems(
			_ORDER_ID
		);

		_mockOrderResource(
			() -> Assertions.assertSame(
				(expectedCount == 0) ? null : existingOrder,
				_commerceOrderService.addOverageOrder(
					new Account(), null, contractCurrencyCode,
					_OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE, _OVERAGE_ORDER_NAME,
					_OVERAGE_TOTALS, new Project(new JSONObject()),
					List.of(
						_createUsageReport(
							"C_USAGE_REPORT_UNORDERED", "SKU-2")))));

		Mockito.verify(
			_commerceOrderItemService, Mockito.times(expectedCount)
		).addOrderItem(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);
	}

	private Order _upsertOrder(Order existingOrder) throws Exception {
		_setUpCommerceChannelService();

		Mockito.when(
			_commerceSkuService.fetchProductId("PRDCT-LDP")
		).thenReturn(
			5L
		);

		Mockito.when(
			_commerceProductService.fetchProduct(5L)
		).thenReturn(
			_createProduct("liferay-data-platform")
		);

		Account account = new Account();

		account.setExternalReferenceCode("SF-ACCOUNT-1");
		account.setId(_ACCOUNT_ID);

		OrderResource orderResource = _mockOrderResource(
			() -> {
				Mockito.doReturn(
					existingOrder
				).when(
					_commerceOrderService
				).fetchOrderByExternalReferenceCode(
					"a0P-1"
				);

				_commerceOrderService.upsertOrder(
					account, "USD", "a0P-1", "a1tTEST",
					new SalesforceOpportunity(
						new JSONObject(
						).put(
							"Id", "006-OVERAGE"
						)),
					List.of(_createSalesforceOpportunityLineItem("PRDCT-LDP")),
					null);
			});

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);

		Mockito.verify(
			orderResource
		).patchOrder(
			ArgumentMatchers.eq(_ORDER_ID), orderArgumentCaptor.capture()
		);

		return orderArgumentCaptor.getValue();
	}

	private OrderResource _upsertProjectEntitlementOrder(Order sourceOrder)
		throws Exception {

		return _mockOrderResource(
			() -> _commerceOrderService.upsertProjectEntitlementOrder(
				"a0P-1", "a1tTEST", sourceOrder));
	}

	private void _verifyCancelledSEOStudioOrder(String seoStudioError)
		throws Exception {

		ArgumentCaptor<Map<String, String>> customFieldsArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).updateOrder(
			customFieldsArgumentCaptor.capture(),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(CommerceOrderConstants.ORDER_STATUS_CANCELLED)
		);

		Map<String, String> customFields =
			customFieldsArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			seoStudioError,
			orderMetadataJSONObject.getString("seoStudioError"));
		Assertions.assertEquals(
			"a1tTEST",
			orderMetadataJSONObject.getString("salesforceProjectId"));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	private void _verifyCompletedProvisionedSEOStudioOrder() throws Exception {
		Mockito.verify(
			_aiHubService, Mockito.never()
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_ORDER_ID, CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	private void _verifyNeverCompleted() throws Exception {
		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyInt()
		);
	}

	private void _verifyNeverPostedOpportunity() throws Exception {
		Mockito.verify(
			_salesforceService, Mockito.never()
		).postSalesforceOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(Order.class), ArgumentMatchers.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	private void _verifyPatchOverageTotals(int times) throws Exception {
		Mockito.verify(
			_commerceOrderService, Mockito.times(times)
		).patchOrderCustomFields(
			_ORDER_ID, Map.of("overageTotals", _OVERAGE_TOTALS)
		);
	}

	private void _verifyPatchedProjectName(String projectName)
		throws Exception {

		ArgumentCaptor<Map<String, String>> mapArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).patchOrderCustomFields(
			ArgumentMatchers.eq(_ORDER_ID), mapArgumentCaptor.capture()
		);

		Map<String, String> customFields = mapArgumentCaptor.getValue();

		Assertions.assertEquals(projectName, customFields.get("projectName"));
	}

	private void _verifyPendingSEOStudioOrder() throws Exception {
		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyInt()
		);
	}

	private void _verifyProvisionedSEOStudioOrder(
			String administratorEmailAddress, String aiHubAccountName)
		throws Exception {

		Mockito.verify(
			_aiHubService, Mockito.never()
		).provision(
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);

		ArgumentCaptor<JSONObject> provisionArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.eq("US"), ArgumentMatchers.eq("a1tTEST"),
			provisionArgumentCaptor.capture()
		);

		JSONObject provisionJSONObject = provisionArgumentCaptor.getValue();

		Assertions.assertEquals(
			"a1tTEST",
			provisionJSONObject.getString("accountEntryExternalReferenceCode"));
		Assertions.assertEquals(
			aiHubAccountName,
			provisionJSONObject.getString("accountEntryName"));
		Assertions.assertEquals(
			"[\"seoStudio\"]",
			provisionJSONObject.getJSONArray(
				"addOns"
			).toString());
		Assertions.assertEquals(
			"activate", provisionJSONObject.getString("tier"));

		JSONArray userAccountsJSONArray = provisionJSONObject.getJSONArray(
			"userAccounts");

		Assertions.assertEquals(1, userAccountsJSONArray.length());
		Assertions.assertEquals(
			administratorEmailAddress,
			userAccountsJSONArray.getJSONObject(
				0
			).getString(
				"emailAddress"
			));

		ArgumentCaptor<Map<String, String>> customFieldsArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			customFieldsArgumentCaptor.capture(),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED)
		);

		Map<String, String> customFields =
			customFieldsArgumentCaptor.getValue();

		Assertions.assertEquals(
			"Test Project", customFields.get("projectName"));

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			4321L,
			orderMetadataJSONObject.getJSONObject(
				"seoStudio"
			).getLong(
				"accountEntryId"
			));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateOrder(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.eq(CommerceOrderConstants.ORDER_STATUS_CANCELLED)
		);
	}

	private void _verifySEOStudioRegion(String aiHubRegion) throws Exception {
		Mockito.verify(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.eq(aiHubRegion), ArgumentMatchers.eq("a1tTEST"),
			ArgumentMatchers.any()
		);

		ArgumentCaptor<Map<String, String>> customFieldsArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			customFieldsArgumentCaptor.capture(),
			ArgumentMatchers.eq(_ORDER_ID),
			ArgumentMatchers.eq(
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED)
		);

		Map<String, String> customFields =
			customFieldsArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			customFields.get("order-metadata"));

		Assertions.assertEquals(
			aiHubRegion, orderMetadataJSONObject.getString("aiHubRegion"));
	}

	private void _verifyTaxedOrderItem(
			String finalPrice, long orderItemId, String finalPriceWithTaxAmount)
		throws Exception {

		ArgumentCaptor<OrderItem> argumentCaptor = ArgumentCaptor.forClass(
			OrderItem.class);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItem(
			ArgumentMatchers.eq(orderItemId), argumentCaptor.capture()
		);

		OrderItem orderItem = argumentCaptor.getValue();

		Assertions.assertEquals(
			0,
			new BigDecimal(
				finalPrice
			).compareTo(
				orderItem.getFinalPrice()
			));
		Assertions.assertEquals(
			0,
			new BigDecimal(
				finalPriceWithTaxAmount
			).compareTo(
				orderItem.getFinalPriceWithTaxAmount()
			));
		Assertions.assertTrue(orderItem.getPriceManuallyAdjusted());
	}

	private void _whenFetchAIHubEnvironment(String externalEnvironmentId)
		throws Exception {

		Mockito.doReturn(
			_createAIHubEnvironment(
				_ACCOUNT_ID, externalEnvironmentId, "AI-HUB-a1tTEST")
		).when(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			"AI-HUB-a1tTEST"
		);
	}

	private void _whenFetchAIHubEnvironmentOfRegion(String region)
		throws Exception {

		Mockito.doReturn(
			new Environment(
				new JSONObject(
				).put(
					"externalEnvironmentId", "4321"
				).put(
					"externalReferenceCode", "AI-HUB-a1tTEST"
				).put(
					"id", 1L
				).put(
					"r_accountEntryToEnvironment_accountEntryId", _ACCOUNT_ID
				).putOpt(
					"region", region
				))
		).when(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			"AI-HUB-a1tTEST"
		);
	}

	private void _whenFetchCommerceOrder(Order order) throws Exception {
		Mockito.doReturn(
			order
		).when(
			_commerceOrderService
		).fetchCommerceOrder(
			_ORDER_ID
		);
	}

	private void _whenFetchContract(String projectExternalReferenceCode)
		throws Exception {

		Mockito.doReturn(
			new Contract(
				new JSONObject(
				).put(
					"r_projectToContract_c_projectERC",
					projectExternalReferenceCode
				))
		).when(
			_contractService
		).fetchContractByExternalReferenceCode(
			"800TEST"
		);
	}

	private void _whenFetchProject(long accountId) throws Exception {
		Mockito.doReturn(
			new Project(
				new JSONObject(
				).put(
					"name", "Test Project"
				).put(
					"r_accountEntryToProject_accountEntryId", accountId
				))
		).when(
			_projectService
		).fetchProject(
			"a1tTEST"
		);
	}

	private void _whenGetAIHubOrders() throws Exception {
		_whenGetAIHubOrders("activate");
	}

	private void _whenGetAIHubOrders(String tier) throws Exception {
		Order aiHubOrder = _createAIHubOrder(
			new JSONObject(
			).put(
				"aiHubAccountEntryId", 4321L
			).put(
				"aiHubForm",
				new JSONObject(
				).put(
					"administratorEmailAddress", "admin@liferay.com"
				).put(
					"aiHubAccountName", "Test"
				)
			).put(
				"salesforceProjectId", "a1tTEST"
			).put(
				"tier", tier
			).toString(),
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		aiHubOrder.setId(900L);

		Mockito.doReturn(
			List.of(aiHubOrder)
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.contains("'AI_HUB'")
		);
	}

	private void _whenGetProvisionedAIHubOrders(Order... aiHubOrders)
		throws Exception {

		Mockito.doReturn(
			List.of(aiHubOrders)
		).when(
			_commerceOrderService
		).getOrders(
			ArgumentMatchers.contains("'AI_HUB'")
		);
	}

	private void _whenPostSalesforceOpportunity(
			JSONArray lineItemsJSONArray, String opportunityId)
		throws Exception {

		JSONObject salesforceOpportunityJSONObject = null;

		if (opportunityId != null) {
			JSONObject dataJSONObject = new JSONObject(
			).put(
				"opportunityId", opportunityId
			);

			if (lineItemsJSONArray != null) {
				dataJSONObject.put("opportunityLineItems", lineItemsJSONArray);
			}

			salesforceOpportunityJSONObject = new JSONObject(
			).put(
				"data", dataJSONObject
			);
		}

		Mockito.doReturn(
			salesforceOpportunityJSONObject
		).when(
			_salesforceService
		).postSalesforceOpportunity(
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(Order.class), ArgumentMatchers.any()
		);
	}

	private void _whenPostSalesforceOpportunity(String opportunityId)
		throws Exception {

		_whenPostSalesforceOpportunity(null, opportunityId);
	}

	private void _whenProvisionAIHub() {
		Mockito.doReturn(
			new JSONObject(
			).put(
				"accountEntryId", 4321L
			)
		).when(
			_aiHubService
		).patchProvisioning(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any()
		);
	}

	private static final String _ACCOUNT_EXTERNAL_REFERENCE_CODE = "ACCNT-001";

	private static final long _ACCOUNT_ID = 123;

	private static final String _AI_HUB_EU_URL = "https://eu.aihub.example.com";

	private static final String _AI_HUB_URL = "https://aihub.example.com";

	private static final String _OPPORTUNITY_ID = "006-OPPORTUNITY";

	private static final long _ORDER_ID = 1000L;

	private static final String _OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE =
		"OVERAGE_PRJCT_001_44_2026_08";

	private static final String _OVERAGE_ORDER_NAME =
		"Usage Overage 2026-08 PRJCT-001";

	private static final String _OVERAGE_TOTALS =
		"experience-database: 15.9 GiB";

	private static final int _PAYMENT_STATUS_PENDING = 1;

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_AI_TOKEN_BLOCK =
		"01tVO00000TVrllYAD";

	private AccountService _accountService;
	private AIHubService _aiHubService;
	private CommerceAccountCurrencyService _commerceAccountCurrencyService;
	private CommerceCurrencyService _commerceCurrencyService;
	private CommerceOrderItemService _commerceOrderItemService;
	private CommerceOrderService _commerceOrderService;
	private CommerceProductService _commerceProductService;
	private CommerceSkuService _commerceSkuService;
	private ContractService _contractService;
	private CountryService _countryService;
	private EntitlementDefinitionService _entitlementDefinitionService;
	private EnvironmentService _environmentService;
	private NotificationQueueEntryService _notificationQueueEntryService;
	private NotificationTemplateService _notificationTemplateService;
	private OrderResource.Builder _orderResourceBuilder;
	private PostalAddressService _postalAddressService;
	private ProjectService _projectService;
	private ProvisioningIssueService _provisioningIssueService;
	private SalesforceService _salesforceService;
	private SubscriptionUpgradeOrderService _subscriptionUpgradeOrderService;
	private UsageReportService _usageReportService;
	private UserAccountService _userAccountService;
	private final List<String> _warningMessages = new ArrayList<>();

}