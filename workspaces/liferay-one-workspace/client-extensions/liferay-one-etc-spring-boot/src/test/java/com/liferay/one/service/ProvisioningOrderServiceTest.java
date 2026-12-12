/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.model.Entitlement;
import com.liferay.one.salesforce.model.SalesforceModelTestUtil;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;

import java.math.BigDecimal;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Felipe Franca
 */
@DisplayName("[SVC-PROVISIONINGORDERSERVICE] ProvisioningOrderService")
public class ProvisioningOrderServiceTest {

	@BeforeEach
	public void setUp() {
		_provisioningOrderService = new ProvisioningOrderService();

		_commerceOrderItemService = Mockito.mock(
			CommerceOrderItemService.class);
		_commerceOrderService = Mockito.mock(CommerceOrderService.class);
		_entitlementService = Mockito.mock(EntitlementService.class);
		_licenseKeyService = Mockito.mock(LicenseKeyService.class);

		ReflectionTestUtils.setField(
			_provisioningOrderService, "_commerceOrderItemService",
			_commerceOrderItemService);
		ReflectionTestUtils.setField(
			_provisioningOrderService, "_commerceOrderService",
			_commerceOrderService);
		ReflectionTestUtils.setField(
			_provisioningOrderService, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			_provisioningOrderService, "_licenseKeyService",
			_licenseKeyService);
	}

	@Test
	public void testTrimRealignedOrderItemsEndsAnAIHubOrderItemWithoutASubscriptionUpgradeOrderOnTheEndDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2027-11-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2026-11-01T00:00:00Z");

		Order order = _stubFamilyOrder(orderItem);

		order.setOrderTypeExternalReferenceCode("AI_HUB");

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(
				new SalesforceOpportunityLineItem(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2027-03-31", "LINE-1", _PRODUCT_2_ID,
						"PLAN ACTIVATE", "Renewal Upgrade", -1, "2026-12-07"))),
			new ArrayList<>());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2027-04-01T00:00:00Z")),
			order
		);
	}

	@Test
	public void testTrimRealignedOrderItemsEndsAnUpgradedOrderItemOfAnotherOrderTypeOnTheEndDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2027-11-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2026-11-01T00:00:00Z");

		Order order = _stubSubscriptionUpgradeOrders(orderItem);

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(
				new SalesforceOpportunityLineItem(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2027-03-31", "LINE-1", _PRODUCT_2_ID, "DXP",
						"New", -1, "2026-12-07"))),
			new ArrayList<>());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2027-04-01T00:00:00Z")),
			order
		);
	}

	@Test
	public void testTrimRealignedOrderItemsEndsAnUpgradedOrderItemOnItsStartDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2027-11-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2026-12-07T00:00:00Z");

		Order order = _stubSubscriptionUpgradeOrders(orderItem);

		order.setOrderTypeExternalReferenceCode("AI_HUB");

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(
				new SalesforceOpportunityLineItem(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2027-10-31", "LINE-1", _PRODUCT_2_ID,
						"PLAN ACTIVATE", "New", -1, "2026-12-07"))),
			new ArrayList<>());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2026-12-07T00:00:00Z")),
			order
		);
	}

	@Test
	public void testTrimRealignedOrderItemsEndsAnUpgradedOrderItemOnTheServiceDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2027-11-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2026-11-01T00:00:00Z");

		Order order = _stubSubscriptionUpgradeOrders(orderItem);

		order.setOrderTypeExternalReferenceCode("AI_HUB");

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(
				new SalesforceOpportunityLineItem(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2027-10-31", "LINE-1", _PRODUCT_2_ID,
						"PLAN ACTIVATE", "New", -1, "2026-12-07"))),
			new ArrayList<>());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2026-12-07T00:00:00Z")),
			order
		);
	}

	@Test
	public void testTrimRealignedOrderItemsEndsAnUpgradedOrderItemWithoutAServiceDateOnTheEndDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2027-11-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2026-11-01T00:00:00Z");

		Order order = _stubSubscriptionUpgradeOrders(orderItem);

		order.setOrderTypeExternalReferenceCode("AI_HUB");

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(
				new SalesforceOpportunityLineItem(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2027-03-31", "LINE-1", _PRODUCT_2_ID,
						"PLAN ACTIVATE", "New", -1, null))),
			new ArrayList<>());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2027-04-01T00:00:00Z")),
			order
		);
	}

	@Test
	public void testTrimRealignedOrderItemsExcludesTheCurrentOrder()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2024-01-01T00:00:00Z");

		Order currentOrder = new Order();

		currentOrder.setCustomFields(
			Map.of("parentOpportunityId", _PARENT_OPPORTUNITY_ID));
		currentOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		currentOrder.setOrderItems(new OrderItem[] {orderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(currentOrder)
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2026-01-01")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(1, warningMessages.size());
		Assertions.assertTrue(
			warningMessages.get(
				0
			).contains(
				"Unable to find an order item for amended line"
			));
	}

	@Test
	public void testTrimRealignedOrderItemsMatchesFamilyOrderViaCustomFields()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2024-01-01T00:00:00Z");

		Order order = new Order();

		order.setCustomFields(
			Map.of("parentOpportunityId", _PARENT_OPPORTUNITY_ID));
		order.setExternalReferenceCode("OPP-FAMILY-CHILD");
		order.setOrderItems(new OrderItem[] {orderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(order)
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2025-12-31")), warningMessages);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2026-01-01T00:00:00Z")),
			order
		);
	}

	@Test
	public void testTrimRealignedOrderItemsPatchesApprovedOrderItem()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2024-01-01T00:00:00Z");

		Order order = _stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2025-12-31")), warningMessages);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2026-01-01T00:00:00Z")),
			order
		);

		boolean hasMismatchWarning = false;

		for (String warningMessage : warningMessages) {
			if (!warningMessage.contains("End date mismatch")) {
				continue;
			}

			hasMismatchWarning = true;
		}

		Assertions.assertTrue(hasMismatchWarning);
	}

	@Test
	public void testTrimRealignedOrderItemsPatchesWhenExistingEffectiveEndDateIsAfterAmendedDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2027-01-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, "2024-01-01T00:00:00Z");

		Order order = _stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2025-12-31")), warningMessages);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2026-01-01T00:00:00Z")),
			order
		);
	}

	@Test
	public void testTrimRealignedOrderItemsSkipsMatchingDates()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2024-06-01T00:00:00Z");

		_stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2024-12-31")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(0, warningMessages.size());
	}

	@Test
	public void testTrimRealignedOrderItemsSkipsOrderOutsideFamily()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2024-01-01T00:00:00Z");

		Order otherOrder = new Order();

		otherOrder.setCustomFields(
			Map.of("parentOpportunityId", "OPP-UNRELATED"));
		otherOrder.setExternalReferenceCode("OPP-OTHER");
		otherOrder.setOrderItems(new OrderItem[] {orderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(otherOrder)
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2026-01-01")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(1, warningMessages.size());
		Assertions.assertTrue(
			warningMessages.get(
				0
			).contains(
				"Unable to find an order item for amended line"
			));
	}

	@Test
	public void testTrimRealignedOrderItemsSkipsPatchWhenExistingEffectiveEndDateIsNotAfterAmendedDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, "2024-01-01T00:00:00Z");

		_stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2026-01-01")), warningMessages);

		_verifyNoOrderItemPatch();

		Assertions.assertEquals(0, warningMessages.size());
	}

	@Test
	public void testTrimRealignedOrderItemsSkipsUnapprovedOrderItem()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Pending", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, "2024-01-01T00:00:00Z");

		_stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2026-01-01")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(0, warningMessages.size());
	}

	@Test
	public void testTrimRealignedOrderItemsWarnsWhenNoOrderItemMatches()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			"OTHER-SKU", "2024-01-01T00:00:00Z");

		_stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRealignedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PARENT_OPPORTUNITY_ID,
			List.of(_createRealignmentLineItem("2026-01-01")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(1, warningMessages.size());
		Assertions.assertTrue(
			warningMessages.get(
				0
			).contains(
				"Unable to find an order item for amended line"
			));
	}

	@Test
	public void testTrimRemovedOrderItemsCountsTheUnassignedLicenseKeysWithoutAProject()
		throws Exception {

		Order order = _createRemovalOrder(_createOrderItem("LINE-2", 5002L, 3));

		order.setCustomFields(Map.of("salesforceProjectId", ""));

		Mockito.when(
			_entitlementService.getOrderItemEntitlements(List.of(5002L))
		).thenReturn(
			List.of(_createEntitlement(5002L, 9001L))
		);

		Mockito.when(
			_licenseKeyService.getActiveUnassignedLicenseKeyCounts(
				_ACCOUNT_ID, List.of())
		).thenReturn(
			Map.of(9001L, 3)
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			warningMessages);

		Assertions.assertEquals(1, warningMessages.size());

		Mockito.verify(
			_licenseKeyService, Mockito.never()
		).getActiveLicenseKeyCounts(
			Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString()
		);
	}

	@Test
	public void testTrimRemovedOrderItemsCountsTheUnassignedLicenseKeysWithoutCustomFields()
		throws Exception {

		Order order = _createRemovalOrder(_createOrderItem("LINE-2", 5002L, 3));

		order.setCustomFields((Map<String, ?>)null);

		Mockito.when(
			_entitlementService.getOrderItemEntitlements(List.of(5002L))
		).thenReturn(
			List.of(_createEntitlement(5002L, 9001L))
		);

		Mockito.when(
			_licenseKeyService.getActiveUnassignedLicenseKeyCounts(
				_ACCOUNT_ID, List.of())
		).thenReturn(
			Map.of(9001L, 3)
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			warningMessages);

		Assertions.assertEquals(1, warningMessages.size());
		Assertions.assertTrue(
			warningMessages.get(
				0
			).contains(
				"uses 3 activations, but its new quantity allows 0."
			));
	}

	@Test
	public void testTrimRemovedOrderItemsCountsTheUnlinkedLicenseKeysAgainstTheProjectEntitlements()
		throws Exception {

		_createRemovalOrder(_createOrderItem("LINE-2", 5002L, 3));

		Entitlement entitlement = _createEntitlement(5002L, 9001L);

		Mockito.when(
			_entitlementService.getOrderItemEntitlements(List.of(5002L))
		).thenReturn(
			List.of(entitlement)
		);

		Entitlement projectEntitlement = _createEntitlement(5003L, 9002L);

		Mockito.when(
			_entitlementService.getActiveEntitlements(_PROJECT_ID)
		).thenReturn(
			List.of(entitlement, projectEntitlement)
		);

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				List.of(entitlement, projectEntitlement), List.of(),
				_PROJECT_ID)
		).thenReturn(
			Map.of(9001L, 3)
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			warningMessages);

		Assertions.assertEquals(
			List.of(
				"Entitlement liferay-dxp for SKU PROD-1 of opportunity OPP-1 " +
					"uses 3 activations, but its new quantity allows 0. " +
						"Support must contact the customer."),
			warningMessages);
	}

	@Test
	public void testTrimRemovedOrderItemsDoesNotWarnWhenAReducedEntitlementHasNoDefinition()
		throws Exception {

		JSONObject entitlementJSONObject = _createEntitlementJSONObject(
			5001L, 9001L);

		entitlementJSONObject.remove("entitlementDefinitionToEntitlement");

		_stubLicenseKeyCounts(new Entitlement(entitlementJSONObject), 3);

		_createRemovalOrder(_createOrderItem("LINE-1", 5001L, 3));

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 2, "2026-01-01")),
			warningMessages);

		Assertions.assertTrue(warningMessages.isEmpty());

		Mockito.verifyNoInteractions(_commerceOrderItemService);
	}

	@Test
	public void testTrimRemovedOrderItemsDoesNotWarnWhenAReducedEntitlementHasNoMaxQuantity()
		throws Exception {

		JSONObject entitlementJSONObject = _createEntitlementJSONObject(
			5001L, 9001L);

		JSONObject entitlementDefinitionJSONObject =
			entitlementJSONObject.getJSONObject(
				"entitlementDefinitionToEntitlement");

		entitlementDefinitionJSONObject.remove("maxQuantity");

		_stubLicenseKeyCounts(new Entitlement(entitlementJSONObject), 3);

		_createRemovalOrder(_createOrderItem("LINE-1", 5001L, 3));

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 2, "2026-01-01")),
			warningMessages);

		Assertions.assertTrue(warningMessages.isEmpty());

		Mockito.verifyNoInteractions(_commerceOrderItemService);
	}

	@Test
	public void testTrimRemovedOrderItemsDoesNotWarnWhenTheReducedQuantityCoversTheLicenseKeys()
		throws Exception {

		_createRemovalOrder(_createOrderItem("LINE-1", 5001L, 3));

		_stubLicenseKeyCounts(5001L, 9001L, 2);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 2, "2026-01-01")),
			warningMessages);

		Assertions.assertTrue(warningMessages.isEmpty());
	}

	@Test
	public void testTrimRemovedOrderItemsDoesNotWarnWithoutLicenseKeys()
		throws Exception {

		Order order = _createRemovalOrder(_createOrderItem("LINE-2", 5002L, 3));

		Mockito.when(
			_entitlementService.getOrderItemEntitlements(List.of(5002L))
		).thenReturn(
			List.of(_createEntitlement(5002L, 9001L))
		);

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				List.of(), List.of(), _PROJECT_ID)
		).thenReturn(
			Map.of()
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			warningMessages);

		Assertions.assertTrue(warningMessages.isEmpty());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Mockito.anyMap(), Mockito.eq(order)
		);
	}

	@Test
	public void testTrimRemovedOrderItemsDoesNotWarnWithoutLineItemsWhenEveryOrderItemEnded()
		throws Exception {

		_createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Approved", "2020-01-01T00:00:00Z", "2099-01-01T00:00:00Z",
				"LINE-1", 5001L, _PRODUCT_2_ID, "2019-01-01T00:00:00Z"),
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2020-01-01T00:00:00Z", "LINE-2", 5002L,
				_PRODUCT_2_ID, "2019-01-01T00:00:00Z"));

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID, new ArrayList<>(), warningMessages);

		Assertions.assertTrue(warningMessages.isEmpty());

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsDoesNotWarnWithoutLineItemsWhenTheActiveOrderItemIsCanceled()
		throws Exception {

		_createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Canceled", null, "2099-01-01T00:00:00Z", "LINE-1", 5001L,
				_PRODUCT_2_ID, "2026-01-01T00:00:00Z"));

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID, new ArrayList<>(), warningMessages);

		Assertions.assertTrue(warningMessages.isEmpty());

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsEndsAnOrderItemInItsGracePeriod()
		throws Exception {

		Order order = _createRemovalOrder(_createGracePeriodOrderItem());

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			new ArrayList<>());

		ArgumentCaptor<Map<Long, Map<String, Object>>> argumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			argumentCaptor.capture(), Mockito.eq(order)
		);

		Assertions.assertEquals(
			Set.of(5002L),
			argumentCaptor.getValue(
			).keySet());
	}

	@Test
	public void testTrimRemovedOrderItemsEndsAnOrderItemThatTheMessageNoLongerHas()
		throws Exception {

		Order order = _createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2027-01-01T00:00:00Z", "LINE-1", 5001L,
				_PRODUCT_2_ID, "2026-01-01T00:00:00Z"),
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2027-01-01T00:00:00Z", "LINE-2", 5002L,
				_PRODUCT_2_ID, "2026-01-01T00:00:00Z"));

		Instant beforeInstant = Instant.now(
		).truncatedTo(
			ChronoUnit.SECONDS
		);

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			new ArrayList<>());

		ArgumentCaptor<Map<Long, Map<String, Object>>> argumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			argumentCaptor.capture(), Mockito.eq(order)
		);

		Map<Long, Map<String, Object>> customFieldValuesMap =
			argumentCaptor.getValue();

		Assertions.assertEquals(Set.of(5002L), customFieldValuesMap.keySet());

		String effectiveEndDate = String.valueOf(
			customFieldValuesMap.get(
				5002L
			).get(
				"effectiveEndDate"
			));

		Assertions.assertTrue(
			effectiveEndDate.matches(
				"\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z"),
			"The effective end date must carry no fractional seconds");

		Instant effectiveEndDateInstant = Instant.parse(effectiveEndDate);

		Assertions.assertFalse(effectiveEndDateInstant.isBefore(beforeInstant));
		Assertions.assertTrue(
			effectiveEndDateInstant.isBefore(beforeInstant.plusSeconds(60)));
	}

	@Test
	public void testTrimRemovedOrderItemsEndsTheOrderItemsWhenTheLicenseKeyCountFails()
		throws Exception {

		Order order = _createRemovalOrder(_createOrderItem("LINE-2", 5002L, 3));

		Mockito.when(
			_entitlementService.getOrderItemEntitlements(List.of(5002L))
		).thenReturn(
			List.of(_createEntitlement(5002L, 9001L))
		);

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				List.of(), List.of(), _PROJECT_ID)
		).thenThrow(
			new Exception("Unable to count")
		);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			warningMessages);

		Assertions.assertEquals(
			List.of("Unable to count the license keys of opportunity OPP-1"),
			warningMessages);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Mockito.anyMap(), Mockito.eq(order)
		);
	}

	@Test
	public void testTrimRemovedOrderItemsIsIdempotentForAnEndedOrderItem()
		throws Exception {

		_createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Approved", "2020-01-01T00:00:00Z", "2027-01-01T00:00:00Z",
				"LINE-2", 5002L, _PRODUCT_2_ID, "2019-01-01T00:00:00Z"));

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			new ArrayList<>());

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsIsIdempotentForAnExpiredOrderItem()
		throws Exception {

		_createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2020-01-01T00:00:00Z", "LINE-2", 5002L,
				_PRODUCT_2_ID, "2019-01-01T00:00:00Z"));

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			new ArrayList<>());

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsKeepsTheOrderItemsThatTheMessageHas()
		throws Exception {

		_createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2027-01-01T00:00:00Z", "LINE-1", 5001L,
				_PRODUCT_2_ID, "2026-01-01T00:00:00Z"),
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2027-01-01T00:00:00Z", "LINE-2", 5002L,
				_PRODUCT_2_ID, "2026-01-01T00:00:00Z"));

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(
				_createLineItem("LINE-1", 5, "2026-01-01"),
				_createLineItem("LINE-2", 5, "2026-01-01")),
			new ArrayList<>());

		Mockito.verifyNoInteractions(_commerceOrderItemService);
	}

	@Test
	public void testTrimRemovedOrderItemsReadsNothingForAnExpiredOrderItemWithALowerQuantity()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2020-01-01T00:00:00Z", "LINE-1", 5001L,
			_PRODUCT_2_ID, "2019-01-01T00:00:00Z");

		orderItem.setQuantity(BigDecimal.valueOf(3));

		_createRemovalOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 2, "2026-01-01")),
			warningMessages);

		Assertions.assertTrue(warningMessages.isEmpty());

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsReadsNothingWhenNothingChanged()
		throws Exception {

		_createRemovalOrder(_createOrderItem("LINE-1", 5001L, 3));

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 3, "2026-01-01")),
			new ArrayList<>());

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsReadsNothingWithoutAnOrder()
		throws Exception {

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			new ArrayList<>());

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsReplacesAFutureEffectiveEndDate()
		throws Exception {

		Order order = _createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Approved", "2099-01-01T00:00:00Z", "2099-01-01T00:00:00Z",
				"LINE-2", 5002L, _PRODUCT_2_ID, "2026-01-01T00:00:00Z"));

		Instant beforeInstant = Instant.now(
		).truncatedTo(
			ChronoUnit.SECONDS
		);

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			new ArrayList<>());

		ArgumentCaptor<Map<Long, Map<String, Object>>> argumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			argumentCaptor.capture(), Mockito.eq(order)
		);

		Instant effectiveEndDateInstant = Instant.parse(
			String.valueOf(
				argumentCaptor.getValue(
				).get(
					5002L
				).get(
					"effectiveEndDate"
				)));

		Assertions.assertFalse(effectiveEndDateInstant.isBefore(beforeInstant));
		Assertions.assertTrue(
			effectiveEndDateInstant.isBefore(beforeInstant.plusSeconds(60)));
	}

	@Test
	public void testTrimRemovedOrderItemsWarnsWhenAReducedQuantityIsBelowTheLicenseKeys()
		throws Exception {

		_createRemovalOrder(_createOrderItem("LINE-1", 5001L, 3));

		_stubLicenseKeyCounts(5001L, 9001L, 3);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 2, "2026-01-01")),
			warningMessages);

		Assertions.assertEquals(1, warningMessages.size());
		Assertions.assertTrue(
			warningMessages.get(
				0
			).contains(
				"uses 3 activations, but its new quantity allows 2."
			));

		Mockito.verifyNoInteractions(_commerceOrderItemService);
	}

	@Test
	public void testTrimRemovedOrderItemsWarnsWhenAnEndedEntitlementHasLicenseKeys()
		throws Exception {

		Order order = _createRemovalOrder(_createOrderItem("LINE-2", 5002L, 3));

		_stubLicenseKeyCounts(5002L, 9001L, 3);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID,
			List.of(_createLineItem("LINE-1", 5, "2026-01-01")),
			warningMessages);

		Assertions.assertEquals(
			List.of(
				"Entitlement liferay-dxp for SKU PROD-1 of opportunity OPP-1 " +
					"uses 3 activations, but its new quantity allows 0. " +
						"Support must contact the customer."),
			warningMessages);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Mockito.anyMap(), Mockito.eq(order)
		);
	}

	@Test
	public void testTrimRemovedOrderItemsWarnsWithoutLineItemsWhenAnOrderItemIsActive()
		throws Exception {

		_createRemovalOrder(
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2099-01-01T00:00:00Z", "LINE-1", 5001L,
				_PRODUCT_2_ID, "2026-01-01T00:00:00Z"),
			SalesforceModelTestUtil.createOrderItem(
				"Approved", null, "2099-01-01T00:00:00Z", "LINE-2", 5002L,
				_PRODUCT_2_ID, "2026-01-01T00:00:00Z"));

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID, new ArrayList<>(), warningMessages);

		Assertions.assertEquals(
			List.of(
				"Opportunity OPP-1 has no line items, but its order has " +
					"active order items. The system did not end them."),
			warningMessages);

		Mockito.verifyNoInteractions(
			_commerceOrderItemService, _entitlementService, _licenseKeyService);
	}

	@Test
	public void testTrimRemovedOrderItemsWarnsWithoutLineItemsWhenAnOrderItemIsInItsGracePeriod()
		throws Exception {

		_createRemovalOrder(_createGracePeriodOrderItem());

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRemovedOrderItems(
			_OPPORTUNITY_ID, new ArrayList<>(), warningMessages);

		Assertions.assertEquals(
			List.of(
				"Opportunity OPP-1 has no line items, but its order has " +
					"active order items. The system did not end them."),
			warningMessages);
	}

	@Test
	public void testTrimRenewedOrderItemsExcludesTheCurrentOrder()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, null);

		Order currentOrder = new Order();

		currentOrder.setCustomFields(
			Map.of("salesforceProjectId", _PROJECT_ID));
		currentOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		currentOrder.setOrderItems(new OrderItem[] {orderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(currentOrder)
		);

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2025-02-01")), new ArrayList<>());

		_verifyNoOrderItemPatch();
	}

	@Test
	public void testTrimRenewedOrderItemsKeepsAnEffectiveEndDateBeforeTheStart()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-01-15T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, null);

		_stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2025-02-01")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(0, warningMessages.size());
	}

	@Test
	public void testTrimRenewedOrderItemsPatchesEachOrderOnce()
		throws Exception {

		OrderItem firstOrderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, null);
		OrderItem secondOrderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-2", 5002L, _PRODUCT_2_ID, null);

		Order firstOrder = new Order();

		firstOrder.setCustomFields(Map.of("salesforceProjectId", _PROJECT_ID));
		firstOrder.setExternalReferenceCode("OPP-PROJECT-1");
		firstOrder.setOrderItems(
			new OrderItem[] {firstOrderItem, secondOrderItem});

		OrderItem thirdOrderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-3", 5003L, _PRODUCT_2_ID, null);

		Order secondOrder = new Order();

		secondOrder.setCustomFields(Map.of("salesforceProjectId", _PROJECT_ID));
		secondOrder.setExternalReferenceCode("OPP-PROJECT-2");
		secondOrder.setOrderItems(new OrderItem[] {thirdOrderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(firstOrder, secondOrder)
		);

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2025-02-01")), new ArrayList<>());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(
				5001L, Map.of("effectiveEndDate", "2025-02-01T00:00:00Z"),
				5002L, Map.of("effectiveEndDate", "2025-02-01T00:00:00Z")),
			firstOrder
		);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5003L, Map.of("effectiveEndDate", "2025-02-01T00:00:00Z")),
			secondOrder
		);

		Mockito.verifyNoMoreInteractions(_commerceOrderItemService);
	}

	@Test
	public void testTrimRenewedOrderItemsPatchesEffectiveEndDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, null);

		Order order = _stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2025-02-01")), warningMessages);

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2025-02-01T00:00:00Z")),
			order
		);

		Assertions.assertEquals(0, warningMessages.size());
	}

	@Test
	public void testTrimRenewedOrderItemsPatchesOnlyTheGivenProject()
		throws Exception {

		OrderItem projectOrderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, null);

		Order projectOrder = new Order();

		projectOrder.setCustomFields(
			Map.of("salesforceProjectId", _PROJECT_ID));
		projectOrder.setExternalReferenceCode("OPP-PROJECT");
		projectOrder.setOrderItems(new OrderItem[] {projectOrderItem});

		OrderItem otherProjectOrderItem =
			SalesforceModelTestUtil.createOrderItem(
				"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
				"ORDER-ITEM-2", 5002L, _PRODUCT_2_ID, null);

		Order otherProjectOrder = new Order();

		otherProjectOrder.setCustomFields(
			Map.of("salesforceProjectId", "PROJECT-2"));
		otherProjectOrder.setExternalReferenceCode("OPP-OTHER");
		otherProjectOrder.setOrderItems(
			new OrderItem[] {otherProjectOrderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(otherProjectOrder, projectOrder)
		);

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2025-02-01")), new ArrayList<>());

		Mockito.verify(
			_commerceOrderItemService
		).patchOrderItemCustomFields(
			Map.of(5001L, Map.of("effectiveEndDate", "2025-02-01T00:00:00Z")),
			projectOrder
		);

		Mockito.verifyNoMoreInteractions(_commerceOrderItemService);
	}

	@Test
	public void testTrimRenewedOrderItemsSkipsOrderOfAnotherProject()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, null);

		Order otherProjectOrder = new Order();

		otherProjectOrder.setCustomFields(
			Map.of("salesforceProjectId", "PROJECT-2"));
		otherProjectOrder.setExternalReferenceCode("OPP-OTHER");
		otherProjectOrder.setOrderItems(new OrderItem[] {orderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(otherProjectOrder)
		);

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2025-02-01")), new ArrayList<>());

		_verifyNoOrderItemPatch();
	}

	@Test
	public void testTrimRenewedOrderItemsSkipsWhenEffectiveEndDateIsAbsent()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2025-01-01T00:00:00Z", "ORDER-ITEM-1", 5001L,
			_PRODUCT_2_ID, null);

		_stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2025-02-01")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(0, warningMessages.size());
	}

	@Test
	public void testTrimRenewedOrderItemsWarnsWhenStartIsBeforeEndDate()
		throws Exception {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", "2025-06-01T00:00:00Z", "2025-01-01T00:00:00Z",
			"ORDER-ITEM-1", 5001L, _PRODUCT_2_ID, null);

		_stubFamilyOrder(orderItem);

		List<String> warningMessages = new ArrayList<>();

		_provisioningOrderService.trimRenewedOrderItems(
			_ACCOUNT_ID, _OPPORTUNITY_ID, _PROJECT_ID,
			List.of(_createRenewalLineItem("2024-12-01")), warningMessages);

		_verifyNoOrderItemPatch();
		Assertions.assertEquals(1, warningMessages.size());
		Assertions.assertTrue(
			warningMessages.get(
				0
			).contains(
				"is before the end date"
			));
	}

	private Entitlement _createEntitlement(long commerceOrderItemId, long id) {
		return new Entitlement(
			_createEntitlementJSONObject(commerceOrderItemId, id));
	}

	private JSONObject _createEntitlementJSONObject(
		long commerceOrderItemId, long id) {

		return new JSONObject(
		).put(
			"entitlementDefinitionToEntitlement",
			new JSONObject(
			).put(
				"id", 7001L
			).put(
				"maxQuantity", 1
			)
		).put(
			"id", id
		).put(
			"name", "liferay-dxp"
		).put(
			"r_commerceOrderItemToEntitlement_commerceOrderItemId",
			commerceOrderItemId
		).put(
			"skuExternalReferenceCode", _PRODUCT_2_ID
		);
	}

	private OrderItem _createGracePeriodOrderItem() {
		Instant nowInstant = Instant.now(
		).truncatedTo(
			ChronoUnit.SECONDS
		);

		return SalesforceModelTestUtil.createOrderItem(
			"Approved", String.valueOf(nowInstant.plus(Duration.ofDays(29))),
			String.valueOf(nowInstant.minus(Duration.ofDays(1))), "LINE-2",
			5002L, _PRODUCT_2_ID, "2026-01-01T00:00:00Z");
	}

	private SalesforceOpportunityLineItem _createLineItem(
		String id, double quantity, String serviceDate) {

		return new SalesforceOpportunityLineItem(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, id, _PRODUCT_2_ID, "Widget", "Subscription",
				quantity, serviceDate));
	}

	private OrderItem _createOrderItem(
		String externalReferenceCode, long id, int quantity) {

		OrderItem orderItem = SalesforceModelTestUtil.createOrderItem(
			"Approved", null, "2027-01-01T00:00:00Z", externalReferenceCode, id,
			_PRODUCT_2_ID, "2026-01-01T00:00:00Z");

		orderItem.setQuantity(BigDecimal.valueOf(quantity));

		return orderItem;
	}

	private SalesforceOpportunityLineItem _createRealignmentLineItem(
		String endDate) {

		return new SalesforceOpportunityLineItem(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", endDate, "LINE-1", _PRODUCT_2_ID, "Widget",
				"Subscription", 0, "2024-06-01"));
	}

	private Order _createRemovalOrder(OrderItem... orderItems)
		throws Exception {

		Order order = new Order();

		order.setAccountId(_ACCOUNT_ID);
		order.setCustomFields(Map.of("salesforceProjectId", _PROJECT_ID));
		order.setExternalReferenceCode(_OPPORTUNITY_ID);
		order.setOrderItems(orderItems);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			order
		);

		return order;
	}

	private SalesforceOpportunityLineItem _createRenewalLineItem(
		String serviceDate) {

		return new SalesforceOpportunityLineItem(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", _PRODUCT_2_ID, "Widget", "Subscription",
				5, serviceDate));
	}

	private Order _stubFamilyOrder(OrderItem orderItem) throws Exception {
		Order order = new Order();

		order.setCustomFields(Map.of("salesforceProjectId", _PROJECT_ID));
		order.setExternalReferenceCode(_PARENT_OPPORTUNITY_ID);
		order.setOrderItems(new OrderItem[] {orderItem});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(order)
		);

		return order;
	}

	private void _stubLicenseKeyCounts(
			Entitlement entitlement, int licenseKeyCount)
		throws Exception {

		Mockito.when(
			_entitlementService.getOrderItemEntitlements(
				List.of(entitlement.getCommerceOrderItemId()))
		).thenReturn(
			List.of(entitlement)
		);

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				List.of(), List.of(), _PROJECT_ID)
		).thenReturn(
			Map.of(entitlement.getEntitlementId(), licenseKeyCount)
		);
	}

	private void _stubLicenseKeyCounts(
			long commerceOrderItemId, long entitlementId, int licenseKeyCount)
		throws Exception {

		_stubLicenseKeyCounts(
			_createEntitlement(commerceOrderItemId, entitlementId),
			licenseKeyCount);
	}

	private Order _stubSubscriptionUpgradeOrders(OrderItem orderItem)
		throws Exception {

		Order order = _stubFamilyOrder(orderItem);

		Order subscriptionUpgradeOrder = new Order();

		subscriptionUpgradeOrder.setCustomFields(
			Map.of(
				"order-metadata",
				new JSONObject(
				).put(
					"salesforceOpportunityId", _OPPORTUNITY_ID
				).put(
					"subscriptionUpgradeKey", "ai-hub-studio"
				).toString()));
		subscriptionUpgradeOrder.setExternalReferenceCode(_OPPORTUNITY_ID);

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(order, subscriptionUpgradeOrder)
		);

		return order;
	}

	private void _verifyNoOrderItemPatch() throws Exception {
		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).patchOrderItemCustomFields(
			Mockito.argThat(map -> !map.isEmpty()), Mockito.any(Order.class)
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.atLeast(0)
		).patchOrderItemCustomFields(
			Mockito.anyMap(), Mockito.any(Order.class)
		);

		Mockito.verifyNoMoreInteractions(_commerceOrderItemService);
	}

	private static final long _ACCOUNT_ID = 1000L;

	private static final String _OPPORTUNITY_ID = "OPP-1";

	private static final String _PARENT_OPPORTUNITY_ID = "OPP-PARENT";

	private static final String _PRODUCT_2_ID = "PROD-1";

	private static final String _PROJECT_ID = "PROJECT-1";

	private CommerceOrderItemService _commerceOrderItemService;
	private CommerceOrderService _commerceOrderService;
	private EntitlementService _entitlementService;
	private LicenseKeyService _licenseKeyService;
	private ProvisioningOrderService _provisioningOrderService;

}