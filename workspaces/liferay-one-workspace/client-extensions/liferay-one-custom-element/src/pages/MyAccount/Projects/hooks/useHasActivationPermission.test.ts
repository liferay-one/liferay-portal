/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {useOneContext} from '~/context/OneContextProvider';
import {useFetch} from '~/hooks/useFetch';
import {PROJECT_ADMIN_ERC} from '~/pages/MyAccount/ProjectMembers/projectRoles';
import {useActivationKeySummary} from '~/pages/MyAccount/Projects/LicenseKeys/hooks/useActivationKeySummary';
import {ONE_TIME_PURCHASES} from '~/pages/MyAccount/Projects/utils/constants';
import {
	ACCOUNT_ADMINISTRATOR,
	LIFERAY_SALES,
	PARTNER_MANAGER,
	PARTNER_MEMBER,
} from '~/utils/accountRoleConstants';

import {
	useHasActivationPermission,
	useHasLicenseKeyPermission,
} from './useHasActivationPermission';

vi.mock('~/context/OneContextProvider', () => ({
	useOneContext: vi.fn(),
}));

vi.mock('~/hooks/useFetch', () => ({
	useFetch: vi.fn(),
}));

const {mockedUseActivationKeyScope} = vi.hoisted(() => ({
	mockedUseActivationKeyScope: vi.fn(),
}));

vi.mock(
	'~/pages/MyAccount/Projects/LicenseKeys/hooks/useActivationKeyScope',
	() => ({
		useActivationKeyScope: mockedUseActivationKeyScope,
	})
);

vi.mock(
	'~/pages/MyAccount/Projects/LicenseKeys/hooks/useActivationKeySummary',
	() => ({
		useActivationKeySummary: vi.fn(),
	})
);

vi.mock('~/services/liferay/liferay', () => ({
	Liferay: {
		ThemeDisplay: {
			getUserId: () => '42',
		},
	},
}));

const mockedUseActivationKeySummary = vi.mocked(useActivationKeySummary);
const mockedUseFetch = vi.mocked(useFetch);
const mockedUseOneContext = vi.mocked(useOneContext);

function mockContext({
	accountRoleNames = [],
	myUserAccount,
	userAccountModel = {},
}: {
	accountRoleNames?: string[];
	myUserAccount?: unknown;
	userAccountModel?: Record<string, unknown>;
}) {
	mockedUseOneContext.mockReturnValue({
		myUserAccount:
			myUserAccount === undefined
				? {
						accountBriefs: [
							{
								externalReferenceCode: 'ACCNT-1',
								roleBriefs: accountRoleNames.map((name) => ({
									name,
								})),
							},
						],
						id: 42,
					}
				: myUserAccount,
		userAccountModel: {
			hasAccountRoleName: (roleName: string) =>
				accountRoleNames.includes(roleName),
			...userAccountModel,
		},
	} as unknown as ReturnType<typeof useOneContext>);
}

function mockMembership({
	isLoading = false,
	roleExternalReferenceCode,
}: {
	isLoading?: boolean;
	roleExternalReferenceCode?: string;
}) {
	mockedUseFetch.mockReturnValue({
		data: roleExternalReferenceCode
			? {items: [{roleExternalReferenceCode}]}
			: {items: []},
		isLoading,
	} as unknown as ReturnType<typeof useFetch>);
}

function mockSummary({
	loading = false,
	provisionable,
}: {
	loading?: boolean;
	provisionable?: boolean;
}) {
	mockedUseActivationKeySummary.mockReturnValue({
		error: undefined,
		loading,
		summary:
			provisionable === undefined
				? undefined
				: {cloudNativeKeyTypes: [], generatable: true, provisionable},
	} as unknown as ReturnType<typeof useActivationKeySummary>);
}

function getRequestedURL() {
	return mockedUseFetch.mock.calls[0][0];
}

describe('[HOOK-MYACCOUNT-PROJECTS-USEHASACTIVATIONPERMISSION] useHasActivationPermission', () => {
	beforeEach(() => {
		mockedUseFetch.mockReset();
		mockedUseOneContext.mockReset();
		mockedUseActivationKeyScope.mockReturnValue({
			projectExternalReferenceCode: 'PRJCT-1',
		});
		mockMembership({});
	});

	it.each([
		'canManageAllAccounts',
		'isAccountAdministrator',
		'isProvisioningWorker',
	])('grants access to %s without a membership request', (roleFlag) => {
		mockContext({userAccountModel: {[roleFlag]: true}});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(getRequestedURL()).toBeNull();
		expect(result.current).toEqual({
			hasActivationPermission: true,
			loading: false,
		});
	});

	it('grants access to a project admin membership', () => {
		mockContext({});
		mockMembership({roleExternalReferenceCode: PROJECT_ADMIN_ERC});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(getRequestedURL()).toBe('/o/c/projectmemberships');
		expect(mockedUseFetch.mock.calls[0][1]).toMatchObject({
			params: {
				filter: [
					"r_projectToProjectMembership_c_projectERC eq 'PRJCT-1'",
					"r_userToProjectMembership_userId eq '42'",
					`roleExternalReferenceCode eq '${PROJECT_ADMIN_ERC}'`,
				].join(' and '),
				pageSize: 1,
			},
		});
		expect(result.current).toEqual({
			hasActivationPermission: true,
			loading: false,
		});
	});

	it('denies access to a member without a project admin membership', () => {
		mockContext({});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(result.current.hasActivationPermission).toBe(false);
	});

	it('denies access to a member with another project role', () => {
		mockContext({});
		mockMembership({roleExternalReferenceCode: 'C_PROJECT_MEMBER'});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(result.current.hasActivationPermission).toBe(false);
	});

	it('denies Liferay Staff without a project admin membership', () => {
		mockContext({userAccountModel: {isLiferayStaff: true}});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(getRequestedURL()).toBe('/o/c/projectmemberships');
		expect(result.current.hasActivationPermission).toBe(false);
	});

	it('denies the partner manager account role', () => {
		mockContext({accountRoleNames: [PARTNER_MANAGER]});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(getRequestedURL()).toBe('/o/c/projectmemberships');
		expect(result.current.hasActivationPermission).toBe(false);
	});

	it('reports the membership loading state', () => {
		mockContext({});
		mockMembership({isLoading: true});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(result.current).toEqual({
			hasActivationPermission: false,
			loading: true,
		});
	});

	it('holds loading until the user account loads', () => {
		mockContext({
			myUserAccount: null,
			userAccountModel: {canManageAllAccounts: true},
		});

		const {result} = renderHook(() =>
			useHasActivationPermission('PRJCT-1')
		);

		expect(result.current).toEqual({
			hasActivationPermission: false,
			loading: true,
		});
	});

	it('skips the membership request without a project external reference code', () => {
		mockContext({});

		renderHook(() => useHasActivationPermission(''));

		expect(getRequestedURL()).toBeNull();
	});
});

describe('[HOOK-MYACCOUNT-PROJECTS-USEHASACTIVATIONPERMISSION] useHasLicenseKeyPermission', () => {
	beforeEach(() => {
		mockedUseActivationKeySummary.mockReset();
		mockedUseFetch.mockReset();
		mockedUseOneContext.mockReset();
		mockedUseActivationKeyScope.mockReturnValue({
			projectExternalReferenceCode: 'PRJCT-1',
		});
		mockMembership({});
		mockSummary({provisionable: true});
	});

	it('grants access to a provisioning worker without a membership request', () => {
		mockContext({userAccountModel: {isProvisioningWorker: true}});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(getRequestedURL()).toBeNull();
		expect(result.current).toEqual({
			hasActivationPermission: true,
			hasGeneratePermission: true,
			loading: false,
		});
	});

	it('grants access to the partner manager account role without a membership request', () => {
		mockContext({accountRoleNames: [PARTNER_MANAGER]});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(getRequestedURL()).toBeNull();
		expect(result.current).toEqual({
			hasActivationPermission: true,
			hasGeneratePermission: true,
			loading: false,
		});
	});

	it('grants access to a project admin membership', () => {
		mockContext({});
		mockMembership({roleExternalReferenceCode: PROJECT_ADMIN_ERC});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(result.current.hasActivationPermission).toBe(true);
	});

	it('denies activation access but keeps generate access for other users on a project', () => {
		mockContext({accountRoleNames: ['Account Member']});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(result.current.hasActivationPermission).toBe(false);
		expect(result.current.hasGeneratePermission).toBe(true);
	});

	it('grants access to a license key manager account role on One Time Purchases without a membership request', () => {
		mockContext({accountRoleNames: [LIFERAY_SALES]});

		mockedUseActivationKeyScope.mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-1',
		});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission(ONE_TIME_PURCHASES)
		);

		expect(getRequestedURL()).toBeNull();
		expect(result.current).toEqual({
			hasActivationPermission: true,
			hasGeneratePermission: true,
			loading: false,
		});
	});

	it('denies a license key manager account role on a project', () => {
		mockContext({accountRoleNames: [LIFERAY_SALES]});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(result.current.hasActivationPermission).toBe(false);
	});

	it('denies other users on One Time Purchases without a membership request', () => {
		mockContext({accountRoleNames: ['Account Member']});

		mockedUseActivationKeyScope.mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-1',
		});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission(ONE_TIME_PURCHASES)
		);

		expect(getRequestedURL()).toBeNull();
		expect(result.current.hasActivationPermission).toBe(false);
		expect(result.current.hasGeneratePermission).toBe(false);
	});

	it('keeps only generate access for a partner role on One Time Purchases', () => {
		mockContext({accountRoleNames: [PARTNER_MEMBER]});

		mockedUseActivationKeyScope.mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-1',
		});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission(ONE_TIME_PURCHASES)
		);

		expect(result.current.hasActivationPermission).toBe(false);
		expect(result.current.hasGeneratePermission).toBe(true);
	});

	it('denies generate access for a partner role on another account', () => {
		mockContext({accountRoleNames: [PARTNER_MEMBER]});

		mockedUseActivationKeyScope.mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-2',
		});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission(ONE_TIME_PURCHASES)
		);

		expect(result.current.hasGeneratePermission).toBe(false);
	});

	it('grants access to an account administrator of the route account on One Time Purchases', () => {
		mockContext({
			myUserAccount: {
				accountBriefs: [
					{
						externalReferenceCode: 'ACCNT-2',
						roleBriefs: [{name: ACCOUNT_ADMINISTRATOR}],
					},
				],
				id: 42,
			},
			userAccountModel: {isAccountAdministrator: false},
		});

		mockedUseActivationKeyScope.mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-2',
		});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission(ONE_TIME_PURCHASES)
		);

		expect(getRequestedURL()).toBeNull();
		expect(result.current.hasActivationPermission).toBe(true);
	});

	it('denies activation access to an account administrator of another account on One Time Purchases', () => {
		mockContext({
			accountRoleNames: [PARTNER_MEMBER],
			userAccountModel: {isAccountAdministrator: true},
		});

		mockedUseActivationKeyScope.mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-1',
		});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission(ONE_TIME_PURCHASES)
		);

		expect(result.current.hasActivationPermission).toBe(false);
		expect(result.current.hasGeneratePermission).toBe(true);
	});

	it('denies activation access to a partner manager of another account on One Time Purchases', () => {
		mockContext({accountRoleNames: [PARTNER_MANAGER]});

		mockedUseActivationKeyScope.mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-2',
		});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission(ONE_TIME_PURCHASES)
		);

		expect(result.current.hasActivationPermission).toBe(false);
	});

	it('keeps only generate access when the account does not allow self provisioning', () => {
		mockContext({accountRoleNames: [PARTNER_MANAGER]});
		mockSummary({provisionable: false});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(mockedUseActivationKeySummary).toHaveBeenCalledWith(
			{projectExternalReferenceCode: 'PRJCT-1'},
			true
		);
		expect(result.current).toEqual({
			hasActivationPermission: false,
			hasGeneratePermission: true,
			loading: false,
		});
	});

	it('holds loading until the summary loads', () => {
		mockContext({accountRoleNames: [PARTNER_MANAGER]});
		mockSummary({loading: true});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(result.current.loading).toBe(true);
	});

	it('keeps access when the summary does not load', () => {
		mockContext({accountRoleNames: [PARTNER_MANAGER]});
		mockSummary({});

		const {result} = renderHook(() =>
			useHasLicenseKeyPermission('PRJCT-1')
		);

		expect(result.current).toEqual({
			hasActivationPermission: true,
			hasGeneratePermission: true,
			loading: false,
		});
	});

	it('skips the summary for users without activation permission', () => {
		mockContext({accountRoleNames: ['Account Member']});

		renderHook(() => useHasLicenseKeyPermission('PRJCT-1'));

		expect(mockedUseActivationKeySummary).toHaveBeenCalledWith(
			{projectExternalReferenceCode: 'PRJCT-1'},
			false
		);
	});
});
