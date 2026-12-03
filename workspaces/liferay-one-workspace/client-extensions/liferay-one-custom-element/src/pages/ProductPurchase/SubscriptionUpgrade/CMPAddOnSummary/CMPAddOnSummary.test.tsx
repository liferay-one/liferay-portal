/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useSubscriptionUpgradeLayoutContext} from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout';
import useSubscriptionUpgradePricing from '~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing';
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
		}: {
			children: ReactNode;
			disabled?: boolean;
		}) => (
			<div>
				{children}

				<button disabled={disabled}>Continue</button>
			</div>
		),
	})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing',
	() => ({default: vi.fn()})
);

function mockPricing(value: unknown) {
	vi.mocked(useSubscriptionUpgradePricing).mockReturnValue(
		value as ReturnType<typeof useSubscriptionUpgradePricing>
	);
}

describe('CMPAddOnSummary', () => {
	beforeEach(() => {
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

	it('reports a price that could not be loaded and blocks the purchase', () => {
		mockPricing({error: new Error(), isLoading: false});

		render(<CMPAddOnSummary />);

		expect(
			screen.getByText('The price of this upgrade could not be loaded.')
		).toBeInTheDocument();
		expect(screen.getByRole('button', {name: 'Continue'})).toBeDisabled();
	});
});
