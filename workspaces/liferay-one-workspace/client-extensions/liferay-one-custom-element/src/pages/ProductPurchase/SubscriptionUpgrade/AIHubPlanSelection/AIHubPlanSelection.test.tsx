/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {useSubscriptionUpgradeLayoutContext} from '~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout';
import useSubscriptionUpgradePricing from '~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing';
import FetcherError from '~/services/fetcher/FetcherError';
import {Liferay} from '~/services/liferay/liferay';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import AIHubPlanSelection from './AIHubPlanSelection';

import type {Account} from '~/types/accounts';
import type {DeliveryProduct} from '~/types/product';
import type {SubscriptionUpgradePricing} from '~/types/subscriptionUpgrade';

const {openModal} = vi.hoisted(() => ({
	openModal: vi.fn(),
}));

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/AIHubPlanSelection/hooks/useAIHubRequirementsModal',
	() => ({
		useAIHubRequirementsModal: () => ({openModal}),
	})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/components/SubscriptionUpgradeLayout/SubscriptionUpgradeLayout',
	() => ({
		useSubscriptionUpgradeLayoutContext: vi.fn(),
	})
);

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing',
	() => ({
		default: vi.fn(),
	})
);

const nextStep = vi.fn();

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

function mockPricing(data?: SubscriptionUpgradePricing) {
	vi.mocked(useSubscriptionUpgradePricing).mockReturnValue({
		data,
		isLoading: false,
	} as ReturnType<typeof useSubscriptionUpgradePricing>);
}

describe('AIHubPlanSelection', () => {
	beforeEach(() => {
		nextStep.mockReset();
		openModal.mockReset();

		Liferay.ThemeDisplay.getBCP47LanguageId = () => 'en-US';

		vi.mocked(useSubscriptionUpgradeLayoutContext).mockReturnValue({
			account: {id: 7} as Account,
			actions: {exit: vi.fn(), nextStep, previousStep: vi.fn()},
			product: {} as DeliveryProduct,
			projectExternalReferenceCode: 'PROJECT-1',
			subscriptionUpgrade: {
				contractEndDate: '2027-06-10',
				currentSkuExternalReferenceCode: 'AI-HUB-ACTIVATE',
				key: 'ai-hub-studio',
				targetProduct: 'AI Hub Studio',
				targetProductId: 4321,
				targetSkuExternalReferenceCode: 'AI-HUB-STUDIO',
				type: SubscriptionUpgradeType.AI_HUB_TIER,
			},
		});
	});

	it('asks for the pricing of the AI Hub tier upgrade', () => {
		mockPricing(pricing);

		render(<AIHubPlanSelection />);

		expect(useSubscriptionUpgradePricing).toHaveBeenCalledWith(
			'PROJECT-1',
			'ai-hub-studio'
		);
	});

	it('marks Activate as the current plan with no change', () => {
		mockPricing(pricing);

		render(<AIHubPlanSelection />);

		expect(screen.getByText('No Change')).toBeInTheDocument();
		expect(
			screen.getByRole('button', {name: 'Current Plan'})
		).toBeDisabled();
	});

	it('shows the monthly difference between Studio and the current plan', () => {
		mockPricing(pricing);

		render(<AIHubPlanSelection />);

		expect(screen.getByText('+ $1,000.00')).toBeInTheDocument();
	});

	it('shows the AI Hub requirements before it moves to the summary', async () => {
		mockPricing(pricing);

		render(<AIHubPlanSelection />);

		await userEvent.click(screen.getByRole('button', {name: 'Purchase'}));

		expect(openModal).toHaveBeenCalledWith(nextStep);
		expect(nextStep).not.toHaveBeenCalled();
	});

	it('shows the price per month only for Studio', () => {
		mockPricing(pricing);

		render(<AIHubPlanSelection />);

		expect(screen.getAllByText('per Month')).toHaveLength(1);
	});

	it('shows the upgrade as unavailable without the AI Hub prices', () => {
		mockPricing({...pricing, targetMonthlyPrice: undefined});

		render(<AIHubPlanSelection />);

		expect(screen.getByText('Upgrade Unavailable')).toBeInTheDocument();
		expect(
			screen.queryByRole('button', {name: 'Purchase'})
		).not.toBeInTheDocument();
	});

	it('asks the user to try again when the pricing fails', () => {
		vi.mocked(useSubscriptionUpgradePricing).mockReturnValue({
			error: fetcherError(500),
			isLoading: false,
		} as ReturnType<typeof useSubscriptionUpgradePricing>);

		render(<AIHubPlanSelection />);

		expect(screen.getByText('Upgrade Unavailable')).toBeInTheDocument();
		expect(screen.getByText('Try again later.')).toBeInTheDocument();
	});

	it('shows the upgrade as unavailable when the backend finds no price', () => {
		vi.mocked(useSubscriptionUpgradePricing).mockReturnValue({
			error: fetcherError(404),
			isLoading: false,
		} as ReturnType<typeof useSubscriptionUpgradePricing>);

		render(<AIHubPlanSelection />);

		expect(
			screen.getByText(
				'This upgrade is not available for the selected project.'
			)
		).toBeInTheDocument();
		expect(screen.queryByText('Try again later.')).not.toBeInTheDocument();
	});

	it('shows the upgrade as unavailable for another upgrade', () => {
		mockPricing(pricing);

		const layoutContext = vi.mocked(useSubscriptionUpgradeLayoutContext)();

		vi.mocked(useSubscriptionUpgradeLayoutContext).mockReturnValue({
			...layoutContext,
			subscriptionUpgrade: {
				...layoutContext.subscriptionUpgrade,
				type: SubscriptionUpgradeType.CMP_ADD_ON,
			},
		});

		render(<AIHubPlanSelection />);

		expect(screen.getByText('Upgrade Unavailable')).toBeInTheDocument();
	});
});
