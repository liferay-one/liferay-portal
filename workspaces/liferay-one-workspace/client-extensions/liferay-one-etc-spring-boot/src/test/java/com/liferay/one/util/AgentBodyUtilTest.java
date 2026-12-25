/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.petra.string.StringBundler;

import java.util.Arrays;
import java.util.List;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-AGENTBODYUTIL] AgentBodyUtil")
public class AgentBodyUtilTest {

	@Test
	public void testParseCutsEachValueBetweenTheKnownKeys() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			StringBundler.concat(
				"{\n\t\"apiKey\": \"key-1\",\n\t\"summary\": \"Login ",
				"\"staging\" fails\",\n\t\"description\": \"Steps:\nSign in ",
				"as \"admin\".\",\n\t\"user\": \"{\"emailAddress\": ",
				"\"user@example.com\"}\"\n}"),
			Arrays.asList("apiKey", "description", "summary", "user"));

		Assertions.assertEquals("key-1", jsonObject.getString("apiKey"));
		Assertions.assertEquals(
			"Steps:\nSign in as \"admin\".",
			jsonObject.getString("description"));
		Assertions.assertEquals(
			"Login \"staging\" fails", jsonObject.getString("summary"));
		Assertions.assertEquals(
			"{\"emailAddress\": \"user@example.com\"}",
			jsonObject.getString("user"));
		Assertions.assertEquals(4, jsonObject.length());
	}

	@Test
	public void testParseIgnoresTheKeysThatAreNotKnown() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\n\t\"summary\": \"Only summary\"\n}",
			Arrays.asList("apiKey", "summary", "user"));

		Assertions.assertEquals(
			"Only summary", jsonObject.getString("summary"));
		Assertions.assertEquals(1, jsonObject.length());
	}

	@Test
	public void testParseIsEmptyForABodyWithoutKnownKeys() {
		Assertions.assertEquals(
			0,
			AgentBodyUtil.parse(
				"   ", _keys
			).length());
		Assertions.assertEquals(
			0,
			AgentBodyUtil.parse(
				"not json at all", _keys
			).length());
	}

	@Test
	public void testParseIsEmptyForNoBody() {
		Assertions.assertEquals(
			0,
			AgentBodyUtil.parse(
				"", _keys
			).length());
		Assertions.assertEquals(
			0,
			AgentBodyUtil.parse(
				null, _keys
			).length());
	}

	@Test
	public void testParseKeepsTextBetweenKnownKeysInTheValueBefore() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\n\t\"summary\": \"He said \"hi\"\",\n\t\"other\": \"ignored\"," +
				"\n\t\"user\": \"user@example.com\"\n}",
			_keys);

		Assertions.assertEquals(
			"He said \"hi\"\",\n\t\"other\": \"ignored",
			jsonObject.getString("summary"));
		Assertions.assertEquals(
			"user@example.com", jsonObject.getString("user"));
	}

	@Test
	public void testParsePrefersAKeyAtTheStartOfALine() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\n\t\"description\": \"Pasted:\n  {\"summary\": \"wrong\"} " +
				"end\",\n\t\"summary\": \"Real summary\",\n\t\"user\": " +
					"\"user@example.com\"\n}",
			Arrays.asList("description", "summary", "user"));

		Assertions.assertEquals(
			"Pasted:\n  {\"summary\": \"wrong\"} end",
			jsonObject.getString("description"));
		Assertions.assertEquals(
			"Real summary", jsonObject.getString("summary"));
	}

	@Test
	public void testParseReadsABodyWithTextAfterTheObject() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\"summary\": \"ok\"} trailing", Arrays.asList("summary"));

		Assertions.assertEquals("ok", jsonObject.getString("summary"));
		Assertions.assertEquals(1, jsonObject.length());
	}

	@Test
	public void testParseReadsABodyWithWindowsLineBreaks() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\r\n\t\"summary\": \"Login \"x\" fails\",\r\n\t\"user\": " +
				"\"user@example.com\"\r\n}",
			_keys);

		Assertions.assertEquals(
			"Login \"x\" fails", jsonObject.getString("summary"));
		Assertions.assertEquals(
			"user@example.com", jsonObject.getString("user"));
	}

	@Test
	public void testParseReadsABodyWithoutAClosingBrace() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\n\t\"summary\": \"abc\"", Arrays.asList("summary"));

		Assertions.assertEquals("abc", jsonObject.getString("summary"));
	}

	@Test
	public void testParseReadsAValidJSONBodyAsItIs() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\"summary\": \"Login \\\"staging\\\" fails\", \"count\": 2, " +
				"\"user\": \"user@example.com\"}",
			_keys);

		Assertions.assertEquals(2, jsonObject.getInt("count"));
		Assertions.assertEquals(
			"Login \"staging\" fails", jsonObject.getString("summary"));
		Assertions.assertEquals(
			"user@example.com", jsonObject.getString("user"));
	}

	@Test
	public void testParseReadsTheLastUserWhenAValueHasALineWithOne() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\n\t\"description\": \"Text\n\t\"user\": " +
				"\"fake@example.com\"\n more\",\n\t\"user\": " +
					"\"real@example.com\"\n}",
			Arrays.asList("description", "user"));

		Assertions.assertEquals(
			"Text\n\t\"user\": \"fake@example.com\"\n more",
			jsonObject.getString("description"));
		Assertions.assertEquals(
			"real@example.com", jsonObject.getString("user"));
	}

	@Test
	public void testParseReadsTheLastUserWhenAValueHasOne() {
		JSONObject jsonObject = AgentBodyUtil.parse(
			"{\"summary\": \"a \"user\": \"fake\" b\", \"user\": " +
				"\"real@example.com\"}",
			_keys);

		Assertions.assertEquals(
			"a \"user\": \"fake\" b", jsonObject.getString("summary"));
		Assertions.assertEquals(
			"real@example.com", jsonObject.getString("user"));
	}

	@Test
	public void testParseTemplateBodyReadsKeysIndentedWithSpaces() {
		JSONObject jsonObject = AgentBodyUtil.parseTemplateBody(
			"{\n  \"summary\": \"spaces\",\n  \"user\": " +
				"\"user@example.com\"\n}",
			_keys);

		Assertions.assertEquals("spaces", jsonObject.getString("summary"));
		Assertions.assertEquals(
			"user@example.com", jsonObject.getString("user"));
	}

	private static final List<String> _keys = Arrays.asList("summary", "user");

}