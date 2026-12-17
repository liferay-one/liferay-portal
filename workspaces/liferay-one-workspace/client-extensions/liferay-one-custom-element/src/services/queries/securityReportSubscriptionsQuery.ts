/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import FetcherError from '~/services/fetcher/FetcherError';
import SearchBuilder from '~/services/fetcher/SearchBuilder';
import fetchAllPages from '~/services/fetcher/fetchAllPages';

import type {UserAccount} from '~/types/accounts';
import type {DataQuery} from '~/types/api';
import type {SecurityReportSubscription} from '~/types/securityReportSubscription';

type SecurityReportSubscriptionItem = {
	creator?: {id: number; name: string};
	dateCreated: string;
	productVersions: {key: string; name: string}[];
};

type SecurityReportUnsubscriptionItem = {
	creator?: {id: number};
	dateCreated: string;
};

const USER_IDS_PER_REQUEST = 50;

async function fetchItems<Item>(
	path: string,
	parameters: Record<string, string>
) {
	const {failedPageCount, items, truncated} = await fetchAllPages<Item>(
		path,
		parameters
	);

	if (failedPageCount || truncated) {
		throw new FetcherError('Unable to fetch every page');
	}

	return items;
}

async function fetchUserAccounts(userIds: number[]) {
	const userAccounts = await Promise.all(
		Array.from(
			{length: Math.ceil(userIds.length / USER_IDS_PER_REQUEST)},
			(_, index) =>
				userIds.slice(
					index * USER_IDS_PER_REQUEST,
					(index + 1) * USER_IDS_PER_REQUEST
				)
		).map((chunk) =>
			fetchItems<UserAccount>(
				'/o/headless-admin-user/v1.0/user-accounts',
				{
					fields: 'accountBriefs.name,emailAddress,id',
					filter: SearchBuilder.in('id', chunk.map(String)),
				}
			)
		)
	);

	return new Map(
		userAccounts.flat().map((userAccount) => [userAccount.id, userAccount])
	);
}

async function fetchSecurityReportSubscriptions(): Promise<
	SecurityReportSubscription[]
> {
	const [securityReportSubscriptions, securityReportUnsubscriptions] =
		await Promise.all([
			fetchItems<SecurityReportSubscriptionItem>(
				'/o/c/securityreportsubscriptions',
				{
					fields: 'creator,dateCreated,productVersions',
					sort: 'dateCreated:desc',
				}
			),
			fetchItems<SecurityReportUnsubscriptionItem>(
				'/o/c/securityreportunsubscriptions',
				{
					fields: 'creator,dateCreated',
					filter: SearchBuilder.ne('requestStatus', 'completed'),
				}
			),
		]);

	const unsubscriptionDatesByUserId = new Map<number, string>();

	for (const {creator, dateCreated} of securityReportUnsubscriptions) {
		if (
			creator &&
			dateCreated > (unsubscriptionDatesByUserId.get(creator.id) ?? '')
		) {
			unsubscriptionDatesByUserId.set(creator.id, dateCreated);
		}
	}

	const latestSecurityReportSubscriptions = [
		...new Map(
			securityReportSubscriptions
				.filter(
					(
						securityReportSubscription
					): securityReportSubscription is SecurityReportSubscriptionItem & {
						creator: {id: number; name: string};
					} => Boolean(securityReportSubscription.creator)
				)
				.reverse()
				.map((securityReportSubscription) => [
					securityReportSubscription.creator.id,
					securityReportSubscription,
				])
		).values(),
	].filter(
		({creator, dateCreated}) =>
			dateCreated > (unsubscriptionDatesByUserId.get(creator.id) ?? '')
	);

	if (!latestSecurityReportSubscriptions.length) {
		return [];
	}

	const userAccounts = await fetchUserAccounts(
		latestSecurityReportSubscriptions.map(({creator}) => creator.id)
	);

	return latestSecurityReportSubscriptions
		.map(({creator, dateCreated, productVersions}) => {
			const userAccount = userAccounts.get(creator.id);

			return {
				accountNames: (userAccount?.accountBriefs ?? [])
					.map(({name}) => name)
					.sort(),
				dateCreated,
				emailAddress: userAccount?.emailAddress ?? '',
				name: creator.name,
				productVersions: productVersions.map(({name}) => name),
			};
		})
		.sort((securityReportSubscription1, securityReportSubscription2) =>
			securityReportSubscription1.name.localeCompare(
				securityReportSubscription2.name
			)
		);
}

export const securityReportSubscriptionsQuery: DataQuery<
	SecurityReportSubscription[]
> = {
	fetcher: fetchSecurityReportSubscriptions,
	key: '/security-report-subscriptions',
};
