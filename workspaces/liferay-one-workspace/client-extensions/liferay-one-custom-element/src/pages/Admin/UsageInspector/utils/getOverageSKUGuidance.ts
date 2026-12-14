/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';

import {
	getAllotmentProducts,
	getConsumptionRole,
	getOverageSKUExternalReferenceCodes,
	toChoiceGuidance,
	toInstructionGuidance,
	toValueGuidance,
} from './usageInspectorUtils';

import type {UsageKind} from '~/types/usageInspection';

import type {
	UsageInspectionContext,
	UsageRecordGuidance,
} from './usageInspectorUtils';

function getOverageSKUGuidance(
	usageKind: UsageKind,
	{index: {productsBySKU}, settings}: UsageInspectionContext,
	excludedSKUExternalReferenceCodes: string[] = []
): UsageRecordGuidance {
	const {consumptionRoleOptionKey, consumptionRoleOverage} = settings;

	const field = i18n.translate('overage-sku-external-reference-code');

	const isUsable = (skuExternalReferenceCode: string) =>
		Boolean(skuExternalReferenceCode) &&
		!excludedSKUExternalReferenceCodes.includes(skuExternalReferenceCode);

	const siblingSKUExternalReferenceCodes =
		getOverageSKUExternalReferenceCodes(usageKind).filter(
			(skuExternalReferenceCode) =>
				isUsable(skuExternalReferenceCode) &&
				(!productsBySKU || productsBySKU.has(skuExternalReferenceCode))
		);

	if (siblingSKUExternalReferenceCodes.length === 1) {
		return toValueGuidance(field, siblingSKUExternalReferenceCodes[0]);
	}

	const products = getAllotmentProducts(usageKind, settings);

	const candidateSKUExternalReferenceCodes = [
		...new Set(
			products.flatMap(({skus}) =>
				skus
					.filter(
						(sku) =>
							getConsumptionRole(
								consumptionRoleOptionKey,
								sku
							) === consumptionRoleOverage
					)
					.map(
						({externalReferenceCode}) => externalReferenceCode ?? ''
					)
			)
		),
	]
		.filter(isUsable)
		.sort();

	if (candidateSKUExternalReferenceCodes.length === 1) {
		return toValueGuidance(field, candidateSKUExternalReferenceCodes[0]);
	}

	if (candidateSKUExternalReferenceCodes.length) {
		return toChoiceGuidance(field, candidateSKUExternalReferenceCodes);
	}

	if (!products.length) {
		return toInstructionGuidance(
			'set-x-to-the-external-reference-code-of-the-sku-that-bills-the-overage-of-this-usage',
			[field]
		);
	}

	return toInstructionGuidance(
		'add-a-sku-with-the-option-x-and-the-value-x-to-the-product-x-then-set-x-to-its-external-reference-code',
		[
			products
				.map(({externalReferenceCode}) => externalReferenceCode)
				.join(', '),
			consumptionRoleOptionKey,
			consumptionRoleOverage,
			field,
		]
	);
}

export default getOverageSKUGuidance;
