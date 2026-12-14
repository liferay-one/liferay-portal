/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';
import {getWorstSeverity} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';

import {
	generatesUsageReports,
	getOverageSKUExternalReferenceCodes,
	hasOverageBucketSize,
	hasOverageRate,
} from './usageInspectorUtils';

import type {Word} from '~/i18n';
import type {
	UsageFinding,
	UsageKind,
	UsageProcessFact,
	UsageProcessStep,
	UsageProcessStepKey,
} from '~/types/usageInspection';

import type {UsageInspectionContext} from './usageInspectorUtils';

function toFact(
	label: string,
	values: (number | string | undefined)[],
	required = false
): UsageProcessFact {
	return {
		label,
		required,
		values: [
			...new Set(
				values
					.filter((value) => value !== undefined && value !== '')
					.map(String)
			),
		],
	};
}

function toFieldFact(
	label: Word,
	value: number | string | undefined,
	required = false
) {
	return toFact(i18n.translate(label), [value], required);
}

function getSKUFacts(
	{skuRows}: UsageKind,
	{
		settings: {
			consumptionRoleAddOn,
			consumptionRoleAllotment,
			consumptionRoleOverage,
		},
	}: UsageInspectionContext
) {
	const toRoleFact = (consumptionRole: string, required = false) =>
		toFact(
			formatInspectorText('skus-with-the-consumption-role-x', [
				consumptionRole,
			]),
			skuRows
				.filter((skuRow) => skuRow.consumptionRole === consumptionRole)
				.map(({skuExternalReferenceCode}) => skuExternalReferenceCode),
			required
		);

	const skuExternalReferenceCodesWithoutRole = skuRows
		.filter(({consumptionRole}) => !consumptionRole)
		.map(({skuExternalReferenceCode}) => skuExternalReferenceCode);

	return [
		toRoleFact(consumptionRoleAllotment, true),
		toRoleFact(consumptionRoleAddOn),
		toRoleFact(consumptionRoleOverage),
		...(skuExternalReferenceCodesWithoutRole.length
			? [
					toFact(
						i18n.translate('skus-with-no-consumption-role'),
						skuExternalReferenceCodesWithoutRole
					),
				]
			: []),
	];
}

function getOverageOrderFacts(
	usageKind: UsageKind,
	{
		index: {productsBySKU},
		settings: {commerceChannelExternalReferenceCode, defaultCurrencyCode},
	}: UsageInspectionContext
) {
	return [
		...(productsBySKU
			? [
					toFact(
						i18n.translate('product-of-the-overage-sku'),
						getOverageSKUExternalReferenceCodes(usageKind).flatMap(
							(skuExternalReferenceCode) =>
								(
									productsBySKU.get(
										skuExternalReferenceCode
									) ?? []
								).map(
									({externalReferenceCode}) =>
										externalReferenceCode
								)
						),
						true
					),
				]
			: []),
		toFieldFact('channel', commerceChannelExternalReferenceCode),
		toFieldFact('default-currency', defaultCurrencyCode),
	];
}

function getUsageProcessSteps(
	usageKind: UsageKind,
	context: UsageInspectionContext,
	findings: UsageFinding[],
	waitingUsageReportCount: number
): UsageProcessStep[] {
	const {allotmentEntitlementDefinitions, usageDefinition} = usageKind;

	const {settings} = context;

	const keyedByAccount = settings.usageSources.some(
		({key, keyedByAccount}) =>
			key === usageDefinition.usageSource && keyedByAccount
	);

	const hasUsageSource = generatesUsageReports(usageDefinition);

	const toStep = (
		key: UsageProcessStepKey,
		description: string,
		facts: UsageProcessFact[]
	): UsageProcessStep => {
		const stepFindings = findings.filter(({step}) => step === key);

		return {
			description,
			facts,
			findings: stepFindings,
			key,
			status:
				!hasUsageSource && key !== 'usageSource'
					? 'notReached'
					: getWorstSeverity(stepFindings) ?? 'success',
		};
	};

	return [
		toStep(
			'usageSource',
			i18n.translate(
				keyedByAccount
					? 'the-generator-reads-the-monthly-usage-of-each-account-from-the-usage-source'
					: 'the-generator-reads-the-monthly-usage-of-each-project-from-the-usage-source'
			),
			[
				toFieldFact('usage-source', usageDefinition.usageSource, true),
				toFieldFact(
					'usage-source-metric-key',
					usageDefinition.usageSourceMetricKey,
					true
				),
				toFieldFact(
					'usage-source-unit',
					usageDefinition.usageSourceUnit
				),
				toFieldFact('unit', usageDefinition.unit, true),
			]
		),
		toStep(
			'entitlementDefinitions',
			i18n.translate(
				'entitlement-definitions-connect-the-entitlements-of-a-project-to-the-usage-definition'
			),
			[
				toFact(
					i18n.translate('entitlement-definitions'),
					usageKind.entitlementDefinitions.map(
						({externalReferenceCode}) => externalReferenceCode
					),
					true
				),
			]
		),
		toStep(
			'skus',
			formatInspectorText(
				'the-option-x-of-each-sku-is-x-for-the-base-quantity-x-for-an-extra-bucket-or-x-for-overage',
				[
					settings.consumptionRoleOptionKey,
					settings.consumptionRoleAllotment,
					settings.consumptionRoleAddOn,
					settings.consumptionRoleOverage,
				]
			),
			getSKUFacts(usageKind, context)
		),
		toStep(
			'usageReport',
			i18n.translate(
				keyedByAccount
					? 'the-generator-makes-one-usage-report-for-each-account-and-month'
					: 'the-generator-makes-one-usage-report-for-each-project-and-month'
			),
			[
				toFieldFact('period', usageDefinition.period),
				toFieldFact(
					'aggregation-type',
					usageDefinition.aggregationType
				),
				toFact(
					i18n.translate('usage-reports-with-overage-and-no-order'),
					[waitingUsageReportCount || undefined]
				),
			]
		),
		toStep(
			'overagePricing',
			formatInspectorText(
				'the-generator-divides-the-overage-by-x-and-rounds-up-to-x',
				[
					i18n.translate('overage-bucket-size'),
					i18n.translate('overage-sku-quantity'),
				]
			),
			[
				toFieldFact(
					'overage-bucket-size',
					hasOverageBucketSize(usageDefinition)
						? usageDefinition.overageBucketSize
						: undefined,
					true
				),
				toFact(
					i18n.translate('overage-sku-external-reference-code'),
					getOverageSKUExternalReferenceCodes(usageKind),
					true
				),
				toFact(
					i18n.translate('overage-rate'),
					allotmentEntitlementDefinitions
						.map(({overageRate}) => overageRate)
						.filter(hasOverageRate)
				),
			]
		),
		toStep(
			'overageOrder',
			formatInspectorText(
				'the-generator-makes-one-overage-order-for-each-project-product-and-month-from-usage-reports-with-the-review-status-x',
				[settings.reviewStatusReadyForReview]
			),
			getOverageOrderFacts(usageKind, context)
		),
	];
}

export default getUsageProcessSteps;
