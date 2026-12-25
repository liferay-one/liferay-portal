/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {translate} from '~/i18n';
import Attachments from '~/pages/TicketWizard/components/Attachments/Attachments';

import type {ComponentProps} from 'react';

export default function MoreFiles(props: ComponentProps<typeof Attachments>) {
	const caption = props.files.length
		? translate(
				'files-you-added-when-describing-your-problem-remove-any-you-do-not-want-to-send-or-add-more'
			)
		: undefined;

	return <Attachments {...props} caption={caption} />;
}
