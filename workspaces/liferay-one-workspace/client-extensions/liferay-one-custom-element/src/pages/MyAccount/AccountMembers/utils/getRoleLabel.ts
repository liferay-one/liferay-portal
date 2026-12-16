/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {translate} from '~/i18n';
import {CNE_APPLICATION_LANGUAGE_KEYS} from '~/utils/accountRoleConstants';

export default function getRoleLabel(roleName: string) {
	const languageKey = CNE_APPLICATION_LANGUAGE_KEYS[roleName];

	return languageKey ? translate(languageKey) : roleName;
}
