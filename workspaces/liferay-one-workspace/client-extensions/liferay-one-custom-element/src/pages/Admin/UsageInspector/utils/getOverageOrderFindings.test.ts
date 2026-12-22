/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getOverageOrderFindings from './getOverageOrderFindings';
import {buildOverageOrderIndex} from './overageOrderUtils';

import type {
	InspectedOverageOrder,
	InspectedOverageOrderItem,
	InspectedUsageReport,
	UsageReportSettings,
} from '~/types/usageInspection';

const ORDER_EXTERNAL_REFERENCE_CODE = 'OVERAGE_PROJECT_1_2026_Q3';

const USAGE_REPORT: InspectedUsageReport = {
	accountExternalReferenceCode: 'ACCNT-001',
	dateFrom: '2026-09-01T00:00:00.000Z',
	externalReferenceCode: 'REPORT-1',
	id: 900,
	overageQuantity: 5,
	overageSkuQuantity: 5,
	r_projectToUsageReport_c_projectERC: 'PROJECT-1',
	r_projectToUsageReport_c_projectId: 300,
	skuExternalReferenceCode: 'SKU-OVERAGE',
};

function toOrderItem(
	externalReferenceCode: string,
	startDate?: string
): InspectedOverageOrderItem {
	return {
		customFields: startDate
			? [
					{customValue: {data: 'SAMPLE'}, name: 'contractId'},
					{customValue: {data: startDate}, name: 'startDate'},
				]
			: undefined,
		externalReferenceCode,
		skuExternalReferenceCode: 'SKU-OVERAGE',
	};
}

function toOrderedUsageReport(
	commerceOrderId: number,
	dateFrom = '2026-07-01T00:00:00.000Z'
): InspectedUsageReport {
	return {...USAGE_REPORT, commerceOrderId, dateFrom, id: commerceOrderId};
}

function getBlockedFindings(
	overageOrders: Partial<InspectedOverageOrder>[],
	orderedUsageReports: InspectedUsageReport[]
) {
	return getFindings(
		overageOrders,
		undefined,
		undefined,
		orderedUsageReports
	);
}

function getFindings(
	overageOrders: Partial<InspectedOverageOrder>[] | null,
	usageReports = [USAGE_REPORT],
	waitingUsageReports = usageReports,
	orderedUsageReports: InspectedUsageReport[] = []
) {
	return getOverageOrderFindings(
		{
			index: {
				entitlementDefinitionsBySKU: new Map(),
				productsBySKU: new Map(),
				specificationKeys: new Set(),
				usageDefinitionIds: new Set(),
			},
			overageOrderIndex: overageOrders
				? buildOverageOrderIndex({
						loadedAt: 0,
						orderedUsageReports,
						overageOrders: {
							items: overageOrders.map((overageOrder) => ({
								externalReferenceCode:
									ORDER_EXTERNAL_REFERENCE_CODE,
								id: 302,
								...overageOrder,
							})),
							totalCount: overageOrders.length,
						},
					})
				: undefined,
			settings: {} as UsageReportSettings,
			usageKinds: [],
		},
		usageReports,
		waitingUsageReports
	);
}

describe('[MOD-ADMIN-USAGEINSPECTOR-GETOVERAGEORDERFINDINGS] getOverageOrderFindings', () => {
	it('has no findings when the overage orders did not load, or when the usage report has no order', () => {
		expect(getFindings(null)).toEqual([]);
		expect(getFindings([])).toEqual([]);
	});

	it('has no findings for a pending order with no line for the overage SKU', () => {
		expect(
			getFindings([
				{
					orderItems: [
						{
							externalReferenceCode: 'REPORT-2',
							skuExternalReferenceCode: 'SKU-OTHER',
						},
					],
					orderStatus: 1,
				},
			])
		).toEqual([]);
	});

	it('reports a usage report whose overage order is not pending, with the order and its status', () => {
		const findings = getFindings([
			{orderStatus: 0, orderStatusInfo: {label_i18n: 'Completed'}},
		]);

		expect(findings).toMatchObject([
			{
				collection: 'usageReports',
				ids: [900],
				message: 'the-overage-order-of-usage-reports-is-not-pending',
				records: [
					{
						detail: 'Order 302 has the status Completed.',
						id: 900,
						label: 'REPORT-1',
					},
				],
				severity: 'danger',
				step: 'overageOrder',
			},
		]);
	});

	it('reports a late usage report when the approval of the order replaced its external reference code', () => {
		expect(
			getBlockedFindings(
				[
					{
						externalReferenceCode: '006TH00000EXAMPLE',
						orderStatus: 10,
						orderStatusInfo: {label_i18n: 'Processing'},
					},
				],
				[toOrderedUsageReport(302)]
			)
		).toMatchObject([
			{
				ids: [900],
				message: 'the-overage-order-of-usage-reports-is-not-pending',
				records: [{detail: 'Order 302 has the status Processing.'}],
			},
		]);
	});

	it('reports a usage report when monthly orders have other usage reports of its quarter, with each order', () => {
		expect(
			getBlockedFindings(
				[
					{
						externalReferenceCode: 'OVERAGE_PROJECT_1_1_2026_07',
						id: 303,
						orderStatus: 1,
						orderStatusInfo: {label_i18n: 'Pending'},
					},
				],
				[
					toOrderedUsageReport(303),
					toOrderedUsageReport(304, '2026-08-01T00:00:00.000Z'),
				]
			)
		).toMatchObject([
			{
				collection: 'usageReports',
				ids: [900],
				message:
					'the-quarter-of-usage-reports-has-another-overage-order',
				records: [
					{
						detail: 'Order 303 has the status Pending. Order 304 did not load.',
					},
				],
				severity: 'danger',
				step: 'overageOrder',
			},
		]);
	});

	it('reports a usage report when a monthly order has other usage reports of its quarter next to the pending quarterly order', () => {
		expect(
			getBlockedFindings(
				[
					{orderItems: [toOrderItem('REPORT-2')], orderStatus: 1},
					{
						externalReferenceCode: 'OVERAGE_PROJECT_1_1_2026_07',
						id: 303,
						orderStatus: 1,
						orderStatusInfo: {label_i18n: 'Pending'},
					},
				],
				[toOrderedUsageReport(302), toOrderedUsageReport(303)]
			)
		).toMatchObject([
			{
				message:
					'the-quarter-of-usage-reports-has-another-overage-order',
				records: [{detail: 'Order 303 has the status Pending.'}],
			},
		]);
	});

	it('does not report a usage report when the other usage reports of its quarter are on the pending quarterly order, or when only another quarter has an order', () => {
		expect(
			getBlockedFindings([{orderStatus: 1}], [toOrderedUsageReport(302)])
		).toEqual([]);
		expect(
			getBlockedFindings(
				[],
				[toOrderedUsageReport(303, '2026-06-01T00:00:00.000Z')]
			)
		).toEqual([]);
	});

	it.each([
		['for the same month', '2026-09-01T00:00:00Z'],
		['with no start date', undefined],
		['with the default start date', '1970-01-01T00:00:00Z'],
	])(
		'reports a usage report when the pending order has a line with its overage SKU for a different usage report, %s',
		(_, startDate) => {
			const findings = getFindings([
				{
					orderItems: [toOrderItem('REPORT-2', startDate)],
					orderStatus: 1,
				},
			]);

			expect(findings).toMatchObject([
				{
					ids: [900],
					message:
						'the-pending-overage-order-has-the-overage-sku-of-usage-reports',
					records: [
						{
							detail: 'Order 302 has a line with SKU External Reference Code SKU-OVERAGE.',
							id: 900,
						},
					],
					severity: 'danger',
				},
			]);
		}
	);

	it('does not report a usage report when the pending order has a line with its overage SKU for a different month', () => {
		expect(
			getFindings([
				{
					orderItems: [
						toOrderItem('REPORT-2', '2026-07-01T00:00:00Z'),
						toOrderItem('REPORT-3', '2026-08-01T00:00:00Z'),
					],
					orderStatus: 1,
				},
			])
		).toEqual([]);
	});

	it('does not report a usage report that is already a line of the pending order', () => {
		expect(
			getFindings([
				{
					orderItems: [
						toOrderItem('REPORT-1', '2026-09-01T00:00:00Z'),
					],
					orderStatus: 1,
				},
			])
		).toEqual([]);
	});

	it('does not report a usage report that the generator refuses before it reads the order', () => {
		const usageReports = [
			USAGE_REPORT,
			{
				...USAGE_REPORT,
				dateFrom: '2026-08-01T00:00:00.000Z',
				externalReferenceCode: 'REPORT-2',
				id: 901,
			},
		];

		expect(getFindings([{orderStatus: 0}], usageReports)[0].ids).toEqual([
			900, 901,
		]);
		expect(
			getFindings([{orderStatus: 0}], usageReports, [
				...usageReports,
				{
					...usageReports[1],
					externalReferenceCode: 'REPORT-3',
					id: 902,
				},
			])
		).toEqual([]);
		expect(
			getFindings(
				[{orderStatus: 0}],
				[{...USAGE_REPORT, overageSkuQuantity: 0}]
			)
		).toEqual([]);
	});
});
