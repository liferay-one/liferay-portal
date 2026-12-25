/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.model.AnalysisRunStatus;
import com.liferay.one.model.FixRequestCreated;
import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.model.TicketProjectEligibility;
import com.liferay.one.permission.TicketWizardPermission;
import com.liferay.one.service.TicketWizardAnalysisService;
import com.liferay.one.service.TicketWizardFixRequestService;
import com.liferay.one.service.TicketWizardOptionsService;
import com.liferay.one.service.TicketWizardService;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@RequestMapping("/ticket-wizard")
@RestController
public class TicketWizardRestController extends OneBaseRestController {

	@DeleteMapping("/projects/{externalReferenceCode}/analysis/{runId}")
	public void deleteProjectsAnalysis(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("runId") String runId)
		throws Exception {

		_checkAnalysisEnabled();
		_ticketWizardPermission.check(externalReferenceCode, jwt);

		_ticketWizardAnalysisService.stop(runId, _getUserKey(jwt));
	}

	@GetMapping("/options")
	public TicketOptions getOptions(@AuthenticationPrincipal Jwt jwt)
		throws Exception {

		_checkEnabled();
		getMyUserAccount(jwt);

		return _ticketWizardOptionsService.getTicketOptions();
	}

	@GetMapping("/projects/{externalReferenceCode}/analysis/{runId}")
	public AnalysisRunStatus getProjectsAnalysis(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("runId") String runId)
		throws Exception {

		_checkAnalysisEnabled();
		_ticketWizardPermission.check(externalReferenceCode, jwt);

		return _ticketWizardAnalysisService.getStatus(runId, _getUserKey(jwt));
	}

	@GetMapping("/projects/{externalReferenceCode}/eligibility")
	public TicketProjectEligibility getProjectsEligibility(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_checkEnabled();
		_ticketWizardPermission.check(externalReferenceCode, jwt);

		return _ticketWizardService.getProjectEligibility(
			externalReferenceCode);
	}

	@ExceptionHandler(ResponseStatusException.class)
	@Override
	public ResponseEntity<?> handleException(
		ResponseStatusException responseStatusException) {

		return TicketWizardResponseStatusHandler.handle(
			responseStatusException);
	}

	@PostMapping("/projects/{externalReferenceCode}/analysis")
	public AnalysisRunStatus postProjectsAnalysis(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody String body)
		throws Exception {

		_checkAnalysisEnabled();
		_ticketWizardPermission.check(externalReferenceCode, jwt);

		return _ticketWizardAnalysisService.start(
			body, jwt, externalReferenceCode, _getUserKey(jwt));
	}

	@PostMapping("/projects/{externalReferenceCode}/fix-requests")
	public FixRequestCreated postProjectsFixRequests(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody String body)
		throws Exception {

		_checkEnabled();
		_ticketWizardPermission.check(externalReferenceCode, jwt);

		return _ticketWizardFixRequestService.createFixRequest(
			body, jwt, externalReferenceCode);
	}

	@PostMapping("/projects/{externalReferenceCode}/support-engineer-requests")
	public TicketCreated postProjectsSupportEngineerRequests(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody String body)
		throws Exception {

		_checkEnabled();
		_ticketWizardPermission.check(externalReferenceCode, jwt);

		return _ticketWizardService.createEngineerRequest(
			body, jwt, externalReferenceCode);
	}

	@PostMapping("/projects/{externalReferenceCode}/tickets")
	public TicketCreated postProjectsTickets(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody String body)
		throws Exception {

		_checkEnabled();
		_ticketWizardPermission.check(externalReferenceCode, jwt);

		return _ticketWizardService.createTicket(
			body, jwt, externalReferenceCode);
	}

	private void _checkAnalysisEnabled() {
		_checkEnabled();

		if (!_analysisEnabled) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, "TICKET_WIZARD_ANALYSIS_DISABLED");
		}
	}

	private void _checkEnabled() {
		if (!_enabled) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, "TICKET_WIZARD_DISABLED");
		}
	}

	private String _getUserKey(Jwt jwt) throws Exception {
		UserAccount userAccount = getMyUserAccount(jwt);

		String emailAddress = userAccount.getEmailAddress();

		if ((emailAddress == null) || emailAddress.isBlank()) {
			throw new PrincipalException();
		}

		return emailAddress;
	}

	@Value("${liferay.one.ticket.wizard.analysis.enabled:false}")
	private boolean _analysisEnabled;

	@Value("${liferay.one.ticket.wizard.enabled:false}")
	private boolean _enabled;

	@Autowired
	private TicketWizardAnalysisService _ticketWizardAnalysisService;

	@Autowired
	private TicketWizardFixRequestService _ticketWizardFixRequestService;

	@Autowired
	private TicketWizardOptionsService _ticketWizardOptionsService;

	@Autowired
	private TicketWizardPermission _ticketWizardPermission;

	@Autowired
	private TicketWizardService _ticketWizardService;

}