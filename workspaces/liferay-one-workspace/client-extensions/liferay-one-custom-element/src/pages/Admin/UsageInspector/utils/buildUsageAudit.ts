/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {sortFindings} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import {isWaitingForOverageOrder} from '~/services/queries/usageReportInspectionQuery';

import getAllotmentEntitlementRows from './getAllotmentEntitlementRows';
import getUsageDefinitionFindings from './getUsageDefinitionFindings';
import getUsageProcessSteps from './getUsageProcessSteps';
import getUsageReportFindings from './getUsageReportFindings';
import {buildUsageKinds} from './usageInspectorUtils';

import type {CatalogIndex} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import type {ProductCatalogInspection} from '~/types/productInspection';
import type {
	InspectedUsageDefinition,
	InspectedUsageReport,
	UsageEntitlementInspection,
	UsageEntitlementRow,
	UsageFinding,
	UsageProcessStep,
	UsageReportInspection,
} from '~/types/usageInspection';

export type UsageAudit = ReturnType<typeof buildUsageAudit>;

function buildUsageAudit(
	{entitlementDefinitions, usageDefinitions}: ProductCatalogInspection,
	index: CatalogIndex,
	{
		accountExternalReferenceCodesWithoutCurrency,
		settings,
		usageReports,
	}: UsageReportInspection,
	entitlementInspection?: UsageEntitlementInspection
) {
	const usageKinds = buildUsageKinds(
		usageDefinitions.items as InspectedUsageDefinition[],
		entitlementDefinitions.items,
		index,
		settings
	);

	const context = {
		entitlementsByUsageDefinitionId:
			entitlementInspection?.entitlementsByUsageDefinitionId,
		index,
		settings,
		usageKinds,
	};

	const waitingUsageReports = usageReports.items.filter(
		isWaitingForOverageOrder
	);

	const waitingUsageReportsByUsageDefinitionId = new Map<
		number,
		InspectedUsageReport[]
	>();

	for (const usageReport of waitingUsageReports) {
		const usageDefinitionId =
			usageReport.r_usageDefinitionToUsageReport_c_usageDefinitionId ?? 0;

		waitingUsageReportsByUsageDefinitionId.set(usageDefinitionId, [
			...(waitingUsageReportsByUsageDefinitionId.get(usageDefinitionId) ??
				[]),
			usageReport,
		]);
	}

	const setupFindings = new Map<number, UsageFinding[]>(
		usageKinds.map((usageKind) => [
			usageKind.usageDefinition.id,
			sortFindings(getUsageDefinitionFindings(usageKind, context)),
		])
	);

	const reportFindings = new Map<number, UsageFinding[]>(
		usageKinds.map((usageKind) => [
			usageKind.usageDefinition.id,
			sortFindings(
				getUsageReportFindings(
					usageKind,
					context,
					setupFindings.get(usageKind.usageDefinition.id) ?? [],
					waitingUsageReportsByUsageDefinitionId.get(
						usageKind.usageDefinition.id
					) ?? [],
					waitingUsageReports,
					accountExternalReferenceCodesWithoutCurrency
				)
			),
		])
	);

	return {
		entitlementRows: new Map<number, UsageEntitlementRow[]>(
			usageKinds.map((usageKind) => [
				usageKind.usageDefinition.id,
				getAllotmentEntitlementRows(usageKind, context),
			])
		),
		entitlementsByUsageDefinitionId:
			entitlementInspection?.entitlementsByUsageDefinitionId ?? {},
		processSteps: new Map<number, UsageProcessStep[]>(
			usageKinds.map((usageKind) => {
				const {id} = usageKind.usageDefinition;

				return [
					id,
					getUsageProcessSteps(
						usageKind,
						context,
						[
							...(setupFindings.get(id) ?? []),
							...(reportFindings.get(id) ?? []),
						],
						waitingUsageReportsByUsageDefinitionId.get(id)
							?.length ?? 0
					),
				];
			})
		),
		reportFindings,
		settings,
		setupFindings,
		usageKinds,
		usageReports,
		waitingUsageReportsByUsageDefinitionId,
	};
}

export default buildUsageAudit;
