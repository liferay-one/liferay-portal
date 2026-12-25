/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ibai Ruiz
 */
public class PerfectMatchUtil {

	public static List<String> getKeys(String response) {
		if (Validator.isNull(response)) {
			return new ArrayList<>();
		}

		String[] lines = response.split("\n");

		for (int i = lines.length - 1; i >= 0; i--) {
			String line = lines[i];

			Matcher perfectMatchMatcher = _perfectMatchPattern.matcher(line);

			if (!perfectMatchMatcher.find()) {
				continue;
			}

			Matcher issueKeyMatcher = _issueKeyPattern.matcher(line);

			boolean keyFound = issueKeyMatcher.find();

			Matcher noneMatcher = _nonePattern.matcher(line);

			boolean noneFound = noneMatcher.find();

			if (!keyFound && !noneFound) {
				continue;
			}

			Matcher noPerfectMatchMatcher = _noPerfectMatchPattern.matcher(
				line);

			if (noneFound || noPerfectMatchMatcher.find()) {
				return new ArrayList<>();
			}

			return _getKeys(line);
		}

		return new ArrayList<>();
	}

	private static List<String> _getKeys(String line) {
		Set<String> keys = new LinkedHashSet<>();

		Matcher matcher = _issueKeyPattern.matcher(line);

		while (matcher.find()) {
			keys.add(StringUtil.toUpperCase(matcher.group(), Locale.ROOT));
		}

		return new ArrayList<>(keys);
	}

	private static final Pattern _issueKeyPattern = Pattern.compile(
		"\\b(?:LPD|LPE)-\\d+\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern _noPerfectMatchPattern = Pattern.compile(
		"\\bno\\s+perfect\\s+match", Pattern.CASE_INSENSITIVE);
	private static final Pattern _nonePattern = Pattern.compile(
		"\\bnone\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern _perfectMatchPattern = Pattern.compile(
		"perfect\\s+match\\s*\\**\\s*:", Pattern.CASE_INSENSITIVE);

}