/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {beforeEach, describe, expect, it, vi} from 'vitest';

import {securityReportSubscriptionsQuery} from './securityReportSubscriptionsQuery';

const mocks = vi.hoisted(() => ({fetcher: vi.fn()}));

vi.mock('~/services/fetcher/fetcher', () => ({default: mocks.fetcher}));

function getFetcherURL(pathname: string) {
	const fetcherURL = mocks.fetcher.mock.calls
		.map(([url]) => new URL(url, 'http://x'))
		.find((url) => url.pathname === pathname);

	if (!fetcherURL) {
		throw new Error(`No request was sent to ${pathname}`);
	}

	return fetcherURL;
}

function mockResponses(
	securityReportSubscriptions: unknown[],
	userAccounts: unknown[],
	securityReportUnsubscriptions: unknown[] = []
) {
	mocks.fetcher.mockImplementation(async (url: string) => {
		const {pathname} = new URL(url, 'http://x');

		const items =
			pathname === '/o/c/securityreportsubscriptions'
				? securityReportSubscriptions
				: pathname === '/o/c/securityreportunsubscriptions'
					? securityReportUnsubscriptions
					: userAccounts;

		return {items, totalCount: items.length};
	});
}

describe('[CLIENT-QUERIES-SECURITYREPORTSUBSCRIPTIONSQUERY] securityReportSubscriptionsQuery', () => {
	beforeEach(() => {
		mocks.fetcher.mockReset();
	});

	it('gives no rows and reads no users when no one is subscribed', async () => {
		mockResponses([], []);

		expect(await securityReportSubscriptionsQuery.fetcher()).toEqual([]);
		expect(mocks.fetcher).toHaveBeenCalledTimes(2);
	});

	it('keeps the newest subscription of each user and adds the email address and accounts', async () => {
		mockResponses(
			[
				{
					creator: {id: 2, name: 'Zoe'},
					dateCreated: '2026-12-17T10:00:00Z',
					productVersions: [{key: '2026Q4', name: '2026.Q4'}],
				},
				{
					creator: {id: 1, name: 'Ann'},
					dateCreated: '2026-12-16T10:00:00Z',
					productVersions: [
						{key: '2026Q4', name: '2026.Q4'},
						{key: '74', name: '7.4'},
					],
				},
				{
					creator: {id: 2, name: 'Zoe'},
					dateCreated: '2026-12-15T10:00:00Z',
					productVersions: [{key: '74', name: '7.4'}],
				},
			],
			[
				{
					accountBriefs: [{name: 'Beta'}, {name: 'Alpha'}],
					emailAddress: 'ann@example.com',
					id: 1,
				},
				{accountBriefs: [], emailAddress: 'zoe@example.com', id: 2},
			]
		);

		expect(await securityReportSubscriptionsQuery.fetcher()).toEqual([
			{
				accountNames: ['Alpha', 'Beta'],
				dateCreated: '2026-12-16T10:00:00Z',
				emailAddress: 'ann@example.com',
				name: 'Ann',
				productVersions: ['2026.Q4', '7.4'],
			},
			{
				accountNames: [],
				dateCreated: '2026-12-17T10:00:00Z',
				emailAddress: 'zoe@example.com',
				name: 'Zoe',
				productVersions: ['2026.Q4'],
			},
		]);
	});

	it('reads the users by their IDs as quoted values', async () => {
		mockResponses(
			[
				{
					creator: {id: 7, name: 'Ann'},
					dateCreated: '2026-12-16T10:00:00Z',
					productVersions: [],
				},
			],
			[]
		);

		await securityReportSubscriptionsQuery.fetcher();

		expect(
			getFetcherURL(
				'/o/headless-admin-user/v1.0/user-accounts'
			).searchParams.get('filter')
		).toBe("id in ('7')");
	});

	it('gives an empty email address and no accounts for a user that does not exist', async () => {
		mockResponses(
			[
				{
					creator: {id: 7, name: 'Ann'},
					dateCreated: '2026-12-16T10:00:00Z',
					productVersions: [],
				},
			],
			[]
		);

		expect(await securityReportSubscriptionsQuery.fetcher()).toEqual([
			{
				accountNames: [],
				dateCreated: '2026-12-16T10:00:00Z',
				emailAddress: '',
				name: 'Ann',
				productVersions: [],
			},
		]);
	});

	it('leaves out a subscription that has no creator', async () => {
		mockResponses(
			[
				{
					dateCreated: '2026-12-16T10:00:00Z',
					productVersions: [],
				},
			],
			[]
		);

		expect(await securityReportSubscriptionsQuery.fetcher()).toEqual([]);
	});

	it('leaves out a user whose unsubscription is not completed and is newer than the subscription', async () => {
		mockResponses(
			[
				{
					creator: {id: 1, name: 'Ann'},
					dateCreated: '2026-12-16T10:00:00Z',
					productVersions: [],
				},
				{
					creator: {id: 2, name: 'Zoe'},
					dateCreated: '2026-12-16T10:00:00Z',
					productVersions: [],
				},
			],
			[{accountBriefs: [], emailAddress: 'zoe@example.com', id: 2}],
			[
				{creator: {id: 1}, dateCreated: '2026-12-17T10:00:00Z'},
				{creator: {id: 2}, dateCreated: '2026-12-15T10:00:00Z'},
				{dateCreated: '2026-12-17T10:00:00Z'},
			]
		);

		const securityReportSubscriptions =
			await securityReportSubscriptionsQuery.fetcher();

		expect(
			securityReportSubscriptions.map(({emailAddress}) => emailAddress)
		).toEqual(['zoe@example.com']);
		expect(
			getFetcherURL(
				'/o/c/securityreportunsubscriptions'
			).searchParams.get('filter')
		).toBe("requestStatus ne 'completed'");
	});

	it('fails when the subscriptions do not load completely', async () => {
		mocks.fetcher.mockResolvedValue({items: [], totalCount: 1});

		await expect(
			securityReportSubscriptionsQuery.fetcher()
		).rejects.toThrow('Unable to fetch every page');
	});
});
