/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {useSubscriptionUpgradeLayoutContext} from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout';
import SubscriptionUpgradeSummary from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeSummary/SubscriptionUpgradeSummary';
import useSubscriptionUpgradePricing from '~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing';
import {ProductPurchaseSubscriptionUpgrade} from '~/services/commerce/ProductPurchaseSubscriptionUpgrade';
import FetcherError from '~/services/fetcher/FetcherError';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import AIHubTierSummary from './AIHubTierSummary';

import type {Account} from '~/types/accounts';
import type {BillingAddress} from '~/types/orders';
import type {DeliveryProduct} from '~/types/product';
import type {
	SubscriptionUpgrade,
	SubscriptionUpgradePricing,
} from '~/types/subscriptionUpgrade';

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/components/AIHubCostBreakdown/AIHubCostBreakdown',
	() => ({
		default: () => <div>Cost Breakdown</div>,
	})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout',
	() => ({
		useSubscriptionUpgradeLayoutContext: vi.fn(),
	})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeSummary/SubscriptionUpgradeSummary',
	() => ({
		default: vi.fn(({children}: {children: ReactNode}) => (
			<div>{children}</div>
		)),
	})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing',
	() => ({
		default: vi.fn(),
	})
);

const {createOrder} = vi.hoisted(() => ({createOrder: vi.fn()}));

vi.mock('~/services/commerce/ProductPurchaseSubscriptionUpgrade', () => ({
	ProductPurchaseSubscriptionUpgrade: vi.fn(
		class {
			createOrder = createOrder;
		}
	),
}));

const pricing: SubscriptionUpgradePricing = {
	contractEndDate: '2027-06-10T00:00:00Z',
	credit: -4500,
	currencyCode: 'USD',
	currentMonthlyPrice: 500,
	key: 'ai-hub-studio',
	remainingDays: 0,
	remainingMonths: 9,
	remainingTermPercentage: 75,
	targetCost: 13500,
	targetMonthlyPrice: 1500,
	total: 9000,
};

function fetcherError(status: number) {
	const error = new FetcherError(
		'An error occurred while fetching the data.'
	);

	error.status = status;

	return error;
}

const subscriptionUpgrade: SubscriptionUpgrade = {
	contractEndDate: '2027-06-10',
	currentSkuExternalReferenceCode: 'AI-HUB-ACTIVATE',
	key: 'ai-hub-studio',
	targetProduct: 'AI Hub Studio',
	targetProductId: 4321,
	targetSkuExternalReferenceCode: 'AI-HUB-STUDIO',
	type: SubscriptionUpgradeType.AI_HUB_TIER,
};

function mockContext(upgrade: SubscriptionUpgrade = subscriptionUpgrade) {
	vi.mocked(useSubscriptionUpgradeLayoutContext).mockReturnValue({
		account: {id: 7} as Account,
		actions: {exit: vi.fn(), nextStep: vi.fn(), previousStep: vi.fn()},
		product: {} as DeliveryProduct,
		projectExternalReferenceCode: 'PROJECT-1',
		subscriptionUpgrade: upgrade,
	});
}

function mockPricing(
	value: Partial<ReturnType<typeof useSubscriptionUpgradePricing>>
) {
	vi.mocked(useSubscriptionUpgradePricing).mockReturnValue({
		isLoading: false,
		...value,
	} as ReturnType<typeof useSubscriptionUpgradePricing>);
}

describe('AIHubTierSummary', () => {
	beforeEach(() => {
		vi.clearAllMocks();

		mockContext();
	});

	it('renders the cost breakdown in the summary with the AI Hub confirm modal', () => {
		mockPricing({data: pricing});

		render(<AIHubTierSummary />);

		expect(screen.getByText('Cost Breakdown')).toBeInTheDocument();
		expect(vi.mocked(SubscriptionUpgradeSummary).mock.calls[0][0]).toEqual(
			expect.objectContaining({
				confirmPurchaseModalClassName: 'ai-hub-confirm-purchase-modal',
			})
		);
	});

	it('checks out the upgrade for the project with the billing address', async () => {
		createOrder.mockResolvedValue({id: 99});

		mockPricing({data: pricing});

		render(<AIHubTierSummary />);

		await expect(
			vi.mocked(SubscriptionUpgradeSummary).mock.calls[0][0].onConfirm({
				id: 11,
			} as BillingAddress)
		).resolves.toEqual({orderId: 99});

		expect(ProductPurchaseSubscriptionUpgrade).toHaveBeenCalledWith(
			{id: 7},
			'USD',
			{},
			'PROJECT-1',
			subscriptionUpgrade
		);
		expect(createOrder).toHaveBeenCalledWith({billingAddressId: 11});
	});

	it('shows the upgrade as unavailable without the AI Hub prices', () => {
		mockPricing({data: {...pricing, credit: undefined}});

		render(<AIHubTierSummary />);

		expect(screen.getByText('Upgrade Unavailable')).toBeInTheDocument();
		expect(SubscriptionUpgradeSummary).not.toHaveBeenCalled();
	});

	it('asks the user to try again when the pricing fails', () => {
		mockPricing({error: fetcherError(500)});

		render(<AIHubTierSummary />);

		expect(screen.getByText('Try again later.')).toBeInTheDocument();
		expect(SubscriptionUpgradeSummary).not.toHaveBeenCalled();
	});

	it('shows the upgrade as unavailable when the backend finds no price', () => {
		mockPricing({error: fetcherError(404)});

		render(<AIHubTierSummary />);

		expect(
			screen.getByText(
				'This upgrade is not available for the selected project.'
			)
		).toBeInTheDocument();
		expect(SubscriptionUpgradeSummary).not.toHaveBeenCalled();
	});

	it('asks for the pricing of the upgrade of the project', () => {
		mockPricing({data: pricing});

		render(<AIHubTierSummary />);

		expect(useSubscriptionUpgradePricing).toHaveBeenCalledWith(
			'PROJECT-1',
			'ai-hub-studio'
		);
	});

	it('shows the upgrade as unavailable for another upgrade', () => {
		mockContext({
			...subscriptionUpgrade,
			type: SubscriptionUpgradeType.CMP_ADD_ON,
		});
		mockPricing({data: pricing});

		render(<AIHubTierSummary />);

		expect(screen.getByText('Upgrade Unavailable')).toBeInTheDocument();
	});
});
