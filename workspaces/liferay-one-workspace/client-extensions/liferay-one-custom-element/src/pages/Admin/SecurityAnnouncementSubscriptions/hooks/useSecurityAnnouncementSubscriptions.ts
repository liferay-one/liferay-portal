/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useSWR from 'swr';
import {
	PROJECT_ADMIN_ERC,
	PROJECT_ROLE_ERCS,
	SECURITY_INCIDENT_CONTACT_ERC,
} from '~/pages/MyAccount/ProjectMembers/projectRoles';
import FetcherError from '~/services/fetcher/FetcherError';
import SearchBuilder from '~/services/fetcher/SearchBuilder';
import fetchAllPages from '~/services/fetcher/fetchAllPages';
import {ACCOUNT_ADMINISTRATOR} from '~/utils/accountRoleConstants';

import type {UserAccount} from '~/types/accounts';
import type {SecurityAnnouncementSubscription} from '~/types/projects';

type ProjectItem = {
	externalReferenceCode: string;
	name: string;
	r_accountEntryToProject_accountEntry?: {
		externalReferenceCode?: string;
		id?: number;
		name?: string;
	};
	r_productVersionToProject_c_productVersion?: {
		productVersion?: string;
	};
};

type ProjectMembershipItem = {
	r_projectToProjectMembership_c_projectERC: string;
	r_userToProjectMembership_userId: number;
	roleExternalReferenceCode: string;
};

const ACCOUNT_CONCURRENCY = 5;

const PROJECT_EXTERNAL_REFERENCE_CODES_PER_REQUEST = 50;

function toChunks<T>(values: T[], size: number) {
	return Array.from({length: Math.ceil(values.length / size)}, (_, index) =>
		values.slice(index * size, (index + 1) * size)
	);
}

async function fetchItems<Item>(
	path: string,
	parameters: Record<string, string>
) {
	const {failedPageCount, items} = await fetchAllPages<Item>(
		path,
		parameters
	);

	if (failedPageCount) {
		throw new FetcherError('Unable to fetch every page');
	}

	return items;
}

async function fetchProjectMemberships(
	projectExternalReferenceCodes: string[]
) {
	const memberships = await Promise.all(
		toChunks(
			projectExternalReferenceCodes,
			PROJECT_EXTERNAL_REFERENCE_CODES_PER_REQUEST
		).map((chunk) =>
			fetchItems<ProjectMembershipItem>('/o/c/projectmemberships', {
				fields: 'r_projectToProjectMembership_c_projectERC,r_userToProjectMembership_userId,roleExternalReferenceCode',
				filter: new SearchBuilder()
					.in('r_projectToProjectMembership_c_projectERC', chunk)
					.and()
					.in('roleExternalReferenceCode', [
						...PROJECT_ROLE_ERCS,
						SECURITY_INCIDENT_CONTACT_ERC,
					])
					.build(),
			})
		)
	);

	return memberships.flat();
}

async function fetchUserAccountsByAccountId(accountIds: number[]) {
	const userAccountsByAccountId = new Map<number, UserAccount[]>();

	for (const chunk of toChunks(accountIds, ACCOUNT_CONCURRENCY)) {
		const userAccounts = await Promise.all(
			chunk.map((accountId) =>
				fetchItems<UserAccount>(
					`/o/headless-admin-user/v1.0/accounts/${accountId}/user-accounts`,
					{fields: 'accountBriefs,emailAddress,id'}
				)
			)
		);

		chunk.forEach((accountId, index) =>
			userAccountsByAccountId.set(accountId, userAccounts[index])
		);
	}

	return userAccountsByAccountId;
}

export async function fetchSecurityAnnouncementSubscriptions(): Promise<
	SecurityAnnouncementSubscription[]
> {
	const projects = await fetchItems<ProjectItem>('/o/c/projects', {
		filter: 'subscribeToSecurityAnnouncements eq true',
		nestedFields: 'accountEntryToProject,productVersionToProject',
	});

	if (!projects.length) {
		return [];
	}

	const accountIds = [
		...new Set(
			projects
				.map(
					(project) =>
						project.r_accountEntryToProject_accountEntry?.id
				)
				.filter((accountId): accountId is number => Boolean(accountId))
		),
	];

	const [memberships, userAccountsByAccountId] = await Promise.all([
		fetchProjectMemberships(
			projects.map(({externalReferenceCode}) => externalReferenceCode)
		),
		fetchUserAccountsByAccountId(accountIds),
	]);

	const roleExternalReferenceCodesByMembershipKey = new Map<
		string,
		Set<string>
	>();

	for (const membership of memberships) {
		const membershipKey = `${membership.r_projectToProjectMembership_c_projectERC}:${membership.r_userToProjectMembership_userId}`;

		const roleExternalReferenceCodes =
			roleExternalReferenceCodesByMembershipKey.get(membershipKey) ??
			new Set<string>();

		roleExternalReferenceCodes.add(membership.roleExternalReferenceCode);

		roleExternalReferenceCodesByMembershipKey.set(
			membershipKey,
			roleExternalReferenceCodes
		);
	}

	return projects
		.map((project) => {
			const account = project.r_accountEntryToProject_accountEntry;

			const userAccounts =
				(account?.id && userAccountsByAccountId.get(account.id)) || [];

			const getRoleExternalReferenceCodes = (userAccount: UserAccount) =>
				roleExternalReferenceCodesByMembershipKey.get(
					`${project.externalReferenceCode}:${userAccount.id}`
				) ?? new Set<string>();

			const isContact = (userAccount: UserAccount) => {
				const roleExternalReferenceCodes =
					getRoleExternalReferenceCodes(userAccount);

				return (
					roleExternalReferenceCodes.has(PROJECT_ADMIN_ERC) ||
					(roleExternalReferenceCodes.has(
						SECURITY_INCIDENT_CONTACT_ERC
					) &&
						PROJECT_ROLE_ERCS.some((roleExternalReferenceCode) =>
							roleExternalReferenceCodes.has(
								roleExternalReferenceCode
							)
						)) ||
					userAccount.accountBriefs.some(
						(accountBrief) =>
							accountBrief.id === account?.id &&
							accountBrief.roleBriefs.some(
								(roleBrief) =>
									roleBrief.name === ACCOUNT_ADMINISTRATOR
							)
					)
				);
			};

			return {
				accountExternalReferenceCode:
					account?.externalReferenceCode ?? '',
				accountName: account?.name ?? '',
				contactEmailAddresses: [
					...new Set(
						userAccounts
							.filter(isContact)
							.map(({emailAddress}) => emailAddress.toLowerCase())
					),
				].sort(),
				externalReferenceCode: project.externalReferenceCode,
				majorVersion:
					project.r_productVersionToProject_c_productVersion
						?.productVersion ?? '',
				name: project.name,
			};
		})
		.sort(
			(subscription1, subscription2) =>
				subscription1.accountName.localeCompare(
					subscription2.accountName
				) || subscription1.name.localeCompare(subscription2.name)
		);
}

export default function useSecurityAnnouncementSubscriptions() {
	const {data, error, isLoading} = useSWR(
		'security-announcement-subscriptions',
		fetchSecurityAnnouncementSubscriptions,
		{revalidateOnFocus: false}
	);

	return {error, loading: isLoading, subscriptions: data ?? []};
}
