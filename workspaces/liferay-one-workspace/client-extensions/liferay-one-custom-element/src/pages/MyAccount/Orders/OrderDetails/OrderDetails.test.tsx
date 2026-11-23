/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {useOrderDates} from '~/hooks/useOrderDates';
import {useOrganizationAccess} from '~/hooks/useOrganizationAccess';
import {usePlacedOrder} from '~/hooks/usePlacedOrder';

import OrderDetails from './OrderDetails';

vi.mock('~/hooks/useOrderDates', () => ({useOrderDates: vi.fn()}));
vi.mock('~/hooks/useOrganizationAccess', () => ({
	useOrganizationAccess: vi.fn(),
}));
vi.mock('~/hooks/usePlacedOrder', () => ({usePlacedOrder: vi.fn()}));

function mockPlacedOrder(options: object[], placedOrder: object = {}) {
	vi.mocked(usePlacedOrder).mockReturnValue({
		data: {
			createDate: '2026-10-22T18:00:00Z',
			id: 57942,
			placedOrderItems: [
				{
					id: 1,
					name: 'Liferay SaaS',
					options: JSON.stringify(options),
					productId: 101,
					quantity: 1,
					sku: '01t4u00000f7jP1AAI',
				},
			],
			summary: {totalFormatted: '$1,250.00'},
			...placedOrder,
		},
		error: undefined,
		isLoading: false,
	} as unknown as ReturnType<typeof usePlacedOrder>);
}

function renderOrderDetails() {
	return render(
		<MemoryRouter initialEntries={['/orders/57942']}>
			<Routes>
				<Route element={<OrderDetails />} path="/orders/:orderId" />
			</Routes>
		</MemoryRouter>
	);
}

describe('[ROUTE-MY-ACCOUNT-ORDERID] OrderDetails', () => {
	beforeEach(() => {
		vi.clearAllMocks();

		vi.mocked(useOrderDates).mockReturnValue({
			loading: false,
			orderDates: new Map(),
		});

		vi.mocked(useOrganizationAccess).mockReturnValue({
			accountExternalReferenceCode: undefined,
			loading: false,
			organizationAccess: false,
		});
	});

	it('reads the order from the portal without organization access', () => {
		mockPlacedOrder([]);

		renderOrderDetails();

		expect(usePlacedOrder).toHaveBeenLastCalledWith(
			'57942',
			undefined,
			undefined
		);
	});

	it('reads the order through Spring Boot for a member of an organization linked to the account', () => {
		mockPlacedOrder([]);

		vi.mocked(useOrganizationAccess).mockReturnValue({
			accountExternalReferenceCode: 'ACCNT-7',
			loading: false,
			organizationAccess: true,
		});

		renderOrderDetails();

		expect(usePlacedOrder).toHaveBeenLastCalledWith(
			'57942',
			undefined,
			'ACCNT-7'
		);
		expect(screen.getByText('57942')).toBeInTheDocument();
	});

	it('does not request the order while the organization access loads', () => {
		mockPlacedOrder([]);

		vi.mocked(useOrganizationAccess).mockReturnValue({
			accountExternalReferenceCode: undefined,
			loading: true,
			organizationAccess: false,
		});

		renderOrderDetails();

		expect(usePlacedOrder).toHaveBeenLastCalledWith(
			'',
			undefined,
			undefined
		);
	});

	it('shows the order date of the order, not its create date', () => {
		mockPlacedOrder([]);

		vi.mocked(useOrderDates).mockReturnValue({
			loading: false,
			orderDates: new Map([[57942, '2023-09-30T00:00:00Z']]),
		});

		renderOrderDetails();

		expect(screen.getByText('Sep 30, 2023')).toBeTruthy();
		expect(screen.queryByText('Oct 22, 2026')).toBeNull();
	});

	it('shows the billing address of the order', () => {
		mockPlacedOrder([], {
			placedOrderBillingAddress: {
				city: 'Diamond Bar',
				countryISOCode: 'US',
				id: 30130,
				regionISOCode: 'CA',
				street1: '1400 Montefino Ave',
				zip: '91765',
			},
			placedOrderBillingAddressId: 30130,
		});

		renderOrderDetails();

		expect(screen.getByText('Billing Address')).toBeTruthy();
		expect(
			screen.getByText(
				'1400 Montefino Ave, Diamond Bar, CA, 91765, United States'
			)
		).toBeTruthy();
	});

	it('does not show the billing address when the order has none', () => {
		mockPlacedOrder([], {
			placedOrderBillingAddress: {},
			placedOrderBillingAddressId: 0,
		});

		renderOrderDetails();

		expect(screen.queryByText('Billing Address')).toBeNull();
	});

	it('does not show the billing address when the address no longer exists', () => {
		mockPlacedOrder([], {
			placedOrderBillingAddress: {},
			placedOrderBillingAddressId: 30130,
		});

		renderOrderDetails();

		expect(screen.queryByText('Billing Address')).toBeNull();
	});

	it('shows no date while the order date loads', () => {
		mockPlacedOrder([]);

		vi.mocked(useOrderDates).mockReturnValue({
			loading: true,
			orderDates: new Map(),
		});

		renderOrderDetails();

		expect(screen.queryByText('Oct 22, 2026')).toBeNull();
	});

	it('shows the create date when the order date cannot be read', () => {
		mockPlacedOrder([]);

		renderOrderDetails();

		expect(screen.getByText('Oct 22, 2026')).toBeTruthy();
	});

	it('shows the Salesforce product name of an order item', () => {
		mockPlacedOrder([
			{
				key: 'liferay-saas',
				skuOptionValueNames: ['Liferay SaaS - Business Plan'],
			},
		]);

		renderOrderDetails();

		expect(screen.getByText('Liferay SaaS - Business Plan')).toBeTruthy();
		expect(screen.queryByText('Liferay SaaS')).toBeNull();
	});

	it('shows no version column for the order items', () => {
		mockPlacedOrder([]);

		renderOrderDetails();

		expect(screen.getByText('SKU')).toBeTruthy();
		expect(screen.queryByText('Version')).toBeNull();
	});

	it('shows the Salesforce product option before any other option', () => {
		mockPlacedOrder([
			{
				key: 'base-license-usage-type',
				skuOptionValueNames: ['Plan Enterprise'],
			},
			{
				key: 'salesforce-product',
				skuOptionValueNames: ['Liferay SaaS - Enterprise Plan'],
			},
		]);

		renderOrderDetails();

		expect(screen.getByText('Liferay SaaS - Enterprise Plan')).toBeTruthy();
		expect(screen.queryByText('Plan Enterprise')).toBeNull();
	});

	it('shows the order item name for an app with a license tier', () => {
		mockPlacedOrder([
			{
				key: 'base-license-usage-type',
				skuOptionValueNames: ['Developer'],
			},
		]);

		renderOrderDetails();

		expect(screen.getByText('Liferay SaaS')).toBeTruthy();
		expect(screen.queryByText('Developer')).toBeNull();
	});

	it('shows the order item name when the SKU has no options', () => {
		mockPlacedOrder([]);

		renderOrderDetails();

		expect(screen.getByText('Liferay SaaS')).toBeTruthy();
	});

	it('does not show the order total', () => {
		mockPlacedOrder([]);

		renderOrderDetails();

		expect(screen.getByText('57942')).toBeTruthy();
		expect(screen.queryByText('Total')).toBeNull();
		expect(screen.queryByText('$1,250.00')).toBeNull();
	});
});
