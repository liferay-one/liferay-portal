/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useFetch} from '~/hooks/useFetch';

import useProjectSecurityAnnouncements from './useProjectSecurityAnnouncements';

const mocks = vi.hoisted(() => ({
	account: undefined as {id: number} | undefined,
	loading: false,
}));

vi.mock('~/context/AccountContext', () => ({
	useAccount: () => ({account: mocks.account, loading: mocks.loading}),
}));

vi.mock('~/hooks/useFetch', () => ({
	useFetch: vi.fn(() => ({
		data: undefined,
		error: undefined,
		isLoading: false,
		mutate: vi.fn(),
	})),
}));

describe('[HOOK-MYACCOUNT-ACCOUNTDETAILS-USEPROJECTSECURITYANNOUNCEMENTS] useProjectSecurityAnnouncements', () => {
	beforeEach(() => {
		mocks.account = {id: 7};
		mocks.loading = false;
	});

	afterEach(() => {
		vi.clearAllMocks();
	});

	it('reads the projects of the account of the route', () => {
		renderHook(() => useProjectSecurityAnnouncements());

		expect(useFetch).toHaveBeenCalledWith(
			'/o/c/projects',
			expect.objectContaining({
				params: expect.objectContaining({
					filter: "r_accountEntryToProject_accountEntryId eq '7'",
				}),
			})
		);
	});

	it('returns the ID of the account of the route', () => {
		const {result} = renderHook(() => useProjectSecurityAnnouncements());

		expect(result.current.accountId).toBe(7);
	});

	it('makes no request when the account of the route does not resolve', () => {
		mocks.account = undefined;
		mocks.loading = true;

		const {result} = renderHook(() => useProjectSecurityAnnouncements());

		expect(useFetch).toHaveBeenCalledWith(null, expect.anything());
		expect(result.current.isLoading).toBe(true);
	});

	it('returns the major version and the subscription of each project', () => {
		vi.mocked(useFetch).mockReturnValue({
			data: {
				items: [
					{
						externalReferenceCode: 'PRJCT-1',
						id: 1,
						name: 'Alpha',
						r_productVersionToProject_c_productVersionERC:
							'DXP 7.4',
						subscribeToSecurityAnnouncements: true,
					},
					{externalReferenceCode: 'PRJCT-2', id: 2, name: 'Beta'},
				],
			},
			error: undefined,
			isLoading: false,
			isValidating: false,
			mutate: vi.fn(),
			revalidate: vi.fn(),
		});

		const {result} = renderHook(() => useProjectSecurityAnnouncements());

		expect(result.current.projects).toEqual([
			{
				externalReferenceCode: 'PRJCT-1',
				id: 1,
				name: 'Alpha',
				productVersionExternalReferenceCode: 'DXP 7.4',
				subscribeToSecurityAnnouncements: true,
			},
			{
				externalReferenceCode: 'PRJCT-2',
				id: 2,
				name: 'Beta',
				productVersionExternalReferenceCode: '',
				subscribeToSecurityAnnouncements: false,
			},
		]);
	});
});
