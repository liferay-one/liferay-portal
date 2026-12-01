/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {ExistingInvitee} from '~/pages/MyAccount/ProjectMembers/utils/findExistingInvitee';

export type InvitationNames = {
	familyName: string;
	givenName: string;
};

export function resolveInvitationNames({
	invitee,
	names,
	prefilledNames,
}: {
	invitee: ExistingInvitee | null;
	names: InvitationNames;
	prefilledNames: InvitationNames | null;
}): {names: InvitationNames; prefilledNames: InvitationNames | null} {
	if (invitee?.type === 'invitation') {
		const invitationNames = {
			familyName: invitee.invitation.familyName,
			givenName: invitee.invitation.givenName,
		};

		return {names: invitationNames, prefilledNames: invitationNames};
	}

	const namesArePrefilled =
		prefilledNames !== null &&
		names.familyName === prefilledNames.familyName &&
		names.givenName === prefilledNames.givenName;

	return {
		names: namesArePrefilled ? {familyName: '', givenName: ''} : names,
		prefilledNames: null,
	};
}

export default resolveInvitationNames;
