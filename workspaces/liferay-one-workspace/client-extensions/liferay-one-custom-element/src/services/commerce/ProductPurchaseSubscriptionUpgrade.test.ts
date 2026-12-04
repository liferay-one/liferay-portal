/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import HeadlessCommerceDeliveryCart from '~/services/headless/HeadlessCommerceDeliveryCart';
import {Liferay} from '~/services/liferay/liferay';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import {INVALID_BILLING_ADDRESS_ERROR_MESSAGE} from './ProductPurchase';
import {ProductPurchaseSubscriptionUpgrade} from './ProductPurchaseSubscriptionUpgrade';

import type {Account} from '~/types/accounts';
import type {Cart} from '~/types/orders';
import type {DeliveryProduct} from '~/types/product';
import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

vi.mock('~/services/headless/CommerceUI', () => ({
	default: {selectAccount: vi.fn()},
}));

vi.mock('~/services/headless/HeadlessCommerceAdminAccount', () => ({
	default: {getAccountAddresses: vi.fn()},
}));

vi.mock('~/services/headless/HeadlessCommerceDeliveryCart', () => ({
	default: {
		checkoutCart: vi.fn(),
		createCart: vi.fn(),
		updateCart: vi.fn(),
	},
}));

vi.mock('~/services/liferay/Analytics', () => ({
	Analytics: {track: vi.fn()},
}));

const account = {id: 7} as Account;

const product = {
	id: 10,
	name: 'Content Marketing Platform',
	productId: 20,
	skus: [
		{externalReferenceCode: 'SKU-OTHER', id: 30},
		{externalReferenceCode: 'SKU-CMP', id: 31},
	],
} as DeliveryProduct;

const subscriptionUpgrade = {
	key: 'liferay-platform-cmp',
	targetSkuExternalReferenceCode: 'SKU-CMP',
	type: SubscriptionUpgradeType.CMP_ADD_ON,
} as SubscriptionUpgrade;

describe('[CLIENT-COMMERCE-PRODUCTPURCHASESUBSCRIPTIONUPGRADE] ProductPurchaseSubscriptionUpgrade', () => {
	const commerceContext = {...Liferay.CommerceContext};

	beforeEach(() => {
		Object.assign(Liferay.CommerceContext, {
			commerceChannelId: '99',
			currency: {currencyCode: 'USD'},
		});

		vi.mocked(HeadlessCommerceDeliveryCart.checkoutCart).mockResolvedValue({
			valid: true,
		} as Cart);
		vi.mocked(HeadlessCommerceDeliveryCart.createCart).mockResolvedValue({
			id: 5,
		} as Cart);
	});

	afterEach(() => {
		Liferay.CommerceContext = {...commerceContext};

		vi.clearAllMocks();
	});

	it('checks out one unit of the upgrade SKU with the project and the upgrade key in the order metadata', async () => {
		const cart = await new ProductPurchaseSubscriptionUpgrade(
			account,
			'EUR',
			product,
			'PRJCT-1',
			subscriptionUpgrade
		).createOrder({billingAddressId: 3} as Cart);

		expect(cart.id).toBe(5);

		const createdCart = vi.mocked(HeadlessCommerceDeliveryCart.createCart)
			.mock.calls[0][1] as Cart;

		expect(createdCart.accountId).toBe(7);
		expect(createdCart.billingAddressId).toBe(3);
		expect(createdCart.cartItems).toHaveLength(1);
		expect(createdCart.cartItems[0]).toMatchObject({
			price: {currency: 'EUR'},
			quantity: 1,
			skuId: 31,
		});
		expect(createdCart.currencyCode).toBe('EUR');
		expect(createdCart.customFields).toEqual({
			'order-metadata': JSON.stringify({
				salesforceProjectId: 'PRJCT-1',
				subscriptionUpgradeKey: 'liferay-platform-cmp',
			}),
		});
		expect(createdCart.orderTypeExternalReferenceCode).toBe('CMP');
		expect(createdCart.paymentMethod).toBeUndefined();
		expect(HeadlessCommerceDeliveryCart.checkoutCart).toHaveBeenCalledWith(
			5
		);
	});

	it('checks out when the billing address fails the checkout validation', async () => {
		vi.mocked(HeadlessCommerceDeliveryCart.checkoutCart).mockResolvedValue({
			errorMessages: [INVALID_BILLING_ADDRESS_ERROR_MESSAGE],
			valid: true,
		} as Cart);

		const cart = await new ProductPurchaseSubscriptionUpgrade(
			account,
			'EUR',
			product,
			'PRJCT-1',
			subscriptionUpgrade
		).createOrder({billingAddressId: 3} as Cart);

		expect(cart.id).toBe(5);
	});

	it('does not check out when the checkout reports another error', async () => {
		vi.mocked(HeadlessCommerceDeliveryCart.checkoutCart).mockResolvedValue({
			errorMessages: ['Invalid shipping address'],
			valid: true,
		} as Cart);

		await expect(
			new ProductPurchaseSubscriptionUpgrade(
				account,
				'EUR',
				product,
				'PRJCT-1',
				subscriptionUpgrade
			).createOrder({billingAddressId: 3} as Cart)
		).rejects.toThrow('Invalid shipping address');
	});

	it('uses the AI Hub order type for the AI Hub tier upgrade', async () => {
		await new ProductPurchaseSubscriptionUpgrade(
			account,
			'EUR',
			product,
			'PRJCT-1',
			{
				...subscriptionUpgrade,
				key: 'ai-hub-studio',
				type: SubscriptionUpgradeType.AI_HUB_TIER,
			}
		).createOrder({billingAddressId: 3} as Cart);

		const createdCart = vi.mocked(HeadlessCommerceDeliveryCart.createCart)
			.mock.calls[0][1] as Cart;

		expect(createdCart.orderTypeExternalReferenceCode).toBe('AI_HUB');
	});

	it('creates no cart when the product does not have the upgrade SKU', async () => {
		await expect(
			new ProductPurchaseSubscriptionUpgrade(
				account,
				'EUR',
				product,
				'PRJCT-1',
				{
					...subscriptionUpgrade,
					targetSkuExternalReferenceCode: 'SKU-MISSING',
				}
			).createOrder({billingAddressId: 3} as Cart)
		).rejects.toThrow('The product does not have the upgrade SKU');

		expect(HeadlessCommerceDeliveryCart.createCart).not.toHaveBeenCalled();
	});
});
