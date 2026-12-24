/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * @author Ibai Ruiz
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TicketProjectEligibility {

	public TicketProjectEligibility(String reason) {
		_reason = reason;
	}

	public String getReason() {
		return _reason;
	}

	public boolean isEligible() {
		if (_reason == null) {
			return true;
		}

		return false;
	}

	private final String _reason;

}