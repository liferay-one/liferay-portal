/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.service.TicketWizardOptionsService;
import com.liferay.one.service.UserAccountService;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.util.List;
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
@DisplayName("[REST-GET-TICKET-WIZARD-OPTIONS] TicketWizardRestController")
public class TicketWizardRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", true);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardOptionsService",
			_ticketWizardOptionsService);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_userAccountService",
			_userAccountService);

		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			new UserAccount()
		);

		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenReturn(
			_ticketOptions
		);
	}

	@Test
	public void testGetOptionsAnswersTheOptions() throws Exception {
		Assertions.assertSame(
			_ticketOptions, _ticketWizardRestController.getOptions(null));
	}

	@Test
	public void testGetOptionsDoesNotReadTheOptionsWhenTheUserIsUnknown()
		throws Exception {

		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _ticketWizardRestController.getOptions(null));

		Mockito.verifyNoInteractions(_ticketWizardOptionsService);
	}

	@Test
	public void testGetOptionsPropagatesAFailureOfTheOptionsService()
		throws Exception {

		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _ticketWizardRestController.getOptions(null));
	}

	@Test
	public void testGetOptionsWhenTheSwitchIsNotSet() throws Exception {
		TicketWizardRestController ticketWizardRestController =
			new TicketWizardRestController();

		ReflectionTestUtils.setField(
			ticketWizardRestController, "_ticketWizardOptionsService",
			_ticketWizardOptionsService);

		Assertions.assertThrows(
			ResponseStatusException.class,
			() -> ticketWizardRestController.getOptions(null));

		Mockito.verifyNoInteractions(_ticketWizardOptionsService);
	}

	@Test
	public void testGetOptionsWhenTheSwitchIsOff() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", false);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardRestController.getOptions(null));

		Assertions.assertEquals(
			"TICKET_WIZARD_DISABLED", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_ticketWizardOptionsService, _userAccountService);
	}

	private final TicketOptions _ticketOptions = new TicketOptions(
		List.of(), List.of());
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		Mockito.mock(TicketWizardOptionsService.class);
	private final TicketWizardRestController _ticketWizardRestController =
		new TicketWizardRestController();
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}