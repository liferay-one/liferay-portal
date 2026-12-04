/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen, within} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';
import {Liferay} from '~/services/liferay/liferay';

import CostBreakdown from './CostBreakdown';

const lineItems = [
	{
		name: 'CMP Production License',
		quantity: 2,
		total: 15000,
		unitPrice: 10000,
	},
	{
		name: 'CMP Non-Production License',
		quantity: 3,
		total: 5625,
		unitPrice: 2500,
	},
];

const pricing = {
	contractEndDate: '2027-06-25',
	currencyCode: 'EUR',
	key: 'liferay-platform-cmp',
	remainingDays: 21,
	remainingMonths: 9,
	remainingTermPercentage: 80.82191780821918,
	total: 20625,
};

describe('CostBreakdown', () => {
	beforeEach(() => {
		Liferay.ThemeDisplay.getBCP47LanguageId = () => 'en-US';
	});

	it('renders a row per line item formatted in the pricing currency', () => {
		render(<CostBreakdown lineItems={lineItems} pricing={pricing} />);

		const row = screen
			.getByText('CMP Production License')
			.closest('tr') as HTMLElement;

		expect(within(row).getByText('2')).toBeInTheDocument();
		expect(within(row).getByText('€10,000.00')).toBeInTheDocument();
		expect(within(row).getByText('€15,000.00')).toBeInTheDocument();
	});

	it('renders the annual total of a line item below its total', () => {
		render(
			<CostBreakdown
				lineItems={[{...lineItems[0], annualTotal: 20000}]}
				pricing={pricing}
			/>
		);

		expect(screen.getByText('€20,000.00 / Year')).toBeInTheDocument();
	});

	it('renders no annual total for a line item without one', () => {
		render(<CostBreakdown lineItems={lineItems} pricing={pricing} />);

		expect(screen.queryByText(/\/ Year/)).not.toBeInTheDocument();
	});

	it('renders the total excluding taxes as sent by the backend', () => {
		render(<CostBreakdown lineItems={lineItems} pricing={pricing} />);

		expect(
			screen.getByText('Total Excluding Taxes').nextElementSibling
		).toHaveTextContent('€20,625.00');

		expect(screen.queryByText(/due today/i)).not.toBeInTheDocument();
	});

	it('renders the remaining term and the unchanged contract end date', () => {
		render(<CostBreakdown lineItems={lineItems} pricing={pricing} />);

		expect(
			screen.getByText('9 months and 21 days (80.82%)')
		).toBeInTheDocument();
		expect(
			screen.getByText(/The contract end date remains unchanged/)
		).toBeInTheDocument();
	});

	it.each([
		[1, 1, '1 month and 1 day (80.82%)'],
		[1, 21, '1 month and 21 days (80.82%)'],
		[9, 1, '9 months and 1 day (80.82%)'],
		[1, 0, '1 month (80.82%)'],
		[9, 0, '9 months (80.82%)'],
		[0, 12, '12 days (80.82%)'],
		[0, 1, '1 day (80.82%)'],
		[0, 0, '0 days (80.82%)'],
	])(
		'renders %i months and %i days of remaining term as "%s"',
		(remainingMonths, remainingDays, text) => {
			render(
				<CostBreakdown
					lineItems={lineItems}
					pricing={{...pricing, remainingDays, remainingMonths}}
				/>
			);

			expect(screen.getByText(text)).toBeInTheDocument();
		}
	);
});
