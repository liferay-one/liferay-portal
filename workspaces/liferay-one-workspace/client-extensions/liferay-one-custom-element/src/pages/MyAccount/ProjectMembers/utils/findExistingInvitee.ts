/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {
	AccountMemberOption,
	ProjectMembersRow,
} from '~/pages/MyAccount/ProjectMembers/types';
import type {AccountInvitation} from '~/services/spring-boot/types';

export type ExistingInvitee =
	| {accountMember: AccountMemberOption; type: 'accountMember'}
	| {accountMember: AccountMemberOption; type: 'projectMember'}
	| {
			invitation: AccountInvitation;
			sameProject: boolean;
			type: 'invitation';
	  };

export function findExistingInvitee({
	accountMemberOptions,
	emailAddress,
	invitations,
	project,
}: {
	accountMemberOptions: AccountMemberOption[];
	emailAddress: string;
	invitations: AccountInvitation[];
	project: ProjectMembersRow;
}): ExistingInvitee | null {
	const normalizedEmailAddress = emailAddress.trim().toLowerCase();

	if (!normalizedEmailAddress) {
		return null;
	}

	const accountMember = accountMemberOptions.find(
		(accountMemberOption) =>
			accountMemberOption.email.toLowerCase() === normalizedEmailAddress
	);

	if (accountMember) {
		return {
			accountMember,
			type: project.members.some(
				(member) => member.userId === accountMember.userId
			)
				? 'projectMember'
				: 'accountMember',
		};
	}

	const invitation =
		invitations.find(
			(accountInvitation) =>
				accountInvitation.emailAddress.toLowerCase() ===
					normalizedEmailAddress &&
				accountInvitation.projectExternalReferenceCode ===
					project.externalReferenceCode
		) ??
		invitations.find(
			(accountInvitation) =>
				accountInvitation.emailAddress.toLowerCase() ===
				normalizedEmailAddress
		);

	if (invitation) {
		return {
			invitation,
			sameProject:
				invitation.projectExternalReferenceCode ===
				project.externalReferenceCode,
			type: 'invitation',
		};
	}

	return null;
}

export default findExistingInvitee;
