/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.model.TicketProjectEligibility;
import com.liferay.one.permission.TicketWizardPermission;
import com.liferay.one.service.TicketWizardOptionsService;
import com.liferay.one.service.TicketWizardService;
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
@DisplayName(
	"[REST-GET-TICKET-WIZARD-ELIGIBILITY] [REST-GET-TICKET-WIZARD-OPTIONS] " +
		"[REST-POST-TICKET-WIZARD-PROJECTS-EXTERNALREFERENCECODE-TICKETS] " +
			"TicketWizardRestController"
)
public class TicketWizardRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", true);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardOptionsService",
			_ticketWizardOptionsService);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardPermission",
			_ticketWizardPermission);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardService",
			_ticketWizardService);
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

	@Test
	public void testGetProjectsEligibilityAnswersTheReason() throws Exception {
		TicketProjectEligibility ticketProjectEligibility =
			new TicketProjectEligibility(String.valueOf(UUID.randomUUID()));

		Mockito.when(
			_ticketWizardService.getProjectEligibility(_PROJECT_ERC)
		).thenReturn(
			ticketProjectEligibility
		);

		Assertions.assertSame(
			ticketProjectEligibility,
			_ticketWizardRestController.getProjectsEligibility(
				null, _PROJECT_ERC));

		Mockito.verify(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, null
		);
	}

	@Test
	public void testGetProjectsEligibilityChecksThePermissionBeforeTheService()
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
			() -> _ticketWizardRestController.getProjectsEligibility(
				null, _PROJECT_ERC));

		Mockito.verifyNoInteractions(_ticketWizardService);
	}

	@Test
	public void testGetProjectsEligibilityWhenTheSwitchIsOff()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", false);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardRestController.getProjectsEligibility(
					null, _PROJECT_ERC));

		Assertions.assertEquals(
			"TICKET_WIZARD_DISABLED", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_ticketWizardPermission, _ticketWizardService);
	}

	@Test
	public void testPostProjectsTicketsChecksThePermissionBeforeTheService()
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
			() -> _ticketWizardRestController.postProjectsTickets(
				null, _PROJECT_ERC, "{}"));

		Mockito.verifyNoInteractions(_ticketWizardService);
	}

	@Test
	public void testPostProjectsTicketsCreatesTheTicket() throws Exception {
		TicketCreated ticketCreated = new TicketCreated(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()), List.of());

		Mockito.when(
			_ticketWizardService.createTicket("{}", null, _PROJECT_ERC)
		).thenReturn(
			ticketCreated
		);

		Assertions.assertSame(
			ticketCreated,
			_ticketWizardRestController.postProjectsTickets(
				null, _PROJECT_ERC, "{}"));

		Mockito.verify(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, null
		);
	}

	@Test
	public void testPostProjectsTicketsPropagatesAFailureOfTheService()
		throws Exception {

		Mockito.when(
			_ticketWizardService.createTicket("{}", null, _PROJECT_ERC)
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_REQUEST, String.valueOf(UUID.randomUUID()))
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardRestController.postProjectsTickets(
					null, _PROJECT_ERC, "{}"));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());
	}

	@Test
	public void testPostProjectsTicketsWhenTheSwitchIsOff() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", false);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardRestController.postProjectsTickets(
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

	private final TicketOptions _ticketOptions = new TicketOptions(
		List.of(), List.of());
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		Mockito.mock(TicketWizardOptionsService.class);
	private final TicketWizardPermission _ticketWizardPermission = Mockito.mock(
		TicketWizardPermission.class);
	private final TicketWizardRestController _ticketWizardRestController =
		new TicketWizardRestController();
	private final TicketWizardService _ticketWizardService = Mockito.mock(
		TicketWizardService.class);
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}