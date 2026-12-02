/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.math.BigDecimal;

import java.time.Instant;

import java.util.Objects;

import org.json.JSONObject;

/**
 * @author Felipe Veloso
 */
public final class SubscriptionUpgradePrice {

	public SubscriptionUpgradePrice(
		Instant contractEndDateInstant, BigDecimal credit, String currencyCode,
		BigDecimal currentMonthlyPrice, String key, int remainingDays,
		long remainingMonths, BigDecimal remainingTermPercentage,
		BigDecimal targetAnnualPrice, BigDecimal targetCost,
		BigDecimal targetMonthlyPrice, BigDecimal total) {

		_contractEndDateInstant = Objects.requireNonNull(
			contractEndDateInstant);
		_credit = credit;
		_currencyCode = currencyCode;
		_currentMonthlyPrice = currentMonthlyPrice;
		_key = key;
		_remainingDays = remainingDays;
		_remainingMonths = remainingMonths;
		_remainingTermPercentage = Objects.requireNonNull(
			remainingTermPercentage);
		_targetAnnualPrice = targetAnnualPrice;
		_targetCost = targetCost;
		_targetMonthlyPrice = targetMonthlyPrice;
		_total = Objects.requireNonNull(total);
	}

	public Instant getContractEndDateInstant() {
		return _contractEndDateInstant;
	}

	public BigDecimal getCredit() {
		return _credit;
	}

	public String getCurrencyCode() {
		return _currencyCode;
	}

	public BigDecimal getCurrentMonthlyPrice() {
		return _currentMonthlyPrice;
	}

	public String getKey() {
		return _key;
	}

	public int getRemainingDays() {
		return _remainingDays;
	}

	public long getRemainingMonths() {
		return _remainingMonths;
	}

	public BigDecimal getRemainingTermPercentage() {
		return _remainingTermPercentage;
	}

	public BigDecimal getTargetAnnualPrice() {
		return _targetAnnualPrice;
	}

	public BigDecimal getTargetCost() {
		return _targetCost;
	}

	public BigDecimal getTargetMonthlyPrice() {
		return _targetMonthlyPrice;
	}

	public BigDecimal getTotal() {
		return _total;
	}

	public JSONObject toJSONObject() {
		return new JSONObject(
		).put(
			"contractEndDate", _contractEndDateInstant.toString()
		).put(
			"credit", _credit
		).put(
			"currencyCode", _currencyCode
		).put(
			"currentMonthlyPrice", _currentMonthlyPrice
		).put(
			"key", _key
		).put(
			"remainingDays", _remainingDays
		).put(
			"remainingMonths", _remainingMonths
		).put(
			"remainingTermPercentage", _remainingTermPercentage
		).put(
			"targetAnnualPrice", _targetAnnualPrice
		).put(
			"targetCost", _targetCost
		).put(
			"targetMonthlyPrice", _targetMonthlyPrice
		).put(
			"total", _total
		);
	}

	private final Instant _contractEndDateInstant;
	private final BigDecimal _credit;
	private final String _currencyCode;
	private final BigDecimal _currentMonthlyPrice;
	private final String _key;
	private final int _remainingDays;
	private final long _remainingMonths;
	private final BigDecimal _remainingTermPercentage;
	private final BigDecimal _targetAnnualPrice;
	private final BigDecimal _targetCost;
	private final BigDecimal _targetMonthlyPrice;
	private final BigDecimal _total;

}