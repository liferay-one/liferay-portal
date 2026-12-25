/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getFirstSentence from './getFirstSentence';

describe('[MOD-TICKETWIZARD-GETFIRSTSENTENCE] getFirstSentence', () => {
	it.each([
		['Search fails. It shows an error.', 'Search fails.'],
		['  Search fails\nIt shows an error.', 'Search fails'],
		[
			'We use 2025.Q1.5 and search fails. Help!',
			'We use 2025.Q1.5 and search fails.',
		],
		['', ''],
		['検索が失敗します。エラーが表示されます。', '検索が失敗します。'],
		['検索が失敗しますか？はい、毎回です。', '検索が失敗しますか？'],
		['検索が失敗します！すぐに対応してください。', '検索が失敗します！'],
		[
			'バージョン7.4で検索が失敗します。',
			'バージョン7.4で検索が失敗します。',
		],
	])('reads the first sentence of %j', (text, expected) => {
		expect(getFirstSentence(120, text)).toBe(expected);
	});

	it('cuts a long sentence to the maximum length', () => {
		const sentence = getFirstSentence(10, 'abcdefghijklmnop');

		expect(sentence).toBe('abcdefghi…');
		expect(sentence).toHaveLength(10);
	});
});
