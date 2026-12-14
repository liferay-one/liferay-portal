/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import {
	getOverageBucketSizeGuidance,
	getOverageSKUExternalReferenceCodes,
	hasOverageBucketSize,
	isConvertible,
	toEntitlementDefinitionRecord,
	toInstructionGuidance,
	toSKURecord,
	toUsageDefinitionRecord,
	toUsageFinding,
	toValueGuidance,
} from './usageInspectorUtils';

import type {
	UsageFinding,
	UsageKind,
	UsageSKURow,
} from '~/types/usageInspection';

import type {
	UsageInspectionContext,
	UsageRecordGuidance,
} from './usageInspectorUtils';

function getConsumptionRoleGuidance(
	usageKind: UsageKind,
	{
		settings: {
			consumptionRoleAddOn,
			consumptionRoleAllotment,
			consumptionRoleOptionKey,
			consumptionRoleOverage,
		},
	}: UsageInspectionContext,
	{consumptionRole, product, skuExternalReferenceCode}: UsageSKURow
): UsageRecordGuidance {
	const detail = consumptionRole
		? formatInspectorText('x-is-x', [
				consumptionRoleOptionKey,
				consumptionRole,
			])
		: undefined;

	if (!product) {
		return toInstructionGuidance(
			'no-product-has-this-sku-correct-x-of-the-entitlement-definition-sku-entry-or-delete-the-entry',
			[i18n.translate('sku-external-reference-code')]
		);
	}

	if (
		getOverageSKUExternalReferenceCodes(usageKind).includes(
			skuExternalReferenceCode
		)
	) {
		return {
			...toValueGuidance(
				consumptionRoleOptionKey,
				consumptionRoleOverage
			),
			detail,
		};
	}

	return {
		...toInstructionGuidance(
			'set-the-option-x-to-x-for-the-base-quantity-x-for-an-extra-bucket-or-x-for-overage',
			[
				consumptionRoleOptionKey,
				consumptionRoleAllotment,
				consumptionRoleAddOn,
				consumptionRoleOverage,
			]
		),
		detail,
	};
}

function getAllotmentFindings(
	usageKind: UsageKind,
	context: UsageInspectionContext
): UsageFinding[] {
	const {
		allotmentEntitlementDefinitions,
		entitlementDefinitions,
		skuRows,
		usageDefinition,
	} = usageKind;

	const {
		index: {entitlementDefinitionsBySKU, productsBySKU},
		settings: {
			byteUnits,
			consumptionRoleAddOn,
			consumptionRoleAllotment,
			consumptionRoleOptionKey,
			consumptionRoleOverage,
		},
	} = context;

	const consumptionRoles = [
		consumptionRoleAllotment,
		consumptionRoleAddOn,
		consumptionRoleOverage,
	];

	const hasAddOnSKU = skuRows.some(
		({consumptionRole}) => consumptionRole === consumptionRoleAddOn
	);

	const hasAllotmentSKU = Boolean(allotmentEntitlementDefinitions.length);

	const skuRowsWithoutRole = skuRows.filter(
		({consumptionRole, product}) => !consumptionRole && product
	);

	const allotmentGuidance: UsageRecordGuidance =
		skuRowsWithoutRole.length === 1
			? {
					guidance: formatInspectorText(
						'set-the-option-x-of-the-sku-x-to-x',
						[
							consumptionRoleOptionKey,
							skuRowsWithoutRole[0].skuExternalReferenceCode,
							consumptionRoleAllotment,
						]
					),
					guidanceKind: 'value',
				}
			: toInstructionGuidance(
					'set-the-option-x-of-the-sku-that-grants-the-base-quantity-to-x',
					[consumptionRoleOptionKey, consumptionRoleAllotment]
				);

	const toSKURecords = (predicate: (skuRow: UsageSKURow) => unknown) =>
		skuRows
			.filter(predicate)
			.map((skuRow) =>
				toSKURecord(
					skuRow.skuExternalReferenceCode,
					skuRow.product,
					getConsumptionRoleGuidance(usageKind, context, skuRow)
				)
			);

	return [
		...toUsageFinding(
			'entitlementDefinitions',
			'entitlementDefinitions',
			entitlementDefinitionsBySKU && !entitlementDefinitions.length
				? [
						toUsageDefinitionRecord(usageDefinition, {
							guidance: formatInspectorText(
								'on-each-entitlement-definition-that-grants-this-usage-set-x-to-x',
								[
									i18n.translate('usage-definition'),
									usageDefinition.externalReferenceCode ??
										String(usageDefinition.id),
								]
							),
							guidanceKind: 'value',
						}),
					]
				: [],
			'no-entitlement-definition-uses-the-usage-definition',
			'danger',
			{fixValues: [i18n.translate('usage-definition')]}
		),
		...toUsageFinding(
			'skus',
			'entitlementDefinitions',
			productsBySKU && entitlementDefinitions.length && !hasAllotmentSKU
				? entitlementDefinitions.map((entitlementDefinition) =>
						toEntitlementDefinitionRecord(
							entitlementDefinition,
							entitlementDefinition.skuExternalReferenceCodes
								.length
								? {
										...allotmentGuidance,
										detail: formatInspectorText(
											'the-skus-are-x',
											[
												entitlementDefinition.skuExternalReferenceCodes.join(
													', '
												),
											]
										),
									}
								: toInstructionGuidance(
										'add-an-entitlement-definition-sku-entry-for-the-sku-that-grants-the-base-quantity'
									)
						)
					)
				: [],
			'no-sku-has-the-allotment-consumption-role',
			'danger',
			{
				effectValues: [consumptionRoleAddOn, consumptionRoleOverage],
				fixValues: [consumptionRoleOptionKey, consumptionRoleAllotment],
				messageValues: [consumptionRoleAllotment],
			}
		),
		...toUsageFinding(
			'skus',
			'skus',
			productsBySKU
				? toSKURecords(({consumptionRole}) => !consumptionRole)
				: [],
			'skus-have-no-consumption-role',
			'danger',
			{
				fixValues: [consumptionRoleOptionKey],
				messageValues: [consumptionRoleOptionKey],
			}
		),
		...toUsageFinding(
			'skus',
			'skus',
			toSKURecords(
				({consumptionRole}) =>
					consumptionRole &&
					!consumptionRoles.includes(consumptionRole)
			),
			'skus-have-an-unknown-consumption-role',
			'warning',
			{
				fixValues: [consumptionRoleOptionKey],
				messageValues: consumptionRoles,
			}
		),
		...toUsageFinding(
			'usageReport',
			'usageDefinition',
			hasAddOnSKU && !hasOverageBucketSize(usageDefinition)
				? [
						toUsageDefinitionRecord(
							usageDefinition,
							getOverageBucketSizeGuidance(
								usageKind,
								context.settings
							)
						),
					]
				: [],
			'add-on-skus-exist-but-the-usage-definition-has-no-overage-bucket-size',
			'danger',
			{
				effectValues: [consumptionRoleAddOn],
				fixValues: [i18n.translate('overage-bucket-size')],
				messageValues: [
					consumptionRoleAddOn,
					i18n.translate('overage-bucket-size'),
				],
			}
		),
		...toUsageFinding(
			'entitlementDefinitions',
			'entitlementDefinitions',
			allotmentEntitlementDefinitions
				.filter(
					({unit}) =>
						!isConvertible(byteUnits, unit, usageDefinition.unit)
				)
				.map((entitlementDefinition) =>
					toEntitlementDefinitionRecord(entitlementDefinition, {
						...toValueGuidance(
							i18n.translate('unit'),
							usageDefinition.unit ?? ''
						),
						detail: formatInspectorText('x-is-x', [
							i18n.translate('unit'),
							entitlementDefinition.unit ?? '',
						]),
					})
				),
			'entitlement-definition-units-do-not-convert-to-the-unit',
			'danger',
			{
				fixValues: [i18n.translate('unit'), byteUnits.join(', ')],
				messageValues: [consumptionRoleAllotment],
			}
		),
	];
}

export default getAllotmentFindings;
