/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useOneContext} from '~/context/OneContextProvider';
import {useFetch} from '~/hooks/useFetch';
import {PROJECT_ADMIN_ERC} from '~/pages/MyAccount/ProjectMembers/projectRoles';
import {useActivationKeyScope} from '~/pages/MyAccount/Projects/LicenseKeys/hooks/useActivationKeyScope';
import {useActivationKeySummary} from '~/pages/MyAccount/Projects/LicenseKeys/hooks/useActivationKeySummary';
import {isUnassignedProject} from '~/pages/MyAccount/Projects/utils/isUnassignedProject';
import SearchBuilder from '~/services/fetcher/SearchBuilder';
import {Liferay} from '~/services/liferay/liferay';
import {
	ACCOUNT_ADMINISTRATOR,
	LIFERAY_SALES,
	PARTNER_ACCOUNT_ROLES,
	PARTNER_MANAGER,
} from '~/utils/accountRoleConstants';
import escapeODataString from '~/utils/escapeODataString';

import type {ActivationKeyScope} from '~/services/spring-boot/ActivationKeys';
import type {UserAccount} from '~/types/accounts';
import type {APIResponse} from '~/types/api';

type ActivationPermission = {
	hasActivationPermission: boolean;
	loading: boolean;
};

type LicenseKeyPermission = ActivationPermission & {
	hasGeneratePermission: boolean;
};

type ProjectMembershipAPIItem = {
	roleExternalReferenceCode: string;
};

const LICENSE_KEY_MANAGER_ROLES = [
	ACCOUNT_ADMINISTRATOR,
	LIFERAY_SALES,
	PARTNER_MANAGER,
];

function useProjectAdminPermission(
	hasElevatedRole: boolean,
	projectExternalReferenceCode: string
): ActivationPermission {
	const {myUserAccount} = useOneContext();

	const userId = Liferay.ThemeDisplay.getUserId();

	const filter = [
		SearchBuilder.eq(
			'r_projectToProjectMembership_c_projectERC',
			escapeODataString(projectExternalReferenceCode)
		),
		SearchBuilder.eq('r_userToProjectMembership_userId', userId),
		SearchBuilder.eq('roleExternalReferenceCode', PROJECT_ADMIN_ERC),
	].join(' and ');

	const {data: membershipData, isLoading: membershipLoading} = useFetch<
		APIResponse<ProjectMembershipAPIItem>
	>(
		!hasElevatedRole && projectExternalReferenceCode && userId
			? '/o/c/projectmemberships'
			: null,
		{
			params: {
				fields: 'roleExternalReferenceCode',
				filter,
				pageSize: 1,
			},
		}
	);

	if (!myUserAccount) {
		return {hasActivationPermission: false, loading: true};
	}

	if (hasElevatedRole) {
		return {hasActivationPermission: true, loading: false};
	}

	const membershipRoleExternalReferenceCode =
		membershipData?.items?.[0]?.roleExternalReferenceCode;

	return {
		hasActivationPermission:
			membershipRoleExternalReferenceCode === PROJECT_ADMIN_ERC,
		loading: membershipLoading,
	};
}

export function useHasActivationPermission(
	projectExternalReferenceCode: string
): ActivationPermission {
	const {userAccountModel} = useOneContext();

	return useProjectAdminPermission(
		Boolean(
			userAccountModel?.isAccountAdministrator ||
				userAccountModel?.canManageAllAccounts ||
				userAccountModel?.isProvisioningWorker
		),
		projectExternalReferenceCode
	);
}

function getScopeAccountRoleNames(
	myUserAccount?: UserAccount,
	scope?: ActivationKeyScope
) {
	if (!scope || !('accountExternalReferenceCode' in scope)) {
		return [];
	}

	const accountBrief = myUserAccount?.accountBriefs?.find(
		({externalReferenceCode}) =>
			externalReferenceCode === scope.accountExternalReferenceCode
	);

	return accountBrief?.roleBriefs?.map(({name}) => name) ?? [];
}

export function useHasLicenseKeyPermission(
	projectExternalReferenceCode: string
): LicenseKeyPermission {
	const {myUserAccount, userAccountModel} = useOneContext();

	const scope = useActivationKeyScope();

	const unassigned = isUnassignedProject(projectExternalReferenceCode);

	const scopeAccountRoleNames = getScopeAccountRoleNames(
		myUserAccount,
		scope
	);

	const activationPermission = useProjectAdminPermission(
		Boolean(
			userAccountModel?.canManageAllAccounts ||
				userAccountModel?.isProvisioningWorker ||
				(!unassigned &&
					(userAccountModel?.isAccountAdministrator ||
						userAccountModel?.hasAccountRoleName(
							PARTNER_MANAGER
						))) ||
				(unassigned &&
					LICENSE_KEY_MANAGER_ROLES.some((roleName) =>
						scopeAccountRoleNames.includes(roleName)
					))
		),
		unassigned ? '' : projectExternalReferenceCode
	);

	const {loading: summaryLoading, summary} = useActivationKeySummary(
		scope,
		activationPermission.hasActivationPermission
	);

	if (!activationPermission.hasActivationPermission) {
		return {
			...activationPermission,
			hasGeneratePermission:
				!unassigned ||
				PARTNER_ACCOUNT_ROLES.some((roleName) =>
					scopeAccountRoleNames.includes(roleName)
				),
		};
	}

	return {
		hasActivationPermission: summary?.provisionable !== false,
		hasGeneratePermission: true,
		loading: activationPermission.loading || summaryLoading,
	};
}

export default useHasActivationPermission;
