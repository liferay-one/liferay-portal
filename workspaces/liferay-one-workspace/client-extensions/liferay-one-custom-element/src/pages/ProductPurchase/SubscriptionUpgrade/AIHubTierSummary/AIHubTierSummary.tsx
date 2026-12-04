/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import Loading from '~/components/Loading/Loading';
import AIHubCostBreakdown from '~/pages/ProductPurchase/SubscriptionUpgrade/components/AIHubCostBreakdown/AIHubCostBreakdown';
import AIHubUpgradeUnavailable from '~/pages/ProductPurchase/SubscriptionUpgrade/components/AIHubUpgradeUnavailable/AIHubUpgradeUnavailable';
import {useSubscriptionUpgradeLayoutContext} from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout';
import SubscriptionUpgradeSummary from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeSummary/SubscriptionUpgradeSummary';
import useSubscriptionUpgradePricing from '~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing';
import {ProductPurchaseSubscriptionUpgrade} from '~/services/commerce/ProductPurchaseSubscriptionUpgrade';
import isAIHubStudioUpgrade from '~/utils/isAIHubStudioUpgrade';
import {isAIHubSubscriptionUpgradePricing} from '~/utils/subscriptionUpgradePricingUtils';

import './AIHubTierSummary.css';

import type {Cart} from '~/types/orders';

const AIHubTierSummary = () => {
	const {
		account,
		product,
		projectExternalReferenceCode,
		subscriptionUpgrade,
	} = useSubscriptionUpgradeLayoutContext();

	const {
		data: pricing,
		error,
		isLoading,
	} = useSubscriptionUpgradePricing(
		projectExternalReferenceCode,
		subscriptionUpgrade.key
	);

	if (isLoading) {
		return <Loading.Page />;
	}

	if (
		error ||
		!isAIHubSubscriptionUpgradePricing(pricing) ||
		!isAIHubStudioUpgrade(subscriptionUpgrade)
	) {
		return <AIHubUpgradeUnavailable error={error} />;
	}

	return (
		<SubscriptionUpgradeSummary
			confirmPurchaseModalClassName="ai-hub-confirm-purchase-modal"
			onConfirm={async (billingAddress) => {
				const cart = await new ProductPurchaseSubscriptionUpgrade(
					account,
					pricing.currencyCode,
					product,
					projectExternalReferenceCode,
					subscriptionUpgrade
				).createOrder({billingAddressId: billingAddress.id} as Cart);

				return {orderId: cart.id};
			}}
		>
			<AIHubCostBreakdown pricing={pricing} />
		</SubscriptionUpgradeSummary>
	);
};

export default AIHubTierSummary;
