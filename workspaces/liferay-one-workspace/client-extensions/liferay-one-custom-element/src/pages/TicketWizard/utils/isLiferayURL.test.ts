/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import isLiferayURL from './isLiferayURL';

describe('[MOD-TICKETWIZARD-ISLIFERAYURL] isLiferayURL', () => {
	it.each([
		'https://liferay.com/',
		'https://learn.liferay.com/w/dxp',
		'https://liferay.atlassian.net/browse/LPD-1',
	])('accepts %s', (url) => {
		expect(isLiferayURL(url)).toBe(true);
	});

	it.each([
		'',
		'learn.liferay.com',
		'http://learn.liferay.com/',
		'https://example.com/liferay.com',
		'https://fakeliferay.com/',
		'https://learn.liferay.com.example.com/',
		'https://other.atlassian.net/',
		'javascript:alert(1)//liferay.com',
	])('refuses "%s"', (url) => {
		expect(isLiferayURL(url)).toBe(false);
	});
});
