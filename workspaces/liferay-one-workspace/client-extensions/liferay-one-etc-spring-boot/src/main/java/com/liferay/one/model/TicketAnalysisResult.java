/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.petra.string.StringPool;

import java.util.List;

/**
 * @author Ibai Ruiz
 */
public class TicketAnalysisResult {

	public static final String REASON_CRITICAL = "critical";

	public static final String REASON_HUMAN_REQUESTED = "human-requested";

	public static final String REASON_LIFERAY_ACTION = "liferay-action";

	public static final String STATUS_NEEDS_DETAILS = "needs-details";

	public static final String STATUS_NEEDS_ENGINEER = "needs-engineer";

	public static final String STATUS_SUGGESTED = "suggested";

	public static final String STATUS_UNAVAILABLE = "unavailable";

	public static TicketAnalysisResult needsDetails(List<String> questions) {
		return new TicketAnalysisResult(
			null, StringPool.BLANK, null, List.copyOf(questions),
			StringPool.BLANK, STATUS_NEEDS_DETAILS, null);
	}

	public static TicketAnalysisResult needsEngineer(String reason) {
		return new TicketAnalysisResult(
			null, StringPool.BLANK, null, List.of(), reason,
			STATUS_NEEDS_ENGINEER, null);
	}

	public static TicketAnalysisResult suggested(
		Answer answer, KnownIssue knownIssue, Suggestion suggestion) {

		return new TicketAnalysisResult(
			answer, StringPool.BLANK, knownIssue, List.of(), StringPool.BLANK,
			STATUS_SUGGESTED, suggestion);
	}

	public static TicketAnalysisResult unavailable(String errorCode) {
		return new TicketAnalysisResult(
			null, errorCode, null, List.of(), StringPool.BLANK,
			STATUS_UNAVAILABLE, null);
	}

	public Answer getAnswer() {
		return _answer;
	}

	public String getErrorCode() {
		return _errorCode;
	}

	public KnownIssue getKnownIssue() {
		return _knownIssue;
	}

	public List<String> getQuestions() {
		return _questions;
	}

	public String getReason() {
		return _reason;
	}

	public String getStatus() {
		return _status;
	}

	public Suggestion getSuggestion() {
		return _suggestion;
	}

	public static class Answer {

		public Answer(List<Source> sources, String text) {
			_sources = List.copyOf(sources);
			_text = text;
		}

		public List<Source> getSources() {
			return _sources;
		}

		public String getText() {
			return _text;
		}

		private final List<Source> _sources;
		private final String _text;

	}

	public static class KnownIssue {

		public KnownIssue(
			String fixStatus, String fixVersion, String includedInVersion,
			String key, String summary, String title, String url) {

			_fixStatus = fixStatus;
			_fixVersion = fixVersion;
			_includedInVersion = includedInVersion;
			_key = key;
			_summary = summary;
			_title = title;
			_url = url;
		}

		public String getFixStatus() {
			return _fixStatus;
		}

		public String getFixVersion() {
			return _fixVersion;
		}

		public String getIncludedInVersion() {
			return _includedInVersion;
		}

		public String getKey() {
			return _key;
		}

		public String getSummary() {
			return _summary;
		}

		public String getTitle() {
			return _title;
		}

		public String getURL() {
			return _url;
		}

		private final String _fixStatus;
		private final String _fixVersion;
		private final String _includedInVersion;
		private final String _key;
		private final String _summary;
		private final String _title;
		private final String _url;

	}

	public static class Source {

		public Source(String title, String url) {
			_title = title;
			_url = url;
		}

		public String getTitle() {
			return _title;
		}

		public String getURL() {
			return _url;
		}

		private final String _title;
		private final String _url;

	}

	public static class Suggestion {

		public Suggestion(
			String componentKey, String summary, String systemStatusKey) {

			_componentKey = componentKey;
			_summary = summary;
			_systemStatusKey = systemStatusKey;
		}

		public String getComponentKey() {
			return _componentKey;
		}

		public String getSummary() {
			return _summary;
		}

		public String getSystemStatusKey() {
			return _systemStatusKey;
		}

		private final String _componentKey;
		private final String _summary;
		private final String _systemStatusKey;

	}

	private TicketAnalysisResult(
		Answer answer, String errorCode, KnownIssue knownIssue,
		List<String> questions, String reason, String status,
		Suggestion suggestion) {

		_answer = answer;
		_errorCode = errorCode;
		_knownIssue = knownIssue;
		_questions = questions;
		_reason = reason;
		_status = status;
		_suggestion = suggestion;
	}

	private final Answer _answer;
	private final String _errorCode;
	private final KnownIssue _knownIssue;
	private final List<String> _questions;
	private final String _reason;
	private final String _status;
	private final Suggestion _suggestion;

}