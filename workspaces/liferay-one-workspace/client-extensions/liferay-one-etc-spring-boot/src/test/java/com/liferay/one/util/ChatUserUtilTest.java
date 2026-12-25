/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.string.StringBundler;

import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-CHATUSERUTIL] ChatUserUtil")
public class ChatUserUtilTest {

	@Test
	public void testGetEmailAddressIsEmptyForAnAddressWithoutAtSign() {
		Assertions.assertEquals(
			"",
			ChatUserUtil.getEmailAddress(
				"{\"emailAddress\": \"not-an-address\"}"));
	}

	@Test
	public void testGetEmailAddressIsEmptyForNoUser() {
		Assertions.assertEquals("", ChatUserUtil.getEmailAddress(""));
		Assertions.assertEquals(
			"", ChatUserUtil.getEmailAddress(JSONObject.NULL));
		Assertions.assertEquals(
			"", ChatUserUtil.getEmailAddress(new JSONArray()));
		Assertions.assertEquals("", ChatUserUtil.getEmailAddress(null));
	}

	@Test
	public void testGetEmailAddressIsEmptyForUserWithoutAnEmailAddress() {
		Assertions.assertEquals(
			"", ChatUserUtil.getEmailAddress("{\"id\": 1}"));
		Assertions.assertEquals(
			"", ChatUserUtil.getEmailAddress(new JSONObject()));
	}

	@Test
	public void testGetEmailAddressReadsAnObject() {
		Assertions.assertEquals(
			"user@example.com",
			ChatUserUtil.getEmailAddress(
				new JSONObject(
				).put(
					"emailAddress", "user@example.com"
				)));
	}

	@Test
	public void testGetEmailAddressReadsTheRawJSONOfAnAIHubWithoutTheFix() {
		Assertions.assertEquals(
			"user@example.com",
			ChatUserUtil.getEmailAddress(
				StringBundler.concat(
					"{\"id\": 1, \"emailAddress\" : \"user@example.com\", ",
					"\"name\": \"", String.valueOf(UUID.randomUUID()), "\"}")));
	}

}