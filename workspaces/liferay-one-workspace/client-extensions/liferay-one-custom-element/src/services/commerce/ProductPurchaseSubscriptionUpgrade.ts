/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';
import {OrderTypes} from '~/types/orders';
import {OrderCustomFields} from '~/utils/orderUtils';

import ProductPurchase from './ProductPurchase';

import type {Account} from '~/types/accounts';
import type {Cart} from '~/types/orders';
import type {DeliveryProduct} from '~/types/product';
import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

const ORDER_TYPES: Record<SubscriptionUpgradeType, OrderTypes> = {
	[SubscriptionUpgradeType.AI_HUB_TIER]: OrderTypes.AI_HUB,
	[SubscriptionUpgradeType.CMP_ADD_ON]: OrderTypes.CMP,
};

export class ProductPurchaseSubscriptionUpgrade extends ProductPurchase {
	constructor(
		account: Account,
		product: DeliveryProduct,
		private readonly projectExternalReferenceCode: string,
		private readonly subscriptionUpgrade: SubscriptionUpgrade
	) {
		super(account, product);

		this.orderTypeExternalReferenceCode =
			ORDER_TYPES[subscriptionUpgrade.type];
	}

	protected getCart() {
		const sku = this.product.skus.find(
			(sku) =>
				sku.externalReferenceCode ===
				this.subscriptionUpgrade.targetSkuExternalReferenceCode
		);

		if (!sku) {
			throw new Error('The product does not have the upgrade SKU');
		}

		return {
			...super.getCart(),
			cartItems: super.getCartItems(sku.id),
			customFields: {
				[OrderCustomFields.ORDER_METADATA]: JSON.stringify({
					salesforceProjectId: this.projectExternalReferenceCode,
					subscriptionUpgradeKey: this.subscriptionUpgrade.key,
				}),
			},
		} as Cart;
	}
}
