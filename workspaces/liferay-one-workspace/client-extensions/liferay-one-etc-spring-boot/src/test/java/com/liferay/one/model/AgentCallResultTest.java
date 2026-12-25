/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-AGENTCALLRESULT] AgentCallResult")
public class AgentCallResultTest {

	@Test
	public void testCreateCompletedAgentCallResultKeepsTheOutputAndHasNoErrorCode() {
		AgentCallResult agentCallResult =
			AgentCallResult.createCompletedAgentCallResult("Hello");

		Assertions.assertNull(agentCallResult.getErrorCode());
		Assertions.assertEquals("Hello", agentCallResult.getOutput());
		Assertions.assertFalse(agentCallResult.isUnavailable());
	}

	@Test
	public void testCreateCompletedAgentCallResultWhenOutputIsNull() {
		AgentCallResult agentCallResult =
			AgentCallResult.createCompletedAgentCallResult(null);

		Assertions.assertEquals("", agentCallResult.getOutput());
		Assertions.assertFalse(agentCallResult.isUnavailable());
	}

	@Test
	public void testCreateUnavailableAgentCallResultKeepsTheErrorCodeAndHasNoOutput() {
		AgentCallResult agentCallResult =
			AgentCallResult.createUnavailableAgentCallResult(
				AgentCallResult.ERROR_CODE_TIMEOUT);

		Assertions.assertEquals("timeout", agentCallResult.getErrorCode());
		Assertions.assertEquals("", agentCallResult.getOutput());
		Assertions.assertTrue(agentCallResult.isUnavailable());
	}

	@Test
	public void testErrorCodesAreTheCodesOfTheWizard() {
		Assertions.assertEquals("network", AgentCallResult.ERROR_CODE_NETWORK);
		Assertions.assertEquals(
			"not_configured", AgentCallResult.ERROR_CODE_NOT_CONFIGURED);
		Assertions.assertEquals(
			"rate_limited", AgentCallResult.ERROR_CODE_RATE_LIMITED);
		Assertions.assertEquals("server", AgentCallResult.ERROR_CODE_SERVER);
		Assertions.assertEquals("timeout", AgentCallResult.ERROR_CODE_TIMEOUT);
		Assertions.assertEquals(
			"unauthorized", AgentCallResult.ERROR_CODE_UNAUTHORIZED);
	}

}