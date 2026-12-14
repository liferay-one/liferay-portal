/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import {
	generatesUsageReports,
	isByteUnit,
	isConvertible,
	toUsageDefinitionRecord,
	toUsageFinding,
} from './usageInspectorUtils';

import type {UsageFinding, UsageKind} from '~/types/usageInspection';

import type {
	UsageInspectionContext,
	UsageRecordGuidance,
} from './usageInspectorUtils';

function getMetricKeyGuidance(
	{usageDefinition}: UsageKind,
	{usageKinds}: UsageInspectionContext
) {
	const instruction = formatInspectorText(
		'set-x-to-the-name-of-the-field-that-the-usage-source-reads',
		[i18n.translate('usage-source-metric-key')]
	);

	const usageSourceMetricKeys = [
		...new Set(
			usageKinds
				.map((usageKind) => usageKind.usageDefinition)
				.filter(
					({usageSource, usageSourceMetricKey}) =>
						usageSourceMetricKey &&
						(!usageDefinition.usageSource ||
							usageSource === usageDefinition.usageSource)
				)
				.map(({usageSourceMetricKey}) => usageSourceMetricKey)
		),
	].sort();

	if (!usageSourceMetricKeys.length) {
		return instruction;
	}

	return `${instruction} ${formatInspectorText(
		'other-usage-definitions-use-these-values-x',
		[usageSourceMetricKeys.join(', ')]
	)}`;
}

function getUsageSourceGuidance({
	settings: {usageSources},
}: UsageInspectionContext) {
	return formatInspectorText('set-x-to-one-of-these-values-x', [
		i18n.translate('usage-source'),
		usageSources.map(({key}) => key).join(', '),
	]);
}

function getMissingFieldsGuidance(
	usageKind: UsageKind,
	context: UsageInspectionContext
): UsageRecordGuidance {
	const {usageSource, usageSourceMetricKey} = usageKind.usageDefinition;

	return {
		guidance: [
			usageSource ? '' : getUsageSourceGuidance(context),
			usageSourceMetricKey
				? ''
				: getMetricKeyGuidance(usageKind, context),
		]
			.filter(Boolean)
			.join(' '),
		guidanceKind: 'instruction',
	};
}

function getUsageSourceUnitGuidance(
	{usageDefinition: {unit}}: UsageKind,
	{settings: {byteUnits}}: UsageInspectionContext
): UsageRecordGuidance {
	return {
		guidance: formatInspectorText(
			isByteUnit(byteUnits, unit)
				? 'set-x-to-the-unit-that-the-usage-source-reports-which-must-be-one-of-x'
				: 'set-x-to-the-unit-that-the-usage-source-reports-which-must-not-be-one-of-x',
			[i18n.translate('usage-source-unit'), byteUnits.join(', ')]
		),
		guidanceKind: 'instruction',
	};
}

function getUsageSourceFindings(
	usageKind: UsageKind,
	context: UsageInspectionContext
): UsageFinding[] {
	const {usageDefinition} = usageKind;

	const {unit, usageSource, usageSourceMetricKey, usageSourceUnit} =
		usageDefinition;

	const {byteUnits, usageSources} = context.settings;

	const hasUsageSource = generatesUsageReports(usageDefinition);

	const sourceFieldLabels = [
		i18n.translate('usage-source'),
		i18n.translate('usage-source-metric-key'),
	];

	const unitFieldLabels = [
		i18n.translate('usage-source-unit'),
		i18n.translate('unit'),
	];

	return [
		...toUsageFinding(
			'usageSource',
			'usageDefinition',
			!usageSource && !usageSourceMetricKey
				? [
						toUsageDefinitionRecord(
							usageDefinition,
							getMissingFieldsGuidance(usageKind, context)
						),
					]
				: [],
			'the-usage-definition-has-no-usage-source',
			'info',
			{fixValues: sourceFieldLabels, messageValues: sourceFieldLabels}
		),
		...toUsageFinding(
			'usageSource',
			'usageDefinition',
			!hasUsageSource && (usageSource || usageSourceMetricKey)
				? [
						toUsageDefinitionRecord(
							usageDefinition,
							getMissingFieldsGuidance(usageKind, context)
						),
					]
				: [],
			'the-usage-definition-has-only-one-of-the-usage-source-and-the-metric-key',
			'danger',
			{fixValues: sourceFieldLabels, messageValues: sourceFieldLabels}
		),
		...toUsageFinding(
			'usageSource',
			'usageDefinition',
			hasUsageSource && !usageSources.some(({key}) => key === usageSource)
				? [
						toUsageDefinitionRecord(usageDefinition, {
							guidance: getUsageSourceGuidance(context),
							guidanceKind: 'instruction',
						}),
					]
				: [],
			'the-usage-source-matches-no-usage-source-of-the-sidecar',
			'danger',
			{
				fixValues: [i18n.translate('usage-source')],
				messageValues: [usageSource ?? ''],
			}
		),
		...toUsageFinding(
			'usageSource',
			'usageDefinition',
			hasUsageSource &&
				!isConvertible(byteUnits, usageSourceUnit || unit, unit)
				? [
						toUsageDefinitionRecord(usageDefinition, {
							...getUsageSourceUnitGuidance(usageKind, context),
							detail: formatInspectorText('x-is-x-and-x-is-x', [
								unitFieldLabels[0],
								usageSourceUnit ?? '',
								unitFieldLabels[1],
								unit ?? '',
							]),
						}),
					]
				: [],
			'the-usage-source-unit-does-not-convert-to-the-unit',
			'danger',
			{
				fixValues: [...unitFieldLabels, byteUnits.join(', ')],
				messageValues: unitFieldLabels,
			}
		),
	];
}

export default getUsageSourceFindings;
