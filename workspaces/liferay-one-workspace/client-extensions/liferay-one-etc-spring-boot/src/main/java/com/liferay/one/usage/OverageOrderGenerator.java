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
import com.liferay.portal.kernel.util.Validator;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Drew Brokke
 */
@Component
public class OverageOrderGenerator {

	public boolean acquireLock() {
		return _generating.compareAndSet(false, true);
	}

	public boolean generateOverageOrders(
			Instant endInstant, YearMonth yearMonth)
		throws Exception {

		if (!acquireLock()) {
			if (_log.isInfoEnabled()) {
				_log.info(
					"Skipping overage order generation because another " +
						"generation is in progress");
			}

			return false;
		}

		try {
			_generateOverageOrders(endInstant, yearMonth);
		}
		finally {
			releaseLock();
		}

		return true;
	}

	public void releaseLock() {
		_generating.set(false);
	}

	private Contract _fetchContract(List<UsageReport> usageReports)
		throws Exception {

		List<UsageReport> sortedUsageReports = new ArrayList<>(usageReports);

		sortedUsageReports.sort(
			Comparator.comparingLong(UsageReport::getUsageReportId));

		Set<String> contractExternalReferenceCodes = new LinkedHashSet<>();

		for (UsageReport usageReport : sortedUsageReports) {
			String contractExternalReferenceCode =
				usageReport.getContractExternalReferenceCode();

			if (Validator.isNull(contractExternalReferenceCode)) {
				continue;
			}

			contractExternalReferenceCodes.add(contractExternalReferenceCode);
		}

		if ((contractExternalReferenceCodes.size() > 1) &&
			_log.isWarnEnabled()) {

			UsageReport usageReport = sortedUsageReports.get(0);

			_log.warn(
				StringBundler.concat(
					"The usage reports of project ",
					usageReport.getProjectExternalReferenceCode(),
					" and product ",
					usageReport.getProductExternalReferenceCode(), " for ",
					_getYearMonth(usageReport), " have different contracts ",
					contractExternalReferenceCodes, ". The overage order uses ",
					"the first contract that exists."));
		}

		for (String contractExternalReferenceCode :
				contractExternalReferenceCodes) {

			Contract contract =
				_contractService.fetchContractByExternalReferenceCode(
					contractExternalReferenceCode);

			if (contract != null) {
				return contract;
			}
		}

		return null;
	}

	private boolean _generateOverageOrder(List<UsageReport> usageReports)
		throws Exception {

		UsageReport usageReport = usageReports.get(0);

		YearMonth yearMonth = _getYearMonth(usageReport);

		Set<String> repeatedSkuExternalReferenceCodes =
			_getRepeatedSkuExternalReferenceCodes(usageReports);

		if (!repeatedSkuExternalReferenceCodes.isEmpty()) {
			_log.error(
				StringBundler.concat(
					"Unable to generate the overage order for project ",
					usageReport.getProjectExternalReferenceCode(),
					" and product ",
					usageReport.getProductExternalReferenceCode(), " for ",
					yearMonth, " because more than one usage report has SKUs ",
					repeatedSkuExternalReferenceCodes));

			return false;
		}

		Project project = _projectService.fetchProject(
			usageReport.getProjectExternalReferenceCode());

		if (project == null) {
			_log.error(
				"Unable to find project " +
					usageReport.getProjectExternalReferenceCode());

			return false;
		}

		Account account = _accountService.fetchAccountByExternalReferenceCode(
			usageReport.getAccountExternalReferenceCode());

		if (account == null) {
			_log.error(
				"Unable to find account " +
					usageReport.getAccountExternalReferenceCode());

			return false;
		}

		Product product = _commerceProductService.fetchProduct(
			usageReport.getProductExternalReferenceCode());

		if (product == null) {
			_log.error(
				"Unable to find product " +
					usageReport.getProductExternalReferenceCode());

			return false;
		}

		Contract contract = _fetchContract(usageReports);

		String externalReferenceCode =
			UsageReportGenerator.getExternalReferenceCode(
				String.valueOf(product.getProductId()),
				project.getExternalReferenceCode(), yearMonth);

		Order order = _commerceOrderService.addOverageOrder(
			account, contract,
			_EXTERNAL_REFERENCE_CODE_PREFIX + externalReferenceCode, project,
			usageReports);

		if (order == null) {
			return false;
		}

		for (UsageReport curUsageReport : usageReports) {
			_usageReportService.patchCommerceOrderId(
				order.getId(), curUsageReport.getUsageReportId());
		}

		return true;
	}

	private void _generateOverageOrders(Instant endInstant, YearMonth yearMonth)
		throws Exception {

		List<UsageReport> usageReports = _usageReportService.getUsageReports(
			StringBundler.concat(
				"reviewStatus eq '",
				UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
				"' and dateFrom lt ", endInstant));

		int skippedCount = 0;
		Map<String, List<UsageReport>> usageReportsMap = new LinkedHashMap<>();

		for (UsageReport usageReport : usageReports) {
			Double overageQuantity = usageReport.getOverageQuantity();

			if ((usageReport.getCommerceOrderId() != 0) ||
				(overageQuantity == null) || (overageQuantity <= 0)) {

				continue;
			}

			if (!_isOrderable(usageReport)) {
				skippedCount++;

				continue;
			}

			String key = StringBundler.concat(
				usageReport.getProjectId(), "_",
				usageReport.getProductExternalReferenceCode(), "_",
				_getYearMonth(usageReport));

			List<UsageReport> groupUsageReports =
				usageReportsMap.computeIfAbsent(
					key, curKey -> new ArrayList<>());

			groupUsageReports.add(usageReport);
		}

		int generatedCount = 0;

		for (List<UsageReport> groupUsageReports : usageReportsMap.values()) {
			try {
				if (_generateOverageOrder(groupUsageReports)) {
					generatedCount++;
				}
			}
			catch (Exception exception) {
				UsageReport usageReport = groupUsageReports.get(0);

				_log.error(
					StringBundler.concat(
						"Unable to generate the overage order for project ",
						usageReport.getProjectExternalReferenceCode(),
						" and product ",
						usageReport.getProductExternalReferenceCode(), " for ",
						_getYearMonth(usageReport)),
					exception);
			}
		}

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Generated ", generatedCount, " of ",
					usageReportsMap.size(), " overage orders for ", yearMonth,
					". Skipped ", skippedCount,
					" usage reports with overage and no order."));
		}
	}

	private Set<String> _getRepeatedSkuExternalReferenceCodes(
		List<UsageReport> usageReports) {

		Set<String> repeatedSkuExternalReferenceCodes = new TreeSet<>();

		Set<String> skuExternalReferenceCodes = new HashSet<>();

		for (UsageReport usageReport : usageReports) {
			String skuExternalReferenceCode =
				usageReport.getSkuExternalReferenceCode();

			if (skuExternalReferenceCodes.add(skuExternalReferenceCode)) {
				continue;
			}

			repeatedSkuExternalReferenceCodes.add(skuExternalReferenceCode);
		}

		return repeatedSkuExternalReferenceCodes;
	}

	private YearMonth _getYearMonth(UsageReport usageReport) {
		Instant dateFromInstant = usageReport.getDateFromInstant();

		return YearMonth.from(dateFromInstant.atZone(ZoneOffset.UTC));
	}

	private boolean _isOrderable(UsageReport usageReport) {
		if (usageReport.getDateFromInstant() == null) {
			_log.error(
				StringBundler.concat(
					"Unable to create an overage order item for usage report ",
					usageReport.getExternalReferenceCode(),
					" because it has no start date"));

			return false;
		}

		if (Validator.isNull(usageReport.getSkuExternalReferenceCode())) {
			_log.error(
				StringBundler.concat(
					"Unable to create an overage order item for usage report ",
					usageReport.getExternalReferenceCode(),
					" because it has no overage SKU"));

			return false;
		}

		Double overageSkuQuantity = usageReport.getOverageSkuQuantity();

		if ((overageSkuQuantity == null) || (overageSkuQuantity <= 0)) {
			_log.error(
				StringBundler.concat(
					"Unable to create an overage order item for usage report ",
					usageReport.getExternalReferenceCode(),
					" because it has no overage SKU quantity"));

			return false;
		}

		return true;
	}

	private static final String _EXTERNAL_REFERENCE_CODE_PREFIX = "OVERAGE_";

	private static final Log _log = LogFactory.getLog(
		OverageOrderGenerator.class);

	@Autowired
	private AccountService _accountService;

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private ContractService _contractService;

	private final AtomicBoolean _generating = new AtomicBoolean();

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private UsageReportService _usageReportService;

}