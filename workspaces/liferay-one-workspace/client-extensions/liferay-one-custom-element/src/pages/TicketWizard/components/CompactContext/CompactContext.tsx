/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import Button from '~/components/Button/Button';
import {translate} from '~/i18n';
import {getEnvironmentName} from '~/pages/TicketWizard/utils/getEnvironmentLabel';

import type {TicketContext} from '~/pages/TicketWizard/utils/getTicketContext';

type CompactContextProps = {
	accountName: string;
	context: TicketContext;
	onChange?: () => void;
	projectName: string;
};

export default function CompactContext({
	accountName,
	context: {environment, environmentType, version},
	onChange,
	projectName,
}: CompactContextProps) {
	const items = [
		{label: translate('account'), value: accountName},
		{label: translate('project'), value: projectName},
		{label: translate('liferay-version'), value: version},
		{
			label: translate('environment'),
			value: environment
				? getEnvironmentName(environment)
				: environmentType && translate(environmentType),
		},
	].filter(({value}) => Boolean(value));

	return (
		<div
			aria-label={translate('your-support-context')}
			className="ticket-wizard-compact"
			role="group"
		>
			<dl className="ticket-wizard-compact-list">
				{items.map(({label, value}) => (
					<div className="ticket-wizard-compact-item" key={label}>
						<dt>{label}</dt>

						<dd>{value}</dd>
					</div>
				))}
			</dl>

			{onChange && (
				<Button
					aria-label={`${translate('change')}: ${translate('your-support-context')}`}
					className="ticket-wizard-compact-change"
					displayType="link"
					onClick={onChange}
					size="sm"
				>
					{translate('change')}
				</Button>
			)}
		</div>
	);
}
