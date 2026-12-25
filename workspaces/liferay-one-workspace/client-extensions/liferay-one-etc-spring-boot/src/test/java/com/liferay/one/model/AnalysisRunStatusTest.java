/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-ANALYSISRUNSTATUS] AnalysisRunStatus")
public class AnalysisRunStatusTest {

	@Test
	public void testIsDoneWhenRunResultIsNull() {
		AnalysisRun analysisRun = _createAnalysisRun();

		AnalysisRunStatus analysisRunStatus = AnalysisRunStatus.of(analysisRun);

		Assertions.assertFalse(analysisRunStatus.isDone());
		Assertions.assertNull(analysisRunStatus.getResult());
		Assertions.assertEquals("run-1", analysisRunStatus.getRunId());
		Assertions.assertEquals(
			AnalysisRun.STAGE_CHECKING_DOCUMENTATION,
			analysisRunStatus.getStage());

		JsonNode jsonNode = _toJSON(analysisRunStatus);

		Assertions.assertEquals(
			List.of("done", "runId", "stage"), _getNames(jsonNode));

		JsonNode doneJsonNode = jsonNode.get("done");

		Assertions.assertFalse(doneJsonNode.asBoolean());
	}

	@Test
	public void testOfWhenResultPartsAreBlank() {
		JsonNode resultJsonNode = _toResult(
			TicketAnalysisResult.suggested(
				null,
				new TicketAnalysisResult.KnownIssue(
					String.valueOf(UUID.randomUUID()), "", "",
					String.valueOf(UUID.randomUUID()),
					String.valueOf(UUID.randomUUID()),
					String.valueOf(UUID.randomUUID()), ""),
				new TicketAnalysisResult.Suggestion(
					"", String.valueOf(UUID.randomUUID()), "")));

		Assertions.assertEquals(
			List.of("knownIssue", "status", "suggestion"),
			_getNames(resultJsonNode));
		Assertions.assertEquals(
			List.of("fixStatus", "key", "summary", "title"),
			_getNames(resultJsonNode.get("knownIssue")));
		Assertions.assertEquals(
			List.of("summary"), _getNames(resultJsonNode.get("suggestion")));
	}

	@Test
	public void testOfWhenResultSuggestionIsNull() {
		JsonNode resultJsonNode = _toResult(
			TicketAnalysisResult.suggested(null, null, null));

		Assertions.assertEquals(
			List.of("status", "suggestion"), _getNames(resultJsonNode));

		JsonNode suggestionJsonNode = resultJsonNode.get("suggestion");

		Assertions.assertEquals(0, suggestionJsonNode.size());
	}

	@Test
	public void testOfWithNeedsDetailsResult() {
		JsonNode resultJsonNode = _toResult(
			TicketAnalysisResult.needsDetails(List.of("Which page?", "When?")));

		Assertions.assertEquals(
			List.of("questions", "status"), _getNames(resultJsonNode));
		Assertions.assertEquals(
			"Which page?", _getText(resultJsonNode, "/questions/0"));
		Assertions.assertEquals(
			"When?", _getText(resultJsonNode, "/questions/1"));
		Assertions.assertEquals(
			"needs-details", _getText(resultJsonNode, "/status"));
	}

	@Test
	public void testOfWithNeedsEngineerResult() {
		JsonNode resultJsonNode = _toResult(
			TicketAnalysisResult.needsEngineer(
				TicketAnalysisResult.REASON_CRITICAL));

		Assertions.assertEquals(
			List.of("reason", "status"), _getNames(resultJsonNode));
		Assertions.assertEquals(
			"critical", _getText(resultJsonNode, "/reason"));
		Assertions.assertEquals(
			"needs-engineer", _getText(resultJsonNode, "/status"));
	}

	@Test
	public void testOfWithSuggestedResult() {
		AnalysisRun analysisRun = _createAnalysisRun();

		analysisRun.advanceStage(AnalysisRun.STAGE_PREPARING_TICKET);

		String text = String.valueOf(UUID.randomUUID());

		analysisRun.complete(
			TicketAnalysisResult.suggested(
				new TicketAnalysisResult.Answer(
					List.of(
						new TicketAnalysisResult.Source(
							String.valueOf(UUID.randomUUID()),
							"https://learn.liferay.com/backups")),
					text),
				new TicketAnalysisResult.KnownIssue(
					"available", "2026.Q1.2", "2026.Q1.3", "LPD-1",
					String.valueOf(UUID.randomUUID()),
					String.valueOf(UUID.randomUUID()),
					"https://liferay.atlassian.net/browse/LPD-1"),
				new TicketAnalysisResult.Suggestion(
					"content", String.valueOf(UUID.randomUUID()), "unstable")));

		AnalysisRunStatus analysisRunStatus = AnalysisRunStatus.of(analysisRun);

		Assertions.assertTrue(analysisRunStatus.isDone());
		Assertions.assertEquals(
			AnalysisRun.STAGE_PREPARING_TICKET, analysisRunStatus.getStage());

		JsonNode jsonNode = _toJSON(analysisRunStatus);

		JsonNode doneJsonNode = jsonNode.get("done");

		Assertions.assertTrue(doneJsonNode.asBoolean());

		JsonNode resultJsonNode = jsonNode.get("result");

		Assertions.assertEquals(
			List.of("answer", "knownIssue", "status", "suggestion"),
			_getNames(resultJsonNode));
		Assertions.assertEquals(
			"suggested", _getText(resultJsonNode, "/status"));

		JsonNode answerJsonNode = resultJsonNode.get("answer");

		Assertions.assertEquals(
			List.of("sources", "text"), _getNames(answerJsonNode));

		JsonNode sourcesJsonNode = answerJsonNode.get("sources");

		JsonNode sourceJsonNode = sourcesJsonNode.get(0);

		Assertions.assertEquals(
			List.of("title", "url"), _getNames(sourceJsonNode));
		Assertions.assertEquals(
			"https://learn.liferay.com/backups",
			_getText(sourceJsonNode, "/url"));

		Assertions.assertEquals(text, _getText(answerJsonNode, "/text"));

		JsonNode knownIssueJsonNode = resultJsonNode.get("knownIssue");

		Assertions.assertEquals(
			List.of(
				"fixStatus", "fixVersion", "includedInVersion", "key",
				"summary", "title", "url"),
			_getNames(knownIssueJsonNode));
		Assertions.assertEquals(
			"available", _getText(knownIssueJsonNode, "/fixStatus"));
		Assertions.assertEquals("LPD-1", _getText(knownIssueJsonNode, "/key"));

		JsonNode suggestionJsonNode = resultJsonNode.get("suggestion");

		Assertions.assertEquals(
			List.of("componentKey", "summary", "systemStatusKey"),
			_getNames(suggestionJsonNode));
		Assertions.assertEquals(
			"content", _getText(suggestionJsonNode, "/componentKey"));
		Assertions.assertEquals(
			"unstable", _getText(suggestionJsonNode, "/systemStatusKey"));
	}

	@Test
	public void testOfWithUnavailableResult() {
		JsonNode resultJsonNode = _toResult(
			TicketAnalysisResult.unavailable("timeout"));

		Assertions.assertEquals(List.of("status"), _getNames(resultJsonNode));
		Assertions.assertEquals(
			"unavailable", _getText(resultJsonNode, "/status"));

		String resultJSON = resultJsonNode.toString();

		Assertions.assertFalse(resultJSON.contains("timeout"));
	}

	private AnalysisRun _createAnalysisRun() {
		return new AnalysisRun("run-1", 0, "user@example.com");
	}

	private List<String> _getNames(JsonNode jsonNode) {
		List<String> names = new ArrayList<>();

		Iterator<String> iterator = jsonNode.fieldNames();

		iterator.forEachRemaining(names::add);

		Collections.sort(names);

		return names;
	}

	private String _getText(JsonNode jsonNode, String pointer) {
		JsonNode valueJsonNode = jsonNode.at(pointer);

		return valueJsonNode.asText();
	}

	private JsonNode _toJSON(AnalysisRunStatus analysisRunStatus) {
		return _objectMapper.valueToTree(analysisRunStatus);
	}

	private JsonNode _toResult(TicketAnalysisResult ticketAnalysisResult) {
		AnalysisRun analysisRun = _createAnalysisRun();

		analysisRun.complete(ticketAnalysisResult);

		JsonNode jsonNode = _toJSON(AnalysisRunStatus.of(analysisRun));

		return jsonNode.get("result");
	}

	private final ObjectMapper _objectMapper = new ObjectMapper();

}