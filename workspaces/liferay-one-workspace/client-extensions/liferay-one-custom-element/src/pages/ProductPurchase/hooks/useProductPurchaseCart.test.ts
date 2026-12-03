/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, renderHook, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import HeadlessCommerceDeliveryCart from '~/services/headless/HeadlessCommerceDeliveryCart';

import {useCartContext} from '../context/CartContext';
import useProductPurchaseCart from './useProductPurchaseCart';

import type {ChannelCurrency} from '~/types/commerce';
import type {Cart, CartItem} from '~/types/orders';
import type {DeliveryProduct} from '~/types/product';

vi.mock('~/services/headless/HeadlessCommerceDeliveryCart', () => ({
	default: {
		createCart: vi.fn(),
		deleteCart: vi.fn(),
		getAccountCarts: vi.fn(),
		getCartItems: vi.fn(),
		updateCart: vi.fn(),
	},
}));

vi.mock('~/services/liferay/liferay', () => ({
	Liferay: {
		CommerceContext: {
			commerceChannelId: 77,
			currency: {currencyCode: 'USD'},
		},
		ThemeDisplay: {getUserName: () => 'Test User'},
	},
}));

vi.mock('../context/CartContext', () => ({
	useCartContext: vi.fn(),
}));

const cartAPI = vi.mocked(HeadlessCommerceDeliveryCart);

const euro = {
	code: 'EUR',
	id: 3,
	name: {en_US: 'Euro'},
	primary: false,
} as ChannelCurrency;

const product = {id: 100, productId: 10} as DeliveryProduct;

let cartContext: {
	cart: unknown;
	cartItems: {productId: number; quantity: number; skuId: number}[];
	queueCartWrite: <T>(write: () => Promise<T>) => Promise<T>;
	reset: ReturnType<typeof vi.fn>;
	setCart: ReturnType<typeof vi.fn>;
	setCartItems: ReturnType<typeof vi.fn>;
};

function mockCartContext(
	cart: unknown,
	cartItems: {productId: number; quantity: number; skuId: number}[] = []
) {
	let cartWrite: Promise<unknown> = Promise.resolve();

	cartContext = {
		cart,
		cartItems,
		queueCartWrite: <T>(write: () => Promise<T>) => {
			const queuedWrite = cartWrite.then(write);

			cartWrite = queuedWrite.catch(() => undefined);

			return queuedWrite;
		},
		reset: vi.fn(),
		setCart: vi.fn(),
		setCartItems: vi.fn(),
	};

	vi.mocked(useCartContext).mockReturnValue(
		cartContext as unknown as ReturnType<typeof useCartContext>
	);
}

function mockAccountCarts(carts: unknown[]) {
	cartAPI.getAccountCarts.mockResolvedValue({items: carts} as never);
}

describe('[HOOK-PRODUCTPURCHASE-USEPRODUCTPURCHASECART] useProductPurchaseCart', () => {
	beforeEach(() => {
		vi.clearAllMocks();

		cartAPI.deleteCart.mockResolvedValue(undefined as never);
		mockAccountCarts([]);
		mockCartContext(undefined);
	});

	describe('addCart', () => {
		it('creates a cart when none exists and appends a new item', async () => {
			cartAPI.createCart.mockResolvedValue({id: 5} as never);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			let returnedCart: unknown;

			await act(async () => {
				returnedCart = await result.current.addCart(10, 20);
			});

			expect(cartAPI.createCart).toHaveBeenCalledWith(77, {
				accountId: 1,
				currencyCode: 'USD',
				orderTypeExternalReferenceCode: 'DXP',
			});
			expect(cartContext.setCart).toHaveBeenCalledWith({id: 5});
			expect(cartContext.setCartItems).toHaveBeenCalledWith([
				{productId: 10, quantity: 1, skuId: 20},
			]);
			expect(returnedCart).toEqual({
				cartItems: [{productId: 10, quantity: 1, skuId: 20}],
				id: 5,
			});
		});

		it('creates the cart in the currency of the account', async () => {
			cartAPI.createCart.mockResolvedValue({id: 5} as never);

			const {result} = renderHook(() =>
				useProductPurchaseCart(euro, 1, undefined, 'DXP', undefined)
			);

			await act(async () => {
				await result.current.addCart(10, 20);
			});

			expect(cartAPI.createCart).toHaveBeenCalledWith(77, {
				accountId: 1,
				currencyCode: 'EUR',
				orderTypeExternalReferenceCode: 'DXP',
			});
		});

		it('creates the cart with the selected billing address', async () => {
			cartAPI.createCart.mockResolvedValue({id: 5} as never);

			const {result} = renderHook(() =>
				useProductPurchaseCart(euro, 1, 52, 'DXP', undefined)
			);

			await act(async () => {
				await result.current.addCart(10, 20);
			});

			expect(cartAPI.createCart).toHaveBeenCalledWith(77, {
				accountId: 1,
				billingAddressId: 52,
				currencyCode: 'EUR',
				orderTypeExternalReferenceCode: 'DXP',
			});
		});

		it('increments the quantity of an existing SKU without creating a cart', async () => {
			mockCartContext({id: 5}, [
				{productId: 10, quantity: 2, skuId: 20},
				{productId: 11, quantity: 1, skuId: 21},
			]);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			await act(async () => {
				await result.current.addCart(10, 20);
			});

			expect(cartAPI.createCart).not.toHaveBeenCalled();
			expect(cartContext.setCart).not.toHaveBeenCalled();
			expect(cartContext.setCartItems).toHaveBeenCalledWith([
				{productId: 10, quantity: 3, skuId: 20},
				{productId: 11, quantity: 1, skuId: 21},
			]);
		});

		it('appends a new SKU to an existing cart', async () => {
			mockCartContext({id: 5}, [{productId: 10, quantity: 1, skuId: 20}]);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			await act(async () => {
				await result.current.addCart(12, 22);
			});

			expect(cartAPI.createCart).not.toHaveBeenCalled();
			expect(cartContext.setCartItems).toHaveBeenCalledWith([
				{productId: 10, quantity: 1, skuId: 20},
				{productId: 12, quantity: 1, skuId: 22},
			]);
		});
	});

	describe('updateCart', () => {
		it('waits for a billing address update on the cart before it writes', async () => {
			mockCartContext({id: 5});

			let resolveBillingAddressUpdate: (cart: unknown) => void = () => {};

			cartAPI.updateCart
				.mockReturnValueOnce(
					new Promise((resolve) => {
						resolveBillingAddressUpdate = resolve;
					}) as never
				)
				.mockResolvedValueOnce({id: 5} as never);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			let billingAddressUpdate: Promise<void> = Promise.resolve();
			let cartUpdate: Promise<unknown> = Promise.resolve();

			act(() => {
				billingAddressUpdate = result.current.updateBillingAddress(52);
				cartUpdate = result.current.updateCart(5, {
					billingAddressId: 60,
				});
			});

			await act(async () => {
				await Promise.resolve();
			});

			expect(cartAPI.updateCart).toHaveBeenCalledTimes(1);

			await act(async () => {
				resolveBillingAddressUpdate({id: 5});

				await billingAddressUpdate;
				await cartUpdate;
			});

			expect(cartAPI.updateCart).toHaveBeenNthCalledWith(2, 5, {
				billingAddressId: 60,
			});
		});

		it('waits for a cart items update of the cart context before it writes', async () => {
			const actualCartContext = await vi.importActual<
				typeof import('../context/CartContext')
			>('../context/CartContext');

			vi.mocked(useCartContext).mockImplementation(
				actualCartContext.useCartContext
			);

			let resolveCartItemsUpdate: (cart: unknown) => void = () => {};

			cartAPI.updateCart
				.mockReturnValueOnce(
					new Promise((resolve) => {
						resolveCartItemsUpdate = resolve;
					}) as never
				)
				.mockResolvedValueOnce({id: 5} as never);

			const {result} = renderHook(
				() => ({
					cartContext: actualCartContext.useCartContext(),
					productPurchaseCart: useProductPurchaseCart(
						undefined,
						1,
						undefined,
						'DXP',
						undefined
					),
				}),
				{wrapper: actualCartContext.CartProvider}
			);

			act(() => {
				result.current.cartContext.setCart({id: 5} as Cart);
			});

			let cartUpdate: Promise<unknown> = Promise.resolve();

			act(() => {
				result.current.cartContext.setCartItems([
					{productId: 10, quantity: 1, skuId: 20} as CartItem,
				]);

				cartUpdate = result.current.productPurchaseCart.updateCart(5, {
					billingAddressId: 60,
				});
			});

			await act(async () => {
				await Promise.resolve();
			});

			expect(cartAPI.updateCart).toHaveBeenCalledTimes(1);
			expect(cartAPI.updateCart).toHaveBeenNthCalledWith(1, 5, {
				cartItems: [{productId: 10, quantity: 1, skuId: 20}],
			});

			await act(async () => {
				resolveCartItemsUpdate({id: 5});

				await cartUpdate;
			});

			expect(cartAPI.updateCart).toHaveBeenNthCalledWith(2, 5, {
				billingAddressId: 60,
			});
		});

		it('still writes after an earlier write fails', async () => {
			mockCartContext({id: 5});

			cartAPI.updateCart
				.mockRejectedValueOnce(new Error('conflict'))
				.mockResolvedValueOnce({id: 5} as never);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			await act(async () => {
				await result.current
					.updateCart(5, {billingAddressId: 52})
					.catch(() => undefined);
			});

			await act(async () => {
				await expect(
					result.current.updateCart(5, {billingAddressId: 53})
				).resolves.toEqual({id: 5});
			});
		});
	});

	describe('updateBillingAddress', () => {
		it('puts the billing address on the cart and reports the update while it runs', async () => {
			mockCartContext({id: 5});
			cartAPI.updateCart.mockResolvedValue({
				billingAddressId: 52,
				id: 5,
			} as never);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			let update: Promise<void> = Promise.resolve();

			act(() => {
				update = result.current.updateBillingAddress(52);
			});

			expect(result.current.isUpdatingBillingAddress).toBe(true);

			await act(async () => {
				await update;
			});

			expect(cartAPI.updateCart).toHaveBeenCalledWith(5, {
				billingAddressId: 52,
			});
			expect(cartContext.setCart).toHaveBeenCalledWith({
				billingAddressId: 52,
				id: 5,
			});
			expect(result.current.isUpdatingBillingAddress).toBe(false);
		});

		it('ignores the response when another cart replaced the cart in the meantime', async () => {
			mockCartContext({id: 5});

			let resolveUpdate: (cart: unknown) => void = () => {};

			cartAPI.updateCart.mockReturnValue(
				new Promise((resolve) => {
					resolveUpdate = resolve;
				}) as never
			);

			const {rerender, result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			let update: Promise<void> = Promise.resolve();

			act(() => {
				update = result.current.updateBillingAddress(52);
			});

			mockCartContext({id: 12});

			rerender();

			await act(async () => {
				resolveUpdate({id: 5});

				await update;
			});

			expect(cartContext.setCart).not.toHaveBeenCalled();
		});
	});

	describe('removeFromCart', () => {
		it('decrements the quantity of a SKU', async () => {
			mockCartContext({id: 5}, [{productId: 10, quantity: 2, skuId: 20}]);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			await act(async () => {
				await result.current.removeFromCart(20);
			});

			expect(cartContext.setCartItems).toHaveBeenCalledWith([
				{productId: 10, quantity: 1, skuId: 20},
			]);
		});

		it('drops a SKU whose quantity reaches zero', async () => {
			mockCartContext({id: 5}, [
				{productId: 10, quantity: 1, skuId: 20},
				{productId: 11, quantity: 1, skuId: 21},
			]);

			const {result} = renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			await act(async () => {
				await result.current.removeFromCart(20);
			});

			expect(cartContext.setCartItems).toHaveBeenCalledWith([
				{productId: 11, quantity: 1, skuId: 21},
			]);
		});
	});

	describe('open cart restore', () => {
		it('does not load carts without an account or a product', async () => {
			renderHook(() =>
				useProductPurchaseCart(
					undefined,
					undefined,
					undefined,
					'DXP',
					product
				)
			);
			renderHook(() =>
				useProductPurchaseCart(
					undefined,
					1,
					undefined,
					'DXP',
					undefined
				)
			);

			await Promise.resolve();

			expect(cartAPI.getAccountCarts).not.toHaveBeenCalled();
		});

		it('restores an open cart matching the order type and author that holds the product', async () => {
			const openCart = {
				author: 'Test User',
				id: 9,
				orderStatusInfo: {label: 'open'},
				orderTypeExternalReferenceCode: 'DXP',
			};
			const openCartItems = [{productId: 10, quantity: 1, skuId: 20}];

			mockAccountCarts([
				{
					id: 8,
					orderStatusInfo: {label: 'open'},
					orderTypeExternalReferenceCode: 'OTHER',
				},
				openCart,
			]);
			cartAPI.getCartItems.mockResolvedValue({
				items: openCartItems,
			} as never);

			renderHook(() =>
				useProductPurchaseCart(undefined, 1, undefined, 'DXP', product)
			);

			await waitFor(() =>
				expect(cartContext.setCart).toHaveBeenCalledWith(openCart)
			);

			expect(cartAPI.getAccountCarts).toHaveBeenCalledWith(1, 77);
			expect(cartAPI.getCartItems).toHaveBeenCalledWith(9);
			expect(cartContext.setCartItems).toHaveBeenCalledWith(
				openCartItems
			);
			expect(cartAPI.deleteCart).not.toHaveBeenCalled();
		});

		it('restores an open cart with no author when it holds the product by ID', async () => {
			const openCart = {
				id: 9,
				orderStatusInfo: {label: 'open'},
				orderTypeExternalReferenceCode: 'DXP',
			};

			mockAccountCarts([openCart]);
			cartAPI.getCartItems.mockResolvedValue({
				items: [{productId: 100, quantity: 1, skuId: 20}],
			} as never);

			renderHook(() =>
				useProductPurchaseCart(undefined, 1, undefined, 'DXP', {
					id: 100,
				} as DeliveryProduct)
			);

			await waitFor(() =>
				expect(cartContext.setCart).toHaveBeenCalledWith(openCart)
			);
		});

		it('keeps an open cart that is in the currency of the account', async () => {
			const openCart = {
				author: 'Test User',
				id: 9,
				orderStatusInfo: {label: 'open'},
				orderTypeExternalReferenceCode: 'DXP',
				summary: {currency: 'Euro'},
			};

			mockAccountCarts([openCart]);
			cartAPI.getCartItems.mockResolvedValue({
				items: [{productId: 10, quantity: 2, skuId: 20}],
			} as never);

			renderHook(() =>
				useProductPurchaseCart(euro, 1, undefined, 'DXP', product)
			);

			await waitFor(() =>
				expect(cartContext.setCart).toHaveBeenCalledWith(openCart)
			);

			expect(cartAPI.createCart).not.toHaveBeenCalled();
			expect(cartAPI.deleteCart).not.toHaveBeenCalled();
		});

		it('moves the items of an open cart in another currency to a new cart in the currency of the account', async () => {
			mockAccountCarts([
				{
					author: 'Test User',
					id: 9,
					orderStatusInfo: {label: 'open'},
					orderTypeExternalReferenceCode: 'DXP',
					summary: {currency: 'US Dollar'},
				},
			]);
			cartAPI.createCart.mockResolvedValue({id: 12} as never);
			cartAPI.getCartItems.mockResolvedValue({
				items: [{id: 31, productId: 10, quantity: 2, skuId: 20}],
			} as never);

			renderHook(() =>
				useProductPurchaseCart(euro, 1, 52, 'DXP', product)
			);

			await waitFor(() =>
				expect(cartContext.setCart).toHaveBeenCalledWith({id: 12})
			);

			expect(cartAPI.createCart).toHaveBeenCalledWith(77, {
				accountId: 1,
				billingAddressId: 52,
				cartItems: [{productId: 10, quantity: 2, skuId: 20}],
				currencyCode: 'EUR',
				orderTypeExternalReferenceCode: 'DXP',
			});
			expect(cartAPI.deleteCart).toHaveBeenCalledWith(9);
			expect(cartContext.setCartItems).toHaveBeenCalledWith([
				{productId: 10, quantity: 2, skuId: 20},
			]);
		});

		it('keeps the open cart when the new cart in the currency of the account cannot be created', async () => {
			mockAccountCarts([
				{
					author: 'Test User',
					id: 9,
					orderStatusInfo: {label: 'open'},
					orderTypeExternalReferenceCode: 'DXP',
					summary: {currency: 'US Dollar'},
				},
			]);
			cartAPI.createCart.mockRejectedValue(new Error('Unavailable'));
			cartAPI.getCartItems.mockResolvedValue({
				items: [{productId: 10, quantity: 2, skuId: 20}],
			} as never);

			vi.spyOn(console, 'error').mockImplementation(() => {});

			renderHook(() =>
				useProductPurchaseCart(euro, 1, undefined, 'DXP', product)
			);

			await waitFor(() =>
				expect(console.error).toHaveBeenCalledWith(
					'Unable to change the cart currency',
					expect.any(Error)
				)
			);

			expect(cartAPI.deleteCart).not.toHaveBeenCalled();
			expect(cartContext.setCart).not.toHaveBeenCalled();
		});

		it('deletes an open cart that lacks the product and resets the cart', async () => {
			mockAccountCarts([
				{
					author: 'Test User',
					id: 9,
					orderStatusInfo: {label: 'open'},
					orderTypeExternalReferenceCode: 'DXP',
				},
			]);
			cartAPI.getCartItems.mockResolvedValue({
				items: [{productId: 99, quantity: 1, skuId: 20}],
			} as never);

			renderHook(() =>
				useProductPurchaseCart(undefined, 1, undefined, 'DXP', product)
			);

			await waitFor(() => expect(cartContext.reset).toHaveBeenCalled());

			expect(cartAPI.deleteCart).toHaveBeenCalledWith(9);
			expect(cartContext.setCart).not.toHaveBeenCalled();
			expect(cartContext.setCartItems).not.toHaveBeenCalled();
		});

		it('ignores a matching cart that is not open', async () => {
			mockAccountCarts([
				{
					author: 'Test User',
					id: 9,
					orderStatusInfo: {label: 'pending'},
					orderTypeExternalReferenceCode: 'DXP',
				},
			]);

			renderHook(() =>
				useProductPurchaseCart(undefined, 1, undefined, 'DXP', product)
			);

			await waitFor(() =>
				expect(cartAPI.getAccountCarts).toHaveBeenCalled()
			);
			await Promise.resolve();

			expect(cartAPI.getCartItems).not.toHaveBeenCalled();
			expect(cartAPI.deleteCart).not.toHaveBeenCalled();
			expect(cartContext.setCart).not.toHaveBeenCalled();
		});

		it('reports that the cart is syncing until the open cart is restored', async () => {
			const openCart = {
				author: 'Test User',
				id: 9,
				orderStatusInfo: {label: 'open'},
				orderTypeExternalReferenceCode: 'DXP',
				summary: {currency: 'Euro'},
			};

			mockAccountCarts([openCart]);
			cartAPI.getCartItems.mockResolvedValue({
				items: [{productId: 10, quantity: 1, skuId: 20}],
			} as never);

			const {result} = renderHook(() =>
				useProductPurchaseCart(euro, 1, undefined, 'DXP', product)
			);

			expect(result.current.isSyncingCart).toBe(true);

			await waitFor(() =>
				expect(result.current.isSyncingCart).toBe(false)
			);

			expect(cartContext.setCart).toHaveBeenCalledWith(openCart);
		});

		it('ignores an open cart written by another author', async () => {
			mockAccountCarts([
				{
					author: 'Someone Else',
					id: 9,
					orderStatusInfo: {label: 'open'},
					orderTypeExternalReferenceCode: 'DXP',
				},
			]);

			renderHook(() =>
				useProductPurchaseCart(undefined, 1, undefined, 'DXP', product)
			);

			await waitFor(() =>
				expect(cartAPI.getAccountCarts).toHaveBeenCalled()
			);
			await Promise.resolve();

			expect(cartAPI.getCartItems).not.toHaveBeenCalled();
			expect(cartContext.setCart).not.toHaveBeenCalled();
		});
	});
});
