/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {getSiteURL} from '~/utils/siteUtils';

import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

type SubscriptionUpgradeURLParameters = {
	accountExternalReferenceCode?: string;
	currentProductExternalReferenceCode?: string;
	projectExternalReferenceCode: string;
	returnTo?: 'home';
	subscriptionUpgrade: SubscriptionUpgrade;
};

export function getSubscriptionUpgradeURL({
	accountExternalReferenceCode,
	currentProductExternalReferenceCode,
	projectExternalReferenceCode,
	returnTo,
	subscriptionUpgrade,
}: SubscriptionUpgradeURLParameters) {
	const searchParams = new URLSearchParams({
		accountExternalReferenceCode: accountExternalReferenceCode ?? '',
		currentProductExternalReferenceCode:
			currentProductExternalReferenceCode ?? '',
		productId: String(subscriptionUpgrade.targetProductId),
		projectExternalReferenceCode,
		subscriptionUpgradeKey: subscriptionUpgrade.key,
		upgradeType: subscriptionUpgrade.type,
	});

	if (returnTo) {
		searchParams.set('returnTo', returnTo);
	}

	return `${getSiteURL()}/product-purchase?${searchParams}#/`;
}

export default getSubscriptionUpgradeURL;
