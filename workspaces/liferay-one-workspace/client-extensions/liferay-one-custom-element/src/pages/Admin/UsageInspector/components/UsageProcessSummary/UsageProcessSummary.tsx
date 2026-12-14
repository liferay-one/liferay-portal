/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';

import {
	USAGE_PROCESS_STEP_LABELS,
	USAGE_PROCESS_STEP_STATUS_LABELS,
} from '../../utils/usageInspectorUtils';

import type {UsageProcessStep} from '~/types/usageInspection';

type UsageProcessSummaryProps = {
	steps: UsageProcessStep[];
};

export default function UsageProcessSummary({steps}: UsageProcessSummaryProps) {
	return (
		<span className="usage-process-summary">
			{steps.map(({key, status}, position) => (
				<span
					className={`usage-process-step-number usage-process-step-${status}`}
					key={key}
					title={i18n.sub('x-colon-x', [
						USAGE_PROCESS_STEP_LABELS[key],
						USAGE_PROCESS_STEP_STATUS_LABELS[status],
					])}
				>
					{position + 1}
				</span>
			))}
		</span>
	);
}
