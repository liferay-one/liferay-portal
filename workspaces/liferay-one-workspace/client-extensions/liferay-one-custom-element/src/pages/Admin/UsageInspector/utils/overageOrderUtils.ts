/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {InspectedProduct} from '~/types/productInspection';
import type {InspectedUsageReport} from '~/types/usageInspection';

const OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE_PREFIX = 'OVERAGE_ORDER_';

const YEAR_MONTH_LENGTH = 7;

export const ORDER_STATUS_PENDING = 1;

function toExternalReferenceCodeSegment(value: string) {
	return value.replaceAll('-', '_').toUpperCase();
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

export function getOrderKey({
	dateFrom,
	productExternalReferenceCode,
	r_projectToUsageReport_c_projectId: projectId,
	skuExternalReferenceCode,
}: InspectedUsageReport) {
	return [
		projectId,
		productExternalReferenceCode,
		dateFrom?.slice(0, YEAR_MONTH_LENGTH),
		skuExternalReferenceCode,
	].join('_');
}

export function getOrderKeyCounts(usageReports: InspectedUsageReport[]) {
	const orderKeyCounts = new Map<string, number>();

	for (const usageReport of usageReports.filter(isOrderable)) {
		const orderKey = getOrderKey(usageReport);

		orderKeyCounts.set(orderKey, (orderKeyCounts.get(orderKey) ?? 0) + 1);
	}

	return orderKeyCounts;
}

export function toProductIdsByExternalReferenceCode(
	products: InspectedProduct[]
) {
	return new Map(
		products
			.filter(
				({externalReferenceCode, productId}) =>
					externalReferenceCode && productId
			)
			.map(({externalReferenceCode, productId}) => [
				externalReferenceCode ?? '',
				productId,
			])
	);
}

export function getOverageOrderExternalReferenceCode(
	usageReport: InspectedUsageReport,
	productIdsByExternalReferenceCode: Map<string, number>
) {
	const {
		accountExternalReferenceCode,
		dateFrom,
		productExternalReferenceCode,
		r_projectToUsageReport_c_projectERC: projectExternalReferenceCode,
	} = usageReport;

	const productId = productIdsByExternalReferenceCode.get(
		productExternalReferenceCode ?? ''
	);

	if (
		!accountExternalReferenceCode ||
		!dateFrom ||
		!isOrderable(usageReport) ||
		!productId ||
		!projectExternalReferenceCode
	) {
		return null;
	}

	return [
		`${OVERAGE_ORDER_EXTERNAL_REFERENCE_CODE_PREFIX}${toExternalReferenceCodeSegment(projectExternalReferenceCode)}`,
		productId,
		dateFrom.slice(0, YEAR_MONTH_LENGTH).replace('-', '_'),
	].join('_');
}

export function getOverageOrderExternalReferenceCodes(
	usageReports: InspectedUsageReport[],
	productIdsByExternalReferenceCode: Map<string, number>
) {
	return [
		...new Set(
			usageReports
				.map((usageReport) =>
					getOverageOrderExternalReferenceCode(
						usageReport,
						productIdsByExternalReferenceCode
					)
				)
				.filter(
					(externalReferenceCode): externalReferenceCode is string =>
						Boolean(externalReferenceCode)
				)
		),
	].sort();
}
