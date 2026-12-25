/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.TicketOptions;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * @author Ibai Ruiz
 */
@Service
public class TicketWizardOptionsService {

	public TicketOptions getTicketOptions() throws Exception {
		TicketOptions ticketOptions = _ticketOptions;

		if ((ticketOptions != null) &&
			(System.currentTimeMillis() < _expirationTime)) {

			return ticketOptions;
		}

		synchronized (_lock) {
			ticketOptions = _ticketOptions;

			if ((ticketOptions != null) &&
				(System.currentTimeMillis() < _expirationTime)) {

				return ticketOptions;
			}

			try {
				ticketOptions = _ticketOptionsProvider.getTicketOptions();
			}
			catch (Exception exception) {
				if (_ticketOptions == null) {
					throw exception;
				}

				if (_log.isWarnEnabled()) {
					_log.warn(
						"Unable to load the ticket options, using the last " +
							"good ones",
						exception);
				}

				_expirationTime = System.currentTimeMillis() + (60 * 1000);

				return _ticketOptions;
			}

			_expirationTime = System.currentTimeMillis() + (60 * 60 * 1000);
			_ticketOptions = ticketOptions;

			return ticketOptions;
		}
	}

	private static final Log _log = LogFactory.getLog(
		TicketWizardOptionsService.class);

	private volatile long _expirationTime;
	private final Object _lock = new Object();
	private volatile TicketOptions _ticketOptions;

	@Autowired
	private TicketOptionsProvider _ticketOptionsProvider;

}