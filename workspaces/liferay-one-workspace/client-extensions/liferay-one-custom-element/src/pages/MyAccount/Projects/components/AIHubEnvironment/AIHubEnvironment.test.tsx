/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import AIHubEnvironment from './AIHubEnvironment';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';

function toEnvironment(
	environment: Partial<ProjectEnvironment>
): ProjectEnvironment {
	return {
		adminEmailAddress: '',
		aiHubURL: '',
		name: '',
		ownerEmailAddress: '',
		region: '',
		tokenMonthlyAllowance: '',
		...environment,
	} as ProjectEnvironment;
}

describe('[ROUTE-MY-ACCOUNT-PRODUCTERC] AIHubEnvironment', () => {
	it('renders the AI Hub account name and administrator from the environment', () => {
		render(
			<AIHubEnvironment
				environment={toEnvironment({
					adminEmailAddress: 'ana.ribeiro@acme.com',
					name: 'Acme AI Hub',
					ownerEmailAddress: 'owner@acme.com',
				})}
			/>
		);

		expect(screen.getByText('Acme AI Hub')).toBeInTheDocument();
		expect(screen.getByText('ana.ribeiro@acme.com')).toBeInTheDocument();
		expect(screen.queryByText('owner@acme.com')).not.toBeInTheDocument();
	});

	it('renders the AI Hub region and links the AI Hub URL of the environment', () => {
		render(
			<AIHubEnvironment
				environment={toEnvironment({
					aiHubURL: 'https://aihub.example.com',
					name: 'Acme AI Hub',
					region: 'US',
				})}
			/>
		);

		expect(screen.getByText('AI Hub Region')).toBeInTheDocument();
		expect(screen.getByText('United States (US)')).toBeInTheDocument();
		expect(
			screen.getByRole('link', {name: 'https://aihub.example.com'})
		).toHaveAttribute('href', 'https://aihub.example.com');
	});

	it('keeps every label and leaves the values the environment lacks blank', () => {
		render(
			<AIHubEnvironment
				environment={toEnvironment({name: 'Acme AI Hub'})}
			/>
		);

		expect(screen.getByText('Acme AI Hub')).toBeInTheDocument();
		expect(screen.getByText('AI Hub URL')).toBeInTheDocument();
		expect(screen.getByText('Token Monthly Allowance')).toBeInTheDocument();
		expect(screen.queryByRole('link')).not.toBeInTheDocument();
	});

	it('renders every label with blank values before the environment exists', () => {
		const {container} = render(<AIHubEnvironment />);

		expect(screen.getByText('AI Hub Account Name')).toBeInTheDocument();
		expect(screen.getByText('Administration Email')).toBeInTheDocument();
		expect(screen.getByText('AI Hub Region')).toBeInTheDocument();
		expect(screen.getByText('AI Hub URL')).toBeInTheDocument();
		expect(screen.getByText('Token Monthly Allowance')).toBeInTheDocument();
		expect(
			[
				...container.querySelectorAll('.ai-hub-environment-cell-value'),
			].map((cell) => cell.textContent)
		).toEqual(['', '', '', '', '']);
	});
});
