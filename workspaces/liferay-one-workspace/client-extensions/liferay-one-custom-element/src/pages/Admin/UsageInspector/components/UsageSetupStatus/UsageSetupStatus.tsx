/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import i18n from '~/i18n';

import IncompleteCollectionAlerts from '../IncompleteCollectionAlerts/IncompleteCollectionAlerts';

import type {
	IncompleteUsageCollection,
	InspectedUsageDefinition,
	UsageEntitlementInspection,
} from '~/types/usageInspection';

type UsageSetupStatusProps = {
	entitlementsByUsageDefinitionId: UsageEntitlementInspection['entitlementsByUsageDefinitionId'];
	hasSetupProblems: boolean;
	incompleteCollections: IncompleteUsageCollection[];
	usageDefinitions: InspectedUsageDefinition[];
};

export default function UsageSetupStatus({
	entitlementsByUsageDefinitionId,
	hasSetupProblems,
	incompleteCollections,
	usageDefinitions,
}: UsageSetupStatusProps) {
	const incompleteUsageDefinitions = usageDefinitions.filter(({id}) => {
		const entitlements = entitlementsByUsageDefinitionId[id];

		return entitlements?.error || entitlements?.truncated;
	});

	if (!incompleteCollections.length && !incompleteUsageDefinitions.length) {
		return hasSetupProblems ? null : (
			<ClayAlert displayType="success">
				{i18n.translate('no-usage-definition-has-a-setup-problem')}
			</ClayAlert>
		);
	}

	return (
		<>
			<IncompleteCollectionAlerts collections={incompleteCollections} />

			{incompleteUsageDefinitions.map(({externalReferenceCode, id}) => {
				const {error, items, totalCount} =
					entitlementsByUsageDefinitionId[id];

				return error ? (
					<ClayAlert
						displayType="danger"
						key={id}
						title={i18n.sub(
							'unable-to-load-the-allotment-entitlements-of-x',
							externalReferenceCode ?? ''
						)}
					>
						{error}

						<div>
							{i18n.translate(
								'the-checks-of-these-allotment-entitlements-did-not-run'
							)}
						</div>
					</ClayAlert>
				) : (
					<ClayAlert displayType="warning" key={id}>
						{i18n.sub(
							'only-x-of-x-allotment-entitlements-of-x-could-be-loaded',
							[
								String(items.length),
								String(totalCount),
								externalReferenceCode ?? '',
							]
						)}
					</ClayAlert>
				);
			})}
		</>
	);
}
