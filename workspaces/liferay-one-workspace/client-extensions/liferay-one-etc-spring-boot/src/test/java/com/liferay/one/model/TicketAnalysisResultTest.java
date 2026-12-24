/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-TICKETANALYSISRESULT] TicketAnalysisResult")
public class TicketAnalysisResultTest {

	@Test
	public void testNeedsDetailsKeepsACopyOfTheQuestions() {
		List<String> questions = new ArrayList<>(List.of("What error?"));

		TicketAnalysisResult ticketAnalysisResult =
			TicketAnalysisResult.needsDetails(questions);

		questions.add("Since when?");

		Assertions.assertEquals(
			List.of("What error?"), ticketAnalysisResult.getQuestions());
		Assertions.assertEquals("", ticketAnalysisResult.getReason());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_NEEDS_DETAILS,
			ticketAnalysisResult.getStatus());
		Assertions.assertNull(ticketAnalysisResult.getSuggestion());
	}

	@Test
	public void testNeedsEngineerKeepsTheReason() {
		TicketAnalysisResult ticketAnalysisResult =
			TicketAnalysisResult.needsEngineer(
				TicketAnalysisResult.REASON_LIFERAY_ACTION);

		List<String> questions = ticketAnalysisResult.getQuestions();

		Assertions.assertTrue(questions.isEmpty());

		Assertions.assertEquals(
			"liferay-action", ticketAnalysisResult.getReason());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_NEEDS_ENGINEER,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testStatusAndReasonConstants() {
		Assertions.assertEquals(
			"critical", TicketAnalysisResult.REASON_CRITICAL);
		Assertions.assertEquals(
			"human-requested", TicketAnalysisResult.REASON_HUMAN_REQUESTED);
		Assertions.assertEquals(
			"liferay-action", TicketAnalysisResult.REASON_LIFERAY_ACTION);
		Assertions.assertEquals(
			"needs-details", TicketAnalysisResult.STATUS_NEEDS_DETAILS);
		Assertions.assertEquals(
			"needs-engineer", TicketAnalysisResult.STATUS_NEEDS_ENGINEER);
		Assertions.assertEquals(
			"suggested", TicketAnalysisResult.STATUS_SUGGESTED);
		Assertions.assertEquals(
			"unavailable", TicketAnalysisResult.STATUS_UNAVAILABLE);
	}

	@Test
	public void testSuggestedKeepsTheAnswerTheKnownIssueAndTheSuggestion() {
		TicketAnalysisResult.Answer answer = new TicketAnalysisResult.Answer(
			List.of(
				new TicketAnalysisResult.Source(
					String.valueOf(UUID.randomUUID()),
					String.valueOf(UUID.randomUUID()))),
			"Open the Control Panel");
		TicketAnalysisResult.KnownIssue knownIssue =
			new TicketAnalysisResult.KnownIssue(
				"available", "7.4.13-u120", "7.4.13-u130", "LPD-1", "Summary",
				"Title", "https://liferay.atlassian.net/browse/LPD-1");
		TicketAnalysisResult.Suggestion suggestion =
			new TicketAnalysisResult.Suggestion("search", "A summary", "down");

		TicketAnalysisResult ticketAnalysisResult =
			TicketAnalysisResult.suggested(answer, knownIssue, suggestion);

		Assertions.assertSame(answer, ticketAnalysisResult.getAnswer());
		Assertions.assertSame(knownIssue, ticketAnalysisResult.getKnownIssue());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());
		Assertions.assertSame(suggestion, ticketAnalysisResult.getSuggestion());

		List<TicketAnalysisResult.Source> sources = answer.getSources();

		Assertions.assertEquals(1, sources.size());

		Assertions.assertEquals("Open the Control Panel", answer.getText());
		Assertions.assertEquals("available", knownIssue.getFixStatus());
		Assertions.assertEquals("7.4.13-u120", knownIssue.getFixVersion());
		Assertions.assertEquals(
			"7.4.13-u130", knownIssue.getIncludedInVersion());
		Assertions.assertEquals("LPD-1", knownIssue.getKey());
		Assertions.assertEquals("Summary", knownIssue.getSummary());
		Assertions.assertEquals("Title", knownIssue.getTitle());
		Assertions.assertEquals(
			"https://liferay.atlassian.net/browse/LPD-1", knownIssue.getURL());
		Assertions.assertEquals("search", suggestion.getComponentKey());
		Assertions.assertEquals("A summary", suggestion.getSummary());
		Assertions.assertEquals("down", suggestion.getSystemStatusKey());
	}

	@Test
	public void testUnavailableKeepsTheErrorCode() {
		TicketAnalysisResult ticketAnalysisResult =
			TicketAnalysisResult.unavailable(
				AgentCallResult.ERROR_CODE_TIMEOUT);

		Assertions.assertNull(ticketAnalysisResult.getAnswer());
		Assertions.assertEquals("timeout", ticketAnalysisResult.getErrorCode());
		Assertions.assertNull(ticketAnalysisResult.getKnownIssue());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_UNAVAILABLE,
			ticketAnalysisResult.getStatus());
	}

}