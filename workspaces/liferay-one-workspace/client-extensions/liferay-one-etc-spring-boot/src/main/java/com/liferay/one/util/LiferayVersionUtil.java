/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.one.constants.ProductVersion;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Beatriz Costa
 */
public class LiferayVersionUtil {

	public static String compact(Collection<String> versionKeys) {
		Map<Long, String> versionKeysMap = new TreeMap<>();

		for (String versionKey : versionKeys) {
			long ordinal = getOrdinal(versionKey);

			if (ordinal < 0) {
				throw new IllegalArgumentException(
					"Invalid Liferay version key " + versionKey);
			}

			versionKeysMap.put(ordinal, _normalize(versionKey));
		}

		List<String> runs = new ArrayList<>();

		long firstOrdinal = -1;
		long lastOrdinal = -1;

		for (long ordinal : versionKeysMap.keySet()) {
			if ((lastOrdinal >= 0) && (ordinal == (lastOrdinal + 1))) {
				lastOrdinal = ordinal;

				continue;
			}

			if (firstOrdinal >= 0) {
				runs.add(_toRun(firstOrdinal, lastOrdinal, versionKeysMap));
			}

			firstOrdinal = ordinal;
			lastOrdinal = ordinal;
		}

		if (firstOrdinal >= 0) {
			runs.add(_toRun(firstOrdinal, lastOrdinal, versionKeysMap));
		}

		return StringUtil.merge(runs, StringPool.COMMA);
	}

	public static boolean contains(String versionList, String versionKey) {
		long ordinal = getOrdinal(versionKey);

		if ((ordinal < 0) || Validator.isNull(versionList)) {
			return false;
		}

		for (String run : StringUtil.split(versionList)) {
			run = run.trim();

			int index = run.indexOf(CharPool.DASH);

			if (index == -1) {
				if (getOrdinal(run) == ordinal) {
					return true;
				}

				continue;
			}

			long firstOrdinal = getOrdinal(run.substring(0, index));
			long lastOrdinal = getOrdinal(run.substring(index + 1));

			if ((firstOrdinal >= 0) && (lastOrdinal >= 0) &&
				(_getFamily(firstOrdinal) == _getFamily(lastOrdinal)) &&
				(ordinal >= firstOrdinal) && (ordinal <= lastOrdinal)) {

				return true;
			}
		}

		return false;
	}

	public static long getLatestOrdinal(String versionList, String versionKey) {
		if (Validator.isNull(versionList)) {
			return -1;
		}

		long family = -1;

		if (Validator.isNotNull(versionKey)) {
			long ordinal = getOrdinal(versionKey);

			if (ordinal < 0) {
				return -1;
			}

			family = _getFamily(ordinal);
		}

		long latestOrdinal = -1;

		for (String run : StringUtil.split(versionList)) {
			for (String curVersionKey : StringUtil.split(run, CharPool.DASH)) {
				long curOrdinal = getOrdinal(curVersionKey);

				if ((curOrdinal < 0) ||
					((family >= 0) && (_getFamily(curOrdinal) != family))) {

					continue;
				}

				latestOrdinal = Math.max(curOrdinal, latestOrdinal);
			}
		}

		return latestOrdinal;
	}

	public static long getOrdinal(String versionKey) {
		if (Validator.isNull(versionKey)) {
			return -1;
		}

		versionKey = _normalize(versionKey);

		Matcher matcher = _quarterlyVersionKeyPattern.matcher(versionKey);

		if (matcher.matches()) {
			return _QUARTERLY_OFFSET + (Long.parseLong(matcher.group(1)) * 4) +
				Long.parseLong(matcher.group(2)) - 1;
		}

		matcher = _sevenVersionKeyPattern.matcher(versionKey);

		if (matcher.matches()) {
			return Long.parseLong(matcher.group(1));
		}

		return -1;
	}

	public static boolean isVersionList(String versionList) {
		if (Validator.isNull(versionList)) {
			return false;
		}

		for (String run : StringUtil.split(versionList)) {
			String[] versionKeys = StringUtil.split(run, CharPool.DASH);

			if ((versionKeys.length == 0) || (versionKeys.length > 2)) {
				return false;
			}

			long firstOrdinal = getOrdinal(versionKeys[0]);
			long lastOrdinal = getOrdinal(versionKeys[versionKeys.length - 1]);

			if ((firstOrdinal < 0) || (lastOrdinal < 0) ||
				(_getFamily(firstOrdinal) != _getFamily(lastOrdinal))) {

				return false;
			}
		}

		return true;
	}

	public static String toVersionKey(String dxpVersion) {
		String quarterlyRelease = ProductVersion.extractQuarterlyRelease(
			dxpVersion);

		if (Validator.isNotNull(quarterlyRelease)) {
			return StringUtil.removeChar(quarterlyRelease, '.');
		}

		if (Validator.isNull(dxpVersion)) {
			return StringPool.BLANK;
		}

		Matcher matcher = _sevenVersionPattern.matcher(dxpVersion.trim());

		if (matcher.find()) {
			return "7" + matcher.group(1);
		}

		return StringPool.BLANK;
	}

	private static long _getFamily(long ordinal) {
		if (ordinal >= _QUARTERLY_OFFSET) {
			return _QUARTERLY_OFFSET;
		}

		return 0;
	}

	private static String _normalize(String versionKey) {
		return StringUtil.toUpperCase(versionKey.trim());
	}

	private static String _toRun(
		long firstOrdinal, long lastOrdinal, Map<Long, String> versionKeysMap) {

		if (firstOrdinal == lastOrdinal) {
			return versionKeysMap.get(firstOrdinal);
		}

		return versionKeysMap.get(firstOrdinal) + StringPool.DASH +
			versionKeysMap.get(lastOrdinal);
	}

	private static final long _QUARTERLY_OFFSET = 1000;

	private static final Pattern _quarterlyVersionKeyPattern = Pattern.compile(
		"(\\d{4})Q([1-4])");
	private static final Pattern _sevenVersionKeyPattern = Pattern.compile(
		"7(\\d)");
	private static final Pattern _sevenVersionPattern = Pattern.compile(
		"^7\\.(\\d)(?!\\d)");

}