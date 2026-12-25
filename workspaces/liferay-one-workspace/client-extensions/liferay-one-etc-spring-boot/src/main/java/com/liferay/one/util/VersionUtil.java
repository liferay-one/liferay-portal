/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ibai Ruiz
 */
public class VersionUtil {

	public static boolean isVersionGiven(String text) {
		String value = StringPool.BLANK;

		if (text != null) {
			value = StringUtil.trim(text);
		}

		String normalizedVersion = normalizeVersion(value);

		if (!normalizedVersion.isEmpty()) {
			return true;
		}

		Matcher matcher = _digitPattern.matcher(value);

		if (!matcher.find()) {
			return false;
		}

		return !_placeholders.contains(
			StringUtil.toLowerCase(value, Locale.ROOT));
	}

	public static String normalizeVersion(String text) {
		if (text == null) {
			return StringPool.BLANK;
		}

		Matcher quarterlyReleaseMatcher = _quarterlyReleasePattern.matcher(
			text);

		if (quarterlyReleaseMatcher.find()) {
			String patch = quarterlyReleaseMatcher.group(3);

			if (patch == null) {
				return StringBundler.concat(
					quarterlyReleaseMatcher.group(1), ".Q",
					quarterlyReleaseMatcher.group(2));
			}

			return StringBundler.concat(
				quarterlyReleaseMatcher.group(1), ".Q",
				quarterlyReleaseMatcher.group(2), ".", patch);
		}

		Matcher sevenXMatcher = _sevenXPattern.matcher(text);

		if (!sevenXMatcher.find()) {
			return StringPool.BLANK;
		}

		String micro = sevenXMatcher.group(2);
		String minor = sevenXMatcher.group(1);
		String update = sevenXMatcher.group(3);

		if (update != null) {
			if (micro == null) {
				micro = StringPool.BLANK;

				if (minor.equals("4")) {
					micro = "13";
				}
			}

			String version = StringBundler.concat(
				"7.", minor, ".", micro, ".u", update);

			return version.replace("..", ".");
		}

		if (micro == null) {
			return "7." + minor;
		}

		return StringBundler.concat("7.", minor, ".", micro);
	}

	private static final Pattern _digitPattern = Pattern.compile("\\d");
	private static final List<String> _placeholders = Arrays.asList(
		"-", "?", "n/a", "na", "none", "not confirmed", "not given",
		"not provided", "not specified", "tbd", "unknown", "unspecified");
	private static final Pattern _quarterlyReleasePattern = Pattern.compile(
		"\\b(20\\d\\d)[.\\s-]?q([1-4])(?:\\.(\\d+))?\\b",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern _sevenXPattern = Pattern.compile(
		"\\b7\\.(\\d)(?:\\.(\\d+))?(?:[.\\s-]*(?:u|update)\\s*(\\d+))?\\b",
		Pattern.CASE_INSENSITIVE);

}