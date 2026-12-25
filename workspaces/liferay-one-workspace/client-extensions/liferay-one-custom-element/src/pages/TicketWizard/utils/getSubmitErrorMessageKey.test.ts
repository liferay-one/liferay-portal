/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getSubmitErrorMessageKey from './getSubmitErrorMessageKey';

describe('[MOD-TICKETWIZARD-GETSUBMITERRORMESSAGEKEY] getSubmitErrorMessageKey', () => {
	it.each([
		[
			'JIRA_ORGANIZATION_ERROR',
			'the-ticket-was-not-created-this-project-is-not-set-up-for-support-yet',
		],
		[
			'JIRA_REPORTER_ERROR',
			'the-ticket-was-not-created-your-user-has-no-support-account',
		],
		[
			'JIRA_UNAVAILABLE',
			'the-ticket-was-not-created-the-ticket-service-is-not-available',
		],
		[
			'TOO_MANY_REQUESTS',
			'you-created-many-tickets-in-the-last-hour-try-again-later',
		],
	])('gives a message for %s', (code, key) => {
		expect(getSubmitErrorMessageKey(code)).toBe(key);
	});

	it('gives the general message for another code or no code', () => {
		expect(getSubmitErrorMessageKey('INVALID_REQUEST')).toBe(
			'the-ticket-was-not-created-try-again'
		);
		expect(getSubmitErrorMessageKey('')).toBe(
			'the-ticket-was-not-created-try-again'
		);
		expect(getSubmitErrorMessageKey()).toBe(
			'the-ticket-was-not-created-try-again'
		);
	});
});
