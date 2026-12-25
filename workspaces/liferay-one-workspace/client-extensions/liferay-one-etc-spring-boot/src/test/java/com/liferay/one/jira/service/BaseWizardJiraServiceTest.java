/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import java.nio.charset.StandardCharsets;

import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-BASEWIZARDJIRASERVICE] BaseWizardJiraService")
public class BaseWizardJiraServiceTest {

	@Test
	public void testGetAuthorizationEncodesTheEmailAddressAndTheToken() {
		_setAccount("wizard@example.com", "token-1");

		Base64.Encoder encoder = Base64.getEncoder();

		String expected = encoder.encodeToString(
			"wizard@example.com:token-1".getBytes(StandardCharsets.UTF_8));

		Assertions.assertEquals(
			"Basic " + expected, _testService.getAuthorization());
	}

	@Test
	public void testGetAuthorizationFailsWhenTheAccountIsNotSet() {
		Assertions.assertThrows(
			IllegalStateException.class, _testService::getAuthorization);
	}

	@Test
	public void testGetAuthorizationFailsWhenTheEmailAddressIsEmpty() {
		_setAccount("", String.valueOf(UUID.randomUUID()));

		Assertions.assertThrows(
			IllegalStateException.class, _testService::getAuthorization);
	}

	@Test
	public void testGetAuthorizationFailsWhenTheTokenIsEmpty() {
		_setAccount(String.valueOf(UUID.randomUUID()), "");

		Assertions.assertThrows(
			IllegalStateException.class, _testService::getAuthorization);
	}

	@Test
	public void testGetAuthorizationLeavesOutTheProvisioningAccount() {
		Assertions.assertFalse(
			BaseJiraService.class.isAssignableFrom(TestService.class));
	}

	private void _setAccount(String emailAddress, String token) {
		ReflectionTestUtils.setField(
			_testService, "_jiraAPIEmailAddress", emailAddress);
		ReflectionTestUtils.setField(_testService, "_jiraAPIToken", token);
	}

	private final TestService _testService = new TestService();

	private static class TestService extends BaseWizardJiraService {

		@Override
		protected String getAuthorization() {
			return super.getAuthorization();
		}

	}

}