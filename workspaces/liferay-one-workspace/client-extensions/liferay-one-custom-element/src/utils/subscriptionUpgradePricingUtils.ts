/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import FetcherError from '~/services/fetcher/FetcherError';

import type {
	AIHubSubscriptionUpgradePricing,
	SubscriptionUpgradePricing,
} from '~/types/subscriptionUpgrade';

export function isAIHubSubscriptionUpgradePricing(
	pricing?: SubscriptionUpgradePricing
): pricing is AIHubSubscriptionUpgradePricing {
	return (
		pricing?.credit !== undefined &&
		pricing.currentMonthlyPrice !== undefined &&
		pricing.targetCost !== undefined &&
		pricing.targetMonthlyPrice !== undefined
	);
}

export function isSubscriptionUpgradeNotFound(error: unknown) {
	return error instanceof FetcherError && error.status === 404;
}
