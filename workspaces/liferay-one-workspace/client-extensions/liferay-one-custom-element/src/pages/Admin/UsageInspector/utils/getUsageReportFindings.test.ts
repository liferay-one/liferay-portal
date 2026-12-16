/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getUsageReportFindings from './getUsageReportFindings';

import type {InspectedProduct} from '~/types/productInspection';
import type {
	AccountCurrencyInspection,
	InspectedEntitlement,
	InspectedUsageReport,
	UsageFinding,
	UsageKind,
	UsageReportSettings,
} from '~/types/usageInspection';

const USAGE_REPORT: InspectedUsageReport = {
	accountExternalReferenceCode: 'ACCNT-001',
	commerceOrderId: 0,
	dateFrom: '2026-09-01T00:00:00.000Z',
	id: 900,
	overageQuantity: 5,
	overageSkuQuantity: 5,
	productExternalReferenceCode: 'PRODUCT-100',
	r_projectToUsageReport_c_projectERC: 'PROJECT-1',
	r_projectToUsageReport_c_projectId: 300,
	skuExternalReferenceCode: 'SKU-OVERAGE',
};

const ENTITLEMENT_DEFINITION = {
	externalReferenceCode: 'C_ENT_DEF_DATABASE',
	id: 500,
	overageRate: 4,
	overageSkuExternalReferenceCode: 'SKU-OVERAGE',
	skuExternalReferenceCodes: ['SKU-ALLOTMENT'],
};

const ENTITLEMENT: InspectedEntitlement = {
	id: 800,
	r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId: 500,
	r_projectToEntitlement_c_projectERC: 'PROJECT-1',
};

const SETTINGS: UsageReportSettings = {
	byteUnits: ['bytes', 'GB', 'GiB', 'TB', 'TiB'],
	commerceChannelExternalReferenceCode: 'TEST_CHANNEL',
	consumptionRoleAddOn: 'add-on',
	consumptionRoleAllotment: 'allotment',
	consumptionRoleOptionKey: 'consumption-role',
	consumptionRoleOverage: 'overage',
	defaultCurrencyCode: 'EUR',
	reviewStatusReadyForReview: 'readyForReview',
	usageSources: [{key: 'composable-account-usage', keyedByAccount: true}],
};

const NO_ACCOUNT_CURRENCY_PROBLEMS: AccountCurrencyInspection = {
	accountExternalReferenceCodesWithUncheckedCurrency: [],
	accountExternalReferenceCodesWithoutCurrency: [],
};

const PRODUCT: Partial<InspectedProduct> = {
	externalReferenceCode: 'PRODUCT-100',
	id: 100,
	skus: [],
};

function toUsageKind(overageBucketSize: number): UsageKind {
	return {
		allotmentEntitlementDefinitions: [ENTITLEMENT_DEFINITION],
		entitlementDefinitions: [ENTITLEMENT_DEFINITION],
		skuRows: [
			{
				consumptionRole: 'allotment',
				entitlementDefinition: ENTITLEMENT_DEFINITION,
				id: 1,
				product: PRODUCT as InspectedProduct,
				skuExternalReferenceCode: 'SKU-ALLOTMENT',
			},
		],
		usageDefinition: {
			externalReferenceCode: 'database-monthly',
			id: 700,
			overageBucketSize,
		},
	};
}

function getAllFindings(
	usageReports: InspectedUsageReport[],
	{
		accountCurrencyInspection = NO_ACCOUNT_CURRENCY_PROBLEMS,
		entitlements = [ENTITLEMENT],
		setupFindings = [],
		usageKind = toUsageKind(2),
		waitingUsageReports = usageReports,
	}: {
		accountCurrencyInspection?: AccountCurrencyInspection | null;
		entitlements?: InspectedEntitlement[];
		setupFindings?: UsageFinding[];
		usageKind?: UsageKind;
		waitingUsageReports?: InspectedUsageReport[];
	} = {}
) {
	return getUsageReportFindings(
		usageKind,
		{
			entitlementsByUsageDefinitionId: {
				[usageKind.usageDefinition.id]: {
					items: entitlements,
					totalCount: entitlements.length,
				},
			},
			index: {
				entitlementDefinitionsBySKU: new Map(),
				productsBySKU: new Map(),
				specificationKeys: new Set(),
				usageDefinitionIds: new Set(),
			},
			settings: SETTINGS,
			usageKinds: [usageKind],
		},
		setupFindings,
		usageReports,
		waitingUsageReports,
		accountCurrencyInspection
	);
}

function getFindings(
	usageReports: InspectedUsageReport[],
	accountCurrencyInspection: AccountCurrencyInspection | null = NO_ACCOUNT_CURRENCY_PROBLEMS,
	waitingUsageReports = usageReports
) {
	return getAllFindings(usageReports, {
		accountCurrencyInspection,
		waitingUsageReports,
	}).map(({ids, message, severity}) => ({ids, message, severity}));
}

describe('[MOD-ADMIN-USAGEINSPECTOR-GETUSAGEREPORTFINDINGS] getUsageReportFindings', () => {
	it('finds nothing for a usage report that can go on an order', () => {
		expect(getFindings([USAGE_REPORT])).toEqual([]);
	});

	it('reports a usage report with no start date, no overage SKU, or no overage SKU quantity', () => {
		expect(
			getFindings([
				{...USAGE_REPORT, dateFrom: undefined, id: 901},
				{...USAGE_REPORT, id: 902, skuExternalReferenceCode: ''},
				{...USAGE_REPORT, id: 903, overageSkuQuantity: 0},
				{...USAGE_REPORT, id: 904, overageSkuQuantity: undefined},
			])
		).toEqual([
			{
				ids: [901],
				message: 'usage-reports-have-no-start-date',
				severity: 'danger',
			},
			{
				ids: [902],
				message: 'usage-reports-have-overage-but-no-overage-sku',
				severity: 'danger',
			},
			{
				ids: [903, 904],
				message: 'usage-reports-have-no-overage-sku-quantity',
				severity: 'danger',
			},
		]);
	});

	it('reports a usage report with no account or no product', () => {
		expect(
			getFindings([
				{...USAGE_REPORT, accountExternalReferenceCode: '', id: 901},
				{...USAGE_REPORT, id: 902, productExternalReferenceCode: ''},
			])
		).toEqual([
			{
				ids: [901, 902],
				message: 'usage-reports-have-no-account-or-no-product',
				severity: 'danger',
			},
		]);
	});

	it('reports two usage reports of one project, product, and month that have the same overage SKU', () => {
		const otherUsageReport = {...USAGE_REPORT, id: 901};

		expect(
			getFindings([USAGE_REPORT], NO_ACCOUNT_CURRENCY_PROBLEMS, [
				USAGE_REPORT,
				otherUsageReport,
			])
		).toEqual([
			{
				ids: [900],
				message:
					'usage-reports-of-one-project-product-and-month-have-the-same-overage-sku',
				severity: 'danger',
			},
		]);

		expect(
			getFindings([USAGE_REPORT], NO_ACCOUNT_CURRENCY_PROBLEMS, [
				USAGE_REPORT,
				{...otherUsageReport, dateFrom: '2026-10-01T00:00:00.000Z'},
			])
		).toEqual([]);
	});

	it('reports an account with no account channel currency, only for a usage report that can go on an order', () => {
		expect(
			getFindings(
				[USAGE_REPORT, {...USAGE_REPORT, dateFrom: undefined, id: 901}],
				{
					...NO_ACCOUNT_CURRENCY_PROBLEMS,
					accountExternalReferenceCodesWithoutCurrency: ['ACCNT-001'],
				}
			)
		).toEqual([
			{
				ids: [901],
				message: 'usage-reports-have-no-start-date',
				severity: 'danger',
			},
			{
				ids: [900],
				message:
					'usage-reports-are-for-an-account-with-no-account-channel-currency',
				severity: 'info',
			},
		]);
	});

	it('links each usage report, and gives the values to set when the setup has no cause', () => {
		const [finding] = getAllFindings([
			{
				...USAGE_REPORT,
				externalReferenceCode: 'C_USAGE_REPORT_1',
				overageSkuQuantity: 0,
			},
		]);

		expect(finding.causes).toBeUndefined();
		expect(finding.fix).toBe(
			'usage-reports-have-no-overage-sku-quantity-fix'
		);
		expect(finding.records).toEqual([
			{
				guidance:
					'Set SKU External Reference Code to SKU-OVERAGE and Overage SKU Quantity to 3. Set Overage Amount to 12.',
				guidanceKind: 'value',
				href: expect.stringContaining(
					'ObjectDefinitionsPortlet_C_USAGE_REPORT_externalReferenceCode=C_USAGE_REPORT_1'
				),
				id: 900,
				label: 'C_USAGE_REPORT_1',
			},
		]);
	});

	it.each([
		[
			'the pricing of the entitlement before the pricing of its entitlement definition',
			[
				{
					...ENTITLEMENT,
					overageRate: 7,
					overageSkuExternalReferenceCode: 'SKU-OWN',
				},
			],
			'Set SKU External Reference Code to SKU-OWN and Overage SKU Quantity to 3. Set Overage Amount to 21.',
		],
		[
			'an amount with no floating point error',
			[
				{
					...ENTITLEMENT,
					overageRate: 0.1,
					overageSkuExternalReferenceCode: 'SKU-OWN',
				},
			],
			'Set SKU External Reference Code to SKU-OWN and Overage SKU Quantity to 3. Set Overage Amount to 0.3.',
		],
		[
			'no rate when the entitlement has an overage SKU and no overage rate',
			[{...ENTITLEMENT, overageSkuExternalReferenceCode: 'SKU-OWN'}],
			'Set SKU External Reference Code to SKU-OWN and Overage SKU Quantity to 3.',
		],
		[
			'no values when two entitlements of the project have different pricing',
			[
				ENTITLEMENT,
				{
					...ENTITLEMENT,
					id: 801,
					overageRate: 7,
					overageSkuExternalReferenceCode: 'SKU-OWN',
				},
			],
			'Correct the setup, then reload this page for the values.',
		],
		[
			'no values when the project has no allotment entitlement',
			[
				{
					...ENTITLEMENT,
					r_projectToEntitlement_c_projectERC: 'PROJECT-2',
				},
			],
			'Correct the setup, then reload this page for the values.',
		],
	])('gives %s', (_, entitlements, guidance) => {
		const [finding] = getAllFindings(
			[{...USAGE_REPORT, overageSkuQuantity: 0}],
			{entitlements}
		);

		expect(finding.records[0].guidance).toBe(guidance);
	});

	it('names the setup findings that cause a usage report with no overage SKU or no overage SKU quantity', () => {
		const setupFindings = [
			{
				message: 'the-usage-definition-has-no-overage-bucket-size',
				messageValues: ['Overage Bucket Size'],
			},
			{message: 'allotment-entitlement-definitions-have-no-overage-sku'},
			{
				message:
					'allotment-entitlement-definitions-have-no-overage-rate',
			},
		] as UsageFinding[];

		const findings = getAllFindings(
			[
				{
					...USAGE_REPORT,
					overageSkuQuantity: 0,
					skuExternalReferenceCode: '',
				},
			],
			{setupFindings, usageKind: toUsageKind(0)}
		);

		expect(
			findings.map(({causes, fix, records}) => ({
				causes,
				fix,
				guidance: records.map(({guidance}) => guidance),
			}))
		).toEqual([
			{
				causes: [
					{
						key: 'the-usage-definition-has-no-overage-bucket-size',
						values: ['Overage Bucket Size'],
					},
					{
						key: 'allotment-entitlement-definitions-have-no-overage-sku',
						values: undefined,
					},
				],
				fix: 'usage-reports-have-overage-but-no-overage-sku-fix-after-the-setup',
				guidance: [
					'Correct the setup, then reload this page for the values.',
				],
			},
			{
				causes: [
					{
						key: 'the-usage-definition-has-no-overage-bucket-size',
						values: ['Overage Bucket Size'],
					},
				],
				fix: 'usage-reports-have-no-overage-sku-quantity-fix-after-the-setup',
				guidance: [
					'Correct the setup, then reload this page for the values.',
				],
			},
		]);
	});

	it('gives the start date from the end date, and the product from the allotment SKU', () => {
		const findings = getAllFindings([
			{
				...USAGE_REPORT,
				dateFrom: undefined,
				dateTo: '2026-09-30T00:00:00.000Z',
				id: 901,
			},
			{
				...USAGE_REPORT,
				accountExternalReferenceCode: '',
				id: 902,
				productExternalReferenceCode: '',
				r_projectToUsageReport_c_projectERC: 'PRJCT-1',
			},
			{...USAGE_REPORT, id: 903, productExternalReferenceCode: ''},
			{...USAGE_REPORT, dateFrom: undefined, id: 904},
			{
				...USAGE_REPORT,
				accountExternalReferenceCode: '',
				id: 905,
				r_projectToUsageReport_c_projectERC: undefined,
			},
		]);

		expect(
			findings.flatMap(({records}) =>
				records
					.filter(({guidance}) => guidance)
					.map(({guidance, guidanceKind, id}) => ({
						guidance,
						guidanceKind,
						id,
					}))
			)
		).toEqual([
			{
				guidance: 'Set Date From to 2026-09-01.',
				guidanceKind: 'value',
				id: 901,
			},
			{
				guidance:
					'Set Date From to the first day of the month of the usage.',
				guidanceKind: 'instruction',
				id: 904,
			},
			{
				guidance:
					'Set Account External Reference Code to the external reference code of the account of the project PRJCT-1. Set Product External Reference Code to PRODUCT-100.',
				guidanceKind: 'instruction',
				id: 902,
			},
			{
				guidance: 'Set Product External Reference Code to PRODUCT-100.',
				guidanceKind: 'value',
				id: 903,
			},
			{
				guidance:
					'Set Account External Reference Code to the external reference code of the account of the project.',
				guidanceKind: 'instruction',
				id: 905,
			},
		]);
	});

	it('takes the default currency and the channel from the settings', () => {
		const [finding] = getAllFindings([USAGE_REPORT], {
			accountCurrencyInspection: {
				...NO_ACCOUNT_CURRENCY_PROBLEMS,
				accountExternalReferenceCodesWithoutCurrency: ['ACCNT-001'],
			},
		});

		expect(finding).toMatchObject({
			effectValues: ['EUR'],
			fixValues: ['EUR', 'TEST_CHANNEL'],
			messageValues: ['TEST_CHANNEL'],
		});
		expect(finding.records[0].detail).toBe(
			'Account External Reference Code is ACCNT-001.'
		);
	});

	it('does not report the currency when the account channel currencies did not load', () => {
		expect(getFindings([USAGE_REPORT], null)).toEqual([]);
	});

	it('reports an account whose account channel currencies could not be read, only for a usage report that can go on an order', () => {
		expect(
			getFindings(
				[USAGE_REPORT, {...USAGE_REPORT, dateFrom: undefined, id: 901}],
				{
					...NO_ACCOUNT_CURRENCY_PROBLEMS,
					accountExternalReferenceCodesWithUncheckedCurrency: [
						'ACCNT-001',
					],
				}
			)
		).toEqual([
			{
				ids: [901],
				message: 'usage-reports-have-no-start-date',
				severity: 'danger',
			},
			{
				ids: [900],
				message:
					'usage-reports-are-for-an-account-whose-currency-could-not-be-checked',
				severity: 'warning',
			},
		]);
	});
});
