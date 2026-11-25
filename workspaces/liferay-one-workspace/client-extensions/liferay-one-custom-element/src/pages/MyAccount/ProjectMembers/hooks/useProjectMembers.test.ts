/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {useProjectMembers} from './useProjectMembers';

const mocks = vi.hoisted(() => ({
	contactRoles: {
		contactRoleExternalReferenceCodesByProjectId: new Map<
			number,
			string[]
		>(),
		loading: false,
	},
	fetchResponses: {} as Record<
		string,
		{data?: unknown; isLoading?: boolean; mutate?: () => Promise<void>}
	>,
	liferay: {
		CommerceContext: {
			account: {accountId: 7 as number | null},
		},
		ThemeDisplay: {
			getUserId: () => '10',
		},
	},
	oneContext: {
		userAccountModel: {
			hasAccountRoleName: () => false,
			isAccountMember: true,
		},
	},
	projectOrders: {
		error: undefined as unknown,
		loading: false,
		placedOrders: [] as unknown[],
	},
	useFetch: vi.fn(),
	useObjectItems: vi.fn(),
}));

vi.mock('~/context/OneContextProvider', () => ({
	useOneContext: () => mocks.oneContext,
}));

vi.mock('~/hooks/useFetch', () => ({
	useFetch: mocks.useFetch,
}));

vi.mock('~/hooks/useObjectItems', () => ({
	default: mocks.useObjectItems,
}));

vi.mock('~/hooks/useProjectCommerce', () => ({
	useAccountProjectContactRoles: () => mocks.contactRoles,
}));

vi.mock('~/hooks/useProjectOrders', async (importOriginal) => ({
	...(await importOriginal<typeof import('~/hooks/useProjectOrders')>()),
	useProjectOrders: () => mocks.projectOrders,
}));

vi.mock('~/services/liferay/liferay', () => ({
	Liferay: mocks.liferay,
}));

const PROJECTS_URL = '/o/c/projects';
const MEMBERSHIPS_URL = '/o/c/projectmemberships';
const USER_ACCOUNTS_URL =
	'/o/headless-admin-user/v1.0/accounts/7/user-accounts';
const ACCOUNT_ROLES_URL =
	'/o/headless-admin-user/v1.0/accounts/7/account-roles';

function membership(
	id: number,
	projectExternalReferenceCode: string,
	userId: number,
	roleExternalReferenceCode: string
) {
	return {
		id,
		r_projectToProjectMembership_c_projectERC: projectExternalReferenceCode,
		r_userToProjectMembership_userId: userId,
		roleExternalReferenceCode,
	};
}

function userAccount(
	id: number,
	name: string,
	roleBriefs: {id: number; name: string}[]
) {
	return {
		accountBriefs: [
			{id: 99, roleBriefs: [{id: 500, name: 'Other Account Role'}]},
			{id: 7, roleBriefs},
		],
		emailAddress: `${name || 'unnamed'}@example.com`,
		id,
		name,
	};
}

function order(projectName: string) {
	return {customFields: {projectName}};
}

function setDefaultResponses() {
	mocks.projectOrders = {
		error: undefined,
		loading: false,
		placedOrders: [order('Alpha'), order('Beta'), order('Gamma')],
	};

	mocks.fetchResponses = {
		[ACCOUNT_ROLES_URL]: {
			data: {
				items: [
					{
						externalReferenceCode: 'ROLE_TECH',
						name: 'Technical Contact',
					},
					{
						externalReferenceCode: 'ROLE_BILLING',
						name: 'Billing Contact',
					},
					{externalReferenceCode: '', name: 'No ERC Role'},
				],
			},
		},
		[MEMBERSHIPS_URL]: {
			data: {
				items: [
					membership(1, 'PRJ-A', 10, 'C_PROJECT_USER'),
					membership(2, 'PRJ-A', 11, 'C_PROJECT_ADMIN'),
					membership(3, 'PRJ-A', 12, 'C_UNKNOWN_ROLE'),
					membership(4, 'PRJ-A', 13, 'C_PROJECT_REQUESTER'),
					membership(5, 'PRJ-B', 10, 'C_PROJECT_USER'),
					membership(6, 'PRJ-A', 10, 'ROLE_TECH'),
					membership(7, 'PRJ-A', 11, 'ROLE_BILLING'),
					membership(8, 'PRJ-B', 10, 'ROLE_TECH'),
				],
			},
		},
		[PROJECTS_URL]: {
			data: {
				items: [
					{externalReferenceCode: 'PRJ-A', id: 100, name: 'Alpha'},
					{externalReferenceCode: 'PRJ-B', id: 200, name: 'Beta'},
					{externalReferenceCode: 'PRJ-C', id: 300, name: 'Gamma'},
				],
			},
		},
		[USER_ACCOUNTS_URL]: {
			data: {
				items: [
					userAccount(10, 'Zoe', [
						{id: 1, name: 'Technical Contact'},
						{id: 2, name: 'Account Member'},
					]),
					userAccount(11, 'Adam', [{id: 3, name: 'Billing Contact'}]),
					userAccount(13, '', []),
				],
			},
		},
	};
}

describe('[HOOK-MYACCOUNT-PROJECTMEMBERS-USEPROJECTMEMBERS] useProjectMembers', () => {
	beforeEach(() => {
		mocks.liferay.CommerceContext.account.accountId = 7;
		mocks.oneContext.userAccountModel.isAccountMember = true;
		mocks.contactRoles = {
			contactRoleExternalReferenceCodesByProjectId: new Map([
				[100, ['ROLE_TECH', 'ROLE_MISSING']],
				[200, ['ROLE_BILLING']],
			]),
			loading: false,
		};
		mocks.useFetch.mockReset();
		mocks.useFetch.mockImplementation((url: string | null) => ({
			data: undefined,
			isLoading: false,
			mutate: vi.fn(() => Promise.resolve()),
			...(url ? mocks.fetchResponses[url] : {}),
		}));

		mocks.useObjectItems.mockReset();
		mocks.useObjectItems.mockImplementation((path: string | null) => {
			const {data, error, isLoading, mutate} = mocks.useFetch(path) ?? {};

			return {
				error,
				items: data?.items,
				loading: isLoading,
				revalidate: mutate,
			};
		});

		setDefaultResponses();
	});

	it('does not fetch anything without an account', () => {
		mocks.liferay.CommerceContext.account.accountId = null;

		const {result} = renderHook(() => useProjectMembers());

		for (const [url] of mocks.useFetch.mock.calls) {
			expect(url).toBeNull();
		}

		expect(result.current.rows).toEqual([]);
		expect(result.current.accountMemberOptions).toEqual([]);
	});

	it('exposes the account members as options', () => {
		const {result} = renderHook(() => useProjectMembers());

		expect(result.current.accountMemberOptions).toEqual([
			{
				email: 'Zoe@example.com',
				name: 'Zoe',
				userId: 10,
			},
			{
				email: 'Adam@example.com',
				name: 'Adam',
				userId: 11,
			},
			{
				email: 'unnamed@example.com',
				name: '',
				userId: 13,
			},
		]);
	});

	it('names the administrators of the current account, skipping an empty name, so that a project without a project admin can show whom to contact', () => {
		mocks.fetchResponses[USER_ACCOUNTS_URL] = {
			data: {
				items: [
					userAccount(10, 'Zoe', [{id: 1, name: 'Account Member'}]),
					userAccount(11, 'Adam', [
						{id: 2, name: 'Account Administrator'},
					]),
					userAccount(12, 'Pia', [
						{id: 3, name: 'Partner Account Admin'},
					]),
					userAccount(13, '', [
						{id: 4, name: 'Account Administrator'},
					]),
				],
			},
		};

		const {result} = renderHook(() => useProjectMembers());

		expect(result.current.accountAdministratorNames).toEqual([
			'Adam',
			'Pia',
		]);
	});

	it('flags hasProjectAdmin only for projects with a project admin member', () => {
		const {result} = renderHook(() => useProjectMembers());

		expect(
			result.current.rows.map(
				({externalReferenceCode, hasProjectAdmin}) => [
					externalReferenceCode,
					hasProjectAdmin,
				]
			)
		).toEqual([
			['PRJ-A', true],
			['PRJ-B', false],
			['PRJ-C', false],
		]);
	});

	it('groups memberships by project and keeps only members with a known project role', () => {
		const {result} = renderHook(() => useProjectMembers());

		const [alpha, beta, gamma] = result.current.rows;

		expect(alpha.members.map(({membershipId}) => membershipId)).toEqual([
			2, 1, 4,
		]);
		expect(beta.members.map(({userId}) => userId)).toEqual([10]);
		expect(gamma.members).toEqual([]);
	});

	it('hides a project that has no placed order', () => {
		mocks.projectOrders.placedOrders = [
			order('Alpha'),
			{customFields: {salesforceProjectId: 'PRJ-C'}},
		];

		const {result} = renderHook(() => useProjectMembers());

		expect(
			result.current.rows.map(
				({externalReferenceCode}) => externalReferenceCode
			)
		).toEqual(['PRJ-A', 'PRJ-C']);
	});

	it('lists every project when the orders cannot be read', () => {
		mocks.projectOrders = {
			error: new Error('Unable to read orders'),
			loading: false,
			placedOrders: [],
		};

		const {result} = renderHook(() => useProjectMembers());

		expect(
			result.current.rows.map(
				({externalReferenceCode}) => externalReferenceCode
			)
		).toEqual(['PRJ-A', 'PRJ-B', 'PRJ-C']);
	});

	it('reports loading while the orders load', () => {
		mocks.projectOrders = {...mocks.projectOrders, loading: true};

		const {result} = renderHook(() => useProjectMembers());

		expect(result.current.loading).toBe(true);
	});

	it('lists only the projects of the current user without an account role', () => {
		mocks.oneContext.userAccountModel.isAccountMember = false;

		const {result} = renderHook(() => useProjectMembers());

		expect(
			result.current.rows.map(
				({externalReferenceCode}) => externalReferenceCode
			)
		).toEqual(['PRJ-A', 'PRJ-B']);
	});

	it('lists available designations per project from the contact roles', () => {
		const {result} = renderHook(() => useProjectMembers());

		expect(
			result.current.rows.map(
				({availableDesignations}) => availableDesignations
			)
		).toEqual([
			[
				{externalReferenceCode: 'ROLE_TECH', name: 'Technical Contact'},
				{
					externalReferenceCode: 'ROLE_BILLING',
					name: 'Billing Contact',
				},
			],
			[
				{
					externalReferenceCode: 'ROLE_BILLING',
					name: 'Billing Contact',
				},
				{externalReferenceCode: 'ROLE_TECH', name: 'Technical Contact'},
			],
			[],
		]);
	});

	it('keeps a designation that the project no longer offers so that it can be removed', () => {
		mocks.contactRoles = {
			contactRoleExternalReferenceCodesByProjectId: new Map([[100, []]]),
			loading: false,
		};
		mocks.fetchResponses[MEMBERSHIPS_URL].data = {
			items: [
				membership(1, 'PRJ-A', 10, 'C_PROJECT_USER'),
				membership(2, 'PRJ-A', 10, 'ROLE_TECH'),
				membership(3, 'PRJ-A', 12, 'ROLE_BILLING'),
			],
		};

		const {result} = renderHook(() => useProjectMembers());

		const [alpha] = result.current.rows;

		expect(alpha.availableDesignations).toEqual([
			{externalReferenceCode: 'ROLE_TECH', name: 'Technical Contact'},
		]);
		expect(alpha.members[0].designations).toEqual(['ROLE_TECH']);
	});

	it('reads designations from the memberships of each project only', () => {
		mocks.contactRoles = {
			contactRoleExternalReferenceCodesByProjectId: new Map([
				[100, ['ROLE_TECH']],
				[200, ['ROLE_TECH']],
			]),
			loading: false,
		};
		mocks.fetchResponses[MEMBERSHIPS_URL].data = {
			items: [
				membership(1, 'PRJ-A', 10, 'C_PROJECT_USER'),
				membership(2, 'PRJ-A', 10, 'ROLE_TECH'),
				membership(3, 'PRJ-B', 10, 'C_PROJECT_USER'),
			],
		};

		const {result} = renderHook(() => useProjectMembers());

		const [alpha, beta] = result.current.rows;

		expect(alpha.members[0].designations).toEqual(['ROLE_TECH']);
		expect(beta.members[0].designations).toEqual([]);
	});

	it('reports loading when any query is loading', () => {
		mocks.fetchResponses[MEMBERSHIPS_URL].isLoading = true;

		const {rerender, result} = renderHook(() => useProjectMembers());

		expect(result.current.loading).toBe(true);

		mocks.fetchResponses[MEMBERSHIPS_URL].isLoading = false;
		mocks.contactRoles = {...mocks.contactRoles, loading: true};

		rerender();

		expect(result.current.loading).toBe(true);

		mocks.contactRoles = {...mocks.contactRoles, loading: false};

		rerender();

		expect(result.current.loading).toBe(false);
	});

	it('resolves member details and lists the designations each member holds on the project', () => {
		const {result} = renderHook(() => useProjectMembers());

		expect(result.current.rows[0].members).toEqual([
			{
				designations: ['ROLE_BILLING'],
				email: 'Adam@example.com',
				membershipId: 2,
				name: 'Adam',
				roleExternalReferenceCode: 'C_PROJECT_ADMIN',
				userId: 11,
			},
			{
				designations: ['ROLE_TECH'],
				email: 'Zoe@example.com',
				membershipId: 1,
				name: 'Zoe',
				roleExternalReferenceCode: 'C_PROJECT_USER',
				userId: 10,
			},
			{
				designations: [],
				email: 'unnamed@example.com',
				membershipId: 4,
				name: '',
				roleExternalReferenceCode: 'C_PROJECT_REQUESTER',
				userId: 13,
			},
		]);
		expect(result.current.rows[1].members[0].designations).toEqual([
			'ROLE_TECH',
		]);
	});

	it('revalidates memberships and user accounts on mutate', async () => {
		const mutateMemberships = vi.fn(() => Promise.resolve());
		const mutateUserAccounts = vi.fn(() => Promise.resolve());

		mocks.fetchResponses[MEMBERSHIPS_URL].mutate = mutateMemberships;
		mocks.fetchResponses[USER_ACCOUNTS_URL].mutate = mutateUserAccounts;

		const {result} = renderHook(() => useProjectMembers());

		await result.current.mutate();

		expect(mutateMemberships).toHaveBeenCalledTimes(1);
		expect(mutateUserAccounts).toHaveBeenCalledTimes(1);
	});

	it('reads every page of the memberships and the account user accounts', () => {
		renderHook(() => useProjectMembers());

		expect(mocks.useObjectItems).toHaveBeenCalledWith(
			MEMBERSHIPS_URL,
			expect.objectContaining({
				filter: "r_accountEntryToProjectMembership_accountEntryId eq '7'",
			})
		);
		expect(mocks.useObjectItems).toHaveBeenCalledWith(USER_ACCOUNTS_URL, {
			sort: 'givenName:asc',
		});
	});

	it('sorts members by name with unnamed members last', () => {
		mocks.fetchResponses[MEMBERSHIPS_URL].data = {
			items: [
				membership(1, 'PRJ-A', 13, 'C_PROJECT_USER'),
				membership(2, 'PRJ-A', 10, 'C_PROJECT_USER'),
				membership(3, 'PRJ-A', 99, 'C_PROJECT_USER'),
				membership(4, 'PRJ-A', 11, 'C_PROJECT_USER'),
			],
		};

		const {result} = renderHook(() => useProjectMembers());

		expect(result.current.rows[0].members.map(({name}) => name)).toEqual([
			'Adam',
			'Zoe',
			'',
			'',
		]);
	});
});
