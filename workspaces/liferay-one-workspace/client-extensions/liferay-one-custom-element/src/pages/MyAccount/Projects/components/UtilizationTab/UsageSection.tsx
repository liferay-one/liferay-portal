/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Tooltip} from '~/components/Tooltip/Tooltip';
import i18n, {Word} from '~/i18n';

export default function UsageSection({
	children,
	title,
	tooltip,
}: {
	children: React.ReactNode;
	title: Word;
	tooltip?: string;
}) {
	return (
		<div className="mt-4">
			<div className="align-items-center d-flex mb-3 usage-section-header">
				<h4 className="mb-0">{i18n.translate(title)}</h4>

				{tooltip && (
					<Tooltip symbol="info-circle-open" tooltip={tooltip} />
				)}
			</div>

			<div className="usage-dashboard-grid">{children}</div>
		</div>
	);
}
