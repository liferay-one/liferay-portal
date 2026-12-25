/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringPool;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * @author Ibai Ruiz
 */
public class AgentBodyUtil {

	public static JSONObject parse(String body, List<String> keys) {
		if ((body == null) || body.isEmpty()) {
			return new JSONObject();
		}

		try {
			JSONTokener jsonTokener = new JSONTokener(body);

			JSONObject jsonObject = new JSONObject(jsonTokener);

			if (jsonTokener.nextClean() != 0) {
				throw new JSONException("The body has text after the object");
			}

			return jsonObject;
		}
		catch (JSONException jsonException) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"Unable to parse the body as JSON, so it is read as a " +
						"template",
					jsonException);
			}

			return parseTemplateBody(body, keys);
		}
	}

	public static JSONObject parseTemplateBody(String body, List<String> keys) {
		JSONObject jsonObject = new JSONObject();

		if ((body == null) || (keys == null)) {
			return jsonObject;
		}

		List<MatchResult> matchResults = new ArrayList<>();

		Matcher matcher = _keyPattern.matcher(body);

		while (matcher.find()) {
			if (!keys.contains(matcher.group(1))) {
				continue;
			}

			matchResults.add(matcher.toMatchResult());
		}

		List<MatchResult> selectedMatchResults = TransformUtil.transform(
			keys, key -> _select(body, key, matchResults));

		selectedMatchResults.sort(Comparator.comparingInt(MatchResult::start));

		for (int i = 0; i < selectedMatchResults.size(); i++) {
			MatchResult matchResult = selectedMatchResults.get(i);

			String value = null;

			if ((i + 1) < selectedMatchResults.size()) {
				MatchResult nextMatchResult = selectedMatchResults.get(i + 1);

				value = _replaceFirst(
					_closingQuoteAndCommaPattern,
					_slice(body, nextMatchResult.start(), matchResult.end()));
			}
			else {
				int index = body.lastIndexOf('}');

				if (index < 0) {
					index = Math.max(body.length() - 1, 0);
				}

				value = _replaceFirst(
					_closingQuotePattern,
					_slice(body, index, matchResult.end()));
			}

			jsonObject.put(matchResult.group(1), value);
		}

		return jsonObject;
	}

	private static boolean _isLineStart(String body, int index) {
		Matcher matcher = _lineStartPattern.matcher(
			body.substring(Math.max(0, index - 200), index));

		return matcher.find();
	}

	private static String _replaceFirst(Pattern pattern, String text) {
		Matcher matcher = pattern.matcher(text);

		return matcher.replaceFirst(StringPool.BLANK);
	}

	private static MatchResult _select(
		String body, String key, List<MatchResult> matchResults) {

		List<MatchResult> keyMatchResults = new ArrayList<>();
		List<MatchResult> lineStartMatchResults = new ArrayList<>();

		for (MatchResult matchResult : matchResults) {
			if (!key.equals(matchResult.group(1))) {
				continue;
			}

			keyMatchResults.add(matchResult);

			if (!_isLineStart(body, matchResult.start())) {
				continue;
			}

			lineStartMatchResults.add(matchResult);
		}

		if (keyMatchResults.isEmpty()) {
			return null;
		}

		List<MatchResult> candidateMatchResults = keyMatchResults;

		if (!lineStartMatchResults.isEmpty()) {
			candidateMatchResults = lineStartMatchResults;
		}

		if (key.equals("user")) {
			return candidateMatchResults.get(candidateMatchResults.size() - 1);
		}

		return candidateMatchResults.get(0);
	}

	private static String _slice(String body, int end, int start) {
		if (start >= end) {
			return StringPool.BLANK;
		}

		return body.substring(start, end);
	}

	private static final Log _log = LogFactory.getLog(AgentBodyUtil.class);

	private static final Pattern _closingQuoteAndCommaPattern = Pattern.compile(
		"\"\\s*,\\s*\\z", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern _closingQuotePattern = Pattern.compile(
		"\"\\s*\\z", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern _keyPattern = Pattern.compile(
		"\"([A-Za-z]+)\"\\s*:\\s*\"", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern _lineStartPattern = Pattern.compile(
		"[{,]\\r?\\n\\t+\\z");

}