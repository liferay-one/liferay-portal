/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {beforeEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import {usageOverageOrderInspectionQuery} from './usageOverageOrderInspectionQuery';

const mocks = vi.hoisted(() => ({fetcher: vi.fn()}));

vi.mock('~/services/fetcher/fetcher', () => ({default: mocks.fetcher}));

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

	it('has no key before the external reference codes are known, and a key with the version after', () => {
		expect(usageOverageOrderInspectionQuery(null).key).toBeNull();
		expect(usageOverageOrderInspectionQuery([], '1-2').key).toBe(
			'/usage-overage-order-inspection/1-2'
		);
	});

	it('reads each order by its external reference code with a fields projection, and keeps only the orders that exist', async () => {
		mocks.fetcher.mockImplementation(async (url: string) => {
			if (url.includes('ORDER_B')) {
				throw toError(404, 'Not Found');
			}

			return {externalReferenceCode: 'ORDER/A', id: 302};
		});

		const {overageOrders} = await usageOverageOrderInspectionQuery([
			'ORDER/A',
			'ORDER_B',
		]).fetcher();

		const urls = mocks.fetcher.mock.calls.map(
			([url]) => new URL(url, 'http://x')
		);

		expect(urls.map(({pathname}) => pathname)).toEqual([
			'/o/headless-commerce-admin-order/v1.0/orders/by-externalReferenceCode/ORDER%2FA',
			'/o/headless-commerce-admin-order/v1.0/orders/by-externalReferenceCode/ORDER_B',
		]);
		expect(urls[0].searchParams.get('fields')).toBe(
			'externalReferenceCode,id,orderItems.externalReferenceCode,orderItems.skuExternalReferenceCode,orderStatus,orderStatusInfo'
		);
		expect(urls[0].searchParams.get('nestedFields')).toBe('orderItems');
		expect(overageOrders).toEqual({
			items: [{externalReferenceCode: 'ORDER/A', id: 302}],
			totalCount: 1,
		});
	});

	it('keeps the error of an order that did not load', async () => {
		mocks.fetcher.mockRejectedValue(toError(403, 'Forbidden'));

		const {overageOrders} = await usageOverageOrderInspectionQuery([
			'ORDER_A',
		]).fetcher();

		expect(overageOrders).toEqual({
			error: '403 Forbidden',
			items: [],
			totalCount: 0,
		});
	});

	it('sends no request, and marks the orders as not complete, for more than 50 orders', async () => {
		const externalReferenceCodes = Array.from(
			{length: 51},
			(_, position) => `ORDER_${position}`
		);

		const {overageOrders} = await usageOverageOrderInspectionQuery(
			externalReferenceCodes
		).fetcher();

		expect(mocks.fetcher).not.toHaveBeenCalled();
		expect(overageOrders).toEqual({
			items: [],
			totalCount: 51,
			truncated: true,
		});
	});
});
