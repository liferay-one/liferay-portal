/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useSWR, {SWRConfiguration} from 'swr';
import {useDataQuery} from '~/hooks/useDataQuery';
import HeadlessCommerceDeliveryOrder, {
	PLACED_ORDER_ITEMS_PAGE_SIZE,
} from '~/services/headless/HeadlessCommerceDeliveryOrder';
import {Liferay} from '~/services/liferay/liferay';
import Accounts from '~/services/spring-boot/Accounts';

import type {APIResponse, DataQuery} from '~/types/api';
import type {PlacedOrder} from '~/types/orders';

const MAX_PAGES = 20;

const SPRING_BOOT_PAGE_SIZE_MAX = 200;

type Props = {
	accountExternalReferenceCode?: string;
	accountId: number | string;
	fetchAllPages?: boolean;
	filter?: string;
	orderTypeExternalReferenceCodes?: string[];
	page: number;
	pageSize: number;
	restrictFields?: string;
	shouldFetch?: boolean;
};

const usePlacedOrder = (
	accountExternalReferenceCode: string | undefined,
	orderId: number | string,
	swrOptions?: SWRConfiguration
) =>
	useSWR(
		orderId
			? accountExternalReferenceCode
				? `/placed-order/${accountExternalReferenceCode}/${orderId}`
				: `/placed-order/${orderId}`
			: null,
		async () =>
			accountExternalReferenceCode
				? Accounts.getPlacedOrdersByPlacedOrderId(
						accountExternalReferenceCode,
						orderId
					)
				: HeadlessCommerceDeliveryOrder.getPlacedOrder(orderId),
		swrOptions
	);

const placedOrdersQuery = ({
	accountExternalReferenceCode,
	accountId,
	fetchAllPages = false,
	filter,
	orderTypeExternalReferenceCodes,
	page,
	pageSize,
	restrictFields,
	shouldFetch = true,
}: Props): DataQuery<APIResponse<PlacedOrder>> => {
	const channelId = Liferay.CommerceContext.commerceChannelId;

	return {
		fetcher: async () => {
			if (accountExternalReferenceCode && filter) {
				throw new Error(
					'The placed orders of an account external reference code do not support a filter'
				);
			}

			const requestPageSize = accountExternalReferenceCode
				? Math.min(pageSize, SPRING_BOOT_PAGE_SIZE_MAX)
				: pageSize;

			const getPage = (currentPage: number) =>
				accountExternalReferenceCode
					? Accounts.getPlacedOrders(
							accountExternalReferenceCode,
							new URLSearchParams({
								channelId: String(channelId),
								page: currentPage.toString(),
								pageSize: requestPageSize.toString(),
								...(restrictFields && {restrictFields}),
							})
						)
					: HeadlessCommerceDeliveryOrder.getPlacedOrders(
							channelId,
							accountId,
							new URLSearchParams({
								...(filter && {filter}),
								'nestedFields': 'placedOrderItems',
								'page': currentPage.toString(),
								'pageSize': requestPageSize.toString(),
								'placedOrderItems.pageSize':
									PLACED_ORDER_ITEMS_PAGE_SIZE,
								...(restrictFields && {restrictFields}),
								'sort': 'createDate:desc',
							})
						);

			const response = await getPage(page);

			const items = [...response.items];

			if (fetchAllPages && response.totalCount > items.length) {
				const lastPage = Math.min(
					Math.ceil(response.totalCount / requestPageSize),
					page + MAX_PAGES - 1
				);

				const remainingPages = await Promise.all(
					Array.from({length: lastPage - page}, (_, index) =>
						getPage(page + index + 1)
					)
				);

				remainingPages.forEach((remainingPage) =>
					items.push(...remainingPage.items)
				);
			}

			return {
				...response,
				items: items.filter(({orderTypeExternalReferenceCode}) =>
					orderTypeExternalReferenceCodes?.length
						? orderTypeExternalReferenceCodes.includes(
								orderTypeExternalReferenceCode
							)
						: true
				),
			} as APIResponse<PlacedOrder>;
		},
		key:
			shouldFetch && channelId
				? `/placed-orders/${accountExternalReferenceCode ?? accountId}/${page}/${pageSize}/${fetchAllPages}/${filter ?? ''}/${restrictFields ?? ''}`
				: null,
	};
};

const usePlacedOrders = (props: Props) =>
	useDataQuery(placedOrdersQuery(props));

export {placedOrdersQuery, usePlacedOrder, usePlacedOrders};
