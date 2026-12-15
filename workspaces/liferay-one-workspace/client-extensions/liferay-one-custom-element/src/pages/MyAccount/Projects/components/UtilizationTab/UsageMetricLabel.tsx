/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Tooltip} from '~/components/Tooltip/Tooltip';
import i18n, {Word} from '~/i18n';

type UsageMetricLabelProps = {
	label: Word;
	tooltip?: Word;
};

export default function UsageMetricLabel({
	label,
	tooltip,
}: UsageMetricLabelProps) {
	return (
		<div className="align-items-center d-flex usage-metric-label">
			<span className="font-weight-bold">{i18n.translate(label)}</span>

			{tooltip && (
				<Tooltip
					symbol="info-circle-open"
					tooltip={i18n.translate(tooltip)}
				/>
			)}
		</div>
	);
}
