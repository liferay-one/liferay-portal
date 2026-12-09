/* eslint-disable local/filename-matches-default-export */

/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

export type BillingAddress = {
	city?: string;
	country?: string;
	countryISOCode?: string;
	defaultBilling?: boolean;
	description?: string;
	id?: number;
	name?: string;
	phoneNumber?: string;
	regionISOCode?: string;
	saveAddress?: boolean;
	street1?: string;
	street2?: string;
	type?: number;
	vatNumber?: string;
	zip?: string;
};

export type Cart = {
	accountId: number;
	author?: string;
	billingAddress: BillingAddress;
	billingAddressId?: number;
	cartItems: CartItem[];
	currencyCode: string;
	customFields: Record<string, unknown>;
	errorMessages?: string[];
	id: number;
	orderStatusInfo: {
		[key: string]: string;
	};
	orderTypeExternalReferenceCode: string;
	orderTypeId: number;
	paymentMethod?: string;
	paymentMethodLabel?: string;
	paymentStatusInfo: {
		[key: string]: string;
	};
	paymentStatusLabel?: string;
	purchaseOrderNumber?: string;
	shippingAddress: BillingAddress;
	summary: {
		currency?: string;
		subtotalFormatted: string;
		taxValueFormatted: string;
		totalFormatted: string;
	};
	valid?: boolean;
};

export type CartItem = {
	customFields?: {};
	price: {
		currency: string;
		discount: number;
		finalPrice?: number;
		price?: number;
	};
	productId?: number;
	quantity: number;
	settings: {
		maxQuantity: number;
	};
	sku?: string;
	skuId: number;
};

export type Order = {
	account: {
		id: number;
		name: string;
		taxId: string;
		type: string;
	};
	accountExternalReferenceCode?: string;
	accountId: number;
	billingAddress?: BillingAddress;
	billingAddressId?: number;
	channel: {
		currencyCode?: string;
		id: number;
		type: string;
	};
	channelExternalReferenceCode?: string;
	channelId: number;
	createDate?: string;
	creatorEmailAddress?: string;
	currencyCode: string;
	customFields?: {
		[key: string]: string;
	};
	externalReferenceCode?: string;
	id: number;
	marketplaceOrderType?: string;
	modifiedDate?: string;
	orderDate?: string;
	orderItems: OrderItem[];
	orderStatus: number;
	orderStatusInfo: {
		code: number;
		label: string;
		label_i18n: string;
	};
	orderTypeExternalReferenceCode?: string;
	orderTypeId?: number;
	paymentMethod?: string;
	paymentStatus?: number;
	paymentStatusInfo: PaymentStatusInfo;
	placedOrderBillingAddress?: BillingAddress;
	placedOrderBillingAddressId?: number;
	placedOrderItems?: PlacedOrderItems[];
	projectName?: string;
	shippingAmount?: number;
	shippingWithTaxAmount?: number;
	subtotalAmount?: number;
	subtotalFormatted?: string;
	subtotalWithTaxAmountValue?: number;
	taxAmountFormatted?: string;
	taxAmountValue?: number;
	totalAmount?: number;
	totalFormatted: string;
	totalWithTaxAmountFormatted: string;
	transactionId: string;
	workflowStatusInfo?: {
		code: number;
		label: string;
		label_i18n: string;
	};
};

export type OrderItem = {
	id?: number;
	name?: {
		en_US: string;
	};
	productId?: number;
	quantity?: number;
	skuId: number;
	unitPriceWithTaxAmount?: number;
};

export type OrderType = {
	externalReferenceCode: string;
	id: number;
	name: {[key: string]: string};
};

export type PaymentMethodSelector = 'order' | 'pay' | 'trial' | 'free';

export type PaymentStatusInfo = {
	code: number;
	label: string;
	label_i18n: string;
};

export type PlacedOrder = {
	account: string;
	accountId: number;
	author: string;
	createDate: string;
	customFields: {[key: string]: string};
	externalReferenceCode?: string;
	id: number;
	orderStatus: number | string;
	orderStatusInfo: {
		code: number;
		label: string;
		label_i18n: string;
	};
	orderType: String;
	orderTypeExternalReferenceCode: string;
	paymentMethod?: string;
	paymentStatus: number;
	paymentStatusInfo?: {
		code: number;
		label: string;
		label_i18n: string;
	};
	placedOrderBillingAddress: BillingAddress;
	placedOrderBillingAddressId: number;
	placedOrderItems: PlacedOrderItems[];
	purchaseOrderNumber?: string;
	summary?: {
		subtotalFormatted: string;
		taxValueFormatted: string;
		totalFormatted: string;
	};
	workflowStatusInfo: {
		code: number;
		label: string;
		label_i18n: string;
	};
};

export type PlacedOrderItems = {
	customFields?: {[key: string]: number | string};
	id: number;
	name: string;
	options: string;
	price: {
		price: number;
		priceFormatted: string;
	};
	productId: number;
	quantity: number;
	sku: string;
	skuId: number;
	subscription: boolean;
	thumbnail: string;
	version: string;
	virtualItemURLs: string;
	virtualItems: VirtualItem[];
};

export type VirtualItem = {
	productVersion?: String;
	url: string;
	usages: number;
	version: string;
};

export type OrderStatus =
	| 'approved'
	| 'cancelled'
	| 'completed'
	| 'in-progress'
	| 'on-hold'
	| 'pending'
	| 'processing';

export const ORDER_TYPE_TEMPORARY = 'Temporary';

export const OrderTypes = {
	ADDONS: 'ADDONS',
	AI_HUB: 'AI_HUB',
	AI_HUB_TOKEN: 'AI_HUB_TOKEN',
	CLIENT_EXTENSION: 'CLIENT_EXTENSION',
	CLOUD_APP: 'CLOUD_APP',
	CLOUDAPP: 'CLOUDAPP',
	CMP: 'CMP',
	CMP_BETA: 'CMP_BETA',
	CMP_TRIAL: 'CMP_TRIAL',
	COMPOSITE_APP: 'COMPOSITE_APP',
	DSR: 'DSR',
	DSR_TRIAL: 'DSR_TRIAL',
	DXP: 'DXP',
	DXP_APP: 'DXP_APP',
	LDP: 'LDP',
	LOW_CODE_CONFIGURATION: 'LOW_CODE_CONFIGURATION',
	OTHER: 'OTHER',
	SALESFORCE: 'SALESFORCE',
	SEO_STUDIO: 'SEO_STUDIO',
	SOLUTIONS7: 'SOLUTIONS7',
	SOLUTIONS30: 'SOLUTIONS30',
	SSA_SAAS: 'SSA_SAAS',
} as const;

export type OrderTypes = (typeof OrderTypes)[keyof typeof OrderTypes];
