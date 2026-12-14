/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import getOverageSKUGuidance from './getOverageSKUGuidance';
import {
	generatesUsageReports,
	getAllotmentProducts,
	getOverageSKUExternalReferenceCodes,
	toEntitlementDefinitionRecord,
	toSKURecord,
	toUsageFinding,
} from './usageInspectorUtils';

import type {UsageFinding, UsageKind} from '~/types/usageInspection';

import type {UsageInspectionContext} from './usageInspectorUtils';

function getOverageSKUFindings(
	usageKind: UsageKind,
	context: UsageInspectionContext
): UsageFinding[] {
	const {
		index: {productsBySKU},
		settings,
		usageKinds,
	} = context;

	if (!productsBySKU) {
		return [];
	}

	const overageSKUField = i18n.translate(
		'overage-sku-external-reference-code'
	);

	const overageSKUExternalReferenceCodes =
		getOverageSKUExternalReferenceCodes(usageKind);

	const allotmentProducts = getAllotmentProducts(usageKind, settings);

	const sharingUsageKinds = usageKinds.filter(
		(otherUsageKind) =>
			otherUsageKind !== usageKind &&
			generatesUsageReports(otherUsageKind.usageDefinition) &&
			getAllotmentProducts(otherUsageKind, settings).some((product) =>
				allotmentProducts.includes(product)
			)
	);

	const sharedSKUExternalReferenceCodes = sharingUsageKinds.flatMap(
		getOverageSKUExternalReferenceCodes
	);

	const getSharingUsageDefinitions = (skuExternalReferenceCode: string) =>
		sharingUsageKinds
			.filter((sharingUsageKind) =>
				getOverageSKUExternalReferenceCodes(sharingUsageKind).includes(
					skuExternalReferenceCode
				)
			)
			.map(({usageDefinition}) => usageDefinition.externalReferenceCode);

	const getProduct = (skuExternalReferenceCode: string) =>
		productsBySKU.get(skuExternalReferenceCode)?.[0];

	const isPublished = (skuExternalReferenceCode: string) =>
		productsBySKU
			.get(skuExternalReferenceCode)
			?.some(({skus}) =>
				skus.some(
					({externalReferenceCode, published}) =>
						externalReferenceCode === skuExternalReferenceCode &&
						published
				)
			);

	return [
		...toUsageFinding(
			'overageOrder',
			'skus',
			usageKind.allotmentEntitlementDefinitions
				.filter(
					({overageSkuExternalReferenceCode}) =>
						overageSkuExternalReferenceCode &&
						!productsBySKU.has(overageSkuExternalReferenceCode)
				)
				.map((entitlementDefinition) => ({
					...toEntitlementDefinitionRecord(entitlementDefinition, {
						...getOverageSKUGuidance(usageKind, context),
						detail: formatInspectorText('x-is-x', [
							overageSKUField,
							entitlementDefinition.overageSkuExternalReferenceCode ??
								'',
						]),
					}),
					id:
						entitlementDefinition.overageSkuExternalReferenceCode ??
						'',
				})),
			'overage-skus-match-no-product-sku',
			'danger',
			{fixValues: [overageSKUField], messageValues: [overageSKUField]}
		),
		...toUsageFinding(
			'overageOrder',
			'skus',
			overageSKUExternalReferenceCodes
				.filter(
					(skuExternalReferenceCode) =>
						productsBySKU.has(skuExternalReferenceCode) &&
						!isPublished(skuExternalReferenceCode)
				)
				.map((skuExternalReferenceCode) =>
					toSKURecord(
						skuExternalReferenceCode,
						getProduct(skuExternalReferenceCode)
					)
				),
			'overage-skus-are-not-published',
			'info'
		),
		...toUsageFinding(
			'overageOrder',
			'skus',
			overageSKUExternalReferenceCodes
				.filter(
					(skuExternalReferenceCode) =>
						getSharingUsageDefinitions(skuExternalReferenceCode)
							.length
				)
				.map((skuExternalReferenceCode) =>
					toSKURecord(
						skuExternalReferenceCode,
						getProduct(skuExternalReferenceCode),
						{
							...getOverageSKUGuidance(usageKind, context, [
								...sharedSKUExternalReferenceCodes,
								...overageSKUExternalReferenceCodes,
							]),
							detail: formatInspectorText('also-used-by-x', [
								getSharingUsageDefinitions(
									skuExternalReferenceCode
								).join(', '),
							]),
						}
					)
				),
			'another-usage-definition-of-the-same-product-uses-the-same-overage-sku',
			'warning',
			{fixValues: [overageSKUField]}
		),
	];
}

export default getOverageSKUFindings;
