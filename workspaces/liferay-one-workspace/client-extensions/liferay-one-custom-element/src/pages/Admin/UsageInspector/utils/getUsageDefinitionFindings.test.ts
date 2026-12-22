/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';
import en_US from '~/i18n/en_US';

import getUsageDefinitionFindings from './getUsageDefinitionFindings';
import {buildUsageKinds} from './usageInspectorUtils';

import type {CatalogIndex} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import type {
	InspectedEntitlementDefinition,
	InspectedProduct,
	InspectedSKU,
} from '~/types/productInspection';
import type {
	InspectedUsageDefinition,
	UsageReportSettings,
} from '~/types/usageInspection';

const USAGE_DEFINITION: InspectedUsageDefinition = {
	externalReferenceCode: 'database-monthly',
	id: 700,
	overageBucketSize: 1,
	unit: 'GiB',
	usageSource: 'composable-account-usage',
	usageSourceMetricKey: 'databaseStorage',
	usageSourceUnit: 'bytes',
};

const ALLOTMENT_ENTITLEMENT_DEFINITION: InspectedEntitlementDefinition = {
	id: 500,
	overageRate: 2,
	overageSkuExternalReferenceCode: 'SKU-OVERAGE',
	r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId: 700,
	skuExternalReferenceCodes: ['SKU-ALLOTMENT'],
	unit: 'GiB',
};

function toSKU(
	externalReferenceCode: string,
	consumptionRole?: string,
	published = true
): InspectedSKU {
	return {
		externalReferenceCode,
		id: externalReferenceCode.length,
		published,
		skuOptions: consumptionRole
			? [{key: 'consumption-role', value: consumptionRole}]
			: [],
	};
}

function toProduct(id: number, skus: InspectedSKU[]) {
	const product: Partial<InspectedProduct> = {
		externalReferenceCode: `PRODUCT-${id}`,
		id,
		incompleteCollections: [],
		skus,
	};

	return product as InspectedProduct;
}

const PRODUCT = toProduct(100, [
	toSKU('SKU-ADD-ON', 'add-on'),
	toSKU('SKU-ALLOTMENT', 'allotment'),
	toSKU('SKU-OVERAGE', 'overage'),
]);

function buildIndex(products = [PRODUCT]): CatalogIndex {
	const productsBySKU = new Map<string, InspectedProduct[]>();

	for (const product of products) {
		for (const {externalReferenceCode} of product.skus) {
			productsBySKU.set(externalReferenceCode ?? '', [
				...(productsBySKU.get(externalReferenceCode ?? '') ?? []),
				product,
			]);
		}
	}

	return {
		entitlementDefinitionsBySKU: new Map(),
		productsBySKU,
		specificationKeys: new Set(),
		usageDefinitionIds: new Set(),
	};
}

const SETTINGS: UsageReportSettings = {
	byteUnits: ['bytes', 'GB', 'GiB', 'TB', 'TiB'],
	commerceChannelExternalReferenceCode: 'TEST_CHANNEL',
	consumptionRoleAddOn: 'add-on',
	consumptionRoleAllotment: 'allotment',
	consumptionRoleOptionKey: 'consumption-role',
	consumptionRoleOverage: 'overage',
	defaultCurrencyCode: 'USD',
	quarterlyOrderDayOfMonth: 7,
	reviewStatusReadyForReview: 'readyForReview',
	usageSources: [
		{key: 'composable-account-usage', keyedByAccount: false},
		{key: 'ldp-event-summary', keyedByAccount: false},
	],
};

function buildKinds(
	usageDefinitions: InspectedUsageDefinition[] = [USAGE_DEFINITION],
	entitlementDefinitions: InspectedEntitlementDefinition[] = [
		ALLOTMENT_ENTITLEMENT_DEFINITION,
	],
	index = buildIndex()
) {
	return buildUsageKinds(
		usageDefinitions,
		entitlementDefinitions,
		index,
		SETTINGS
	);
}

function getFindings({
	entitlementDefinitions = [ALLOTMENT_ENTITLEMENT_DEFINITION],
	index = buildIndex(),
	settings = SETTINGS,
	usageDefinition = {},
}: {
	entitlementDefinitions?: InspectedEntitlementDefinition[];
	index?: ReturnType<typeof buildIndex>;
	settings?: UsageReportSettings;
	usageDefinition?: Partial<InspectedUsageDefinition>;
} = {}) {
	const usageKinds = buildKinds(
		[{...USAGE_DEFINITION, ...usageDefinition}],
		entitlementDefinitions,
		index
	);

	return getUsageDefinitionFindings(usageKinds[0], {
		index,
		settings,
		usageKinds,
	}).map(({ids, message, severity}) => ({ids, message, severity}));
}

describe('[MOD-ADMIN-USAGEINSPECTOR-GETUSAGEDEFINITIONFINDINGS] getUsageDefinitionFindings', () => {
	it('finds nothing for a complete setup', () => {
		expect(getFindings()).toEqual([]);
	});

	it('gives each finding a fix and an effect that have text', () => {
		const usageKinds = buildKinds([
			{...USAGE_DEFINITION, overageBucketSize: 0},
		]);

		const [finding] = getUsageDefinitionFindings(usageKinds[0], {
			index: buildIndex(),
			settings: SETTINGS,
			usageKinds,
		});

		expect(finding).toMatchObject({
			effect: 'the-usage-definition-has-no-overage-bucket-size-effect',
			fix: 'the-usage-definition-has-no-overage-bucket-size-fix',
		});
		expect(en_US[finding.effect]).toBeTruthy();
		expect(en_US[finding.fix]).toBeTruthy();
	});

	it('links each record to its edit page, and gives the value to set when the setup has one', () => {
		const index = buildIndex([
			toProduct(100, [...PRODUCT.skus, toSKU('SKU-NO-ROLE')]),
		]);

		const usageKinds = buildKinds(
			[{...USAGE_DEFINITION, overageBucketSize: 0}],
			[
				{
					...ALLOTMENT_ENTITLEMENT_DEFINITION,
					externalReferenceCode: 'C_ENT_DEF_1',
				},
				{
					...ALLOTMENT_ENTITLEMENT_DEFINITION,
					externalReferenceCode: 'C_ENT_DEF_2',
					id: 501,
					overageSkuExternalReferenceCode: '',
					skuExternalReferenceCodes: [
						'SKU-ALLOTMENT',
						'SKU-GONE',
						'SKU-NO-ROLE',
					],
				},
			],
			index
		);

		const recordsByMessage = new Map(
			getUsageDefinitionFindings(usageKinds[0], {
				index,
				settings: SETTINGS,
				usageKinds,
			}).map(({message, records}) => [message, records])
		);

		expect(
			recordsByMessage.get(
				'the-usage-definition-has-no-overage-bucket-size'
			)
		).toEqual([
			{
				guidance:
					'Set Overage Bucket Size to the quantity that one bucket holds, in GiB.',
				guidanceKind: 'instruction',
				href: expect.stringContaining(
					'ObjectDefinitionsPortlet_C_USAGE_DEFINITION_externalReferenceCode=database-monthly'
				),
				id: 700,
				label: 'database-monthly',
			},
		]);

		expect(
			recordsByMessage.get(
				'allotment-entitlement-definitions-have-no-overage-sku'
			)
		).toEqual([
			{
				guidance:
					'Set Overage SKU External Reference Code to SKU-OVERAGE.',
				guidanceKind: 'value',
				href: expect.stringContaining(
					'ObjectDefinitionsPortlet_C_ENTITLEMENT_DEFINITION_externalReferenceCode=C_ENT_DEF_2'
				),
				id: 501,
				label: 'C_ENT_DEF_2',
			},
		]);

		expect(recordsByMessage.get('skus-have-no-consumption-role')).toEqual([
			{
				guidance:
					'No product has this SKU. Correct SKU External Reference Code of the Entitlement Definition SKU entry, or delete the entry.',
				guidanceKind: 'instruction',
				href: undefined,
				id: 'SKU-GONE',
				label: 'SKU-GONE',
			},
			{
				detail: undefined,
				guidance:
					'Set the option consumption-role to allotment for the base quantity, add-on for an extra bucket, or overage for overage.',
				guidanceKind: 'instruction',
				href: expect.stringContaining('cpDefinitionId=100'),
				id: 'SKU-NO-ROLE',
				label: 'SKU-NO-ROLE',
			},
		]);
	});

	it('takes the consumption roles, the option key, and the byte units from the settings', () => {
		const settings: UsageReportSettings = {
			...SETTINGS,
			byteUnits: ['KB'],
			consumptionRoleAddOn: 'extra',
			consumptionRoleAllotment: 'base',
			consumptionRoleOptionKey: 'bucket-kind',
			consumptionRoleOverage: 'bill',
		};

		const index = buildIndex([
			toProduct(100, [
				{
					externalReferenceCode: 'SKU-ALLOTMENT',
					id: 1,
					published: true,
					skuOptions: [{key: 'x-bucket-kind', value: 'base'}],
				},
				{
					externalReferenceCode: 'SKU-OVERAGE',
					id: 2,
					published: true,
					skuOptions: [{key: 'x-bucket-kind', value: 'bill'}],
				},
			]),
		]);

		const usageDefinition = {
			...USAGE_DEFINITION,
			unit: 'events',
			usageSourceUnit: 'kb',
		};

		const usageKinds = buildUsageKinds(
			[usageDefinition],
			[{...ALLOTMENT_ENTITLEMENT_DEFINITION, unit: 'events'}],
			index,
			settings
		);

		expect(usageKinds[0].allotmentEntitlementDefinitions).toHaveLength(1);

		const findings = getUsageDefinitionFindings(usageKinds[0], {
			index,
			settings,
			usageKinds,
		});

		expect(findings.map(({message}) => message)).toEqual([
			'the-usage-source-unit-does-not-convert-to-the-unit',
		]);
		expect(findings[0]).toMatchObject({
			fixValues: ['Usage Source Unit', 'Unit', 'KB'],
			step: 'usageSource',
		});
		expect(findings[0].records[0]).toMatchObject({
			detail: 'Usage Source Unit is kb and Unit is events.',
			guidance:
				'Set Usage Source Unit to the unit that the usage source reports, which must not be one of KB.',
			guidanceKind: 'instruction',
		});
	});
});

describe('[MOD-ADMIN-USAGEINSPECTOR-GETUSAGESOURCEFINDINGS] getUsageSourceFindings', () => {
	it('reports only the missing usage source for a usage definition that generates no reports', () => {
		expect(
			getFindings({
				entitlementDefinitions: [],
				usageDefinition: {
					overageBucketSize: 0,
					usageSource: '',
					usageSourceMetricKey: '',
				},
			})
		).toEqual([
			{
				ids: [700],
				message: 'the-usage-definition-has-no-usage-source',
				severity: 'info',
			},
		]);
	});

	it('reports a usage source with no metric key, and a metric key with no usage source', () => {
		const finding = {
			ids: [700],
			message:
				'the-usage-definition-has-only-one-of-the-usage-source-and-the-metric-key',
			severity: 'danger',
		};

		expect(getFindings({usageDefinition: {usageSource: ''}})).toEqual([
			finding,
		]);
		expect(
			getFindings({usageDefinition: {usageSourceMetricKey: ''}})
		).toEqual([finding]);
	});

	it('reports a usage source that the sidecar does not have', () => {
		expect(
			getFindings({usageDefinition: {usageSource: 'unknown-source'}})
		).toEqual([
			{
				ids: [700],
				message:
					'the-usage-source-matches-no-usage-source-of-the-sidecar',
				severity: 'danger',
			},
		]);
	});

	it('names the usage sources of the sidecar on the record of an unknown usage source', () => {
		const settings = {
			...SETTINGS,
			usageSources: [
				{key: 'source-a', keyedByAccount: false},
				{key: 'source-b', keyedByAccount: true},
			],
		};

		const usageKinds = buildKinds([
			{...USAGE_DEFINITION, usageSource: 'unknown-source'},
		]);

		const [finding] = getUsageDefinitionFindings(usageKinds[0], {
			index: buildIndex(),
			settings,
			usageKinds,
		});

		expect(finding).toMatchObject({
			message: 'the-usage-source-matches-no-usage-source-of-the-sidecar',
			messageValues: ['unknown-source'],
		});
		expect(finding.records[0]).toMatchObject({
			guidance:
				'Set Usage Source to one of these values: source-a, source-b.',
			guidanceKind: 'instruction',
		});
		expect(
			getFindings({
				settings,
				usageDefinition: {usageSource: 'source-b'},
			})
		).toEqual([]);
	});

	it('shows the metric keys of the other usage definitions when the metric key is missing', () => {
		const usageKinds = buildKinds([
			{...USAGE_DEFINITION, usageSourceMetricKey: ''},
			{
				...USAGE_DEFINITION,
				externalReferenceCode: 'other',
				id: 701,
				usageSourceMetricKey: 'fileStorage',
			},
		]);

		const [finding] = getUsageDefinitionFindings(usageKinds[0], {
			index: buildIndex(),
			settings: SETTINGS,
			usageKinds,
		});

		expect(finding.records[0]).toMatchObject({
			guidance:
				'Set Usage Source Metric Key to the name of the field that the usage source reads. Other usage definitions use these values: fileStorage.',
			guidanceKind: 'instruction',
		});
	});

	it('reports units that do not convert, and accepts two byte units or two other units', () => {
		expect(
			getFindings({usageDefinition: {usageSourceUnit: 'events'}})
		).toEqual([
			{
				ids: [700],
				message: 'the-usage-source-unit-does-not-convert-to-the-unit',
				severity: 'danger',
			},
		]);

		expect(
			getFindings({
				entitlementDefinitions: [
					{...ALLOTMENT_ENTITLEMENT_DEFINITION, unit: 'TiB'},
				],
				usageDefinition: {usageSourceUnit: ''},
			})
		).toEqual([]);

		expect(
			getFindings({
				entitlementDefinitions: [
					{...ALLOTMENT_ENTITLEMENT_DEFINITION, unit: ''},
				],
			})
		).toEqual([
			{
				ids: [500],
				message:
					'entitlement-definition-units-do-not-convert-to-the-unit',
				severity: 'danger',
			},
		]);

		expect(
			getFindings({
				entitlementDefinitions: [
					{...ALLOTMENT_ENTITLEMENT_DEFINITION, unit: 'count'},
				],
				usageDefinition: {unit: 'events', usageSourceUnit: 'events'},
			})
		).toEqual([]);
	});
});

describe('[MOD-ADMIN-USAGEINSPECTOR-GETALLOTMENTFINDINGS] getAllotmentFindings', () => {
	it('reports a usage definition that no entitlement definition uses', () => {
		expect(getFindings({entitlementDefinitions: []})).toEqual([
			{
				ids: [700],
				message: 'no-entitlement-definition-uses-the-usage-definition',
				severity: 'danger',
			},
		]);
	});

	it('reports entitlement definitions with no allotment SKU', () => {
		expect(
			getFindings({
				entitlementDefinitions: [
					{
						...ALLOTMENT_ENTITLEMENT_DEFINITION,
						skuExternalReferenceCodes: ['SKU-OVERAGE'],
					},
				],
			})
		).toEqual([
			{
				ids: [500],
				message: 'no-sku-has-the-allotment-consumption-role',
				severity: 'danger',
			},
		]);
	});

	it('reports SKUs with no consumption role, SKUs that match no product SKU, and an unknown role', () => {
		const index = buildIndex([
			toProduct(100, [
				...PRODUCT.skus,
				toSKU('SKU-NO-ROLE'),
				toSKU('SKU-TYPO', 'allotmnt'),
			]),
		]);

		expect(
			getFindings({
				entitlementDefinitions: [
					{
						...ALLOTMENT_ENTITLEMENT_DEFINITION,
						skuExternalReferenceCodes: [
							'SKU-ALLOTMENT',
							'SKU-GONE',
							'SKU-NO-ROLE',
							'SKU-TYPO',
						],
					},
				],
				index,
			})
		).toEqual([
			{
				ids: ['SKU-GONE', 'SKU-NO-ROLE'],
				message: 'skus-have-no-consumption-role',
				severity: 'danger',
			},
			{
				ids: ['SKU-TYPO'],
				message: 'skus-have-an-unknown-consumption-role',
				severity: 'warning',
			},
		]);
	});

	it('does not run the SKU checks when the product SKUs did not load completely', () => {
		expect(
			getFindings({
				entitlementDefinitions: [
					{
						...ALLOTMENT_ENTITLEMENT_DEFINITION,
						overageSkuExternalReferenceCode: 'SKU-GONE',
					},
				],
				index: {...buildIndex(), productsBySKU: null},
			})
		).toEqual([]);
	});

	it('reports a missing overage bucket size, and add on SKUs that need it', () => {
		const addOnEntitlementDefinition = {
			id: 501,
			r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId: 700,
			skuExternalReferenceCodes: ['SKU-ADD-ON'],
			unit: 'count',
		};

		expect(
			getFindings({
				entitlementDefinitions: [
					ALLOTMENT_ENTITLEMENT_DEFINITION,
					addOnEntitlementDefinition,
				],
			})
		).toEqual([]);

		expect(
			getFindings({
				entitlementDefinitions: [
					ALLOTMENT_ENTITLEMENT_DEFINITION,
					addOnEntitlementDefinition,
				],
				usageDefinition: {overageBucketSize: 0},
			})
		).toEqual([
			{
				ids: [700],
				message:
					'add-on-skus-exist-but-the-usage-definition-has-no-overage-bucket-size',
				severity: 'danger',
			},
			{
				ids: [700],
				message: 'the-usage-definition-has-no-overage-bucket-size',
				severity: 'danger',
			},
		]);
	});

	it('names the SKU to make the allotment SKU when one SKU has no consumption role', () => {
		const getGuidance = (skus: InspectedSKU[]) => {
			const index = buildIndex([toProduct(100, skus)]);

			const usageKinds = buildKinds(
				[USAGE_DEFINITION],
				[
					{
						...ALLOTMENT_ENTITLEMENT_DEFINITION,
						skuExternalReferenceCodes: skus.map(
							({externalReferenceCode}) =>
								externalReferenceCode ?? ''
						),
					},
				],
				index
			);

			const {guidance, guidanceKind} = getUsageDefinitionFindings(
				usageKinds[0],
				{index, settings: SETTINGS, usageKinds}
			).find(
				({message}) =>
					message === 'no-sku-has-the-allotment-consumption-role'
			)!.records[0];

			return {guidance, guidanceKind};
		};

		expect(getGuidance([toSKU('SKU-A'), toSKU('SKU-B', 'add-on')])).toEqual(
			{
				guidance:
					'Set the option consumption-role of the SKU SKU-A to allotment.',
				guidanceKind: 'value',
			}
		);
		expect(getGuidance([toSKU('SKU-A'), toSKU('SKU-B')])).toEqual({
			guidance:
				'Set the option consumption-role of the SKU that grants the base quantity to allotment.',
			guidanceKind: 'instruction',
		});
	});
});

describe('[MOD-ADMIN-USAGEINSPECTOR-GETOVERAGEPRICINGFINDINGS] getOveragePricingFindings', () => {
	it('reports allotment entitlement definitions with no overage SKU, and ignores the other roles', () => {
		expect(
			getFindings({
				entitlementDefinitions: [
					{
						...ALLOTMENT_ENTITLEMENT_DEFINITION,
						overageRate: 0,
						overageSkuExternalReferenceCode: '',
					},
					{
						id: 502,
						r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId: 700,
						skuExternalReferenceCodes: ['SKU-OVERAGE'],
						unit: 'count',
					},
				],
			})
		).toEqual([
			{
				ids: [500],
				message:
					'allotment-entitlement-definitions-have-no-overage-sku',
				severity: 'danger',
			},
		]);
	});

	it('reports different overage pricing, and reads a rate of 0 as no rate', () => {
		const secondEntitlementDefinition = {
			...ALLOTMENT_ENTITLEMENT_DEFINITION,
			id: 503,
		};

		expect(
			getFindings({
				entitlementDefinitions: [
					ALLOTMENT_ENTITLEMENT_DEFINITION,
					secondEntitlementDefinition,
				],
			})
		).toEqual([]);

		expect(
			getFindings({
				entitlementDefinitions: [
					ALLOTMENT_ENTITLEMENT_DEFINITION,
					{...secondEntitlementDefinition, overageRate: 3},
				],
			})
		).toEqual([
			{
				ids: [500, 503],
				message:
					'allotment-entitlement-definitions-have-different-overage-pricing',
				severity: 'warning',
			},
		]);

		expect(
			getFindings({
				entitlementDefinitions: [
					{...ALLOTMENT_ENTITLEMENT_DEFINITION, overageRate: 0},
					{...secondEntitlementDefinition, overageRate: undefined},
				],
			})
		).toEqual([
			{
				ids: [500, 503],
				message:
					'allotment-entitlement-definitions-have-no-overage-rate',
				severity: 'info',
			},
		]);
	});
});

describe('[MOD-ADMIN-USAGEINSPECTOR-GETOVERAGESKUFINDINGS] getOverageSKUFindings', () => {
	it('reports an overage SKU that matches no product SKU', () => {
		expect(
			getFindings({
				entitlementDefinitions: [
					{
						...ALLOTMENT_ENTITLEMENT_DEFINITION,
						overageSkuExternalReferenceCode: 'SKU-GONE',
					},
				],
			})
		).toEqual([
			{
				ids: ['SKU-GONE'],
				message: 'overage-skus-match-no-product-sku',
				severity: 'danger',
			},
		]);
	});

	it('does not report an overage SKU that is not published', () => {
		expect(
			getFindings({
				index: buildIndex([
					toProduct(100, [
						toSKU('SKU-ALLOTMENT', 'allotment'),
						toSKU('SKU-OVERAGE', 'overage', false),
					]),
				]),
			})
		).toEqual([]);
	});

	it('reports an overage SKU that another usage definition uses, for the same product or for a different one', () => {
		const otherUsageDefinition = {
			...USAGE_DEFINITION,
			externalReferenceCode: 'logs-monthly',
			id: 701,
		};

		const otherEntitlementDefinition = {
			...ALLOTMENT_ENTITLEMENT_DEFINITION,
			id: 510,
			r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId: 701,
			skuExternalReferenceCodes: ['SKU-ALLOTMENT-2'],
		};

		const getSharedFindings = (products: (typeof PRODUCT)[]) => {
			const index = buildIndex(products);

			const usageKinds = buildKinds(
				[USAGE_DEFINITION, otherUsageDefinition],
				[ALLOTMENT_ENTITLEMENT_DEFINITION, otherEntitlementDefinition],
				index
			);

			return getUsageDefinitionFindings(usageKinds[0], {
				index,
				settings: SETTINGS,
				usageKinds,
			}).map(({ids, message}) => ({ids, message}));
		};

		const sharedFindings = [
			{
				ids: ['SKU-OVERAGE'],
				message: 'another-usage-definition-uses-the-same-overage-sku',
			},
		];

		expect(
			getSharedFindings([
				toProduct(100, [
					...PRODUCT.skus,
					toSKU('SKU-ALLOTMENT-2', 'allotment'),
				]),
			])
		).toEqual(sharedFindings);

		expect(
			getSharedFindings([
				PRODUCT,
				toProduct(101, [toSKU('SKU-ALLOTMENT-2', 'allotment')]),
			])
		).toEqual(sharedFindings);
	});
});

describe('[MOD-ADMIN-USAGEINSPECTOR-GETOVERAGESKUGUIDANCE] getOverageSKUGuidance', () => {
	it('gives the overage SKU when the product has one, a list when it has two, and instructions when it has none', () => {
		const getGuidance = (skus: InspectedSKU[]) => {
			const index = buildIndex([
				toProduct(100, [toSKU('SKU-ALLOTMENT', 'allotment'), ...skus]),
			]);

			const usageKinds = buildKinds(
				[USAGE_DEFINITION],
				[
					{
						...ALLOTMENT_ENTITLEMENT_DEFINITION,
						overageSkuExternalReferenceCode: '',
					},
				],
				index
			);

			const {guidance, guidanceKind} = getUsageDefinitionFindings(
				usageKinds[0],
				{index, settings: SETTINGS, usageKinds}
			).find(
				({message}) =>
					message ===
					'allotment-entitlement-definitions-have-no-overage-sku'
			)!.records[0];

			return {guidance, guidanceKind};
		};

		expect(getGuidance([toSKU('SKU-B', 'overage')])).toEqual({
			guidance: 'Set Overage SKU External Reference Code to SKU-B.',
			guidanceKind: 'value',
		});
		expect(
			getGuidance([toSKU('SKU-B', 'overage'), toSKU('SKU-A', 'overage')])
		).toEqual({
			guidance:
				'Set Overage SKU External Reference Code to one of these values: SKU-A, SKU-B.',
			guidanceKind: 'instruction',
		});
		expect(getGuidance([])).toEqual({
			guidance:
				'Add a SKU with the option consumption-role and the value overage to the product PRODUCT-100, then set Overage SKU External Reference Code to its external reference code.',
			guidanceKind: 'instruction',
		});
	});
});
