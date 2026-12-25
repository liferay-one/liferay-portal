/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getWritingHints from './getWritingHints';

describe('[MOD-TICKETWIZARD-GETWRITINGHINTS] getWritingHints', () => {
	it('gives no hints for a short text', () => {
		expect(getWritingHints('The page shows an error.')).toEqual([]);
	});

	it('asks for the error message and for the time, two hints at most', () => {
		expect(
			getWritingHints(
				'The search page of the site shows a strange error.'
			)
		).toEqual([
			'paste-the-exact-error-message-in-quotes',
			'say-when-it-started-or-what-changed',
		]);
	});

	it('asks who is affected when the rest is there', () => {
		expect(
			getWritingHints('The search page is very slow since last Monday.')
		).toEqual(['say-who-or-what-is-affected']);
	});

	it.each([
		'Since Monday, all users see "Access denied" as an error on the page.',
		'Desde el lunes, todos los usuarios ven el error «Acceso denegado».',
		'Desde segunda-feira, todos os usuários veem o erro "Acesso negado".',
		'月曜日から、すべてのユーザーに検索ページで「アクセスが拒否されました」というエラーが表示されます。',
	])('gives no hints for a complete text: %s', (description) => {
		expect(getWritingHints(description)).toEqual([]);
	});
});
