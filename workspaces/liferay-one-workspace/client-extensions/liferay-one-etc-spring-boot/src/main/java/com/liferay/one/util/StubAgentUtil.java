/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ibai Ruiz
 */
public class StubAgentUtil {

	public static final String SCENARIO_CRITICAL = "critical";

	public static final String SCENARIO_HOW_TO = "how_to";

	public static final String SCENARIO_ISSUE = "issue";

	public static final String SCENARIO_KNOWN_BUG = "known_bug";

	public static final String SCENARIO_LIFERAY_ACTION = "liferay_action";

	public static final String SCENARIO_PERSON = "person";

	public static final String SCENARIO_VAGUE = "vague";

	public static String getCustomerText(Map<String, String> context) {
		if (context == null) {
			return StringPool.BLANK;
		}

		String request = context.get("request");

		if (request == null) {
			return StringPool.BLANK;
		}

		int index = request.indexOf("\n\n(From the support form:");

		if (index < 0) {
			return request;
		}

		return request.substring(0, index);
	}

	public static String getOutput(Map<String, String> context) {
		String scenario = getScenario(getCustomerText(context));

		if (scenario.equals(SCENARIO_VAGUE)) {
			return _OUTPUT_VAGUE;
		}

		if (scenario.equals(SCENARIO_HOW_TO)) {
			return _OUTPUT_HOW_TO;
		}

		return _OUTPUT_ISSUE;
	}

	public static String getScenario(String request) {
		if (request == null) {
			request = StringPool.BLANK;
		}

		Matcher matcher = _personPattern.matcher(request);

		if (matcher.find()) {
			return SCENARIO_PERSON;
		}

		matcher = _criticalPattern.matcher(request);

		if (matcher.find()) {
			return SCENARIO_CRITICAL;
		}

		matcher = _liferayActionPattern.matcher(request);

		if (matcher.find()) {
			return SCENARIO_LIFERAY_ACTION;
		}

		matcher = _knownBugPattern.matcher(request);

		if (matcher.find()) {
			return SCENARIO_KNOWN_BUG;
		}

		matcher = _howToPattern.matcher(request);

		if (matcher.find()) {
			return SCENARIO_HOW_TO;
		}

		String trimmedRequest = StringUtil.trim(request);

		if (trimmedRequest.isEmpty() ||
			(trimmedRequest.split("\\s+").length < 8)) {

			return SCENARIO_VAGUE;
		}

		return SCENARIO_ISSUE;
	}

	private static final String _OUTPUT_HOW_TO = StringUtil.merge(
		new String[] {
			"This is a **stub answer** (liferay.one.ai.hub.cell.stub=true).",
			StringPool.BLANK, "1. Open the Control Panel.",
			"2. Go to the setting you asked about.", StringPool.BLANK,
			"See [Liferay Learn](https://learn.liferay.com)."
		},
		StringPool.NEW_LINE);

	private static final String _OUTPUT_ISSUE =
		"Stub reply: which organization should the ticket be opened for?";

	private static final String _OUTPUT_VAGUE =
		"Could you tell me what happens exactly, the error message you see, " +
			"and since when?";

	private static final Pattern _criticalPattern = Pattern.compile(
		"\\b(down|outage|unavailable|crash|outofmemory)",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern _howToPattern = Pattern.compile(
		"^\\s*(how|what|where|can i|is there)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern _knownBugPattern = Pattern.compile(
		"(exception|stack ?trace|nullpointer|regression|\\bbugs?\\b|LPD-\\d+)",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern _liferayActionPattern = Pattern.compile(
		"\\b(certificate|portal-ext|propert(y|ies)|reindex|activation key)",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern _personPattern = Pattern.compile(
		"\\b(person|human|engineer|someone)\\b", Pattern.CASE_INSENSITIVE);

}