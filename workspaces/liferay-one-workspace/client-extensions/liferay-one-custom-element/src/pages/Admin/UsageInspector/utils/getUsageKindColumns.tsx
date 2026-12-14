/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Link} from 'react-router';
import FindingsLabel from '~/pages/Admin/ProductInspector/components/FindingsLabel/FindingsLabel';

import UsageProcessSummary from '../components/UsageProcessSummary/UsageProcessSummary';
import {
	generatesUsageReports,
	getUsageInspectorPath,
} from './usageInspectorUtils';

import type {InspectorTableColumn} from '~/pages/Admin/components/InspectorTable/InspectorTable';
import type {
	InspectedUsageDefinition,
	UsageFinding,
	UsageKind,
	UsageProcessStep,
} from '~/types/usageInspection';

export type UsageKindRow = InspectedUsageDefinition & {usageKind: UsageKind};

function getUsageKindColumns(
	processSteps: Map<number, UsageProcessStep[]>,
	setupFindings: Map<number, UsageFinding[]>,
	reportFindings: Map<number, UsageFinding[]>,
	waitingUsageReportCounts: Map<number, number>
): InspectorTableColumn<UsageKindRow>[] {
	return [
		{
			label: 'usage-definition',
			render: ({externalReferenceCode}) => (
				<Link to={getUsageInspectorPath(externalReferenceCode)}>
					<b>{externalReferenceCode}</b>
				</Link>
			),
			sortable: true,
			value: ({externalReferenceCode}) => externalReferenceCode,
		},
		{
			label: 'process',
			render: ({id}) => (
				<UsageProcessSummary steps={processSteps.get(id) ?? []} />
			),
			value: ({id}) =>
				(processSteps.get(id) ?? [])
					.map(({status}) => status)
					.join(' '),
		},
		{
			label: 'generates-reports',
			sortable: true,
			value: (usageDefinition) => generatesUsageReports(usageDefinition),
		},
		{
			label: 'usage-source',
			sortable: true,
			value: ({usageSource}) => usageSource,
		},
		{
			hidden: true,
			label: 'usage-source-metric-key',
			sortable: true,
			value: ({usageSourceMetricKey}) => usageSourceMetricKey,
		},
		{label: 'unit', sortable: true, value: ({unit}) => unit},
		{
			label: 'overage-bucket-size',
			sortable: true,
			value: ({overageBucketSize}) => overageBucketSize,
		},
		{
			label: 'entitlement-definitions',
			sortable: true,
			value: ({usageKind}) => usageKind.entitlementDefinitions.length,
		},
		{
			label: 'skus',
			sortable: true,
			value: ({usageKind}) => usageKind.skuRows.length,
		},
		{
			label: 'reports-with-no-order',
			sortable: true,
			value: ({id}) => waitingUsageReportCounts.get(id) ?? 0,
		},
		{
			label: 'setup-findings',
			render: ({id}) => (
				<FindingsLabel findings={setupFindings.get(id) ?? []} />
			),
			sortable: true,
			value: ({id}) => setupFindings.get(id)?.length ?? 0,
		},
		{
			label: 'report-findings',
			render: ({id}) => (
				<FindingsLabel findings={reportFindings.get(id) ?? []} />
			),
			sortable: true,
			value: ({id}) => reportFindings.get(id)?.length ?? 0,
		},
	];
}

export default getUsageKindColumns;
