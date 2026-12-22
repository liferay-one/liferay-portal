/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {beforeEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import {usageOverageOrderInspectionQuery} from './usageOverageOrderInspectionQuery';

const mocks = vi.hoisted(() => ({fetcher: vi.fn()}));

vi.mock('~/services/fetcher/fetcher', () => ({default: mocks.fetcher}));

const SCOPE = {
	dateFrom: '2026-07-01T00:00:00.000Z',
	dateTo: '2026-10-01T00:00:00.000Z',
	externalReferenceCodes: ['OVERAGE_PROJECT_1_2026_Q3'],
	projectIds: [300],
};

function toOrderedUsageReport(
	commerceOrderId: number,
	dateFrom = '2026-07-01T00:00:00Z'
) {
	return {
		commerceOrderId,
		dateFrom,
		id: commerceOrderId,
		r_projectToUsageReport_c_projectERC: 'PROJECT-1',
	};
}

function mockFetcher(
	usageReports: unknown,
	getOrder: (pathname: string) => unknown
) {
	mocks.fetcher.mockImplementation(async (url: string) => {
		const {pathname} = new URL(url, 'http://x');

		const response = pathname.endsWith('/usagereports')
			? usageReports
			: getOrder(pathname);

		if (response instanceof Error) {
			throw response;
		}

		return response;
	});
}

function getRequestedURLs() {
	return mocks.fetcher.mock.calls.map(([url]) => new URL(url, 'http://x'));
}

function toError(status: number, title: string) {
	const error = new FetcherError('error');

	error.info = {title};
	error.status = status;

	return error;
}

describe('[CLIENT-QUERIES-USAGEOVERAGEORDERINSPECTIONQUERY] usageOverageOrderInspectionQuery', () => {
	beforeEach(() => {
		mocks.fetcher.mockReset();
	});

	it('has no key before the scope is known, and a key with the version after', () => {
		expect(usageOverageOrderInspectionQuery(null).key).toBeNull();
		expect(usageOverageOrderInspectionQuery(SCOPE, '1-2').key).toBe(
			'/usage-overage-order-inspection/1-2'
		);
	});

	it('reads each order by its external reference code with a fields projection and all its items, and keeps only the orders that exist', async () => {
		mockFetcher({items: [], totalCount: 0}, (pathname) =>
			pathname.endsWith('ORDER_B')
				? toError(404, 'Not Found')
				: {externalReferenceCode: 'ORDER/A', id: 302}
		);

		const {overageOrders} = await usageOverageOrderInspectionQuery({
			...SCOPE,
			externalReferenceCodes: ['ORDER/A', 'ORDER_B'],
		}).fetcher();

		const urls = getRequestedURLs().filter(({pathname}) =>
			pathname.includes('/orders/')
		);

		expect(urls.map(({pathname}) => pathname)).toEqual([
			'/o/headless-commerce-admin-order/v1.0/orders/by-externalReferenceCode/ORDER%2FA',
			'/o/headless-commerce-admin-order/v1.0/orders/by-externalReferenceCode/ORDER_B',
		]);
		expect(urls[0].searchParams.get('fields')).toBe(
			'externalReferenceCode,id,orderItems.customFields,orderItems.externalReferenceCode,orderItems.skuExternalReferenceCode,orderStatus,orderStatusInfo'
		);
		expect(urls[0].searchParams.get('nestedFields')).toBe('orderItems');
		expect(urls[0].searchParams.get('orderItems.pageSize')).toBe('-1');
		expect(overageOrders).toMatchObject({
			items: [{externalReferenceCode: 'ORDER/A', id: 302}],
			totalCount: 1,
		});
		expect(overageOrders.error).toBeUndefined();
		expect(overageOrders.truncated).toBeFalsy();
	});

	it('reads the usage reports with an order of the projects and the quarters in one request, and each of their other orders one time by its ID', async () => {
		const usageReports = [302, 303, 303, 304].map((commerceOrderId) =>
			toOrderedUsageReport(commerceOrderId)
		);

		mockFetcher({items: usageReports, totalCount: 4}, (pathname) => {
			if (pathname.endsWith('/304')) {
				return toError(404, 'Not Found');
			}

			return pathname.endsWith('/303')
				? {externalReferenceCode: '006TH0000', id: 303}
				: {externalReferenceCode: 'OVERAGE_PROJECT_1_2026_Q3', id: 302};
		});

		const {orderedUsageReports, overageOrders} =
			await usageOverageOrderInspectionQuery({
				...SCOPE,
				projectIds: [300, 301],
			}).fetcher();

		const urls = getRequestedURLs();

		const usageReportURLs = urls.filter(({pathname}) =>
			pathname.endsWith('/usagereports')
		);

		expect(usageReportURLs).toHaveLength(1);
		expect(
			usageReportURLs[0].searchParams.get('filter')?.replace(/\s+/g, ' ')
		).toBe(
			"commerceOrderId gt 0 and dateFrom ge 2026-07-01T00:00:00.000Z and dateFrom lt 2026-10-01T00:00:00.000Z and ( r_projectToUsageReport_c_projectId eq '300' or r_projectToUsageReport_c_projectId eq '301' )"
		);
		expect(
			urls
				.map(({pathname}) => pathname)
				.filter((pathname) => /\/orders\/\d+$/.test(pathname))
		).toEqual([
			'/o/headless-commerce-admin-order/v1.0/orders/303',
			'/o/headless-commerce-admin-order/v1.0/orders/304',
		]);
		expect(orderedUsageReports).toEqual(usageReports);
		expect(overageOrders.items.map(({id}) => id)).toEqual([302, 303]);
	});

	it('keeps the error of an order that did not load', async () => {
		mockFetcher({items: [], totalCount: 0}, () =>
			toError(403, 'Forbidden')
		);

		const {overageOrders} =
			await usageOverageOrderInspectionQuery(SCOPE).fetcher();

		expect(overageOrders).toEqual({
			error: '403 Forbidden',
			items: [],
			totalCount: 0,
		});
	});

	it('keeps the error of the usage reports that did not load, with the orders that did', async () => {
		mockFetcher(toError(500, 'Server Error'), () => ({
			externalReferenceCode: 'OVERAGE_PROJECT_1_2026_Q3',
			id: 302,
		}));

		const {overageOrders} =
			await usageOverageOrderInspectionQuery(SCOPE).fetcher();

		expect(overageOrders).toMatchObject({
			error: '500 Server Error',
			items: [{id: 302}],
		});
	});

	it('reads 50 other orders at most, and marks the orders as not complete', async () => {
		const usageReports = Array.from({length: 51}, (_, position) =>
			toOrderedUsageReport(400 + position)
		);

		mockFetcher({items: usageReports, totalCount: 51}, (pathname) =>
			pathname.endsWith('_Q3')
				? toError(404, 'Not Found')
				: {id: Number(pathname.split('/').pop())}
		);

		const {overageOrders} =
			await usageOverageOrderInspectionQuery(SCOPE).fetcher();

		expect(overageOrders.items).toHaveLength(50);
		expect(overageOrders.truncated).toBe(true);
	});

	it('does not read the orders of the quarters between the quarters of the scope, so that they do not use the limit', async () => {
		mockFetcher(
			{
				items: [
					...Array.from({length: 60}, (_, position) =>
						toOrderedUsageReport(
							400 + position,
							'2026-04-01T00:00:00Z'
						)
					),
					toOrderedUsageReport(303),
				],
				totalCount: 61,
			},
			(pathname) =>
				pathname.endsWith('/303')
					? {externalReferenceCode: '006TH0000', id: 303}
					: toError(404, 'Not Found')
		);

		const {orderedUsageReports, overageOrders} =
			await usageOverageOrderInspectionQuery({
				...SCOPE,
				dateFrom: '2026-01-01T00:00:00.000Z',
			}).fetcher();

		expect(orderedUsageReports?.map(({id}) => id)).toEqual([303]);
		expect(overageOrders.items.map(({id}) => id)).toEqual([303]);
		expect(overageOrders.truncated).toBeFalsy();
	});

	it('sends no request with no project, and for more than 50 orders, which it marks as not complete', async () => {
		expect(
			(
				await usageOverageOrderInspectionQuery({
					externalReferenceCodes: [],
					projectIds: [],
				}).fetcher()
			).overageOrders
		).toEqual({items: [], totalCount: 0});
		expect(
			(
				await usageOverageOrderInspectionQuery({
					...SCOPE,
					externalReferenceCodes: Array.from(
						{length: 51},
						(_, position) => `ORDER_${position}`
					),
				}).fetcher()
			).overageOrders
		).toEqual({items: [], totalCount: 51, truncated: true});
		expect(mocks.fetcher).not.toHaveBeenCalled();
	});
});
