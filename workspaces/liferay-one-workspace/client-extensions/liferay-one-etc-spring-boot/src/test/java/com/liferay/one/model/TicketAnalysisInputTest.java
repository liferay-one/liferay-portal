/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-TICKETANALYSISINPUT] TicketAnalysisInput")
public class TicketAnalysisInputTest {

	@Test
	public void testTicketAnalysisInput() {
		TicketAnalysisInput ticketAnalysisInput = new TicketAnalysisInput(
			"self-hosted", " The page is empty ", "Production", "es",
			"dxp-self-managed", "7.4.13");

		Assertions.assertEquals(
			"self-hosted", ticketAnalysisInput.getDeployment());
		Assertions.assertEquals(
			" The page is empty ", ticketAnalysisInput.getDescription());
		Assertions.assertEquals(
			"Production", ticketAnalysisInput.getEnvironment());
		Assertions.assertEquals("es", ticketAnalysisInput.getLanguage());
		Assertions.assertEquals(
			"dxp-self-managed", ticketAnalysisInput.getOfferingKey());
		Assertions.assertEquals("7.4.13", ticketAnalysisInput.getVersion());
	}

	@Test
	public void testTicketAnalysisInputWhenValueIsNull() {
		TicketAnalysisInput ticketAnalysisInput = new TicketAnalysisInput(
			null, null, null, null, null, null);

		Assertions.assertEquals("", ticketAnalysisInput.getDeployment());
		Assertions.assertEquals("", ticketAnalysisInput.getDescription());
		Assertions.assertEquals("", ticketAnalysisInput.getEnvironment());
		Assertions.assertEquals("", ticketAnalysisInput.getLanguage());
		Assertions.assertEquals("", ticketAnalysisInput.getOfferingKey());
		Assertions.assertEquals("", ticketAnalysisInput.getVersion());
	}

}