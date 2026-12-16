/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import {translate} from '~/i18n';
import {
	CNE_APPLICATION_LANGUAGE_KEYS,
	CNE_CONTINUOUS_DELIVERY,
	CNE_MONITORING,
	CNE_TASKS,
	CNE_VIEWER,
} from '~/utils/accountRoleConstants';

import getRoleLabel from './getRoleLabel';

describe('[MOD-MYACCOUNT-ACCOUNTMEMBERS-GETROLELABEL] getRoleLabel', () => {
	it('labels each Cloud Native role with the name of its application', () => {
		for (const roleName of [
			CNE_CONTINUOUS_DELIVERY,
			CNE_MONITORING,
			CNE_TASKS,
			CNE_VIEWER,
		]) {
			const label = getRoleLabel(roleName);

			expect(label).toBe(
				translate(CNE_APPLICATION_LANGUAGE_KEYS[roleName])
			);
			expect(label).not.toBe(roleName);
		}
	});

	it('returns any other role name unchanged', () => {
		const roleName = `Role ${Math.random().toString(36).slice(2)}`;

		expect(getRoleLabel(roleName)).toBe(roleName);
	});
});
