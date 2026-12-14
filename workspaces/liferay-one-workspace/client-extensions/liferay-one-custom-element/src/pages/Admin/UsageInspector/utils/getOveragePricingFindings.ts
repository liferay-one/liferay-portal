/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import {getEntitlementsWithoutOveragePricing} from './getEntitlementPricingFindings';
import getOverageSKUGuidance from './getOverageSKUGuidance';
import {
	getOverageBucketSizeGuidance,
	getOveragePricingKey,
	hasOverageBucketSize,
	hasOverageRate,
	toEntitlementDefinitionRecord,
	toInstructionGuidance,
	toUsageDefinitionRecord,
	toUsageFinding,
} from './usageInspectorUtils';

import type {InspectedEntitlementDefinition} from '~/types/productInspection';
import type {UsageFinding, UsageKind} from '~/types/usageInspection';

import type {
	UsageInspectionContext,
	UsageRecordGuidance,
} from './usageInspectorUtils';

function getOverageRateGuidance(
	{usageDefinition}: UsageKind,
	{index: {productsBySKU}}: UsageInspectionContext,
	{overageSkuExternalReferenceCode = ''}: InspectedEntitlementDefinition
): UsageRecordGuidance {
	const field = i18n.translate('overage-rate');

	const instruction = hasOverageBucketSize(usageDefinition)
		? formatInspectorText(
				'set-x-to-the-price-of-one-overage-bucket-of-x-x',
				[
					field,
					String(usageDefinition.overageBucketSize),
					usageDefinition.unit ?? '',
				]
			)
		: formatInspectorText('set-x-to-the-price-of-one-overage-bucket', [
				field,
			]);

	const price = productsBySKU
		?.get(overageSkuExternalReferenceCode)
		?.flatMap(({skus}) => skus)
		.find(
			({externalReferenceCode}) =>
				externalReferenceCode === overageSkuExternalReferenceCode
		)?.price;

	if (!(Number(price) > 0)) {
		return {guidance: instruction, guidanceKind: 'instruction'};
	}

	return {
		guidance: `${instruction} ${formatInspectorText(
			'the-catalog-price-of-the-sku-x-is-x',
			[overageSkuExternalReferenceCode, String(price)]
		)}`,
		guidanceKind: 'instruction',
	};
}

function getOveragePricingFindings(
	usageKind: UsageKind,
	context: UsageInspectionContext
): UsageFinding[] {
	const {allotmentEntitlementDefinitions, usageDefinition} = usageKind;

	const {consumptionRoleAllotment} = context.settings;

	const overageSKUField = i18n.translate(
		'overage-sku-external-reference-code'
	);

	const overageRateField = i18n.translate('overage-rate');

	const pricedEntitlementDefinitions = allotmentEntitlementDefinitions.filter(
		({overageSkuExternalReferenceCode}) => overageSkuExternalReferenceCode
	);

	const entitlementsWithoutOveragePricing =
		getEntitlementsWithoutOveragePricing(usageKind, context);

	const getAffectedEntitlementsDetail = ({
		id,
	}: InspectedEntitlementDefinition) => {
		const rows = entitlementsWithoutOveragePricing.filter(
			({entitlementDefinition}) => entitlementDefinition?.id === id
		);

		if (!rows.length) {
			return undefined;
		}

		return formatInspectorText(
			'x-allotment-entitlements-use-the-overage-pricing-of-this-entitlement-definition-projects-x',
			[
				String(rows.length),
				[
					...new Set(
						rows.map(
							({projectExternalReferenceCode}) =>
								projectExternalReferenceCode
						)
					),
				].join(', '),
			]
		);
	};

	const hasDifferentOveragePricing =
		new Set(pricedEntitlementDefinitions.map(getOveragePricingKey)).size >
		1;

	return [
		...toUsageFinding(
			'overagePricing',
			'usageDefinition',
			hasOverageBucketSize(usageDefinition)
				? []
				: [
						toUsageDefinitionRecord(
							usageDefinition,
							getOverageBucketSizeGuidance(
								usageKind,
								context.settings
							)
						),
					],
			'the-usage-definition-has-no-overage-bucket-size',
			'danger',
			{
				effectValues: [i18n.translate('overage-sku-quantity')],
				fixValues: [i18n.translate('overage-bucket-size')],
				messageValues: [i18n.translate('overage-bucket-size')],
			}
		),
		...toUsageFinding(
			'overagePricing',
			'entitlementDefinitions',
			allotmentEntitlementDefinitions
				.filter(
					({overageSkuExternalReferenceCode}) =>
						!overageSkuExternalReferenceCode
				)
				.map((entitlementDefinition) =>
					toEntitlementDefinitionRecord(entitlementDefinition, {
						...getOverageSKUGuidance(usageKind, context),
						detail: getAffectedEntitlementsDetail(
							entitlementDefinition
						),
					})
				),
			'allotment-entitlement-definitions-have-no-overage-sku',
			'danger',
			{
				fixValues: [overageSKUField],
				messageValues: [consumptionRoleAllotment, overageSKUField],
			}
		),
		...toUsageFinding(
			'overagePricing',
			'entitlementDefinitions',
			hasDifferentOveragePricing
				? pricedEntitlementDefinitions.map((entitlementDefinition) =>
						toEntitlementDefinitionRecord(entitlementDefinition, {
							...toInstructionGuidance(
								'ask-the-owner-of-the-product-for-the-correct-values-and-set-them-on-each-entitlement-definition'
							),
							detail: formatInspectorText('x-is-x-and-x-is-x', [
								overageSKUField,
								entitlementDefinition.overageSkuExternalReferenceCode ??
									'',
								overageRateField,
								String(entitlementDefinition.overageRate ?? 0),
							]),
						})
					)
				: [],
			'allotment-entitlement-definitions-have-different-overage-pricing',
			'warning',
			{
				fixValues: [overageSKUField, overageRateField],
				messageValues: [
					consumptionRoleAllotment,
					overageSKUField,
					overageRateField,
				],
			}
		),
		...toUsageFinding(
			'overagePricing',
			'entitlementDefinitions',
			pricedEntitlementDefinitions
				.filter(({overageRate}) => !hasOverageRate(overageRate))
				.map((entitlementDefinition) =>
					toEntitlementDefinitionRecord(
						entitlementDefinition,
						getOverageRateGuidance(
							usageKind,
							context,
							entitlementDefinition
						)
					)
				),
			'allotment-entitlement-definitions-have-no-overage-rate',
			'info',
			{
				effectValues: [i18n.translate('overage-amount')],
				fixValues: [overageRateField],
				messageValues: [consumptionRoleAllotment, overageRateField],
			}
		),
	];
}

export default getOveragePricingFindings;
