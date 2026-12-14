/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';

import type {Word} from '~/i18n';

function formatInspectorText(word: Word, values: string[] = []) {
	return values.reduce(
		(text, value, position) => text.replaceAll(`{${position}}`, value),
		i18n.translate(word)
	);
}

export default formatInspectorText;
