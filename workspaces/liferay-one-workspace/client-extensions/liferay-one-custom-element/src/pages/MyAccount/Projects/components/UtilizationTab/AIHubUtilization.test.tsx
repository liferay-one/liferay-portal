/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {useDeliveryProduct} from '~/hooks/useDeliveryProduct';
import {Liferay} from '~/services/liferay/liferay';

import AIHubUtilization from './AIHubUtilization';

type Column = {
	id: string;
	render?: (value: unknown, item: unknown) => ReactNode;
};

type ListViewProps = {
	fetcher?: (params: URLSearchParams) => Promise<unknown>;
	resource: string;
	tableProps: {columns: Column[]};
};

const mocks = vi.hoisted(() => ({
	getPlacedOrders: vi.fn(),
	listView: vi.fn(),
	placedOrders: [] as Record<string, unknown>[],
	useOrganizationAccess: vi.fn(),
}));

vi.mock('~/components/DetailedCard/DetailedCard', () => ({
	DetailedCard: ({children}: {children: ReactNode}) => <div>{children}</div>,
}));

vi.mock('~/components/ListView/ListView', () => ({
	default: (props: ListViewProps) => {
		mocks.listView(props);

		return (
			<div>
				{mocks.placedOrders.map((placedOrder, index) => (
					<div key={index}>
						{props.tableProps.columns
							.filter(({id}) => id === 'placedOrderItems')
							.map(({id, render}) => (
								<span data-testid="tokens" key={id}>
									{render?.(placedOrder[id], placedOrder)}
								</span>
							))}
					</div>
				))}
			</div>
		);
	},
}));

vi.mock('~/components/OrderStatus/OrderStatus', () => ({
	default: () => null,
}));

vi.mock('~/hooks/useAITokenBlockSizes', () => ({
	useAITokenBlockSizes: () => ({
		isLoading: false,
		tokenBlockSizes: new Map([['01tVO00000TVrlkYAD', 5000]]),
	}),
}));

vi.mock('~/hooks/useDeliveryProduct', () => ({
	useDeliveryProduct: vi.fn(),
}));

vi.mock('~/hooks/useOrganizationAccess', () => ({
	useOrganizationAccess: mocks.useOrganizationAccess,
}));

vi.mock('~/services/spring-boot/Accounts', () => ({
	default: {getPlacedOrders: mocks.getPlacedOrders},
}));

function getListViewProps() {
	return mocks.listView.mock.lastCall?.[0] as ListViewProps;
}

function setUpOrganizationAccess({
	accountExternalReferenceCode = undefined as string | undefined,
	loading = false,
} = {}) {
	mocks.useOrganizationAccess.mockReturnValue({
		accountExternalReferenceCode,
		loading,
		organizationAccess: Boolean(accountExternalReferenceCode),
	});
}

beforeEach(() => {
	Liferay.CommerceContext.account = {accountId: 7, accountName: 'Acme'};
	Liferay.CommerceContext.commerceChannelId = '3';

	vi.mocked(useDeliveryProduct).mockReturnValue({
		data: {
			skus: [
				{
					externalReferenceCode: '01tVO00000TVrlkYAD',
					id: 30,
					sku: '5,000 LR TOKENS',
				},
			],
		},
		isLoading: false,
	} as unknown as ReturnType<typeof useDeliveryProduct>);

	mocks.getPlacedOrders.mockReset();
	mocks.listView.mockReset();
	mocks.placedOrders.length = 0;
	mocks.useOrganizationAccess.mockReset();

	setUpOrganizationAccess();
});

describe('[ROUTE-MY-ACCOUNT-PRODUCTERC] AIHubUtilization', () => {
	it('finds the block size of a token order item by its SKU, whose code differs from its external reference code', () => {
		mocks.placedOrders.push({
			placedOrderItems: [
				{quantity: 2, sku: '5,000 LR TOKENS', skuId: 30},
			],
		});

		render(<AIHubUtilization productId={20} />);

		expect(useDeliveryProduct).toHaveBeenCalledWith('20');
		expect(screen.getByTestId('tokens').textContent).toBe(
			Intl.NumberFormat().format(10000)
		);
	});

	it('shows a dash for a token order item whose SKU has no block size', () => {
		mocks.placedOrders.push({
			placedOrderItems: [{quantity: 1, sku: 'OTHER', skuId: 99}],
		});

		render(<AIHubUtilization productId={20} />);

		expect(screen.getByTestId('tokens').textContent).toBe('-');
	});
});

describe('[COMPONENT-MYACCOUNT-PROJECTS-UTILIZATIONTAB-AIHUBUTILIZATION] AIHubUtilization', () => {
	it('reads the token purchases from the portal for an account member', () => {
		render(<AIHubUtilization productId={20} />);

		const {fetcher, resource} = getListViewProps();

		expect(fetcher).toBeUndefined();
		expect(resource).toContain('/channels/3/accounts/7/placed-orders');
		expect(resource).toContain('AI_HUB_TOKEN');
	});

	it('reads the token purchases from Spring Boot for a member of a linked organization', async () => {
		setUpOrganizationAccess({accountExternalReferenceCode: 'ACCNT-018'});

		render(<AIHubUtilization productId={20} />);

		await getListViewProps().fetcher!(
			new URLSearchParams({page: '2', pageSize: '10'})
		);

		const [accountExternalReferenceCode, params] =
			mocks.getPlacedOrders.mock.calls[0];

		expect(accountExternalReferenceCode).toBe('ACCNT-018');
		expect(Object.fromEntries(params)).toEqual({
			channelId: '3',
			orderTypeExternalReferenceCode: 'AI_HUB_TOKEN',
			page: '2',
			pageSize: '10',
		});
	});

	it('renders nothing while the organization access loads', () => {
		setUpOrganizationAccess({loading: true});

		render(<AIHubUtilization productId={20} />);

		expect(mocks.listView).not.toHaveBeenCalled();
	});
});
