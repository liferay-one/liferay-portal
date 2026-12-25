/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

/**
 * @author Ibai Ruiz
 */
public class TicketOption {

	public TicketOption(String key, String name) {
		_key = key;
		_name = name;
	}

	public String getKey() {
		return _key;
	}

	public String getName() {
		return _name;
	}

	private final String _key;
	private final String _name;

}