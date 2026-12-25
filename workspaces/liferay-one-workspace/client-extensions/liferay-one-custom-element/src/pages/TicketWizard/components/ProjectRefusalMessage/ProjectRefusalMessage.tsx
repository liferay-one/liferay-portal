/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayLink from '@clayui/link';
import {useProperties} from '~/context/PropertiesContext';
import {translate} from '~/i18n';
import getProjectRefusalMessageKey from '~/pages/TicketWizard/utils/getProjectRefusalMessageKey';

type ProjectRefusalMessageProps = {
	code?: string;
};

export default function ProjectRefusalMessage({
	code,
}: ProjectRefusalMessageProps) {
	const {jiraFLSPortalURL} = useProperties();

	const messageKey = getProjectRefusalMessageKey(code);

	if (!messageKey) {
		return null;
	}

	return (
		<>
			{translate(messageKey)}

			{code === 'FIRST_LINE_SUPPORT' && jiraFLSPortalURL && (
				<>
					{' '}
					<ClayLink
						href={jiraFLSPortalURL}
						messages={{
							opensNewWindow: ` (${translate('opens-in-a-new-tab')})`,
						}}
						rel="noreferrer"
						target="_blank"
					>
						{translate('go-to-the-first-line-support-portal')}
					</ClayLink>
				</>
			)}
		</>
	);
}
