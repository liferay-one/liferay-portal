/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getTicketWizardPath from './getTicketWizardPath';

describe('[MOD-TICKETWIZARD-GETTICKETWIZARDPATH] getTicketWizardPath', () => {
	it('names the account and the project', () => {
		expect(getTicketWizardPath('ACCNT-1', 'PRJCT-1')).toBe(
			'/ACCNT-1/project/PRJCT-1'
		);
	});
});
