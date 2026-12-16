/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import HeadlessAdminUser from '~/services/headless/HeadlessAdminUser';
import {
	ACCOUNT_ADMINISTRATOR,
	ACCOUNT_BUYER,
	ACCOUNT_MEMBER,
	CNE_APPLICATION_ROLES,
	MANAGEABLE_ACCOUNT_ROLES,
	PARTNER_ACCOUNT_ADMIN,
	PARTNER_ACCOUNT_ROLES,
	PARTNER_MANAGER,
	PRIMARY_CONTACT,
} from '~/utils/accountRoleConstants';

import type {UserAccountModel} from '~/services/models/UserAccountModel';
import type {RoleBrief, UserAccount} from '~/types/accounts';

export function getCloudNativeRoleNames(roleNames: string[] = []) {
	const uniqueRoleNames = new Set(roleNames);

	return CNE_APPLICATION_ROLES.filter((roleName) =>
		uniqueRoleNames.has(roleName)
	);
}

export function isAdministratorRole(roleName: string) {
	return (
		roleName === ACCOUNT_ADMINISTRATOR || roleName === PARTNER_ACCOUNT_ADMIN
	);
}

export function isPartnerRole(roleName: string) {
	return PARTNER_ACCOUNT_ROLES.includes(roleName);
}

export function sortRoleNames(roleNames: string[] = []) {
	const uniqueRoleNames = new Set(roleNames);

	return MANAGEABLE_ACCOUNT_ROLES.filter((roleName) =>
		uniqueRoleNames.has(roleName)
	);
}

export function getMembershipRoleNames(roleBriefs: RoleBrief[] = []) {
	return sortRoleNames(roleBriefs.map(({name}) => name));
}

export function getPrimaryContact(
	accountId: number,
	userAccounts: UserAccount[]
) {
	return userAccounts.find((userAccount) =>
		userAccount.accountBriefs?.some(
			(accountBrief) =>
				accountBrief.id === accountId &&
				accountBrief.roleBriefs?.some(
					(roleBrief) => roleBrief.name === PRIMARY_CONTACT
				)
		)
	);
}

export async function fetchRoleExternalReferenceCodesByName(
	accountExternalReferenceCode: string
) {
	const {items} = await HeadlessAdminUser.getAccountRoles(
		accountExternalReferenceCode
	);

	return new Map(
		items.map((accountRole) => [
			accountRole.name,
			accountRole.externalReferenceCode,
		])
	);
}

export function getRoleExternalReferenceCodes(
	roleNames: string[],
	roleExternalReferenceCodesByName: Map<string, string>
) {
	const roleExternalReferenceCodes: string[] = [];

	for (const roleName of roleNames) {
		const roleExternalReferenceCode =
			roleExternalReferenceCodesByName.get(roleName);

		if (!roleExternalReferenceCode) {
			return null;
		}

		roleExternalReferenceCodes.push(roleExternalReferenceCode);
	}

	return roleExternalReferenceCodes;
}

export function hasAdministratorRole(roleBriefs: RoleBrief[] = []) {
	return roleBriefs.some(({name}) => isAdministratorRole(name));
}

export function hasAnyAccountRole(userAccountModel?: UserAccountModel | null) {
	return MANAGEABLE_ACCOUNT_ROLES.some((roleName) =>
		userAccountModel?.hasAccountRoleName(roleName)
	);
}

export function isAccountManager(userAccountModel?: UserAccountModel | null) {
	return Boolean(
		userAccountModel?.hasAccountRoleName(ACCOUNT_ADMINISTRATOR) ||
			userAccountModel?.hasAccountRoleName(PARTNER_ACCOUNT_ADMIN) ||
			userAccountModel?.hasAccountRoleName(PARTNER_MANAGER) ||
			userAccountModel?.canManageAllAccounts
	);
}

export function canEditAccountDetails(
	userAccountModel?: UserAccountModel | null
) {
	return isAccountManager(userAccountModel);
}

export function canEditSecurityAnnouncements(
	accountId?: number,
	userAccountModel?: UserAccountModel | null
) {
	return Boolean(
		userAccountModel?.canManageAllAccountMembers ||
			userAccountModel?.accountBriefs.some(
				(accountBrief) =>
					accountBrief.id === accountId &&
					accountBrief.roleBriefs.some(
						(roleBrief) => roleBrief.name === ACCOUNT_ADMINISTRATOR
					)
			)
	);
}

export function canManageAccountMembers(
	userAccountModel?: UserAccountModel | null
) {
	return Boolean(
		isAccountManager(userAccountModel) ||
			userAccountModel?.canManageAllAccountMembers
	);
}

export function canAccessAccountMembers(
	userAccountModel?: UserAccountModel | null
) {
	if (isAccountManager(userAccountModel)) {
		return true;
	}

	return !(
		userAccountModel?.hasAccountRoleName(ACCOUNT_BUYER) &&
		!userAccountModel?.hasAccountRoleName(ACCOUNT_MEMBER)
	);
}

export function canAccessOrders(userAccountModel?: UserAccountModel | null) {
	return Boolean(
		isAccountManager(userAccountModel) ||
			hasAnyAccountRole(userAccountModel) ||
			userAccountModel?.canViewAllOrders
	);
}

export function canViewAllAccountProjects(
	userAccountModel?: UserAccountModel | null
) {
	return Boolean(
		userAccountModel?.isAccountAdministrator ||
			userAccountModel?.isAccountMember ||
			userAccountModel?.canViewAllAccounts ||
			PARTNER_ACCOUNT_ROLES.some((roleName) =>
				userAccountModel?.hasAccountRoleName(roleName)
			)
	);
}
