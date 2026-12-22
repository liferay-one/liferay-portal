/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import {
	buildOverageOrderIndex,
	getEarliestOrderDate,
	getOverageOrderExternalReferenceCode,
	getOverageOrderScope,
	isOverageOrderDue,
} from './overageOrderUtils';

import type {
	InspectedUsageReport,
	UsageReportSettings,
} from '~/types/usageInspection';

const QUARTERLY_ORDER_DAY_OF_MONTH = 7;

const USAGE_REPORT: InspectedUsageReport = {
	accountExternalReferenceCode: 'ACCNT-001',
	dateFrom: '2026-09-01T00:00:00.000Z',
	id: 900,
	overageSkuQuantity: 5,
	r_projectToUsageReport_c_projectERC: 'prjct-028',
	r_projectToUsageReport_c_projectId: 28,
	skuExternalReferenceCode: 'SKU-OVERAGE',
};

function getScope(items: InspectedUsageReport[]) {
	return getOverageOrderScope({
		loadedAt: Date.parse('2026-12-21T00:00:00.000Z'),
		settings: {
			quarterlyOrderDayOfMonth: QUARTERLY_ORDER_DAY_OF_MONTH,
		} as UsageReportSettings,
		usageReports: {items, totalCount: items.length},
	});
}

describe('[MOD-ADMIN-USAGEINSPECTOR-OVERAGEORDERUTILS] overageOrderUtils', () => {
	it.each([
		['2026-01-01T00:00:00.000Z', 'OVERAGE_PRJCT_028_2026_Q1'],
		['2026-06-01T00:00:00.000Z', 'OVERAGE_PRJCT_028_2026_Q2'],
		['2026-09-01T00:00:00.000Z', 'OVERAGE_PRJCT_028_2026_Q3'],
		['2026-10-01T00:00:00.000Z', 'OVERAGE_PRJCT_028_2026_Q4'],
		['2026-12-01T00:00:00.000Z', 'OVERAGE_PRJCT_028_2026_Q4'],
	])(
		'builds the external reference code of the overage order from the project and the UTC quarter of %s',
		(dateFrom, externalReferenceCode) => {
			expect(
				getOverageOrderExternalReferenceCode({
					...USAGE_REPORT,
					dateFrom,
				})
			).toBe(externalReferenceCode);
		}
	);

	it.each([
		['no account', {accountExternalReferenceCode: ''}],
		['no start date', {dateFrom: undefined}],
		['no overage SKU', {skuExternalReferenceCode: ''}],
		['no overage SKU quantity', {overageSkuQuantity: 0}],
		['no project', {r_projectToUsageReport_c_projectERC: undefined}],
	])(
		'gives no external reference code for a usage report with %s',
		(_, fields) => {
			expect(
				getOverageOrderExternalReferenceCode({
					...USAGE_REPORT,
					...fields,
				})
			).toBeNull();
		}
	);

	it('gives each external reference code and each project one time, in order, with the dates of the quarters, only for the usage reports whose order is due', () => {
		expect(
			getScope([
				{
					...USAGE_REPORT,
					r_projectToUsageReport_c_projectERC: 'prjct-030',
					r_projectToUsageReport_c_projectId: 30,
				},
				USAGE_REPORT,
				{
					...USAGE_REPORT,
					dateFrom: '2026-07-01T00:00:00.000Z',
					id: 901,
					skuExternalReferenceCode: 'SKU-2',
				},
				{
					...USAGE_REPORT,
					dateFrom: '2026-10-01T00:00:00.000Z',
					id: 902,
				},
				{...USAGE_REPORT, id: 903, overageSkuQuantity: 0},
			])
		).toEqual({
			dateFrom: '2026-07-01T00:00:00.000Z',
			dateTo: '2026-10-01T00:00:00.000Z',
			externalReferenceCodes: [
				'OVERAGE_PRJCT_028_2026_Q3',
				'OVERAGE_PRJCT_030_2026_Q3',
			],
			projectIds: [28, 30],
		});
	});

	it('gives the dates from the first quarter to the last quarter, across two years', () => {
		expect(
			getScope([
				{...USAGE_REPORT, dateFrom: '2026-02-01T00:00:00.000Z'},
				{...USAGE_REPORT, dateFrom: '2025-12-01T00:00:00.000Z'},
			])
		).toMatchObject({
			dateFrom: '2025-10-01T00:00:00.000Z',
			dateTo: '2026-04-01T00:00:00.000Z',
		});
		expect(
			getScope([{...USAGE_REPORT, dateFrom: '2025-12-01T00:00:00.000Z'}])
		).toMatchObject({dateTo: '2026-01-01T00:00:00.000Z'});
	});

	it('gives an empty scope when no usage report is due for an order', () => {
		expect(getScope([])).toEqual({
			dateFrom: undefined,
			dateTo: undefined,
			externalReferenceCodes: [],
			projectIds: [],
		});
	});

	it('gives the orders of the usage reports of each project and quarter', () => {
		const overageOrder = {externalReferenceCode: '006TH0000', id: 302};

		const {
			orderIdsByExternalReferenceCode,
			overageOrdersByExternalReferenceCode,
			overageOrdersById,
		} = buildOverageOrderIndex({
			loadedAt: 0,
			orderedUsageReports: [
				{...USAGE_REPORT, commerceOrderId: 302},
				{
					...USAGE_REPORT,
					commerceOrderId: 303,
					dateFrom: '2026-07-01T00:00:00.000Z',
				},
				{
					...USAGE_REPORT,
					commerceOrderId: 304,
					dateFrom: '2026-10-01T00:00:00.000Z',
				},
				{...USAGE_REPORT, commerceOrderId: 0},
				{...USAGE_REPORT, commerceOrderId: 305, dateFrom: undefined},
			],
			overageOrders: {items: [overageOrder], totalCount: 1},
		});

		expect([...orderIdsByExternalReferenceCode]).toEqual([
			['OVERAGE_PRJCT_028_2026_Q3', new Set([302, 303])],
			['OVERAGE_PRJCT_028_2026_Q4', new Set([304])],
		]);
		expect(overageOrdersByExternalReferenceCode.get('006TH0000')).toBe(
			overageOrder
		);
		expect(overageOrdersById.get(302)).toBe(overageOrder);
	});

	it('gives no orders of usage reports for an inspection that the browser keeps from a previous version', () => {
		expect(
			buildOverageOrderIndex({
				loadedAt: 0,
				overageOrders: {items: [], totalCount: 0},
			}).orderIdsByExternalReferenceCode.size
		).toBe(0);
	});

	it.each([
		['2026-09-01T00:00:00.000Z', '2026-10-07T00:00:00.000Z'],
		['2026-10-01T00:00:00.000Z', '2027-01-07T00:00:00.000Z'],
		['2026-12-01T00:00:00.000Z', '2027-01-07T00:00:00.000Z'],
	])(
		'makes the order of a usage report of %s due from the day of the settings in the month after its quarter',
		(dateFrom, earliestOrderDate) => {
			const usageReport = {...USAGE_REPORT, dateFrom};

			const earliestOrderTime = Date.parse(earliestOrderDate);

			expect(
				getEarliestOrderDate(QUARTERLY_ORDER_DAY_OF_MONTH, usageReport)
			).toEqual(new Date(earliestOrderDate));
			expect(
				isOverageOrderDue(
					earliestOrderTime - 1,
					QUARTERLY_ORDER_DAY_OF_MONTH,
					usageReport
				)
			).toBe(false);
			expect(
				isOverageOrderDue(
					earliestOrderTime,
					QUARTERLY_ORDER_DAY_OF_MONTH,
					usageReport
				)
			).toBe(true);
		}
	);

	it('does not wait for the quarter of a usage report with no start date', () => {
		const usageReport = {...USAGE_REPORT, dateFrom: undefined};

		expect(
			getEarliestOrderDate(QUARTERLY_ORDER_DAY_OF_MONTH, usageReport)
		).toBeUndefined();
		expect(
			isOverageOrderDue(0, QUARTERLY_ORDER_DAY_OF_MONTH, usageReport)
		).toBe(true);
	});
});
