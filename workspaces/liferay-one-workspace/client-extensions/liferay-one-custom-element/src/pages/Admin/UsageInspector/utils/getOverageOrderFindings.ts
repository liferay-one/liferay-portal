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
} from './overageOrderUtils';
import {toUsageFinding, toUsageReportRecord} from './usageInspectorUtils';

import type {
	InspectedOverageOrder,
	InspectedUsageReport,
	UsageFinding,
} from '~/types/usageInspection';

import type {UsageInspectionContext} from './usageInspectorUtils';

function hasOrderItemWithSKUOfAnotherUsageReport(
	{orderItems = []}: InspectedOverageOrder,
	{externalReferenceCode, skuExternalReferenceCode}: InspectedUsageReport
) {
	const isOnOrder = orderItems.some(
		(orderItem) => orderItem.externalReferenceCode === externalReferenceCode
	);

	return (
		!isOnOrder &&
		orderItems.some(
			(orderItem) =>
				orderItem.skuExternalReferenceCode === skuExternalReferenceCode
		)
	);
}

function getOverageOrderFindings(
	{
		overageOrdersByExternalReferenceCode,
		productIdsByExternalReferenceCode,
	}: UsageInspectionContext,
	usageReports: InspectedUsageReport[],
	waitingUsageReports: InspectedUsageReport[]
): UsageFinding[] {
	if (
		!overageOrdersByExternalReferenceCode ||
		!productIdsByExternalReferenceCode
	) {
		return [];
	}

	const orderKeyCounts = getOrderKeyCounts(waitingUsageReports);

	const refusedUsageReports = usageReports.flatMap((usageReport) => {
		const overageOrder = overageOrdersByExternalReferenceCode.get(
			getOverageOrderExternalReferenceCode(
				usageReport,
				productIdsByExternalReferenceCode
			) ?? ''
		);

		if (
			!overageOrder ||
			(orderKeyCounts.get(getOrderKey(usageReport)) ?? 0) > 1
		) {
			return [];
		}

		return [{overageOrder, usageReport}];
	});

	const skuField = i18n.translate('sku-external-reference-code');

	return [
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			refusedUsageReports
				.filter(
					({overageOrder}) =>
						overageOrder.orderStatus !== ORDER_STATUS_PENDING
				)
				.map(({overageOrder, usageReport}) =>
					toUsageReportRecord(usageReport, {
						detail: formatInspectorText(
							'order-x-has-the-status-x',
							[
								String(overageOrder.id),
								overageOrder.orderStatusInfo?.label_i18n ??
									String(overageOrder.orderStatus),
							]
						),
					})
				),
			'the-overage-order-of-usage-reports-is-not-pending',
			'danger',
			{fixValues: [i18n.translate('commerce-order-id')]}
		),
		...toUsageFinding(
			'overageOrder',
			'usageReports',
			refusedUsageReports
				.filter(
					({overageOrder, usageReport}) =>
						overageOrder.orderStatus === ORDER_STATUS_PENDING &&
						hasOrderItemWithSKUOfAnotherUsageReport(
							overageOrder,
							usageReport
						)
				)
				.map(({overageOrder, usageReport}) =>
					toUsageReportRecord(usageReport, {
						detail: formatInspectorText(
							'order-x-has-a-line-with-x-x',
							[
								String(overageOrder.id),
								skuField,
								usageReport.skuExternalReferenceCode ?? '',
							]
						),
					})
				),
			'the-pending-overage-order-has-the-overage-sku-of-usage-reports',
			'danger',
			{fixValues: [skuField], messageValues: [skuField]}
		),
	];
}

export default getOverageOrderFindings;
