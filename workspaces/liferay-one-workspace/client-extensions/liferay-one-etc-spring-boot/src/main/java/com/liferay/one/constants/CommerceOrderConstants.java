/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.constants;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * @author Keven Leone
 */
public class CommerceOrderConstants {

	public static final String MARKETPLACE_ORDER_TYPE_OVERAGE = "overage";

	public static final int ORDER_PAYMENT_STATUS_COMPLETED = 0;

	public static final int ORDER_PAYMENT_STATUS_NOT_REQUIRED = 23;

	public static final int ORDER_PAYMENT_STATUS_PENDING = 1;

	public static final int ORDER_STATUS_CANCELLED = 8;

	public static final int ORDER_STATUS_COMPLETED = 0;

	public static final int ORDER_STATUS_IN_PROGRESS = 6;

	public static final int ORDER_STATUS_ON_HOLD = 20;

	public static final int ORDER_STATUS_OPEN = 2;

	public static final int ORDER_STATUS_PENDING = 1;

	public static final int ORDER_STATUS_PROCESSING = 10;

	public static final String ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP = "CMP";

	public static final String ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP_TRIAL =
		"CMP_TRIAL";

	public static final String ORDER_TYPE_EXTERNAL_REFERENCE_CODE_DSR = "DSR";

	public static final String ORDER_TYPE_EXTERNAL_REFERENCE_CODE_DSR_TRIAL =
		"DSR_TRIAL";

	public static final String ORDER_TYPE_EXTERNAL_REFERENCE_CODE_LDP = "LDP";

	public static final String ORDER_TYPE_EXTERNAL_REFERENCE_CODE_SALESFORCE =
		"SALESFORCE";

	public static final List<String>
		cloudInstallableOrderTypeExternalReferenceCodes =
			Collections.unmodifiableList(
				Arrays.asList("CLIENT_EXTENSION", "CLOUDAPP", "CLOUD_APP"));
	public static final List<String>
		selfServiceTrialOrderTypeExternalReferenceCodes =
			Collections.unmodifiableList(
				Arrays.asList(
					ORDER_TYPE_EXTERNAL_REFERENCE_CODE_CMP_TRIAL,
					ORDER_TYPE_EXTERNAL_REFERENCE_CODE_DSR_TRIAL));

}