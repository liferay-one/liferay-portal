/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import SearchBuilder from '~/services/fetcher/SearchBuilder';
import fetchInspectedCollection from '~/services/fetcher/fetchInspectedCollection';
import UsageReports from '~/services/spring-boot/UsageReports';
import isWaitingForOverageOrder from '~/utils/isWaitingForOverageOrder';

import type {DataQuery} from '~/types/api';
import type {
	AccountCurrencyInspection,
	InspectedUsageReport,
	UsageReportInspection,
} from '~/types/usageInspection';

type AccountChannelCurrency = {
	channelExternalReferenceCode?: string;
	id: number;
};

const FIELDS = [
	'accountExternalReferenceCode',
	'commerceOrderId',
	'dateFrom',
	'dateTo',
	'externalReferenceCode',
	'id',
	'overageAmount',
	'overageQuantity',
	'overageSkuQuantity',
	'productExternalReferenceCode',
	'r_projectToUsageReport_c_projectERC',
	'r_projectToUsageReport_c_projectId',
	'r_usageDefinitionToUsageReport_c_usageDefinitionId',
	'skuExternalReferenceCode',
].join(',');

const MAX_INSPECTED_ACCOUNTS = 50;

async function getAccountCurrencyInspection(
	usageReports: InspectedUsageReport[],
	commerceChannelExternalReferenceCode: string
): Promise<AccountCurrencyInspection | null> {
	const accountExternalReferenceCodes = [
		...new Set(
			usageReports
				.filter(isWaitingForOverageOrder)
				.map(
					({accountExternalReferenceCode}) =>
						accountExternalReferenceCode
				)
				.filter(
					(
						accountExternalReferenceCode
					): accountExternalReferenceCode is string =>
						Boolean(accountExternalReferenceCode)
				)
		),
	];

	if (accountExternalReferenceCodes.length > MAX_INSPECTED_ACCOUNTS) {
		return null;
	}

	const accountChannelCurrencies = await Promise.all(
		accountExternalReferenceCodes.map((accountExternalReferenceCode) =>
			fetchInspectedCollection<AccountChannelCurrency>(
				`/o/headless-commerce-admin-account/v1.0/accounts/by-externalReferenceCode/${encodeURIComponent(accountExternalReferenceCode)}/account-channel-currencies`
			)
		)
	);

	return {
		accountExternalReferenceCodesWithUncheckedCurrency:
			accountExternalReferenceCodes.filter(
				(_, position) => accountChannelCurrencies[position].error
			),
		accountExternalReferenceCodesWithoutCurrency:
			accountExternalReferenceCodes.filter((_, position) => {
				const {error, items} = accountChannelCurrencies[position];

				return (
					!error &&
					!items.some(
						({channelExternalReferenceCode}) =>
							channelExternalReferenceCode ===
							commerceChannelExternalReferenceCode
					)
				);
			}),
	};
}

async function getUsageReportInspection(): Promise<UsageReportInspection> {
	const settings = await UsageReports.getSettings();

	const usageReports = await fetchInspectedCollection<InspectedUsageReport>(
		'/o/c/usagereports',
		{
			fields: FIELDS,
			filter: new SearchBuilder()
				.eq('commerceOrderId', 0, {unquote: true})
				.and()
				.gt('overageQuantity', 0)
				.and()
				.eq('reviewStatus', settings.reviewStatusReadyForReview)
				.build(),
		}
	);

	return {
		accountCurrencyInspection: await getAccountCurrencyInspection(
			usageReports.items,
			settings.commerceChannelExternalReferenceCode
		),
		loadedAt: Date.now(),
		settings,
		usageReports,
	};
}

export function usageReportInspectionQuery(): DataQuery<UsageReportInspection> {
	return {
		fetcher: getUsageReportInspection,
		key: '/usage-report-inspection',
	};
}
