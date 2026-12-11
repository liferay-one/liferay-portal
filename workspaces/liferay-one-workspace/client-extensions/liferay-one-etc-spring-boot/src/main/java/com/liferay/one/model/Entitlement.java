/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.one.constants.CommerceOrderItemConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.portal.kernel.util.Validator;

import java.time.Instant;

import java.util.Objects;

import org.json.JSONObject;

/**
 * @author Felipe Veloso
 */
public final class Entitlement {

	public Entitlement(JSONObject jsonObject) {
		_accountEntryId = jsonObject.optLong(
			"r_accountEntryToEntitlement_accountEntryId");
		_commerceOrderItemId = jsonObject.optLong(
			"r_commerceOrderItemToEntitlement_commerceOrderItemId");
		_contractId = jsonObject.optLong(
			"r_contractToEntitlement_c_contractId");
		_entitlementDefinitionId = jsonObject.optLong(
			"r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId");
		_entitlementId = jsonObject.getLong("id");
		_externalReferenceCode = jsonObject.optString("externalReferenceCode");
		_generatesActivationKey = jsonObject.optBoolean(
			"generatesActivationKey");
		_grantType = jsonObject.optString("grantType");
		_licenseKeyDurationDays = jsonObject.optInt("licenseKeyDurationDays");
		_licenseKeyFamily = jsonObject.optString("licenseKeyFamily");
		_licenseKeyType = jsonObject.optString("licenseKeyType");
		_maxQuantity = jsonObject.optDoubleObject("maxQuantity", null);
		_name = jsonObject.optString("name");
		_orderType = jsonObject.optString("orderType");
		_overagePricing = OveragePricing.of(jsonObject);
		_projectExternalReferenceCode = jsonObject.optString(
			"r_projectToEntitlement_c_projectERC");
		_quantity = jsonObject.optDoubleObject("quantity", null);
		_skuExternalReferenceCode = jsonObject.optString(
			"skuExternalReferenceCode");
		_terminationStatus = jsonObject.optString("terminationStatus");

		JSONObject entitlementDefinitionJSONObject = jsonObject.optJSONObject(
			"entitlementDefinitionToEntitlement");

		if (entitlementDefinitionJSONObject == null) {
			_entitlementDefinition = null;
		}
		else {
			_entitlementDefinition = new EntitlementDefinition(
				entitlementDefinitionJSONObject);
		}

		String effectiveEndDate = jsonObject.optString("effectiveEndDate");

		if (Validator.isNull(effectiveEndDate)) {
			_effectiveEndDateInstant = null;
		}
		else {
			_effectiveEndDateInstant = Instant.parse(effectiveEndDate);
		}

		String endDate = jsonObject.optString("endDate");

		if (Validator.isNull(endDate)) {
			_endDateInstant = null;
		}
		else {
			_endDateInstant = Instant.parse(endDate);
		}

		String startDate = jsonObject.optString("startDate");

		if (Validator.isNull(startDate)) {
			_startDateInstant = null;
		}
		else {
			_startDateInstant = Instant.parse(startDate);
		}
	}

	public long getAccountEntryId() {
		return _accountEntryId;
	}

	public long getCommerceOrderItemId() {
		return _commerceOrderItemId;
	}

	public long getContractId() {
		return _contractId;
	}

	public Instant getEffectiveEndDateInstant() {
		if (_effectiveEndDateInstant != null) {
			return _effectiveEndDateInstant;
		}

		return _endDateInstant;
	}

	public Instant getEndDateInstant() {
		return _endDateInstant;
	}

	public EntitlementDefinition getEntitlementDefinition() {
		return _entitlementDefinition;
	}

	public long getEntitlementDefinitionId() {
		return _entitlementDefinitionId;
	}

	public long getEntitlementId() {
		return _entitlementId;
	}

	public String getExternalReferenceCode() {
		return _externalReferenceCode;
	}

	public String getGrantType() {
		return _grantType;
	}

	public int getLicenseKeyDurationDays() {
		return _licenseKeyDurationDays;
	}

	public String getLicenseKeyFamily() {
		return _licenseKeyFamily;
	}

	public String getLicenseKeyType() {
		return _licenseKeyType;
	}

	public Double getMaxQuantity() {
		return _maxQuantity;
	}

	public String getName() {
		return _name;
	}

	public String getOrderType() {
		return _orderType;
	}

	public OveragePricing getOveragePricing() {
		return _overagePricing;
	}

	public String getProjectExternalReferenceCode() {
		return _projectExternalReferenceCode;
	}

	public Double getQuantity() {
		return _quantity;
	}

	public String getSkuExternalReferenceCode() {
		if (Validator.isNull(_skuExternalReferenceCode)) {
			return null;
		}

		return _skuExternalReferenceCode;
	}

	public Instant getStartDateInstant() {
		return _startDateInstant;
	}

	public String getTerminationStatus() {
		if (Validator.isNull(_terminationStatus)) {
			return EntitlementConstants.TERMINATION_STATUS_ACTIVE;
		}

		return _terminationStatus;
	}

	public boolean isActive() {
		if (isInTerm() &&
			Objects.equals(
				getTerminationStatus(),
				EntitlementConstants.TERMINATION_STATUS_ACTIVE)) {

			return true;
		}

		return false;
	}

	public boolean isExpired() {
		Instant effectiveEndDateInstant = getEffectiveEndDateInstant();

		if (effectiveEndDateInstant == null) {
			return false;
		}

		return effectiveEndDateInstant.isBefore(Instant.now());
	}

	public boolean isGeneratesActivationKey() {
		return _generatesActivationKey;
	}

	public boolean isInTerm() {
		if (isExpired()) {
			return false;
		}

		Instant startDateInstant = getStartDateInstant();

		if ((startDateInstant == null) ||
			!startDateInstant.isAfter(Instant.now())) {

			return true;
		}

		return false;
	}

	public boolean isNotExpiredOrTerminated() {
		if (isExpired() || isTerminated()) {
			return false;
		}

		return true;
	}

	public boolean isSelfServiceTrial() {
		if ((_contractId == 0) && (_licenseKeyDurationDays > 0) &&
			Validator.isNull(_projectExternalReferenceCode)) {

			return true;
		}

		return false;
	}

	public boolean isTemporary() {
		return Objects.equals(
			CommerceOrderItemConstants.ORDER_TYPE_TEMPORARY, _orderType);
	}

	public boolean isTerminated() {
		return Objects.equals(
			getTerminationStatus(),
			EntitlementConstants.TERMINATION_STATUS_TERMINATED);
	}

	private final long _accountEntryId;
	private final long _commerceOrderItemId;
	private final long _contractId;
	private final Instant _effectiveEndDateInstant;
	private final Instant _endDateInstant;
	private final EntitlementDefinition _entitlementDefinition;
	private final long _entitlementDefinitionId;
	private final long _entitlementId;
	private final String _externalReferenceCode;
	private final boolean _generatesActivationKey;
	private final String _grantType;
	private final int _licenseKeyDurationDays;
	private final String _licenseKeyFamily;
	private final String _licenseKeyType;
	private final Double _maxQuantity;
	private final String _name;
	private final String _orderType;
	private final OveragePricing _overagePricing;
	private final String _projectExternalReferenceCode;
	private final Double _quantity;
	private final String _skuExternalReferenceCode;
	private final Instant _startDateInstant;
	private final String _terminationStatus;

}