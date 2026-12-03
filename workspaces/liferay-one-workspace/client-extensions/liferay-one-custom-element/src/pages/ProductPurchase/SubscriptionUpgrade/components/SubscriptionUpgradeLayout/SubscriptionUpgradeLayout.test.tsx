/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter, Route, Routes} from 'react-router';
import {SWRConfig} from 'swr';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useProjectProducts} from '~/hooks/useProjectCommerce';
import {useSubscriptionUpgrades} from '~/hooks/useSubscriptionUpgrades';
import {queryGraphQL} from '~/services/graphql/GraphQL';
import HeadlessAdminUser from '~/services/headless/HeadlessAdminUser';
import {Liferay} from '~/services/liferay/liferay';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import SubscriptionUpgradeLayout, {
	useSubscriptionUpgradeLayoutContext,
} from './SubscriptionUpgradeLayout';

import type {DeliveryProduct} from '~/types/product';

vi.mock('~/hooks/useProjectCommerce', () => ({
	useProjectProducts: vi.fn(),
}));

vi.mock('~/hooks/useSubscriptionUpgrades', () => ({
	useSubscriptionUpgrades: vi.fn(),
}));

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
		{externalReferenceCode: 'SKU-OTHER', price: {priceFormatted: '$1.00'}},
		{
			externalReferenceCode: 'SKU-CMP',
			price: {priceFormatted: '$10,000.00'},
		},
	],
} as unknown as DeliveryProduct;

const Step = () => {
	const {
		actions: {previousStep},
		subscriptionUpgrade,
	} = useSubscriptionUpgradeLayoutContext();

	return (
		<button onClick={previousStep}>{subscriptionUpgrade.type} step</button>
	);
};

function mockProjectProducts(items: unknown[]) {
	vi.mocked(useProjectProducts).mockReturnValue({
		data: {items},
	} as unknown as ReturnType<typeof useProjectProducts>);
}

function mockSubscriptionUpgrades(data: unknown[]) {
	vi.mocked(useSubscriptionUpgrades).mockReturnValue({
		data,
		isLoading: false,
	} as unknown as ReturnType<typeof useSubscriptionUpgrades>);
}

function renderLayout() {
	return render(
		<SWRConfig value={{dedupingInterval: 0, provider: () => new Map()}}>
			<MemoryRouter>
				<Routes>
					<Route
						element={
							<SubscriptionUpgradeLayout
								product={product}
								steps={[{key: '/', title: 'Summary'}]}
								type={SubscriptionUpgradeType.CMP_ADD_ON}
							/>
						}
					>
						<Route element={<Step />} index />
					</Route>
				</Routes>
			</MemoryRouter>
		</SWRConfig>
	);
}

describe('SubscriptionUpgradeLayout', () => {
	beforeEach(() => {
		window.history.replaceState(
			null,
			'',
			'?productId=42&projectExternalReferenceCode=PRJCT-1&upgradeType=cmp'
		);

		Liferay.CommerceContext.account = {
			accountId: 7,
			accountName: 'El Torero Spa',
		};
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

		mockProjectProducts([
			{
				externalReferenceCode: 'PRDCT-AI-HUB',
				skus: [{externalReferenceCode: 'SKU-AI-HUB'}],
			},
			{
				externalReferenceCode: 'PRDCT-DXP',
				skus: [{externalReferenceCode: 'SKU-DXP'}],
			},
		]);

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
		expect(screen.getByText('$10,000.00')).toBeInTheDocument();
		expect(screen.getByText('El Torero Spa')).toBeInTheDocument();
		expect(
			await screen.findByText('North America Enterprise')
		).toBeInTheDocument();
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

	it('returns to the product that owns the current SKU when going back from the first step', async () => {
		renderLayout();

		await userEvent.click(await screen.findByText('cmp step'));

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			expect.stringContaining(
				'/my-account/#/ACCNT-1/project/PRJCT-1/products/PRDCT-DXP'
			)
		);
	});

	it('returns to the project products when the current product is unknown', async () => {
		mockProjectProducts([]);

		renderLayout();

		await userEvent.click(await screen.findByText('cmp step'));

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			expect.stringMatching(
				/\/my-account\/#\/ACCNT-1\/project\/PRJCT-1\/products$/
			)
		);
	});
});
