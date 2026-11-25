/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {PROJECT_ROLE_ERCS} from '~/pages/MyAccount/ProjectMembers/projectRoles';

export type ProjectMembershipItem = {
	r_projectToProjectMembership_c_projectERC: string;
	r_userToProjectMembership_userId: number;
	roleExternalReferenceCode: string;
};

export type SharedProjectScope = {
	projectExternalReferenceCodes: Set<string>;
	userIds: Set<number>;
};

export function getSharedProjectScope(
	projectMemberships: ProjectMembershipItem[],
	userId: number
): SharedProjectScope {
	const projectRoleMemberships = projectMemberships.filter(
		(projectMembership) =>
			PROJECT_ROLE_ERCS.includes(
				projectMembership.roleExternalReferenceCode
			)
	);

	const projectExternalReferenceCodes = new Set(
		projectRoleMemberships
			.filter(
				(projectMembership) =>
					projectMembership.r_userToProjectMembership_userId ===
					userId
			)
			.map(
				(projectMembership) =>
					projectMembership.r_projectToProjectMembership_c_projectERC
			)
	);

	const userIds = new Set(
		projectRoleMemberships
			.filter((projectMembership) =>
				projectExternalReferenceCodes.has(
					projectMembership.r_projectToProjectMembership_c_projectERC
				)
			)
			.map(
				(projectMembership) =>
					projectMembership.r_userToProjectMembership_userId
			)
	);

	userIds.add(userId);

	return {projectExternalReferenceCodes, userIds};
}

export default getSharedProjectScope;
