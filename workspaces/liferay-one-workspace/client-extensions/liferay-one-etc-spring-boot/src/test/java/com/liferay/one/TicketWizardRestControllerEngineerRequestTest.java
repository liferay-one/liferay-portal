/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.model.TicketCreated;
import com.liferay.one.permission.TicketWizardPermission;
import com.liferay.one.service.TicketWizardService;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName(
	"[REST-POST-TICKET-WIZARD-SUPPORT-ENGINEER-REQUESTS] " +
		"TicketWizardRestController engineer requests"
)
public class TicketWizardRestControllerEngineerRequestTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", true);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardPermission",
			_ticketWizardPermission);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardService",
			_ticketWizardService);
	}

	@Test
	public void testPostProjectsSupportEngineerRequestsAnswersTheService()
		throws Exception {

		TicketCreated ticketCreated = new TicketCreated(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()), List.of());

		Mockito.when(
			_ticketWizardService.createEngineerRequest("{}", null, _PROJECT_ERC)
		).thenReturn(
			ticketCreated
		);

		Assertions.assertSame(
			ticketCreated,
			_ticketWizardRestController.postProjectsSupportEngineerRequests(
				null, _PROJECT_ERC, "{}"));

		InOrder inOrder = Mockito.inOrder(
			_ticketWizardPermission, _ticketWizardService);

		inOrder.verify(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, null
		);

		inOrder.verify(
			_ticketWizardService
		).createEngineerRequest(
			"{}", null, _PROJECT_ERC
		);
	}

	@Test
	public void testPostProjectsSupportEngineerRequestsChecksThePermission()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() ->
				_ticketWizardRestController.postProjectsSupportEngineerRequests(
					null, _PROJECT_ERC, "{}"));

		Mockito.verifyNoInteractions(_ticketWizardService);
	}

	@Test
	public void testPostProjectsSupportEngineerRequestsWhenTheSwitchIsOff() {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", false);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() ->
					_ticketWizardRestController.
						postProjectsSupportEngineerRequests(
							null, _PROJECT_ERC, "{}"));

		Assertions.assertEquals(
			"TICKET_WIZARD_DISABLED", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_ticketWizardPermission, _ticketWizardService);
	}

	private static final String _PROJECT_ERC = String.valueOf(
		UUID.randomUUID());

	private final TicketWizardPermission _ticketWizardPermission = Mockito.mock(
		TicketWizardPermission.class);
	private final TicketWizardRestController _ticketWizardRestController =
		new TicketWizardRestController();
	private final TicketWizardService _ticketWizardService = Mockito.mock(
		TicketWizardService.class);

}