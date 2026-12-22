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
import com.liferay.one.util.OverageOrderUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.Validator;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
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

	public static final int QUARTERLY_ORDER_DAY_OF_MONTH = 5;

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

	private Contract _fetchContract(
			String groupName, List<UsageReport> usageReports)
		throws Exception {

		List<UsageReport> sortedUsageReports = new ArrayList<>(usageReports);

		sortedUsageReports.sort(
			Comparator.comparing(
				UsageReport::getDateFromInstant
			).thenComparingLong(
				UsageReport::getUsageReportId
			));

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

			_log.warn(
				StringBundler.concat(
					"The usage reports of ", groupName,
					" have different contracts ",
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

	private boolean _generateOverageOrder(
			String groupName, Map<String, String> units,
			List<UsageReport> usageReports)
		throws Exception {

		UsageReport usageReport = usageReports.get(0);

		Set<String> repeatedSkuExternalReferenceCodes =
			_getRepeatedSkuExternalReferenceCodes(usageReports);

		if (!repeatedSkuExternalReferenceCodes.isEmpty()) {
			_log.error(
				StringBundler.concat(
					"Unable to generate the overage order for ", groupName,
					" because more than one usage report of a month has SKUs ",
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

		String period = _getPeriod(usageReport);

		String externalReferenceCode = StringBundler.concat(
			_EXTERNAL_REFERENCE_CODE_PREFIX,
			UsageReportGenerator.toExternalReferenceCodeSegment(
				project.getExternalReferenceCode()),
			"_", UsageReportGenerator.toExternalReferenceCodeSegment(period));

		List<UsageReport> orderUsageReports = new ArrayList<>(usageReports);

		List<UsageReport> quarterUsageReports = _getQuarterUsageReports(
			usageReport);

		for (UsageReport quarterUsageReport : quarterUsageReports) {
			if (quarterUsageReport.getCommerceOrderId() == 0) {
				continue;
			}

			orderUsageReports.add(quarterUsageReport);
		}

		if (_hasOtherOrder(
				externalReferenceCode, groupName, orderUsageReports) ||
			_hasDifferentCurrencies(groupName, orderUsageReports)) {

			return false;
		}

		_warnMissingYearMonths(groupName, quarterUsageReports, usageReport);

		Order order = _commerceOrderService.addOverageOrder(
			account, _fetchContract(groupName, orderUsageReports),
			externalReferenceCode,
			OverageOrderUtil.getOrderName(
				period, project.getExternalReferenceCode()),
			OverageOrderUtil.getOverageTotals(units, orderUsageReports),
			project, usageReports);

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

			if (!_isQuarterOrderable(endInstant, usageReport)) {
				continue;
			}

			List<UsageReport> groupUsageReports =
				usageReportsMap.computeIfAbsent(
					StringBundler.concat(
						"project ",
						usageReport.getProjectExternalReferenceCode(), " for ",
						_getPeriod(usageReport)),
					groupName -> new ArrayList<>());

			groupUsageReports.add(usageReport);
		}

		int generatedCount = 0;

		Map<String, String> units = new HashMap<>();

		if (!usageReportsMap.isEmpty()) {
			for (UsageDefinition usageDefinition :
					_usageDefinitionService.getUsageDefinitions()) {

				units.put(
					usageDefinition.getExternalReferenceCode(),
					usageDefinition.getUnit());
			}
		}

		for (Map.Entry<String, List<UsageReport>> entry :
				usageReportsMap.entrySet()) {

			try {
				if (_generateOverageOrder(
						entry.getKey(), units, entry.getValue())) {

					generatedCount++;
				}
			}
			catch (Exception exception) {
				_log.error(
					"Unable to generate the overage order for " +
						entry.getKey(),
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

	private YearMonth _getFirstYearMonth(UsageReport usageReport) {
		YearMonth yearMonth = _getYearMonth(usageReport);

		Month month = yearMonth.getMonth();

		return YearMonth.of(yearMonth.getYear(), month.firstMonthOfQuarter());
	}

	private Instant _getInstant(int dayOfMonth, YearMonth yearMonth) {
		LocalDate localDate = yearMonth.atDay(dayOfMonth);

		return localDate.atStartOfDay(
			ZoneOffset.UTC
		).toInstant();
	}

	private String _getPeriod(UsageReport usageReport) {
		YearMonth yearMonth = _getYearMonth(usageReport);

		return yearMonth.format(_quarterDateTimeFormatter);
	}

	private List<UsageReport> _getQuarterUsageReports(UsageReport usageReport)
		throws Exception {

		YearMonth firstYearMonth = _getFirstYearMonth(usageReport);

		return _usageReportService.getUsageReports(
			StringBundler.concat(
				"r_projectToUsageReport_c_projectId eq '",
				usageReport.getProjectId(), "' and dateFrom ge ",
				_getInstant(1, firstYearMonth), " and dateFrom lt ",
				_getInstant(1, firstYearMonth.plusMonths(3))));
	}

	private Set<String> _getRepeatedSkuExternalReferenceCodes(
		List<UsageReport> usageReports) {

		Set<String> repeatedSkuExternalReferenceCodes = new TreeSet<>();

		Set<String> skuExternalReferenceCodes = new HashSet<>();

		for (UsageReport usageReport : usageReports) {
			String skuExternalReferenceCode =
				usageReport.getSkuExternalReferenceCode();

			if (skuExternalReferenceCodes.add(
					_getYearMonth(usageReport) + skuExternalReferenceCode)) {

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

	private boolean _hasDifferentCurrencies(
			String groupName, List<UsageReport> usageReports)
		throws Exception {

		Set<String> contractExternalReferenceCodes = new TreeSet<>();

		for (UsageReport usageReport : usageReports) {
			String contractExternalReferenceCode =
				usageReport.getContractExternalReferenceCode();

			if (Validator.isNull(contractExternalReferenceCode)) {
				continue;
			}

			contractExternalReferenceCodes.add(contractExternalReferenceCode);
		}

		if (contractExternalReferenceCodes.size() <= 1) {
			return false;
		}

		Map<String, String> currencyCodes = new TreeMap<>();

		for (String contractExternalReferenceCode :
				contractExternalReferenceCodes) {

			String currencyCode =
				_commerceOrderService.fetchContractCurrencyCode(
					_contractService.fetchContractByExternalReferenceCode(
						contractExternalReferenceCode));

			if (currencyCode == null) {
				continue;
			}

			currencyCodes.put(contractExternalReferenceCode, currencyCode);
		}

		Set<String> distinctCurrencyCodes = new HashSet<>(
			currencyCodes.values());

		if (distinctCurrencyCodes.size() <= 1) {
			return false;
		}

		_log.error(
			StringBundler.concat(
				"Unable to generate the overage order for ", groupName,
				" because its contracts have different currencies ",
				currencyCodes));

		return true;
	}

	private boolean _hasOtherOrder(
			String externalReferenceCode, String groupName,
			List<UsageReport> usageReports)
		throws Exception {

		Set<Long> commerceOrderIds = new TreeSet<>();

		for (UsageReport usageReport : usageReports) {
			if (usageReport.getCommerceOrderId() == 0) {
				continue;
			}

			commerceOrderIds.add(usageReport.getCommerceOrderId());
		}

		if (commerceOrderIds.isEmpty()) {
			return false;
		}

		Order order = _commerceOrderService.fetchOrderByExternalReferenceCode(
			externalReferenceCode);

		if ((order != null) &&
			Objects.equals(
				order.getOrderStatus(),
				CommerceOrderConstants.ORDER_STATUS_PENDING)) {

			commerceOrderIds.remove(order.getId());
		}

		if (commerceOrderIds.isEmpty()) {
			return false;
		}

		_log.error(
			StringBundler.concat(
				"Unable to generate the overage order for ", groupName,
				" because its usage reports already have orders ",
				commerceOrderIds));

		return true;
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

	private boolean _isQuarterOrderable(
		Instant endInstant, UsageReport usageReport) {

		YearMonth nextYearMonth = _getFirstYearMonth(
			usageReport
		).plusMonths(
			3
		);

		if (endInstant.isBefore(_getInstant(1, nextYearMonth))) {
			return false;
		}

		Instant instant = _clock.instant();

		return !instant.isBefore(
			_getInstant(QUARTERLY_ORDER_DAY_OF_MONTH, nextYearMonth));
	}

	private void _warnMissingYearMonths(
		String groupName, List<UsageReport> quarterUsageReports,
		UsageReport usageReport) {

		Set<YearMonth> missingYearMonths = new TreeSet<>();

		YearMonth firstYearMonth = _getFirstYearMonth(usageReport);

		for (int i = 0; i < 3; i++) {
			missingYearMonths.add(firstYearMonth.plusMonths(i));
		}

		for (UsageReport quarterUsageReport : quarterUsageReports) {
			missingYearMonths.remove(_getYearMonth(quarterUsageReport));
		}

		if (missingYearMonths.isEmpty() || !_log.isWarnEnabled()) {
			return;
		}

		_log.warn(
			StringBundler.concat(
				"The overage order for ", groupName,
				" has no usage reports for months ", missingYearMonths));
	}

	private static final String _EXTERNAL_REFERENCE_CODE_PREFIX = "OVERAGE_";

	private static final Log _log = LogFactory.getLog(
		OverageOrderGenerator.class);

	private static final DateTimeFormatter _quarterDateTimeFormatter =
		DateTimeFormatter.ofPattern("yyyy-'Q'Q");

	@Autowired
	private AccountService _accountService;

	private final Clock _clock = Clock.systemUTC();

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private ContractService _contractService;

	private final AtomicBoolean _generating = new AtomicBoolean();

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private UsageDefinitionService _usageDefinitionService;

	@Autowired
	private UsageReportService _usageReportService;

}