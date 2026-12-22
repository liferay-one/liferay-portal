/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import ReloadErrorAlert from '../ReloadErrorAlert/ReloadErrorAlert';

import type {GenerateOverageOrdersOutcome} from '../../hooks/useGenerateOverageOrders';

type GenerateOverageOrdersResultProps = {
	onClose: () => void;
	outcome: GenerateOverageOrdersOutcome | null;
};

export default function GenerateOverageOrdersResult({
	onClose,
	outcome,
}: GenerateOverageOrdersResultProps) {
	if (!outcome) {
		return null;
	}

	const {errorDetail, failed, inProgress, yearMonth} = outcome;

	const reloadErrorAlert = (
		<ReloadErrorAlert
			errorDetail={outcome.reloadErrorDetail}
			visible={outcome.reloadFailed}
		/>
	);

	if (failed) {
		return (
			<>
				<ClayAlert
					displayType={inProgress ? 'warning' : 'danger'}
					onClose={onClose}
					title={i18n.translate(
						inProgress
							? 'another-generation-of-overage-orders-is-in-progress'
							: 'unable-to-generate-the-overage-orders'
					)}
				>
					{errorDetail ??
						i18n.translate('an-unexpected-error-occurred')}
				</ClayAlert>

				{reloadErrorAlert}
			</>
		);
	}

	return (
		<>
			<ClayAlert
				displayType="success"
				onClose={onClose}
				title={formatInspectorText(
					'the-sidecar-generated-the-overage-orders-that-are-due-for-x-and-earlier',
					[yearMonth ?? '']
				)}
			>
				{i18n.translate(
					'a-usage-report-that-stays-on-this-page-has-no-order'
				)}
			</ClayAlert>

			{reloadErrorAlert}
		</>
	);
}
