/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.util;

import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.Collection;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ibai Ruiz
 */
public class JQLUtil {

	public static String getKeysClause(Collection<String> keys) {
		if ((keys == null) || keys.isEmpty()) {
			throw new IllegalArgumentException("The JQL has no issue keys");
		}

		StringBundler sb = new StringBundler((keys.size() * 2) + 1);

		sb.append("key IN (");

		boolean first = true;

		for (String key : keys) {
			Matcher matcher = _issueKeyPattern.matcher(
				Objects.toString(key, StringPool.BLANK));

			if (!matcher.matches()) {
				throw new IllegalArgumentException(
					"The JQL has an issue key that is not valid");
			}

			if (!first) {
				sb.append(StringPool.COMMA_AND_SPACE);
			}

			first = false;

			sb.append(quote(key));
		}

		sb.append(StringPool.CLOSE_PARENTHESIS);

		return sb.toString();
	}

	public static boolean isIssueKey(
		String key, Collection<String> projectKeys) {

		if ((key == null) || (projectKeys == null) || projectKeys.isEmpty()) {
			return false;
		}

		for (String projectKey : projectKeys) {
			_checkProjectKey(projectKey);
		}

		Pattern pattern = Pattern.compile(
			"(?:" + StringUtil.merge(projectKeys, StringPool.PIPE) + ")-\\d+");

		Matcher matcher = pattern.matcher(key);

		return matcher.matches();
	}

	public static String quote(String text) {
		if (text == null) {
			throw new IllegalArgumentException("The JQL text is null");
		}

		StringBundler sb = new StringBundler(text.length() + 2);

		sb.append(StringPool.QUOTE);

		for (int i = 0; i < text.length(); i++) {
			char character = text.charAt(i);

			if (Character.isISOControl(character)) {
				throw new IllegalArgumentException(
					"The JQL text has a control character");
			}

			if ((character == CharPool.BACK_SLASH) ||
				(character == CharPool.QUOTE)) {

				sb.append(CharPool.BACK_SLASH);
			}

			sb.append(character);
		}

		sb.append(StringPool.QUOTE);

		return sb.toString();
	}

	public static String restrictToProjects(
		String jql, Collection<String> projectKeys) {

		if ((projectKeys == null) || projectKeys.isEmpty()) {
			throw new IllegalArgumentException("The JQL has no projects");
		}

		for (String projectKey : projectKeys) {
			_checkProjectKey(projectKey);
		}

		String text = StringPool.BLANK;

		if (jql != null) {
			text = jql;
		}

		String orderBy = " ORDER BY created DESC";
		String where = text;

		Matcher matcher = _orderByPattern.matcher(text);

		if (matcher.find()) {
			orderBy = StringPool.SPACE + StringUtil.trim(matcher.group());
			where = text.substring(0, matcher.start());
		}

		where = StringUtil.trim(where);

		if (where.isEmpty()) {
			throw new IllegalArgumentException(
				"The JQL has no search condition");
		}

		if (!_hasBalancedParentheses(where)) {
			throw new IllegalArgumentException(
				"The JQL has unbalanced parentheses or quotes");
		}

		return StringBundler.concat(
			StringPool.OPEN_PARENTHESIS, where, ") AND project IN (",
			StringUtil.merge(projectKeys, StringPool.COMMA_AND_SPACE), ")",
			orderBy);
	}

	private static void _checkProjectKey(String projectKey) {
		Matcher matcher = _projectKeyPattern.matcher(
			Objects.toString(projectKey, StringPool.BLANK));

		if (!matcher.matches()) {
			throw new IllegalArgumentException(
				"The JQL has a project key that is not valid");
		}
	}

	private static boolean _hasBalancedParentheses(String where) {
		int depth = 0;
		char quote = 0;

		for (int i = 0; i < where.length(); i++) {
			char character = where.charAt(i);

			if (quote != 0) {
				if (character == CharPool.BACK_SLASH) {
					i++;
				}
				else if (character == quote) {
					quote = 0;
				}
			}
			else if ((character == CharPool.QUOTE) ||
					 (character == CharPool.APOSTROPHE)) {

				quote = character;
			}
			else if (character == '(') {
				depth++;
			}
			else if ((character == ')') && (--depth < 0)) {
				return false;
			}
		}

		if ((depth == 0) && (quote == 0)) {
			return true;
		}

		return false;
	}

	private static final Pattern _issueKeyPattern = Pattern.compile(
		"[A-Z][A-Z0-9_]*-\\d+");
	private static final Pattern _orderByPattern = Pattern.compile(
		"(?:^|\\s+)ORDER\\s+BY\\s+.+$", Pattern.CASE_INSENSITIVE);
	private static final Pattern _projectKeyPattern = Pattern.compile(
		"[A-Z][A-Z0-9_]*");

}