/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter, Route, Routes} from 'react-router';
import {SWRConfig} from 'swr';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useSubscriptionUpgrades} from '~/hooks/useSubscriptionUpgrades';
import useSubscriptionUpgradePricing from '~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing';
import {queryGraphQL} from '~/services/graphql/GraphQL';
import HeadlessAdminUser from '~/services/headless/HeadlessAdminUser';
import {Liferay} from '~/services/liferay/liferay';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import SubscriptionUpgradeLayout, {
	useSubscriptionUpgradeLayoutContext,
} from './SubscriptionUpgradeLayout';

import type {ProductPurchaseStepItem} from '~/pages/ProductPurchase/productPurchaseRoutes';
import type {DeliveryProduct} from '~/types/product';
import type {SubscriptionUpgradePricing} from '~/types/subscriptionUpgrade';

vi.mock('~/hooks/useSubscriptionUpgrades', () => ({
	useSubscriptionUpgrades: vi.fn(),
}));

vi.mock(
	'~/pages/ProductPurchase/SubscriptionUpgrade/hooks/useSubscriptionUpgradePricing',
	() => ({
		default: vi.fn(),
	})
);

vi.mock('~/services/graphql/GraphQL', () => ({
	queryGraphQL: vi.fn(),
	toGraphQLString: (value: string) => JSON.stringify(value),
}));

vi.mock('~/services/headless/HeadlessAdminUser', () => ({
	default: {getAccount: vi.fn()},
}));

const product = {
	name: 'Content Marketing Platform',
	productId: 42,
	skus: [
		{
			externalReferenceCode: 'AI-HUB-STUDIO',
			price: {priceFormatted: '€1,315.05'},
		},
		{externalReferenceCode: 'SKU-OTHER', price: {priceFormatted: '$1.00'}},
		{
			externalReferenceCode: 'SKU-CMP',
			price: {priceFormatted: '$10,000.00'},
		},
	],
} as unknown as DeliveryProduct;

const aiHubPricing: SubscriptionUpgradePricing = {
	contractEndDate: '2027-06-15T00:00:00Z',
	credit: -2975.34,
	currencyCode: 'USD',
	currentMonthlyPrice: 500,
	key: 'ai-hub-studio',
	remainingDays: 30,
	remainingMonths: 5,
	remainingTermPercentage: 50,
	targetCost: 8926.03,
	targetMonthlyPrice: 1500,
	total: 5950.69,
};

const aiHubSubscriptionUpgrade = {
	contractEndDate: '2027-06-15T00:00:00Z',
	currentSkuExternalReferenceCode: 'AI-HUB-ACTIVATE',
	key: 'ai-hub-studio',
	targetProduct: 'AI Hub',
	targetProductId: 42,
	targetSkuExternalReferenceCode: 'AI-HUB-STUDIO',
	type: SubscriptionUpgradeType.AI_HUB_TIER,
};

const cmpPricing: SubscriptionUpgradePricing = {
	contractEndDate: '2027-10-31T00:00:00Z',
	currencyCode: 'EUR',
	key: 'liferay-platform-cmp',
	remainingDays: 30,
	remainingMonths: 11,
	remainingTermPercentage: 90,
	targetAnnualPrice: 9200,
	total: 8280,
};

const Step = () => {
	const {
		actions: {previousStep},
		subscriptionUpgrade,
	} = useSubscriptionUpgradeLayoutContext();

	return (
		<button onClick={previousStep}>{subscriptionUpgrade.type} step</button>
	);
};

function mockSearch(search: string) {
	window.history.replaceState(null, '', search);
}

function mockSubscriptionUpgrades(data: unknown[]) {
	vi.mocked(useSubscriptionUpgrades).mockReturnValue({
		data,
		isLoading: false,
	} as unknown as ReturnType<typeof useSubscriptionUpgrades>);
}

function mockPricing(data?: SubscriptionUpgradePricing) {
	vi.mocked(useSubscriptionUpgradePricing).mockReturnValue({
		data,
		isLoading: false,
	} as ReturnType<typeof useSubscriptionUpgradePricing>);
}

function renderLayout(
	steps: ProductPurchaseStepItem[] = [{key: '/', title: 'Summary'}],
	initialEntry = '/',
	type: SubscriptionUpgradeType = SubscriptionUpgradeType.CMP_ADD_ON
) {
	return render(
		<SWRConfig value={{dedupingInterval: 0, provider: () => new Map()}}>
			<MemoryRouter initialEntries={[initialEntry]}>
				<Routes>
					<Route
						element={
							<SubscriptionUpgradeLayout
								product={product}
								steps={steps}
								type={type}
							/>
						}
					>
						<Route element={<Step />} index />

						<Route element={<Step />} path="summary" />
					</Route>
				</Routes>
			</MemoryRouter>
		</SWRConfig>
	);
}

describe('SubscriptionUpgradeLayout', () => {
	beforeEach(() => {
		mockSearch(
			'?accountExternalReferenceCode=ACCNT-1&currentProductExternalReferenceCode=PRDCT-DXP&productId=42&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=liferay-platform-cmp&upgradeType=cmp'
		);

		Liferay.CommerceContext.account = {
			accountId: 7,
			accountName: 'El Torero Spa',
		};
		Liferay.ThemeDisplay.getBCP47LanguageId = () => 'en-US';
		Liferay.ThemeDisplay.getUserEmailAddress = () => 'test@liferay.com';
		Liferay.Util.navigate = vi.fn();

		vi.mocked(HeadlessAdminUser.getAccount).mockResolvedValue({
			externalReferenceCode: 'ACCNT-1',
			id: 7,
			name: 'El Torero Spa',
		} as Awaited<ReturnType<typeof HeadlessAdminUser.getAccount>>);

		vi.mocked(queryGraphQL).mockResolvedValue({
			projects: {items: [{name: 'North America Enterprise'}]},
		});

		mockPricing(cmpPricing);

		mockSubscriptionUpgrades([
			{
				contractEndDate: '2027-10-31T00:00:00Z',
				currentSkuExternalReferenceCode: 'SKU-DXP',
				key: 'liferay-platform-cmp',
				targetProduct: 'CMP',
				targetProductId: 42,
				targetSkuExternalReferenceCode: 'SKU-CMP',
				type: SubscriptionUpgradeType.CMP_ADD_ON,
			},
		]);
	});

	afterEach(() => {
		vi.clearAllMocks();
	});

	it('renders the product, the account, the project, and the step for an eligible upgrade', async () => {
		renderLayout();

		expect(await screen.findByText('cmp step')).toBeInTheDocument();
		expect(
			screen.getByText('Content Marketing Platform')
		).toBeInTheDocument();
		expect(screen.getByText('€9,200.00')).toBeInTheDocument();
		expect(screen.getByText('El Torero Spa')).toBeInTheDocument();
		expect(
			await screen.findByText('North America Enterprise')
		).toBeInTheDocument();
	});

	it('shows the CMP price in the contract currency in the header of a CMP upgrade', async () => {
		renderLayout();

		expect(await screen.findByText('cmp step')).toBeInTheDocument();
		expect(screen.getByText('€9,200.00')).toBeInTheDocument();
		expect(screen.queryByText('$10,000.00')).not.toBeInTheDocument();
		expect(useSubscriptionUpgradePricing).toHaveBeenCalledWith(
			'PRJCT-1',
			'liferay-platform-cmp'
		);
	});

	it('shows the Studio price in the contract currency in the header of an AI Hub upgrade', async () => {
		mockSearch(
			'?accountExternalReferenceCode=ACCNT-1&productId=42&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=ai-hub-studio&upgradeType=ai-hub'
		);
		mockSubscriptionUpgrades([aiHubSubscriptionUpgrade]);
		mockPricing(aiHubPricing);

		renderLayout(
			[{key: '/', title: 'Summary'}],
			'/',
			SubscriptionUpgradeType.AI_HUB_TIER
		);

		expect(await screen.findByText('ai-hub step')).toBeInTheDocument();
		expect(screen.getByText('$1,500.00')).toBeInTheDocument();
		expect(screen.queryByText('€1,315.05')).not.toBeInTheDocument();
		expect(useSubscriptionUpgradePricing).toHaveBeenCalledWith(
			'PRJCT-1',
			'ai-hub-studio'
		);
	});

	it('shows no price in the header of an AI Hub upgrade until the pricing is read', async () => {
		mockSearch(
			'?accountExternalReferenceCode=ACCNT-1&productId=42&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=ai-hub-studio&upgradeType=ai-hub'
		);
		mockSubscriptionUpgrades([aiHubSubscriptionUpgrade]);
		mockPricing();

		renderLayout(
			[{key: '/', title: 'Summary'}],
			'/',
			SubscriptionUpgradeType.AI_HUB_TIER
		);

		expect(await screen.findByText('ai-hub step')).toBeInTheDocument();
		expect(screen.queryByText('Price')).not.toBeInTheDocument();
		expect(screen.queryByText('€1,315.05')).not.toBeInTheDocument();
	});

	it('requests the upgrades of the project in the URL', async () => {
		renderLayout();

		await screen.findByText('cmp step');

		expect(useSubscriptionUpgrades).toHaveBeenCalledWith('PRJCT-1');
	});

	it('asks for the project of the selected account', async () => {
		renderLayout();

		await screen.findByText('cmp step');

		expect(vi.mocked(queryGraphQL).mock.calls[0][0]).toContain(
			"externalReferenceCode eq 'PRJCT-1' and r_accountEntryToProject_accountEntryId eq '7'"
		);
	});

	it('renders no step when the project does not belong to the selected account', async () => {
		vi.mocked(queryGraphQL).mockResolvedValue({projects: {items: []}});

		renderLayout();

		expect(
			await screen.findByText('Upgrade Unavailable')
		).toBeInTheDocument();
		expect(screen.queryByText('cmp step')).not.toBeInTheDocument();
	});

	it('renders no step when the product in the URL is not the target of the upgrade', async () => {
		mockSubscriptionUpgrades([
			{
				targetProductId: 99,
				type: SubscriptionUpgradeType.CMP_ADD_ON,
			},
		]);

		renderLayout();

		expect(
			await screen.findByText('Upgrade Unavailable')
		).toBeInTheDocument();
		expect(screen.queryByText('cmp step')).not.toBeInTheDocument();
	});

	it('reports a load error when the upgrades of the project cannot be read', async () => {
		vi.mocked(useSubscriptionUpgrades).mockReturnValue({
			error: new Error(),
			isLoading: false,
		} as unknown as ReturnType<typeof useSubscriptionUpgrades>);

		renderLayout();

		expect(
			await screen.findByText(
				'The upgrades of this project could not be loaded.'
			)
		).toBeInTheDocument();
		expect(
			screen.queryByText('Upgrade Unavailable')
		).not.toBeInTheDocument();
	});

	it('reports a load error when the project cannot be read', async () => {
		vi.mocked(queryGraphQL).mockRejectedValue(new Error());

		renderLayout();

		expect(
			await screen.findByText(
				'The upgrades of this project could not be loaded.'
			)
		).toBeInTheDocument();
		expect(
			screen.queryByText('Upgrade Unavailable')
		).not.toBeInTheDocument();
	});

	it('renders no step when the upgrade is not eligible', async () => {
		mockSubscriptionUpgrades([{type: SubscriptionUpgradeType.AI_HUB_TIER}]);

		renderLayout();

		expect(
			await screen.findByText('Upgrade Unavailable')
		).toBeInTheDocument();
		expect(screen.queryByText('cmp step')).not.toBeInTheDocument();
	});

	it('renders no step and reads no project when the account in the URL is not the selected account', async () => {
		mockSearch(
			'?accountExternalReferenceCode=ACCNT-2&productId=42&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=liferay-platform-cmp&upgradeType=cmp'
		);

		renderLayout();

		expect(
			await screen.findByText('Upgrade Unavailable')
		).toBeInTheDocument();
		expect(queryGraphQL).not.toHaveBeenCalled();
		expect(useSubscriptionUpgrades).not.toHaveBeenCalledWith('PRJCT-1');
	});

	it('renders no step when the product does not have the target SKU of the upgrade', async () => {
		mockSubscriptionUpgrades([
			{
				currentSkuExternalReferenceCode: 'SKU-DXP',
				key: 'liferay-platform-cmp',
				targetProductId: 42,
				targetSkuExternalReferenceCode: 'SKU-MISSING',
				type: SubscriptionUpgradeType.CMP_ADD_ON,
			},
		]);

		renderLayout();

		expect(
			await screen.findByText('Upgrade Unavailable')
		).toBeInTheDocument();
		expect(screen.queryByText('cmp step')).not.toBeInTheDocument();
	});

	it('selects the upgrade by the key in the URL', async () => {
		mockSubscriptionUpgrades([
			{
				key: 'liferay-platform-cmp-other',
				targetProductId: 42,
				targetSkuExternalReferenceCode: 'SKU-OTHER',
				type: SubscriptionUpgradeType.CMP_ADD_ON,
			},
			{
				key: 'liferay-platform-cmp',
				targetProductId: 42,
				targetSkuExternalReferenceCode: 'SKU-CMP',
				type: SubscriptionUpgradeType.CMP_ADD_ON,
			},
		]);

		renderLayout();

		expect(await screen.findByText('cmp step')).toBeInTheDocument();
		expect(useSubscriptionUpgradePricing).toHaveBeenCalledWith(
			'PRJCT-1',
			'liferay-platform-cmp'
		);
		expect(useSubscriptionUpgradePricing).not.toHaveBeenCalledWith(
			'PRJCT-1',
			'liferay-platform-cmp-other'
		);
	});

	it('renders no step when no upgrade has the key in the URL', async () => {
		mockSearch(
			'?accountExternalReferenceCode=ACCNT-1&productId=42&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=unknown&upgradeType=cmp'
		);

		renderLayout();

		expect(
			await screen.findByText('Upgrade Unavailable')
		).toBeInTheDocument();
	});

	it('selects the upgrade by type when the URL has no key', async () => {
		mockSearch(
			'?productId=42&projectExternalReferenceCode=PRJCT-1&upgradeType=cmp'
		);

		renderLayout();

		expect(await screen.findByText('cmp step')).toBeInTheDocument();
	});

	it('returns to the product in the URL when going back from the first step', async () => {
		renderLayout();

		await userEvent.click(await screen.findByText('cmp step'));

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			expect.stringContaining(
				'/my-account/#/ACCNT-1/project/PRJCT-1/products/PRDCT-DXP'
			)
		);
	});

	it('returns to the project products when the URL has no current product', async () => {
		mockSearch(
			'?accountExternalReferenceCode=ACCNT-1&productId=42&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=liferay-platform-cmp&upgradeType=cmp'
		);

		renderLayout();

		await userEvent.click(await screen.findByText('cmp step'));

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			expect.stringMatching(
				/\/my-account\/#\/ACCNT-1\/project\/PRJCT-1\/products$/
			)
		);
	});

	it('returns to the home page when the URL asks for it', async () => {
		mockSearch(
			'?accountExternalReferenceCode=ACCNT-1&productId=42&projectExternalReferenceCode=PRJCT-1&returnTo=home&subscriptionUpgradeKey=liferay-platform-cmp&upgradeType=cmp'
		);

		renderLayout();

		await userEvent.click(await screen.findByText('cmp step'));

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			expect.stringMatching(/^(\/web\/[^/]+)?\/$/)
		);
	});

	it('returns to the plan step when going back from the summary step', async () => {
		const {container} = renderLayout(
			[
				{key: '/', standalone: true, title: 'Plan'},
				{key: '/summary', title: 'Summary'},
			],
			'/summary'
		);

		await screen.findByText('cmp step');

		await userEvent.click(screen.getByText('Go Back'));

		await waitFor(() =>
			expect(
				container.querySelector('.subscription-upgrade-standalone')
			).toBeInTheDocument()
		);
		expect(Liferay.Util.navigate).not.toHaveBeenCalled();
	});

	it('returns to the product when going back from the first step', async () => {
		renderLayout([
			{key: '/', standalone: true, title: 'Plan'},
			{key: '/summary', title: 'Summary'},
		]);

		await screen.findByText('cmp step');

		await userEvent.click(screen.getByText('Go Back'));

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			expect.stringContaining(
				'/my-account/#/ACCNT-1/project/PRJCT-1/products/PRDCT-DXP'
			)
		);
	});

	it('scopes the layout with the class of the upgrade type', async () => {
		const {container} = renderLayout();

		await screen.findByText('cmp step');

		expect(
			container.querySelector('.subscription-upgrade-cmp')
		).toBeInTheDocument();
	});

	it('renders a standalone step without the product header and the steps', async () => {
		const {container} = renderLayout([
			{key: '/', standalone: true, title: 'Plan'},
			{key: '/summary', title: 'Summary'},
		]);

		expect(await screen.findByText('cmp step')).toBeInTheDocument();
		expect(screen.getByText('Go Back')).toBeInTheDocument();
		expect(
			container.querySelector('.subscription-upgrade-standalone')
		).toBeInTheDocument();
		expect(
			screen.queryByText('Content Marketing Platform')
		).not.toBeInTheDocument();
		expect(screen.queryByText('Summary')).not.toBeInTheDocument();
	});

	it('hides a standalone step from the steps of the other steps', async () => {
		renderLayout(
			[
				{key: '/', standalone: true, title: 'Plan'},
				{key: '/summary', title: 'Summary'},
			],
			'/summary'
		);

		expect(await screen.findByText('cmp step')).toBeInTheDocument();
		expect(
			screen.getByText('Content Marketing Platform')
		).toBeInTheDocument();
		expect(screen.getByText('Summary')).toBeInTheDocument();
		expect(screen.queryByText('Plan')).not.toBeInTheDocument();
	});
});
