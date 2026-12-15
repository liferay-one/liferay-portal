/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';
import {getProductControlPanelURL} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import {Liferay} from '~/services/liferay/liferay';

import type {Word} from '~/i18n';
import type {CatalogIndex} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import type {AccountFindingSeverity} from '~/types/accountInspection';
import type {
	InspectedEntitlementDefinition,
	InspectedProduct,
	InspectedSKU,
	InspectorFindingRecord,
} from '~/types/productInspection';
import type {
	InspectedOverageOrder,
	InspectedUsageDefinition,
	InspectedUsageReport,
	UsageCollectionKey,
	UsageEntitlementInspection,
	UsageFinding,
	UsageKind,
	UsageProcessStepKey,
	UsageProcessStepStatus,
	UsageReportSettings,
	UsageSKURow,
} from '~/types/usageInspection';

export const USAGE_COLLECTION_LABELS: Record<UsageCollectionKey, Word> = {
	entitlementDefinitions: 'entitlement-definitions',
	entitlements: 'entitlements',
	skus: 'skus',
	usageDefinition: 'usage-definition',
	usageReports: 'usage-reports',
};

export const USAGE_PROCESS_STEP_LABELS: Record<UsageProcessStepKey, Word> = {
	entitlementDefinitions: 'entitlement-definitions',
	overageOrder: 'overage-order',
	overagePricing: 'overage-pricing',
	skus: 'skus',
	usageReport: 'usage-report',
	usageSource: 'usage-source',
};

export const USAGE_PROCESS_STEP_STATUS_LABELS: Record<
	UsageProcessStepStatus,
	Word
> = {
	danger: 'error',
	info: 'info',
	notReached: 'not-reached',
	success: 'ok',
	warning: 'warning',
};

export type UsageFindingMessage = {
	[Message in Word]: `${Message}-effect` extends Word
		? `${Message}-fix` extends Word
			? Message
			: never
		: never;
}[Word];

const DECIMAL_FIELD_SIGNIFICANT_DIGITS = 15;

const OBJECT_DEFINITIONS_PORTLET_ID =
	'com_liferay_object_web_internal_object_definitions_portlet_ObjectDefinitionsPortlet';

export type UsageInspectionContext = {
	entitlementsByUsageDefinitionId?: UsageEntitlementInspection['entitlementsByUsageDefinitionId'];
	index: CatalogIndex;
	overageOrdersByExternalReferenceCode?: Map<string, InspectedOverageOrder>;
	productIdsByExternalReferenceCode?: Map<string, number>;
	settings: UsageReportSettings;
	usageKinds: UsageKind[];
};

export type UsageRecordGuidance = Pick<
	InspectorFindingRecord,
	'detail' | 'guidance' | 'guidanceKind'
>;

export function isByteUnit(byteUnits: string[], unit = '') {
	return byteUnits.some(
		(byteUnit) => byteUnit.toLowerCase() === unit.toLowerCase()
	);
}

export function isConvertible(
	byteUnits: string[],
	fromUnit?: string,
	toUnit?: string
) {
	return isByteUnit(byteUnits, fromUnit) === isByteUnit(byteUnits, toUnit);
}

export function getConsumptionRole(
	consumptionRoleOptionKey: string,
	sku?: InspectedSKU
) {
	return sku?.skuOptions?.find(({key}) =>
		key?.endsWith(consumptionRoleOptionKey)
	)?.value;
}

export function toChoiceGuidance(
	field: string,
	values: string[]
): UsageRecordGuidance {
	return {
		guidance: formatInspectorText('set-x-to-one-of-these-values-x', [
			field,
			values.join(', '),
		]),
		guidanceKind: 'instruction',
	};
}

export function toInstructionGuidance(
	word: Word,
	values?: string[]
): UsageRecordGuidance {
	return {
		guidance: formatInspectorText(word, values),
		guidanceKind: 'instruction',
	};
}

export function toValueGuidance(
	field: string,
	value: string
): UsageRecordGuidance {
	return {
		guidance: formatInspectorText('set-x-to-x', [field, value]),
		guidanceKind: 'value',
	};
}

export function getOverageBucketSizeGuidance(
	{usageDefinition: {unit}}: UsageKind,
	{consumptionRoleAddOn, consumptionRoleOverage}: UsageReportSettings
) {
	return toInstructionGuidance(
		'set-x-to-the-quantity-that-one-bucket-holds-in-x',
		[
			i18n.translate('overage-bucket-size'),
			unit ?? '',
			consumptionRoleAddOn,
			consumptionRoleOverage,
		]
	);
}

export function getOveragePricingKey({
	overageRate,
	overageSkuExternalReferenceCode,
}: Pick<
	InspectedEntitlementDefinition,
	'overageRate' | 'overageSkuExternalReferenceCode'
>) {
	return `${overageSkuExternalReferenceCode}|${hasOverageRate(overageRate) ? overageRate : ''}`;
}

export function getObjectEntryControlPanelURL(
	objectDefinitionExternalReferenceCode: string,
	externalReferenceCode = ''
) {
	const portletId = `${OBJECT_DEFINITIONS_PORTLET_ID}_${objectDefinitionExternalReferenceCode}`;

	return `${Liferay.ThemeDisplay.getPathContext()}/group/guest/~/control_panel/manage?${new URLSearchParams(
		{
			[`_${portletId}_externalReferenceCode`]: externalReferenceCode,
			[`_${portletId}_mvcRenderCommandName`]:
				'/object_entries/edit_object_entry',
			p_p_id: portletId,
			p_p_lifecycle: '0',
			p_p_state: 'maximized',
		}
	)}`;
}

export function toEntitlementDefinitionRecord(
	entitlementDefinition: InspectedEntitlementDefinition,
	guidance?: UsageRecordGuidance
): InspectorFindingRecord {
	return {
		...guidance,
		href: getObjectEntryControlPanelURL(
			'C_ENTITLEMENT_DEFINITION',
			entitlementDefinition.externalReferenceCode
		),
		id: entitlementDefinition.id,
		label:
			entitlementDefinition.externalReferenceCode ??
			String(entitlementDefinition.id),
	};
}

export function toSKURecord(
	skuExternalReferenceCode: string,
	product?: InspectedProduct,
	guidance?: UsageRecordGuidance
): InspectorFindingRecord {
	return {
		...guidance,
		href: product ? getProductControlPanelURL(product.id) : undefined,
		id: skuExternalReferenceCode,
		label: skuExternalReferenceCode,
	};
}

export function toUsageDefinitionRecord(
	usageDefinition: InspectedUsageDefinition,
	guidance?: UsageRecordGuidance
): InspectorFindingRecord {
	return {
		...guidance,
		href: getObjectEntryControlPanelURL(
			'C_USAGE_DEFINITION',
			usageDefinition.externalReferenceCode
		),
		id: usageDefinition.id,
		label:
			usageDefinition.externalReferenceCode ?? String(usageDefinition.id),
	};
}

export function toUsageReportRecord(
	usageReport: InspectedUsageReport,
	guidance?: UsageRecordGuidance
): InspectorFindingRecord {
	return {
		...guidance,
		href: getObjectEntryControlPanelURL(
			'C_USAGE_REPORT',
			usageReport.externalReferenceCode
		),
		id: usageReport.id,
		label: usageReport.externalReferenceCode ?? String(usageReport.id),
	};
}

export function getOverageSKUExternalReferenceCodes({
	allotmentEntitlementDefinitions,
}: UsageKind) {
	return [
		...new Set(
			allotmentEntitlementDefinitions
				.map(
					({overageSkuExternalReferenceCode}) =>
						overageSkuExternalReferenceCode
				)
				.filter(
					(
						overageSkuExternalReferenceCode
					): overageSkuExternalReferenceCode is string =>
						Boolean(overageSkuExternalReferenceCode)
				)
		),
	];
}

export function getUsageInspectorPath(externalReferenceCode = '') {
	return `/usage-inspector/${encodeURIComponent(externalReferenceCode)}`;
}

export function hasOverageBucketSize({
	overageBucketSize,
}: InspectedUsageDefinition) {
	return Number(overageBucketSize) > 0;
}

export function formatDecimal(value: number) {
	return String(Number(value.toPrecision(DECIMAL_FIELD_SIGNIFICANT_DIGITS)));
}

export function hasOverageRate(overageRate?: number) {
	return Number(overageRate) > 0;
}

export function generatesUsageReports({
	usageSource,
	usageSourceMetricKey,
}: InspectedUsageDefinition) {
	return Boolean(usageSource && usageSourceMetricKey);
}

export function getAllotmentProducts(
	{skuRows}: UsageKind,
	{consumptionRoleAllotment}: UsageReportSettings
) {
	return [
		...new Set(
			skuRows
				.filter(
					({consumptionRole}) =>
						consumptionRole === consumptionRoleAllotment
				)
				.map(({product}) => product)
				.filter((product): product is InspectedProduct =>
					Boolean(product)
				)
		),
	];
}

export function toUsageFinding(
	step: UsageProcessStepKey,
	collection: UsageCollectionKey,
	records: InspectorFindingRecord[],
	message: UsageFindingMessage,
	severity: AccountFindingSeverity,
	{
		causes,
		effectValues,
		fix,
		fixValues,
		messageValues,
	}: Pick<
		UsageFinding,
		'causes' | 'effectValues' | 'fixValues' | 'messageValues'
	> & {fix?: Word} = {}
): UsageFinding[] {
	if (!records.length) {
		return [];
	}

	return [
		{
			causes,
			collection,
			effect: `${message}-effect`,
			effectValues,
			fix: fix ?? `${message}-fix`,
			fixValues,
			ids: records.map(({id}) => id),
			message,
			messageValues,
			records,
			severity,
			step,
		},
	];
}

function toSKURows(
	entitlementDefinitions: InspectedEntitlementDefinition[],
	{productsBySKU}: CatalogIndex,
	{consumptionRoleOptionKey}: UsageReportSettings
) {
	return entitlementDefinitions.flatMap((entitlementDefinition) =>
		entitlementDefinition.skuExternalReferenceCodes.map(
			(skuExternalReferenceCode) => {
				const product = productsBySKU?.get(
					skuExternalReferenceCode
				)?.[0];

				const sku = product?.skus.find(
					({externalReferenceCode}) =>
						externalReferenceCode === skuExternalReferenceCode
				);

				return {
					consumptionRole: getConsumptionRole(
						consumptionRoleOptionKey,
						sku
					),
					entitlementDefinition,
					product,
					sku,
					skuExternalReferenceCode,
				};
			}
		)
	);
}

export function buildUsageKinds(
	usageDefinitions: InspectedUsageDefinition[],
	entitlementDefinitions: InspectedEntitlementDefinition[],
	index: CatalogIndex,
	settings: UsageReportSettings
): UsageKind[] {
	let rowId = 0;

	return usageDefinitions.map((usageDefinition) => {
		const usageEntitlementDefinitions = entitlementDefinitions.filter(
			({r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId}) =>
				r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId ===
				usageDefinition.id
		);

		const skuRows = toSKURows(
			usageEntitlementDefinitions,
			index,
			settings
		).map((skuRow): UsageSKURow => ({...skuRow, id: ++rowId}));

		return {
			allotmentEntitlementDefinitions: [
				...new Set(
					skuRows
						.filter(
							({consumptionRole}) =>
								consumptionRole ===
								settings.consumptionRoleAllotment
						)
						.map(({entitlementDefinition}) => entitlementDefinition)
				),
			],
			entitlementDefinitions: usageEntitlementDefinitions,
			skuRows,
			usageDefinition,
		};
	});
}
