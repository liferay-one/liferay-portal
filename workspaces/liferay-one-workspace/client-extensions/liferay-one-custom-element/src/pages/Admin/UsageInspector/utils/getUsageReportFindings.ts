/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import getAllotmentEntitlementRows from './getAllotmentEntitlementRows';
import {getOrderKey, getOrderKeyCounts, isOrderable} from './overageOrderUtils';
import {
	formatDecimal,
	getAllotmentProducts,
	getOveragePricingKey,
	hasOverageBucketSize,
	hasOverageRate,
	toInstructionGuidance,
	toUsageFinding,
	toUsageReportRecord,
	toValueGuidance,
} from './usageInspectorUtils';

import type {InspectorFindingText} from '~/types/productInspection';
import type {
	AccountCurrencyInspection,
	InspectedUsageReport,
	UsageEntitlementRow,
	UsageFinding,
	UsageKind,
	UsageOveragePricing,
} from '~/types/usageInspection';

import type {
	UsageFindingMessage,
	UsageInspectionContext,
	UsageRecordGuidance,
} from './usageInspectorUtils';

const OVERAGE_SKU_CAUSES: UsageFindingMessage[] = [
	'the-usage-definition-has-no-overage-bucket-size',
	'allotment-entitlement-definitions-have-no-overage-sku',
	'allotment-entitlement-definitions-have-different-overage-pricing',
	'overage-skus-match-no-product-sku',
];

const OVERAGE_SKU_QUANTITY_CAUSES: UsageFindingMessage[] = [
	'the-usage-definition-has-no-overage-bucket-size',
];

const YEAR_MONTH_LENGTH = 7;

function getOveragePricing(
	entitlementRows: UsageEntitlementRow[],
	projectExternalReferenceCode?: string
) {
	const overagePricings = entitlementRows
		.filter(
			(entitlementRow) =>
				entitlementRow.projectExternalReferenceCode ===
				projectExternalReferenceCode
		)
		.map(({effectivePricing}) => effectivePricing)
		.filter((effectivePricing): effectivePricing is UsageOveragePricing =>
			Boolean(effectivePricing)
		);

	if (new Set(overagePricings.map(getOveragePricingKey)).size !== 1) {
		return null;
	}

	return overagePricings[0];
}

function getCorrectionGuidance(
	{usageDefinition}: UsageKind,
	entitlementRows: UsageEntitlementRow[],
	{
		overageQuantity,
		r_projectToUsageReport_c_projectERC: projectExternalReferenceCode,
	}: InspectedUsageReport
): UsageRecordGuidance {
	const overagePricing = getOveragePricing(
		entitlementRows,
		projectExternalReferenceCode
	);

	if (!hasOverageBucketSize(usageDefinition) || !overagePricing) {
		return toInstructionGuidance(
			'correct-the-setup-then-reload-this-page-for-the-values'
		);
	}

	const overageSKUQuantity = Math.ceil(
		Number(overageQuantity) / Number(usageDefinition.overageBucketSize)
	);

	const guidance = formatInspectorText('set-x-to-x-and-x-to-x', [
		i18n.translate('sku-external-reference-code'),
		overagePricing.overageSkuExternalReferenceCode ?? '',
		i18n.translate('overage-sku-quantity'),
		String(overageSKUQuantity),
	]);

	if (!hasOverageRate(overagePricing.overageRate)) {
		return {guidance, guidanceKind: 'value'};
	}

	return {
		guidance: `${guidance} ${formatInspectorText('set-x-to-x', [
			i18n.translate('overage-amount'),
			formatDecimal(
				overageSKUQuantity * Number(overagePricing.overageRate)
			),
		])}`,
		guidanceKind: 'value',
	};
}

function getDateFromGuidance({dateTo}: InspectedUsageReport) {
	const field = i18n.translate('date-from');

	if (!dateTo) {
		return toInstructionGuidance(
			'set-x-to-the-first-day-of-the-month-of-the-usage',
			[field]
		);
	}

	return toValueGuidance(field, `${dateTo.slice(0, YEAR_MONTH_LENGTH)}-01`);
}

function getAccountAndProductGuidance(
	usageKind: UsageKind,
	{settings}: UsageInspectionContext,
	{
		accountExternalReferenceCode,
		productExternalReferenceCode,
		r_projectToUsageReport_c_projectERC: projectExternalReferenceCode,
	}: InspectedUsageReport
): UsageRecordGuidance {
	const products = getAllotmentProducts(usageKind, settings);

	const productField = i18n.translate('product-external-reference-code');

	const hasProductValue =
		!productExternalReferenceCode && products.length === 1;

	return {
		guidance: [
			accountExternalReferenceCode
				? ''
				: formatInspectorText(
						projectExternalReferenceCode
							? 'set-x-to-the-external-reference-code-of-the-account-of-the-project-x'
							: 'set-x-to-the-external-reference-code-of-the-account-of-the-project',
						[
							i18n.translate('account-external-reference-code'),
							projectExternalReferenceCode ?? '',
						]
					),
			hasProductValue
				? formatInspectorText('set-x-to-x', [
						productField,
						products[0].externalReferenceCode ?? '',
					])
				: '',
			!productExternalReferenceCode && !hasProductValue
				? formatInspectorText(
						'set-x-to-the-external-reference-code-of-the-product-of-the-allotment-sku',
						[productField, settings.consumptionRoleAllotment]
					)
				: '',
		]
			.filter(Boolean)
			.join(' '),
		guidanceKind:
			accountExternalReferenceCode && hasProductValue
				? 'value'
				: 'instruction',
	};
}

function getCauses(
	setupFindings: UsageFinding[],
	messages: UsageFindingMessage[]
): InspectorFindingText[] {
	return setupFindings
		.filter(({message}) => messages.some((cause) => cause === message))
		.map(({message, messageValues}) => ({
			key: message,
			values: messageValues,
		}));
}

function getUsageReportFindings(
	usageKind: UsageKind,
	context: UsageInspectionContext,
	setupFindings: UsageFinding[],
	usageReports: InspectedUsageReport[],
	waitingUsageReports: InspectedUsageReport[],
	accountCurrencyInspection: AccountCurrencyInspection | null
): UsageFinding[] {
	const {commerceChannelExternalReferenceCode, defaultCurrencyCode} =
		context.settings;

	const accountField = i18n.translate('account-external-reference-code');
	const overageSKUQuantityField = i18n.translate('overage-sku-quantity');
	const productField = i18n.translate('product-external-reference-code');
	const skuField = i18n.translate('sku-external-reference-code');

	const orderKeyCounts = getOrderKeyCounts(waitingUsageReports);

	const toRecords = (
		predicate: (usageReport: InspectedUsageReport) => boolean,
		getGuidance?: (usageReport: InspectedUsageReport) => UsageRecordGuidance
	) =>
		usageReports
			.filter(predicate)
			.map((usageReport) =>
				toUsageReportRecord(usageReport, getGuidance?.(usageReport))
			);

	const entitlementRows = getAllotmentEntitlementRows(usageKind, context);

	const toCorrectionRecords = (
		predicate: (usageReport: InspectedUsageReport) => boolean
	) =>
		toRecords(predicate, (usageReport) =>
			getCorrectionGuidance(usageKind, entitlementRows, usageReport)
		);

	const overageSKUCauses = getCauses(setupFindings, OVERAGE_SKU_CAUSES);

	const overageSKUQuantityCauses = getCauses(
		setupFindings,
		OVERAGE_SKU_QUANTITY_CAUSES
	);

	return [
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			toRecords(({dateFrom}) => !dateFrom, getDateFromGuidance),
			'usage-reports-have-no-start-date',
			'danger',
			{
				fixValues: [i18n.translate('date-from')],
				messageValues: [i18n.translate('date-from')],
			}
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			toCorrectionRecords(
				({skuExternalReferenceCode}) => !skuExternalReferenceCode
			),
			'usage-reports-have-overage-but-no-overage-sku',
			'danger',
			{
				causes: overageSKUCauses.length ? overageSKUCauses : undefined,
				fix: overageSKUCauses.length
					? 'usage-reports-have-overage-but-no-overage-sku-fix-after-the-setup'
					: undefined,
				fixValues: [skuField, overageSKUQuantityField],
				messageValues: [skuField],
			}
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			toCorrectionRecords(
				({overageSkuQuantity}) => !(Number(overageSkuQuantity) > 0)
			),
			'usage-reports-have-no-overage-sku-quantity',
			'danger',
			{
				causes: overageSKUQuantityCauses.length
					? overageSKUQuantityCauses
					: undefined,
				fix: overageSKUQuantityCauses.length
					? 'usage-reports-have-no-overage-sku-quantity-fix-after-the-setup'
					: undefined,
				fixValues: [overageSKUQuantityField],
				messageValues: [overageSKUQuantityField],
			}
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			toRecords(
				({
					accountExternalReferenceCode,
					productExternalReferenceCode,
				}) =>
					!accountExternalReferenceCode ||
					!productExternalReferenceCode,
				(usageReport) =>
					getAccountAndProductGuidance(
						usageKind,
						context,
						usageReport
					)
			),
			'usage-reports-have-no-account-or-no-product',
			'danger',
			{
				fixValues: [accountField, productField],
				messageValues: [accountField, productField],
			}
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			toRecords(
				(usageReport) =>
					isOrderable(usageReport) &&
					(orderKeyCounts.get(getOrderKey(usageReport)) ?? 0) > 1,
				({skuExternalReferenceCode}) => ({
					detail: formatInspectorText('x-is-x', [
						skuField,
						skuExternalReferenceCode ?? '',
					]),
				})
			),
			'usage-reports-of-one-project-product-and-month-have-the-same-overage-sku',
			'danger',
			{fixValues: [skuField], messageValues: [skuField]}
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			toRecords(
				(usageReport) =>
					isOrderable(usageReport) &&
					Boolean(
						usageReport.accountExternalReferenceCode &&
							accountCurrencyInspection?.accountExternalReferenceCodesWithoutCurrency.includes(
								usageReport.accountExternalReferenceCode
							)
					),
				({accountExternalReferenceCode}) => ({
					detail: formatInspectorText('x-is-x', [
						accountField,
						accountExternalReferenceCode ?? '',
					]),
				})
			),
			'usage-reports-are-for-an-account-with-no-account-channel-currency',
			'info',
			{
				effectValues: [defaultCurrencyCode],
				fixValues: [
					defaultCurrencyCode,
					commerceChannelExternalReferenceCode,
				],
				messageValues: [commerceChannelExternalReferenceCode],
			}
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			toRecords(
				(usageReport) =>
					isOrderable(usageReport) &&
					Boolean(
						usageReport.accountExternalReferenceCode &&
							accountCurrencyInspection?.accountExternalReferenceCodesWithUncheckedCurrency.includes(
								usageReport.accountExternalReferenceCode
							)
					),
				({accountExternalReferenceCode}) => ({
					detail: formatInspectorText('x-is-x', [
						accountField,
						accountExternalReferenceCode ?? '',
					]),
				})
			),
			'usage-reports-are-for-an-account-whose-currency-could-not-be-checked',
			'warning',
			{
				effectValues: [defaultCurrencyCode],
				messageValues: [commerceChannelExternalReferenceCode],
			}
		),
	];
}

export default getUsageReportFindings;
