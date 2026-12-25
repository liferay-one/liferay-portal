/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {Word} from '~/i18n';

const AFFECTED_PATTERN =
	/\b(alg[uú][mn]|all|cada|client|equip|every|node|nodo|produ[cç]|some|team|tod[ao]s|user|usu[aá]ri)|すべて|チーム|ノード|ユーザー|一部|全|本番/i;

const ERROR_PATTERN =
	/\b(erro|exce[cpç]|fail|falh|fall[aóo])|エラー|例外|失敗/i;

const MAXIMUM_HINT_COUNT = 2;

const MINIMUM_DESCRIPTION_LENGTH = 40;

const QUOTE_PATTERN = /["'`«“「『]/;

const TIME_PATTERN =
	/\b(actualiz|after|ap[oó]s|atualiz|ayer|began|comen[zc]|come[cç]|cuando|depois|deploy|desde|despu[eé]s|empez|hoje|hoy|ontem|quando|since|started|today|upgrade|when|yesterday)|アップグレード|から|デプロイ|今日|以来|以降|後|昨日|時|開始/i;

export default function getWritingHints(description: string): Word[] {
	if (description.trim().length < MINIMUM_DESCRIPTION_LENGTH) {
		return [];
	}

	const hints: Word[] = [];

	if (ERROR_PATTERN.test(description) && !QUOTE_PATTERN.test(description)) {
		hints.push('paste-the-exact-error-message-in-quotes');
	}

	if (!TIME_PATTERN.test(description)) {
		hints.push('say-when-it-started-or-what-changed');
	}

	if (!AFFECTED_PATTERN.test(description)) {
		hints.push('say-who-or-what-is-affected');
	}

	return hints.slice(0, MAXIMUM_HINT_COUNT);
}
