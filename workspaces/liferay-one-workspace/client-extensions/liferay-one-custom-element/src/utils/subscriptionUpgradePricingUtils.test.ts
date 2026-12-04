/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import {
	isAIHubSubscriptionUpgradePricing,
	isSubscriptionUpgradeNotFound,
} from './subscriptionUpgradePricingUtils';

import type {SubscriptionUpgradePricing} from '~/types/subscriptionUpgrade';

const pricing: SubscriptionUpgradePricing = {
	contractEndDate: '2027-09-30T00:00:00Z',
	currencyCode: 'USD',
	key: 'ai-hub-studio',
	remainingDays: 21,
	remainingMonths: 9,
	remainingTermPercentage: 80.82,
	total: 9698.63,
};

const aiHubPricing: SubscriptionUpgradePricing = {
	...pricing,
	credit: -4849.32,
	currentMonthlyPrice: 500,
	targetCost: 14547.95,
	targetMonthlyPrice: 1500,
};

function fetcherError(status: number) {
	const error = new FetcherError(
		'An error occurred while fetching the data.'
	);

	error.status = status;

	return error;
}

describe('subscriptionUpgradePricingUtils', () => {
	it('accepts an AI Hub price only with every AI Hub field', () => {
		expect(isAIHubSubscriptionUpgradePricing(aiHubPricing)).toBe(true);
		expect(
			isAIHubSubscriptionUpgradePricing({
				...aiHubPricing,
				targetCost: undefined,
			})
		).toBe(false);
		expect(isAIHubSubscriptionUpgradePricing(pricing)).toBe(false);
		expect(isAIHubSubscriptionUpgradePricing(undefined)).toBe(false);
	});

	it('reads only a 404 from the backend as an upgrade that does not exist', () => {
		expect(isSubscriptionUpgradeNotFound(fetcherError(404))).toBe(true);
		expect(isSubscriptionUpgradeNotFound(fetcherError(500))).toBe(false);
		expect(isSubscriptionUpgradeNotFound(new Error('404'))).toBe(false);
		expect(isSubscriptionUpgradeNotFound(undefined)).toBe(false);
	});
});
