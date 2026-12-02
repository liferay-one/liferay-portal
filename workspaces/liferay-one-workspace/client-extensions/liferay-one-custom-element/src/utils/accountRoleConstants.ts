/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

export const ACCOUNT_ADMINISTRATOR = 'Account Administrator';
export const ACCOUNT_BUYER = 'Account Buyer';
export const ACCOUNT_MEMBER = 'Account Member';
export const BUYER = 'Buyer';
export const LIFERAY_SALES = 'Liferay Sales';
export const MARKETPLACE_ACCOUNT_ADMINISTRATOR =
	'Marketplace Account Administrator';
export const ORDER_MANAGER = 'Order Manager';
export const PARTNER_ACCOUNT_ADMIN = 'Partner Account Admin';
export const PARTNER_MANAGER = 'Partner Manager';
export const PARTNER_MARKETING_USER = 'Partner Marketing User';
export const PARTNER_MEMBER = 'Partner Member';
export const PARTNER_SALES_USER = 'Partner Sales User';
export const PARTNER_TECHNICAL_USER = 'Partner Technical User';
export const PRIMARY_CONTACT = 'Primary Contact';

export const STANDARD_ACCOUNT_ROLES = [
	ACCOUNT_ADMINISTRATOR,
	ACCOUNT_BUYER,
	ACCOUNT_MEMBER,
];

export const PARTNER_ACCOUNT_ROLES = [
	PARTNER_ACCOUNT_ADMIN,
	PARTNER_MANAGER,
	PARTNER_MARKETING_USER,
	PARTNER_MEMBER,
	PARTNER_SALES_USER,
	PARTNER_TECHNICAL_USER,
];

export const MANAGEABLE_ACCOUNT_ROLES = [
	...STANDARD_ACCOUNT_ROLES,
	...PARTNER_ACCOUNT_ROLES,
];

export const ORDERING_ACCOUNT_ROLES = [
	ACCOUNT_ADMINISTRATOR,
	ACCOUNT_BUYER,
	BUYER,
	MARKETPLACE_ACCOUNT_ADMINISTRATOR,
	ORDER_MANAGER,
	PARTNER_ACCOUNT_ADMIN,
	PARTNER_MANAGER,
];
