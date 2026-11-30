/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {SWRConfig} from 'swr';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import HeadlessCommerceDeliveryOrder from '~/services/headless/HeadlessCommerceDeliveryOrder';
import {Liferay} from '~/services/liferay/liferay';
import Accounts from '~/services/spring-boot/Accounts';

import {
	placedOrdersQuery,
	usePlacedOrder,
	usePlacedOrders,
} from './usePlacedOrder';

function mockPages(
	totalCount: number,
	itemsForPage: (page: number) => unknown[]
) {
	return vi
		.spyOn(HeadlessCommerceDeliveryOrder, 'getPlacedOrders')
		.mockImplementation((_channelId, _accountId, params) =>
			Promise.resolve({
				items: itemsForPage(Number(params?.get('page'))),
				totalCount,
			} as never)
		);
}

function requestedPages(getPlacedOrders: ReturnType<typeof mockPages>) {
	return getPlacedOrders.mock.calls.map(([, , params]) =>
		params?.get('page')
	);
}

function wrapper({children}: {children: ReactNode}) {
	return (
		<SWRConfig value={{dedupingInterval: 0, provider: () => new Map()}}>
			{children}
		</SWRConfig>
	);
}

describe('[HOOK-USEPLACEDORDER] usePlacedOrder', () => {
	afterEach(() => {
		vi.restoreAllMocks();
	});

	beforeEach(() => {
		Liferay.CommerceContext.commerceChannelId = '3';
	});

	it('pulls every page of an account external reference code through Spring Boot', async () => {
		const getPlacedOrders = vi
			.spyOn(Accounts, 'getPlacedOrders')
			.mockImplementation((_accountExternalReferenceCode, params) =>
				Promise.resolve({
					items: [{id: Number(params?.get('page'))}],
					totalCount: 2,
				} as never)
			);
		const headlessGetPlacedOrders = mockPages(0, () => []);

		const query = placedOrdersQuery({
			accountExternalReferenceCode: 'ACCNT-7',
			accountId: 7,
			fetchAllPages: true,
			page: 1,
			pageSize: 1,
			restrictFields: 'account,name',
		});

		const response = await query.fetcher();

		expect(headlessGetPlacedOrders).not.toHaveBeenCalled();
		expect(
			getPlacedOrders.mock.calls.map(
				([accountExternalReferenceCode, params]) => [
					accountExternalReferenceCode,
					params?.get('page'),
					params?.get('pageSize'),
					params?.get('restrictFields'),
				]
			)
		).toEqual([
			['ACCNT-7', '1', '1', 'account,name'],
			['ACCNT-7', '2', '1', 'account,name'],
		]);
		expect(response.items.map(({id}) => id)).toEqual([1, 2]);
		expect(query.key).toContain('/placed-orders/ACCNT-7/');
	});

	it('caps the Spring Boot page size at 200 and counts the pages with the capped size', async () => {
		const getPlacedOrders = vi
			.spyOn(Accounts, 'getPlacedOrders')
			.mockImplementation(() =>
				Promise.resolve({items: [{id: 1}], totalCount: 450} as never)
			);

		await placedOrdersQuery({
			accountExternalReferenceCode: 'ACCNT-7',
			accountId: 7,
			fetchAllPages: true,
			page: 1,
			pageSize: 500,
		}).fetcher();

		expect(
			getPlacedOrders.mock.calls.map(([, params]) => [
				params?.get('page'),
				params?.get('pageSize'),
			])
		).toEqual([
			['1', '200'],
			['2', '200'],
			['3', '200'],
		]);
	});

	it('rejects a filter with an account external reference code', async () => {
		const getPlacedOrders = vi.spyOn(Accounts, 'getPlacedOrders');

		await expect(
			placedOrdersQuery({
				accountExternalReferenceCode: 'ACCNT-7',
				accountId: 7,
				filter: "orderStatus eq 'pending'",
				page: 1,
				pageSize: 10,
			}).fetcher()
		).rejects.toThrow(
			'The placed orders of an account external reference code do not support a filter'
		);
		expect(getPlacedOrders).not.toHaveBeenCalled();
	});

	it('fetches only the requested page without fetchAllPages', async () => {
		const getPlacedOrders = mockPages(30, (page) => [
			{id: page, orderTypeExternalReferenceCode: 'DXP'},
		]);

		const response = await placedOrdersQuery({
			accountId: 7,
			page: 1,
			pageSize: 10,
		}).fetcher();

		expect(requestedPages(getPlacedOrders)).toEqual(['1']);
		expect(response.items).toEqual([
			{id: 1, orderTypeExternalReferenceCode: 'DXP'},
		]);
	});

	it('pulls the remaining pages with fetchAllPages', async () => {
		const getPlacedOrders = mockPages(30, (page) => [
			{id: page, orderTypeExternalReferenceCode: 'DXP'},
		]);

		const response = await placedOrdersQuery({
			accountId: 7,
			fetchAllPages: true,
			page: 1,
			pageSize: 10,
		}).fetcher();

		expect(requestedPages(getPlacedOrders)).toEqual(['1', '2', '3']);
		expect(response.items.map(({id}) => id)).toEqual([1, 2, 3]);
	});

	it('caps fetchAllPages at 20 pages', async () => {
		const getPlacedOrders = mockPages(1000, (page) => [
			{id: page, orderTypeExternalReferenceCode: 'DXP'},
		]);

		await placedOrdersQuery({
			accountId: 7,
			fetchAllPages: true,
			page: 1,
			pageSize: 10,
		}).fetcher();

		expect(getPlacedOrders).toHaveBeenCalledTimes(20);
	});

	it('does not fetch more pages when the first page holds every order', async () => {
		const getPlacedOrders = mockPages(1, () => [
			{id: 1, orderTypeExternalReferenceCode: 'DXP'},
		]);

		await placedOrdersQuery({
			accountId: 7,
			fetchAllPages: true,
			page: 1,
			pageSize: 10,
		}).fetcher();

		expect(getPlacedOrders).toHaveBeenCalledTimes(1);
	});

	it('keeps only the orders whose type is in orderTypeExternalReferenceCodes', async () => {
		mockPages(3, () => [
			{id: 1, orderTypeExternalReferenceCode: 'DXP'},
			{id: 2, orderTypeExternalReferenceCode: 'AI_HUB'},
			{id: 3, orderTypeExternalReferenceCode: 'SOLUTIONS7'},
		]);

		const response = await placedOrdersQuery({
			accountId: 7,
			orderTypeExternalReferenceCodes: ['AI_HUB', 'SOLUTIONS7'],
			page: 1,
			pageSize: 10,
		}).fetcher();

		expect(response.items.map(({id}) => id)).toEqual([2, 3]);
	});

	it('keeps every order with an empty orderTypeExternalReferenceCodes list', async () => {
		mockPages(2, () => [
			{id: 1, orderTypeExternalReferenceCode: 'DXP'},
			{id: 2, orderTypeExternalReferenceCode: 'AI_HUB'},
		]);

		const response = await placedOrdersQuery({
			accountId: 7,
			orderTypeExternalReferenceCodes: [],
			page: 1,
			pageSize: 10,
		}).fetcher();

		expect(response.items).toHaveLength(2);
	});

	it('adds filter and restrictFields only when given', async () => {
		const getPlacedOrders = mockPages(0, () => []);

		await placedOrdersQuery({accountId: 7, page: 2, pageSize: 5}).fetcher();

		await placedOrdersQuery({
			accountId: 7,
			filter: 'orderStatus eq 0',
			page: 2,
			pageSize: 5,
			restrictFields: 'actions',
		}).fetcher();

		const [withoutOptional, withOptional] = getPlacedOrders.mock.calls.map(
			([, accountId, params]) => ({
				accountId,
				params: Object.fromEntries(params ?? []),
			})
		);

		expect(withoutOptional).toEqual({
			accountId: 7,
			params: {
				'nestedFields': 'placedOrderItems',
				'page': '2',
				'pageSize': '5',
				'placedOrderItems.pageSize': '-1',
				'sort': 'createDate:desc',
			},
		});
		expect(withOptional.params).toEqual({
			'filter': 'orderStatus eq 0',
			'nestedFields': 'placedOrderItems',
			'page': '2',
			'pageSize': '5',
			'placedOrderItems.pageSize': '-1',
			'restrictFields': 'actions',
			'sort': 'createDate:desc',
		});
	});

	it('asks for every item of each order on every page', async () => {
		const getPlacedOrders = mockPages(30, () => []);

		await placedOrdersQuery({
			accountId: 7,
			fetchAllPages: true,
			page: 1,
			pageSize: 10,
		}).fetcher();

		expect(
			getPlacedOrders.mock.calls.map(([, , params]) =>
				params?.get('placedOrderItems.pageSize')
			)
		).toEqual(['-1', '-1', '-1']);
	});

	it('builds no key without a commerce channel', () => {
		Liferay.CommerceContext.commerceChannelId = '';

		expect(
			placedOrdersQuery({
				accountExternalReferenceCode: 'ACCNT-7',
				accountId: 7,
				page: 1,
				pageSize: 10,
			}).key
		).toBeNull();
		expect(
			placedOrdersQuery({accountId: 7, page: 1, pageSize: 10}).key
		).toBeNull();
	});

	it('builds a key from the query options, or null when shouldFetch is false', () => {
		expect(
			placedOrdersQuery({
				accountId: 7,
				filter: 'f',
				page: 1,
				pageSize: 10,
				restrictFields: 'r',
			}).key
		).toBe('/placed-orders/7/1/10/false/f/r');
		expect(
			placedOrdersQuery({
				accountId: 7,
				page: 1,
				pageSize: 10,
				shouldFetch: false,
			}).key
		).toBeNull();
	});

	it('sends no request from usePlacedOrders when shouldFetch is false', async () => {
		const getPlacedOrders = mockPages(0, () => []);

		const {result} = renderHook(
			() =>
				usePlacedOrders({
					accountId: 7,
					page: 1,
					pageSize: 10,
					shouldFetch: false,
				}),
			{wrapper}
		);

		await act(async () => {});

		expect(result.current.data).toBeUndefined();
		expect(getPlacedOrders).not.toHaveBeenCalled();
	});

	it('reads one order through Spring Boot from usePlacedOrder with an account external reference code', async () => {
		const getPlacedOrder = vi.spyOn(
			HeadlessCommerceDeliveryOrder,
			'getPlacedOrder'
		);
		const getPlacedOrdersByPlacedOrderId = vi
			.spyOn(Accounts, 'getPlacedOrdersByPlacedOrderId')
			.mockResolvedValue({id: 5} as never);

		const {result} = renderHook(() => usePlacedOrder('ACCNT-7', 5), {
			wrapper,
		});

		await waitFor(() => expect(result.current.data).toEqual({id: 5}));

		expect(getPlacedOrdersByPlacedOrderId).toHaveBeenCalledWith(
			'ACCNT-7',
			5
		);
		expect(getPlacedOrder).not.toHaveBeenCalled();
	});

	it('sends no request from usePlacedOrder without an order ID', async () => {
		const getPlacedOrder = vi.spyOn(
			HeadlessCommerceDeliveryOrder,
			'getPlacedOrder'
		);

		const {result} = renderHook(() => usePlacedOrder(undefined, 0), {
			wrapper,
		});

		await act(async () => {});

		expect(result.current.data).toBeUndefined();
		expect(getPlacedOrder).not.toHaveBeenCalled();
	});
});
