/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.model.UsageReport;
import com.liferay.petra.string.StringBundler;

import java.time.YearMonth;
import java.time.ZoneOffset;

import java.util.Map;
import java.util.Objects;

/**
 * @author Drew Brokke
 */
public class OverageOrderUtil {

	public static String getOrderName(
		String projectExternalReferenceCode, UsageReport usageReport) {

		YearMonth yearMonth = YearMonth.from(
			usageReport.getDateFromInstant(
			).atZone(
				ZoneOffset.UTC
			));

		String name = StringBundler.concat(
			"Usage Overage ", yearMonth, " ", projectExternalReferenceCode);

		return name.substring(0, Math.min(name.length(), 75));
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