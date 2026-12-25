/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * @author Ibai Ruiz
 */
public class KnownIssueUtil {

	public static final String JIRA_BROWSE_URL =
		"https://liferay.atlassian.net/browse";

	public static String getFirstSentence(int maxLength, String text) {
		String sentence = _collapseWhitespace(text);

		Matcher matcher = _sentenceEndPattern.matcher(sentence);

		if (matcher.find()) {
			sentence = sentence.substring(0, matcher.start() + 1);
		}

		if (sentence.length() <= maxLength) {
			return sentence;
		}

		String cut = StringUtil.trimTrailing(
			sentence.substring(0, Math.max(maxLength - 1, 0)));

		return cut + _ELLIPSIS;
	}

	public static String getFirstSentence(String text) {
		return getFirstSentence(120, text);
	}

	public static JSONObject getFixStatus(JSONObject issueJSONObject) {
		String status = StringUtil.toLowerCase(
			issueJSONObject.optString("status", StringPool.BLANK), Locale.ROOT);

		Matcher matcher = _inProgressStatusPattern.matcher(status);

		if (matcher.find()) {
			return new JSONObject(
			).put(
				"fixStatus", "in-progress"
			);
		}

		List<String> fixVersions = _getFixVersions(issueJSONObject);

		if (!fixVersions.isEmpty()) {
			return new JSONObject(
			).put(
				"fixStatus", "available"
			).put(
				"fixVersion",
				StringUtil.merge(
					fixVersions.subList(0, Math.min(fixVersions.size(), 3)),
					StringPool.COMMA_AND_SPACE)
			);
		}

		String resolution = StringUtil.toLowerCase(
			issueJSONObject.optString("resolution", StringPool.BLANK),
			Locale.ROOT);

		if (resolution.equals("fixed")) {
			return new JSONObject(
			).put(
				"fixStatus", "available"
			);
		}

		return new JSONObject(
		).put(
			"fixStatus", "none"
		);
	}

	public static JSONObject getKnownIssueEvent(
		int index, JSONObject issueJSONObject) {

		return getKnownIssueEvent(StringPool.BLANK, index, issueJSONObject);
	}

	public static JSONObject getKnownIssueEvent(
		String alreadyIn, int index, JSONObject issueJSONObject) {

		String key = StringUtil.toUpperCase(
			issueJSONObject.optString("key", StringPool.BLANK), Locale.ROOT);

		boolean publicKey = isPublicKey(key);

		String title = StringUtil.trim(
			issueJSONObject.optString("summary", StringPool.BLANK));

		if (title.isEmpty()) {
			title = "Known issue";
		}

		JSONObject bugJSONObject = getFixStatus(issueJSONObject);

		if (Validator.isNotNull(alreadyIn)) {
			bugJSONObject.put("alreadyIn", alreadyIn);
		}

		if (publicKey) {
			bugJSONObject.put(
				"key", key
			).put(
				"url", JIRA_BROWSE_URL + StringPool.SLASH + key
			);
		}

		return new JSONObject(
		).put(
			"bug",
			bugJSONObject.put(
				"summary",
				getPlainSummary(
					issueJSONObject.optString("description", StringPool.BLANK))
			).put(
				"title", title
			)
		).put(
			"id", publicKey ? key : "known-issue-" + (index + 1)
		).put(
			"type", "known_bug"
		);
	}

	public static String getPlainSummary(String description) {
		return getPlainSummary(description, 280);
	}

	public static String getPlainSummary(String description, int maxLength) {
		String text = StringPool.BLANK;

		if (description != null) {
			text = description;
		}

		text = _replaceAll(_codeBlockPattern, StringPool.SPACE, text);
		text = _replaceAll(_macroPattern, StringPool.SPACE, text);
		text = _replaceAll(_linkPattern, "$1", text);

		Matcher headingMatcher = _headingPattern.matcher(text);

		text = headingMatcher.replaceAll(
			matchResult -> {
				String heading = matchResult.group(1);

				Matcher matcher = _headingEndPattern.matcher(heading);

				if (!matcher.find()) {
					heading += StringPool.COLON;
				}

				return Matcher.quoteReplacement(heading);
			});

		text = _replaceAll(_emphasisPattern, "$1", text);

		text = _collapseWhitespace(text);

		if (text.length() <= maxLength) {
			return text;
		}

		String cut = text.substring(0, maxLength);

		int index = cut.lastIndexOf(". ");

		if (index > (maxLength / 2.0)) {
			return cut.substring(0, index + 1);
		}

		String trimmedCut = StringUtil.trimTrailing(cut);

		return trimmedCut + _ELLIPSIS;
	}

	public static boolean isPublicKey(String key) {
		if (key == null) {
			return false;
		}

		Matcher matcher = _publicKeyPattern.matcher(key);

		return matcher.matches();
	}

	private static String _collapseWhitespace(String text) {
		if (text == null) {
			return StringPool.BLANK;
		}

		return StringUtil.trim(
			_replaceAll(_whitespacePattern, StringPool.SPACE, text));
	}

	private static List<String> _getFixVersions(JSONObject issueJSONObject) {
		List<String> fixVersions = new ArrayList<>();

		JSONArray fixVersionsJSONArray = issueJSONObject.optJSONArray(
			"fixVersions");

		if (fixVersionsJSONArray == null) {
			return fixVersions;
		}

		for (int i = 0; i < fixVersionsJSONArray.length(); i++) {
			String fixVersion = fixVersionsJSONArray.optString(
				i, StringPool.BLANK);

			if (fixVersion.isEmpty() ||
				StringUtil.equalsIgnoreCase(fixVersion, "master")) {

				continue;
			}

			fixVersions.add(fixVersion);
		}

		return fixVersions;
	}

	private static String _replaceAll(
		Pattern pattern, String replacement, String text) {

		Matcher matcher = pattern.matcher(text);

		return matcher.replaceAll(replacement);
	}

	private static final String _ELLIPSIS = "\u2026";

	private static final Pattern _codeBlockPattern = Pattern.compile(
		"\\{(code|noformat)[^}]*\\}[\\s\\S]*?\\{\\1\\}");
	private static final Pattern _emphasisPattern = Pattern.compile(
		"[*_]{1,2}([^*_\\n]+)[*_]{1,2}");
	private static final Pattern _headingEndPattern = Pattern.compile(
		"[.:!?]\\z");
	private static final Pattern _headingPattern = Pattern.compile(
		"^h\\d\\.\\s*(.*?)\\s*$", Pattern.MULTILINE);
	private static final Pattern _inProgressStatusPattern = Pattern.compile(
		"review|progress|develop");
	private static final Pattern _linkPattern = Pattern.compile(
		"\\[([^|\\]]+)\\|[^\\]]+\\]");
	private static final Pattern _macroPattern = Pattern.compile(
		"\\{[a-z]+(:[^}]*)?\\}", Pattern.CASE_INSENSITIVE);
	private static final Pattern _publicKeyPattern = Pattern.compile(
		"^LPD-\\d+$");
	private static final Pattern _sentenceEndPattern = Pattern.compile(
		"[.!?](\\s|\\z)");
	private static final Pattern _whitespacePattern = Pattern.compile(
		"\\s+", Pattern.UNICODE_CHARACTER_CLASS);

}