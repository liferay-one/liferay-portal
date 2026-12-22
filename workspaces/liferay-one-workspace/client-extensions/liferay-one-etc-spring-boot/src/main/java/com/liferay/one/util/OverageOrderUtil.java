/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.model.UsageReport;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * @author Drew Brokke
 */
public class OverageOrderUtil {

	public static String getOrderName(
		String period, String projectExternalReferenceCode) {

		String name = StringBundler.concat(
			"Usage Overage ", period, " ", projectExternalReferenceCode);

		return name.substring(0, Math.min(name.length(), 75));
	}

	public static String getOverageTotals(
		Map<String, String> units, List<UsageReport> usageReports) {

		Map<String, BigDecimal> overageQuantities = new TreeMap<>();

		for (UsageReport usageReport : usageReports) {
			overageQuantities.merge(
				usageReport.getUsageDefinitionExternalReferenceCode(),
				BigDecimal.valueOf(usageReport.getOverageQuantity()),
				BigDecimal::add);
		}

		List<String> overageTotals = new ArrayList<>();

		for (Map.Entry<String, BigDecimal> entry :
				overageQuantities.entrySet()) {

			BigDecimal overageQuantity = entry.getValue();

			overageQuantity = overageQuantity.setScale(
				6, RoundingMode.HALF_UP
			).stripTrailingZeros();

			String overageTotal = StringBundler.concat(
				StringUtil.removeLast(entry.getKey(), "-monthly"), ": ",
				overageQuantity.toPlainString(), " ",
				units.getOrDefault(entry.getKey(), StringPool.BLANK));

			overageTotals.add(overageTotal.trim());
		}

		return String.join(StringPool.NEW_LINE, overageTotals);
	}

	public static boolean isOverageOrder(Order order) {
		if (order == null) {
			return false;
		}

		Map<String, Object> customFields =
			(Map<String, Object>)order.getCustomFields();

		if (customFields == null) {
			return false;
		}

		return Objects.equals(
			customFields.get("marketplaceOrderType"),
			CommerceOrderConstants.MARKETPLACE_ORDER_TYPE_OVERAGE);
	}

}