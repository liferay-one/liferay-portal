/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.subscription.upgrade;

import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Entitlement;
import com.liferay.one.service.ContractService;

import java.time.Instant;

import java.util.Map;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Felipe Veloso
 */
@DisplayName(
	"[CLS-SUBSCRIPTIONUPGRADECHECKERHELPER] SubscriptionUpgradeCheckerHelper"
)
public class SubscriptionUpgradeCheckerHelperTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_subscriptionUpgradeCheckerHelper, "_composablePricebookIds",
			_PRICEBOOK_ID_COMPOSABLE);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeCheckerHelper, "_contractService",
			_contractService);
	}

	@Test
	public void testFetchContractEndDateInstant() throws Exception {
		Instant endDateInstant = Instant.parse("2027-10-31T00:00:00Z");

		Mockito.when(
			_contractService.fetchContract(1)
		).thenReturn(
			new Contract(
				new JSONObject(
				).put(
					"endDate", endDateInstant.toString()
				).put(
					"id", 1
				))
		);

		Assertions.assertEquals(
			endDateInstant,
			_subscriptionUpgradeCheckerHelper.fetchContractEndDateInstant(
				SubscriptionUpgradeCheckerTestUtil.createEntitlement(
					1, 1, "SKU")));
	}

	@Test
	public void testFetchContractEndDateInstantWithPastEndDate()
		throws Exception {

		Mockito.when(
			_contractService.fetchContract(1)
		).thenReturn(
			new Contract(
				new JSONObject(
				).put(
					"endDate", "2020-01-01T00:00:00Z"
				).put(
					"id", 1
				))
		);

		Assertions.assertNull(
			_subscriptionUpgradeCheckerHelper.fetchContractEndDateInstant(
				SubscriptionUpgradeCheckerTestUtil.createEntitlement(
					1, 1, "SKU")));
	}

	@Test
	public void testFetchContractEndDateInstantWithoutContract()
		throws Exception {

		Assertions.assertNull(
			_subscriptionUpgradeCheckerHelper.fetchContractEndDateInstant(
				SubscriptionUpgradeCheckerTestUtil.createEntitlement(
					0, 1, "SKU")));
		Assertions.assertNull(
			_subscriptionUpgradeCheckerHelper.fetchContractEndDateInstant(
				SubscriptionUpgradeCheckerTestUtil.createEntitlement(
					1, 1, "SKU")));

		Mockito.verify(
			_contractService
		).fetchContract(
			1
		);
	}

	@Test
	public void testFetchContractEndDateInstantWithoutEndDate()
		throws Exception {

		Mockito.when(
			_contractService.fetchContract(1)
		).thenReturn(
			new Contract(
				new JSONObject(
				).put(
					"id", 1
				))
		);

		Assertions.assertNull(
			_subscriptionUpgradeCheckerHelper.fetchContractEndDateInstant(
				SubscriptionUpgradeCheckerTestUtil.createEntitlement(
					1, 1, "SKU")));
	}

	@Test
	public void testHasComposablePricebook() {
		Assertions.assertTrue(
			_subscriptionUpgradeCheckerHelper.hasComposablePricebook(
				_entitlement, _createOrder(_PRICEBOOK_ID_COMPOSABLE)));
		Assertions.assertFalse(
			_subscriptionUpgradeCheckerHelper.hasComposablePricebook(
				_entitlement, _createOrder("OTHER_PRICEBOOK_ID")));
		Assertions.assertFalse(
			_subscriptionUpgradeCheckerHelper.hasComposablePricebook(
				_entitlement, _createOrder("")));
	}

	@Test
	public void testHasComposablePricebookWithConfiguration() {
		Order order = _createOrder(_PRICEBOOK_ID_COMPOSABLE);

		ReflectionTestUtils.setField(
			_subscriptionUpgradeCheckerHelper, "_composablePricebookIds",
			"OTHER_PRICEBOOK_ID," + _PRICEBOOK_ID_COMPOSABLE);

		Assertions.assertTrue(
			_subscriptionUpgradeCheckerHelper.hasComposablePricebook(
				_entitlement, order));

		ReflectionTestUtils.setField(
			_subscriptionUpgradeCheckerHelper, "_composablePricebookIds",
			"unused");

		Assertions.assertFalse(
			_subscriptionUpgradeCheckerHelper.hasComposablePricebook(
				_entitlement, order));
	}

	@Test
	public void testHasComposablePricebookWithoutOrder() {
		Assertions.assertFalse(
			_subscriptionUpgradeCheckerHelper.hasComposablePricebook(
				_entitlement, null));
	}

	private Order _createOrder(String salesforcePricebookId) {
		Order order = new Order();

		order.setCustomFields(
			Map.of("salesforcePricebookId", salesforcePricebookId));

		return order;
	}

	private static final String _PRICEBOOK_ID_COMPOSABLE =
		"COMPOSABLE_PRICEBOOK_ID";

	private final ContractService _contractService = Mockito.mock(
		ContractService.class);
	private final Entitlement _entitlement =
		SubscriptionUpgradeCheckerTestUtil.createEntitlement(1, 1, "SKU");
	private final SubscriptionUpgradeCheckerHelper
		_subscriptionUpgradeCheckerHelper =
			new SubscriptionUpgradeCheckerHelper();

}