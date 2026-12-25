/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;
import com.liferay.petra.function.transform.TransformUtil;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-STATICTICKETOPTIONSPROVIDER] StaticTicketOptionsProvider")
public class StaticTicketOptionsProviderTest {

	@Test
	public void testGetTicketOptionsHasAnOfferingWithAndWithoutAVersion() {
		TicketOptions ticketOptions =
			_staticTicketOptionsProvider.getTicketOptions();

		boolean versionNotRequired = false;
		boolean versionRequired = false;

		for (TicketOfferingOption ticketOfferingOption :
				ticketOptions.getOfferings()) {

			if (ticketOfferingOption.isVersionRequired()) {
				versionRequired = true;
			}
			else {
				versionNotRequired = true;
			}
		}

		Assertions.assertTrue(versionNotRequired);
		Assertions.assertTrue(versionRequired);
	}

	@Test
	public void testGetTicketOptionsHasAnOfferingWithoutComponents() {
		TicketOptions ticketOptions =
			_staticTicketOptionsProvider.getTicketOptions();

		List<TicketOfferingOption> ticketOfferingOptions =
			ticketOptions.getOfferings();

		Assertions.assertTrue(
			ticketOfferingOptions.stream(
			).anyMatch(
				ticketOfferingOption -> {
					List<TicketOption> components =
						ticketOfferingOption.getComponents();

					return components.isEmpty();
				}
			));
	}

	@Test
	public void testGetTicketOptionsHasTheFiveSystemStatuses() {
		TicketOptions ticketOptions =
			_staticTicketOptionsProvider.getTicketOptions();

		List<String> keys = TransformUtil.transform(
			ticketOptions.getSystemStatuses(), TicketOption::getKey);

		Assertions.assertEquals(
			List.of(
				"completely-shutdown", "severely-impacted", "unstable",
				"limited-capabilities", "fully-functional"),
			keys);
	}

	@Test
	public void testGetTicketOptionsHasUniqueComponentKeysInEachOffering() {
		TicketOptions ticketOptions =
			_staticTicketOptionsProvider.getTicketOptions();

		for (TicketOfferingOption ticketOfferingOption :
				ticketOptions.getOfferings()) {

			Set<String> keys = new HashSet<>();

			for (TicketOption ticketOption :
					ticketOfferingOption.getComponents()) {

				Assertions.assertTrue(keys.add(ticketOption.getKey()));
			}
		}
	}

	@Test
	public void testGetTicketOptionsHasUniqueOfferingKeys() {
		TicketOptions ticketOptions =
			_staticTicketOptionsProvider.getTicketOptions();

		Set<String> keys = new HashSet<>();

		for (TicketOfferingOption ticketOfferingOption :
				ticketOptions.getOfferings()) {

			Assertions.assertTrue(keys.add(ticketOfferingOption.getKey()));
		}

		Assertions.assertFalse(keys.isEmpty());
	}

	private final StaticTicketOptionsProvider _staticTicketOptionsProvider =
		new StaticTicketOptionsProvider();

}