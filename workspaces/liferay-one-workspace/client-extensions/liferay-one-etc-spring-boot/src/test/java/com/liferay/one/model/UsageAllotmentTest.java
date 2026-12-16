/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.SkuOptionConstants;
import com.liferay.one.util.UsageUnitUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Drew Brokke
 */
@DisplayName("[CLS-USAGEALLOTMENT] UsageAllotment")
public class UsageAllotmentTest {

	@Test
	public void testAddsAddOnBucketsToAConvertedAllotment() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				new Entitlement(
					_createEntitlementJSONObject(
						"fixed", 1D, _SKU_ALLOTMENT, UsageUnitUtil.UNIT_TIB)),
				new Entitlement(
					_createEntitlementJSONObject(
						"fixed", 500D, _SKU_ADD_ON, UsageUnitUtil.UNIT_GIB))),
			1, UsageUnitUtil.UNIT_GIB);

		Assertions.assertEquals(500, usageAllotment.getAddOnBucketCount());
		Assertions.assertEquals(1024D, usageAllotment.getBaseQuantity());
		Assertions.assertEquals(1524D, usageAllotment.getEntitledQuantity());
		Assertions.assertTrue(usageAllotment.hasAllotment());
		Assertions.assertTrue(usageAllotment.isEntitledQuantityKnown());
	}

	@Test
	public void testAddsBaseAndAddOnBuckets() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement("fixed", 1000000D, _SKU_ALLOTMENT),
				_createEntitlement("fixed", 2D, _SKU_ADD_ON),
				_createEntitlement("fixed", 1D, _SKU_ADD_ON)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertEquals(3, usageAllotment.getAddOnBucketCount());
		Assertions.assertEquals(1000000D, usageAllotment.getBaseQuantity());
		Assertions.assertEquals(
			1000000D + (3 * _OVERAGE_BUCKET_SIZE),
			usageAllotment.getEntitledQuantity());
		Assertions.assertFalse(usageAllotment.isUnlimited());
	}

	@Test
	public void testConflictingPricingLeavesOverageUnpriced() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createPricedEntitlement(1000000D, _RATE, _SKU_ALLOTMENT),
				_createPricedEntitlement(500000D, 25D, _SKU_ALLOTMENT),
				_createEntitlement("fixed", 1D, _SKU_ADD_ON)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertTrue(usageAllotment.hasConflictingOveragePricing());
		Assertions.assertNull(usageAllotment.getOveragePricing());
		Assertions.assertEquals(
			1500000D + _OVERAGE_BUCKET_SIZE,
			usageAllotment.getEntitledQuantity());
		Assertions.assertTrue(usageAllotment.isEntitledQuantityKnown());
	}

	@Test
	public void testConvertsAllotmentsToTheUsageDefinitionUnit() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				new Entitlement(
					_createEntitlementJSONObject(
						"fixed", 1D, _SKU_ALLOTMENT, UsageUnitUtil.UNIT_TIB)),
				new Entitlement(
					_createEntitlementJSONObject(
						"fixed", 100D, _SKU_ALLOTMENT,
						UsageUnitUtil.UNIT_GIB))),
			0, UsageUnitUtil.UNIT_GIB);

		Assertions.assertEquals(1124D, usageAllotment.getEntitledQuantity());
	}

	@Test
	public void testFallsBackToEntitlementDefinitionOveragePricing() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createDefinitionPricedEntitlement(
					1000000D, _RATE, _SKU_ALLOTMENT, _SKU_OVERAGE),
				_createEntitlement("fixed", 1D, _SKU_ADD_ON)),
			_OVERAGE_BUCKET_SIZE);

		OveragePricing overagePricing = usageAllotment.getOveragePricing();

		Assertions.assertEquals(_RATE, overagePricing.getRate());
		Assertions.assertEquals(
			_SKU_OVERAGE, overagePricing.getSkuExternalReferenceCode());

		Assertions.assertFalse(usageAllotment.hasConflictingOveragePricing());
	}

	@Test
	public void testIgnoresOverageBuckets() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement("fixed", 1000000D, _SKU_ALLOTMENT),
				_createPricedEntitlement(5D, _RATE, _SKU_OVERAGE)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertEquals(1000000D, usageAllotment.getEntitledQuantity());
		Assertions.assertNull(usageAllotment.getOveragePricing());
	}

	@Test
	public void testIgnoresUnknownRoles() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement("fixed", 1000000D, _SKU_ALLOTMENT),
				_createEntitlement("fixed", 5D, _SKU_UNKNOWN)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertEquals(1000000D, usageAllotment.getEntitledQuantity());
	}

	@Test
	public void testIsEntitledQuantityUnknownForAddOnBucketsWithoutBucketSize() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement("fixed", 1000000D, _SKU_ALLOTMENT),
				_createEntitlement("fixed", 1D, _SKU_ADD_ON)),
			0);

		Assertions.assertFalse(usageAllotment.isEntitledQuantityKnown());
	}

	@Test
	public void testListsAllotmentEntitlementExternalReferenceCodes() {
		JSONObject addOnEntitlementJSONObject = _createEntitlementJSONObject(
			"fixed", 1D, _SKU_ADD_ON);

		addOnEntitlementJSONObject.put("externalReferenceCode", "C_ENT_ADD_ON");

		JSONObject allotmentEntitlementJSONObject1 =
			_createEntitlementJSONObject("fixed", 1000000D, _SKU_ALLOTMENT);

		allotmentEntitlementJSONObject1.put(
			"externalReferenceCode", "C_ENT_ALLOTMENT_1");

		JSONObject allotmentEntitlementJSONObject2 =
			_createEntitlementJSONObject("fixed", 500000D, _SKU_ALLOTMENT);

		allotmentEntitlementJSONObject2.put(
			"externalReferenceCode", "C_ENT_ALLOTMENT_2");

		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				new Entitlement(addOnEntitlementJSONObject),
				new Entitlement(allotmentEntitlementJSONObject1),
				new Entitlement(allotmentEntitlementJSONObject2)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertEquals(
			List.of("C_ENT_ALLOTMENT_1", "C_ENT_ALLOTMENT_2"),
			List.copyOf(
				usageAllotment.
					getAllotmentEntitlementExternalReferenceCodes()));
	}

	@Test
	public void testMissingRoleIsReported() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement("fixed", 1000000D, _SKU_ALLOTMENT),
				_createEntitlement("fixed", 1D, _SKU_UNLISTED)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertEquals(1000000D, usageAllotment.getEntitledQuantity());
		Assertions.assertEquals(
			Collections.singleton(_SKU_UNLISTED),
			usageAllotment.
				getSkuExternalReferenceCodesWithoutConsumptionRole());
	}

	@Test
	public void testMissingSkuMeansAllotment() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement("fixed", 1000000D, _SKU_ALLOTMENT),
				_createEntitlement("fixed", 500000D, null)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertEquals(1500000D, usageAllotment.getEntitledQuantity());
		Assertions.assertTrue(
			usageAllotment.getSkuExternalReferenceCodesWithoutConsumptionRole(
			).isEmpty());
	}

	@Test
	public void testNoEntitlementsMeansNoAllotment() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Collections.emptyList(), _OVERAGE_BUCKET_SIZE);

		Assertions.assertEquals(0D, usageAllotment.getEntitledQuantity());
		Assertions.assertNull(usageAllotment.getOveragePricing());
		Assertions.assertFalse(usageAllotment.hasAllotment());
		Assertions.assertFalse(usageAllotment.isUnlimited());
	}

	@Test
	public void testOnlyBucketsMeansNoAllotment() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement("fixed", 2D, _SKU_ADD_ON),
				_createEntitlement("fixed", 1D, _SKU_OVERAGE)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertFalse(usageAllotment.hasAllotment());
		Assertions.assertEquals(
			2 * _OVERAGE_BUCKET_SIZE, usageAllotment.getEntitledQuantity());

		Assertions.assertTrue(
			_createUsageAllotment(
				Arrays.asList(
					_createEntitlement("fixed", 1000000D, _SKU_ALLOTMENT)),
				_OVERAGE_BUCKET_SIZE
			).hasAllotment());
	}

	@Test
	public void testPrefersEntitlementOveragePricingOverItsDefinition() {
		JSONObject jsonObject = _createDefinitionPricedEntitlementJSONObject(
			1000000D, 25D, _SKU_ALLOTMENT, _SKU_OVERAGE_DEFINITION);

		jsonObject.put(
			"overageRate", _RATE
		).put(
			"overageSkuExternalReferenceCode", _SKU_OVERAGE
		);

		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(new Entitlement(jsonObject)), _OVERAGE_BUCKET_SIZE);

		OveragePricing overagePricing = usageAllotment.getOveragePricing();

		Assertions.assertEquals(_RATE, overagePricing.getRate());
		Assertions.assertEquals(
			_SKU_OVERAGE, overagePricing.getSkuExternalReferenceCode());
	}

	@Test
	public void testResolvesOveragePricingFromAllotmentsOnly() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createPricedEntitlement(1000000D, _RATE, _SKU_ALLOTMENT),
				_createPricedEntitlement(500000D, _RATE, _SKU_ALLOTMENT),
				_createPricedEntitlement(1D, 25D, _SKU_ADD_ON)),
			_OVERAGE_BUCKET_SIZE);

		OveragePricing overagePricing = usageAllotment.getOveragePricing();

		Assertions.assertEquals(_RATE, overagePricing.getRate());

		Assertions.assertFalse(usageAllotment.hasConflictingOveragePricing());
	}

	@Test
	public void testSameSkuWithoutRateDoesNotConflict() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createPricedEntitlement(1000000D, null, _SKU_ALLOTMENT),
				_createPricedEntitlement(500000D, null, _SKU_ALLOTMENT)),
			_OVERAGE_BUCKET_SIZE);

		OveragePricing overagePricing = usageAllotment.getOveragePricing();

		Assertions.assertNull(overagePricing.getRate());
		Assertions.assertEquals(
			_SKU_OVERAGE, overagePricing.getSkuExternalReferenceCode());

		Assertions.assertFalse(usageAllotment.hasConflictingOveragePricing());
	}

	@Test
	public void testUnlimitedGrantType() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Arrays.asList(
				_createEntitlement(
					EntitlementConstants.GRANT_TYPE_UNLIMITED, null,
					_SKU_ALLOTMENT),
				_createEntitlement("fixed", 1D, _SKU_ADD_ON)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertTrue(usageAllotment.isUnlimited());
		Assertions.assertEquals(
			(double)_OVERAGE_BUCKET_SIZE, usageAllotment.getEntitledQuantity());
	}

	@Test
	public void testUnlimitedNegativeQuantity() {
		UsageAllotment usageAllotment = _createUsageAllotment(
			Collections.singletonList(
				_createEntitlement("fixed", -1D, _SKU_ALLOTMENT)),
			_OVERAGE_BUCKET_SIZE);

		Assertions.assertTrue(usageAllotment.isUnlimited());
	}

	private Entitlement _createDefinitionPricedEntitlement(
		Double quantity, Double overageRate, String skuExternalReferenceCode,
		String overageSkuExternalReferenceCode) {

		return new Entitlement(
			_createDefinitionPricedEntitlementJSONObject(
				quantity, overageRate, skuExternalReferenceCode,
				overageSkuExternalReferenceCode));
	}

	private JSONObject _createDefinitionPricedEntitlementJSONObject(
		Double quantity, Double overageRate, String skuExternalReferenceCode,
		String overageSkuExternalReferenceCode) {

		JSONObject jsonObject = _createEntitlementJSONObject(
			"fixed", quantity, skuExternalReferenceCode);

		JSONObject entitlementDefinitionJSONObject = jsonObject.getJSONObject(
			"entitlementDefinitionToEntitlement");

		entitlementDefinitionJSONObject.put(
			"overageRate", overageRate
		).put(
			"overageSkuExternalReferenceCode", overageSkuExternalReferenceCode
		);

		return jsonObject;
	}

	private Entitlement _createEntitlement(
		String grantType, Double quantity, String skuExternalReferenceCode) {

		return new Entitlement(
			_createEntitlementJSONObject(
				grantType, quantity, skuExternalReferenceCode));
	}

	private JSONObject _createEntitlementJSONObject(
		String grantType, Double quantity, String skuExternalReferenceCode) {

		return _createEntitlementJSONObject(
			grantType, quantity, skuExternalReferenceCode, null);
	}

	private JSONObject _createEntitlementJSONObject(
		String grantType, Double quantity, String skuExternalReferenceCode,
		String unit) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"grantType", grantType
		).put(
			"id", 1L
		);

		if (quantity != null) {
			jsonObject.put("quantity", quantity);
		}

		if (skuExternalReferenceCode != null) {
			jsonObject.put(
				"entitlementDefinitionToEntitlement",
				new JSONObject(
				).put(
					"id", 1L
				).put(
					"unit", unit
				)
			).put(
				"skuExternalReferenceCode", skuExternalReferenceCode
			);
		}

		return jsonObject;
	}

	private Entitlement _createPricedEntitlement(
		Double quantity, Double overageRate, String skuExternalReferenceCode) {

		JSONObject jsonObject = _createEntitlementJSONObject(
			"fixed", quantity, skuExternalReferenceCode);

		jsonObject.put(
			"overageRate", overageRate
		).put(
			"overageSkuExternalReferenceCode", _SKU_OVERAGE
		);

		return new Entitlement(jsonObject);
	}

	private UsageAllotment _createUsageAllotment(
		List<Entitlement> entitlements, long overageBucketSize) {

		return _createUsageAllotment(
			entitlements, overageBucketSize, _UNIT_EVENTS);
	}

	private UsageAllotment _createUsageAllotment(
		List<Entitlement> entitlements, long overageBucketSize, String unit) {

		return new UsageAllotment(
			HashMapBuilder.put(
				_SKU_ADD_ON, SkuOptionConstants.VALUE_CONSUMPTION_ROLE_ADD_ON
			).put(
				_SKU_ALLOTMENT,
				SkuOptionConstants.VALUE_CONSUMPTION_ROLE_ALLOTMENT
			).put(
				_SKU_OVERAGE, SkuOptionConstants.VALUE_CONSUMPTION_ROLE_OVERAGE
			).put(
				_SKU_UNKNOWN, "bonus"
			).build(),
			entitlements, overageBucketSize, unit);
	}

	private static final long _OVERAGE_BUCKET_SIZE = 200000;

	private static final double _RATE = 20;

	private static final String _SKU_ADD_ON =
		"PRDCT-DATA-PLATFORM-EVENTS-ADD-ON-BUCKET";

	private static final String _SKU_ALLOTMENT = "PRDCT-DATA-PLATFORM";

	private static final String _SKU_OVERAGE =
		"PRDCT-DATA-PLATFORM-EVENTS-OVERAGE-BUCKET";

	private static final String _SKU_OVERAGE_DEFINITION =
		"PRDCT-DATA-PLATFORM-EVENTS-OVERAGE-BUCKET-DEFINITION";

	private static final String _SKU_UNKNOWN = "PRDCT-DATA-PLATFORM-BONUS";

	private static final String _SKU_UNLISTED = "PRDCT-DATA-PLATFORM-LEGACY";

	private static final String _UNIT_EVENTS = "events";

}