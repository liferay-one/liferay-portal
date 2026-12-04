/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

export type SubscriptionUpgrade = {
	contractEndDate: string;
	currentSkuExternalReferenceCode: string;
	key: string;
	targetProduct: string;
	targetProductId: number;
	targetSkuExternalReferenceCode: string;
	type: SubscriptionUpgradeType;
};

export type SubscriptionUpgradeLineItem = {
	annualTotal?: number;
	name: string;
	quantity: number;
	total: number;
	unitPrice: number;
};

export type SubscriptionUpgradeOrder = {
	orderId: number;
};

export type SubscriptionUpgradePricing = {
	contractEndDate: string;
	credit?: number;
	currencyCode: string;
	currentMonthlyPrice?: number;
	key: string;
	remainingDays: number;
	remainingMonths: number;
	remainingTermPercentage: number;
	targetAnnualPrice?: number;
	targetCost?: number;
	targetMonthlyPrice?: number;
	total: number;
};

export type AIHubSubscriptionUpgradePricing = SubscriptionUpgradePricing &
	Required<
		Pick<
			SubscriptionUpgradePricing,
			| 'credit'
			| 'currentMonthlyPrice'
			| 'targetCost'
			| 'targetMonthlyPrice'
		>
	>;
