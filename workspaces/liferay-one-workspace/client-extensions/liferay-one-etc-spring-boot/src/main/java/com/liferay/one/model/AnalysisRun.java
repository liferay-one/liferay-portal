/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.petra.string.StringPool;

import java.util.ArrayList;
import java.util.List;

/**
 * @author Ibai Ruiz
 */
public class AnalysisRun {

	public static final String STAGE_CHECKING_DOCUMENTATION =
		"checking-liferay-documentation";

	public static final String STAGE_LOOKING_FOR_KNOWN_ISSUES =
		"looking-for-known-issues";

	public static final String STAGE_PREPARING_TICKET = "preparing-your-ticket";

	public AnalysisRun(String runId, long startTime, String userKey) {
		_runId = runId;
		_startTime = startTime;
		_userKey = userKey;
	}

	public synchronized boolean advanceStage(String stage) {
		if (stage == null) {
			return false;
		}

		int index = _stages.indexOf(stage);

		if (index <= _stages.indexOf(_stage)) {
			return false;
		}

		_stage = stage;

		return true;
	}

	public synchronized boolean complete(TicketAnalysisResult result) {
		if (_stopped || (_result != null)) {
			return false;
		}

		_result = result;

		return true;
	}

	public synchronized List<String> getMatchKeys() {
		return _matchKeys;
	}

	public synchronized TicketAnalysisResult getResult() {
		return _result;
	}

	public String getRunId() {
		return _runId;
	}

	public synchronized String getStage() {
		return _stage;
	}

	public long getStartTime() {
		return _startTime;
	}

	public synchronized String getTriage() {
		return _triage;
	}

	public String getUserKey() {
		return _userKey;
	}

	public synchronized boolean isCompleted() {
		if (_result != null) {
			return true;
		}

		return false;
	}

	public synchronized boolean isStopped() {
		return _stopped;
	}

	public synchronized void setMatchKeys(List<String> matchKeys) {
		_matchKeys = List.copyOf(new ArrayList<>(matchKeys));
	}

	public synchronized void setTriage(String triage) {
		_triage = triage;
	}

	public synchronized void stop() {
		_stopped = true;
		_result = null;
	}

	private static final List<String> _stages = List.of(
		STAGE_CHECKING_DOCUMENTATION, STAGE_LOOKING_FOR_KNOWN_ISSUES,
		STAGE_PREPARING_TICKET);

	private List<String> _matchKeys = List.of();
	private TicketAnalysisResult _result;
	private final String _runId;
	private String _stage = STAGE_CHECKING_DOCUMENTATION;
	private final long _startTime;
	private boolean _stopped;
	private String _triage = StringPool.BLANK;
	private final String _userKey;

}