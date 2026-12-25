/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.model.AccountSupportInfo;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.service.AccountSupportInfoService;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;

import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName(
	"[REST-GET-ACCOUNTS-EXTERNALREFERENCECODE-SUPPORT-INFO] " +
		"AccountsRestController Support Info Switch"
)
public class AccountsRestControllerSupportInfoSwitchTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_accountsRestController, "_accountPermission", _accountPermission);
		ReflectionTestUtils.setField(
			_accountsRestController, "_accountSupportInfoService",
			_accountSupportInfoService);
	}

	@Test
	public void testGetSupportInfoAnswersTheSupportInfoWhenTheSwitchIsOn()
		throws Exception {

		ReflectionTestUtils.setField(
			_accountsRestController, "_ticketWizardEnabled", true);

		AccountSupportInfo accountSupportInfo = new AccountSupportInfo(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));

		Mockito.when(
			_accountSupportInfoService.getAccountSupportInfo(
				_externalReferenceCode)
		).thenReturn(
			accountSupportInfo
		);

		Assertions.assertSame(
			accountSupportInfo,
			_accountsRestController.getSupportInfo(
				null, _externalReferenceCode));

		Mockito.verify(
			_accountPermission
		).check(
			_externalReferenceCode, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetSupportInfoChecksThePermissionWhenTheSwitchIsOn()
		throws Exception {

		ReflectionTestUtils.setField(
			_accountsRestController, "_ticketWizardEnabled", true);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).check(
			_externalReferenceCode, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _accountsRestController.getSupportInfo(
				null, _externalReferenceCode));

		Mockito.verifyNoInteractions(_accountSupportInfoService);
	}

	@Test
	public void testGetSupportInfoWhenTheSwitchIsNotSet() {
		_assertDisabled();
	}

	@Test
	public void testGetSupportInfoWhenTheSwitchIsOff() {
		ReflectionTestUtils.setField(
			_accountsRestController, "_ticketWizardEnabled", false);

		_assertDisabled();
	}

	private void _assertDisabled() {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _accountsRestController.getSupportInfo(
					null, _externalReferenceCode));

		Assertions.assertEquals(
			"TICKET_WIZARD_DISABLED", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_accountPermission, _accountSupportInfoService);
	}

	private final AccountPermission _accountPermission = Mockito.mock(
		AccountPermission.class);
	private final AccountSupportInfoService _accountSupportInfoService =
		Mockito.mock(AccountSupportInfoService.class);
	private final AccountsRestController _accountsRestController =
		new AccountsRestController();
	private final String _externalReferenceCode = String.valueOf(
		UUID.randomUUID());

}