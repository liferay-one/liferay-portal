/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import {
	getOverageOrderExternalReferenceCode,
	getOverageOrderExternalReferenceCodes,
	toProductIdsByExternalReferenceCode,
} from './overageOrderUtils';

import type {InspectedProduct} from '~/types/productInspection';
import type {InspectedUsageReport} from '~/types/usageInspection';

const PRODUCT_IDS = toProductIdsByExternalReferenceCode([
	{externalReferenceCode: 'PRODUCT-100', id: 99, productId: 100},
	{externalReferenceCode: '', id: 199, productId: 200},
] as InspectedProduct[]);

const USAGE_REPORT: InspectedUsageReport = {
	accountExternalReferenceCode: 'ACCNT-001',
	dateFrom: '2026-09-01T00:00:00.000Z',
	id: 900,
	overageSkuQuantity: 5,
	productExternalReferenceCode: 'PRODUCT-100',
	r_projectToUsageReport_c_projectERC: 'prjct-028',
	skuExternalReferenceCode: 'SKU-OVERAGE',
};

describe('[MOD-ADMIN-USAGEINSPECTOR-OVERAGEORDERUTILS] overageOrderUtils', () => {
	it('builds the external reference code of the overage order from the project, the product ID, and the month', () => {
		expect(
			getOverageOrderExternalReferenceCode(USAGE_REPORT, PRODUCT_IDS)
		).toBe('OVERAGE_ORDER_PRJCT_028_100_2026_09');
	});

	it.each([
		['no account', {accountExternalReferenceCode: ''}],
		['no start date', {dateFrom: undefined}],
		['no overage SKU', {skuExternalReferenceCode: ''}],
		['no overage SKU quantity', {overageSkuQuantity: 0}],
		[
			'a product that is not in the catalog',
			{productExternalReferenceCode: 'PRODUCT-404'},
		],
		['no project', {r_projectToUsageReport_c_projectERC: undefined}],
	])(
		'gives no external reference code for a usage report with %s',
		(_, fields) => {
			expect(
				getOverageOrderExternalReferenceCode(
					{...USAGE_REPORT, ...fields},
					PRODUCT_IDS
				)
			).toBeNull();
		}
	);

	it('gives each external reference code one time, in order', () => {
		expect(
			getOverageOrderExternalReferenceCodes(
				[
					{...USAGE_REPORT, dateFrom: '2026-10-01T00:00:00.000Z'},
					USAGE_REPORT,
					{
						...USAGE_REPORT,
						id: 901,
						skuExternalReferenceCode: 'SKU-2',
					},
					{...USAGE_REPORT, overageSkuQuantity: 0},
				],
				PRODUCT_IDS
			)
		).toEqual([
			'OVERAGE_ORDER_PRJCT_028_100_2026_09',
			'OVERAGE_ORDER_PRJCT_028_100_2026_10',
		]);
	});
});
