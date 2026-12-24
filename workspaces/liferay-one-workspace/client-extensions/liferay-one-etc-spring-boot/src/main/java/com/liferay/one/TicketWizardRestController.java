/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.model.TicketOptions;
import com.liferay.one.service.TicketWizardOptionsService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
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

	@ExceptionHandler(ResponseStatusException.class)
	@Override
	public ResponseEntity<?> handleException(
		ResponseStatusException responseStatusException) {

		return TicketWizardResponseStatusHandler.handle(
			responseStatusException);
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

}