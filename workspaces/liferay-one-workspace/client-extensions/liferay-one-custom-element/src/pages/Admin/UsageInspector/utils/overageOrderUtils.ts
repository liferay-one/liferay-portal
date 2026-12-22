/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {
	InspectedOverageOrder,
	InspectedUsageReport,
	UsageOverageOrderInspection,
	UsageOverageOrderScope,
	UsageReportInspection,
} from '~/types/usageInspection';

export type OverageOrderIndex = {
	orderIdsByExternalReferenceCode: Map<string, Set<number>>;
	overageOrdersByExternalReferenceCode: Map<string, InspectedOverageOrder>;
	overageOrdersById: Map<number, InspectedOverageOrder>;
};

const MONTHS_PER_QUARTER = 3;

const OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE_PREFIX = 'OVERAGE_';

export const ORDER_STATUS_PENDING = 1;

function getQuarter(date: Date) {
	return Math.floor(date.getUTCMonth() / MONTHS_PER_QUARTER) + 1;
}

function getQuarterStart(dateFrom: string, quarterOffset = 0) {
	const date = new Date(dateFrom);

	return new Date(
		Date.UTC(
			date.getUTCFullYear(),
			(getQuarter(date) - 1 + quarterOffset) * MONTHS_PER_QUARTER,
			1
		)
	).toISOString();
}

function toExternalReferenceCodeSegment(value: string) {
	return value.replaceAll('-', '_').toUpperCase();
}

export function toOverageOrderExternalReferenceCode({
	dateFrom,
	r_projectToUsageReport_c_projectERC: projectExternalReferenceCode,
}: InspectedUsageReport) {
	if (!dateFrom || !projectExternalReferenceCode) {
		return null;
	}

	const date = new Date(dateFrom);

	return [
		`${OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE_PREFIX}${toExternalReferenceCodeSegment(projectExternalReferenceCode)}`,
		date.getUTCFullYear(),
		`Q${getQuarter(date)}`,
	].join('_');
}

export function buildOverageOrderIndex({
	orderedUsageReports = [],
	overageOrders,
}: UsageOverageOrderInspection): OverageOrderIndex {
	const orderIdsByExternalReferenceCode = new Map<string, Set<number>>();

	for (const usageReport of orderedUsageReports) {
		const externalReferenceCode =
			toOverageOrderExternalReferenceCode(usageReport);

		if (!externalReferenceCode || !usageReport.commerceOrderId) {
			continue;
		}

		orderIdsByExternalReferenceCode.set(
			externalReferenceCode,
			new Set([
				...(orderIdsByExternalReferenceCode.get(
					externalReferenceCode
				) ?? []),
				usageReport.commerceOrderId,
			])
		);
	}

	return {
		orderIdsByExternalReferenceCode,
		overageOrdersByExternalReferenceCode: new Map(
			overageOrders.items.map((overageOrder) => [
				overageOrder.externalReferenceCode,
				overageOrder,
			])
		),
		overageOrdersById: new Map(
			overageOrders.items.map((overageOrder) => [
				overageOrder.id,
				overageOrder,
			])
		),
	};
}

export function getEarliestOrderDate(
	quarterlyOrderDayOfMonth: number,
	{dateFrom}: InspectedUsageReport
) {
	if (!dateFrom) {
		return undefined;
	}

	const date = new Date(dateFrom);

	return new Date(
		Date.UTC(
			date.getUTCFullYear(),
			getQuarter(date) * MONTHS_PER_QUARTER,
			quarterlyOrderDayOfMonth
		)
	);
}

export function getYearMonth(date = '') {
	return date.slice(0, 'yyyy-MM'.length);
}

export function isOrderable({
	dateFrom,
	overageSkuQuantity,
	skuExternalReferenceCode,
}: InspectedUsageReport) {
	return Boolean(
		dateFrom && skuExternalReferenceCode && Number(overageSkuQuantity) > 0
	);
}

export function isOverageOrderDue(
	loadedAt: number,
	quarterlyOrderDayOfMonth: number,
	usageReport: InspectedUsageReport
) {
	const earliestOrderDate = getEarliestOrderDate(
		quarterlyOrderDayOfMonth,
		usageReport
	);

	return !earliestOrderDate || earliestOrderDate.getTime() <= loadedAt;
}

export function getOrderKey({
	dateFrom,
	r_projectToUsageReport_c_projectId: projectId,
	skuExternalReferenceCode,
}: InspectedUsageReport) {
	return [projectId, getYearMonth(dateFrom), skuExternalReferenceCode].join(
		'_'
	);
}

export function getOrderKeyCounts(usageReports: InspectedUsageReport[]) {
	const orderKeyCounts = new Map<string, number>();

	for (const usageReport of usageReports.filter(isOrderable)) {
		const orderKey = getOrderKey(usageReport);

		orderKeyCounts.set(orderKey, (orderKeyCounts.get(orderKey) ?? 0) + 1);
	}

	return orderKeyCounts;
}

export function getOverageOrderExternalReferenceCode(
	usageReport: InspectedUsageReport
) {
	return usageReport.accountExternalReferenceCode && isOrderable(usageReport)
		? toOverageOrderExternalReferenceCode(usageReport)
		: null;
}

export function getOverageOrderScope({
	loadedAt,
	settings: {quarterlyOrderDayOfMonth},
	usageReports,
}: Pick<
	UsageReportInspection,
	'loadedAt' | 'settings' | 'usageReports'
>): UsageOverageOrderScope {
	const dateFroms: string[] = [];
	const externalReferenceCodes = new Set<string>();
	const projectIds = new Set<number>();

	for (const usageReport of usageReports.items) {
		const {dateFrom, r_projectToUsageReport_c_projectId: projectId} =
			usageReport;

		const externalReferenceCode =
			getOverageOrderExternalReferenceCode(usageReport);

		if (
			!dateFrom ||
			!externalReferenceCode ||
			!isOverageOrderDue(loadedAt, quarterlyOrderDayOfMonth, usageReport)
		) {
			continue;
		}

		dateFroms.push(getQuarterStart(dateFrom));
		externalReferenceCodes.add(externalReferenceCode);

		if (projectId) {
			projectIds.add(projectId);
		}
	}

	dateFroms.sort();

	return {
		dateFrom: dateFroms[0],
		dateTo: dateFroms.length
			? getQuarterStart(dateFroms[dateFroms.length - 1], 1)
			: undefined,
		externalReferenceCodes: [...externalReferenceCodes].sort(),
		projectIds: [...projectIds].sort((a, b) => a - b),
	};
}
