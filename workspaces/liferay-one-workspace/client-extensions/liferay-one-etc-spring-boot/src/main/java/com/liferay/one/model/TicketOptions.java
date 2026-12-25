/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.List;

/**
 * @author Ibai Ruiz
 */
public class TicketOptions {

	public TicketOptions(
		List<TicketOfferingOption> offerings,
		List<TicketOption> systemStatuses) {

		_offerings = List.copyOf(offerings);
		_systemStatuses = List.copyOf(systemStatuses);
	}

	public List<TicketOfferingOption> getOfferings() {
		return _offerings;
	}

	public List<TicketOption> getSystemStatuses() {
		return _systemStatuses;
	}

	private final List<TicketOfferingOption> _offerings;
	private final List<TicketOption> _systemStatuses;

}