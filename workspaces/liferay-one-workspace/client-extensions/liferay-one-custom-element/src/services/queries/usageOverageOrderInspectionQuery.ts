/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {toErrorMessage} from '~/services/fetcher/fetchInspectedCollection';
import HeadlessCommerceAdminOrder from '~/services/headless/HeadlessCommerceAdminOrder';

import type FetcherError from '~/services/fetcher/FetcherError';
import type {DataQuery} from '~/types/api';
import type {
	InspectedOverageOrder,
	UsageOverageOrderInspection,
} from '~/types/usageInspection';

const FIELDS = [
	'externalReferenceCode',
	'id',
	'orderItems.externalReferenceCode',
	'orderItems.skuExternalReferenceCode',
	'orderStatus',
	'orderStatusInfo',
].join(',');

const MAX_INSPECTED_OVERAGE_ORDERS = 50;

const STATUS_NOT_FOUND = 404;

async function fetchOverageOrder(externalReferenceCode: string) {
	try {
		return await HeadlessCommerceAdminOrder.getOrderByExternalReferenceCode<InspectedOverageOrder>(
			externalReferenceCode,
			new URLSearchParams({fields: FIELDS, nestedFields: 'orderItems'})
		);
	}
	catch (error) {
		if ((error as FetcherError)?.status === STATUS_NOT_FOUND) {
			return null;
		}

		throw error;
	}
}

async function getOverageOrders(
	externalReferenceCodes: string[]
): Promise<UsageOverageOrderInspection['overageOrders']> {
	if (externalReferenceCodes.length > MAX_INSPECTED_OVERAGE_ORDERS) {
		return {
			items: [],
			totalCount: externalReferenceCodes.length,
			truncated: true,
		};
	}

	try {
		const overageOrders = await Promise.all(
			externalReferenceCodes.map(fetchOverageOrder)
		);

		const items = overageOrders.filter(
			(overageOrder): overageOrder is InspectedOverageOrder =>
				Boolean(overageOrder)
		);

		return {items, totalCount: items.length};
	}
	catch (error) {
		return {error: toErrorMessage(error), items: [], totalCount: 0};
	}
}

export function usageOverageOrderInspectionQuery(
	externalReferenceCodes: string[] | null,
	version: number | string = ''
): DataQuery<UsageOverageOrderInspection> {
	return {
		fetcher: async () => ({
			loadedAt: Date.now(),
			overageOrders: await getOverageOrders(externalReferenceCodes ?? []),
		}),
		key: externalReferenceCodes
			? `/usage-overage-order-inspection/${version}`
			: null,
	};
}
