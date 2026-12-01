/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import resolveInvitationNames from './resolveInvitationNames';

import type {ExistingInvitee} from './findExistingInvitee';

const ALICE = {familyName: 'Smith', givenName: 'Alice'};

const INVITATION_INVITEE = {
	invitation: {
		emailAddress: 'alice@example.com',
		id: 1,
		roleNames: [],
		...ALICE,
	},
	sameProject: false,
	type: 'invitation',
} as ExistingInvitee;

describe('[MOD-MYACCOUNT-PROJECTMEMBERS-RESOLVEINVITATIONNAMES] resolveInvitationNames', () => {
	it('fills in the names of a pending invitation and remembers them', () => {
		expect(
			resolveInvitationNames({
				invitee: INVITATION_INVITEE,
				names: {familyName: 'Typed', givenName: 'Name'},
				prefilledNames: null,
			})
		).toEqual({names: ALICE, prefilledNames: ALICE});
	});

	it('clears the names that a pending invitation filled in when the email address no longer matches it', () => {
		expect(
			resolveInvitationNames({
				invitee: null,
				names: ALICE,
				prefilledNames: ALICE,
			})
		).toEqual({
			names: {familyName: '', givenName: ''},
			prefilledNames: null,
		});
	});

	it('keeps the names that the user typed or changed', () => {
		const edited = {familyName: 'Smith', givenName: 'Carol'};

		expect(
			resolveInvitationNames({
				invitee: null,
				names: edited,
				prefilledNames: ALICE,
			})
		).toEqual({names: edited, prefilledNames: null});
		expect(
			resolveInvitationNames({
				invitee: null,
				names: edited,
				prefilledNames: null,
			})
		).toEqual({names: edited, prefilledNames: null});
	});
});
