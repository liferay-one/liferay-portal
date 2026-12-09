/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.constants;

import java.time.Duration;

/**
 * @author Felipe Veloso
 */
public class CommerceOrderItemConstants {

	public static final Duration EFFECTIVE_END_DATE_GRACE = Duration.ofDays(30);

	public static final String ORDER_TYPE_TEMPORARY = "Temporary";

	public static final String STATUS_APPROVED = "Approved";

	public static final String STATUS_CANCELED = "Canceled";

}