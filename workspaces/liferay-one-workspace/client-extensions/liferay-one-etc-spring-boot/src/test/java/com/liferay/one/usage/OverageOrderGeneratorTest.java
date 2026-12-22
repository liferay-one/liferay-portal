/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.usage;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Project;
import com.liferay.one.model.UsageDefinition;
import com.liferay.one.model.UsageReport;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.ContractService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.UsageDefinitionService;
import com.liferay.one.service.UsageReportService;
import com.liferay.petra.string.StringBundler;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Drew Brokke
 */
@DisplayName("[CLS-OVERAGEORDERGENERATOR] OverageOrderGenerator")
public class OverageOrderGeneratorTest {

	@BeforeEach
	public void setUp() throws Exception {
		_overageOrderGenerator = new OverageOrderGenerator();

		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_clock",
			Clock.fixed(Instant.parse("2026-10-05T02:00:00Z"), ZoneOffset.UTC));
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_commerceOrderService",
			_commerceOrderService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_contractService", _contractService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_projectService", _projectService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_usageDefinitionService",
			_usageDefinitionService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_usageReportService", _usageReportService);

		Mockito.when(
			_accountService.fetchAccountByExternalReferenceCode(
				_ACCOUNT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_account
		);

		Mockito.when(
			_contractService.fetchContractByExternalReferenceCode(
				_CONTRACT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_contract
		);

		_setUpProject(_PROJECT_EXTERNAL_REFERENCE_CODE);
	}

	@Test
	public void testGenerateOverageOrders() throws Exception {
		UsageReport usageReport1 = _createUsageReport(
			0, 1, _PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ID,
			_SKU_EXTERNAL_REFERENCE_CODE_EVENTS);
		UsageReport usageReport2 = _createUsageReport(
			0, 2, _PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ID,
			_SKU_EXTERNAL_REFERENCE_CODE_STORAGE);

		_setUpUsageReports(
			usageReport1, _createUsageReport(0, 3, null), usageReport2);

		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).getUsageReports(
			"reviewStatus eq 'readyForReview' and dateFrom lt " +
				"2026-10-01T00:00:00Z"
		);

		ArgumentCaptor<List<UsageReport>> argumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.eq(_account), Mockito.eq(_contract), Mockito.any(),
			Mockito.eq(_EXTERNAL_REFERENCE_CODE),
			Mockito.eq("Usage Overage 2026-Q3 PRJCT-001"), Mockito.any(),
			Mockito.any(Project.class), argumentCaptor.capture()
		);

		Assertions.assertEquals(
			Arrays.asList(usageReport1, usageReport2),
			argumentCaptor.getValue());

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 1
		);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 2
		);

		Mockito.verify(
			_usageReportService, Mockito.times(2)
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testGenerateOverageOrdersAddsALateUsageReportToThePendingQuarterlyOrder()
		throws Exception {

		UsageReport usageReport = _createDatabaseUsageReport(0, "2026-11", 2);

		_setUpQuarterlyUsageReports(
			_createDatabaseUsageReport(_ORDER_ID, "2026-10", 1), usageReport);

		_setUpOrder(
			_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID,
			CommerceOrderConstants.ORDER_STATUS_PENDING);
		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyAddOverageOrder(
			_contract, _QUARTERLY_EXTERNAL_REFERENCE_CODE,
			"Usage Overage 2026-Q4 PRJCT-001", usageReport);
		_verifyPatchCommerceOrderId(_ORDER_ID, 2);
	}

	@Test
	public void testGenerateOverageOrdersContinuesAfterOneGroupFails()
		throws Exception {

		_setUpProject(_OTHER_PROJECT_EXTERNAL_REFERENCE_CODE);

		_setUpUsageReports(
			_createUsageReport(
				0, 1, _OTHER_PROJECT_EXTERNAL_REFERENCE_CODE, _OTHER_PROJECT_ID,
				_SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			_createUsageReport(
				0, 2, _PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ID,
				_SKU_EXTERNAL_REFERENCE_CODE_EVENTS));

		Mockito.when(
			_commerceOrderService.addOverageOrder(
				Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.eq(_OTHER_EXTERNAL_REFERENCE_CODE), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenThrow(
			new RuntimeException("problem with " + _OTHER_PROJECT_ID)
		);

		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 2
		);

		Mockito.verify(
			_usageReportService, Mockito.times(1)
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testGenerateOverageOrdersLeavesUsageReportUnlinkedWithoutOrder()
		throws Exception {

		_setUpUsageReports(
			_createUsageReport(
				0, 1, _PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ID,
				_SKU_EXTERNAL_REFERENCE_CODE_EVENTS));

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.eq(_EXTERNAL_REFERENCE_CODE), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_usageReportService, Mockito.never()
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testGenerateOverageOrdersNamesOrderInUpperCase()
		throws Exception {

		_setUpProject(_LOWER_CASE_PROJECT_EXTERNAL_REFERENCE_CODE);

		_setUpUsageReports(
			_createUsageReport(
				0, 1, _LOWER_CASE_PROJECT_EXTERNAL_REFERENCE_CODE,
				_OTHER_PROJECT_ID, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS));

		_setUpAddOverageOrder("OVERAGE_PRJCT_002_2026_Q3", _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 1
		);
	}

	@ExtendWith(OutputCaptureExtension.class)
	@Test
	public void testGenerateOverageOrdersOfAQuarterChecksTheCurrencies(
			CapturedOutput capturedOutput)
		throws Exception {

		Contract otherContract = _setUpOtherContract();

		_setUpQuarterlyUsageReports(
			_createUsageReport(
				0, _OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE, 1,
				_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE, 2,
				_PRODUCT_EXTERNAL_REFERENCE_CODE,
				_SKU_EXTERNAL_REFERENCE_CODE_DATABASE, "2026-12"),
			_createDatabaseUsageReport(0, "2026-10", 3));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);
		_setUpCurrencyCode(_contract, "USD");
		_setUpCurrencyCode(otherContract, "EUR");

		_generateQuarterlyOverageOrders();

		_verifyNoOverageOrder();

		String output = capturedOutput.toString();

		Assertions.assertTrue(
			output.contains(
				StringBundler.concat(
					"Unable to generate the overage order for project ",
					_PROJECT_EXTERNAL_REFERENCE_CODE,
					" for 2026-Q4 because its contracts have different ",
					"currencies {", _CONTRACT_EXTERNAL_REFERENCE_CODE, "=USD, ",
					_OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE, "=EUR}")));

		_setUpCurrencyCode(otherContract, "USD");

		_generateQuarterlyOverageOrders();

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.eq(_account), Mockito.eq(_contract), Mockito.any(),
			Mockito.eq(_QUARTERLY_EXTERNAL_REFERENCE_CODE), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		output = capturedOutput.toString();

		Assertions.assertTrue(
			output.contains(
				StringBundler.concat(
					"The usage reports of project ",
					_PROJECT_EXTERNAL_REFERENCE_CODE,
					" for 2026-Q4 have different contracts [",
					_CONTRACT_EXTERNAL_REFERENCE_CODE, ", ",
					_OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE, "]")));
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterHasEachMonthOfEachMetric()
		throws Exception {

		UsageReport usageReport1 = _createDatabaseUsageReport(0, "2026-10", 1);
		UsageReport usageReport2 = _createDatabaseUsageReport(0, "2026-11", 2);
		UsageReport usageReport3 = _createDatabaseUsageReport(0, "2026-12", 3);
		UsageReport usageReport4 = _createUsageReport(
			0, _CONTRACT_EXTERNAL_REFERENCE_CODE, 1,
			_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_LOGS, 4,
			"salesforce-product-liferay-saas-experience",
			_SKU_EXTERNAL_REFERENCE_CODE_LOGS, "2026-11");
		UsageReport usageReport5 = _createUsageReport(
			0, "2026-11-01T00:00:00Z", 5, _PROJECT_EXTERNAL_REFERENCE_CODE,
			_PROJECT_ID, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS);
		UsageReport usageReport6 = _createUsageReport(
			0, "2026-12-01T00:00:00Z", 6, _PROJECT_EXTERNAL_REFERENCE_CODE,
			_PROJECT_ID, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS);

		_setUpQuarterlyUsageReports(
			usageReport1, usageReport2, usageReport3, usageReport4,
			usageReport5, usageReport6,
			_createUsageReport(
				0, _CONTRACT_EXTERNAL_REFERENCE_CODE, 0,
				_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_LOGS, 7,
				_PRODUCT_EXTERNAL_REFERENCE_CODE,
				_SKU_EXTERNAL_REFERENCE_CODE_LOGS, "2026-12"));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyAddOverageOrder(
			_contract, _QUARTERLY_EXTERNAL_REFERENCE_CODE,
			"Usage Overage 2026-Q4 PRJCT-001", usageReport1, usageReport2,
			usageReport3, usageReport4, usageReport5, usageReport6);

		for (int i = 1; i <= 6; i++) {
			Mockito.verify(
				_usageReportService
			).patchCommerceOrderId(
				_ORDER_ID, i
			);
		}

		Mockito.verify(
			_usageReportService, Mockito.times(6)
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterHasTheTotalOfEachMetric()
		throws Exception {

		_setUpUsageDefinitions();

		_setUpQuarterlyUsageReports(
			_createExperienceUsageReport(
				0, 1, 5.3, _USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE,
				"2026-10"),
			_createExperienceUsageReport(
				0, 2, 5.3, _USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE,
				"2026-11"),
			_createExperienceUsageReport(
				0, 3, 5.3, _USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE,
				"2026-12"),
			_createExperienceUsageReport(
				0, 4, 2, _USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_LOGS,
				"2026-10"),
			_createExperienceUsageReport(
				0, 5, 0, _USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_LOGS,
				"2026-11"));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyOverageTotals(
			"experience-database: 15.9 GiB\nexperience-logs: 2 GiB");
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterKeepsOrderedUsageReportsInTheTotal()
		throws Exception {

		_setUpUsageDefinitions();

		_setUpQuarterlyUsageReports(
			_createExperienceUsageReport(
				_ORDER_ID, 1, 5.3,
				_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE, "2026-10"),
			_createExperienceUsageReport(
				0, 2, 1.5, _USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE,
				"2026-11"));

		_setUpOrder(
			_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID,
			CommerceOrderConstants.ORDER_STATUS_PENDING);
		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyOverageTotals("experience-database: 6.8 GiB");
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterSkipsOrderedUsageReports()
		throws Exception {

		_setUpQuarterlyUsageReports(
			_createDatabaseUsageReport(_ORDER_ID, "2026-10", 1),
			_createDatabaseUsageReport(_ORDER_ID, "2026-11", 2));

		_generateQuarterlyOverageOrders();

		_verifyNoOverageOrder();
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterSkipsTheRepeatedSkuOfAMonth()
		throws Exception {

		_setUpQuarterlyUsageReports(
			_createDatabaseUsageReport(0, "2026-10", 1),
			_createDatabaseUsageReport(0, "2026-10", 2));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyNoOverageOrder();
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterSkipsUsageReportsWithoutOverage()
		throws Exception {

		_setUpQuarterlyUsageReports(
			_createDatabaseUsageReport(0, "2026-10", 1, 0),
			_createDatabaseUsageReport(0, "2026-11", 2, 0),
			_createDatabaseUsageReport(0, "2026-12", 3, 0));

		_generateQuarterlyOverageOrders();

		_verifyNoOverageOrder();
	}

	@ExtendWith(OutputCaptureExtension.class)
	@Test
	public void
			testGenerateOverageOrdersOfAQuarterStopsWhenAUsageReportHasAnotherOrder(
				CapturedOutput capturedOutput)
		throws Exception {

		_setUpQuarterlyUsageReports(
			_createDatabaseUsageReport(54, "2026-10", 1),
			_createDatabaseUsageReport(0, "2026-11", 2));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyNoOverageOrder();

		_setUpOrder(
			_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID,
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		_generateQuarterlyOverageOrders();

		_verifyNoOverageOrder();

		for (int orderStatus :
				new int[] {
					CommerceOrderConstants.ORDER_STATUS_CANCELLED,
					CommerceOrderConstants.ORDER_STATUS_PROCESSING
				}) {

			_setUpOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, 54, orderStatus);

			_generateQuarterlyOverageOrders();

			_verifyNoOverageOrder();
		}

		String output = capturedOutput.toString();

		Assertions.assertTrue(
			output.contains(
				StringBundler.concat(
					"Unable to generate the overage order for project ",
					_PROJECT_EXTERNAL_REFERENCE_CODE,
					" for 2026-Q4 because its usage reports already have ",
					"orders [54]")));
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterUsesTheKnownCurrencyOfAnyContract()
		throws Exception {

		Contract otherContract = _setUpOtherContract();

		_setUpQuarterlyUsageReports(
			_createUsageReport(
				0, _OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE, 1,
				_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE, 2,
				_PRODUCT_EXTERNAL_REFERENCE_CODE,
				_SKU_EXTERNAL_REFERENCE_CODE_DATABASE, "2026-12"),
			_createDatabaseUsageReport(0, "2026-10", 3));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyContractCurrencyCode(null);

		_setUpCurrencyCode(otherContract, "EUR");

		_generateQuarterlyOverageOrders();

		_verifyContractCurrencyCode("EUR");
	}

	@Test
	public void testGenerateOverageOrdersOfAQuarterWaitsForTheFifthDayAfterTheQuarter()
		throws Exception {

		_setUpQuarterlyUsageReports(
			_createDatabaseUsageReport(0, "2026-12", 1));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateOverageOrders("2026-12-01", "2026-12-05T02:00:00Z");
		_generateOverageOrders("2026-12-01", "2027-01-20T00:00:00Z");
		_generateOverageOrders("2027-01-01", "2027-01-04T23:59:59.999Z");

		_verifyNoOverageOrder();

		_generateOverageOrders("2027-01-01", "2027-01-05T00:00:00Z");

		_verifyPatchCommerceOrderId(_ORDER_ID, 1);
	}

	@ExtendWith(OutputCaptureExtension.class)
	@Test
	public void testGenerateOverageOrdersOfAQuarterWarnsAboutMissingMonths(
			CapturedOutput capturedOutput)
		throws Exception {

		UsageReport usageReport = _createDatabaseUsageReport(0, "2026-10", 1);

		_setUpQuarterlyUsageReports(
			usageReport, _createDatabaseUsageReport(0, "2026-11", 2, 0));

		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateQuarterlyOverageOrders();

		_verifyAddOverageOrder(
			_contract, _QUARTERLY_EXTERNAL_REFERENCE_CODE,
			"Usage Overage 2026-Q4 PRJCT-001", usageReport);

		String output = capturedOutput.toString();

		Assertions.assertTrue(
			output.contains(
				StringBundler.concat(
					"The overage order for project ",
					_PROJECT_EXTERNAL_REFERENCE_CODE,
					" for 2026-Q4 has no usage reports for months ",
					"[2026-12]")));
	}

	@Test
	public void testGenerateOverageOrdersSeparatesTheQuartersOfTwoYears()
		throws Exception {

		UsageReport usageReport1 = _createDatabaseUsageReport(0, "2026-12", 1);
		UsageReport usageReport2 = _createDatabaseUsageReport(0, "2027-01", 2);

		_setUpUsageReports(usageReport1, usageReport2);

		_setUpAddOverageOrder("OVERAGE_PRJCT_001_2027_Q1", 56);
		_setUpAddOverageOrder(_QUARTERLY_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_generateOverageOrders("2027-04-01", "2027-04-05T02:00:00Z");

		_verifyAddOverageOrder(
			_contract, _QUARTERLY_EXTERNAL_REFERENCE_CODE,
			"Usage Overage 2026-Q4 PRJCT-001", usageReport1);
		_verifyAddOverageOrder(
			_contract, "OVERAGE_PRJCT_001_2027_Q1",
			"Usage Overage 2027-Q1 PRJCT-001", usageReport2);
	}

	@Test
	public void testGenerateOverageOrdersSkipsGroupWithRepeatedSku()
		throws Exception {

		_setUpProject(_OTHER_PROJECT_EXTERNAL_REFERENCE_CODE);

		_setUpUsageReports(
			_createUsageReport(
				0, 1, _OTHER_PROJECT_EXTERNAL_REFERENCE_CODE, _OTHER_PROJECT_ID,
				_SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			_createUsageReport(
				0, 2, _OTHER_PROJECT_EXTERNAL_REFERENCE_CODE, _OTHER_PROJECT_ID,
				_SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			_createUsageReport(
				0, 3, _PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ID,
				_SKU_EXTERNAL_REFERENCE_CODE_EVENTS));

		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).addOverageOrder(
			Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.eq(_OTHER_EXTERNAL_REFERENCE_CODE), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 3
		);

		Mockito.verify(
			_usageReportService, Mockito.times(1)
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testGenerateOverageOrdersSkipsUsageReportWithZeroOverageSkuQuantity()
		throws Exception {

		_setUpUsageReports(
			_createUsageReport(0, 1, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			new UsageReport(
				new JSONObject(
				).put(
					"dateFrom", "2026-08-01T00:00:00Z"
				).put(
					"id", 2
				).put(
					"overageQuantity", 400000
				).put(
					"overageSkuQuantity", 0
				).put(
					"productExternalReferenceCode",
					_PRODUCT_EXTERNAL_REFERENCE_CODE
				).put(
					"r_projectToUsageReport_c_projectERC",
					_PROJECT_EXTERNAL_REFERENCE_CODE
				).put(
					"r_projectToUsageReport_c_projectId", _PROJECT_ID
				).put(
					"skuExternalReferenceCode",
					_SKU_EXTERNAL_REFERENCE_CODE_STORAGE
				)));

		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 1
		);

		Mockito.verify(
			_usageReportService, Mockito.times(1)
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testGenerateOverageOrdersSkipsUsageReportWithoutOverageSkuQuantity()
		throws Exception {

		_setUpUsageReports(
			_createUsageReport(0, 1, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			new UsageReport(
				new JSONObject(
				).put(
					"dateFrom", "2026-08-01T00:00:00Z"
				).put(
					"id", 2
				).put(
					"overageQuantity", 400000
				).put(
					"productExternalReferenceCode",
					_PRODUCT_EXTERNAL_REFERENCE_CODE
				).put(
					"r_projectToUsageReport_c_projectERC",
					_PROJECT_EXTERNAL_REFERENCE_CODE
				).put(
					"r_projectToUsageReport_c_projectId", _PROJECT_ID
				).put(
					"skuExternalReferenceCode",
					_SKU_EXTERNAL_REFERENCE_CODE_STORAGE
				)));

		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 1
		);

		Mockito.verify(
			_usageReportService, Mockito.times(1)
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testGenerateOverageOrdersSkipsWhileAnotherGenerationIsInProgress()
		throws Exception {

		AtomicBoolean generating = (AtomicBoolean)ReflectionTestUtils.getField(
			_overageOrderGenerator, "_generating");

		generating.set(true);

		Assertions.assertFalse(
			_overageOrderGenerator.generateOverageOrders(
				_END_INSTANT, _YEAR_MONTH));

		Mockito.verifyNoInteractions(_usageReportService);
	}

	@ExtendWith(OutputCaptureExtension.class)
	@Test
	public void testGenerateOverageOrdersUsesFirstContractByUsageReportId(
			CapturedOutput capturedOutput)
		throws Exception {

		_testGenerateOverageOrdersContract(
			_contract,
			_createUsageReport(
				_OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE, 2,
				_SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			_createUsageReport(
				_CONTRACT_EXTERNAL_REFERENCE_CODE, 1,
				_SKU_EXTERNAL_REFERENCE_CODE_STORAGE));

		String output = capturedOutput.toString();

		Assertions.assertTrue(
			output.contains(
				StringBundler.concat(
					"The usage reports of project ",
					_PROJECT_EXTERNAL_REFERENCE_CODE,
					" for 2026-Q3 have different contracts [",
					_CONTRACT_EXTERNAL_REFERENCE_CODE, ", ",
					_OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE, "]")));
	}

	@Test
	public void testGenerateOverageOrdersUsesNoContractWhenNoUsageReportHasOne()
		throws Exception {

		_testGenerateOverageOrdersContract(
			null,
			_createUsageReport(null, 1, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			_createUsageReport(null, 2, _SKU_EXTERNAL_REFERENCE_CODE_STORAGE));
	}

	@Test
	public void testGenerateOverageOrdersUsesTheContractOfALaterUsageReport()
		throws Exception {

		_testGenerateOverageOrdersContract(
			_contract,
			_createUsageReport(null, 1, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			_createUsageReport(
				_CONTRACT_EXTERNAL_REFERENCE_CODE, 2,
				_SKU_EXTERNAL_REFERENCE_CODE_STORAGE));
	}

	private UsageReport _createDatabaseUsageReport(
		long commerceOrderId, String yearMonth, long id) {

		return _createDatabaseUsageReport(commerceOrderId, yearMonth, id, 1);
	}

	private UsageReport _createDatabaseUsageReport(
		long commerceOrderId, String yearMonth, long id, int overageQuantity) {

		return _createUsageReport(
			commerceOrderId, _CONTRACT_EXTERNAL_REFERENCE_CODE, overageQuantity,
			_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE, id,
			_PRODUCT_EXTERNAL_REFERENCE_CODE,
			_SKU_EXTERNAL_REFERENCE_CODE_DATABASE, yearMonth);
	}

	private UsageReport _createExperienceUsageReport(
		long commerceOrderId, long id, double overageQuantity,
		String usageDefinitionExternalReferenceCode, String yearMonth) {

		return _createUsageReport(
			commerceOrderId, _CONTRACT_EXTERNAL_REFERENCE_CODE, overageQuantity,
			usageDefinitionExternalReferenceCode, id,
			"salesforce-product-liferay-saas-experience",
			"SKU-" + usageDefinitionExternalReferenceCode, yearMonth);
	}

	private UsageDefinition _createUsageDefinition(
		String externalReferenceCode) {

		return new UsageDefinition(
			new JSONObject(
			).put(
				"externalReferenceCode", externalReferenceCode
			).put(
				"id", 1
			).put(
				"unit", "GiB"
			));
	}

	private UsageReport _createUsageReport(
		long commerceOrderId, long id, String skuExternalReferenceCode) {

		return _createUsageReport(
			commerceOrderId, id, _PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ID,
			skuExternalReferenceCode);
	}

	private UsageReport _createUsageReport(
		long commerceOrderId, long id, String projectExternalReferenceCode,
		long projectId, String skuExternalReferenceCode) {

		return _createUsageReport(
			commerceOrderId, "2026-08-01T00:00:00Z", id,
			projectExternalReferenceCode, projectId, skuExternalReferenceCode);
	}

	private UsageReport _createUsageReport(
		long commerceOrderId, String contractExternalReferenceCode,
		double overageQuantity, String usageDefinitionExternalReferenceCode,
		long id, String productExternalReferenceCode,
		String skuExternalReferenceCode, String yearMonth) {

		return new UsageReport(
			new JSONObject(
			).put(
				"accountExternalReferenceCode", _ACCOUNT_EXTERNAL_REFERENCE_CODE
			).put(
				"commerceOrderId", commerceOrderId
			).put(
				"contractExternalReferenceCode", contractExternalReferenceCode
			).put(
				"dateFrom", yearMonth + "-01T00:00:00Z"
			).put(
				"id", id
			).put(
				"overageQuantity", overageQuantity
			).put(
				"overageSkuQuantity", overageQuantity
			).put(
				"productExternalReferenceCode", productExternalReferenceCode
			).put(
				"r_projectToUsageReport_c_projectERC",
				_PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"r_projectToUsageReport_c_projectId", _PROJECT_ID
			).put(
				"r_usageDefinitionToUsageReport_c_usageDefinitionERC",
				usageDefinitionExternalReferenceCode
			).put(
				"skuExternalReferenceCode", skuExternalReferenceCode
			));
	}

	private UsageReport _createUsageReport(
		long commerceOrderId, String dateFrom, long id,
		String projectExternalReferenceCode, long projectId,
		String skuExternalReferenceCode) {

		return _createUsageReport(
			commerceOrderId, _CONTRACT_EXTERNAL_REFERENCE_CODE, dateFrom, id,
			projectExternalReferenceCode, projectId, skuExternalReferenceCode);
	}

	private UsageReport _createUsageReport(
		long commerceOrderId, String contractExternalReferenceCode,
		String dateFrom, long id, String projectExternalReferenceCode,
		long projectId, String skuExternalReferenceCode) {

		return new UsageReport(
			new JSONObject(
			).put(
				"accountExternalReferenceCode", _ACCOUNT_EXTERNAL_REFERENCE_CODE
			).put(
				"commerceOrderId", commerceOrderId
			).put(
				"contractExternalReferenceCode", contractExternalReferenceCode
			).put(
				"dateFrom", dateFrom
			).put(
				"id", id
			).put(
				"overageQuantity", 400000
			).put(
				"overageSkuQuantity", 2
			).put(
				"productExternalReferenceCode", _PRODUCT_EXTERNAL_REFERENCE_CODE
			).put(
				"r_projectToUsageReport_c_projectERC",
				projectExternalReferenceCode
			).put(
				"r_projectToUsageReport_c_projectId", projectId
			).put(
				"r_usageDefinitionToUsageReport_c_usageDefinitionERC",
				_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_EVENTS
			).put(
				"skuExternalReferenceCode", skuExternalReferenceCode
			));
	}

	private UsageReport _createUsageReport(
		String contractExternalReferenceCode, long id,
		String skuExternalReferenceCode) {

		return _createUsageReport(
			0, contractExternalReferenceCode, "2026-08-01T00:00:00Z", id,
			_PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ID,
			skuExternalReferenceCode);
	}

	private void _generateOverageOrders(String endDate, String instantString)
		throws Exception {

		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_clock",
			Clock.fixed(Instant.parse(instantString), ZoneOffset.UTC));

		YearMonth yearMonth = YearMonth.parse(endDate.substring(0, 7));

		_overageOrderGenerator.generateOverageOrders(
			Instant.parse(endDate + "T00:00:00Z"), yearMonth.minusMonths(1));
	}

	private void _generateQuarterlyOverageOrders() throws Exception {
		_generateOverageOrders("2027-01-01", "2027-01-05T02:00:00Z");
	}

	private void _setUpAddOverageOrder(String externalReferenceCode, long id)
		throws Exception {

		Order order = new Order();

		order.setId(id);

		Mockito.when(
			_commerceOrderService.addOverageOrder(
				Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.eq(externalReferenceCode), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any())
		).thenReturn(
			order
		);
	}

	private void _setUpCurrencyCode(Contract contract, String currencyCode)
		throws Exception {

		Mockito.when(
			_commerceOrderService.fetchContractCurrencyCode(contract)
		).thenReturn(
			currencyCode
		);
	}

	private void _setUpOrder(
			String externalReferenceCode, long id, int orderStatus)
		throws Exception {

		Order order = new Order();

		order.setId(id);
		order.setOrderStatus(orderStatus);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				externalReferenceCode)
		).thenReturn(
			order
		);
	}

	private Contract _setUpOtherContract() throws Exception {
		Contract contract = new Contract(
			new JSONObject(
			).put(
				"externalReferenceCode", _OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE
			).put(
				"id", 12
			));

		Mockito.when(
			_contractService.fetchContractByExternalReferenceCode(
				_OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			contract
		);

		return contract;
	}

	private void _setUpProject(String externalReferenceCode) throws Exception {
		_project = new Project(
			new JSONObject(
			).put(
				"externalReferenceCode", externalReferenceCode
			));

		Mockito.when(
			_projectService.fetchProject(externalReferenceCode)
		).thenReturn(
			_project
		);
	}

	private void _setUpQuarterlyUsageReports(UsageReport... usageReports)
		throws Exception {

		Mockito.when(
			_usageReportService.getUsageReports(
				Mockito.startsWith("reviewStatus eq 'readyForReview'"))
		).thenReturn(
			Arrays.asList(usageReports)
		);

		Mockito.when(
			_usageReportService.getUsageReports(
				"r_projectToUsageReport_c_projectId eq '22' and dateFrom ge " +
					"2026-10-01T00:00:00Z and dateFrom lt 2027-01-01T00:00:00Z")
		).thenReturn(
			Arrays.asList(usageReports)
		);
	}

	private void _setUpUsageDefinitions() throws Exception {
		Mockito.when(
			_usageDefinitionService.getUsageDefinitions()
		).thenReturn(
			Arrays.asList(
				_createUsageDefinition(
					_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE),
				_createUsageDefinition(
					_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_LOGS))
		);
	}

	private void _setUpUsageReports(UsageReport... usageReports)
		throws Exception {

		Mockito.when(
			_usageReportService.getUsageReports(Mockito.anyString())
		).thenReturn(
			Arrays.asList(usageReports)
		);
	}

	private void _testGenerateOverageOrdersContract(
			Contract expectedContract, UsageReport... usageReports)
		throws Exception {

		_setUpUsageReports(usageReports);

		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.eq(_account), Mockito.eq(expectedContract), Mockito.any(),
			Mockito.eq(_EXTERNAL_REFERENCE_CODE),
			Mockito.eq("Usage Overage 2026-Q3 PRJCT-001"), Mockito.any(),
			Mockito.eq(_project), Mockito.eq(Arrays.asList(usageReports))
		);
	}

	private void _verifyAddOverageOrder(
			Contract expectedContract, String expectedExternalReferenceCode,
			String expectedName, UsageReport... expectedUsageReports)
		throws Exception {

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.eq(_account), Mockito.eq(expectedContract), Mockito.any(),
			Mockito.eq(expectedExternalReferenceCode), Mockito.eq(expectedName),
			Mockito.any(), Mockito.eq(_project),
			Mockito.eq(Arrays.asList(expectedUsageReports))
		);
	}

	private void _verifyContractCurrencyCode(
			String expectedContractCurrencyCode)
		throws Exception {

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.eq(_account), Mockito.eq(_contract),
			Mockito.eq(expectedContractCurrencyCode),
			Mockito.eq(_QUARTERLY_EXTERNAL_REFERENCE_CODE), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	private void _verifyNoOverageOrder() throws Exception {
		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).addOverageOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_usageReportService, Mockito.never()
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	private void _verifyOverageTotals(String expectedOverageTotals)
		throws Exception {

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.eq(_QUARTERLY_EXTERNAL_REFERENCE_CODE), Mockito.any(),
			Mockito.eq(expectedOverageTotals), Mockito.any(), Mockito.any()
		);
	}

	private void _verifyPatchCommerceOrderId(
			long commerceOrderId, long usageReportId)
		throws Exception {

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			commerceOrderId, usageReportId
		);

		Mockito.verify(
			_usageReportService, Mockito.times(1)
		).patchCommerceOrderId(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	private static final String _ACCOUNT_EXTERNAL_REFERENCE_CODE = "ACCNT-001";

	private static final String _CONTRACT_EXTERNAL_REFERENCE_CODE =
		"C_CONTRACT_001";

	private static final Instant _END_INSTANT = Instant.parse(
		"2026-10-01T00:00:00Z");

	private static final String _EXTERNAL_REFERENCE_CODE =
		"OVERAGE_PRJCT_001_2026_Q3";

	private static final String _LOWER_CASE_PROJECT_EXTERNAL_REFERENCE_CODE =
		"prjct-002";

	private static final long _ORDER_ID = 55;

	private static final String _OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE =
		"C_CONTRACT_002";

	private static final String _OTHER_EXTERNAL_REFERENCE_CODE =
		"OVERAGE_PRJCT_002_2026_Q3";

	private static final String _OTHER_PROJECT_EXTERNAL_REFERENCE_CODE =
		"PRJCT-002";

	private static final long _OTHER_PROJECT_ID = 23;

	private static final String _PRODUCT_EXTERNAL_REFERENCE_CODE =
		"PRDCT-DATA-PLATFORM";

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PRJCT-001";

	private static final long _PROJECT_ID = 22;

	private static final String _QUARTERLY_EXTERNAL_REFERENCE_CODE =
		"OVERAGE_PRJCT_001_2026_Q4";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_DATABASE =
		"01tVO00000QiCQ2YAN";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_EVENTS =
		"PRDCT-DATA-PLATFORM-EVENTS-OVERAGE-BUCKET";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_LOGS =
		"01tVO00000QiCQ4YAN";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_STORAGE =
		"PRDCT-DATA-PLATFORM-STORAGE-OVERAGE-BUCKET";

	private static final String
		_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_DATABASE =
			"experience-database-monthly";

	private static final String
		_USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_EVENTS = "events-monthly";

	private static final String _USAGE_DEFINITION_EXTERNAL_REFERENCE_CODE_LOGS =
		"experience-logs-monthly";

	private static final YearMonth _YEAR_MONTH = YearMonth.of(2026, 8);

	private final Account _account = new Account();
	private final AccountService _accountService = Mockito.mock(
		AccountService.class);
	private final CommerceOrderService _commerceOrderService = Mockito.mock(
		CommerceOrderService.class);
	private final Contract _contract = new Contract(
		new JSONObject(
		).put(
			"externalReferenceCode", _CONTRACT_EXTERNAL_REFERENCE_CODE
		).put(
			"id", 11
		));
	private final ContractService _contractService = Mockito.mock(
		ContractService.class);
	private OverageOrderGenerator _overageOrderGenerator;
	private Project _project;
	private final ProjectService _projectService = Mockito.mock(
		ProjectService.class);
	private final UsageDefinitionService _usageDefinitionService = Mockito.mock(
		UsageDefinitionService.class);
	private final UsageReportService _usageReportService = Mockito.mock(
		UsageReportService.class);

}