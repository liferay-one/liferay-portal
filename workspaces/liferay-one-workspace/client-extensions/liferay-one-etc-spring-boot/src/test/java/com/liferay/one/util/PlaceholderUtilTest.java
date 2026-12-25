/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-PLACEHOLDERUTIL] PlaceholderUtil")
public class PlaceholderUtilTest {

	@Test
	public void testWithoutPlaceholdersBreaksEveryDoubleBraceInNestedValues() {
		JSONObject jsonObject = PlaceholderUtil.withoutPlaceholders(
			new JSONObject(
			).put(
				"a",
				new JSONArray(
				).put(
					"{{x}}"
				)
			).put(
				"b", "{{{y}}}"
			).put(
				"c", 1
			).put(
				"d",
				new JSONObject(
				).put(
					"e", "{{z}}"
				)
			));

		Assertions.assertTrue(
			new JSONObject(
			).put(
				"a",
				new JSONArray(
				).put(
					"{ {x} }"
				)
			).put(
				"b", "{ { {y} } }"
			).put(
				"c", 1
			).put(
				"d",
				new JSONObject(
				).put(
					"e", "{ {z} }"
				)
			).similar(
				jsonObject
			));
	}

	@Test
	public void testWithoutPlaceholdersDoesNotChangeTheOriginalObject() {
		JSONObject jsonObject = new JSONObject(
		).put(
			"a", "{{x}}"
		);

		PlaceholderUtil.withoutPlaceholders(jsonObject);

		Assertions.assertEquals("{{x}}", jsonObject.getString("a"));
	}

	@Test
	public void testWithoutPlaceholdersKeepsNullAndTheValuesThatAreNotText() {
		JSONObject jsonObject = PlaceholderUtil.withoutPlaceholders(
			new JSONObject(
			).put(
				"a", JSONObject.NULL
			).put(
				"b", true
			).put(
				"c", 1.5
			));

		Assertions.assertTrue(jsonObject.isNull("a"));
		Assertions.assertTrue(jsonObject.getBoolean("b"));
		Assertions.assertEquals(1.5, jsonObject.getDouble("c"));
		Assertions.assertEquals(3, jsonObject.length());
	}

	@Test
	public void testWithoutPlaceholdersKeepsSingleBraces() {
		Assertions.assertEquals("", PlaceholderUtil.withoutPlaceholders(""));
		Assertions.assertEquals(
			"{x} } {", PlaceholderUtil.withoutPlaceholders("{x} } {"));
	}

	@Test
	public void testWithoutPlaceholdersOfATextWithAnyNumberOfBraces() {
		Assertions.assertEquals(
			"{ {x} }", PlaceholderUtil.withoutPlaceholders("{{x}}"));
		Assertions.assertEquals(
			"{ { {y} } }", PlaceholderUtil.withoutPlaceholders("{{{y}}}"));
		Assertions.assertEquals(
			"} } }{ { {x} }",
			PlaceholderUtil.withoutPlaceholders("}}}{{ {x} }"));
	}

	@Test
	public void testWithoutPlaceholdersOfAnArray() {
		JSONArray jsonArray = PlaceholderUtil.withoutPlaceholders(
			new JSONArray(
			).put(
				"{{x}}"
			).put(
				new JSONArray(
				).put(
					"{{y}}"
				)
			).put(
				2
			));

		Assertions.assertEquals("{ {x} }", jsonArray.getString(0));
		Assertions.assertEquals(
			"{ {y} }",
			jsonArray.getJSONArray(
				1
			).getString(
				0
			));
		Assertions.assertEquals(2, jsonArray.getInt(2));
	}

}