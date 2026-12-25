/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.List;

/**
 * @author Ibai Ruiz
 */
public class FixRequestCreated {

	public FixRequestCreated(
		String hotfixKey, String summary, String ticketId,
		List<String> warnings) {

		_hotfixKey = hotfixKey;
		_summary = summary;
		_ticketId = ticketId;
		_warnings = List.copyOf(warnings);
	}

	public String getHotfixKey() {
		return _hotfixKey;
	}

	public String getSummary() {
		return _summary;
	}

	public String getTicketId() {
		return _ticketId;
	}

	public List<String> getWarnings() {
		return _warnings;
	}

	private final String _hotfixKey;
	private final String _summary;
	private final String _ticketId;
	private final List<String> _warnings;

}