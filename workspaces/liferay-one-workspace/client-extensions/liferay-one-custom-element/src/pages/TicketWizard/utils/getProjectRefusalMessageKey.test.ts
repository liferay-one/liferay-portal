/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getProjectRefusalMessageKey from './getProjectRefusalMessageKey';

describe('[MOD-TICKETWIZARD-GETPROJECTREFUSALMESSAGEKEY] getProjectRefusalMessageKey', () => {
	it.each([
		[
			'FIRST_LINE_SUPPORT',
			'your-support-partner-handles-the-tickets-of-this-project',
		],
		[
			'NO_ACTIVE_SUBSCRIPTION',
			'this-project-has-no-active-support-subscription-contact-your-liferay-representative',
		],
	])('gives a message for %s', (code, key) => {
		expect(getProjectRefusalMessageKey(code)).toBe(key);
	});

	it('gives no message for another code or no code', () => {
		expect(getProjectRefusalMessageKey('JIRA_UNAVAILABLE')).toBeUndefined();
		expect(getProjectRefusalMessageKey('')).toBeUndefined();
		expect(getProjectRefusalMessageKey()).toBeUndefined();
	});
});
