/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {getConsumptionRole, hasOverageRate} from './usageInspectorUtils';

import type {InspectedEntitlementDefinition} from '~/types/productInspection';
import type {
	InspectedEntitlement,
	UsageEntitlementRow,
	UsageKind,
	UsageOveragePricing,
} from '~/types/usageInspection';

import type {UsageInspectionContext} from './usageInspectorUtils';

function toOveragePricing({
	overageRate,
	overageSkuExternalReferenceCode,
}: Pick<
	InspectedEntitlementDefinition,
	'overageRate' | 'overageSkuExternalReferenceCode'
> = {}): UsageOveragePricing | undefined {
	if (!overageSkuExternalReferenceCode) {
		return undefined;
	}

	return {
		overageRate: hasOverageRate(overageRate) ? overageRate : undefined,
		overageSkuExternalReferenceCode,
	};
}

function isAllotment(
	{skuExternalReferenceCode}: InspectedEntitlement,
	{index: {productsBySKU}, settings}: UsageInspectionContext
) {
	if (!skuExternalReferenceCode) {
		return true;
	}

	const sku = productsBySKU
		?.get(skuExternalReferenceCode)
		?.flatMap(({skus}) => skus)
		.find(
			({externalReferenceCode}) =>
				externalReferenceCode === skuExternalReferenceCode
		);

	return (
		getConsumptionRole(settings.consumptionRoleOptionKey, sku) ===
		settings.consumptionRoleAllotment
	);
}

function getAllotmentEntitlementRows(
	{entitlementDefinitions, usageDefinition}: UsageKind,
	context: UsageInspectionContext
): UsageEntitlementRow[] {
	const entitlements =
		context.entitlementsByUsageDefinitionId?.[usageDefinition.id]?.items ??
		[];

	if (!context.index.productsBySKU) {
		return [];
	}

	return entitlements
		.filter(
			(entitlement) =>
				entitlement.r_projectToEntitlement_c_projectERC &&
				isAllotment(entitlement, context)
		)
		.map((entitlement) => {
			const entitlementDefinition = entitlementDefinitions.find(
				({id}) =>
					id ===
					entitlement.r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId
			);

			const definitionPricing = toOveragePricing(entitlementDefinition);
			const ownPricing = toOveragePricing(entitlement);

			return {
				definitionPricing,
				effectivePricing: ownPricing ?? definitionPricing,
				entitlement,
				entitlementDefinition,
				id: entitlement.id,
				ownPricing,
				pricingSource: ownPricing
					? 'entitlement'
					: definitionPricing
						? 'entitlementDefinition'
						: 'none',
				projectExternalReferenceCode:
					entitlement.r_projectToEntitlement_c_projectERC ?? '',
			};
		});
}

export default getAllotmentEntitlementRows;
