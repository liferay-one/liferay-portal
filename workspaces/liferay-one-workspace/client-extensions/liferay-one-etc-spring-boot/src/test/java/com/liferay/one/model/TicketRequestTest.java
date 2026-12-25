/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-TICKETREQUEST] TicketRequest")
public class TicketRequestTest {

	@Test
	public void testGetDescription() {
		TicketRequest ticketRequest = new TicketRequest(
			new JSONObject(
			).put(
				"answerRejected", true
			).put(
				"componentKey", " content "
			).put(
				"confirmedIssueKey", " LPD-1 "
			).put(
				"description", "  First line\n\nSecond line \n"
			).put(
				"dismissedIssueKey", " LPD-2 "
			).put(
				"environmentExternalReferenceCode", " ENV-1 "
			).put(
				"environmentType", " production "
			).put(
				"offeringKey", " saas "
			).put(
				"requestId", " request-0001 "
			).put(
				"summary", " Printer fails "
			).put(
				"systemStatusKey", " unstable "
			).put(
				"version", " 7.4 "
			));

		Assertions.assertTrue(ticketRequest.isAnswerRejected());
		Assertions.assertEquals("content", ticketRequest.getComponentKey());
		Assertions.assertEquals("LPD-1", ticketRequest.getConfirmedIssueKey());
		Assertions.assertEquals(
			"  First line\n\nSecond line \n", ticketRequest.getDescription());
		Assertions.assertEquals("LPD-2", ticketRequest.getDismissedIssueKey());
		Assertions.assertEquals(
			"ENV-1", ticketRequest.getEnvironmentExternalReferenceCode());
		Assertions.assertEquals(
			"production", ticketRequest.getEnvironmentType());
		Assertions.assertEquals(List.of(), ticketRequest.getMalformedFields());
		Assertions.assertEquals("saas", ticketRequest.getOfferingKey());
		Assertions.assertEquals("request-0001", ticketRequest.getRequestId());
		Assertions.assertEquals("Printer fails", ticketRequest.getSummary());
		Assertions.assertEquals("unstable", ticketRequest.getSystemStatusKey());
		Assertions.assertEquals("7.4", ticketRequest.getVersion());
	}

	@Test
	public void testGetMalformedFieldsWhenFieldIsNotText() {
		ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();

		TicketRequest ticketRequest = new TicketRequest(
			new JSONObject(
			).put(
				"description", threadLocalRandom.nextInt()
			).put(
				"offeringKey", new JSONArray()
			).put(
				"summary", true
			));

		Assertions.assertEquals("", ticketRequest.getDescription());
		Assertions.assertEquals(
			List.of("description", "summary", "offeringKey"),
			ticketRequest.getMalformedFields());
	}

	@Test
	public void testGetMalformedFieldsWhenFieldsAreAbsent() {
		TicketRequest ticketRequest = new TicketRequest(new JSONObject());

		Assertions.assertFalse(ticketRequest.isAnswerRejected());
		Assertions.assertEquals("", ticketRequest.getDescription());
		Assertions.assertEquals(List.of(), ticketRequest.getMalformedFields());
		Assertions.assertEquals("", ticketRequest.getRequestId());
		Assertions.assertEquals("", ticketRequest.getSummary());
	}

	@Test
	public void testIsAnswerRejectedWhenAnswerRejectedIsNotBoolean() {
		TicketRequest ticketRequest = new TicketRequest(
			new JSONObject(
			).put(
				"answerRejected", "true"
			));

		Assertions.assertFalse(ticketRequest.isAnswerRejected());
		Assertions.assertEquals(
			List.of("answerRejected"), ticketRequest.getMalformedFields());
	}

	@Test
	public void testIsAnswerRejectedWhenAnswerRejectedIsNull() {
		TicketRequest ticketRequest = new TicketRequest(
			new JSONObject(
			).put(
				"answerRejected", JSONObject.NULL
			).put(
				"version", JSONObject.NULL
			));

		Assertions.assertFalse(ticketRequest.isAnswerRejected());
		Assertions.assertEquals(List.of(), ticketRequest.getMalformedFields());
		Assertions.assertEquals("", ticketRequest.getVersion());
	}

}