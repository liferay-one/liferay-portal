/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.petra.string.StringBundler;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * @author Felipe Veloso
 */
public class SubscriptionUpgradePriceUtil {

	public static SubscriptionUpgradePrice getAIHubSubscriptionUpgradePrice(
		Instant contractEndDateInstant, String currencyCode,
		BigDecimal currentMonthlyPrice, String key, LocalDate startLocalDate,
		BigDecimal targetMonthlyPrice) {

		LocalDate endLocalDate = getEndLocalDate(contractEndDateInstant);

		BigDecimal credit = getProratedPrice(
			currentMonthlyPrice.multiply(_MONTHS_PER_YEAR), endLocalDate,
			startLocalDate
		).negate();
		BigDecimal targetCost = getProratedPrice(
			targetMonthlyPrice.multiply(_MONTHS_PER_YEAR), endLocalDate,
			startLocalDate);

		Period period = getRemainingPeriod(endLocalDate, startLocalDate);

		return new SubscriptionUpgradePrice(
			contractEndDateInstant, credit, currencyCode,
			_toPrice(currentMonthlyPrice), key, period.getDays(),
			period.toTotalMonths(),
			getRemainingTermPercentage(endLocalDate, startLocalDate), null,
			targetCost, _toPrice(targetMonthlyPrice), targetCost.add(credit));
	}

	public static SubscriptionUpgradePrice getCMPSubscriptionUpgradePrice(
		Instant contractEndDateInstant, String currencyCode, String key,
		LocalDate startLocalDate, BigDecimal targetAnnualPrice) {

		LocalDate endLocalDate = getEndLocalDate(contractEndDateInstant);

		Period period = getRemainingPeriod(endLocalDate, startLocalDate);

		return new SubscriptionUpgradePrice(
			contractEndDateInstant, null, currencyCode, null, key,
			period.getDays(), period.toTotalMonths(),
			getRemainingTermPercentage(endLocalDate, startLocalDate),
			_toPrice(targetAnnualPrice), null, null,
			getProratedPrice(targetAnnualPrice, endLocalDate, startLocalDate));
	}

	public static long getDaysInContractYear(LocalDate endLocalDate) {
		return ChronoUnit.DAYS.between(
			endLocalDate.minusYears(1), endLocalDate);
	}

	public static LocalDate getEndLocalDate(Instant contractEndDateInstant) {
		return LocalDate.ofInstant(contractEndDateInstant, ZoneOffset.UTC);
	}

	public static BigDecimal getProratedPrice(
		BigDecimal annualPrice, LocalDate endLocalDate,
		LocalDate startLocalDate) {

		BigDecimal remainingDays = BigDecimal.valueOf(
			getRemainingDays(endLocalDate, startLocalDate));

		return annualPrice.multiply(
			remainingDays
		).divide(
			BigDecimal.valueOf(getDaysInContractYear(endLocalDate)), 2,
			RoundingMode.HALF_UP
		);
	}

	public static long getRemainingDays(
		LocalDate endLocalDate, LocalDate startLocalDate) {

		_validate(endLocalDate, startLocalDate);

		return ChronoUnit.DAYS.between(startLocalDate, endLocalDate) + 1;
	}

	public static Period getRemainingPeriod(
		LocalDate endLocalDate, LocalDate startLocalDate) {

		_validate(endLocalDate, startLocalDate);

		return Period.between(startLocalDate, endLocalDate.plusDays(1));
	}

	public static BigDecimal getRemainingTermPercentage(
		LocalDate endLocalDate, LocalDate startLocalDate) {

		BigDecimal remainingDays = BigDecimal.valueOf(
			getRemainingDays(endLocalDate, startLocalDate));

		return remainingDays.multiply(
			BigDecimal.valueOf(100)
		).divide(
			BigDecimal.valueOf(getDaysInContractYear(endLocalDate)), 2,
			RoundingMode.HALF_UP
		);
	}

	private static BigDecimal _toPrice(BigDecimal price) {
		return price.setScale(2, RoundingMode.HALF_UP);
	}

	private static void _validate(
		LocalDate endLocalDate, LocalDate startLocalDate) {

		if (startLocalDate.isAfter(endLocalDate)) {
			throw new IllegalArgumentException(
				StringBundler.concat(
					"Start date ", startLocalDate, " is after end date ",
					endLocalDate));
		}
	}

	private static final BigDecimal _MONTHS_PER_YEAR = BigDecimal.valueOf(12);

}