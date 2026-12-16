/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.model.UsageReport;

import java.util.Map;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Drew Brokke
 */
@DisplayName("[CLS-OVERAGEORDERUTIL] OverageOrderUtil")
public class OverageOrderUtilTest {

	@Test
	public void testGetOrderName() {
		UsageReport usageReport = new UsageReport(
			new JSONObject(
			).put(
				"dateFrom", "2026-02-01T00:00:00Z"
			).put(
				"id", 7
			));

		Assertions.assertEquals(
			"Usage Overage 2026-02 a0B4u00000txXWgEAM",
			OverageOrderUtil.getOrderName("a0B4u00000txXWgEAM", usageReport));

		String projectExternalReferenceCode = "a".repeat(75);

		Assertions.assertEquals(
			"Usage Overage 2026-02 " +
				projectExternalReferenceCode.substring(0, 53),
			OverageOrderUtil.getOrderName(
				projectExternalReferenceCode, usageReport));
	}

	@Test
	public void testIsOverageOrder() {
		Assertions.assertFalse(OverageOrderUtil.isOverageOrder(null));

		Order order = new Order();

		Assertions.assertFalse(OverageOrderUtil.isOverageOrder(order));

		order.setCustomFields(Map.of("marketplaceOrderType", "purchase"));

		Assertions.assertFalse(OverageOrderUtil.isOverageOrder(order));

		order.setCustomFields(Map.of("marketplaceOrderType", "overage"));

		Assertions.assertTrue(OverageOrderUtil.isOverageOrder(order));
	}

}