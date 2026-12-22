/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import buildUsageAudit from './buildUsageAudit';

import type {CatalogIndex} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import type {
	InspectedEntitlementDefinition,
	InspectedProduct,
	InspectedSKU,
	ProductCatalogInspection,
} from '~/types/productInspection';
import type {
	InspectedUsageDefinition,
	InspectedUsageReport,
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

const USAGE_REPORT: InspectedUsageReport = {
	accountExternalReferenceCode: 'ACCNT-001',
	dateFrom: '2026-09-01T00:00:00.000Z',
	id: 900,
	overageQuantity: 5,
	productExternalReferenceCode: 'PRODUCT-100',
	r_usageDefinitionToUsageReport_c_usageDefinitionId: 700,
};

const SETTINGS: UsageReportSettings = {
	byteUnits: ['bytes', 'GB', 'GiB', 'TB', 'TiB'],
	commerceChannelExternalReferenceCode: 'TEST_CHANNEL',
	consumptionRoleAddOn: 'add-on',
	consumptionRoleAllotment: 'allotment',
	consumptionRoleOptionKey: 'consumption-role',
	consumptionRoleOverage: 'overage',
	defaultCurrencyCode: 'EUR',
	quarterlyOrderDayOfMonth: 7,
	reviewStatusReadyForReview: 'readyForReview',
	usageSources: [{key: 'composable-account-usage', keyedByAccount: true}],
};

function buildAudit(
	usageReports: InspectedUsageReport[],
	{loadedAt = 1, settings = SETTINGS} = {}
) {
	const emptyCollection = {items: [], totalCount: 0};

	const inspection: ProductCatalogInspection = {
		catalogs: emptyCollection,
		entitlementDefinitionSKUs: emptyCollection,
		entitlementDefinitions: {
			items: [
				{
					...ALLOTMENT_ENTITLEMENT_DEFINITION,
					skuExternalReferenceCodes: ['SKU-ADD-ON', 'SKU-ALLOTMENT'],
				},
				{
					id: 599,
					r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId: 799,
					skuExternalReferenceCodes: ['SKU-OTHER'],
				},
			],
			totalCount: 2,
		},
		loadedAt: 1,
		products: emptyCollection,
		specifications: emptyCollection,
		usageDefinitions: {
			items: [{...USAGE_DEFINITION, overageBucketSize: 0}],
			totalCount: 1,
		},
	};

	return buildUsageAudit(inspection, buildIndex(), {
		accountCurrencyInspection: {
			accountExternalReferenceCodesWithUncheckedCurrency: [],
			accountExternalReferenceCodesWithoutCurrency: [],
		},
		loadedAt,
		settings,
		usageReports: {
			items: usageReports,
			totalCount: usageReports.length,
		},
	});
}

describe('[MOD-ADMIN-USAGEINSPECTOR-BUILDUSAGEAUDIT] buildUsageAudit', () => {
	it('gives each usage definition its entitlement definitions, and one row for each SKU with its consumption role', () => {
		const {usageKinds} = buildAudit([]);

		expect(usageKinds).toHaveLength(1);
		expect(usageKinds[0].entitlementDefinitions.map(({id}) => id)).toEqual([
			500,
		]);
		expect(
			usageKinds[0].skuRows.map(
				({consumptionRole, id, product, skuExternalReferenceCode}) => ({
					consumptionRole,
					id,
					productId: product?.id,
					skuExternalReferenceCode,
				})
			)
		).toEqual([
			{
				consumptionRole: 'add-on',
				id: 1,
				productId: 100,
				skuExternalReferenceCode: 'SKU-ADD-ON',
			},
			{
				consumptionRole: 'allotment',
				id: 2,
				productId: 100,
				skuExternalReferenceCode: 'SKU-ALLOTMENT',
			},
		]);
	});

	it('keeps only the usage reports with overage and no order, and keeps the setup findings apart from the report findings', () => {
		const {
			reportFindings,
			setupFindings,
			waitingUsageReportsByUsageDefinitionId,
		} = buildAudit([
			USAGE_REPORT,
			{...USAGE_REPORT, commerceOrderId: 42, id: 901},
			{...USAGE_REPORT, id: 902, overageQuantity: 0},
		]);

		expect(
			waitingUsageReportsByUsageDefinitionId.get(700)?.map(({id}) => id)
		).toEqual([900]);

		expect(setupFindings.get(700)?.map(({message}) => message)).toEqual([
			'add-on-skus-exist-but-the-usage-definition-has-no-overage-bucket-size',
			'the-usage-definition-has-no-overage-bucket-size',
		]);

		expect(
			reportFindings.get(700)?.map(({causes, message}) => ({
				causes,
				message,
			}))
		).toEqual([
			{
				causes: [
					{
						key: 'the-usage-definition-has-no-overage-bucket-size',
						values: ['Overage Bucket Size'],
					},
				],
				message: 'usage-reports-have-overage-but-no-overage-sku',
			},
			{
				causes: [
					{
						key: 'the-usage-definition-has-no-overage-bucket-size',
						values: ['Overage Bucket Size'],
					},
				],
				message: 'usage-reports-have-no-overage-sku-quantity',
			},
		]);
	});

	it('keeps a usage report of a quarter in progress with the earliest date of its order, and counts only the usage reports whose order is due', () => {
		const {dueUsageReportCounts, waitingUsageReportsByUsageDefinitionId} =
			buildAudit(
				[
					USAGE_REPORT,
					{
						...USAGE_REPORT,
						dateFrom: '2026-10-01T00:00:00.000Z',
						id: 901,
					},
					{...USAGE_REPORT, commerceOrderId: 42, id: 902},
				],
				{loadedAt: Date.parse('2026-12-21T00:00:00.000Z')}
			);

		expect(dueUsageReportCounts).toEqual(new Map([[700, 1]]));
		expect(
			waitingUsageReportsByUsageDefinitionId
				.get(700)
				?.map(({earliestOrderDate, id}) => ({earliestOrderDate, id}))
		).toEqual([
			{
				earliestOrderDate: new Date('2026-10-07T00:00:00.000Z'),
				id: 900,
			},
			{
				earliestOrderDate: new Date('2027-01-07T00:00:00.000Z'),
				id: 901,
			},
		]);
	});

	it('does not fail when the browser keeps settings with no day of the month from a previous version', () => {
		const {dueUsageReportCounts} = buildAudit([USAGE_REPORT], {
			loadedAt: Date.parse('2026-12-21T00:00:00.000Z'),
			settings: {
				...SETTINGS,
				quarterlyOrderDayOfMonth: undefined,
			} as unknown as UsageReportSettings,
		});

		expect(dueUsageReportCounts).toEqual(new Map([[700, 0]]));
	});

	it('gives each usage definition its process steps, with the findings of each step', () => {
		const {processSteps} = buildAudit([USAGE_REPORT]);

		expect(
			processSteps.get(700)?.map(({findings, key, status}) => ({
				findings: findings.length,
				key,
				status,
			}))
		).toEqual([
			{findings: 0, key: 'usageSource', status: 'success'},
			{findings: 0, key: 'entitlementDefinitions', status: 'success'},
			{findings: 0, key: 'skus', status: 'success'},
			{findings: 1, key: 'usageReport', status: 'danger'},
			{findings: 1, key: 'overagePricing', status: 'danger'},
			{findings: 2, key: 'overageOrder', status: 'danger'},
		]);
	});

	it('has no incomplete collection when each collection loaded', () => {
		expect(buildAudit([USAGE_REPORT]).incompleteCollections).toEqual([]);
	});

	it('names each catalog collection, and the overage orders, that did not load or is not complete', () => {
		const emptyCollection = {items: [], totalCount: 0};

		const {incompleteCollections} = buildUsageAudit(
			{
				catalogs: emptyCollection,
				entitlementDefinitionSKUs: emptyCollection,
				entitlementDefinitions: {
					...emptyCollection,
					error: '500 Internal Server Error',
				},
				loadedAt: 1,
				products: {items: [], totalCount: 900, truncated: true},
				specifications: {...emptyCollection, error: '403 Forbidden'},
				usageDefinitions: {...emptyCollection, error: '404 Not Found'},
			},
			buildIndex(),
			{
				accountCurrencyInspection: {
					accountExternalReferenceCodesWithUncheckedCurrency: [],
					accountExternalReferenceCodesWithoutCurrency: [],
				},
				loadedAt: 1,
				settings: SETTINGS,
				usageReports: emptyCollection,
			},
			undefined,
			{
				loadedAt: 1,
				overageOrders: {items: [], totalCount: 51, truncated: true},
			}
		);

		expect(incompleteCollections).toEqual([
			{
				error: '500 Internal Server Error',
				label: 'entitlement-definitions',
				loadedCount: 0,
				totalCount: 0,
			},
			{
				error: undefined,
				label: 'overage-orders',
				loadedCount: 0,
				totalCount: 51,
			},
			{
				error: undefined,
				label: 'products',
				loadedCount: 0,
				totalCount: 900,
			},
			{
				error: '403 Forbidden',
				label: 'specifications',
				loadedCount: 0,
				totalCount: 0,
			},
			{
				error: '404 Not Found',
				label: 'usage-definitions',
				loadedCount: 0,
				totalCount: 0,
			},
		]);
	});
});
