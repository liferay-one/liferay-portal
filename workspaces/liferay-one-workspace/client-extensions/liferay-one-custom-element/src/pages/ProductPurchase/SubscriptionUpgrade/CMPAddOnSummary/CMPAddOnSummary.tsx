/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import Loading from '~/components/Loading/Loading';
import i18n from '~/i18n';
import CostBreakdown from '~/pages/ProductPurchase/SubscriptionUpgrade/components/CostBreakdown/CostBreakdown';
import {useSubscriptionUpgradeLayoutContext} from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout';
import SubscriptionUpgradeSummary from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeSummary/SubscriptionUpgradeSummary';
import useSubscriptionUpgradePricing from '~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing';
import {ProductPurchaseSubscriptionUpgrade} from '~/services/commerce/ProductPurchaseSubscriptionUpgrade';

import type {Cart} from '~/types/orders';

const CMPAddOnSummary = () => {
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

	return (
		<SubscriptionUpgradeSummary
			disabled={!pricing}
			onConfirm={async (billingAddress) => {
				if (!pricing) {
					throw new Error('The price of the upgrade is not loaded');
				}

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
			{error && (
				<ClayAlert className="mb-0" displayType="danger">
					{i18n.translate(
						'the-price-of-this-upgrade-could-not-be-loaded'
					)}
				</ClayAlert>
			)}

			{pricing && (
				<CostBreakdown
					lineItems={[
						{
							annualTotal: pricing.targetAnnualPrice,
							name: product.name,
							quantity: 1,
							total: pricing.total,
							unitPrice:
								pricing.targetAnnualPrice ?? pricing.total,
						},
					]}
					pricing={pricing}
				/>
			)}
		</SubscriptionUpgradeSummary>
	);
};

export default CMPAddOnSummary;
