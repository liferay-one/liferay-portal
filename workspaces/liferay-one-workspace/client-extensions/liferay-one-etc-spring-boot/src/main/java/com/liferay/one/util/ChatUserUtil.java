/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.string.StringPool;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * @author Ibai Ruiz
 */
public class ChatUserUtil {

	public static String getEmailAddress(Object user) {
		if (user instanceof JSONObject) {
			JSONObject jsonObject = (JSONObject)user;

			return jsonObject.optString("emailAddress", StringPool.BLANK);
		}

		if ((user == null) || (user instanceof JSONArray) ||
			JSONObject.NULL.equals(user)) {

			return StringPool.BLANK;
		}

		Matcher matcher = _emailAddressPattern.matcher(String.valueOf(user));

		if (matcher.find()) {
			return matcher.group(1);
		}

		return StringPool.BLANK;
	}

	private static final Pattern _emailAddressPattern = Pattern.compile(
		"\"emailAddress\"\\s*:\\s*\"([^\"\\s]+@[^\"\\s]+)\"");

}