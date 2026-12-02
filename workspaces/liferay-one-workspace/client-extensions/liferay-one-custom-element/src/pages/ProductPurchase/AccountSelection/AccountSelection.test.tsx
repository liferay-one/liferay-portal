/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {useLocation, useNavigate} from 'react-router';
import {SWRConfig} from 'swr';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useProductPurchaseLayoutContext} from '~/pages/ProductPurchase/components/ProductPurchaseLayout/ProductPurchaseLayout';
import HeadlessCommerceDeliveryOrder from '~/services/headless/HeadlessCommerceDeliveryOrder';
import {Liferay} from '~/services/liferay/liferay';

import AccountSelection from './AccountSelection';

const {navigate, nextStep, openModal} = vi.hoisted(() => ({
	navigate: vi.fn(),
	nextStep: vi.fn(),
	openModal: vi.fn(),
}));

vi.mock('react-router', async (importOriginal) => ({
	...(await importOriginal<typeof import('react-router')>()),
	useLocation: vi.fn(),
	useNavigate: vi.fn(),
}));

vi.mock('~/components/AccountAvatar/AccountAvatar', () => ({
	default: () => null,
}));

vi.mock('~/components/Loading/Loading', () => ({
	default: {
		Page: () => <div data-testid="loading-page" />,
	},
}));

vi.mock(
	'~/pages/ProductPurchase/components/ProductPurchaseLayout/ProductPurchaseLayout',
	() => ({
		useProductPurchaseLayoutContext: vi.fn(),
	})
);

vi.mock('../components/CreateNewAccount/CreateNewAccount', () => ({
	default: () => null,
}));

vi.mock('../hooks/useSEOStudioRequirementsModal', () => ({
	useSEOStudioRequirementsModal: () => ({openModal}),
}));

const accounts = [
	{id: 7, name: 'Acme', type: 'business'},
	{id: 8, name: 'Globex', type: 'business'},
];

const seoStudioProduct = {
	productSpecifications: [
		{specificationKey: 'solution-type', value: 'seo-studio'},
	],
};

const steps = [
	{key: 'account-selection'},
	{key: 'project-selection'},
	{key: 'seo-studio-form'},
];

function mockLayoutContext({
	isSingleAccount = false,
	memberAccounts,
	orderableAccounts,
	product = seoStudioProduct,
	selectedAccount = accounts[0],
}: {
	isSingleAccount?: boolean;
	memberAccounts?: unknown[];
	orderableAccounts?: unknown[];
	product?: unknown;
	selectedAccount?: unknown;
} = {}) {
	const layoutAccounts =
		orderableAccounts ?? (isSingleAccount ? [accounts[0]] : accounts);

	vi.mocked(useProductPurchaseLayoutContext).mockReturnValue({
		accounts: layoutAccounts,
		actions: {nextStep},
		isLoadingAccounts: false,
		isSingleAccount,
		memberAccounts: memberAccounts ?? layoutAccounts,
		product,
		selectedAccount,
		setSelectedAccount: vi.fn(),
		steps,
	} as unknown as ReturnType<typeof useProductPurchaseLayoutContext>);
}

function mockPlacedOrders(items: unknown[]) {
	return vi
		.spyOn(HeadlessCommerceDeliveryOrder, 'getPlacedOrders')
		.mockResolvedValue({items} as unknown as Awaited<
			ReturnType<typeof HeadlessCommerceDeliveryOrder.getPlacedOrders>
		>);
}

function renderAccountSelection() {
	return render(
		<SWRConfig value={{dedupingInterval: 0, provider: () => new Map()}}>
			<AccountSelection />
		</SWRConfig>
	);
}

async function clickContinue() {
	const continueButton = await screen.findByRole('button', {
		name: 'Continue',
	});

	await waitFor(() => expect(continueButton).toBeEnabled());

	fireEvent.click(continueButton);
}

describe('[FLOW-SEO-STUDIO-SIGNUP] AccountSelection AI Hub eligibility gate', () => {
	const commerceContext = {...Liferay.CommerceContext};

	beforeEach(() => {
		vi.clearAllMocks();

		Liferay.CommerceContext.commerceChannelId = '42';

		vi.mocked(useLocation).mockReturnValue({
			state: null,
		} as ReturnType<typeof useLocation>);
		vi.mocked(useNavigate).mockReturnValue(navigate);
	});

	afterEach(() => {
		Liferay.CommerceContext = {...commerceContext};

		vi.restoreAllMocks();
	});

	it('opens the requirements modal instead of advancing when the account has no AI Hub order', async () => {
		const getPlacedOrders = mockPlacedOrders([]);

		mockLayoutContext();

		renderAccountSelection();

		await clickContinue();

		expect(openModal).toHaveBeenCalledTimes(1);
		expect(nextStep).not.toHaveBeenCalled();

		const [channelId, accountId, params] = getPlacedOrders.mock.calls[0];

		expect(channelId).toBe('42');
		expect(accountId).toBe(7);
		expect(params?.get('filter')).toBe(
			"orderTypeExternalReferenceCode eq 'AI_HUB'"
		);
		expect(params?.get('pageSize')).toBe('1');
	});

	it('advances to the next step when the account holds an AI Hub order', async () => {
		mockPlacedOrders([{orderTypeExternalReferenceCode: 'AI_HUB'}]);

		mockLayoutContext();

		renderAccountSelection();

		await clickContinue();

		expect(nextStep).toHaveBeenCalledTimes(1);
		expect(openModal).not.toHaveBeenCalled();
	});

	it('keeps a single ineligible account on the account step without navigating', async () => {
		mockPlacedOrders([]);

		mockLayoutContext({isSingleAccount: true});

		renderAccountSelection();

		await clickContinue();

		expect(navigate).not.toHaveBeenCalled();
		expect(openModal).toHaveBeenCalledTimes(1);
		expect(nextStep).not.toHaveBeenCalled();
	});

	it('skips the account step for a single eligible account', async () => {
		mockPlacedOrders([{orderTypeExternalReferenceCode: 'AI_HUB'}]);

		mockLayoutContext({isSingleAccount: true});

		renderAccountSelection();

		await waitFor(() =>
			expect(navigate).toHaveBeenCalledWith('project-selection', {
				replace: true,
			})
		);

		expect(screen.getByTestId('loading-page')).toBeInTheDocument();
		expect(openModal).not.toHaveBeenCalled();
	});

	it('shows the account step for a single eligible account when the buyer steps back', async () => {
		mockPlacedOrders([{orderTypeExternalReferenceCode: 'AI_HUB'}]);

		mockLayoutContext({isSingleAccount: true});

		vi.mocked(useLocation).mockReturnValue({
			state: {stepBack: true},
		} as ReturnType<typeof useLocation>);

		renderAccountSelection();

		await clickContinue();

		expect(navigate).not.toHaveBeenCalled();
		expect(nextStep).toHaveBeenCalledTimes(1);
		expect(screen.queryByTestId('loading-page')).not.toBeInTheDocument();
	});

	it('does not look up AI Hub orders for a product other than SEO Studio', async () => {
		const getPlacedOrders = mockPlacedOrders([]);

		mockLayoutContext({product: {productSpecifications: []}});

		renderAccountSelection();

		await clickContinue();

		expect(nextStep).toHaveBeenCalledTimes(1);
		expect(getPlacedOrders).not.toHaveBeenCalled();
		expect(openModal).not.toHaveBeenCalled();
	});
});

describe('[FLOW-PRODUCT-PURCHASE-ENTRY] AccountSelection accounts that cannot purchase', () => {
	const purchaseMessage =
		'You cannot purchase for your accounts. Ask an account administrator for a role that can purchase, or create a new account.';

	beforeEach(() => {
		vi.clearAllMocks();

		vi.mocked(useLocation).mockReturnValue({
			state: null,
		} as ReturnType<typeof useLocation>);
		vi.mocked(useNavigate).mockReturnValue(navigate);
	});

	afterEach(() => {
		vi.restoreAllMocks();
	});

	it('asks for a role that can purchase when the user cannot purchase for any account', () => {
		mockLayoutContext({
			memberAccounts: accounts,
			orderableAccounts: [],
			product: {},
			selectedAccount: {},
		});

		renderAccountSelection();

		expect(screen.getByText(purchaseMessage)).toBeInTheDocument();
	});

	it('does not ask for a role when the user can purchase for an account', () => {
		mockLayoutContext({product: {}});

		renderAccountSelection();

		expect(screen.queryByText(purchaseMessage)).not.toBeInTheDocument();
	});
});
