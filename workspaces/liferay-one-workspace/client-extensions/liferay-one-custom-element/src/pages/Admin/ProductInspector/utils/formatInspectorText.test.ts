/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import formatInspectorText from './formatInspectorText';

describe('[MOD-ADMIN-PRODUCTINSPECTOR-FORMATINSPECTORTEXT] formatInspectorText', () => {
	it('returns the text of a key that has no values', () => {
		expect(formatInspectorText('usage-inspector')).toBe('Usage Inspector');
	});

	it('puts each value in its position, each time the position occurs', () => {
		expect(
			formatInspectorText(
				'usage-reports-are-for-an-account-with-no-account-channel-currency-fix',
				['EUR', 'TEST_CHANNEL']
			)
		).toBe(
			'Set the currency of the account in the channel TEST_CHANNEL only if EUR is not correct.'
		);
	});

	it('does not translate a value that is also a language key', () => {
		expect(formatInspectorText('x-is-x', ['unit', 'events'])).toBe(
			'unit is events.'
		);
	});
});
