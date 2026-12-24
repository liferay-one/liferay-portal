/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.petra.string.StringBundler;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
public class TicketWizardResponseStatusHandler {

	public static ResponseEntity<?> handle(
		ResponseStatusException responseStatusException) {

		HttpStatusCode statusCode = responseStatusException.getStatusCode();

		if (!statusCode.is4xxClientError()) {
			_log.error(
				responseStatusException.getBody(), responseStatusException);
		}
		else if (_log.isWarnEnabled()) {
			_log.warn(
				StringBundler.concat(
					"Ticket wizard request answered ", statusCode.value(), ": ",
					responseStatusException.getReason()));
		}

		return new ResponseEntity<>(
			responseStatusException.getBody(), statusCode);
	}

	private static final Log _log = LogFactory.getLog(
		TicketWizardResponseStatusHandler.class);

}