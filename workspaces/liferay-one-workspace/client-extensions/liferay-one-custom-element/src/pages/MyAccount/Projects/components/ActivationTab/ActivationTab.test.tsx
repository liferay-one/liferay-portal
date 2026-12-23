/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import ActivationTab from './ActivationTab';

import type {DeliveryProduct} from '~/types/product';

vi.mock('../ActivationStatusCard/ActivationStatusCard', () => ({
	default: () => <div>ActivationStatusCard</div>,
}));

vi.mock('../EnterpriseSearchActivation/EnterpriseSearchActivation', () => ({
	default: () => <div>EnterpriseSearchActivation</div>,
}));

const PRODUCT = {name: 'Liferay PaaS'} as DeliveryProduct;

describe('[ROUTE-MY-ACCOUNT-PRODUCTERC] ActivationTab', () => {
	it('renders the Enterprise Search activation keys under the status of a PaaS product', () => {
		render(
			<ActivationTab
				environmentProfile="paas"
				product={PRODUCT}
				profile="status"
			/>
		);

		expect(screen.getByText('ActivationStatusCard')).toBeInTheDocument();
		expect(
			screen.getByText('EnterpriseSearchActivation')
		).toBeInTheDocument();
	});

	it('does not render the Enterprise Search activation keys for a SaaS product', () => {
		render(
			<ActivationTab
				environmentProfile="saas"
				product={PRODUCT}
				profile="status"
			/>
		);

		expect(screen.getByText('ActivationStatusCard')).toBeInTheDocument();
		expect(
			screen.queryByText('EnterpriseSearchActivation')
		).not.toBeInTheDocument();
	});
});
