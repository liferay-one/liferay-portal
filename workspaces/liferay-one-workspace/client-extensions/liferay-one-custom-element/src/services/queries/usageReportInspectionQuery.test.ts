/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {beforeEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import {usageReportInspectionQuery} from './usageReportInspectionQuery';

const mocks = vi.hoisted(() => ({
	fetcher: vi.fn(),
	getSettings: vi.fn(),
}));

vi.mock('~/services/fetcher/fetcher', () => ({default: mocks.fetcher}));

vi.mock('~/services/spring-boot/UsageReports', () => ({
	default: {getSettings: mocks.getSettings},
}));

const SETTINGS = {
	commerceChannelExternalReferenceCode: 'TEST_CHANNEL',
	reviewStatusReadyForReview: 'waitingForReview',
};

const USAGE_REPORTS_PATH = '/o/c/usagereports';

function toCurrenciesPath(accountExternalReferenceCode: string) {
	return `/o/headless-commerce-admin-account/v1.0/accounts/by-externalReferenceCode/${accountExternalReferenceCode}/account-channel-currencies`;
}

function toPage(items: unknown[], totalCount = items.length) {
	return {items, totalCount};
}

function mockResponses(responses: Record<string, unknown>) {
	mocks.fetcher.mockImplementation(async (url: string) => {
		const {pathname} = new URL(url, 'http://x');

		const response = responses[pathname];

		if (response instanceof Error) {
			throw response;
		}

		return response ?? toPage([]);
	});
}

function getRequestedURLs() {
	return mocks.fetcher.mock.calls.map(([url]) => new URL(url, 'http://x'));
}

const WAITING_USAGE_REPORTS = [
	{accountExternalReferenceCode: 'ACCNT-001', id: 1, overageQuantity: 5},
	{accountExternalReferenceCode: 'ACCNT-001', id: 2, overageQuantity: 1},
	{accountExternalReferenceCode: 'ACCNT-002', id: 3, overageQuantity: 5},
];

describe('[CLIENT-QUERIES-USAGEREPORTINSPECTIONQUERY] usageReportInspectionQuery', () => {
	beforeEach(() => {
		mocks.fetcher.mockReset();
		mocks.getSettings.mockReset();
		mocks.getSettings.mockResolvedValue(SETTINGS);
	});

	it('has one shared key', () => {
		expect(usageReportInspectionQuery().key).toBe(
			'/usage-report-inspection'
		);
	});

	it('reads only the usage reports with overage and no order, in the review status that the settings give', async () => {
		mockResponses({});

		const {usageReports} = await usageReportInspectionQuery().fetcher();

		expect(usageReports).toMatchObject({items: [], totalCount: 0});

		const [url] = getRequestedURLs();

		expect(url.pathname).toBe(USAGE_REPORTS_PATH);
		expect(url.searchParams.get('filter')).toBe(
			"commerceOrderId eq 0 and overageQuantity gt 0 and reviewStatus eq 'waitingForReview'"
		);
		expect(url.searchParams.get('fields')?.split(',')).toEqual(
			expect.arrayContaining([
				'commerceOrderId',
				'overageSkuQuantity',
				'r_usageDefinitionToUsageReport_c_usageDefinitionId',
			])
		);
	});

	it('reads the account channel currencies one time for each account of a usage report with overage and no order', async () => {
		mockResponses({
			[USAGE_REPORTS_PATH]: toPage([
				...WAITING_USAGE_REPORTS,
				{
					accountExternalReferenceCode: 'ACCNT-003',
					commerceOrderId: 42,
					id: 4,
					overageQuantity: 5,
				},
				{
					accountExternalReferenceCode: 'ACCNT-004',
					id: 5,
					overageQuantity: 0,
				},
			]),
			[toCurrenciesPath('ACCNT-002')]: toPage([
				{channelExternalReferenceCode: 'TEST_CHANNEL', id: 7},
			]),
		});

		const {accountCurrencyInspection} =
			await usageReportInspectionQuery().fetcher();

		expect(
			accountCurrencyInspection?.accountExternalReferenceCodesWithoutCurrency
		).toEqual(['ACCNT-001']);
		expect(
			getRequestedURLs()
				.map(({pathname}) => pathname)
				.sort()
		).toEqual(
			[
				USAGE_REPORTS_PATH,
				toCurrenciesPath('ACCNT-001'),
				toCurrenciesPath('ACCNT-002'),
			].sort()
		);
	});

	it('reports an account whose read of the account channel currencies fails as unchecked', async () => {
		mockResponses({
			[USAGE_REPORTS_PATH]: toPage(WAITING_USAGE_REPORTS),
			[toCurrenciesPath('ACCNT-002')]: new FetcherError('Forbidden'),
		});

		const {accountCurrencyInspection, usageReports} =
			await usageReportInspectionQuery().fetcher();

		expect(accountCurrencyInspection).toEqual({
			accountExternalReferenceCodesWithUncheckedCurrency: ['ACCNT-002'],
			accountExternalReferenceCodesWithoutCurrency: ['ACCNT-001'],
		});
		expect(usageReports.items).toHaveLength(3);
	});

	it('carries the error of a failed read of the usage reports', async () => {
		mockResponses({
			[USAGE_REPORTS_PATH]: new FetcherError('Forbidden'),
		});

		const {accountCurrencyInspection, usageReports} =
			await usageReportInspectionQuery().fetcher();

		expect(usageReports.error).toBeTruthy();
		expect(accountCurrencyInspection).toEqual({
			accountExternalReferenceCodesWithUncheckedCurrency: [],
			accountExternalReferenceCodesWithoutCurrency: [],
		});
	});

	it('reports an account whose currency is for a different channel', async () => {
		mockResponses({
			[USAGE_REPORTS_PATH]: toPage(WAITING_USAGE_REPORTS),
			[toCurrenciesPath('ACCNT-001')]: toPage([
				{channelExternalReferenceCode: 'OTHER_CHANNEL', id: 7},
			]),
			[toCurrenciesPath('ACCNT-002')]: toPage([
				{channelExternalReferenceCode: 'TEST_CHANNEL', id: 8},
			]),
		});

		const {accountCurrencyInspection} =
			await usageReportInspectionQuery().fetcher();

		expect(
			accountCurrencyInspection?.accountExternalReferenceCodesWithoutCurrency
		).toEqual(['ACCNT-001']);
	});

	it('returns the settings of the sidecar, and fails when they do not load', async () => {
		mockResponses({});

		await expect(
			usageReportInspectionQuery().fetcher()
		).resolves.toMatchObject({settings: SETTINGS});

		mocks.getSettings.mockRejectedValue(new Error('Forbidden'));

		await expect(usageReportInspectionQuery().fetcher()).rejects.toThrow(
			'Forbidden'
		);
	});
});
