/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.subscription.upgrade;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.service.CommerceSkuService;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Felipe Veloso
 */
@DisplayName(
	"[CLS-AIHUBSTUDIOSUBSCRIPTIONUPGRADECHECKER] AIHubStudioSubscriptionUpgradeChecker"
)
public class AIHubStudioSubscriptionUpgradeCheckerTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_aiHubStudioSubscriptionUpgradeChecker, "_commerceSkuService",
			_commerceSkuService);
		ReflectionTestUtils.setField(
			_aiHubStudioSubscriptionUpgradeChecker,
			"_subscriptionUpgradeCheckerHelper",
			_subscriptionUpgradeCheckerHelper);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeCheckerHelper, "_commerceSkuService",
			_commerceSkuService);

		Mockito.when(
			_commerceSkuService.fetchAIHubTier(_SKU_ACTIVATE)
		).thenReturn(
			"activate"
		);

		Mockito.when(
			_commerceSkuService.fetchAIHubTier(_SKU_STUDIO)
		).thenReturn(
			"studio"
		);

		Mockito.when(
			_commerceSkuService.fetchProductId(_SKU_ACTIVATE)
		).thenReturn(
			_PRODUCT_ID
		);

		Mockito.when(
			_commerceSkuService.fetchProductId(_SKU_STUDIO)
		).thenReturn(
			_PRODUCT_ID
		);

		Mockito.when(
			_commerceSkuService.getSkus(_PRODUCT_ID)
		).thenReturn(
			List.of(_createSku(_SKU_ACTIVATE), _createSku(_SKU_STUDIO))
		);

		Mockito.doReturn(
			_orderItem
		).when(
			_subscriptionUpgradeCheckerHelper
		).fetchOrderItem(
			ArgumentMatchers.any(Entitlement.class)
		);

		Mockito.doReturn(
			_order
		).when(
			_subscriptionUpgradeCheckerHelper
		).fetchOrder(
			_orderItem
		);

		Mockito.doReturn(
			true
		).when(
			_subscriptionUpgradeCheckerHelper
		).hasComposablePricebook(
			ArgumentMatchers.any(Entitlement.class),
			ArgumentMatchers.any(Order.class)
		);

		Mockito.doReturn(
			_CONTRACT_END_DATE_INSTANT
		).when(
			_subscriptionUpgradeCheckerHelper
		).fetchContractEndDateInstant(
			ArgumentMatchers.any(Entitlement.class)
		);
	}

	@Test
	public void testCheckActivate() throws Exception {
		Entitlement entitlement =
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				1, 1, _SKU_ACTIVATE);

		SubscriptionUpgrade subscriptionUpgrade =
			_aiHubStudioSubscriptionUpgradeChecker.check(List.of(entitlement));

		Assertions.assertNotNull(subscriptionUpgrade);
		Assertions.assertSame(
			entitlement, subscriptionUpgrade.getBaseEntitlement());
		Assertions.assertSame(_order, subscriptionUpgrade.getBaseOrder());
		Assertions.assertSame(
			_orderItem, subscriptionUpgrade.getBaseOrderItem());
		Assertions.assertEquals(
			_CONTRACT_END_DATE_INSTANT,
			subscriptionUpgrade.getContractEndDateInstant());
		Assertions.assertEquals(
			_SKU_ACTIVATE,
			subscriptionUpgrade.getCurrentSkuExternalReferenceCode());
		Assertions.assertEquals(
			AIHubStudioSubscriptionUpgradeChecker.KEY,
			subscriptionUpgrade.getKey());
		Assertions.assertEquals(
			_PRODUCT_ID, subscriptionUpgrade.getTargetProductId());
		Assertions.assertEquals(
			_SKU_STUDIO,
			subscriptionUpgrade.getTargetSkuExternalReferenceCode());
	}

	@Test
	public void testCheckActivateScheduled() throws Exception {
		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE,
						SubscriptionUpgradeCheckerTestUtil.getFutureInstant(),
						"active"))));
	}

	@Test
	public void testCheckActivateSuspended() throws Exception {
		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE, null, "suspended"))));
	}

	@Test
	public void testCheckActivateTerminated() throws Exception {
		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE, null, "terminated"))));
	}

	@Test
	public void testCheckEnterprise() throws Exception {
		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, "SKU_ENTERPRISE"))));
	}

	@Test
	public void testCheckManyActivate() throws Exception {
		Entitlement entitlement1 =
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				1, 1, _SKU_ACTIVATE);

		Entitlement entitlement2 =
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				0, 2, _SKU_ACTIVATE);

		Mockito.doReturn(
			false
		).when(
			_subscriptionUpgradeCheckerHelper
		).hasComposablePricebook(
			entitlement2, _order
		);

		Assertions.assertNotNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(entitlement1, entitlement2)));
		Assertions.assertNotNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(entitlement2, entitlement1)));
	}

	@Test
	public void testCheckManyActivateWithLaterContractEndDate()
		throws Exception {

		Entitlement entitlement1 =
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				1, 1, _SKU_ACTIVATE);

		Entitlement entitlement2 =
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				2, 2, _SKU_ACTIVATE);

		Instant contractEndDateInstant = _CONTRACT_END_DATE_INSTANT.plus(
			365, ChronoUnit.DAYS);

		Mockito.doReturn(
			contractEndDateInstant
		).when(
			_subscriptionUpgradeCheckerHelper
		).fetchContractEndDateInstant(
			entitlement2
		);

		SubscriptionUpgrade subscriptionUpgrade =
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(entitlement1, entitlement2));

		Assertions.assertEquals(
			contractEndDateInstant,
			subscriptionUpgrade.getContractEndDateInstant());

		subscriptionUpgrade = _aiHubStudioSubscriptionUpgradeChecker.check(
			List.of(entitlement2, entitlement1));

		Assertions.assertEquals(
			contractEndDateInstant,
			subscriptionUpgrade.getContractEndDateInstant());
	}

	@Test
	public void testCheckWithStudio() throws Exception {
		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE),
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						2, 2, _SKU_STUDIO))));
	}

	@Test
	public void testCheckWithStudioScheduled() throws Exception {
		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE),
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						2, 2, _SKU_STUDIO,
						SubscriptionUpgradeCheckerTestUtil.getFutureInstant(),
						"active"))));
	}

	@Test
	public void testCheckWithoutComposablePricebook() throws Exception {
		Mockito.doReturn(
			false
		).when(
			_subscriptionUpgradeCheckerHelper
		).hasComposablePricebook(
			ArgumentMatchers.any(Entitlement.class),
			ArgumentMatchers.any(Order.class)
		);

		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE))));
	}

	@Test
	public void testCheckWithoutContractEndDate() throws Exception {
		Mockito.doReturn(
			null
		).when(
			_subscriptionUpgradeCheckerHelper
		).fetchContractEndDateInstant(
			ArgumentMatchers.any(Entitlement.class)
		);

		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE))));
	}

	@Test
	public void testCheckWithoutStudioSku() throws Exception {
		Mockito.when(
			_commerceSkuService.getSkus(_PRODUCT_ID)
		).thenReturn(
			List.of(_createSku(_SKU_ACTIVATE))
		);

		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.check(
				List.of(
					SubscriptionUpgradeCheckerTestUtil.createEntitlement(
						1, 1, _SKU_ACTIVATE))));
	}

	@Test
	public void testGetSubscriptionUpgradePrice() {
		_order.setCurrencyCode("EUR");

		SubscriptionUpgradePrice subscriptionUpgradePrice =
			_aiHubStudioSubscriptionUpgradeChecker.getSubscriptionUpgradePrice(
				new BigDecimal("500"), LocalDate.parse("2027-05-01"),
				_createSubscriptionUpgrade(), new BigDecimal("1380"));

		Assertions.assertEquals(
			new BigDecimal("-3024.66"), subscriptionUpgradePrice.getCredit());
		Assertions.assertEquals(
			"EUR", subscriptionUpgradePrice.getCurrencyCode());
		Assertions.assertEquals(
			new BigDecimal("500.00"),
			subscriptionUpgradePrice.getCurrentMonthlyPrice());
		Assertions.assertEquals(
			AIHubStudioSubscriptionUpgradeChecker.KEY,
			subscriptionUpgradePrice.getKey());
		Assertions.assertEquals(
			new BigDecimal("8348.05"),
			subscriptionUpgradePrice.getTargetCost());
		Assertions.assertEquals(
			new BigDecimal("1380.00"),
			subscriptionUpgradePrice.getTargetMonthlyPrice());
		Assertions.assertEquals(
			new BigDecimal("5323.39"), subscriptionUpgradePrice.getTotal());
	}

	@Test
	public void testGetSubscriptionUpgradePriceWithoutPrice() {
		_order.setCurrencyCode("EUR");

		Assertions.assertNull(
			_aiHubStudioSubscriptionUpgradeChecker.getSubscriptionUpgradePrice(
				null, LocalDate.parse("2027-05-01"),
				_createSubscriptionUpgrade(), new BigDecimal("1380")));
	}

	private Sku _createSku(String externalReferenceCode) {
		Sku sku = new Sku();

		sku.setExternalReferenceCode(externalReferenceCode);

		return sku;
	}

	private SubscriptionUpgrade _createSubscriptionUpgrade() {
		return new SubscriptionUpgrade(
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				1, 1, _SKU_ACTIVATE),
			_order, _orderItem, _CONTRACT_END_DATE_INSTANT, _SKU_ACTIVATE,
			AIHubStudioSubscriptionUpgradeChecker.KEY, "AI Hub Studio",
			_PRODUCT_ID, _SKU_STUDIO, "ai-hub");
	}

	private static final Instant _CONTRACT_END_DATE_INSTANT = Instant.parse(
		"2027-10-31T00:00:00Z");

	private static final long _PRODUCT_ID = 100;

	private static final String _SKU_ACTIVATE = "SKU_ACTIVATE";

	private static final String _SKU_STUDIO = "SKU_STUDIO";

	private final AIHubStudioSubscriptionUpgradeChecker
		_aiHubStudioSubscriptionUpgradeChecker =
			new AIHubStudioSubscriptionUpgradeChecker();
	private final CommerceSkuService _commerceSkuService = Mockito.mock(
		CommerceSkuService.class);
	private final Order _order = new Order();
	private final OrderItem _orderItem = new OrderItem();
	private final SubscriptionUpgradeCheckerHelper
		_subscriptionUpgradeCheckerHelper = Mockito.spy(
			new SubscriptionUpgradeCheckerHelper());

}