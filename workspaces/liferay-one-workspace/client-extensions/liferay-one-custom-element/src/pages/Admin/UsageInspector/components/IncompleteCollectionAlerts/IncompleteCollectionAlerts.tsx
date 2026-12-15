/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import i18n from '~/i18n';

import type {IncompleteUsageCollection} from '~/types/usageInspection';

type IncompleteCollectionAlertsProps = {
	collections: IncompleteUsageCollection[];
};

export default function IncompleteCollectionAlerts({
	collections,
}: IncompleteCollectionAlertsProps) {
	return (
		<>
			{collections.map(({error, label, loadedCount, totalCount}) =>
				error ? (
					<ClayAlert
						displayType="danger"
						key={label}
						title={i18n.sub('unable-to-load-x', label)}
					>
						{error}

						<div>
							{i18n.translate(
								'the-checks-that-use-these-records-did-not-run'
							)}
						</div>
					</ClayAlert>
				) : (
					<ClayAlert
						displayType="warning"
						key={label}
						title={i18n.translate(label)}
					>
						{i18n.sub('only-x-of-x-records-could-be-loaded', [
							String(loadedCount),
							String(totalCount),
						])}
					</ClayAlert>
				)
			)}
		</>
	);
}
