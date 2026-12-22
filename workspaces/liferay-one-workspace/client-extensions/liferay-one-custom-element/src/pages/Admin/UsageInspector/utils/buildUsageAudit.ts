/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {sortFindings} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import isWaitingForOverageOrder from '~/utils/isWaitingForOverageOrder';

import getAllotmentEntitlementRows from './getAllotmentEntitlementRows';
import getOverageOrderFindings from './getOverageOrderFindings';
import getUsageDefinitionFindings from './getUsageDefinitionFindings';
import getUsageProcessSteps from './getUsageProcessSteps';
import getUsageReportFindings from './getUsageReportFindings';
import {
	buildOverageOrderIndex,
	getEarliestOrderDate,
	isOverageOrderDue,
} from './overageOrderUtils';
import {buildUsageKinds} from './usageInspectorUtils';

import type {Word} from '~/i18n';
import type {CatalogIndex} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import type {InspectedCollection} from '~/types/accountInspection';
import type {ProductCatalogInspection} from '~/types/productInspection';
import type {
	IncompleteUsageCollection,
	InspectedUsageDefinition,
	UsageEntitlementInspection,
	UsageEntitlementRow,
	UsageFinding,
	UsageOverageOrderInspection,
	UsageProcessStep,
	UsageReportInspection,
	WaitingUsageReport,
} from '~/types/usageInspection';

export type UsageAudit = ReturnType<typeof buildUsageAudit>;

function buildUsageAudit(
	{
		entitlementDefinitions,
		products,
		specifications,
		usageDefinitions,
	}: ProductCatalogInspection,
	index: CatalogIndex,
	{
		accountCurrencyInspection,
		loadedAt,
		settings,
		usageReports,
	}: UsageReportInspection,
	entitlementInspection?: UsageEntitlementInspection,
	overageOrderInspection?: UsageOverageOrderInspection
) {
	const overageOrders = overageOrderInspection?.overageOrders;

	const inspectedCollections: [Word, InspectedCollection<unknown>?][] = [
		['entitlement-definitions', entitlementDefinitions],
		['overage-orders', overageOrders],
		['products', products],
		['specifications', specifications],
		['usage-definitions', usageDefinitions],
	];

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
		overageOrderIndex:
			overageOrderInspection &&
			buildOverageOrderIndex(overageOrderInspection),
		settings,
		usageKinds,
	};

	const {quarterlyOrderDayOfMonth} = settings;

	const waitingUsageReports = usageReports.items
		.filter(isWaitingForOverageOrder)
		.map(
			(usageReport): WaitingUsageReport => ({
				...usageReport,
				earliestOrderDate: getEarliestOrderDate(
					quarterlyOrderDayOfMonth,
					usageReport
				),
			})
		);

	const waitingUsageReportsByUsageDefinitionId = new Map<
		number,
		WaitingUsageReport[]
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
			sortFindings([
				...getUsageReportFindings(
					usageKind,
					context,
					setupFindings.get(usageKind.usageDefinition.id) ?? [],
					waitingUsageReportsByUsageDefinitionId.get(
						usageKind.usageDefinition.id
					) ?? [],
					waitingUsageReports,
					accountCurrencyInspection
				),
				...getOverageOrderFindings(
					context,
					waitingUsageReportsByUsageDefinitionId.get(
						usageKind.usageDefinition.id
					) ?? [],
					waitingUsageReports
				),
			]),
		])
	);

	return {
		dueUsageReportCounts: new Map(
			[...waitingUsageReportsByUsageDefinitionId].map(
				([usageDefinitionId, usageReportsOfUsageDefinition]) => [
					usageDefinitionId,
					usageReportsOfUsageDefinition.filter((usageReport) =>
						isOverageOrderDue(
							loadedAt,
							quarterlyOrderDayOfMonth,
							usageReport
						)
					).length,
				]
			)
		),
		entitlementRows: new Map<number, UsageEntitlementRow[]>(
			usageKinds.map((usageKind) => [
				usageKind.usageDefinition.id,
				getAllotmentEntitlementRows(usageKind, context),
			])
		),
		entitlementsByUsageDefinitionId:
			entitlementInspection?.entitlementsByUsageDefinitionId ?? {},
		incompleteCollections: inspectedCollections.flatMap(
			([label, collection]): IncompleteUsageCollection[] =>
				collection?.error || collection?.truncated
					? [
							{
								error: collection.error,
								label,
								loadedCount: collection.items.length,
								totalCount: collection.totalCount,
							},
						]
					: []
		),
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
