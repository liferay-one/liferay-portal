/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import {
	getSubscriptionUpgradeSteps,
	isSubscriptionUpgradeType,
} from './subscriptionUpgradeRoutes';

describe('subscriptionUpgradeRoutes', () => {
	it('gives the CMP add-on a single summary step', () => {
		const steps = getSubscriptionUpgradeSteps(
			SubscriptionUpgradeType.CMP_ADD_ON
		);

		expect(steps).toHaveLength(1);
		expect(steps[0].index).toBe(true);
	});

	it('gives the AI Hub tier upgrade a plan step and then a summary step', () => {
		const steps = getSubscriptionUpgradeSteps(
			SubscriptionUpgradeType.AI_HUB_TIER
		);

		expect(steps).toHaveLength(2);
		expect(steps[0].index).toBe(true);
		expect(steps[0].standalone).toBe(true);
		expect(steps[1].path).toBe('summary');
	});

	it('gives no steps to an upgrade type without a registered flow', () => {
		expect(
			getSubscriptionUpgradeSteps('unknown' as SubscriptionUpgradeType)
		).toEqual([]);
	});

	it('accepts only known subscription upgrade types', () => {
		expect(isSubscriptionUpgradeType('cmp')).toBe(true);
		expect(isSubscriptionUpgradeType('ai-hub')).toBe(true);
		expect(isSubscriptionUpgradeType('unknown')).toBe(false);
		expect(isSubscriptionUpgradeType(null)).toBe(false);
	});
});
