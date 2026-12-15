/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useCallback, useState} from 'react';
import UsageReports from '~/services/spring-boot/UsageReports';

import type {RowAction} from '~/components/RowActionsMenu/RowActionsMenu';
import type FetcherError from '~/services/fetcher/FetcherError';
import type {
	InspectedUsageReport,
	UsageReportOverageRecalculation,
} from '~/types/usageInspection';

export type RecalculateOverageOutcome = {
	errorDetail?: string;
	externalReferenceCode: string;
	failed: boolean;
	recalculation?: UsageReportOverageRecalculation;
	reloadErrorDetail?: string;
	reloadFailed?: boolean;
};

export default function useRecalculateOverage(reload: () => Promise<unknown>) {
	const [outcome, setOutcome] = useState<RecalculateOverageOutcome | null>(
		null
	);
	const [saving, setSaving] = useState(false);

	const recalculateOverage = useCallback(
		async ({externalReferenceCode = ''}: InspectedUsageReport) => {
			setOutcome(null);
			setSaving(true);

			try {
				const recalculation = await UsageReports.recalculateOverage(
					externalReferenceCode
				);

				setOutcome({
					externalReferenceCode,
					failed: false,
					recalculation,
				});
			}
			catch (error) {
				const info = (error as FetcherError)?.info;

				setOutcome({
					errorDetail: info?.detail ?? info?.title,
					externalReferenceCode,
					failed: true,
				});
			}

			try {
				await reload();
			}
			catch (error) {
				const info = (error as FetcherError)?.info;

				setOutcome(
					(previousOutcome) =>
						previousOutcome && {
							...previousOutcome,
							reloadErrorDetail: info?.detail ?? info?.title,
							reloadFailed: true,
						}
				);
			}
			finally {
				setSaving(false);
			}
		},
		[reload]
	);

	const getRowActions = useCallback(
		(usageReport: InspectedUsageReport): RowAction[] => {
			if (
				Number(usageReport.commerceOrderId) ||
				!usageReport.externalReferenceCode
			) {
				return [];
			}

			return [
				{
					disabled: saving,
					label: 'recalculate-overage',
					onClick: () => recalculateOverage(usageReport),
				},
			];
		},
		[recalculateOverage, saving]
	);

	return {
		clearOutcome: () => setOutcome(null),
		getRowActions,
		outcome,
		saving,
	};
}
