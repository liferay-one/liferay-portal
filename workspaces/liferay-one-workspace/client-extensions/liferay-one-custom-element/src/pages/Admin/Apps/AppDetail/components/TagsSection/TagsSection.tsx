/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayLabel from '@clayui/label';
import DetailSection from '~/components/DetailSection/DetailSection';

type TagsSectionProps = {
	labels: string[];
	title: string;
};

export default function TagsSection({labels, title}: TagsSectionProps) {
	return (
		<DetailSection title={title}>
			<div className="d-flex flex-wrap">
				{labels.map((label, index) => (
					<ClayLabel className="mr-2" key={index}>
						{label}
					</ClayLabel>
				))}
			</div>
		</DetailSection>
	);
}
