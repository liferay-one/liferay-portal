/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * @author Ibai Ruiz
 */
public class PlaceholderUtil {

	public static JSONArray withoutPlaceholders(JSONArray jsonArray) {
		JSONArray newJSONArray = new JSONArray();

		for (int i = 0; i < jsonArray.length(); i++) {
			newJSONArray.put(_withoutPlaceholders(jsonArray.get(i)));
		}

		return newJSONArray;
	}

	public static JSONObject withoutPlaceholders(JSONObject jsonObject) {
		JSONObject newJSONObject = new JSONObject();

		for (String key : jsonObject.keySet()) {
			newJSONObject.put(key, _withoutPlaceholders(jsonObject.get(key)));
		}

		return newJSONObject;
	}

	public static String withoutPlaceholders(String value) {
		Matcher matcher = _openingBracePattern.matcher(value);

		String text = matcher.replaceAll("{ ");

		matcher = _closingBracePattern.matcher(text);

		return matcher.replaceAll("} ");
	}

	private static Object _withoutPlaceholders(Object value) {
		if (value instanceof String) {
			return withoutPlaceholders((String)value);
		}

		if (value instanceof JSONArray) {
			return withoutPlaceholders((JSONArray)value);
		}

		if (value instanceof JSONObject) {
			return withoutPlaceholders((JSONObject)value);
		}

		return value;
	}

	private static final Pattern _closingBracePattern = Pattern.compile(
		"\\}(?=\\})");
	private static final Pattern _openingBracePattern = Pattern.compile(
		"\\{(?=\\{)");

}