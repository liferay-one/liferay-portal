/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it, vi} from 'vitest';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import getSubscriptionUpgradeURL from './getSubscriptionUpgradeURL';

import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

vi.mock('~/utils/siteUtils', () => ({
	getSiteURL: () => '/web/one',
}));

const subscriptionUpgrade: SubscriptionUpgrade = {
	contractEndDate: '2027-06-10',
	currentSkuExternalReferenceCode: 'AI-HUB-ACTIVATE',
	key: 'ai-hub-studio',
	targetProduct: 'AI Hub Studio',
	targetProductId: 4321,
	targetSkuExternalReferenceCode: 'AI-HUB-STUDIO',
	type: SubscriptionUpgradeType.AI_HUB_TIER,
};

describe('getSubscriptionUpgradeURL', () => {
	it('opens the product purchase page of the target product', () => {
		expect(
			getSubscriptionUpgradeURL({
				accountExternalReferenceCode: 'ACCOUNT 1',
				currentProductExternalReferenceCode: 'AI HUB',
				projectExternalReferenceCode: 'PROJECT 1',
				subscriptionUpgrade,
			})
		).toBe(
			'/web/one/product-purchase?accountExternalReferenceCode=ACCOUNT+1&currentProductExternalReferenceCode=AI+HUB&productId=4321&projectExternalReferenceCode=PROJECT+1&subscriptionUpgradeKey=ai-hub-studio&upgradeType=ai-hub#/'
		);
	});

	it('sends an empty account when the account is unknown', () => {
		const url = new URL(
			getSubscriptionUpgradeURL({
				currentProductExternalReferenceCode: 'AI HUB',
				projectExternalReferenceCode: 'PROJECT 1',
				subscriptionUpgrade,
			}),
			'http://localhost'
		);

		expect(url.searchParams.get('accountExternalReferenceCode')).toBe('');
	});

	it('asks the upgrade flow to return to the home page', () => {
		const url = new URL(
			getSubscriptionUpgradeURL({
				projectExternalReferenceCode: 'PROJECT 1',
				returnTo: 'home',
				subscriptionUpgrade,
			}),
			'http://localhost'
		);

		expect(
			url.searchParams.get('currentProductExternalReferenceCode')
		).toBe('');
		expect(url.searchParams.get('returnTo')).toBe('home');
	});
});
