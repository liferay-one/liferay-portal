/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.one.constants.EntitlementConstants;

import java.time.Duration;
import java.time.Instant;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ryan Schuhler
 */
@DisplayName("[CLS-ENTITLEMENT] Entitlement")
public class EntitlementTest {

	@Test
	public void testBlankEndDateIsNotExpired() {
		Entitlement entitlement = new Entitlement(
			_createJSONObject().put("endDate", ""));

		Assertions.assertNull(entitlement.getEndDateInstant());
		Assertions.assertFalse(entitlement.isExpired());
	}

	@Test
	public void testBlankTerminationStatusDefaultsToActive() {
		Entitlement entitlement = new Entitlement(
			_createJSONObject().put("terminationStatus", ""));

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_ACTIVE,
			entitlement.getTerminationStatus());
	}

	@Test
	public void testEffectiveEndDateFallsBackToEndDate() {
		Entitlement entitlement = new Entitlement(
			_createJSONObject().put("endDate", "2026-11-01T00:00:00Z"));

		Assertions.assertEquals(
			Instant.parse("2026-11-01T00:00:00Z"),
			entitlement.getEffectiveEndDateInstant());
	}

	@Test
	public void testFutureEndDateIsNotExpired() {
		Instant endDateInstant = Instant.now(
		).plus(
			Duration.ofDays(1)
		);

		Entitlement entitlement = new Entitlement(
			_createJSONObject().put("endDate", endDateInstant.toString()));

		Assertions.assertEquals(
			endDateInstant, entitlement.getEndDateInstant());
		Assertions.assertFalse(entitlement.isExpired());
	}

	@Test
	public void testIsActive() {
		Assertions.assertTrue(
			new Entitlement(
				_createJSONObject()
			).isActive());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put("startDate", _getFutureDate())
			).isActive());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put(
					"terminationStatus",
					EntitlementConstants.TERMINATION_STATUS_SUSPENDED)
			).isActive());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put(
					"terminationStatus",
					EntitlementConstants.TERMINATION_STATUS_TERMINATED)
			).isActive());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put("endDate", "2020-01-01T00:00:00Z")
			).isActive());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put("terminationStatus", "pending")
			).isActive());
	}

	@Test
	public void testIsInTerm() {
		Assertions.assertTrue(
			new Entitlement(
				_createJSONObject()
			).isInTerm());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put("startDate", _getFutureDate())
			).isInTerm());
		Assertions.assertTrue(
			new Entitlement(
				_createJSONObject().put(
					"terminationStatus",
					EntitlementConstants.TERMINATION_STATUS_SUSPENDED)
			).isInTerm());
		Assertions.assertTrue(
			new Entitlement(
				_createJSONObject().put(
					"terminationStatus",
					EntitlementConstants.TERMINATION_STATUS_TERMINATED)
			).isInTerm());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put("endDate", "2020-01-01T00:00:00Z")
			).isInTerm());
	}

	@Test
	public void testIsNotExpiredOrTerminated() {
		Assertions.assertTrue(
			new Entitlement(
				_createJSONObject()
			).isNotExpiredOrTerminated());
		Assertions.assertTrue(
			new Entitlement(
				_createJSONObject().put("startDate", _getFutureDate())
			).isNotExpiredOrTerminated());
		Assertions.assertTrue(
			new Entitlement(
				_createJSONObject().put(
					"terminationStatus",
					EntitlementConstants.TERMINATION_STATUS_SUSPENDED)
			).isNotExpiredOrTerminated());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put(
					"terminationStatus",
					EntitlementConstants.TERMINATION_STATUS_TERMINATED)
			).isNotExpiredOrTerminated());
		Assertions.assertFalse(
			new Entitlement(
				_createJSONObject().put("endDate", "2020-01-01T00:00:00Z")
			).isNotExpiredOrTerminated());
	}

	@Test
	public void testMissingDefinitionIsNull() {
		Entitlement entitlement = new Entitlement(_createJSONObject());

		Assertions.assertNull(entitlement.getEntitlementDefinition());
		Assertions.assertNull(entitlement.getQuantity());
		Assertions.assertNull(entitlement.getStartDateInstant());
	}

	@Test
	public void testNestedDefinitionIsParsed() {
		Entitlement entitlement = new Entitlement(
			_createJSONObject(
			).put(
				"entitlementDefinitionToEntitlement",
				new JSONObject(
				).put(
					"id", 7
				).put(
					"unit", "GiB"
				)
			).put(
				"quantity", 3
			));

		EntitlementDefinition entitlementDefinition =
			entitlement.getEntitlementDefinition();

		Assertions.assertNotNull(entitlementDefinition);
		Assertions.assertEquals("GiB", entitlementDefinition.getUnit());

		Assertions.assertEquals(3.0, entitlement.getQuantity());
	}

	@Test
	public void testPastEndDateIsExpired() {
		Entitlement entitlement = new Entitlement(
			_createJSONObject().put("endDate", "2020-01-01T00:00:00Z"));

		Assertions.assertTrue(entitlement.isExpired());
	}

	@Test
	public void testPastEndDateIsNotExpiredDuringTheGracePeriod() {
		Entitlement entitlement = new Entitlement(
			_createJSONObject(
			).put(
				"effectiveEndDate", "2999-01-01T00:00:00Z"
			).put(
				"endDate", "2020-01-01T00:00:00Z"
			));

		Assertions.assertEquals(
			Instant.parse("2020-01-01T00:00:00Z"),
			entitlement.getEndDateInstant());
		Assertions.assertEquals(
			Instant.parse("2999-01-01T00:00:00Z"),
			entitlement.getEffectiveEndDateInstant());
		Assertions.assertFalse(entitlement.isExpired());
	}

	@Test
	public void testTerminationStatusIsKept() {
		Entitlement entitlement = new Entitlement(
			_createJSONObject().put(
				"terminationStatus",
				EntitlementConstants.TERMINATION_STATUS_TERMINATED));

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_TERMINATED,
			entitlement.getTerminationStatus());
	}

	private JSONObject _createJSONObject() {
		return new JSONObject(
		).put(
			"id", 1
		);
	}

	private String _getFutureDate() {
		return String.valueOf(
			Instant.now(
			).plus(
				Duration.ofDays(30)
			));
	}

}