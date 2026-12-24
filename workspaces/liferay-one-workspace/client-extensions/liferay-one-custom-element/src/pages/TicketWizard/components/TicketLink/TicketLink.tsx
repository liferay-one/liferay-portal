/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayLink from '@clayui/link';
import {translate} from '~/i18n';
import isLiferayURL from '~/pages/TicketWizard/utils/isLiferayURL';

import type {ReactNode} from 'react';

type TicketLinkProps = {
	children: ReactNode;
	url: string;
};

export default function TicketLink({children, url}: TicketLinkProps) {
	if (!isLiferayURL(url)) {
		return <span>{children}</span>;
	}

	return (
		<ClayLink
			href={url}
			messages={{
				opensNewWindow: ` (${translate('opens-in-a-new-tab')})`,
			}}
			rel="noreferrer"
			target="_blank"
		>
			{children}
		</ClayLink>
	);
}
