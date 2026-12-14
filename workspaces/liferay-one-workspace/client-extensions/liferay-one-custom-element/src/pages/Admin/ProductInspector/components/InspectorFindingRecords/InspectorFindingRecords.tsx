/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayLabel from '@clayui/label';
import i18n from '~/i18n';

import type {InspectorFindingRecord} from '~/types/productInspection';

const MAX_LISTED_RECORDS = 20;

type InspectorFindingRecordsProps = {
	records: InspectorFindingRecord[];
};

export default function InspectorFindingRecords({
	records,
}: InspectorFindingRecordsProps) {
	return (
		<ul className="list-unstyled mb-0 mt-2 small">
			{records
				.slice(0, MAX_LISTED_RECORDS)
				.map(({detail, guidance, guidanceKind, href, id, label}) => (
					<li className="mb-1" key={`${id}-${label}`}>
						{href ? (
							<a
								className="font-weight-semi-bold"
								href={href}
								rel="noopener noreferrer"
								target="_blank"
							>
								{label}
							</a>
						) : (
							<span className="font-weight-semi-bold">
								{label}
							</span>
						)}

						{detail && (
							<span className="ml-2 text-secondary">
								{detail}
							</span>
						)}

						{guidance && (
							<div>
								<ClayLabel
									displayType={
										guidanceKind === 'value'
											? 'success'
											: 'info'
									}
								>
									{i18n.translate(
										guidanceKind === 'value'
											? 'value-to-set'
											: 'how-to-find-the-value'
									)}
								</ClayLabel>

								<span>{guidance}</span>
							</div>
						)}
					</li>
				))}

			{records.length > MAX_LISTED_RECORDS && (
				<li className="text-secondary">
					{i18n.sub(
						'and-x-more',
						String(records.length - MAX_LISTED_RECORDS)
					)}
				</li>
			)}
		</ul>
	);
}
