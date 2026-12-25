/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.AnalysisRun;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.time.Clock;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * @author Ibai Ruiz
 */
@Component
public class AnalysisRunStore {

	public AnalysisRunStore() {
		this(Clock.systemUTC());
	}

	public AnalysisRunStore(Clock clock) {
		_clock = clock;
	}

	public AnalysisRun get(String runId, String userKey) {
		AnalysisRun analysisRun = getByUser(userKey);

		if (analysisRun == null) {
			return null;
		}

		String currentRunId = analysisRun.getRunId();

		if (!Objects.equals(currentRunId, runId)) {
			return null;
		}

		return analysisRun;
	}

	public AnalysisRun getByUser(String userKey) {
		String key = _normalize(userKey);

		if (key.isEmpty()) {
			return null;
		}

		AnalysisRun analysisRun = _analysisRuns.get(key);

		if (analysisRun == null) {
			return null;
		}

		if (_isExpired(analysisRun)) {
			_analysisRuns.remove(key, analysisRun);

			return null;
		}

		return analysisRun;
	}

	public int size() {
		return _analysisRuns.size();
	}

	public synchronized AnalysisRun start(String userKey) {
		String key = _normalize(userKey);

		if (key.isEmpty()) {
			throw new IllegalArgumentException("The user key is blank");
		}

		_removeExpired();

		AnalysisRun previousAnalysisRun = _analysisRuns.get(key);

		if (previousAnalysisRun != null) {
			previousAnalysisRun.stop();
		}
		else {
			while (!_analysisRuns.isEmpty() &&
				   (_analysisRuns.size() >= _getMaxRuns())) {

				_removeOldest();
			}
		}

		AnalysisRun analysisRun = new AnalysisRun(
			String.valueOf(UUID.randomUUID()), _clock.millis(), key);

		_analysisRuns.put(key, analysisRun);

		return analysisRun;
	}

	public boolean stop(String runId, String userKey) {
		AnalysisRun analysisRun = get(runId, userKey);

		if (analysisRun == null) {
			return false;
		}

		analysisRun.stop();

		_analysisRuns.remove(analysisRun.getUserKey(), analysisRun);

		return true;
	}

	private int _getMaxRuns() {
		if (_maxRuns > 0) {
			return _maxRuns;
		}

		return _DEFAULT_MAX_RUNS;
	}

	private long _getTimeToLive() {
		if (_ttlMinutes > 0) {
			return _ttlMinutes * 60 * 1000;
		}

		return _DEFAULT_TTL_MINUTES * 60 * 1000;
	}

	private boolean _isExpired(AnalysisRun analysisRun) {
		if ((_clock.millis() - analysisRun.getStartTime()) >=
				_getTimeToLive()) {

			return true;
		}

		return false;
	}

	private String _normalize(String userKey) {
		if (userKey == null) {
			return StringPool.BLANK;
		}

		return StringUtil.toLowerCase(StringUtil.trim(userKey), Locale.ROOT);
	}

	private void _removeExpired() {
		for (Map.Entry<String, AnalysisRun> entry : _analysisRuns.entrySet()) {
			AnalysisRun analysisRun = entry.getValue();

			if (!_isExpired(analysisRun)) {
				continue;
			}

			analysisRun.stop();

			_analysisRuns.remove(entry.getKey(), analysisRun);
		}
	}

	private void _removeOldest() {
		AnalysisRun oldestAnalysisRun = null;

		for (AnalysisRun analysisRun : _analysisRuns.values()) {
			if ((oldestAnalysisRun != null) &&
				(analysisRun.getStartTime() >=
					oldestAnalysisRun.getStartTime())) {

				continue;
			}

			oldestAnalysisRun = analysisRun;
		}

		if (oldestAnalysisRun != null) {
			oldestAnalysisRun.stop();

			_analysisRuns.remove(
				oldestAnalysisRun.getUserKey(), oldestAnalysisRun);
		}
	}

	private static final int _DEFAULT_MAX_RUNS = 1000;

	private static final long _DEFAULT_TTL_MINUTES = 10;

	private final Map<String, AnalysisRun> _analysisRuns =
		new ConcurrentHashMap<>();
	private final Clock _clock;

	@Value("${liferay.one.ticket.wizard.analysis.run.max:1000}")
	private int _maxRuns = _DEFAULT_MAX_RUNS;

	@Value("${liferay.one.ticket.wizard.analysis.run.ttl.minutes:10}")
	private long _ttlMinutes = _DEFAULT_TTL_MINUTES;

}