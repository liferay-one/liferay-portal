/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getSharedProjectScope from './getSharedProjectScope';

function membership(
	projectExternalReferenceCode: string,
	userId: number,
	roleExternalReferenceCode: string
) {
	return {
		r_projectToProjectMembership_c_projectERC: projectExternalReferenceCode,
		r_userToProjectMembership_userId: userId,
		roleExternalReferenceCode,
	};
}

describe('[MOD-MYACCOUNT-ACCOUNTMEMBERS-GETSHAREDPROJECTSCOPE] getSharedProjectScope', () => {
	it('collects the projects that the user has a project role on and the users with a project role on those projects', () => {
		const {projectExternalReferenceCodes, userIds} = getSharedProjectScope(
			[
				membership('PRJCT-A', 1, 'C_PROJECT_USER'),
				membership('PRJCT-A', 2, 'C_PROJECT_ADMIN'),
				membership('PRJCT-A', 3, 'C_PROJECT_REQUESTER'),
				membership('PRJCT-A', 4, 'C_SECURITY_INCIDENT_CONTACT'),
				membership('PRJCT-B', 5, 'C_PROJECT_ADMIN'),
			],
			1
		);

		expect([...projectExternalReferenceCodes]).toEqual(['PRJCT-A']);
		expect([...userIds].sort()).toEqual([1, 2, 3]);
	});

	it('ignores a project where the user holds only a contact role', () => {
		const {projectExternalReferenceCodes, userIds} = getSharedProjectScope(
			[
				membership('PRJCT-B', 1, 'C_SECURITY_INCIDENT_CONTACT'),
				membership('PRJCT-B', 5, 'C_PROJECT_ADMIN'),
			],
			1
		);

		expect(projectExternalReferenceCodes.size).toBe(0);
		expect([...userIds]).toEqual([1]);
	});
});
