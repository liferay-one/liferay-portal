/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import findExistingInvitee from './findExistingInvitee';

import type {ProjectMembersRow} from '~/pages/MyAccount/ProjectMembers/types';

const ACCOUNT_MEMBER_OPTIONS = [
	{email: 'ann@example.com', name: 'Ann', userId: 1},
	{email: 'bob@example.com', name: 'Bob', userId: 2},
];

const PROJECT = {
	availableDesignations: [],
	externalReferenceCode: 'PRJCT-1',
	hasProjectAdmin: true,
	id: 1,
	members: [
		{
			designations: [],
			email: 'ann@example.com',
			membershipId: 10,
			name: 'Ann',
			roleExternalReferenceCode: 'C_PROJECT_USER',
			userId: 1,
		},
	],
	name: 'Alpha',
} as ProjectMembersRow;

function invitation(
	id: number,
	emailAddress: string,
	projectExternalReferenceCode?: string
) {
	return {
		emailAddress,
		familyName: `Family ${id}`,
		givenName: `Given ${id}`,
		id,
		projectExternalReferenceCode,
		roleNames: [],
	};
}

function find(emailAddress: string, invitations = [] as object[]) {
	return findExistingInvitee({
		accountMemberOptions: ACCOUNT_MEMBER_OPTIONS,
		emailAddress,
		invitations: invitations as Parameters<
			typeof findExistingInvitee
		>[0]['invitations'],
		project: PROJECT,
	});
}

describe('[MOD-MYACCOUNT-PROJECTMEMBERS-FINDEXISTINGINVITEE] findExistingInvitee', () => {
	it('finds an account member who is not on the project, ignoring the case and the spaces of the email address', () => {
		expect(find('  BOB@example.com ')).toEqual({
			accountMember: ACCOUNT_MEMBER_OPTIONS[1],
			type: 'accountMember',
		});
	});

	it('reports an account member who is already on the project', () => {
		expect(find('ann@example.com')).toEqual({
			accountMember: ACCOUNT_MEMBER_OPTIONS[0],
			type: 'projectMember',
		});
	});

	it('uses the account member before a pending invitation for the same email address', () => {
		expect(
			find('bob@example.com', [invitation(5, 'bob@example.com')])?.type
		).toBe('accountMember');
	});

	it('finds a pending invitation, and prefers the invitation to this project', () => {
		const invitations = [
			invitation(5, 'cid@example.com'),
			invitation(6, 'Cid@example.com', 'PRJCT-1'),
		];

		expect(find('cid@example.com', invitations)).toEqual({
			invitation: invitations[1],
			sameProject: true,
			type: 'invitation',
		});
		expect(find('cid@example.com', [invitations[0]])).toEqual({
			invitation: invitations[0],
			sameProject: false,
			type: 'invitation',
		});
	});

	it('finds nothing for a new or an empty email address', () => {
		expect(find('new@example.com')).toBeNull();
		expect(find('  ')).toBeNull();
	});
});
