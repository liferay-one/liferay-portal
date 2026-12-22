/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getUsageProcessSteps from './getUsageProcessSteps';

import type {InspectedProduct} from '~/types/productInspection';
import type {
	UsageFinding,
	UsageKind,
	UsageReportSettings,
} from '~/types/usageInspection';

const SETTINGS: UsageReportSettings = {
	byteUnits: ['bytes'],
	commerceChannelExternalReferenceCode: 'TEST_CHANNEL',
	consumptionRoleAddOn: 'extra',
	consumptionRoleAllotment: 'base',
	consumptionRoleOptionKey: 'bucket-kind',
	consumptionRoleOverage: 'bill',
	defaultCurrencyCode: 'EUR',
	quarterlyOrderDayOfMonth: 7,
	reviewStatusReadyForReview: 'waitingForReview',
	usageSources: [
		{key: 'by-account', keyedByAccount: true},
		{key: 'by-project', keyedByAccount: false},
	],
};

const ENTITLEMENT_DEFINITION = {
	externalReferenceCode: 'C_ENT_DEF_1',
	id: 500,
	overageRate: 4,
	overageSkuExternalReferenceCode: 'SKU-OVERAGE',
	skuExternalReferenceCodes: ['SKU-BASE', 'SKU-NO-ROLE'],
};

const PRODUCT: Partial<InspectedProduct> = {
	externalReferenceCode: 'PRODUCT-100',
	id: 100,
	skus: [],
};

const USAGE_KIND: UsageKind = {
	allotmentEntitlementDefinitions: [ENTITLEMENT_DEFINITION],
	entitlementDefinitions: [ENTITLEMENT_DEFINITION],
	skuRows: [
		{
			consumptionRole: 'base',
			entitlementDefinition: ENTITLEMENT_DEFINITION,
			id: 1,
			skuExternalReferenceCode: 'SKU-BASE',
		},
		{
			entitlementDefinition: ENTITLEMENT_DEFINITION,
			id: 2,
			skuExternalReferenceCode: 'SKU-NO-ROLE',
		},
	],
	usageDefinition: {
		externalReferenceCode: 'database-monthly',
		id: 700,
		overageBucketSize: 0,
		unit: 'GiB',
		usageSource: 'by-account',
		usageSourceMetricKey: 'databaseStorage',
	},
};

function getSteps(
	usageKind = USAGE_KIND,
	findings: Partial<UsageFinding>[] = [],
	waitingUsageReportCount = 0
) {
	return getUsageProcessSteps(
		usageKind,
		{
			index: {
				entitlementDefinitionsBySKU: new Map(),
				productsBySKU: new Map([
					['SKU-OVERAGE', [PRODUCT as InspectedProduct]],
				]),
				specificationKeys: new Set(),
				usageDefinitionIds: new Set(),
			},
			settings: SETTINGS,
			usageKinds: [usageKind],
		},
		findings as UsageFinding[],
		waitingUsageReportCount
	);
}

function getFacts(usageKind = USAGE_KIND, waitingUsageReportCount = 0) {
	return Object.fromEntries(
		getSteps(usageKind, [], waitingUsageReportCount).flatMap(({facts}) =>
			facts.map(({label, required, values}) => [
				label,
				values.length ? values.join(', ') : required ? 'MISSING' : '',
			])
		)
	);
}

describe('[MOD-ADMIN-USAGEINSPECTOR-GETUSAGEPROCESSSTEPS] getUsageProcessSteps', () => {
	it('gives the six steps in the order of the process', () => {
		expect(getSteps().map(({key}) => key)).toEqual([
			'usageSource',
			'entitlementDefinitions',
			'skus',
			'usageReport',
			'overagePricing',
			'overageOrder',
		]);
	});

	it('shows the values of the setup, and marks a required value that is missing', () => {
		expect(getFacts(USAGE_KIND, 3)).toEqual({
			'Aggregation Type': '',
			'Channel': 'TEST_CHANNEL',
			'Default Currency': 'EUR',
			'Entitlement Definitions': 'C_ENT_DEF_1',
			'Overage Bucket Size': 'MISSING',
			'Overage Rate': '4',
			'Overage SKU External Reference Code': 'SKU-OVERAGE',
			'Period': '',
			'Product of the Overage SKU': 'PRODUCT-100',
			'SKUs With No Consumption Role': 'SKU-NO-ROLE',
			'SKUs With the Consumption Role base': 'SKU-BASE',
			'SKUs With the Consumption Role bill': '',
			'SKUs With the Consumption Role extra': '',
			'Unit': 'GiB',
			'Usage Reports With Overage and No Order': '3',
			'Usage Source': 'by-account',
			'Usage Source Metric Key': 'databaseStorage',
			'Usage Source Unit': '',
		});
	});

	it('takes the roles, the option key, and the review status of the descriptions from the settings', () => {
		const descriptions = getSteps().map(({description}) => description);

		expect(descriptions[2]).toBe(
			'The option bucket-kind of each SKU is base for the base quantity, extra for an extra bucket, or bill for overage.'
		);
		expect(descriptions[5]).toContain('review status waitingForReview');
	});

	it('says who gets a usage report from the usage source of the usage definition', () => {
		expect(getSteps()[3].description).toContain('each account and month');

		expect(
			getSteps({
				...USAGE_KIND,
				usageDefinition: {
					...USAGE_KIND.usageDefinition,
					usageSource: 'by-project',
				},
			})[3].description
		).toContain('each project and month');
	});

	it('gives each step its findings and the worst severity of them', () => {
		const steps = getSteps(USAGE_KIND, [
			{severity: 'info', step: 'skus'},
			{severity: 'warning', step: 'skus'},
			{severity: 'danger', step: 'overageOrder'},
		]);

		expect(
			steps.map(({findings, status}) => [findings.length, status])
		).toEqual([
			[0, 'success'],
			[0, 'success'],
			[2, 'warning'],
			[0, 'success'],
			[0, 'success'],
			[1, 'danger'],
		]);
	});

	it('marks each step after the usage source as not reached when the usage definition generates no reports', () => {
		const steps = getSteps(
			{
				...USAGE_KIND,
				usageDefinition: {
					...USAGE_KIND.usageDefinition,
					usageSource: '',
				},
			},
			[{severity: 'danger', step: 'usageSource'}]
		);

		expect(steps.map(({status}) => status)).toEqual([
			'danger',
			'notReached',
			'notReached',
			'notReached',
			'notReached',
			'notReached',
		]);
		expect(steps[0].facts[0]).toEqual({
			label: 'Usage Source',
			required: true,
			values: [],
		});
	});
});
