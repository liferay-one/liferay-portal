/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import i18n from '~/i18n';
import {formatInspectedValue} from '~/pages/Admin/AccountInspector/AccountInspectorDetail/utils/inspectorFilterUtils';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import {formatDecimal} from '../../utils/usageInspectorUtils';
import ReloadErrorAlert from '../ReloadErrorAlert/ReloadErrorAlert';

import type {Word} from '~/i18n';

import type {RecalculateOverageOutcome} from '../../hooks/useRecalculateOverage';

type RecalculateOverageResultProps = {
	onClose: () => void;
	outcome: RecalculateOverageOutcome | null;
};

export default function RecalculateOverageResult({
	onClose,
	outcome,
}: RecalculateOverageResultProps) {
	if (!outcome) {
		return null;
	}

	const {errorDetail, externalReferenceCode, recalculation} = outcome;

	const reloadErrorAlert = (
		<ReloadErrorAlert
			errorDetail={outcome.reloadErrorDetail}
			visible={outcome.reloadFailed}
		/>
	);

	if (!recalculation) {
		return (
			<>
				<ClayAlert
					displayType="danger"
					onClose={onClose}
					title={formatInspectorText(
						'unable-to-recalculate-the-overage-of-usage-report-x',
						[externalReferenceCode]
					)}
				>
					{errorDetail ??
						i18n.translate('an-unexpected-error-occurred')}
				</ClayAlert>

				{reloadErrorAlert}
			</>
		);
	}

	const hasOveragePricing = Boolean(recalculation.skuExternalReferenceCode);

	const values: [Word, unknown][] = [
		['overage-sku', recalculation.skuExternalReferenceCode],
		['overage-sku-quantity', recalculation.overageSkuQuantity],
		[
			'overage-amount',
			typeof recalculation.overageAmount === 'number'
				? formatDecimal(recalculation.overageAmount)
				: recalculation.overageAmount,
		],
	];

	return (
		<>
			<ClayAlert
				displayType={hasOveragePricing ? 'success' : 'warning'}
				onClose={onClose}
				title={formatInspectorText(
					'the-sidecar-recalculated-the-overage-of-usage-report-x',
					[externalReferenceCode]
				)}
			>
				<ul className="mb-0 mt-2 pl-3">
					{values.map(([label, value]) => (
						<li key={label}>
							<b>{i18n.translate(label)}</b>

							{`: ${
								value === null ||
								value === undefined ||
								value === ''
									? i18n.translate('none')
									: formatInspectedValue(value)
							}`}
						</li>
					))}
				</ul>

				{!hasOveragePricing && (
					<p className="mb-0 mt-2">
						{i18n.translate('the-setup-gives-no-overage-pricing')}
					</p>
				)}
			</ClayAlert>

			{reloadErrorAlert}
		</>
	);
}
