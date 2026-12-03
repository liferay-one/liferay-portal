/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.exception;

/**
 * @author Ricardo Mariz
 */
public class SalesforceOpportunityException extends Exception {

	public SalesforceOpportunityException(
		String message, int statusCode, Throwable throwable) {

		super(message, throwable);

		_statusCode = statusCode;
	}

	public int getStatusCode() {
		return _statusCode;
	}

	private final int _statusCode;

}