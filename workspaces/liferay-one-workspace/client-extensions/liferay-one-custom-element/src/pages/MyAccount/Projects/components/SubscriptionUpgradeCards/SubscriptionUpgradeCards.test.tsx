/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useAccount} from '~/context/AccountContext';
import {useProject} from '~/context/ProjectContext';
import {useSubscriptionUpgrades} from '~/hooks/useSubscriptionUpgrades';
import {Liferay} from '~/services/liferay/liferay';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import SubscriptionUpgradeCards from './SubscriptionUpgradeCards';

vi.mock('~/context/AccountContext', () => ({
	useAccount: vi.fn(),
}));

vi.mock('~/context/ProjectContext', () => ({
	useProject: vi.fn(),
}));

vi.mock('~/hooks/useSubscriptionUpgrades', () => ({
	useSubscriptionUpgrades: vi.fn(),
}));

function mockSubscriptionUpgrades(data?: unknown[]) {
	vi.mocked(useSubscriptionUpgrades).mockReturnValue({
		data,
	} as unknown as ReturnType<typeof useSubscriptionUpgrades>);
}

describe('SubscriptionUpgradeCards', () => {
	beforeEach(() => {
		Liferay.Util.navigate = vi.fn();

		vi.mocked(useAccount).mockReturnValue({
			account: {externalReferenceCode: 'ACCNT-1'},
			loading: false,
		} as unknown as ReturnType<typeof useAccount>);

		vi.mocked(useProject).mockReturnValue({
			projectId: 'PRJCT-1',
		} as unknown as ReturnType<typeof useProject>);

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

	it('renders the CMP card on the product that owns the current SKU', () => {
		render(
			<SubscriptionUpgradeCards
				productExternalReferenceCode="PRDCT-DXP"
				skuExternalReferenceCodes={['SKU-DXP', 'SKU-DXP-DEV']}
			/>
		);

		expect(
			screen.getByText('Content Marketing Platform')
		).toBeInTheDocument();
		expect(useSubscriptionUpgrades).toHaveBeenCalledWith('PRJCT-1');
	});

	it('opens the upgrade flow of the account, the product, and the upgrade key when the CTA is clicked', async () => {
		render(
			<SubscriptionUpgradeCards
				productExternalReferenceCode="PRDCT-DXP"
				skuExternalReferenceCodes={['SKU-DXP', 'SKU-DXP-DEV']}
			/>
		);

		await userEvent.click(
			screen.getByRole('button', {name: 'Upgrade Now'})
		);

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			expect.stringContaining(
				'/product-purchase?accountExternalReferenceCode=ACCNT-1&currentProductExternalReferenceCode=PRDCT-DXP&productId=42&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=liferay-platform-cmp&upgradeType=cmp#/'
			)
		);
	});

	it('renders no card on another product', () => {
		render(
			<SubscriptionUpgradeCards
				productExternalReferenceCode="PRDCT-DXP"
				skuExternalReferenceCodes={['SKU-AI-HUB']}
			/>
		);

		expect(
			screen.queryByText('Content Marketing Platform')
		).not.toBeInTheDocument();
	});

	it('renders no card when the backend returns no eligible upgrade', () => {
		mockSubscriptionUpgrades([]);

		render(
			<SubscriptionUpgradeCards
				productExternalReferenceCode="PRDCT-DXP"
				skuExternalReferenceCodes={['SKU-DXP', 'SKU-DXP-DEV']}
			/>
		);

		expect(
			screen.queryByText('Content Marketing Platform')
		).not.toBeInTheDocument();
	});

	it('renders no card while the eligibility is unknown', () => {
		mockSubscriptionUpgrades(undefined);

		render(
			<SubscriptionUpgradeCards
				productExternalReferenceCode="PRDCT-DXP"
				skuExternalReferenceCodes={['SKU-DXP', 'SKU-DXP-DEV']}
			/>
		);

		expect(
			screen.queryByText('Content Marketing Platform')
		).not.toBeInTheDocument();
	});
});
