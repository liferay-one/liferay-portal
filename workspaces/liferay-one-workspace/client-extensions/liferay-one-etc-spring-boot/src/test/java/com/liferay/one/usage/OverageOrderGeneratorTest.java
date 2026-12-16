/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.usage;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Project;
import com.liferay.one.model.UsageReport;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.ContractService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.UsageReportService;
import com.liferay.petra.string.StringBundler;

import java.time.Instant;
import java.time.YearMonth;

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
			_overageOrderGenerator, "_commerceOrderService",
			_commerceOrderService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_contractService", _contractService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_projectService", _projectService);
		ReflectionTestUtils.setField(
			_overageOrderGenerator, "_usageReportService", _usageReportService);

		Mockito.when(
			_accountService.fetchAccountByExternalReferenceCode(
				_ACCOUNT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_account
		);

		Product product = new Product();

		product.setProductId(_PRODUCT_ID);

		Mockito.when(
			_commerceProductService.fetchProduct(
				_PRODUCT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			product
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
			usageReport1, _createUsageReport(0, 3, null),
			_createUsageReport(1, 4, _SKU_EXTERNAL_REFERENCE_CODE_TRAFFIC),
			usageReport2);

		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).getUsageReports(
			"reviewStatus eq 'readyForReview' and dateFrom lt " +
				"2026-09-01T00:00:00Z"
		);

		ArgumentCaptor<List<UsageReport>> argumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderService
		).addOverageOrder(
			Mockito.eq(_account), Mockito.eq(_contract),
			Mockito.eq(_EXTERNAL_REFERENCE_CODE), Mockito.any(Project.class),
			argumentCaptor.capture()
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
				Mockito.any(), Mockito.any(),
				Mockito.eq(_OTHER_EXTERNAL_REFERENCE_CODE), Mockito.any(),
				Mockito.any())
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
	public void testGenerateOverageOrdersKeysEachOrderByTheMonthOfItsUsageReports()
		throws Exception {

		_setUpUsageReports(
			_createUsageReport(
				0, "2026-07-01T00:00:00Z", 1, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_ID, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS),
			_createUsageReport(
				0, "2026-08-01T00:00:00Z", 2, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_ID, _SKU_EXTERNAL_REFERENCE_CODE_EVENTS));

		_setUpAddOverageOrder("OVERAGE_PRJCT_001_44_2026_07", 54);
		_setUpAddOverageOrder(_EXTERNAL_REFERENCE_CODE, _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			54, 1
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
			Mockito.any(), Mockito.any(), Mockito.eq(_EXTERNAL_REFERENCE_CODE),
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

		_setUpAddOverageOrder("OVERAGE_PRJCT_002_44_2026_08", _ORDER_ID);

		_overageOrderGenerator.generateOverageOrders(_END_INSTANT, _YEAR_MONTH);

		Mockito.verify(
			_usageReportService
		).patchCommerceOrderId(
			_ORDER_ID, 1
		);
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
			Mockito.any(), Mockito.any(),
			Mockito.eq(_OTHER_EXTERNAL_REFERENCE_CODE), Mockito.any(),
			Mockito.any()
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
					_PROJECT_EXTERNAL_REFERENCE_CODE, " and product ",
					_PRODUCT_EXTERNAL_REFERENCE_CODE, " for ", _YEAR_MONTH,
					" have different contracts [",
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

	private void _setUpAddOverageOrder(String externalReferenceCode, long id)
		throws Exception {

		Order order = new Order();

		order.setId(id);

		Mockito.when(
			_commerceOrderService.addOverageOrder(
				Mockito.any(), Mockito.any(), Mockito.eq(externalReferenceCode),
				Mockito.any(), Mockito.any())
		).thenReturn(
			order
		);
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
			_account, expectedContract, _EXTERNAL_REFERENCE_CODE, _project,
			Arrays.asList(usageReports)
		);
	}

	private static final String _ACCOUNT_EXTERNAL_REFERENCE_CODE = "ACCNT-001";

	private static final String _CONTRACT_EXTERNAL_REFERENCE_CODE =
		"C_CONTRACT_001";

	private static final Instant _END_INSTANT = Instant.parse(
		"2026-09-01T00:00:00Z");

	private static final String _EXTERNAL_REFERENCE_CODE =
		"OVERAGE_PRJCT_001_44_2026_08";

	private static final String _LOWER_CASE_PROJECT_EXTERNAL_REFERENCE_CODE =
		"prjct-002";

	private static final long _ORDER_ID = 55;

	private static final String _OTHER_CONTRACT_EXTERNAL_REFERENCE_CODE =
		"C_CONTRACT_002";

	private static final String _OTHER_EXTERNAL_REFERENCE_CODE =
		"OVERAGE_PRJCT_002_44_2026_08";

	private static final String _OTHER_PROJECT_EXTERNAL_REFERENCE_CODE =
		"PRJCT-002";

	private static final long _OTHER_PROJECT_ID = 23;

	private static final String _PRODUCT_EXTERNAL_REFERENCE_CODE =
		"PRDCT-DATA-PLATFORM";

	private static final long _PRODUCT_ID = 44;

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PRJCT-001";

	private static final long _PROJECT_ID = 22;

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_EVENTS =
		"PRDCT-DATA-PLATFORM-EVENTS-OVERAGE-BUCKET";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_STORAGE =
		"PRDCT-DATA-PLATFORM-STORAGE-OVERAGE-BUCKET";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE_TRAFFIC =
		"PRDCT-DATA-PLATFORM-TRAFFIC-OVERAGE-BUCKET";

	private static final YearMonth _YEAR_MONTH = YearMonth.of(2026, 8);

	private final Account _account = new Account();
	private final AccountService _accountService = Mockito.mock(
		AccountService.class);
	private final CommerceOrderService _commerceOrderService = Mockito.mock(
		CommerceOrderService.class);
	private final CommerceProductService _commerceProductService = Mockito.mock(
		CommerceProductService.class);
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
	private final UsageReportService _usageReportService = Mockito.mock(
		UsageReportService.class);

}