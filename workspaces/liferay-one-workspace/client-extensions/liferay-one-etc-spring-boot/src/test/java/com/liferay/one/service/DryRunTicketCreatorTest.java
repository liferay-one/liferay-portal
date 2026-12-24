/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketRequest;

import java.util.List;
import java.util.UUID;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-DRYRUNTICKETCREATOR] DryRunTicketCreator")
public class DryRunTicketCreatorTest {

	@Test
	public void testCreateTicketAnswersANumberedDryRunTicketWithAWarning() {
		DryRunTicketCreator dryRunTicketCreator = new DryRunTicketCreator();
		TicketRequest ticketRequest = Mockito.mock(TicketRequest.class);

		TicketCreated firstTicketCreated = dryRunTicketCreator.createTicket(
			new JSONObject(), null, String.valueOf(UUID.randomUUID()),
			"Printer fails", ticketRequest);
		TicketCreated secondTicketCreated = dryRunTicketCreator.createTicket(
			new JSONObject(), null, String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()), ticketRequest);

		Assertions.assertEquals(
			"Printer fails", firstTicketCreated.getSummary());
		Assertions.assertEquals("DRYRUN-1", firstTicketCreated.getTicketId());
		Assertions.assertEquals("DRYRUN-2", secondTicketCreated.getTicketId());
		Assertions.assertEquals(
			List.of("DRY_RUN"), firstTicketCreated.getWarnings());
	}

	@Test
	public void testCreateTicketDoesNotReadTheRequest() {
		DryRunTicketCreator dryRunTicketCreator = new DryRunTicketCreator();
		TicketRequest ticketRequest = Mockito.mock(TicketRequest.class);

		dryRunTicketCreator.createTicket(
			new JSONObject(), null, String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()), ticketRequest);

		Mockito.verifyNoInteractions(ticketRequest);
	}

	@Test
	public void testFetchProjectRefusalCodeTakesEveryProject() {
		DryRunTicketCreator dryRunTicketCreator = new DryRunTicketCreator();

		Assertions.assertNull(
			dryRunTicketCreator.fetchProjectRefusalCode(
				String.valueOf(UUID.randomUUID())));
	}

}