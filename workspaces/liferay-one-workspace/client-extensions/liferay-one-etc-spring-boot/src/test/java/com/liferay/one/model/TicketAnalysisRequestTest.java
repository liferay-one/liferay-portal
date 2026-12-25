/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.List;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-TICKETANALYSISREQUEST] TicketAnalysisRequest")
public class TicketAnalysisRequestTest {

	@Test
	public void testGetDescription() {
		TicketAnalysisRequest ticketAnalysisRequest = new TicketAnalysisRequest(
			_createBody());

		Assertions.assertEquals(
			"  Printer fails\n", ticketAnalysisRequest.getDescription());
		Assertions.assertEquals(
			"ENV-1",
			ticketAnalysisRequest.getEnvironmentExternalReferenceCode());
		Assertions.assertEquals(
			"non-production", ticketAnalysisRequest.getEnvironmentType());
		Assertions.assertEquals("es", ticketAnalysisRequest.getLanguage());
		Assertions.assertEquals(
			List.of(), ticketAnalysisRequest.getMalformedFields());
		Assertions.assertEquals(
			"cloud-native", ticketAnalysisRequest.getOfferingKey());
		Assertions.assertEquals("7.4", ticketAnalysisRequest.getVersion());
	}

	@Test
	public void testGetDescriptionWhenFieldIsMissing() {
		TicketAnalysisRequest ticketAnalysisRequest = new TicketAnalysisRequest(
			new JSONObject());

		Assertions.assertEquals("", ticketAnalysisRequest.getDescription());
		Assertions.assertEquals(
			"", ticketAnalysisRequest.getEnvironmentExternalReferenceCode());
		Assertions.assertEquals("", ticketAnalysisRequest.getLanguage());
		Assertions.assertEquals(
			List.of(), ticketAnalysisRequest.getMalformedFields());
		Assertions.assertEquals("", ticketAnalysisRequest.getOfferingKey());
		Assertions.assertEquals("", ticketAnalysisRequest.getVersion());
	}

	@Test
	public void testGetMalformedFieldsWhenFieldIsNull() {
		JSONObject jsonObject = _createBody(
		).put(
			"language", JSONObject.NULL
		).put(
			"offeringKey", JSONObject.NULL
		);

		TicketAnalysisRequest ticketAnalysisRequest = new TicketAnalysisRequest(
			jsonObject);

		Assertions.assertEquals("", ticketAnalysisRequest.getLanguage());
		Assertions.assertEquals(
			List.of(), ticketAnalysisRequest.getMalformedFields());
		Assertions.assertEquals("", ticketAnalysisRequest.getOfferingKey());
	}

	@Test
	public void testGetMalformedFieldsWhenFieldIsWrongType() {
		JSONObject jsonObject = _createBody(
		).put(
			"description", 5
		).put(
			"version", true
		);

		TicketAnalysisRequest ticketAnalysisRequest = new TicketAnalysisRequest(
			jsonObject);

		Assertions.assertEquals("", ticketAnalysisRequest.getDescription());
		Assertions.assertEquals(
			List.of("description", "version"),
			ticketAnalysisRequest.getMalformedFields());
		Assertions.assertEquals("", ticketAnalysisRequest.getVersion());
	}

	private JSONObject _createBody() {
		return new JSONObject(
		).put(
			"description", "  Printer fails\n"
		).put(
			"environmentExternalReferenceCode", " ENV-1 "
		).put(
			"environmentType", " non-production "
		).put(
			"language", " es "
		).put(
			"offeringKey", " cloud-native "
		).put(
			"version", " 7.4 "
		);
	}

}