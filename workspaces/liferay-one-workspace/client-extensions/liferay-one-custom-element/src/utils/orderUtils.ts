/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {startOfToday} from 'date-fns';
import {OrderTypes} from '~/types/orders';
import {formatUTCShortDate, toUTCCalendarDate} from '~/utils/dateUtils';
import {formatCurrency} from '~/utils/formatCurrency';
import {safeJSONParse} from '~/utils/safeJSONParse';

import type {ProjectItemType} from '~/pages/MyAccount/Projects/types';
import type {Order, PlacedOrder, PlacedOrderItems} from '~/types/orders';

type NumericKeys<T> = {
	[K in keyof T]: T[K] extends number | undefined ? K : never;
}[keyof T];

export function getTotalByOrderKey(
	field: NumericKeys<Order>,
	orders: Order[],
	multiplier = 1
) {
	if (!orders?.length) {
		return 0;
	}

	const total = orders.reduce((sum, order) => {
		const value = order[field as keyof Order];

		if (order.currencyCode !== 'USD' || typeof value !== 'number') {
			return sum;
		}

		return sum + value * multiplier;
	}, 0);

	return formatCurrency(total, 'USD');
}

export const AccountAddressType = {
	BILLING: 1,
	BILLING_AND_SHIPPING: 2,
	SHIPPING: 3,
};

export type AccountAddressType =
	(typeof AccountAddressType)[keyof typeof AccountAddressType];

export function isBillingAddress(address: {type?: number}) {
	return address.type !== AccountAddressType.SHIPPING;
}

export const OrderCustomFields = {
	CLOUD_PROJECT_NAME: 'cloudProjectName',
	CLOUD_PROVISIONING: 'cloud-provisioning',
	CONTRACT_ID: 'contractId',
	KORONEIKI_PROJECT: 'koroneiki-project',
	LDP_ANALYTICS_CLOUD_PROJECT: 'ldpAnalyticsCloudProject',
	ORDER_METADATA: 'order-metadata',
	PROJECT_NAME: 'projectName',
	SALESFORCE_PROJECT_ID: 'salesforceProjectId',
	TRIAL_END_DATE: 'trial-end-date',
	TRIAL_ERROR: 'trial-error',
	TRIAL_SETTINGS: 'trial-settings',
	TRIAL_START_DATE: 'trial-start-date',
	TRIAL_VIRTUAL_HOST: 'trial-virtual-host',
} as const;

export type OrderCustomFields =
	(typeof OrderCustomFields)[keyof typeof OrderCustomFields];

export const OrderItemCustomFields = {
	CUSTOM_STATUS: 'customStatus',
} as const;

export type OrderItemCustomFields =
	(typeof OrderItemCustomFields)[keyof typeof OrderItemCustomFields];

export const OrderWorkflowStatusCode = {
	CANCELLED: 8,
	COMPLETED: 0,
	IN_PROGRESS: 6,
	ON_HOLD: 20,
	PENDING: 1,
	PENDING_PAYMENT: 99,
	PROCESSING: 10,
};

export type OrderWorkflowStatusCode =
	(typeof OrderWorkflowStatusCode)[keyof typeof OrderWorkflowStatusCode];

export const PaymentStatus = {
	CANCELED: 8,
	FAILED: 4,
	NOT_REQUIRED: 23,
	PAID: 0,
	PAYMENT_PENDING: 2,
	PENDING: 1,
};

export type PaymentStatus = (typeof PaymentStatus)[keyof typeof PaymentStatus];

export const PublisherPayoutStatus = {
	PAID: 'paid',
	UNPAID: 'unpaid',
} as const;

export type PublisherPayoutStatus =
	(typeof PublisherPayoutStatus)[keyof typeof PublisherPayoutStatus];

export const APP_ORDER_TYPES: readonly OrderTypes[] = [
	'CLIENT_EXTENSION',
	'CLOUD_APP',
	'CLOUDAPP',
	'COMPOSITE_APP',
	'DXP_APP',
	'LOW_CODE_CONFIGURATION',
	'OTHER',
];

export const CMP_ORDER_TYPES: readonly OrderTypes[] = ['CMP', 'CMP_BETA'];

export const LIFERAY_PRODUCT_ORDER_TYPES: readonly OrderTypes[] = [
	'ADDONS',
	'AI_HUB',
	'CMP',
	'CMP_BETA',
	'DSR',
	'DXP',
	'LDP',
	'SALESFORCE',
	'SEO_STUDIO',
];

export const orderTypeLabel = {
	ADDONS: 'Add-Ons',
	AI_HUB: 'AI Hub',
	AI_HUB_TOKEN: 'AI Hub Token',
	CLIENT_EXTENSION: 'Client Extension',
	CLOUD_APP: 'Cloud',
	CLOUDAPP: 'Cloud',
	CMP: 'Content Marketing Platform',
	CMP_BETA: 'Content Marketing Platform',
	CMP_TRIAL: 'Content Marketing Platform Trial',
	COMPOSITE_APP: 'Composite App',
	DSR: 'Digital Sales Room',
	DSR_TRIAL: 'Digital Sales Room Trial',
	DXP: 'DXP Free',
	DXP_APP: 'DXP',
	LDP: 'Liferay Data Platform',
	LOW_CODE_CONFIGURATION: 'Low-Code Configuration',
	OTHER: 'Other',
	SALESFORCE: 'Salesforce',
	SEO_STUDIO: 'AEO and SEO Studio',
	SOLUTIONS7: 'Solutions 7',
	SOLUTIONS30: 'Solutions 30',
	SSA_SAAS: 'SSA SaaS',
} as const;

export const orderWorkflowDisplayType = {
	[OrderWorkflowStatusCode.CANCELLED]: 'warning',
	[OrderWorkflowStatusCode.COMPLETED]: 'success',
	[OrderWorkflowStatusCode.IN_PROGRESS]: 'info',
	[OrderWorkflowStatusCode.ON_HOLD]: 'secondary',
	[OrderWorkflowStatusCode.PENDING]: 'warning',
	[OrderWorkflowStatusCode.PROCESSING]: 'secondary',
} as const;

export const paymentStatusLabels = {
	[PaymentStatus.CANCELED]: 'canceled',
	[PaymentStatus.FAILED]: 'failed',
	[PaymentStatus.NOT_REQUIRED]: 'not-required',
	[PaymentStatus.PAID]: 'paid',
	[PaymentStatus.PAYMENT_PENDING]: 'pending',
	[PaymentStatus.PENDING]: 'unpaid',
} as const;

export const paymentWorkflowDisplayType = {
	[PaymentStatus.NOT_REQUIRED]: 'success',
	[PaymentStatus.PAID]: 'success',
	[PaymentStatus.PAYMENT_PENDING]: 'warning',
	[PaymentStatus.PENDING]: 'secondary',
} as const;

export function hasAIHubOrder(placedOrders?: PlacedOrder[]) {
	return Boolean(
		placedOrders?.some(
			({orderTypeExternalReferenceCode}) =>
				orderTypeExternalReferenceCode === 'AI_HUB'
		)
	);
}

export function hasProvisionedAIHubOrder(
	placedOrders: PlacedOrder[] | undefined,
	salesforceProjectId: string
) {
	return Boolean(
		placedOrders?.some((placedOrder) => {
			if (
				placedOrder.orderTypeExternalReferenceCode !== 'AI_HUB' ||
				placedOrder.orderStatusInfo?.code !==
					OrderWorkflowStatusCode.COMPLETED
			) {
				return false;
			}

			const orderMetadata = safeJSONParse<{
				aiHubAccountEntryId?: number;
				aiHubForm?: {aiHubAccountName?: string};
				salesforceProjectId?: string;
			}>(
				placedOrder.customFields?.[OrderCustomFields.ORDER_METADATA] ??
					null,
				{}
			);

			return (
				orderMetadata.salesforceProjectId === salesforceProjectId &&
				Number(orderMetadata.aiHubAccountEntryId) > 0 &&
				Boolean(orderMetadata.aiHubForm?.aiHubAccountName)
			);
		})
	);
}

export function getOrderStatusLabel(order: PlacedOrder) {
	const orderStatusCode = order.orderStatusInfo?.code;

	if (
		orderStatusCode === OrderWorkflowStatusCode.COMPLETED ||
		orderStatusCode === OrderWorkflowStatusCode.IN_PROGRESS
	) {
		return 'Completed';
	}

	if (orderStatusCode === OrderWorkflowStatusCode.CANCELLED) {
		return 'Cancelled';
	}

	return 'Pending';
}

const STATUS_TOKEN_ALIASES: {[token: string]: string} = {
	cancelled: 'canceled',
};

export function toStatusToken(label: string): string {
	const token = label.toLowerCase().replace(/\s+/g, '-');

	return STATUS_TOKEN_ALIASES[token] ?? token;
}

export function getPlacedOrderItemContractId(
	placedOrder: PlacedOrder,
	placedOrderItem: PlacedOrderItems
): number {
	const contractId = Number(placedOrderItem.customFields?.contractId);

	if (contractId) {
		return contractId;
	}

	return (
		Number(placedOrder.customFields?.[OrderCustomFields.CONTRACT_ID]) || 0
	);
}

const IN_FLIGHT_ORDER_STATUS_CODES: number[] = [
	OrderWorkflowStatusCode.PENDING,
	OrderWorkflowStatusCode.PROCESSING,
];

export function isInFlightOrder(placedOrder: PlacedOrder): boolean {
	return IN_FLIGHT_ORDER_STATUS_CODES.includes(
		placedOrder.orderStatusInfo?.code
	);
}

export function getContractProductOrders(
	placedOrders: PlacedOrder[],
	productId: number,
	contractId?: number
): PlacedOrder[] {
	const productOrders = placedOrders.filter(
		(placedOrder) =>
			placedOrder.orderTypeExternalReferenceCode !==
				OrderTypes.AI_HUB_TOKEN &&
			(placedOrder.placedOrderItems ?? []).some(
				(placedOrderItem) => placedOrderItem.productId === productId
			)
	);

	if (!contractId) {
		return productOrders;
	}

	const contractOrders = productOrders.flatMap((placedOrder) => {
		const contractItems = (placedOrder.placedOrderItems ?? []).filter(
			(placedOrderItem) =>
				placedOrderItem.productId === productId &&
				getPlacedOrderItemContractId(placedOrder, placedOrderItem) ===
					contractId
		);

		return contractItems.length
			? [{...placedOrder, placedOrderItems: contractItems}]
			: [];
	});

	return contractOrders.length ? contractOrders : productOrders;
}

export function formatOrderDate(date?: string) {
	return formatUTCShortDate(date, '-');
}

export function getOrderStatusToken(order: PlacedOrder): string {
	return toStatusToken(getOrderStatusLabel(order));
}

const MIGRATION_PLACEHOLDER_YEAR = 1970;

export function getPlacedOrderItemDate(
	placedOrderItem: PlacedOrderItems,
	customFieldName: 'endDate' | 'startDate'
): Date | undefined {
	const value = placedOrderItem.customFields?.[customFieldName];

	if (typeof value !== 'string' || !value) {
		return undefined;
	}

	const date = toUTCCalendarDate(value);

	return date.getFullYear() > MIGRATION_PLACEHOLDER_YEAR ? date : undefined;
}

export function getEarliestPlacedOrderItemStartDate(
	placedOrderItems: PlacedOrderItems[]
): string {
	let earliestStartDate: Date | undefined;
	let earliestStartDateValue = '';

	for (const placedOrderItem of placedOrderItems) {
		const startDate = getPlacedOrderItemDate(placedOrderItem, 'startDate');

		if (
			startDate &&
			(!earliestStartDate || startDate < earliestStartDate)
		) {
			earliestStartDate = startDate;
			earliestStartDateValue = String(
				placedOrderItem.customFields?.startDate
			);
		}
	}

	return earliestStartDateValue;
}

export function isTermExpired(placedOrderItems: PlacedOrderItems[]): boolean {
	const today = startOfToday();

	return (
		!!placedOrderItems.length &&
		placedOrderItems.every((placedOrderItem) => {
			const endDate = getPlacedOrderItemDate(placedOrderItem, 'endDate');

			return endDate !== undefined && today >= endDate;
		})
	);
}

export function isTermFuture(placedOrderItems: PlacedOrderItems[]): boolean {
	const today = startOfToday();

	return (
		!!placedOrderItems.length &&
		placedOrderItems.every((placedOrderItem) => {
			const startDate = getPlacedOrderItemDate(
				placedOrderItem,
				'startDate'
			);

			return startDate !== undefined && startDate > today;
		})
	);
}

export function getProductStatusToken(
	order: PlacedOrder,
	placedOrderItems: PlacedOrderItems[]
): string {
	const statusToken = getOrderStatusToken(order);

	if (statusToken !== 'completed') {
		return statusToken;
	}

	if (isTermExpired(placedOrderItems)) {
		return 'expired';
	}

	return isTermFuture(placedOrderItems) ? 'future' : 'active';
}

export function getProjectItemStatusToken(
	itemType: ProjectItemType,
	order: PlacedOrder,
	placedOrderItems: PlacedOrderItems[]
): string {
	return itemType === 'application'
		? getOrderStatusToken(order)
		: getProductStatusToken(order, placedOrderItems);
}

const NOT_WON_ORDER_ITEM_CUSTOM_STATUSES = ['Canceled', 'On Hold'];

function isWonPlacedOrderItem(
	placedOrderItem: Pick<PlacedOrderItems, 'customFields'>
): boolean {
	return !NOT_WON_ORDER_ITEM_CUSTOM_STATUSES.includes(
		String(
			placedOrderItem.customFields?.[
				OrderItemCustomFields.CUSTOM_STATUS
			] ?? ''
		)
	);
}

export function isClosedWonOrder(order: {
	placedOrderItems?: Pick<PlacedOrderItems, 'customFields'>[];
}): boolean {
	const placedOrderItems = order.placedOrderItems ?? [];

	return (
		!placedOrderItems.length || placedOrderItems.some(isWonPlacedOrderItem)
	);
}

const INACTIVE_PRODUCT_STATUS_TOKENS = ['canceled', 'expired'];

export function isActiveOrFutureOrder(order: PlacedOrder): boolean {
	if (order.orderTypeExternalReferenceCode === OrderTypes.AI_HUB_TOKEN) {
		return false;
	}

	const placedOrderItems = order.placedOrderItems ?? [];

	const wonPlacedOrderItems = placedOrderItems.filter(isWonPlacedOrderItem);

	if (placedOrderItems.length && !wonPlacedOrderItems.length) {
		return false;
	}

	return !INACTIVE_PRODUCT_STATUS_TOKENS.includes(
		getProductStatusToken(order, wonPlacedOrderItems)
	);
}

const BETA_SKU_OPTION_VALUE_KEYS = ['beta', 'open-beta', 'private-beta'];

export function isBetaOrder(placedOrder?: PlacedOrder): boolean {
	const placedOrderItems = placedOrder?.placedOrderItems ?? [];

	return placedOrderItems.some((placedOrderItem) => {
		const options = safeJSONParse<{skuOptionValueKey: string}[]>(
			placedOrderItem?.options || '',
			[]
		);

		return options.some((option) =>
			BETA_SKU_OPTION_VALUE_KEYS.includes(option.skuOptionValueKey)
		);
	});
}
