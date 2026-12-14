/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getAllotmentEntitlementRows from './getAllotmentEntitlementRows';
import getEntitlementPricingFindings from './getEntitlementPricingFindings';
import getOveragePricingFindings from './getOveragePricingFindings';
import {buildUsageKinds} from './usageInspectorUtils';

import type {CatalogIndex} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import type {
	InspectedEntitlementDefinition,
	InspectedProduct,
	InspectedSKU,
} from '~/types/productInspection';
import type {
	InspectedEntitlement,
	InspectedUsageDefinition,
	UsageReportSettings,
} from '~/types/usageInspection';

const USAGE_DEFINITION: InspectedUsageDefinition = {
	externalReferenceCode: 'events-monthly',
	id: 700,
	overageBucketSize: 10,
	unit: 'events',
	usageSource: 'ldp-event-summary',
	usageSourceMetricKey: 'eventsCount',
};

const ENTITLEMENT_DEFINITION: InspectedEntitlementDefinition = {
	externalReferenceCode: 'C_ENT_DEF_EVENTS',
	id: 500,
	overageRate: 2,
	overageSkuExternalReferenceCode: 'SKU-OVERAGE',
	r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId: 700,
	skuExternalReferenceCodes: ['SKU-ALLOTMENT'],
};

const SETTINGS = {
	consumptionRoleAddOn: 'add-on',
	consumptionRoleAllotment: 'allotment',
	consumptionRoleOptionKey: 'consumption-role',
	consumptionRoleOverage: 'overage',
} as UsageReportSettings;

function toSKU(
	externalReferenceCode: string,
	consumptionRole?: string
): InspectedSKU {
	return {
		externalReferenceCode,
		id: externalReferenceCode.length,
		skuOptions: consumptionRole
			? [{key: 'consumption-role', value: consumptionRole}]
			: [],
	};
}

const PRODUCT = {
	externalReferenceCode: 'PRODUCT-1',
	id: 100,
	skus: [
		toSKU('SKU-ADD-ON', 'add-on'),
		toSKU('SKU-ALLOTMENT', 'allotment'),
		toSKU('SKU-NO-ROLE'),
		toSKU('SKU-OVERAGE', 'overage'),
	],
} as InspectedProduct;

const INDEX: CatalogIndex = {
	entitlementDefinitionsBySKU: new Map(),
	productsBySKU: new Map(
		PRODUCT.skus.map(({externalReferenceCode}) => [
			externalReferenceCode ?? '',
			[PRODUCT],
		])
	),
	specificationKeys: new Set(),
	usageDefinitionIds: new Set(),
};

let entitlementId = 0;

function toEntitlement(
	entitlement: Partial<InspectedEntitlement> = {}
): InspectedEntitlement {
	entitlementId++;

	return {
		externalReferenceCode: `ENTITLEMENT-${entitlementId}`,
		id: entitlementId,
		r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId: 500,
		r_projectToEntitlement_c_projectERC: 'PRJCT-001',
		skuExternalReferenceCode: 'SKU-ALLOTMENT',
		...entitlement,
	};
}

function inspect(
	entitlements: InspectedEntitlement[],
	{
		entitlementDefinitions = [ENTITLEMENT_DEFINITION],
		index = INDEX,
	}: {
		entitlementDefinitions?: InspectedEntitlementDefinition[];
		index?: CatalogIndex;
	} = {}
) {
	const usageKinds = buildUsageKinds(
		[USAGE_DEFINITION],
		entitlementDefinitions,
		index,
		SETTINGS
	);

	const context = {
		entitlementsByUsageDefinitionId: {
			700: {items: entitlements, totalCount: entitlements.length},
		},
		index,
		settings: SETTINGS,
		usageKinds,
	};

	return {
		findings: getEntitlementPricingFindings(usageKinds[0], context),
		overagePricingFindings: getOveragePricingFindings(
			usageKinds[0],
			context
		),
		rows: getAllotmentEntitlementRows(usageKinds[0], context),
	};
}

const OWN_PRICING = {
	overageRate: 2,
	overageSkuExternalReferenceCode: 'SKU-OVERAGE',
};

describe('[MOD-ADMIN-USAGEINSPECTOR-GETALLOTMENTENTITLEMENTROWS] getAllotmentEntitlementRows', () => {
	it('keeps the entitlements with the allotment role or with no SKU, and a project', () => {
		const {rows} = inspect([
			toEntitlement({externalReferenceCode: 'ALLOTMENT'}),
			toEntitlement({
				externalReferenceCode: 'NO-SKU',
				skuExternalReferenceCode: '',
			}),
			toEntitlement({skuExternalReferenceCode: 'SKU-ADD-ON'}),
			toEntitlement({skuExternalReferenceCode: 'SKU-NO-ROLE'}),
			toEntitlement({skuExternalReferenceCode: 'SKU-UNKNOWN'}),
			toEntitlement({r_projectToEntitlement_c_projectERC: ''}),
		]);

		expect(
			rows.map(({entitlement}) => entitlement.externalReferenceCode)
		).toEqual(['ALLOTMENT', 'NO-SKU']);
	});

	it('uses the pricing of the entitlement first, then of the entitlement definition', () => {
		const {rows} = inspect([
			toEntitlement({
				overageRate: 5,
				overageSkuExternalReferenceCode: 'SKU-OTHER',
			}),
			toEntitlement(),
			toEntitlement({
				r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId: 999,
			}),
		]);

		expect(
			rows.map(({effectivePricing, pricingSource}) => [
				pricingSource,
				effectivePricing,
			])
		).toEqual([
			[
				'entitlement',
				{overageRate: 5, overageSkuExternalReferenceCode: 'SKU-OTHER'},
			],
			['entitlementDefinition', OWN_PRICING],
			['none', undefined],
		]);
	});

	it('reads a rate of 0 as no rate, and a rate with no SKU as no pricing', () => {
		const {rows} = inspect([
			toEntitlement({
				overageRate: 0,
				overageSkuExternalReferenceCode: 'SKU-OVERAGE',
			}),
			toEntitlement({overageRate: 5}),
		]);

		expect(rows[0].ownPricing).toEqual({
			overageRate: undefined,
			overageSkuExternalReferenceCode: 'SKU-OVERAGE',
		});
		expect(rows[1].ownPricing).toBeUndefined();
	});

	it('gives no rows when the products did not load or no entitlements loaded', () => {
		expect(
			inspect([toEntitlement()], {
				index: {...INDEX, productsBySKU: null},
			}).rows
		).toEqual([]);
		expect(inspect([]).rows).toEqual([]);
	});
});

describe('[MOD-ADMIN-USAGEINSPECTOR-GETENTITLEMENTPRICINGFINDINGS] getEntitlementPricingFindings', () => {
	it('has no findings when each entitlement has the pricing of its entitlement definition', () => {
		expect(inspect([toEntitlement(OWN_PRICING)]).findings).toEqual([]);
	});

	it('reports as info the entitlements that use the pricing of their entitlement definition, with the value to set', () => {
		const {findings} = inspect([
			toEntitlement({externalReferenceCode: 'A'}),
			toEntitlement({
				externalReferenceCode: 'B',
				r_projectToEntitlement_c_projectERC: 'PRJCT-002',
			}),
			toEntitlement(OWN_PRICING),
		]);

		expect(findings).toHaveLength(1);
		expect(findings[0]).toMatchObject({
			collection: 'entitlements',
			message:
				'allotment-entitlements-have-no-overage-pricing-of-their-own',
			messageValues: ['2'],
			severity: 'info',
			step: 'overagePricing',
		});
		expect(findings[0].records.map(({label}) => label)).toEqual(['A', 'B']);
		expect(findings[0].records[0]).toMatchObject({
			detail: 'Project is PRJCT-001.',
			guidance:
				'Set Overage SKU External Reference Code to SKU-OVERAGE and Overage Rate to 2.',
			guidanceKind: 'value',
		});
		expect(findings[0].records[0].href).toContain('C_ENTITLEMENT');
	});

	it('reports as info an entitlement whose SKU or rate differs from its entitlement definition, with both values', () => {
		const {findings} = inspect([
			toEntitlement({
				externalReferenceCode: 'RATE',
				overageRate: 3,
				overageSkuExternalReferenceCode: 'SKU-OVERAGE',
			}),
			toEntitlement({
				externalReferenceCode: 'SKU',
				overageRate: 2,
				overageSkuExternalReferenceCode: 'SKU-OTHER',
				r_projectToEntitlement_c_projectERC: 'PRJCT-002',
			}),
		]);

		expect(findings).toHaveLength(1);
		expect(findings[0]).toMatchObject({
			message:
				'allotment-entitlements-have-overage-pricing-that-is-different-from-their-entitlement-definition',
			severity: 'info',
		});
		expect(findings[0].records.map(({label}) => label)).toEqual([
			'RATE',
			'SKU',
		]);
		expect(findings[0].records[0].detail).toBe(
			'Project is PRJCT-001. On the entitlement: Overage SKU External Reference Code is SKU-OVERAGE and Overage Rate is 3. On the entitlement definition: Overage SKU External Reference Code is SKU-OVERAGE and Overage Rate is 2.'
		);
	});

	it('adds the entitlements with no pricing to the finding of their entitlement definition', () => {
		const {findings, overagePricingFindings} = inspect(
			[
				toEntitlement(),
				toEntitlement({
					r_projectToEntitlement_c_projectERC: 'PRJCT-002',
				}),
				toEntitlement(OWN_PRICING),
			],
			{
				entitlementDefinitions: [
					{
						...ENTITLEMENT_DEFINITION,
						overageRate: undefined,
						overageSkuExternalReferenceCode: '',
					},
				],
			}
		);

		expect(findings).toEqual([]);

		const finding = overagePricingFindings.find(
			({message}) =>
				message ===
				'allotment-entitlement-definitions-have-no-overage-sku'
		);

		expect(finding?.records[0].detail).toBe(
			'2 allotment entitlements use the overage pricing of this entitlement definition. Projects: PRJCT-001, PRJCT-002.'
		);
	});

	it('reports as danger an entitlement with no pricing that the entitlement definition finding does not cover', () => {
		const {findings} = inspect(
			[
				toEntitlement({
					externalReferenceCode: 'NO-DEFINITION',
					r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId: 999,
				}),
				toEntitlement({
					externalReferenceCode: 'NO-SKU',
					r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId: 501,
					r_projectToEntitlement_c_projectERC: 'PRJCT-002',
					skuExternalReferenceCode: '',
				}),
			],
			{
				entitlementDefinitions: [
					ENTITLEMENT_DEFINITION,
					{
						externalReferenceCode: 'C_ENT_DEF_NO_ALLOTMENT_SKU',
						id: 501,
						r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId: 700,
						skuExternalReferenceCodes: [],
					},
				],
			}
		);

		expect(findings).toHaveLength(1);
		expect(findings[0]).toMatchObject({
			message:
				'allotment-entitlements-and-their-entitlement-definition-have-no-overage-pricing',
			severity: 'danger',
		});
		expect(
			findings[0].records.map(({guidance, label}) => [label, guidance])
		).toEqual([
			[
				'NO-DEFINITION',
				'This entitlement has no entitlement definition, so set Overage SKU External Reference Code on this entitlement.',
			],
			[
				'NO-SKU',
				'Set Overage SKU External Reference Code on the entitlement definition C_ENT_DEF_NO_ALLOTMENT_SKU, or on this entitlement.',
			],
		]);
	});

	it('reports as warning the entitlements of one project whose pricing in use differs', () => {
		const {findings} = inspect([
			toEntitlement({externalReferenceCode: 'DEFINITION-PRICING'}),
			toEntitlement({
				externalReferenceCode: 'OWN-PRICING',
				overageRate: 3,
				overageSkuExternalReferenceCode: 'SKU-OVERAGE',
			}),
			toEntitlement({
				...OWN_PRICING,
				externalReferenceCode: 'OTHER-PROJECT',
				r_projectToEntitlement_c_projectERC: 'PRJCT-002',
			}),
		]);

		const finding = findings.find(
			({message}) =>
				message ===
				'allotment-entitlements-of-one-project-have-different-overage-pricing'
		);

		expect(finding?.severity).toBe('warning');
		expect(finding?.records.map(({label}) => label)).toEqual([
			'DEFINITION-PRICING',
			'OWN-PRICING',
		]);
		expect(finding?.records[1].detail).toBe(
			'Project is PRJCT-001. Overage SKU External Reference Code is SKU-OVERAGE and Overage Rate is 3.'
		);
	});

	it('has no conflict when the entitlements of one project have the same pricing in use', () => {
		const {findings} = inspect([
			toEntitlement(),
			toEntitlement(OWN_PRICING),
		]);

		expect(findings.map(({message}) => message)).toEqual([
			'allotment-entitlements-have-no-overage-pricing-of-their-own',
		]);
	});
});
