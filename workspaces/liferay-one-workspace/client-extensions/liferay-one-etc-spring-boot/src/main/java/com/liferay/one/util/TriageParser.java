/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ibai Ruiz
 */
public class TriageParser {

	public static final String EXIT_REASON_CRITICAL = "critical";

	public static final String EXIT_REASON_HUMAN_REQUESTED = "human_requested";

	public static final String EXIT_REASON_LIFERAY_ACTION = "liferay_action";

	public static String getComponent(
		List<String> componentOptions, Map<String, String> triage) {

		if ((componentOptions == null) || (triage == null)) {
			return StringPool.BLANK;
		}

		String component = StringUtil.trim(_normalize(triage.get("component")));

		if (component.isEmpty()) {
			return StringPool.BLANK;
		}

		for (String componentOption : componentOptions) {
			if (!component.equals(
					StringUtil.toLowerCase(componentOption, Locale.ROOT))) {

				continue;
			}

			return componentOption;
		}

		return StringPool.BLANK;
	}

	public static String getExitReason(Map<String, String> triage) {
		if (_isYes("wantsPerson", triage)) {
			return EXIT_REASON_HUMAN_REQUESTED;
		}

		if (_isYes("critical", triage)) {
			return EXIT_REASON_CRITICAL;
		}

		if (_isYes("needsLiferayAction", triage)) {
			return EXIT_REASON_LIFERAY_ACTION;
		}

		return StringPool.BLANK;
	}

	public static boolean isHowToQuestion(Map<String, String> triage) {
		if (triage == null) {
			return false;
		}

		return Objects.equals(
			_normalize(triage.get("type")), "how_to_question");
	}

	public static Map<String, String> parse(String text) {
		Map<String, String> triage = new LinkedHashMap<>();

		if (text == null) {
			return triage;
		}

		for (String line : text.split("\n", -1)) {
			Matcher matcher = _linePattern.matcher(line);

			if (!matcher.find()) {
				continue;
			}

			Matcher valueMatcher = _valueDecorationPattern.matcher(
				matcher.group(2));

			triage.put(matcher.group(1), valueMatcher.replaceAll(""));
		}

		return triage;
	}

	private static boolean _isYes(String key, Map<String, String> triage) {
		if (triage == null) {
			return false;
		}

		return Objects.equals(_normalize(triage.get(key)), "yes");
	}

	private static String _normalize(String value) {
		if (value == null) {
			return StringPool.BLANK;
		}

		return StringUtil.toLowerCase(value, Locale.ROOT);
	}

	private static final Pattern _linePattern = Pattern.compile(
		"^\\s*([A-Za-z]+)\\s*:\\s*(.*?)\\s*\\z",
		Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern _valueDecorationPattern = Pattern.compile(
		"^[*_`\"']+|[*_`\"'.]+\\z");

}