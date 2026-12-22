/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.model.UsageReport;

import java.util.Arrays;
import java.util.Collections;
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
		Assertions.assertEquals(
			"Usage Overage 2026-Q1 a0B4u00000txXWgEAM",
			OverageOrderUtil.getOrderName("2026-Q1", "a0B4u00000txXWgEAM"));

		String projectExternalReferenceCode = "a".repeat(75);

		Assertions.assertEquals(
			"Usage Overage 2026-Q1 " +
				projectExternalReferenceCode.substring(0, 53),
			OverageOrderUtil.getOrderName(
				"2026-Q1", projectExternalReferenceCode));
	}

	@Test
	public void testGetOverageTotals() {
		Assertions.assertEquals(
			"",
			OverageOrderUtil.getOverageTotals(
				Collections.emptyMap(), Collections.emptyList()));

		Assertions.assertEquals(
			"events: 1200000 events\nexperience-database: 0.3 GiB\n" +
				"storage-gb: 2.5",
			OverageOrderUtil.getOverageTotals(
				Map.of(
					"events-monthly", "events", "experience-database-monthly",
					"GiB"),
				Arrays.asList(
					_createUsageReport(2.5, "storage-gb"),
					_createUsageReport(0.1, "experience-database-monthly"),
					_createUsageReport(1000000, "events-monthly"),
					_createUsageReport(
						0.20000000000000018, "experience-database-monthly"),
					_createUsageReport(200000, "events-monthly"))));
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

	private UsageReport _createUsageReport(
		double overageQuantity, String usageDefinitionExternalReferenceCode) {

		return new UsageReport(
			new JSONObject(
			).put(
				"id", 1
			).put(
				"overageQuantity", overageQuantity
			).put(
				"r_usageDefinitionToUsageReport_c_usageDefinitionERC",
				usageDefinitionExternalReferenceCode
			));
	}

}