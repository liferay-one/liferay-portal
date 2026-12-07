/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {useSubscriptionUpgrades} from '~/hooks/useSubscriptionUpgrades';
import {Liferay} from '~/services/liferay/liferay';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import AIHubUpgradeCard from './AIHubUpgradeCard';

import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

vi.mock('~/context/AccountContext', () => ({
	useAccount: () => ({account: {externalReferenceCode: 'ACCOUNT 1'}}),
}));

vi.mock('~/hooks/useSubscriptionUpgrades', () => ({
	useSubscriptionUpgrades: vi.fn(),
}));

vi.mock('~/utils/siteUtils', () => ({
	getSiteURL: () => '/web/one',
}));

const aiHubTierUpgrade: SubscriptionUpgrade = {
	contractEndDate: '2027-06-10',
	currentSkuExternalReferenceCode: 'AI-HUB-ACTIVATE',
	key: 'ai-hub-studio',
	targetProduct: 'AI Hub Studio',
	targetProductId: 4321,
	targetSkuExternalReferenceCode: 'AI-HUB-STUDIO',
	type: SubscriptionUpgradeType.AI_HUB_TIER,
};

function mockSubscriptionUpgrades(data?: SubscriptionUpgrade[]) {
	vi.mocked(useSubscriptionUpgrades).mockReturnValue({
		data,
		isLoading: false,
	} as ReturnType<typeof useSubscriptionUpgrades>);
}

function expectOnlyDetails() {
	expect(screen.getByText('Details')).toBeInTheDocument();
	expect(screen.queryByText('Move to Studio')).not.toBeInTheDocument();
}

function renderCard(
	projectExternalReferenceCode: string,
	skuExternalReferenceCodes = ['AI-HUB-ACTIVATE']
) {
	return render(
		<AIHubUpgradeCard
			productExternalReferenceCode="AI HUB"
			projectExternalReferenceCode={projectExternalReferenceCode}
			skuExternalReferenceCodes={skuExternalReferenceCodes}
		>
			<div>Details</div>
		</AIHubUpgradeCard>
	);
}

describe('AIHubUpgradeCard', () => {
	beforeEach(() => {
		Liferay.Util.navigate = vi.fn();
	});

	it('asks for the upgrades of the project', () => {
		mockSubscriptionUpgrades([]);

		renderCard('PROJECT-1');

		expect(useSubscriptionUpgrades).toHaveBeenCalledWith('PROJECT-1');
	});

	it('renders only the details when the AI Hub tier upgrade is not available', () => {
		mockSubscriptionUpgrades([
			{...aiHubTierUpgrade, type: SubscriptionUpgradeType.CMP_ADD_ON},
		]);

		renderCard('PROJECT-1');

		expectOnlyDetails();
	});

	it('renders only the details when the AI Hub tier upgrade is not to Studio', () => {
		mockSubscriptionUpgrades([
			{...aiHubTierUpgrade, key: 'ai-hub-enterprise'},
		]);

		renderCard('PROJECT-1');

		expectOnlyDetails();
	});

	it('renders only the details while the upgrades are unknown', () => {
		mockSubscriptionUpgrades(undefined);

		renderCard('PROJECT-1');

		expectOnlyDetails();
	});

	it('renders only the details when the upgrade is from a SKU of another product', () => {
		mockSubscriptionUpgrades([aiHubTierUpgrade]);

		renderCard('PROJECT-1', ['DXP-SUBSCRIPTION']);

		expectOnlyDetails();
	});

	it('opens the upgrade flow of the target product for the project', async () => {
		mockSubscriptionUpgrades([aiHubTierUpgrade]);

		renderCard('PROJECT 1');

		expect(screen.getByText('Move to Studio')).toBeInTheDocument();

		await userEvent.click(
			screen.getByRole('button', {name: /Upgrade Now/})
		);

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			'/web/one/product-purchase?accountExternalReferenceCode=ACCOUNT+1&currentProductExternalReferenceCode=AI+HUB&productId=4321&projectExternalReferenceCode=PROJECT+1&subscriptionUpgradeKey=ai-hub-studio&upgradeType=ai-hub#/'
		);
	});
});
