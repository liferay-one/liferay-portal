/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getOverageOrderFindings from './getOverageOrderFindings';

import type {
	InspectedOverageOrder,
	InspectedUsageReport,
	UsageReportSettings,
} from '~/types/usageInspection';

const ORDER_EXTERNAL_REFERENCE_CODE = 'OVERAGE_ORDER_PROJECT_1_100_2026_09';

const USAGE_REPORT: InspectedUsageReport = {
	accountExternalReferenceCode: 'ACCNT-001',
	dateFrom: '2026-09-01T00:00:00.000Z',
	externalReferenceCode: 'REPORT-1',
	id: 900,
	overageQuantity: 5,
	overageSkuQuantity: 5,
	productExternalReferenceCode: 'PRODUCT-100',
	r_projectToUsageReport_c_projectERC: 'PROJECT-1',
	r_projectToUsageReport_c_projectId: 300,
	skuExternalReferenceCode: 'SKU-OVERAGE',
};

function getFindings(
	overageOrders: Partial<InspectedOverageOrder>[] | null,
	usageReports = [USAGE_REPORT],
	waitingUsageReports = usageReports
) {
	return getOverageOrderFindings(
		{
			index: {
				entitlementDefinitionsBySKU: new Map(),
				productsBySKU: new Map(),
				specificationKeys: new Set(),
				usageDefinitionIds: new Set(),
			},
			overageOrdersByExternalReferenceCode: overageOrders
				? new Map(
						overageOrders.map((overageOrder) => [
							ORDER_EXTERNAL_REFERENCE_CODE,
							{
								externalReferenceCode:
									ORDER_EXTERNAL_REFERENCE_CODE,
								id: 302,
								...overageOrder,
							},
						])
					)
				: undefined,
			productIdsByExternalReferenceCode: new Map([['PRODUCT-100', 100]]),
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

	it('reports a usage report when the pending order has a line with its overage SKU for a different usage report', () => {
		const findings = getFindings([
			{
				orderItems: [
					{
						externalReferenceCode: 'REPORT-2',
						skuExternalReferenceCode: 'SKU-OVERAGE',
					},
				],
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
	});

	it('does not report a usage report that is already a line of the pending order', () => {
		expect(
			getFindings([
				{
					orderItems: [
						{
							externalReferenceCode: 'REPORT-1',
							skuExternalReferenceCode: 'SKU-OVERAGE',
						},
					],
					orderStatus: 1,
				},
			])
		).toEqual([]);
	});

	it('does not report a usage report that the generator refuses before it reads the order', () => {
		const usageReports = [
			USAGE_REPORT,
			{...USAGE_REPORT, externalReferenceCode: 'REPORT-2', id: 901},
		];

		expect(getFindings([{orderStatus: 0}], usageReports)).toEqual([]);
		expect(
			getFindings(
				[{orderStatus: 0}],
				[{...USAGE_REPORT, overageSkuQuantity: 0}]
			)
		).toEqual([]);
	});
});
