/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {sub, translate, translateLabel} from '~/i18n';
import {getEnvironmentName} from '~/pages/TicketWizard/utils/getEnvironmentLabel';

import type {TicketContext} from '~/pages/TicketWizard/utils/getTicketContext';

type ContextChipsProps = {
	accountName: string;
	context: TicketContext;
	projectName: string;
	supportRegion: string;
};

export default function ContextChips({
	accountName,
	context: {environment, environmentType, offering, version},
	projectName,
	supportRegion,
}: ContextChipsProps) {
	const labels = [
		accountName,
		projectName,
		offering?.name,
		environment
			? getEnvironmentName(environment)
			: environmentType && translate(environmentType),
		version,
		supportRegion && sub('support-region-x', translateLabel(supportRegion)),
	].filter(Boolean);

	return (
		<div
			aria-label={translate('your-support-context')}
			className="ticket-wizard-chips"
			role="group"
		>
			{[...new Set(labels)].map((label) => (
				<span className="lo-product-label" key={label}>
					{label}
				</span>
			))}
		</div>
	);
}
