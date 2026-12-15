/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.OveragePricing;
import com.liferay.one.model.Project;
import com.liferay.one.model.UsageDefinition;
import com.liferay.one.model.UsageReport;

import java.net.URI;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

/**
 * @author Drew Brokke
 */
@DisplayName("[SVC-USAGEREPORTSERVICE] UsageReportService")
public class UsageReportServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		_usageReportService = Mockito.spy(new UsageReportService());

		Mockito.doReturn(
			null
		).when(
			_usageReportService
		).addUsageReport(
			Mockito.anyString(), Mockito.anyDouble(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.anyDouble(),
			Mockito.anyString(), Mockito.any(), Mockito.anyDouble(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyLong(),
			Mockito.anyString(), Mockito.any(), Mockito.anyLong()
		);
	}

	@Test
	public void testDerivesCompletedReportWithoutOverage() throws Exception {
		_addUsageReport(999999);

		_verifyUsageReport(
			999999, 0, 0, UsageReportService.REVIEW_STATUS_COMPLETED);
	}

	@Test
	public void testGetCommerceOrderUsageReports() throws Exception {
		Mockito.doReturn(
			List.of()
		).when(
			_usageReportService
		).getUsageReports(
			Mockito.anyString()
		);

		_usageReportService.getCommerceOrderUsageReports(55);

		Mockito.verify(
			_usageReportService
		).getUsageReports(
			"commerceOrderId eq 55"
		);
	}

	@Test
	public void testLeavesAmountEmptyWithoutOverageRate() throws Exception {
		_usageReportService.addUsageReport(
			1400000, _CONTRACT_EXTERNAL_REFERENCE_CODE, _DATE_FROM_INSTANT,
			_DATE_TO_INSTANT, 1000000, _EXTERNAL_REFERENCE_CODE,
			OveragePricing.of(
				new JSONObject(
				).put(
					"overageSkuExternalReferenceCode",
					_SKU_EXTERNAL_REFERENCE_CODE
				)),
			_PRODUCT_EXTERNAL_REFERENCE_CODE, _PRODUCT_NAME, _project,
			_usageDefinition);

		Mockito.verify(
			_usageReportService
		).addUsageReport(
			_ACCOUNT_EXTERNAL_REFERENCE_CODE, 1400000,
			_CONTRACT_EXTERNAL_REFERENCE_CODE, _DATE_FROM_INSTANT,
			_DATE_TO_INSTANT, 1000000, _EXTERNAL_REFERENCE_CODE, null, 400000,
			Long.valueOf(2), _PRODUCT_EXTERNAL_REFERENCE_CODE, _PRODUCT_NAME,
			_PROJECT_ID, UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
			_SKU_EXTERNAL_REFERENCE_CODE, _USAGE_DEFINITION_ID
		);
	}

	@Test
	public void testLeavesOverageAmountAndSkuEmptyWithoutOveragePricing()
		throws Exception {

		_usageReportService.addUsageReport(
			1400000, _CONTRACT_EXTERNAL_REFERENCE_CODE, _DATE_FROM_INSTANT,
			_DATE_TO_INSTANT, 1000000, _EXTERNAL_REFERENCE_CODE, null,
			_PRODUCT_EXTERNAL_REFERENCE_CODE, _PRODUCT_NAME, _project,
			_usageDefinition);

		Mockito.verify(
			_usageReportService
		).addUsageReport(
			_ACCOUNT_EXTERNAL_REFERENCE_CODE, 1400000,
			_CONTRACT_EXTERNAL_REFERENCE_CODE, _DATE_FROM_INSTANT,
			_DATE_TO_INSTANT, 1000000, _EXTERNAL_REFERENCE_CODE, null, 400000,
			2L, _PRODUCT_EXTERNAL_REFERENCE_CODE, _PRODUCT_NAME, _PROJECT_ID,
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW, null,
			_USAGE_DEFINITION_ID
		);
	}

	@Test
	public void testPatchCommerceOrderId() throws Exception {
		_testUsageReportService.patchCommerceOrderId(55, 7);

		Assertions.assertEquals(
			Arrays.asList("PATCH /o/c/usagereports/7 {\"commerceOrderId\":55}"),
			_testUsageReportService.requests);
	}

	@Test
	public void testPatchOverage() throws Exception {
		_setUpPatchOverage();

		_usageReportService.patchOverage(
			1400000, 1000000, _overagePricing, _usageDefinition,
			_createUsageReport());

		Mockito.verify(
			_usageReportService
		).patchOverage(
			1000000.0, 40.0, 400000.0, 2L,
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
			_SKU_EXTERNAL_REFERENCE_CODE, 7L
		);
	}

	@Test
	public void testPatchOverageClearsPricingWithoutOveragePricing()
		throws Exception {

		_setUpPatchOverage();

		_usageReportService.patchOverage(
			1400000, 1000000, null, _usageDefinition, _createUsageReport());

		Mockito.verify(
			_usageReportService
		).patchOverage(
			1000000.0, null, 400000.0, 2L,
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW, null, 7L
		);
	}

	@Test
	public void testPatchOverageCompletesCoveredUsage() throws Exception {
		_setUpPatchOverage();

		_usageReportService.patchOverage(
			1400000, 1500000, _overagePricing, _usageDefinition,
			_createUsageReport());

		Mockito.verify(
			_usageReportService
		).patchOverage(
			1500000.0, 0.0, 0.0, 0L, UsageReportService.REVIEW_STATUS_COMPLETED,
			_SKU_EXTERNAL_REFERENCE_CODE, 7L
		);
	}

	@Test
	public void testPatchOverageReadsTheGivenEntitledQuantity()
		throws Exception {

		_setUpPatchOverage();

		_usageReportService.patchOverage(
			1400000, 1200000, _overagePricing, _usageDefinition,
			_createUsageReport());

		Mockito.verify(
			_usageReportService
		).patchOverage(
			1200000.0, 20.0, 200000.0, 1L,
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
			_SKU_EXTERNAL_REFERENCE_CODE, 7L
		);
	}

	@Test
	public void testPatchOverageSendsEmptyValuesToClearPricing()
		throws Exception {

		_testUsageReportService.patchOverage(
			0, null, 0, 0, UsageReportService.REVIEW_STATUS_COMPLETED, null, 7);

		String request = _testUsageReportService.requests.get(0);

		Assertions.assertTrue(
			request.startsWith("PATCH /o/c/usagereports/7 "), request);

		JSONObject jsonObject = new JSONObject(
			request.substring(request.indexOf('{')));

		Assertions.assertEquals(0, jsonObject.getDouble("overageAmount"));
		Assertions.assertEquals(0, jsonObject.getLong("overageSkuQuantity"));
		Assertions.assertEquals(
			"", jsonObject.getString("skuExternalReferenceCode"));
	}

	@Test
	public void testPatchReviewStatus() throws Exception {
		_testUsageReportService.patchReviewStatus(
			UsageReportService.REVIEW_STATUS_APPROVED, 7);

		Assertions.assertEquals(
			Arrays.asList(
				"PATCH /o/c/usagereports/7 {\"reviewStatus\":\"approved\"}"),
			_testUsageReportService.requests);
	}

	@Test
	public void testPricesWholeOverageBuckets() throws Exception {
		_addUsageReport(1400000);

		_verifyUsageReport(
			1400000, 400000, 2,
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW);
	}

	/**
	 * A bucket is the smallest quantity that can go on an order, so an overage
	 * of one and a half buckets bills as two.
	 */
	@Test
	public void testRoundsPartialOverageBucketUp() throws Exception {
		_addUsageReport(1300000);

		_verifyUsageReport(
			1300000, 300000, 2,
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW);
	}

	/**
	 * A single event over the allotment still buys a whole bucket.
	 */
	@Test
	public void testRoundsSingleUnitOverageUpToOneBucket() throws Exception {
		_addUsageReport(1000001);

		_verifyUsageReport(
			1000001, 1, 1, UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW);
	}

	private void _addUsageReport(double aggregateQuantity) throws Exception {
		_usageReportService.addUsageReport(
			aggregateQuantity, _CONTRACT_EXTERNAL_REFERENCE_CODE,
			_DATE_FROM_INSTANT, _DATE_TO_INSTANT, 1000000,
			_EXTERNAL_REFERENCE_CODE, _overagePricing,
			_PRODUCT_EXTERNAL_REFERENCE_CODE, _PRODUCT_NAME, _project,
			_usageDefinition);
	}

	private UsageReport _createUsageReport() {
		return new UsageReport(
			new JSONObject(
			).put(
				"id", 7L
			));
	}

	private void _setUpPatchOverage() throws Exception {
		Mockito.doNothing(
		).when(
			_usageReportService
		).patchOverage(
			Mockito.anyDouble(), Mockito.any(), Mockito.anyDouble(),
			Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.anyLong()
		);
	}

	private void _verifyUsageReport(
			double aggregateQuantity, double overageQuantity,
			long overageSkuQuantity, String reviewStatus)
		throws Exception {

		Mockito.verify(
			_usageReportService
		).addUsageReport(
			_ACCOUNT_EXTERNAL_REFERENCE_CODE, aggregateQuantity,
			_CONTRACT_EXTERNAL_REFERENCE_CODE, _DATE_FROM_INSTANT,
			_DATE_TO_INSTANT, 1000000, _EXTERNAL_REFERENCE_CODE,
			overageSkuQuantity * _OVERAGE_RATE, overageQuantity,
			Long.valueOf(overageSkuQuantity), _PRODUCT_EXTERNAL_REFERENCE_CODE,
			_PRODUCT_NAME, _PROJECT_ID, reviewStatus,
			_SKU_EXTERNAL_REFERENCE_CODE, _USAGE_DEFINITION_ID
		);
	}

	private static final String _ACCOUNT_EXTERNAL_REFERENCE_CODE = "ACCNT-001";

	private static final String _CONTRACT_EXTERNAL_REFERENCE_CODE =
		"C_CONTRACT_001";

	private static final Instant _DATE_FROM_INSTANT = Instant.parse(
		"2026-08-01T00:00:00Z");

	private static final Instant _DATE_TO_INSTANT = Instant.parse(
		"2026-08-31T23:59:59.999Z");

	private static final String _EXTERNAL_REFERENCE_CODE =
		"C_USAGE_REPORT_PRJCT_001_2026_08";

	private static final double _OVERAGE_BUCKET_SIZE = 200000;

	private static final double _OVERAGE_RATE = 20;

	private static final String _PRODUCT_EXTERNAL_REFERENCE_CODE =
		"PRDCT-DATA-PLATFORM";

	private static final String _PRODUCT_NAME = "Liferay Data Platform";

	private static final long _PROJECT_ID = 22;

	private static final String _SKU_EXTERNAL_REFERENCE_CODE =
		"PRDCT-DATA-PLATFORM-EVENTS-OVERAGE-BUCKET";

	private static final long _USAGE_DEFINITION_ID = 33;

	private final OveragePricing _overagePricing = OveragePricing.of(
		new JSONObject(
		).put(
			"overageRate", _OVERAGE_RATE
		).put(
			"overageSkuExternalReferenceCode", _SKU_EXTERNAL_REFERENCE_CODE
		));
	private final Project _project = new Project(
		new JSONObject(
		).put(
			"externalReferenceCode", "PRJCT-001"
		).put(
			"id", _PROJECT_ID
		).put(
			"r_accountEntryToProject_accountEntryERC",
			_ACCOUNT_EXTERNAL_REFERENCE_CODE
		));
	private final TestUsageReportService _testUsageReportService =
		new TestUsageReportService();
	private final UsageDefinition _usageDefinition = new UsageDefinition(
		new JSONObject(
		).put(
			"id", _USAGE_DEFINITION_ID
		).put(
			"overageBucketSize", _OVERAGE_BUCKET_SIZE
		));
	private UsageReportService _usageReportService;

	private static class TestUsageReportService extends UsageReportService {

		public final List<String> requests = new ArrayList<>();

		@Override
		protected String getAuthorization() {
			return "Bearer test";
		}

		@Override
		protected String patch(String authorization, String body, URI uri) {
			requests.add("PATCH " + uri.getPath() + " " + body);

			return "{}";
		}

	}

}