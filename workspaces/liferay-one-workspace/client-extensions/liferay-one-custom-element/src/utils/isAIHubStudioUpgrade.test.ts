/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import isAIHubStudioUpgrade from './isAIHubStudioUpgrade';

import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

const aiHubTierUpgrade: SubscriptionUpgrade = {
	contractEndDate: '2027-06-10',
	currentSkuExternalReferenceCode: 'AI-HUB-ACTIVATE',
	key: 'ai-hub-studio',
	targetProduct: 'AI Hub Studio',
	targetProductId: 4321,
	targetSkuExternalReferenceCode: 'AI-HUB-STUDIO',
	type: SubscriptionUpgradeType.AI_HUB_TIER,
};

describe('isAIHubStudioUpgrade', () => {
	it('accepts the AI Hub Studio upgrade', () => {
		expect(isAIHubStudioUpgrade(aiHubTierUpgrade)).toBe(true);
	});

	it('rejects an AI Hub tier upgrade to another target', () => {
		expect(
			isAIHubStudioUpgrade({
				...aiHubTierUpgrade,
				key: 'ai-hub-enterprise',
			})
		).toBe(false);
	});

	it('rejects an upgrade of another type', () => {
		expect(
			isAIHubStudioUpgrade({
				...aiHubTierUpgrade,
				type: SubscriptionUpgradeType.CMP_ADD_ON,
			})
		).toBe(false);
	});
});
