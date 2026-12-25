/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * @author Ibai Ruiz
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AnalysisRunStatus {

	public static AnalysisRunStatus of(AnalysisRun analysisRun) {
		TicketAnalysisResult ticketAnalysisResult = analysisRun.getResult();

		return new AnalysisRunStatus(
			(ticketAnalysisResult != null) ? _toMap(ticketAnalysisResult) :
				null,
			analysisRun.getRunId(), analysisRun.getStage());
	}

	public Map<String, Object> getResult() {
		return _result;
	}

	public String getRunId() {
		return _runId;
	}

	public String getStage() {
		return _stage;
	}

	public boolean isDone() {
		if (_result != null) {
			return true;
		}

		return false;
	}

	private static void _put(
		Map<String, Object> map, String name, String value) {

		if (Validator.isNotNull(value)) {
			map.put(name, value);
		}
	}

	private static Map<String, Object> _toAnswerMap(
		TicketAnalysisResult.Answer answer) {

		Map<String, Object> map = new LinkedHashMap<>();

		map.put(
			"sources",
			TransformUtil.transform(
				answer.getSources(), AnalysisRunStatus::_toSourceMap));
		map.put("text", answer.getText());

		return map;
	}

	private static Map<String, Object> _toKnownIssueMap(
		TicketAnalysisResult.KnownIssue knownIssue) {

		Map<String, Object> map = new LinkedHashMap<>();

		map.put("fixStatus", knownIssue.getFixStatus());

		_put(map, "fixVersion", knownIssue.getFixVersion());
		_put(map, "includedInVersion", knownIssue.getIncludedInVersion());

		map.put("key", knownIssue.getKey());
		map.put("summary", knownIssue.getSummary());
		map.put("title", knownIssue.getTitle());

		_put(map, "url", knownIssue.getURL());

		return map;
	}

	private static Map<String, Object> _toMap(
		TicketAnalysisResult ticketAnalysisResult) {

		Map<String, Object> map = new LinkedHashMap<>();

		String status = ticketAnalysisResult.getStatus();

		map.put("status", status);

		if (Objects.equals(status, TicketAnalysisResult.STATUS_NEEDS_DETAILS)) {
			map.put("questions", ticketAnalysisResult.getQuestions());
		}
		else if (Objects.equals(
					status, TicketAnalysisResult.STATUS_NEEDS_ENGINEER)) {

			map.put("reason", ticketAnalysisResult.getReason());
		}
		else if (Objects.equals(
					status, TicketAnalysisResult.STATUS_SUGGESTED)) {

			TicketAnalysisResult.Answer answer =
				ticketAnalysisResult.getAnswer();

			if (answer != null) {
				map.put("answer", _toAnswerMap(answer));
			}

			TicketAnalysisResult.KnownIssue knownIssue =
				ticketAnalysisResult.getKnownIssue();

			if (knownIssue != null) {
				map.put("knownIssue", _toKnownIssueMap(knownIssue));
			}

			map.put(
				"suggestion",
				_toSuggestionMap(ticketAnalysisResult.getSuggestion()));
		}

		return map;
	}

	private static Map<String, Object> _toSourceMap(
		TicketAnalysisResult.Source source) {

		Map<String, Object> map = new LinkedHashMap<>();

		map.put("title", source.getTitle());
		map.put("url", source.getURL());

		return map;
	}

	private static Map<String, Object> _toSuggestionMap(
		TicketAnalysisResult.Suggestion suggestion) {

		Map<String, Object> map = new LinkedHashMap<>();

		if (suggestion == null) {
			return map;
		}

		_put(map, "componentKey", suggestion.getComponentKey());
		_put(map, "summary", suggestion.getSummary());
		_put(map, "systemStatusKey", suggestion.getSystemStatusKey());

		return map;
	}

	private AnalysisRunStatus(
		Map<String, Object> result, String runId, String stage) {

		_result = result;
		_runId = runId;
		_stage = stage;
	}

	private final Map<String, Object> _result;
	private final String _runId;
	private final String _stage;

}