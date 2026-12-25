/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-AGENTAPIKEYVALIDATOR] AgentAPIKeyValidator")
public class AgentAPIKeyValidatorTest {

	@Test
	public void testIsValidWhenAPIKeySettingIsEmpty() throws Exception {
		AgentAPIKeyValidator agentAPIKeyValidator = _create("");

		Assertions.assertFalse(agentAPIKeyValidator.isValid(""));
		Assertions.assertFalse(agentAPIKeyValidator.isValid("key-1"));
		Assertions.assertFalse(agentAPIKeyValidator.isValid(null));
	}

	@Test
	public void testIsValidWhenAPIKeySettingIsNull() throws Exception {
		AgentAPIKeyValidator agentAPIKeyValidator = _create(null);

		Assertions.assertFalse(agentAPIKeyValidator.isValid(""));
		Assertions.assertFalse(agentAPIKeyValidator.isValid("key-1"));
	}

	@Test
	public void testIsValidWhenKeyIsNotAText() throws Exception {
		AgentAPIKeyValidator agentAPIKeyValidator = _create("key-1");

		Assertions.assertFalse(agentAPIKeyValidator.isValid(12345));
		Assertions.assertFalse(agentAPIKeyValidator.isValid(JSONObject.NULL));
		Assertions.assertFalse(
			agentAPIKeyValidator.isValid(
				new JSONObject(
				).put(
					"apiKey", "key-1"
				)));
		Assertions.assertFalse(agentAPIKeyValidator.isValid(null));
	}

	@Test
	public void testIsValidWithDifferentKey() throws Exception {
		AgentAPIKeyValidator agentAPIKeyValidator = _create("key-1");

		Assertions.assertFalse(agentAPIKeyValidator.isValid(""));
		Assertions.assertFalse(agentAPIKeyValidator.isValid("KEY-1"));
		Assertions.assertFalse(agentAPIKeyValidator.isValid("key"));
		Assertions.assertFalse(agentAPIKeyValidator.isValid("key-1 "));
		Assertions.assertFalse(agentAPIKeyValidator.isValid("key-1-and-more"));
		Assertions.assertFalse(agentAPIKeyValidator.isValid("key-2"));
	}

	@Test
	public void testIsValidWithSameKey() throws Exception {
		AgentAPIKeyValidator agentAPIKeyValidator = _create("key-1");

		Assertions.assertTrue(agentAPIKeyValidator.isValid("key-1"));
	}

	@Test
	public void testIsValidWithSameUnicodeKey() throws Exception {
		AgentAPIKeyValidator agentAPIKeyValidator = _create("clé-日本-1");

		Assertions.assertFalse(agentAPIKeyValidator.isValid("cle-日本-1"));
		Assertions.assertTrue(agentAPIKeyValidator.isValid("clé-日本-1"));
	}

	private AgentAPIKeyValidator _create(String apiKey) {
		AgentAPIKeyValidator agentAPIKeyValidator = new AgentAPIKeyValidator();

		ReflectionTestUtils.setField(agentAPIKeyValidator, "_apiKey", apiKey);

		return agentAPIKeyValidator;
	}

}