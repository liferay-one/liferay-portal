/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useCallback, useState} from 'react';
import UsageReports from '~/services/spring-boot/UsageReports';

import type FetcherError from '~/services/fetcher/FetcherError';

export type GenerateOverageOrdersOutcome = {
	errorDetail?: string;
	failed: boolean;
	inProgress: boolean;
	reloadErrorDetail?: string;
	reloadFailed?: boolean;
	yearMonth?: string;
};

const STATUS_CONFLICT = 409;

export default function useGenerateOverageOrders(
	reload: () => Promise<unknown>
) {
	const [confirming, setConfirming] = useState(false);
	const [outcome, setOutcome] = useState<GenerateOverageOrdersOutcome | null>(
		null
	);
	const [saving, setSaving] = useState(false);

	const confirm = useCallback(async () => {
		setOutcome(null);
		setSaving(true);

		try {
			const {yearMonth} = await UsageReports.generateOverageOrders();

			setOutcome({failed: false, inProgress: false, yearMonth});
		}
		catch (error) {
			const {info, status} = (error ?? {}) as FetcherError;

			setOutcome({
				errorDetail: info?.detail ?? info?.title,
				failed: true,
				inProgress: status === STATUS_CONFLICT,
			});
		}

		setConfirming(false);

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
	}, [reload]);

	return {
		cancelConfirmation: () => setConfirming(false),
		clearOutcome: () => setOutcome(null),
		confirm,
		confirming,
		outcome,
		saving,
		startConfirmation: () => setConfirming(true),
	};
}
