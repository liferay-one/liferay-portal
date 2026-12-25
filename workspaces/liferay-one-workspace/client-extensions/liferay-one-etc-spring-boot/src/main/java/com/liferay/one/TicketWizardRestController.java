/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.model.TicketProjectEligibility;
import com.liferay.one.permission.TicketWizardPermission;
import com.liferay.one.service.TicketWizardOptionsService;
import com.liferay.one.service.TicketWizardService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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

	@GetMapping("/options")
	public TicketOptions getOptions(@AuthenticationPrincipal Jwt jwt)
		throws Exception {

		_checkEnabled();
		getMyUserAccount(jwt);

		return _ticketWizardOptionsService.getTicketOptions();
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

	private void _checkEnabled() {
		if (!_enabled) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, "TICKET_WIZARD_DISABLED");
		}
	}

	@Value("${liferay.one.ticket.wizard.enabled:false}")
	private boolean _enabled;

	@Autowired
	private TicketWizardOptionsService _ticketWizardOptionsService;

	@Autowired
	private TicketWizardPermission _ticketWizardPermission;

	@Autowired
	private TicketWizardService _ticketWizardService;

}