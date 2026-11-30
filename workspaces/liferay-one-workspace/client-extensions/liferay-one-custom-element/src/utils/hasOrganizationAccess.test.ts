/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import hasOrganizationAccess from './hasOrganizationAccess';

import type {UserAccountModel} from '~/services/models/UserAccountModel';

function createUserAccountModel({
	isCurrentAccountUser = false,
	organizationIds = [9],
} = {}) {
	return {
		isCurrentAccountUser,
		isOrganizationMember: (ids: number[] = []) =>
			ids.some((id) => organizationIds.includes(id)),
	} as Pick<
		UserAccountModel,
		'isCurrentAccountUser' | 'isOrganizationMember'
	> as UserAccountModel;
}

describe('[MOD-HASORGANIZATIONACCESS] hasOrganizationAccess', () => {
	it('gives access to a member of an organization linked to the account who is not a user of the account', () => {
		expect(
			hasOrganizationAccess(
				{organizationIds: [9]},
				createUserAccountModel()
			)
		).toBe(true);
	});

	it('gives no access to a user of the current account', () => {
		expect(
			hasOrganizationAccess(
				{organizationIds: [9]},
				createUserAccountModel({isCurrentAccountUser: true})
			)
		).toBe(false);
	});

	it('gives no access when the account is not linked to an organization of the user', () => {
		expect(
			hasOrganizationAccess(
				{organizationIds: [8]},
				createUserAccountModel()
			)
		).toBe(false);
	});

	it('gives no access without an account or a user account', () => {
		expect(hasOrganizationAccess(undefined, createUserAccountModel())).toBe(
			false
		);
		expect(hasOrganizationAccess({organizationIds: [9]}, undefined)).toBe(
			false
		);
	});
});
