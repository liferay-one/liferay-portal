/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.model.AnalysisRun;
import com.liferay.one.model.AnalysisRunStatus;
import com.liferay.one.permission.TicketWizardPermission;
import com.liferay.one.service.TicketWizardAnalysisService;
import com.liferay.one.service.UserAccountService;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName(
	"[REST-DELETE-TICKET-WIZARD-ANALYSIS-RUNID] " +
		"[REST-GET-TICKET-WIZARD-ANALYSIS-RUNID] " +
			"[REST-POST-TICKET-WIZARD-ANALYSIS] TicketWizardRestController " +
				"analysis"
)
public class TicketWizardRestControllerAnalysisTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_analysisEnabled", true);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", true);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardAnalysisService",
			_ticketWizardAnalysisService);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_ticketWizardPermission",
			_ticketWizardPermission);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_userAccountService",
			_userAccountService);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress("user@example.com");

		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);
	}

	@Test
	public void testDeleteProjectsAnalysisAnswersTheErrorOfTheService() {
		ResponseStatusException responseStatusException =
			_createNotFoundException();

		Mockito.doThrow(
			responseStatusException
		).when(
			_ticketWizardAnalysisService
		).stop(
			"run-1", "user@example.com"
		);

		Assertions.assertSame(
			responseStatusException,
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardRestController.deleteProjectsAnalysis(
					_jwt, _PROJECT_ERC, "run-1")));
	}

	@Test
	public void testDeleteProjectsAnalysisChecksThePermissionBeforeTheService()
		throws Exception {

		_denyPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _ticketWizardRestController.deleteProjectsAnalysis(
				_jwt, _PROJECT_ERC, "run-1"));

		Mockito.verifyNoInteractions(_ticketWizardAnalysisService);
	}

	@Test
	public void testDeleteProjectsAnalysisStopsTheRunOfTheUser()
		throws Exception {

		_ticketWizardRestController.deleteProjectsAnalysis(
			_jwt, _PROJECT_ERC, "run-1");

		Mockito.verify(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, _jwt
		);

		Mockito.verify(
			_ticketWizardAnalysisService
		).stop(
			"run-1", "user@example.com"
		);
	}

	@Test
	public void testDeleteProjectsAnalysisWhenASwitchIsOff() {
		_assertSwitches(
			() -> _ticketWizardRestController.deleteProjectsAnalysis(
				_jwt, _PROJECT_ERC, "run-1"));
	}

	@Test
	public void testDeleteProjectsAnalysisWithUserEmailAddress()
		throws Exception {

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress("Other.User@Example.com");

		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);

		_ticketWizardRestController.deleteProjectsAnalysis(
			_jwt, _PROJECT_ERC, "run-1");

		Mockito.verify(
			_ticketWizardAnalysisService
		).stop(
			"run-1", "Other.User@Example.com"
		);
	}

	@Test
	public void testGetProjectsAnalysisAnswersTheErrorOfTheService() {
		ResponseStatusException responseStatusException =
			_createNotFoundException();

		Mockito.when(
			_ticketWizardAnalysisService.getStatus("run-1", "user@example.com")
		).thenThrow(
			responseStatusException
		);

		Assertions.assertSame(
			responseStatusException,
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardRestController.getProjectsAnalysis(
					_jwt, _PROJECT_ERC, "run-1")));
	}

	@Test
	public void testGetProjectsAnalysisAnswersTheStatusOfTheRunOfTheUser()
		throws Exception {

		AnalysisRunStatus analysisRunStatus = _createAnalysisRunStatus();

		Mockito.when(
			_ticketWizardAnalysisService.getStatus("run-1", "user@example.com")
		).thenReturn(
			analysisRunStatus
		);

		Assertions.assertSame(
			analysisRunStatus,
			_ticketWizardRestController.getProjectsAnalysis(
				_jwt, _PROJECT_ERC, "run-1"));

		Mockito.verify(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, _jwt
		);
	}

	@Test
	public void testGetProjectsAnalysisChecksThePermissionBeforeTheService()
		throws Exception {

		_denyPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _ticketWizardRestController.getProjectsAnalysis(
				_jwt, _PROJECT_ERC, "run-1"));

		Mockito.verifyNoInteractions(_ticketWizardAnalysisService);
	}

	@Test
	public void testGetProjectsAnalysisWhenASwitchIsOff() {
		_assertSwitches(
			() -> _ticketWizardRestController.getProjectsAnalysis(
				_jwt, _PROJECT_ERC, "run-1"));
	}

	@Test
	public void testGetProjectsAnalysisWhenUserEmailAddressIsBlank()
		throws Exception {

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(" ");

		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _ticketWizardRestController.postProjectsAnalysis(
				_jwt, _PROJECT_ERC, "{}"));

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _ticketWizardRestController.getProjectsAnalysis(
				_jwt, _PROJECT_ERC, "run-1"));

		Mockito.verifyNoInteractions(_ticketWizardAnalysisService);
	}

	@Test
	public void testPostProjectsAnalysisAnswersTheErrorOfTheService()
		throws Exception {

		ResponseStatusException responseStatusException =
			new ResponseStatusException(
				HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS");

		Mockito.when(
			_ticketWizardAnalysisService.start(
				"{}", _jwt, _PROJECT_ERC, "user@example.com")
		).thenThrow(
			responseStatusException
		);

		Assertions.assertSame(
			responseStatusException,
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardRestController.postProjectsAnalysis(
					_jwt, _PROJECT_ERC, "{}")));
	}

	@Test
	public void testPostProjectsAnalysisChecksThePermissionBeforeTheService()
		throws Exception {

		_denyPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _ticketWizardRestController.postProjectsAnalysis(
				_jwt, _PROJECT_ERC, "{}"));

		Mockito.verifyNoInteractions(_ticketWizardAnalysisService);
	}

	@Test
	public void testPostProjectsAnalysisStartsTheRunForTheUser()
		throws Exception {

		AnalysisRunStatus analysisRunStatus = _createAnalysisRunStatus();

		Mockito.when(
			_ticketWizardAnalysisService.start(
				"{}", _jwt, _PROJECT_ERC, "user@example.com")
		).thenReturn(
			analysisRunStatus
		);

		Assertions.assertSame(
			analysisRunStatus,
			_ticketWizardRestController.postProjectsAnalysis(
				_jwt, _PROJECT_ERC, "{}"));

		Mockito.verify(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, _jwt
		);
	}

	@Test
	public void testPostProjectsAnalysisWhenASwitchIsOff() {
		_assertSwitches(
			() -> _ticketWizardRestController.postProjectsAnalysis(
				_jwt, _PROJECT_ERC, "{}"));
	}

	@Test
	public void testPostProjectsAnalysisWhenSwitchesAreNotSet() {
		TicketWizardRestController ticketWizardRestController =
			new TicketWizardRestController();

		ReflectionTestUtils.setField(
			ticketWizardRestController, "_ticketWizardAnalysisService",
			_ticketWizardAnalysisService);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> ticketWizardRestController.postProjectsAnalysis(
					_jwt, _PROJECT_ERC, "{}"));

		Assertions.assertEquals(
			"TICKET_WIZARD_DISABLED", responseStatusException.getReason());

		Mockito.verifyNoInteractions(_ticketWizardAnalysisService);
	}

	@Test
	public void testPostProjectsAnalysisWhenUserIsUnknown() throws Exception {
		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _ticketWizardRestController.postProjectsAnalysis(
				_jwt, _PROJECT_ERC, "{}"));

		Mockito.verifyNoInteractions(_ticketWizardAnalysisService);
	}

	private void _assertSwitches(Executable executable) {
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_analysisEnabled", false);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(
			"TICKET_WIZARD_ANALYSIS_DISABLED",
			responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", false);

		responseStatusException = Assertions.assertThrows(
			ResponseStatusException.class, executable);

		Assertions.assertEquals(
			"TICKET_WIZARD_DISABLED", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_ticketWizardAnalysisService, _ticketWizardPermission,
			_userAccountService);
	}

	private AnalysisRunStatus _createAnalysisRunStatus() {
		return AnalysisRunStatus.of(
			new AnalysisRun("run-1", 0, "user@example.com"));
	}

	private ResponseStatusException _createNotFoundException() {
		return new ResponseStatusException(
			HttpStatus.NOT_FOUND, "ANALYSIS_NOT_FOUND");
	}

	private void _denyPermission() throws Exception {
		Mockito.doThrow(
			new PrincipalException()
		).when(
			_ticketWizardPermission
		).check(
			_PROJECT_ERC, _jwt
		);
	}

	private static final String _PROJECT_ERC = String.valueOf(
		UUID.randomUUID());

	private final Jwt _jwt = Mockito.mock(Jwt.class);
	private final TicketWizardAnalysisService _ticketWizardAnalysisService =
		Mockito.mock(TicketWizardAnalysisService.class);
	private final TicketWizardPermission _ticketWizardPermission = Mockito.mock(
		TicketWizardPermission.class);
	private final TicketWizardRestController _ticketWizardRestController =
		new TicketWizardRestController();
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}