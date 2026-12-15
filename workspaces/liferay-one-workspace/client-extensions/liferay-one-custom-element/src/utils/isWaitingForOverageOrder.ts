/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {InspectedUsageReport} from '~/types/usageInspection';

export function isWaitingForOverageOrder({
	commerceOrderId,
	overageQuantity,
}: InspectedUsageReport) {
	return !Number(commerceOrderId) && Number(overageQuantity) > 0;
}

export default isWaitingForOverageOrder;
