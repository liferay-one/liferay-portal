/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useDataQuery} from '~/hooks/useDataQuery';
import {queryGraphQL} from '~/services/graphql/GraphQL';
import {Liferay} from '~/services/liferay/liferay';
import {OrderWorkflowStatusCode} from '~/utils/orderUtils';

import useProjectLicensingSettings, {
	projectLicensingSettingsQuery,
} from './useProjectLicensingSettings';

type QueryResult = {data?: unknown; error?: Error; isLoading: boolean};

const mocks = vi.hoisted(() => ({
	account: undefined as
		| {externalReferenceCode: string; id: number}
		| undefined,
	loading: false,
	orders: {isLoading: false} as QueryResult,
	projects: {isLoading: false} as QueryResult,
}));

vi.mock('~/context/AccountContext', () => ({
	useAccount: () => ({account: mocks.account, loading: mocks.loading}),
}));

vi.mock('~/hooks/useDataQuery', () => ({
	useDataQuery: vi.fn(({key}: {key: string | null}) => {
		if (key?.startsWith('/placed-orders/')) {
			return mocks.orders;
		}

		if (key?.startsWith('/graphql/projects/')) {
			return mocks.projects;
		}

		return {data: undefined, isLoading: false};
	}),
}));

vi.mock('~/services/graphql/GraphQL', async (importOriginal) => ({
	...(await importOriginal<typeof import('~/services/graphql/GraphQL')>()),
	queryGraphQL: vi.fn(),
}));

const PROJECTS = [
	{externalReferenceCode: 'PRJCT-ACTIVE', name: 'Active'},
	{externalReferenceCode: 'PRJCT-CLOSED-LOST', name: 'Closed Lost'},
	{externalReferenceCode: 'PRJCT-EXPIRED', name: 'Expired'},
	{externalReferenceCode: 'PRJCT-FUTURE', name: 'Future'},
	{externalReferenceCode: 'PRJCT-NO-ORDER', name: 'No Order'},
];

function getQueryKeys() {
	return vi.mocked(useDataQuery).mock.calls.map(([query]) => query.key);
}

function getProjectExternalReferenceCodes(
	projects: {externalReferenceCode: string}[]
) {
	return projects.map((project) => project.externalReferenceCode);
}

function toPlacedOrder(
	projectExternalReferenceCode: string,
	{
		customStatus = 'Approved',
		endDate,
		startDate,
	}: {customStatus?: string; endDate: string; startDate: string}
) {
	return {
		customFields: {salesforceProjectId: projectExternalReferenceCode},
		orderStatusInfo: {code: OrderWorkflowStatusCode.COMPLETED},
		placedOrderItems: [{customFields: {customStatus, endDate, startDate}}],
	};
}

describe('[HOOK-MYACCOUNT-ACCOUNTADMIN-USEPROJECTLICENSINGSETTINGS] useProjectLicensingSettings', () => {
	beforeEach(() => {
		Liferay.CommerceContext.account = undefined;
		Liferay.CommerceContext.commerceChannelId = '42';

		mocks.account = {externalReferenceCode: 'ACCNT-7', id: 7};
		mocks.orders = {data: {items: [], totalCount: 0}, isLoading: false};
		mocks.projects = {
			data: {items: PROJECTS, totalCount: PROJECTS.length},
			isLoading: false,
		};
	});

	afterEach(() => {
		vi.clearAllMocks();

		mocks.account = undefined;
		mocks.loading = false;
	});

	it('reads the licensing settings of every project of the account', async () => {
		vi.mocked(queryGraphQL).mockResolvedValue({
			projects: {items: [], totalCount: 0},
		});

		await projectLicensingSettingsQuery(7).fetcher();

		const selection = vi.mocked(queryGraphQL).mock.calls[0][0];

		expect(selection).toContain(
			"r_accountEntryToProject_accountEntryId eq '7'"
		);
		expect(selection).toContain(
			'allowComplimentary allowPermanentLicenses allowSelfProvisioning'
		);
		expect(selection).toContain('page: 1, pageSize: 200');
	});

	it('reads every page of the projects of the account', async () => {
		vi.mocked(queryGraphQL)
			.mockResolvedValueOnce({
				projects: {
					items: [{externalReferenceCode: 'PRJCT-001'}],
					totalCount: 401,
				},
			})
			.mockResolvedValueOnce({
				projects: {
					items: [{externalReferenceCode: 'PRJCT-002'}],
					totalCount: 401,
				},
			})
			.mockResolvedValueOnce({
				projects: {
					items: [{externalReferenceCode: 'PRJCT-003'}],
					totalCount: 401,
				},
			});

		const response = await projectLicensingSettingsQuery(7).fetcher();

		expect(
			response.items.map((item) => item.externalReferenceCode)
		).toEqual(['PRJCT-001', 'PRJCT-002', 'PRJCT-003']);
		expect(vi.mocked(queryGraphQL)).toHaveBeenCalledTimes(3);
		expect(vi.mocked(queryGraphQL).mock.calls[2][0]).toContain(
			'page: 3, pageSize: 200'
		);
	});

	it('makes no request and stays loading before the account of the route resolves', () => {
		mocks.account = undefined;
		mocks.loading = true;

		const {result} = renderHook(() => useProjectLicensingSettings());

		expect(getQueryKeys()).toEqual([null, null]);
		expect(result.current.isLoading).toBe(true);
	});

	it('stops loading when the account of the route does not resolve', () => {
		mocks.account = undefined;

		const {result} = renderHook(() => useProjectLicensingSettings());

		expect(getQueryKeys()).toEqual([null, null]);
		expect(result.current.isLoading).toBe(false);
	});

	it('keys the projects and the placed orders by the account of the route when the user has no current commerce account', () => {
		const {result} = renderHook(() => useProjectLicensingSettings());

		expect(getQueryKeys()).toEqual([
			expect.stringMatching(/^\/placed-orders\/ACCNT-7\//),
			'/graphql/projects/7/licensing-settings',
		]);
		expect(result.current.isLoading).toBe(false);
	});

	it('stays loading while the placed orders load', () => {
		mocks.orders = {isLoading: true};

		const {result} = renderHook(() => useProjectLicensingSettings());

		expect(result.current.isLoading).toBe(true);
	});

	it('lists only the projects that have an active or future purchase', () => {
		mocks.orders = {
			data: {
				items: [
					toPlacedOrder('PRJCT-ACTIVE', {
						endDate: '2999-01-01',
						startDate: '2000-01-01',
					}),
					toPlacedOrder('PRJCT-CLOSED-LOST', {
						customStatus: 'Canceled',
						endDate: '2999-01-01',
						startDate: '2000-01-01',
					}),
					toPlacedOrder('PRJCT-EXPIRED', {
						endDate: '2001-01-01',
						startDate: '2000-01-01',
					}),
					toPlacedOrder('PRJCT-FUTURE', {
						endDate: '2999-01-01',
						startDate: '2998-01-01',
					}),
				],
				totalCount: 4,
			},
			isLoading: false,
		};

		const {result} = renderHook(() => useProjectLicensingSettings());

		expect(
			getProjectExternalReferenceCodes(result.current.projects)
		).toEqual(['PRJCT-ACTIVE', 'PRJCT-FUTURE']);
	});

	it('lists every project when the placed orders cannot be read', () => {
		mocks.orders = {error: new Error('Forbidden'), isLoading: false};

		const {result} = renderHook(() => useProjectLicensingSettings());

		expect(
			getProjectExternalReferenceCodes(result.current.projects)
		).toEqual(getProjectExternalReferenceCodes(PROJECTS));
	});

	it('lists every project when there is no commerce channel to read the placed orders from', () => {
		Liferay.CommerceContext.commerceChannelId = '';

		const {result} = renderHook(() => useProjectLicensingSettings());

		expect(getQueryKeys()[0]).toBeNull();
		expect(
			getProjectExternalReferenceCodes(result.current.projects)
		).toEqual(getProjectExternalReferenceCodes(PROJECTS));
	});
});
