/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.constants;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * @author Amos Fong
 */
public class EnvironmentConstants {

	public static final String ACTIVATION_MODE_OFFLINE = "offline";

	public static final String ACTIVATION_MODE_ONLINE = "online";

	public static final String ACTIVATION_STATUS_ACTIVE = "active";

	public static final String ACTIVATION_STATUS_INACTIVE = "inactive";

	public static final String ACTIVATION_STATUS_PENDING = "pending";

	public static final String AI_HUB_REGION_EU = "EU";

	public static final String AI_HUB_REGION_US = "US";

	public static final String LICENSE_STATUS_ACTIVE = "active";

	public static final String LICENSE_STATUS_DEACTIVATED = "deactivated";

	public static final String LICENSE_STATUS_EXPIRED = "expired";

	public static final String LICENSE_STATUS_SUSPENDED = "suspended";

	public static final String LICENSE_STATUS_TERMINATED = "terminated";

	public static final String LICENSE_STATUS_UNACTIVATED = "unactivated";

	public static final String OFFERING_AI_HUB = "AI Hub";

	public static final String OFFERING_ANALYTICS_CLOUD = "Analytics Cloud";

	public static final String OFFERING_CLOUD_NATIVE = "Cloud Native";

	public static final String OFFERING_DSR = "DSR";

	public static final String OFFERING_DXP = "DXP";

	public static final String OFFERING_PAAS = "PaaS";

	public static final String OFFERING_SAAS = "SaaS";

	public static final String PROFILE_ANALYTICS_CLOUD = "analytics-cloud";

	public static final String PROFILE_PAAS = "paas";

	public static final String PROFILE_SAAS = "saas";

	public static final String TYPE_BACKUP = "backup";

	public static final String TYPE_DEVELOPER = "developer";

	public static final String TYPE_NONPRODUCTION = "non-production";

	public static final String TYPE_PRODUCTION = "production";

	public static final String TYPE_UAT = "uat";

	public static final List<String> dxpTypes = Collections.unmodifiableList(
		Arrays.asList(TYPE_BACKUP, TYPE_NONPRODUCTION, TYPE_PRODUCTION));
	public static final List<String> profiles = Collections.unmodifiableList(
		Arrays.asList(PROFILE_ANALYTICS_CLOUD, PROFILE_PAAS, PROFILE_SAAS));
	public static final List<String> types = Collections.unmodifiableList(
		Arrays.asList(TYPE_NONPRODUCTION, TYPE_PRODUCTION, TYPE_UAT));

}