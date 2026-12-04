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

	/**
	 * Returns whether the same request can be sent again. That is so only when
	 * the rate was limited, because then the request was refused before it
	 * ran, no opportunity was created, and the next answer can differ. A 408
	 * answer is not sent again, because the request goes to a Cloud Function
	 * that answers 408 when its own run times out, which can be after it
	 * created the opportunity. Any other 4xx answer would repeat, and after a
	 * 5xx answer an opportunity may exist. A 401 answer would repeat too,
	 * because the next request sends the same token until it expires.
	 */
	public boolean isRetriable() {
		if (_statusCode == 429) {
			return true;
		}

		return false;
	}

	private final int _statusCode;

}