/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useSubscriptionUpgradeLayoutContext} from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout';
import useSubscriptionUpgradePricing from '~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing';
import {ProductPurchaseSubscriptionUpgrade} from '~/services/commerce/ProductPurchaseSubscriptionUpgrade';
import {Liferay} from '~/services/liferay/liferay';

import CMPAddOnSummary from './CMPAddOnSummary';

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout',
	() => ({useSubscriptionUpgradeLayoutContext: vi.fn()})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeSummary/SubscriptionUpgradeSummary',
	() => ({
		default: ({
			children,
			disabled,
			onConfirm,
		}: {
			children: ReactNode;
			disabled?: boolean;
			onConfirm: (billingAddress: {id: number}) => Promise<unknown>;
		}) => (
			<div>
				{children}

				<button disabled={disabled} onClick={() => onConfirm({id: 3})}>
					Continue
				</button>
			</div>
		),
	})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing',
	() => ({default: vi.fn()})
);

vi.mock('~/services/commerce/ProductPurchaseSubscriptionUpgrade', () => ({
	ProductPurchaseSubscriptionUpgrade: vi.fn(),
}));

const createOrder = vi.fn();

function mockPricing(value: unknown) {
	vi.mocked(useSubscriptionUpgradePricing).mockReturnValue(
		value as ReturnType<typeof useSubscriptionUpgradePricing>
	);
}

describe('CMPAddOnSummary', () => {
	beforeEach(() => {
		createOrder.mockResolvedValue({id: 5});

		vi.mocked(ProductPurchaseSubscriptionUpgrade).mockImplementation(
			function () {
				return {createOrder};
			} as unknown as typeof ProductPurchaseSubscriptionUpgrade
		);

		Liferay.ThemeDisplay.getBCP47LanguageId = () => 'en-US';

		vi.mocked(useSubscriptionUpgradeLayoutContext).mockReturnValue({
			account: {id: 7},
			product: {name: 'Content Marketing Platform'},
			projectExternalReferenceCode: 'PRJCT-1',
			subscriptionUpgrade: {
				key: 'liferay-platform-cmp',
				targetProduct: 'CMP',
			},
		} as unknown as ReturnType<typeof useSubscriptionUpgradeLayoutContext>);
	});

	afterEach(() => {
		vi.clearAllMocks();
	});

	it('requests the price of the upgrade of the project', () => {
		mockPricing({isLoading: false});

		render(<CMPAddOnSummary />);

		expect(useSubscriptionUpgradePricing).toHaveBeenCalledWith(
			'PRJCT-1',
			'liferay-platform-cmp'
		);
	});

	it('renders the one line of the add-on from the price', () => {
		mockPricing({
			data: {
				contractEndDate: '2027-10-31T00:00:00Z',
				currencyCode: 'USD',
				key: 'liferay-platform-cmp',
				remainingDays: 30,
				remainingMonths: 10,
				remainingTermPercentage: 91.51,
				targetAnnualPrice: 10000,
				total: 9150.68,
			},
			isLoading: false,
		});

		render(<CMPAddOnSummary />);

		const row = screen
			.getByText('Content Marketing Platform')
			.closest('tr') as HTMLElement;

		expect(row).toHaveTextContent('1');
		expect(row).toHaveTextContent('$10,000.00');
		expect(row).toHaveTextContent('$9,150.68');
		expect(screen.getByRole('button', {name: 'Continue'})).toBeEnabled();
	});

	it('creates the order in the currency of the price', async () => {
		mockPricing({
			data: {
				contractEndDate: '2027-10-31T00:00:00Z',
				currencyCode: 'EUR',
				key: 'liferay-platform-cmp',
				remainingDays: 30,
				remainingMonths: 10,
				remainingTermPercentage: 91.51,
				targetAnnualPrice: 10000,
				total: 9150.68,
			},
			isLoading: false,
		});

		render(<CMPAddOnSummary />);

		await userEvent.click(screen.getByRole('button', {name: 'Continue'}));

		expect(ProductPurchaseSubscriptionUpgrade).toHaveBeenCalledWith(
			{id: 7},
			'EUR',
			{name: 'Content Marketing Platform'},
			'PRJCT-1',
			{key: 'liferay-platform-cmp', targetProduct: 'CMP'}
		);
		expect(createOrder).toHaveBeenCalledWith({billingAddressId: 3});
	});

	it('reports a price that could not be loaded and blocks the purchase', () => {
		mockPricing({error: new Error(), isLoading: false});

		render(<CMPAddOnSummary />);

		expect(
			screen.getByText('The price of this upgrade could not be loaded.')
		).toBeInTheDocument();
		expect(screen.getByRole('button', {name: 'Continue'})).toBeDisabled();
	});
});
