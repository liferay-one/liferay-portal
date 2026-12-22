/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {toOverageOrderExternalReferenceCode} from '~/pages/Admin/UsageInspector/utils/overageOrderUtils';
import SearchBuilder from '~/services/fetcher/SearchBuilder';
import fetchInspectedCollection, {
	toErrorMessage,
} from '~/services/fetcher/fetchInspectedCollection';
import HeadlessCommerceAdminOrder from '~/services/headless/HeadlessCommerceAdminOrder';

import type FetcherError from '~/services/fetcher/FetcherError';
import type {DataQuery} from '~/types/api';
import type {
	InspectedOverageOrder,
	InspectedUsageReport,
	UsageOverageOrderInspection,
	UsageOverageOrderScope,
} from '~/types/usageInspection';

const FIELDS = [
	'externalReferenceCode',
	'id',
	'orderItems.customFields',
	'orderItems.externalReferenceCode',
	'orderItems.skuExternalReferenceCode',
	'orderStatus',
	'orderStatusInfo',
].join(',');

const MAX_INSPECTED_OVERAGE_ORDERS = 50;

const STATUS_NOT_FOUND = 404;

const USAGE_REPORT_FIELDS = [
	'commerceOrderId',
	'dateFrom',
	'id',
	'r_projectToUsageReport_c_projectERC',
].join(',');

function getOrderSearchParams() {
	return new URLSearchParams({
		'fields': FIELDS,
		'nestedFields': 'orderItems',
		'orderItems.pageSize': '-1',
	});
}

async function fetchOverageOrder(
	getOverageOrder: () => Promise<InspectedOverageOrder>
) {
	try {
		return await getOverageOrder();
	}
	catch (error) {
		if ((error as FetcherError)?.status === STATUS_NOT_FOUND) {
			return null;
		}

		throw error;
	}
}

async function fetchOverageOrders(
	getOverageOrders: (() => Promise<InspectedOverageOrder>)[]
) {
	const overageOrders = await Promise.all(
		getOverageOrders.map(fetchOverageOrder)
	);

	return overageOrders.filter(
		(overageOrder): overageOrder is InspectedOverageOrder =>
			Boolean(overageOrder)
	);
}

function fetchOrderedUsageReports({
	dateFrom = '',
	dateTo = '',
	projectIds,
}: UsageOverageOrderScope) {
	const searchBuilder = new SearchBuilder()
		.gt('commerceOrderId', 0)
		.and()
		.ge('dateFrom', dateFrom)
		.and()
		.lt('dateFrom', dateTo)
		.and()
		.group('OPEN');

	projectIds.forEach((projectId, position) => {
		if (position) {
			searchBuilder.or();
		}

		searchBuilder.eq('r_projectToUsageReport_c_projectId', projectId);
	});

	return fetchInspectedCollection<InspectedUsageReport>('/o/c/usagereports', {
		fields: USAGE_REPORT_FIELDS,
		filter: searchBuilder.group('CLOSE').build(),
	});
}

async function getUsageOverageOrders(
	scope: UsageOverageOrderScope
): Promise<Omit<UsageOverageOrderInspection, 'loadedAt'>> {
	const {externalReferenceCodes, projectIds} = scope;

	if (externalReferenceCodes.length > MAX_INSPECTED_OVERAGE_ORDERS) {
		return {
			overageOrders: {
				items: [],
				totalCount: externalReferenceCodes.length,
				truncated: true,
			},
		};
	}

	if (!projectIds.length) {
		return {overageOrders: {items: [], totalCount: 0}};
	}

	try {
		const [quarterlyOrders, orderedUsageReports] = await Promise.all([
			fetchOverageOrders(
				externalReferenceCodes.map(
					(externalReferenceCode) => () =>
						HeadlessCommerceAdminOrder.getOrderByExternalReferenceCode<InspectedOverageOrder>(
							externalReferenceCode,
							getOrderSearchParams()
						)
				)
			),
			fetchOrderedUsageReports(scope),
		]);

		const quarterlyOrderIds = new Set(quarterlyOrders.map(({id}) => id));

		const quarterUsageReports = orderedUsageReports.items.filter(
			(usageReport) =>
				externalReferenceCodes.includes(
					toOverageOrderExternalReferenceCode(usageReport) ?? ''
				)
		);

		const otherOrderIds = [
			...new Set(
				quarterUsageReports.map(({commerceOrderId}) =>
					Number(commerceOrderId)
				)
			),
		].filter((orderId) => !quarterlyOrderIds.has(orderId));

		const otherOrders = await fetchOverageOrders(
			otherOrderIds
				.slice(0, MAX_INSPECTED_OVERAGE_ORDERS)
				.map(
					(orderId) => () =>
						HeadlessCommerceAdminOrder.getOrder<InspectedOverageOrder>(
							orderId,
							getOrderSearchParams()
						)
				)
		);

		const items = [...quarterlyOrders, ...otherOrders];

		return {
			orderedUsageReports: quarterUsageReports,
			overageOrders: {
				error: orderedUsageReports.error,
				items,
				totalCount: items.length,
				truncated:
					orderedUsageReports.truncated ||
					otherOrderIds.length > MAX_INSPECTED_OVERAGE_ORDERS,
			},
		};
	}
	catch (error) {
		return {
			overageOrders: {
				error: toErrorMessage(error),
				items: [],
				totalCount: 0,
			},
		};
	}
}

export function usageOverageOrderInspectionQuery(
	scope: UsageOverageOrderScope | null,
	version: number | string = ''
): DataQuery<UsageOverageOrderInspection> {
	return {
		fetcher: async () => ({
			loadedAt: Date.now(),
			...(await getUsageOverageOrders(
				scope ?? {externalReferenceCodes: [], projectIds: []}
			)),
		}),
		key: scope ? `/usage-overage-order-inspection/${version}` : null,
	};
}
