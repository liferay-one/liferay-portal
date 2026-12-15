/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayLabel from '@clayui/label';
import {useMemo} from 'react';
import {useParams} from 'react-router';
import BackLink from '~/components/BackLink/BackLink';
import DetailTable from '~/components/DetailTable/DetailTable';
import EmptyState from '~/components/EmptyState/EmptyState';
import {PageRenderer} from '~/components/Page/Page';
import RowActionsMenu from '~/components/RowActionsMenu/RowActionsMenu';
import i18n from '~/i18n';
import InspectorSection from '~/pages/Admin/AccountInspector/AccountInspectorDetail/components/InspectorSection/InspectorSection';
import {formatInspectedValue} from '~/pages/Admin/AccountInspector/AccountInspectorDetail/utils/inspectorFilterUtils';
import InspectorFindings from '~/pages/Admin/ProductInspector/components/InspectorFindings/InspectorFindings';
import InspectorJSON from '~/pages/Admin/ProductInspector/components/InspectorJSON/InspectorJSON';
import {
	getFlaggedIdsByCollection,
	scrollToSection,
} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import InspectorTable from '~/pages/Admin/components/InspectorTable/InspectorTable';

import GenerateOverageOrdersModal from '../components/GenerateOverageOrdersModal/GenerateOverageOrdersModal';
import GenerateOverageOrdersResult from '../components/GenerateOverageOrdersResult/GenerateOverageOrdersResult';
import IncompleteCollectionAlerts from '../components/IncompleteCollectionAlerts/IncompleteCollectionAlerts';
import RecalculateOverageResult from '../components/RecalculateOverageResult/RecalculateOverageResult';
import UsageProcess from '../components/UsageProcess/UsageProcess';
import useGenerateOverageOrders from '../hooks/useGenerateOverageOrders';
import useRecalculateOverage from '../hooks/useRecalculateOverage';
import useUsageInspection from '../hooks/useUsageInspection';
import {
	USAGE_ENTITLEMENT_COLUMNS,
	USAGE_REPORT_COLUMNS,
	USAGE_SKU_COLUMNS,
} from '../utils/usageInspectorColumnsConstants';
import {
	USAGE_COLLECTION_LABELS,
	generatesUsageReports,
} from '../utils/usageInspectorUtils';

import type {RowAction} from '~/components/RowActionsMenu/RowActionsMenu';
import type {Word} from '~/i18n';
import type {
	InspectedUsageDefinition,
	InspectedUsageReport,
	UsageCollectionKey,
	UsageKind,
} from '~/types/usageInspection';

import type {UsageAudit} from '../utils/buildUsageAudit';

const NO_FLAGGED_IDS = new Set<number | string>();

const SECTION_ID_PREFIX = 'usage-inspector';

const USAGE_DEFINITION_FIELDS: [Word, keyof InspectedUsageDefinition][] = [
	['id', 'id'],
	['external-reference-code', 'externalReferenceCode'],
	['unit', 'unit'],
	['aggregation-type', 'aggregationType'],
	['period', 'period'],
	['overage-bucket-size', 'overageBucketSize'],
	['usage-source', 'usageSource'],
	['usage-source-metric-key', 'usageSourceMetricKey'],
	['usage-source-unit', 'usageSourceUnit'],
];

function getSectionId(collection: UsageCollectionKey) {
	return `${SECTION_ID_PREFIX}-${
		collection === 'entitlementDefinitions' ? 'skus' : collection
	}`;
}

function UsageInspectorDetailContent({
	getUsageReportRowActions,
	usageAudit: {
		entitlementRows,
		entitlementsByUsageDefinitionId,
		incompleteCollections,
		processSteps,
		reportFindings,
		setupFindings,
		usageReports,
		waitingUsageReportsByUsageDefinitionId,
	},
	usageKind: {skuRows, usageDefinition},
}: {
	getUsageReportRowActions: (
		usageReport: InspectedUsageReport
	) => RowAction[];
	usageAudit: UsageAudit;
	usageKind: UsageKind;
}) {
	const usageDefinitionFindings = useMemo(
		() => setupFindings.get(usageDefinition.id) ?? [],
		[setupFindings, usageDefinition.id]
	);

	const usageReportFindings = reportFindings.get(usageDefinition.id) ?? [];

	const flaggedSKURowIds = useMemo(() => {
		const flaggedIds = getFlaggedIdsByCollection(usageDefinitionFindings);

		const flaggedEntitlementDefinitionIds =
			flaggedIds.get('entitlementDefinitions') ?? new Set();
		const flaggedSKUs = flaggedIds.get('skus') ?? new Set();

		return new Set<number | string>(
			skuRows
				.filter(
					({entitlementDefinition, skuExternalReferenceCode}) =>
						flaggedEntitlementDefinitionIds.has(
							entitlementDefinition.id
						) ||
						flaggedSKUs.has(skuExternalReferenceCode) ||
						flaggedSKUs.has(
							entitlementDefinition.overageSkuExternalReferenceCode ??
								''
						)
				)
				.map(({id}) => id)
		);
	}, [skuRows, usageDefinitionFindings]);

	const usageEntitlements =
		entitlementsByUsageDefinitionId[usageDefinition.id];

	const waitingUsageReports =
		waitingUsageReportsByUsageDefinitionId.get(usageDefinition.id) ?? [];

	const flaggedUsageReportIds =
		getFlaggedIdsByCollection(usageReportFindings).get('usageReports') ??
		new Set();

	const hasUsageSource = generatesUsageReports(usageDefinition);

	return (
		<>
			<div className="mb-4">
				<h2 className="mb-1">
					{usageDefinition.externalReferenceCode}
				</h2>

				<ClayLabel
					displayType={hasUsageSource ? 'success' : 'secondary'}
				>
					{i18n.translate(
						hasUsageSource
							? 'generates-reports'
							: 'generates-no-reports'
					)}
				</ClayLabel>
			</div>

			<IncompleteCollectionAlerts collections={incompleteCollections} />

			<UsageProcess steps={processSteps.get(usageDefinition.id) ?? []} />

			<InspectorFindings
				collectionLabels={USAGE_COLLECTION_LABELS}
				emptyMessage="no-setup-findings-for-this-usage-definition"
				findings={usageDefinitionFindings}
				onSelect={(collection) =>
					scrollToSection(getSectionId(collection))
				}
				title={i18n.translate('setup-findings')}
			/>

			<InspectorFindings
				collectionLabels={USAGE_COLLECTION_LABELS}
				emptyMessage="no-report-findings-for-this-usage-definition"
				findings={usageReportFindings}
				onSelect={(collection) =>
					scrollToSection(getSectionId(collection))
				}
				title={i18n.translate('report-findings')}
			/>

			<InspectorSection
				defaultExpanded
				id={getSectionId('usageDefinition')}
				title={i18n.translate('usage-definition')}
			>
				<InspectorJSON record={usageDefinition} />

				<DetailTable
					columns={2}
					items={USAGE_DEFINITION_FIELDS.map(
						([label, fieldName]) => ({
							title: i18n.translate(label),
							value: formatInspectedValue(
								usageDefinition[fieldName]
							),
						})
					)}
				/>
			</InspectorSection>

			<InspectorTable
				columns={USAGE_SKU_COLUMNS}
				defaultExpanded
				entries={skuRows}
				flaggedIds={flaggedSKURowIds}
				id={getSectionId('skus')}
				title={i18n.translate('entitlement-definitions-and-skus')}
			/>

			<InspectorTable
				columns={USAGE_ENTITLEMENT_COLUMNS}
				entries={entitlementRows.get(usageDefinition.id) ?? []}
				error={usageEntitlements?.error}
				flaggedIds={
					getFlaggedIdsByCollection(usageDefinitionFindings).get(
						'entitlements'
					) ?? NO_FLAGGED_IDS
				}
				id={getSectionId('entitlements')}
				title={i18n.translate('allotment-entitlements')}
				truncated={usageEntitlements?.truncated}
			/>

			<InspectorTable
				columns={USAGE_REPORT_COLUMNS}
				defaultExpanded
				entries={waitingUsageReports}
				error={usageReports.error}
				flaggedIds={flaggedUsageReportIds}
				getRowActions={getUsageReportRowActions}
				id={getSectionId('usageReports')}
				title={i18n.translate(
					'usage-reports-with-overage-and-no-order'
				)}
				truncated={usageReports.truncated}
			/>
		</>
	);
}

export default function UsageInspectorDetail() {
	const {externalReferenceCode} = useParams();

	const {error, isLoading, reload, usageAudit} = useUsageInspection();

	const overageOrders = useGenerateOverageOrders(reload);

	const {clearOutcome, getRowActions, outcome, saving} =
		useRecalculateOverage(reload);

	const usageKind = usageAudit?.usageKinds.find(
		({usageDefinition}) =>
			usageDefinition.externalReferenceCode === externalReferenceCode
	);

	return (
		<div className="account-inspector w-100">
			<div className="align-items-center d-flex justify-content-between mb-4">
				<BackLink path="/usage-inspector">
					{i18n.translate('back-to-usage-definitions')}
				</BackLink>

				<RowActionsMenu
					actions={[
						{
							disabled: saving || overageOrders.saving,
							label: 'generate-overage-orders',
							onClick: overageOrders.startConfirmation,
						},
					]}
				/>
			</div>

			<GenerateOverageOrdersResult
				onClose={overageOrders.clearOutcome}
				outcome={overageOrders.outcome}
			/>

			<RecalculateOverageResult
				onClose={clearOutcome}
				outcome={outcome}
			/>

			<PageRenderer error={error} isLoading={isLoading}>
				{usageAudit && !usageKind && (
					<EmptyState
						description={i18n.translate(
							'the-usage-definition-was-not-found'
						)}
						title={i18n.translate('no-results-found')}
						type="EMPTY_SEARCH"
					/>
				)}

				{usageAudit && usageKind && (
					<UsageInspectorDetailContent
						getUsageReportRowActions={getRowActions}
						key={`${usageAudit.loadedAt}-${usageKind.usageDefinition.id}`}
						usageAudit={usageAudit}
						usageKind={usageKind}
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
	);
}
