/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.petra.string.StringPool;

/**
 * @author Ibai Ruiz
 */
public class AgentCallResult {

	public static final String ERROR_CODE_NETWORK = "network";

	public static final String ERROR_CODE_NOT_CONFIGURED = "not_configured";

	public static final String ERROR_CODE_RATE_LIMITED = "rate_limited";

	public static final String ERROR_CODE_SERVER = "server";

	public static final String ERROR_CODE_TIMEOUT = "timeout";

	public static final String ERROR_CODE_UNAUTHORIZED = "unauthorized";

	public static AgentCallResult createCompletedAgentCallResult(
		String output) {

		if (output == null) {
			output = StringPool.BLANK;
		}

		return new AgentCallResult(null, output);
	}

	public static AgentCallResult createUnavailableAgentCallResult(
		String errorCode) {

		return new AgentCallResult(errorCode, StringPool.BLANK);
	}

	public String getErrorCode() {
		return _errorCode;
	}

	public String getOutput() {
		return _output;
	}

	public boolean isUnavailable() {
		if (_errorCode != null) {
			return true;
		}

		return false;
	}

	private AgentCallResult(String errorCode, String output) {
		_errorCode = errorCode;
		_output = output;
	}

	private final String _errorCode;
	private final String _output;

}