/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

const AI_HUB_STUDIO_KEY = 'ai-hub-studio';

export function isAIHubStudioUpgrade(subscriptionUpgrade: SubscriptionUpgrade) {
	return (
		subscriptionUpgrade.key === AI_HUB_STUDIO_KEY &&
		subscriptionUpgrade.type === SubscriptionUpgradeType.AI_HUB_TIER
	);
}

export default isAIHubStudioUpgrade;
