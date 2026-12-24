/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {Word} from '~/i18n';

const MESSAGE_KEYS: Record<string, undefined | Word> = {
	FIRST_LINE_SUPPORT:
		'your-support-partner-handles-the-tickets-of-this-project',
	NO_ACTIVE_SUBSCRIPTION:
		'this-project-has-no-active-support-subscription-contact-your-liferay-representative',
};

export default function getProjectRefusalMessageKey(code = '') {
	return MESSAGE_KEYS[code];
}
