/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import Attachments from '~/pages/TicketWizard/components/Attachments/Attachments';

import type {ComponentProps} from 'react';

export default function FileDrop(props: ComponentProps<typeof Attachments>) {
	return <Attachments {...props} />;
}
