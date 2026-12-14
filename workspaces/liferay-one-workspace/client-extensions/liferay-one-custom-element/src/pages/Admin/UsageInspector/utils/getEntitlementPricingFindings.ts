/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import getAllotmentEntitlementRows from './getAllotmentEntitlementRows';
import {
	getObjectEntryControlPanelURL,
	getOveragePricingKey,
	toInstructionGuidance,
	toUsageFinding,
} from './usageInspectorUtils';

import type {InspectorFindingRecord} from '~/types/productInspection';
import type {
	UsageEntitlementRow,
	UsageFinding,
	UsageKind,
	UsageOveragePricing,
} from '~/types/usageInspection';

import type {
	UsageInspectionContext,
	UsageRecordGuidance,
} from './usageInspectorUtils';

function toRateText(overagePricing?: UsageOveragePricing) {
	return overagePricing?.overageRate === undefined
		? i18n.translate('none')
		: String(overagePricing.overageRate);
}

function toProjectText({projectExternalReferenceCode}: UsageEntitlementRow) {
	return formatInspectorText('x-is-x', [
		i18n.translate('project'),
		projectExternalReferenceCode,
	]);
}

function toEntitlementRecord(
	row: UsageEntitlementRow,
	{detail = '', ...guidance}: UsageRecordGuidance = {}
): InspectorFindingRecord {
	const {entitlement} = row;

	return {
		...guidance,
		detail: [toProjectText(row), detail].filter(Boolean).join(' '),
		href: getObjectEntryControlPanelURL(
			'C_ENTITLEMENT',
			entitlement.externalReferenceCode
		),
		id: entitlement.id,
		label: entitlement.externalReferenceCode ?? String(entitlement.id),
	};
}

export function getEntitlementsWithoutOveragePricing(
	usageKind: UsageKind,
	context: UsageInspectionContext
) {
	return getAllotmentEntitlementRows(usageKind, context).filter(
		({effectivePricing}) => !effectivePricing
	);
}

function getEntitlementPricingFindings(
	usageKind: UsageKind,
	context: UsageInspectionContext
): UsageFinding[] {
	const rows = getAllotmentEntitlementRows(usageKind, context);

	const overageRateField = i18n.translate('overage-rate');
	const overageSKUField = i18n.translate(
		'overage-sku-external-reference-code'
	);

	const toPricingText = (overagePricing?: UsageOveragePricing) =>
		formatInspectorText('x-is-x-and-x-is-x', [
			overageSKUField,
			overagePricing?.overageSkuExternalReferenceCode ??
				i18n.translate('none'),
			overageRateField,
			toRateText(overagePricing),
		]);

	const coveredEntitlementDefinitionIds = new Set(
		usageKind.allotmentEntitlementDefinitions.map(({id}) => id)
	);

	const pricingKeysByProject = new Map<string, Set<string>>();

	for (const {effectivePricing, projectExternalReferenceCode} of rows) {
		if (!effectivePricing) {
			continue;
		}

		pricingKeysByProject.set(
			projectExternalReferenceCode,
			(
				pricingKeysByProject.get(projectExternalReferenceCode) ??
				new Set()
			).add(getOveragePricingKey(effectivePricing))
		);
	}

	const usesDefinitionPricingRows = rows.filter(
		({pricingSource}) => pricingSource === 'entitlementDefinition'
	);

	return [
		...toUsageFinding(
			'overagePricing',
			'entitlements',
			rows
				.filter(
					({entitlementDefinition, pricingSource}) =>
						pricingSource === 'none' &&
						!coveredEntitlementDefinitionIds.has(
							entitlementDefinition?.id ?? 0
						)
				)
				.map((row) =>
					toEntitlementRecord(
						row,
						toInstructionGuidance(
							row.entitlementDefinition
								? 'set-x-on-the-entitlement-definition-x-or-on-this-entitlement'
								: 'this-entitlement-has-no-entitlement-definition-so-set-x-on-this-entitlement',
							[
								overageSKUField,
								row.entitlementDefinition
									?.externalReferenceCode ?? '',
							]
						)
					)
				),
			'allotment-entitlements-and-their-entitlement-definition-have-no-overage-pricing',
			'danger',
			{fixValues: [overageSKUField]}
		),
		...toUsageFinding(
			'overagePricing',
			'entitlements',
			rows
				.filter(
					({effectivePricing, projectExternalReferenceCode}) =>
						effectivePricing &&
						(pricingKeysByProject.get(projectExternalReferenceCode)
							?.size ?? 0) > 1
				)
				.map((row) =>
					toEntitlementRecord(row, {
						...toInstructionGuidance(
							'set-the-overage-pricing-of-the-agreement-of-the-project-on-each-of-its-allotment-entitlements'
						),
						detail: toPricingText(row.effectivePricing),
					})
				),
			'allotment-entitlements-of-one-project-have-different-overage-pricing',
			'warning',
			{fixValues: [overageSKUField, overageRateField]}
		),
		...toUsageFinding(
			'overagePricing',
			'entitlements',
			usesDefinitionPricingRows.map((row) =>
				toEntitlementRecord(row, {
					guidance: formatInspectorText('set-x-to-x-and-x-to-x', [
						overageSKUField,
						row.definitionPricing
							?.overageSkuExternalReferenceCode ?? '',
						overageRateField,
						toRateText(row.definitionPricing),
					]),
					guidanceKind: 'value',
				})
			),
			'allotment-entitlements-have-no-overage-pricing-of-their-own',
			'info',
			{messageValues: [String(usesDefinitionPricingRows.length)]}
		),
		...toUsageFinding(
			'overagePricing',
			'entitlements',
			rows
				.filter(
					({definitionPricing, ownPricing}) =>
						definitionPricing &&
						ownPricing &&
						getOveragePricingKey(definitionPricing) !==
							getOveragePricingKey(ownPricing)
				)
				.map((row) =>
					toEntitlementRecord(row, {
						detail: formatInspectorText(
							'on-the-entitlement-x-on-the-entitlement-definition-x',
							[
								toPricingText(row.ownPricing),
								toPricingText(row.definitionPricing),
							]
						),
					})
				),
			'allotment-entitlements-have-overage-pricing-that-is-different-from-their-entitlement-definition',
			'info'
		),
	];
}

export default getEntitlementPricingFindings;
