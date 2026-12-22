/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import {
	ORDER_STATUS_PENDING,
	getOrderKey,
	getOrderKeyCounts,
	getOverageOrderExternalReferenceCode,
	getYearMonth,
} from './overageOrderUtils';
import {toUsageFinding, toUsageReportRecord} from './usageInspectorUtils';

import type {
	InspectedOverageOrder,
	InspectedOverageOrderItem,
	InspectedUsageReport,
	UsageFinding,
} from '~/types/usageInspection';

import type {OverageOrderIndex} from './overageOrderUtils';
import type {UsageInspectionContext} from './usageInspectorUtils';

type BlockingOrder = Pick<InspectedOverageOrder, 'id'> &
	Partial<InspectedOverageOrder>;

function isForSameMonth(
	{customFields = []}: InspectedOverageOrderItem,
	{dateFrom}: InspectedUsageReport
) {
	const startDate = String(
		customFields.find(({name}) => name === 'startDate')?.customValue
			?.data ?? ''
	);

	return (
		!Date.parse(startDate) ||
		getYearMonth(startDate) === getYearMonth(dateFrom)
	);
}

function hasOrderItemWithSKUOfAnotherUsageReport(
	{orderItems = []}: InspectedOverageOrder,
	usageReport: InspectedUsageReport
) {
	const {externalReferenceCode, skuExternalReferenceCode} = usageReport;

	const isOnOrder = orderItems.some(
		(orderItem) => orderItem.externalReferenceCode === externalReferenceCode
	);

	return (
		!isOnOrder &&
		orderItems.some(
			(orderItem) =>
				orderItem.skuExternalReferenceCode ===
					skuExternalReferenceCode &&
				isForSameMonth(orderItem, usageReport)
		)
	);
}

function getBlockingOrders(
	{
		orderIdsByExternalReferenceCode,
		overageOrdersByExternalReferenceCode,
		overageOrdersById,
	}: OverageOrderIndex,
	externalReferenceCode: string
): BlockingOrder[] {
	const overageOrder = overageOrdersByExternalReferenceCode.get(
		externalReferenceCode
	);

	const orderIds = new Set(
		orderIdsByExternalReferenceCode.get(externalReferenceCode)
	);

	if (overageOrder?.orderStatus === ORDER_STATUS_PENDING) {
		orderIds.delete(overageOrder.id);
	}
	else if (overageOrder) {
		orderIds.add(overageOrder.id);
	}

	return [...orderIds].map(
		(orderId) => overageOrdersById.get(orderId) ?? {id: orderId}
	);
}

function isNotPending({orderStatus}: BlockingOrder) {
	return orderStatus !== undefined && orderStatus !== ORDER_STATUS_PENDING;
}

function toBlockingOrderDetail({
	id,
	orderStatus,
	orderStatusInfo,
}: BlockingOrder) {
	return orderStatus === undefined
		? formatInspectorText('order-x-did-not-load', [String(id)])
		: formatInspectorText('order-x-has-the-status-x', [
				String(id),
				orderStatusInfo?.label_i18n ?? String(orderStatus),
			]);
}

function getOverageOrderFindings(
	{overageOrderIndex}: UsageInspectionContext,
	usageReports: InspectedUsageReport[],
	waitingUsageReports: InspectedUsageReport[]
): UsageFinding[] {
	if (!overageOrderIndex) {
		return [];
	}

	const orderKeyCounts = getOrderKeyCounts(waitingUsageReports);

	const externalReferenceCodesWithRepeatedSKU = new Set(
		waitingUsageReports
			.filter(
				(usageReport) =>
					(orderKeyCounts.get(getOrderKey(usageReport)) ?? 0) > 1
			)
			.map(getOverageOrderExternalReferenceCode)
	);

	const refusedUsageReports = usageReports.flatMap((usageReport) => {
		const externalReferenceCode =
			getOverageOrderExternalReferenceCode(usageReport);

		if (
			!externalReferenceCode ||
			externalReferenceCodesWithRepeatedSKU.has(externalReferenceCode)
		) {
			return [];
		}

		return [
			{
				blockingOrders: getBlockingOrders(
					overageOrderIndex,
					externalReferenceCode
				),
				overageOrder:
					overageOrderIndex.overageOrdersByExternalReferenceCode.get(
						externalReferenceCode
					),
				usageReport,
			},
		];
	});

	const toBlockedUsageReportRecord = ({
		blockingOrders,
		usageReport,
	}: (typeof refusedUsageReports)[number]) =>
		toUsageReportRecord(usageReport, {
			detail: blockingOrders.map(toBlockingOrderDetail).join(' '),
		});

	const skuField = i18n.translate('sku-external-reference-code');

	return [
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			refusedUsageReports
				.filter(({blockingOrders}) => blockingOrders.some(isNotPending))
				.map(toBlockedUsageReportRecord),
			'the-overage-order-of-usage-reports-is-not-pending',
			'danger'
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			refusedUsageReports
				.filter(
					({blockingOrders}) =>
						blockingOrders.length &&
						!blockingOrders.some(isNotPending)
				)
				.map(toBlockedUsageReportRecord),
			'the-quarter-of-usage-reports-has-another-overage-order',
			'danger'
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			refusedUsageReports.flatMap(
				({blockingOrders, overageOrder, usageReport}) =>
					!blockingOrders.length &&
					overageOrder &&
					hasOrderItemWithSKUOfAnotherUsageReport(
						overageOrder,
						usageReport
					)
						? [
								toUsageReportRecord(usageReport, {
									detail: formatInspectorText(
										'order-x-has-a-line-with-x-x',
										[
											String(overageOrder.id),
											skuField,
											usageReport.skuExternalReferenceCode ??
												'',
										]
									),
								}),
							]
						: []
			),
			'the-pending-overage-order-has-the-overage-sku-of-usage-reports',
			'danger',
			{fixValues: [skuField], messageValues: [skuField]}
		),
	];
}

export default getOverageOrderFindings;
