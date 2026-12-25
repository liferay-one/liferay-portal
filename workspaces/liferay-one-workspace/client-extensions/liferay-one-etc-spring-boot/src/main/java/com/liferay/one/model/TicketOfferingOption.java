/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.List;

/**
 * @author Ibai Ruiz
 */
public class TicketOfferingOption extends TicketOption {

	public TicketOfferingOption(
		List<TicketOption> components, String key, String name,
		boolean versionRequired) {

		super(key, name);

		_components = List.copyOf(components);
		_versionRequired = versionRequired;
	}

	public List<TicketOption> getComponents() {
		return _components;
	}

	public boolean isVersionRequired() {
		return _versionRequired;
	}

	private final List<TicketOption> _components;
	private final boolean _versionRequired;

}