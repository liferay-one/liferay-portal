/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type HeadlessAPI from './HeadlessAPI';

function value(name: string, defaultValue: string): string {
	return process.env[name]?.trim() || defaultValue;
}

export const ACCOUNT_ERC = value('ONE_ACCOUNT_ERC', 'ACCNT-001');

export const BACKEND =
	value('ONE_E2E_BACKEND', 'stub') === 'live' ? 'live' : 'stub';

export const CLOUD_CONTACTS_ACCOUNT_ERC = value(
	'ONE_CLOUD_CONTACTS_ACCOUNT_ERC',
	'ACCNT-004'
);

export const IS_STUBBED = BACKEND === 'stub';

export const PROJECT_ERC = value('ONE_PROJECT_ERC', 'PRJCT-001');

export const PROJECT_NAME = value('ONE_PROJECT_NAME', 'Omni Project');

export const PUBLISHER_ACCOUNT_ERC = value(
	'ONE_PUBLISHER_ACCOUNT_ERC',
	'ACCNT-021'
);

export const SITE_PATH = value('ONE_SITE_PATH', '/web/one');

export const SPRING_BOOT_BASE_URL = value(
	'SPRING_BOOT_BASE_URL',
	'http://localhost:58081'
).replace(/\/$/, '');

export const SSA_ACCOUNT_ERC = value(
	'ONE_SSA_ACCOUNT_ERC',
	'marketplace-account-30323926'
);

export const SSA_TRIAL_PRODUCT_ERC = value(
	'ONE_SSA_TRIAL_PRODUCT_ERC',
	'marketplace-product-29366953'
);

export const SWITCH_ACCOUNT_ERC = value('ONE_SWITCH_ACCOUNT_ERC', 'ACCNT-002');

export const UNASSIGNED_PROJECT_ERC = value(
	'ONE_UNASSIGNED_PROJECT_ERC',
	'PRJCT-001-2'
);

export const UNASSIGNED_PROJECT_NAME = value(
	'ONE_UNASSIGNED_PROJECT_NAME',
	'Omni Project 2'
);

export async function getSiteId(adminAPI: HeadlessAPI): Promise<number> {
	const {id} = await adminAPI.get<{id: number}>(
		`/o/headless-admin-user/v1.0/sites/by-friendly-url-path/${SITE_PATH.split(
			'/'
		).pop()}`
	);

	return id;
}

export function sitePath(path: string): string {
	return `${SITE_PATH}${path}`;
}

export function uniqueName(prefix: string): string {
	return `${prefix} E2E ${Date.now().toString(36)}${Math.random()
		.toString(36)
		.slice(2, 6)}`;
}
