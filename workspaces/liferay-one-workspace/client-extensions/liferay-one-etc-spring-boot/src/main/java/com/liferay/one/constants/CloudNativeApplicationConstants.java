/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.constants;

import java.util.List;
import java.util.Map;

/**
 * @author Allen Ziegenfus
 */
public class CloudNativeApplicationConstants {

	public static final String KEY_CD = "cd";

	public static final String KEY_MONITORING = "monitoring";

	public static final String KEY_TASKS = "tasks";

	public static final String KEY_VIEWER = "viewer";

	public static final List<String> KEYS = List.of(
		KEY_CD, KEY_MONITORING, KEY_TASKS, KEY_VIEWER);

	public static final Map<String, String> accountRoleNames = Map.of(
		KEY_CD, RoleConstants.NAME_CNE_CONTINUOUS_DELIVERY, KEY_MONITORING,
		RoleConstants.NAME_CNE_MONITORING, KEY_TASKS,
		RoleConstants.NAME_CNE_TASKS, KEY_VIEWER,
		RoleConstants.NAME_CNE_VIEWER);

	public static final Map<String, String> labels = Map.of(
		KEY_CD, "Continuous Delivery", KEY_MONITORING, "Monitoring", KEY_TASKS,
		"Tasks", KEY_VIEWER, "Viewer");

	public static String getKey(String accountRoleName) {
		for (Map.Entry<String, String> entry : accountRoleNames.entrySet()) {
			if (accountRoleName.equals(entry.getValue())) {
				return entry.getKey();
			}
		}

		return null;
	}

}
