/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import {useMemo} from 'react';
import {useNavigate} from 'react-router';
import Page, {PageRenderer} from '~/components/Page/Page';
import RowActionsMenu from '~/components/RowActionsMenu/RowActionsMenu';
import i18n from '~/i18n';
import InspectorFindings from '~/pages/Admin/ProductInspector/components/InspectorFindings/InspectorFindings';
import {getFlaggedIds} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import InspectorStats from '~/pages/Admin/components/InspectorStats/InspectorStats';
import InspectorTable from '~/pages/Admin/components/InspectorTable/InspectorTable';

import GenerateOverageOrdersModal from './components/GenerateOverageOrdersModal/GenerateOverageOrdersModal';
import GenerateOverageOrdersResult from './components/GenerateOverageOrdersResult/GenerateOverageOrdersResult';
import UsageSetupStatus from './components/UsageSetupStatus/UsageSetupStatus';
import useGenerateOverageOrders from './hooks/useGenerateOverageOrders';
import useUsageInspection from './hooks/useUsageInspection';
import getUsageKindColumns from './utils/getUsageKindColumns';
import {
	USAGE_COLLECTION_LABELS,
	generatesUsageReports,
	getUsageInspectorPath,
} from './utils/usageInspectorUtils';

import type {UsageAudit} from './utils/buildUsageAudit';
import type {UsageKindRow} from './utils/getUsageKindColumns';

function UsageInspectorContent({
	usageAudit: {
		entitlementsByUsageDefinitionId,
		incompleteCollections,
		processSteps,
		reportFindings,
		setupFindings,
		usageKinds,
		usageReports,
		waitingUsageReportsByUsageDefinitionId,
	},
}: {
	usageAudit: UsageAudit;
}) {
	const navigate = useNavigate();

	const usageKindRows = useMemo(
		() =>
			usageKinds
				.map(
					(usageKind): UsageKindRow => ({
						...usageKind.usageDefinition,
						usageKind,
					})
				)
				.sort((usageKindRow1, usageKindRow2) =>
					(usageKindRow1.externalReferenceCode ?? '').localeCompare(
						usageKindRow2.externalReferenceCode ?? ''
					)
				),
		[usageKinds]
	);

	const waitingUsageReportCounts = useMemo(
		() =>
			new Map(
				[...waitingUsageReportsByUsageDefinitionId].map(
					([usageDefinitionId, waitingUsageReports]) => [
						usageDefinitionId,
						waitingUsageReports.length,
					]
				)
			),
		[waitingUsageReportsByUsageDefinitionId]
	);

	const columns = useMemo(
		() =>
			getUsageKindColumns(
				processSteps,
				setupFindings,
				reportFindings,
				waitingUsageReportCounts
			),
		[processSteps, reportFindings, setupFindings, waitingUsageReportCounts]
	);

	const setupProblemIds = useMemo(
		() => getFlaggedIds(setupFindings),
		[setupFindings]
	);

	const flaggedIds = useMemo(
		() => new Set([...setupProblemIds, ...getFlaggedIds(reportFindings)]),
		[reportFindings, setupProblemIds]
	);

	const usageKindRowsWithSetupProblems = usageKindRows.filter(({id}) =>
		setupProblemIds.has(id)
	);

	const waitingUsageReportCount = [
		...waitingUsageReportCounts.values(),
	].reduce((total, count) => total + count, 0);

	return (
		<>
			<InspectorStats
				stats={[
					{label: 'usage-definitions', value: usageKinds.length},
					{
						label: 'generates-reports',
						value: usageKinds.filter(({usageDefinition}) =>
							generatesUsageReports(usageDefinition)
						).length,
					},
					{
						label: 'usage-definitions-with-setup-problems',
						severity: setupProblemIds.size ? 'warning' : undefined,
						value: setupProblemIds.size,
					},
					{
						label: 'reports-with-no-order',
						severity: usageReports.error
							? 'danger'
							: waitingUsageReportCount
								? 'warning'
								: undefined,
						value: usageReports.error
							? undefined
							: waitingUsageReportCount,
					},
				]}
			/>

			<InspectorTable
				bare
				columns={columns}
				defaultPageSize={20}
				entries={usageKindRows}
				error={usageReports.error}
				flaggedIds={flaggedIds}
				getRowActions={({externalReferenceCode}) => [
					{
						label: 'view-details' as const,
						onClick: () =>
							navigate(
								getUsageInspectorPath(externalReferenceCode)
							),
					},
				]}
				id="usage-inspector-usage-definitions"
				notice={
					usageReports.truncated && (
						<ClayAlert displayType="warning">
							{i18n.sub(
								'only-x-of-x-usage-reports-could-be-loaded',
								[
									String(usageReports.items.length),
									String(usageReports.totalCount),
								]
							)}
						</ClayAlert>
					)
				}
				title={i18n.translate('usage-definitions')}
			/>

			<h3 className="mb-1 mt-4">{i18n.translate('setup-problems')}</h3>

			<p className="text-secondary">
				{i18n.translate(
					'these-problems-stop-or-change-the-next-usage-reports-and-overage-orders'
				)}
			</p>

			<UsageSetupStatus
				entitlementsByUsageDefinitionId={
					entitlementsByUsageDefinitionId
				}
				hasSetupProblems={Boolean(
					usageKindRowsWithSetupProblems.length
				)}
				incompleteCollections={incompleteCollections}
				usageDefinitions={usageKindRows}
			/>

			{usageKindRowsWithSetupProblems.map(
				({externalReferenceCode, id}) => (
					<InspectorFindings
						collectionLabels={USAGE_COLLECTION_LABELS}
						emptyMessage="no-setup-findings-for-this-usage-definition"
						findings={setupFindings.get(id) ?? []}
						key={id}
						onSelect={() =>
							navigate(
								getUsageInspectorPath(externalReferenceCode)
							)
						}
						title={i18n.sub(
							'setup-findings-of-x',
							externalReferenceCode ?? ''
						)}
					/>
				)
			)}
		</>
	);
}

export default function UsageInspector() {
	const {error, isLoading, reload, usageAudit} = useUsageInspection();

	const overageOrders = useGenerateOverageOrders(reload);

	return (
		<Page
			description={i18n.translate(
				'find-the-setup-problems-of-each-usage-report-and-its-overage-order'
			)}
			rightButton={
				<RowActionsMenu
					actions={[
						{
							disabled: overageOrders.saving,
							label: 'generate-overage-orders',
							onClick: overageOrders.startConfirmation,
						},
					]}
				/>
			}
			title={i18n.translate('usage-inspector')}
		>
			<div className="account-inspector">
				<GenerateOverageOrdersResult
					onClose={overageOrders.clearOutcome}
					outcome={overageOrders.outcome}
				/>

				<PageRenderer error={error} isLoading={isLoading}>
					{usageAudit && (
						<UsageInspectorContent
							key={usageAudit.loadedAt}
							usageAudit={usageAudit}
						/>
					)}
				</PageRenderer>

				<GenerateOverageOrdersModal
					onCancel={overageOrders.cancelConfirmation}
					onConfirm={overageOrders.confirm}
					saving={overageOrders.saving}
					visible={overageOrders.confirming}
				/>
			</div>
		</Page>
	);
}
