/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketRequest;

import org.json.JSONObject;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * @author Ibai Ruiz
 */
public interface TicketCreator {

	public TicketCreated createTicket(
		JSONObject descriptionJSONObject, Jwt jwt,
		String projectExternalReferenceCode, String summary,
		TicketRequest ticketRequest);

	public default String fetchProjectRefusalCode(
		String projectExternalReferenceCode) {

		return null;
	}

}