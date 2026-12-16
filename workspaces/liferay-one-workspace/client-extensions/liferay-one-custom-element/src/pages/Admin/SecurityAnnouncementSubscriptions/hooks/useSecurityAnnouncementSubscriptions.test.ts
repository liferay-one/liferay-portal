/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {beforeEach, describe, expect, it, vi} from 'vitest';
import fetchAllPages from '~/services/fetcher/fetchAllPages';

import {fetchSecurityAnnouncementSubscriptions} from './useSecurityAnnouncementSubscriptions';

vi.mock('~/services/fetcher/fetchAllPages', () => ({default: vi.fn()}));

const ACCOUNT = {externalReferenceCode: 'ACCNT-1', id: 7, name: 'Omni'};

const PROJECTS = [
	{
		externalReferenceCode: 'PRJCT-2',
		name: 'Beta',
		r_accountEntryToProject_accountEntry: ACCOUNT,
		r_productVersionToProject_c_productVersion: {
			productVersion: 'DXP 2026.Q2',
		},
	},
	{
		externalReferenceCode: 'PRJCT-1',
		name: 'Alpha',
		r_accountEntryToProject_accountEntry: ACCOUNT,
	},
];

const MEMBERSHIPS = [
	membership('PRJCT-2', 1, 'C_PROJECT_ADMIN'),
	membership('PRJCT-2', 2, 'C_PROJECT_USER'),
	membership('PRJCT-2', 2, 'C_SECURITY_INCIDENT_CONTACT'),
	membership('PRJCT-2', 3, 'C_SECURITY_INCIDENT_CONTACT'),
	membership('PRJCT-1', 2, 'C_PROJECT_ADMIN'),
];

const USER_ACCOUNTS = [
	userAccount(1, 'Admin@Omni.com', ['Account Member']),
	userAccount(2, 'contact@omni.com', ['Account Administrator']),
	userAccount(3, 'former@omni.com', ['Account Member']),
	userAccount(4, 'owner@omni.com', ['Account Administrator']),
];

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

function userAccount(id: number, emailAddress: string, roleNames: string[]) {
	return {
		accountBriefs: [
			{
				id: ACCOUNT.id,
				roleBriefs: roleNames.map((name) => ({name})),
			},
		],
		emailAddress,
		id,
	};
}

function mockPages(items: Record<string, unknown[]>, failedPageCount = 0) {
	vi.mocked(fetchAllPages).mockImplementation(async (path: string) => {
		const pageItems =
			Object.entries(items).find(([prefix]) =>
				path.startsWith(prefix)
			)?.[1] ?? [];

		return {
			failedPageCount,
			items: pageItems,
			totalCount: pageItems.length,
			truncated: false,
		} as Awaited<ReturnType<typeof fetchAllPages>>;
	});
}

describe('[HOOK-ADMIN-SECURITYANNOUNCEMENTSUBSCRIPTIONS-USESECURITYANNOUNCEMENTSUBSCRIPTIONS] useSecurityAnnouncementSubscriptions', () => {
	beforeEach(() => {
		vi.clearAllMocks();

		mockPages({
			'/o/c/projectmemberships': MEMBERSHIPS,
			'/o/c/projects': PROJECTS,
			'/o/headless-admin-user/v1.0/accounts/7/user-accounts':
				USER_ACCOUNTS,
		});
	});

	it('reads the subscribed projects, their memberships, and the users of their accounts', async () => {
		await fetchSecurityAnnouncementSubscriptions();

		expect(fetchAllPages).toHaveBeenCalledWith('/o/c/projects', {
			filter: 'subscribeToSecurityAnnouncements eq true',
			nestedFields: 'accountEntryToProject,productVersionToProject',
		});
		expect(fetchAllPages).toHaveBeenCalledWith(
			'/o/c/projectmemberships',
			expect.objectContaining({
				filter: expect.stringContaining(
					"r_projectToProjectMembership_c_projectERC in ('PRJCT-2','PRJCT-1')"
				),
			})
		);
		expect(fetchAllPages).toHaveBeenCalledTimes(3);
	});

	it('returns the project admins, account administrators, and Security Incident Contacts of each project once, sorted by account and project', async () => {
		expect(await fetchSecurityAnnouncementSubscriptions()).toEqual([
			{
				accountExternalReferenceCode: 'ACCNT-1',
				accountName: 'Omni',
				contactEmailAddresses: ['contact@omni.com', 'owner@omni.com'],
				externalReferenceCode: 'PRJCT-1',
				majorVersion: '',
				name: 'Alpha',
			},
			{
				accountExternalReferenceCode: 'ACCNT-1',
				accountName: 'Omni',
				contactEmailAddresses: [
					'admin@omni.com',
					'contact@omni.com',
					'owner@omni.com',
				],
				externalReferenceCode: 'PRJCT-2',
				majorVersion: 'DXP 2026.Q2',
				name: 'Beta',
			},
		]);
	});

	it('makes no other request when no project is subscribed', async () => {
		mockPages({});

		expect(await fetchSecurityAnnouncementSubscriptions()).toEqual([]);
		expect(fetchAllPages).toHaveBeenCalledTimes(1);
	});

	it('fails when a page does not load', async () => {
		mockPages({'/o/c/projects': PROJECTS}, 1);

		await expect(
			fetchSecurityAnnouncementSubscriptions()
		).rejects.toThrow();
	});
});
