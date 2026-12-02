/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.one.model.SubscriptionUpgradePrice;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Felipe Veloso
 */
@DisplayName("[UTL-SUBSCRIPTIONUPGRADEPRICEUTIL] SubscriptionUpgradePriceUtil")
public class SubscriptionUpgradePriceUtilTest {

	@Test
	public void testGetAIHubSubscriptionUpgradePrice() {
		SubscriptionUpgradePrice subscriptionUpgradePrice =
			SubscriptionUpgradePriceUtil.getAIHubSubscriptionUpgradePrice(
				Instant.parse("2027-09-30T00:00:00Z"), "USD",
				new BigDecimal("500"), "ai-hub-studio",
				LocalDate.of(2026, 12, 10), new BigDecimal("1500"));

		Assertions.assertEquals(
			new BigDecimal("-4849.32"), subscriptionUpgradePrice.getCredit());
		Assertions.assertEquals(
			new BigDecimal("500.00"),
			subscriptionUpgradePrice.getCurrentMonthlyPrice());
		Assertions.assertEquals(
			21, subscriptionUpgradePrice.getRemainingDays());
		Assertions.assertEquals(
			9, subscriptionUpgradePrice.getRemainingMonths());
		Assertions.assertNull(subscriptionUpgradePrice.getTargetAnnualPrice());
		Assertions.assertEquals(
			new BigDecimal("14547.95"),
			subscriptionUpgradePrice.getTargetCost());
		Assertions.assertEquals(
			new BigDecimal("1500.00"),
			subscriptionUpgradePrice.getTargetMonthlyPrice());
		Assertions.assertEquals(
			new BigDecimal("9698.63"), subscriptionUpgradePrice.getTotal());

		JSONObject jsonObject = subscriptionUpgradePrice.toJSONObject();

		Assertions.assertEquals(
			"2027-09-30T00:00:00Z", jsonObject.getString("contractEndDate"));
		Assertions.assertEquals(
			new BigDecimal("-4849.32"), jsonObject.getBigDecimal("credit"));
		Assertions.assertEquals("USD", jsonObject.getString("currencyCode"));
		Assertions.assertEquals("ai-hub-studio", jsonObject.getString("key"));
		Assertions.assertEquals(21, jsonObject.getInt("remainingDays"));
		Assertions.assertEquals(9, jsonObject.getLong("remainingMonths"));
		Assertions.assertEquals(
			new BigDecimal("80.82"),
			jsonObject.getBigDecimal("remainingTermPercentage"));
		Assertions.assertFalse(jsonObject.has("targetAnnualPrice"));
		Assertions.assertEquals(
			new BigDecimal("9698.63"), jsonObject.getBigDecimal("total"));
	}

	@Test
	public void testGetAIHubSubscriptionUpgradePriceWithFullYear() {
		SubscriptionUpgradePrice subscriptionUpgradePrice =
			SubscriptionUpgradePriceUtil.getAIHubSubscriptionUpgradePrice(
				Instant.parse("2027-09-30T00:00:00Z"), "USD",
				new BigDecimal("500"), "ai-hub-studio",
				LocalDate.of(2026, 10, 1), new BigDecimal("1500"));

		Assertions.assertEquals(
			new BigDecimal("-6000.00"), subscriptionUpgradePrice.getCredit());
		Assertions.assertEquals(0, subscriptionUpgradePrice.getRemainingDays());
		Assertions.assertEquals(
			12, subscriptionUpgradePrice.getRemainingMonths());
		Assertions.assertEquals(
			new BigDecimal("100.00"),
			subscriptionUpgradePrice.getRemainingTermPercentage());
		Assertions.assertEquals(
			new BigDecimal("18000.00"),
			subscriptionUpgradePrice.getTargetCost());
		Assertions.assertEquals(
			new BigDecimal("12000.00"), subscriptionUpgradePrice.getTotal());
	}

	@Test
	public void testGetCMPSubscriptionUpgradePrice() {
		SubscriptionUpgradePrice subscriptionUpgradePrice =
			SubscriptionUpgradePriceUtil.getCMPSubscriptionUpgradePrice(
				Instant.parse("2027-05-31T00:00:00Z"), "EUR",
				"liferay-platform-cmp", LocalDate.of(2026, 11, 1),
				new BigDecimal("10000"));

		Assertions.assertNull(subscriptionUpgradePrice.getCredit());
		Assertions.assertNull(
			subscriptionUpgradePrice.getCurrentMonthlyPrice());
		Assertions.assertEquals(0, subscriptionUpgradePrice.getRemainingDays());
		Assertions.assertEquals(
			7, subscriptionUpgradePrice.getRemainingMonths());
		Assertions.assertEquals(
			new BigDecimal("10000.00"),
			subscriptionUpgradePrice.getTargetAnnualPrice());
		Assertions.assertNull(subscriptionUpgradePrice.getTargetCost());
		Assertions.assertNull(subscriptionUpgradePrice.getTargetMonthlyPrice());
		Assertions.assertEquals(
			new BigDecimal("5808.22"), subscriptionUpgradePrice.getTotal());

		JSONObject jsonObject = subscriptionUpgradePrice.toJSONObject();

		Assertions.assertFalse(jsonObject.has("credit"));
		Assertions.assertEquals("EUR", jsonObject.getString("currencyCode"));
		Assertions.assertFalse(jsonObject.has("currentMonthlyPrice"));
		Assertions.assertEquals(
			new BigDecimal("10000.00"),
			jsonObject.getBigDecimal("targetAnnualPrice"));
		Assertions.assertFalse(jsonObject.has("targetCost"));
		Assertions.assertFalse(jsonObject.has("targetMonthlyPrice"));
		Assertions.assertEquals(
			new BigDecimal("5808.22"), jsonObject.getBigDecimal("total"));
	}

	@Test
	public void testGetCMPSubscriptionUpgradePriceWithLeapYear() {
		SubscriptionUpgradePrice subscriptionUpgradePrice =
			SubscriptionUpgradePriceUtil.getCMPSubscriptionUpgradePrice(
				Instant.parse("2028-09-30T00:00:00Z"), "USD",
				"liferay-platform-cmp", LocalDate.of(2028, 3, 10),
				new BigDecimal("10000"));

		Assertions.assertEquals(
			new BigDecimal("5601.09"), subscriptionUpgradePrice.getTotal());
	}

	@Test
	public void testGetDaysInContractYear() {
		Assertions.assertEquals(
			365,
			SubscriptionUpgradePriceUtil.getDaysInContractYear(
				LocalDate.of(2027, 9, 30)));
		Assertions.assertEquals(
			365,
			SubscriptionUpgradePriceUtil.getDaysInContractYear(
				LocalDate.of(2028, 2, 28)));
		Assertions.assertEquals(
			366,
			SubscriptionUpgradePriceUtil.getDaysInContractYear(
				LocalDate.of(2028, 2, 29)));
		Assertions.assertEquals(
			366,
			SubscriptionUpgradePriceUtil.getDaysInContractYear(
				LocalDate.of(2028, 9, 30)));
		Assertions.assertEquals(
			366,
			SubscriptionUpgradePriceUtil.getDaysInContractYear(
				LocalDate.of(2029, 2, 28)));
	}

	@Test
	public void testGetEndLocalDate() {
		Assertions.assertEquals(
			LocalDate.of(2027, 9, 30),
			SubscriptionUpgradePriceUtil.getEndLocalDate(
				Instant.parse("2027-09-30T23:59:59Z")));
	}

	@Test
	public void testGetProratedPrice() {
		Assertions.assertEquals(
			new BigDecimal("5808.22"),
			SubscriptionUpgradePriceUtil.getProratedPrice(
				new BigDecimal("10000"), LocalDate.of(2027, 5, 31),
				LocalDate.of(2026, 11, 1)));
		Assertions.assertEquals(
			new BigDecimal("27.40"),
			SubscriptionUpgradePriceUtil.getProratedPrice(
				new BigDecimal("10000"), LocalDate.of(2027, 5, 31),
				LocalDate.of(2027, 5, 31)));
		Assertions.assertEquals(
			new BigDecimal("8082.19"),
			SubscriptionUpgradePriceUtil.getProratedPrice(
				new BigDecimal("10000"), LocalDate.of(2027, 9, 30),
				LocalDate.of(2026, 12, 10)));
	}

	@Test
	public void testGetRemainingDays() {
		Assertions.assertEquals(
			295,
			SubscriptionUpgradePriceUtil.getRemainingDays(
				LocalDate.of(2027, 9, 30), LocalDate.of(2026, 12, 10)));
		Assertions.assertEquals(
			212,
			SubscriptionUpgradePriceUtil.getRemainingDays(
				LocalDate.of(2027, 5, 31), LocalDate.of(2026, 11, 1)));
		Assertions.assertEquals(
			1,
			SubscriptionUpgradePriceUtil.getRemainingDays(
				LocalDate.of(2027, 5, 31), LocalDate.of(2027, 5, 31)));
	}

	@Test
	public void testGetRemainingDaysWithStartAfterEnd() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> SubscriptionUpgradePriceUtil.getRemainingDays(
				LocalDate.of(2027, 5, 31), LocalDate.of(2027, 6, 1)));
	}

	@Test
	public void testGetRemainingPeriod() {
		Assertions.assertEquals(
			Period.of(0, 9, 21),
			SubscriptionUpgradePriceUtil.getRemainingPeriod(
				LocalDate.of(2027, 9, 30), LocalDate.of(2026, 12, 10)));
		Assertions.assertEquals(
			Period.of(0, 0, 1),
			SubscriptionUpgradePriceUtil.getRemainingPeriod(
				LocalDate.of(2027, 5, 31), LocalDate.of(2027, 5, 31)));
	}

	@Test
	public void testGetRemainingTermPercentage() {
		Assertions.assertEquals(
			new BigDecimal("80.82"),
			SubscriptionUpgradePriceUtil.getRemainingTermPercentage(
				LocalDate.of(2027, 9, 30), LocalDate.of(2026, 12, 10)));
	}

}