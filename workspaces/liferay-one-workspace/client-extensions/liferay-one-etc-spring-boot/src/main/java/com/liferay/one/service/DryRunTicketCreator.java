/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketRequest;
import com.liferay.petra.string.StringBundler;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * @author Ibai Ruiz
 */
@Component
@ConditionalOnProperty(
	havingValue = "dryrun", matchIfMissing = true,
	name = "liferay.one.ticket.wizard.ticket.creator"
)
public class DryRunTicketCreator implements TicketCreator {

	@Override
	public TicketCreated createTicket(
		JSONObject descriptionJSONObject, Jwt jwt,
		String projectExternalReferenceCode, String summary,
		TicketRequest ticketRequest) {

		long number = _atomicLong.incrementAndGet();

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Dry run: no ticket was created for project ",
					projectExternalReferenceCode, ", request number ", number));
		}

		return new TicketCreated(
			summary, "DRYRUN-" + number, List.of("DRY_RUN"));
	}

	private static final Log _log = LogFactory.getLog(
		DryRunTicketCreator.class);

	private final AtomicLong _atomicLong = new AtomicLong();

}