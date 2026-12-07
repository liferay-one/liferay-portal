/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';
import {Liferay} from '~/services/liferay/liferay';

import AIHubCostBreakdown from './AIHubCostBreakdown';

import type {AIHubSubscriptionUpgradePricing} from '~/types/subscriptionUpgrade';

const pricing: AIHubSubscriptionUpgradePricing = {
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

function renderBreakdown(
	remainingTerm: Partial<AIHubSubscriptionUpgradePricing> = {}
) {
	render(<AIHubCostBreakdown pricing={{...pricing, ...remainingTerm}} />);
}

function getValue(label: string) {
	return screen.getByText(label).nextElementSibling;
}

describe('AIHubCostBreakdown', () => {
	beforeEach(() => {
		Liferay.ThemeDisplay.getBCP47LanguageId = () => 'en-US';
	});

	it('renders each line formatted in the pricing currency', () => {
		renderBreakdown();

		expect(getValue('Current Subscription')).toHaveTextContent(
			'$500.00 per Month'
		);
		expect(getValue('Credit (9 Months Remaining)')).toHaveTextContent(
			'-$4,500.00'
		);
		expect(getValue('New Subscription (Studio)')).toHaveTextContent(
			'$1,500.00 per Month'
		);
		expect(getValue('New Subscription Cost (9 Months)')).toHaveTextContent(
			'$13,500.00'
		);
	});

	it('shows the credit as a credit', () => {
		renderBreakdown();

		expect(getValue('Credit (9 Months Remaining)')).toHaveClass(
			'text-success'
		);
	});

	it('shows a remaining term of days only', () => {
		renderBreakdown({remainingDays: 20, remainingMonths: 0});

		expect(
			screen.getByText('Credit (20 Days Remaining)')
		).toBeInTheDocument();
		expect(
			screen.getByText('New Subscription Cost (20 Days)')
		).toBeInTheDocument();
	});

	it('shows a remaining term of one month as singular', () => {
		renderBreakdown({remainingDays: 0, remainingMonths: 1});

		expect(
			screen.getByText('Credit (1 Month Remaining)')
		).toBeInTheDocument();
		expect(
			screen.getByText('New Subscription Cost (1 Month)')
		).toBeInTheDocument();
	});

	it('shows a remaining term of months and days', () => {
		renderBreakdown({remainingDays: 12, remainingMonths: 9});

		expect(
			screen.getByText('Credit (9 Months and 12 Days Remaining)')
		).toBeInTheDocument();
		expect(
			screen.getByText('New Subscription Cost (9 Months and 12 Days)')
		).toBeInTheDocument();
	});

	it('renders the total excluding taxes as sent by the backend', () => {
		renderBreakdown();

		expect(screen.getByText('$9,000.00')).toBeInTheDocument();
		expect(screen.getByText('Total Excluding Taxes')).toBeInTheDocument();
		expect(screen.queryByText(/due today/i)).not.toBeInTheDocument();
	});

	it('says that the contract end date does not change', () => {
		renderBreakdown();

		expect(
			screen.getByText(/The contract end date remains unchanged/)
		).toBeInTheDocument();
	});

	it('shows the contract end date on the same day in every timezone', () => {
		renderBreakdown();

		expect(screen.getByText(/Jun 10, 2027/)).toBeInTheDocument();
	});
});
