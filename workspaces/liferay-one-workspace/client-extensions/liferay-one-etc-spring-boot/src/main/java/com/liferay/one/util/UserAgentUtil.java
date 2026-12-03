/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

/**
 * Names the headless client that sends a request, so that the access logs of
 * the portal show which client of the sidecar made each call.
 *
 * @author Allen Ziegenfus
 */
public class UserAgentUtil {

	public static String getUserAgent(Class<?> resourceClass) {
		Package resourcePackage = resourceClass.getPackage();

		String packageName = resourcePackage.getName();

		packageName = packageName.substring(
			"com.liferay.".length(), packageName.indexOf(".resource."));

		return "liferay-one-etc-spring-boot (" + packageName.replace('.', '-') +
			")";
	}

}