/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useMemo} from 'react';
import useSWR from 'swr';
import {useOneContext} from '~/context/OneContextProvider';
import {useFetch} from '~/hooks/useFetch';
import useObjectItems from '~/hooks/useObjectItems';
import {useOrganizationAccess} from '~/hooks/useOrganizationAccess';
import {
	canViewAllAccountProjects,
	getMembershipRoleNames,
	hasAdministratorRole,
	sortRoleNames,
} from '~/pages/MyAccount/AccountMembers/accountRoles';
import getSharedProjectScope from '~/pages/MyAccount/AccountMembers/utils/getSharedProjectScope';
import {getProjectRoleLabel} from '~/pages/MyAccount/ProjectMembers/projectRoles';
import SearchBuilder from '~/services/fetcher/SearchBuilder';
import {Liferay} from '~/services/liferay/liferay';
import Accounts from '~/services/spring-boot/Accounts';

import type {AccountMemberRow} from '~/pages/MyAccount/AccountMembers/types';
import type {ProjectMembershipItem} from '~/pages/MyAccount/AccountMembers/utils/getSharedProjectScope';
import type {Account, UserAccount} from '~/types/accounts';
import type {APIResponse} from '~/types/api';

type ProjectItem = {
	externalReferenceCode: string;
	name: string;
};

function getProjectRoleName(
	projectRoleExternalReferenceCode?: string,
	projectName?: string
) {
	if (!projectName) {
		return undefined;
	}

	const projectRoleLabel = getProjectRoleLabel(
		projectRoleExternalReferenceCode ?? ''
	);

	if (!projectRoleLabel) {
		return projectName;
	}

	return `${projectName}: ${projectRoleLabel}`;
}

export function useAccountMembers() {
	const accountId = Liferay.CommerceContext?.account?.accountId;
	const currentUserId = Liferay.ThemeDisplay.getUserId();

	const {userAccountModel} = useOneContext();

	const {loading: organizationAccessLoading, organizationAccess} =
		useOrganizationAccess();

	const showAllAccountMembers =
		canViewAllAccountProjects(userAccountModel) || organizationAccess;

	const {
		data: account,
		error: accountError,
		isLoading: accountLoading,
	} = useFetch<Account>(
		accountId ? `/o/headless-admin-user/v1.0/accounts/${accountId}` : null
	);

	const accountExternalReferenceCode = account?.externalReferenceCode;

	const {
		error: userAccountsError,
		items: userAccounts,
		loading: userAccountsLoading,
		revalidate: revalidateUserAccounts,
	} = useObjectItems<UserAccount>(
		accountId
			? `/o/headless-admin-user/v1.0/accounts/${accountId}/user-accounts`
			: null,
		{sort: 'givenName:asc'}
	);

	const {
		data: invitations,
		error: invitationsError,
		isLoading: invitationsLoading,
		mutate: mutateInvitations,
	} = useSWR(
		accountExternalReferenceCode
			? ['account-invitations', accountExternalReferenceCode]
			: null,
		([, externalReferenceCode]) =>
			Accounts.getInvitations(externalReferenceCode)
	);

	const {data: projectData} = useFetch<APIResponse<ProjectItem>>(
		accountId ? '/o/c/projects' : null,
		{
			params: {
				fields: 'externalReferenceCode,name',
				filter: `r_accountEntryToProject_accountEntryId eq '${accountId}'`,
				pageSize: -1,
			},
		}
	);

	const {
		error: projectMembershipsError,
		items: projectMemberships,
		loading: projectMembershipsLoading,
		revalidate: revalidateProjectMemberships,
	} = useObjectItems<ProjectMembershipItem>(
		accountId && !organizationAccessLoading && !showAllAccountMembers
			? '/o/c/projectmemberships'
			: null,
		{
			fields: 'r_projectToProjectMembership_c_projectERC,r_userToProjectMembership_userId,roleExternalReferenceCode',
			filter: SearchBuilder.eq(
				'r_accountEntryToProjectMembership_accountEntryId',
				accountId ?? null
			),
		}
	);

	const sharedProjectScope = useMemo(
		() =>
			showAllAccountMembers
				? null
				: getSharedProjectScope(
						projectMemberships ?? [],
						Number(currentUserId)
					),
		[currentUserId, projectMemberships, showAllAccountMembers]
	);

	const projectNamesByExternalReferenceCode = useMemo(() => {
		const map: Record<string, string> = {};

		(projectData?.items ?? []).forEach((project) => {
			map[project.externalReferenceCode] = project.name;
		});

		return map;
	}, [projectData]);

	const rows = useMemo<AccountMemberRow[]>(() => {
		const memberRows = (userAccounts ?? [])
			.filter(
				(userAccount) =>
					!sharedProjectScope ||
					sharedProjectScope.userIds.has(userAccount.id)
			)
			.map<AccountMemberRow>((userAccount) => {
				const accountRoleBriefs =
					userAccount.accountBriefs?.find(
						(accountBrief) =>
							String(accountBrief.id) === String(accountId)
					)?.roleBriefs ?? [];

				return {
					email: userAccount.emailAddress,
					id: userAccount.id,
					image: userAccount.image,
					invitationIds: [],
					isAdministrator: hasAdministratorRole(accountRoleBriefs),
					isCurrentUser: String(userAccount.id) === currentUserId,
					name: userAccount.name,
					roleBriefs: accountRoleBriefs,
					roleNames: getMembershipRoleNames(accountRoleBriefs),
					status: 'active',
				};
			});

		const memberEmailAddresses = new Set(
			memberRows.map((memberRow) => memberRow.email.toLowerCase())
		);

		const invitationRows: AccountMemberRow[] = [];

		(invitations ?? []).forEach((invitation) => {
			const projectExternalReferenceCode =
				invitation.projectExternalReferenceCode;

			if (
				sharedProjectScope &&
				!(
					projectExternalReferenceCode &&
					sharedProjectScope.projectExternalReferenceCodes.has(
						projectExternalReferenceCode
					)
				)
			) {
				return;
			}

			if (
				!projectExternalReferenceCode &&
				memberEmailAddresses.has(invitation.emailAddress.toLowerCase())
			) {
				return;
			}

			invitationRows.push({
				email: invitation.emailAddress,
				id: invitation.id,
				invitationIds: [invitation.id],
				isAdministrator: false,
				isCurrentUser: false,
				name: [invitation.givenName, invitation.familyName]
					.filter(Boolean)
					.join(' '),
				projectRoleName: getProjectRoleName(
					invitation.projectRoleExternalReferenceCode,
					projectExternalReferenceCode
						? projectNamesByExternalReferenceCode[
								projectExternalReferenceCode
							] ?? projectExternalReferenceCode
						: undefined
				),
				roleBriefs: [],
				roleNames: sortRoleNames(invitation.roleNames ?? []),
				status: 'invited',
			});
		});

		invitationRows.sort(
			(a, b) =>
				a.name.localeCompare(b.name) ||
				(a.projectRoleName ?? '').localeCompare(b.projectRoleName ?? '')
		);

		return [...memberRows, ...invitationRows];
	}, [
		accountId,
		currentUserId,
		invitations,
		projectNamesByExternalReferenceCode,
		sharedProjectScope,
		userAccounts,
	]);

	const mutate = async () => {
		await Promise.all([
			mutateInvitations(),
			revalidateProjectMemberships(),
			revalidateUserAccounts(),
		]);
	};

	return {
		account,
		error:
			accountError ||
			invitationsError ||
			projectMembershipsError ||
			userAccountsError,
		loading:
			accountLoading ||
			invitationsLoading ||
			organizationAccessLoading ||
			projectMembershipsLoading ||
			userAccountsLoading,
		mutate,
		projectNamesByExternalReferenceCode,
		rows,
	};
}
