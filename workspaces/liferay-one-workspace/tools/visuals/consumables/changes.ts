/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

/**
 * The items of the consumables visual that a comparison marks: every
 * metric, with its entitlement definitions, their SKUs, and the role of
 * each SKU. A change to any of them changes what the generator reports for
 * the metric.
 */

import type {IChangeItem} from '../lib.ts';

export function changeItems(data: any): IChangeItem[] {
	return data.metrics.map((metric: any) => ({
		key: `metric:${metric.erc}`,
		kind: 'metrics',
		label: metric.erc,
		value: metric,
	}));
}
