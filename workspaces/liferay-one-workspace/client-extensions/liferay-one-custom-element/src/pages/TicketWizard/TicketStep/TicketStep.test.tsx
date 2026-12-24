/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen} from '@testing-library/react';
import {useState} from 'react';
import {describe, expect, it, vi} from 'vitest';

import TicketStep from './TicketStep';

import type {ComponentProps} from 'react';

type TicketStepProps = ComponentProps<typeof TicketStep>;

const getProps = (
	overrides: Partial<TicketStepProps> = {}
): TicketStepProps => ({
	accountName: 'Acme',
	analysisUnavailable: true,
	askedDetails: ['summary', 'systemStatusKey'],
	components: [],
	description: 'The home page fails to load',
	details: {componentKey: '', summary: '', systemStatusKey: ''},
	emptyDetails: ['summary', 'systemStatusKey'],
	fileProblems: [],
	files: [],
	filesUnconfirmed: false,
	offeringName: 'Self-Hosted',
	onAddFiles: vi.fn(),
	onBack: vi.fn(),
	onChangeDescription: vi.fn(),
	onChangeDetail: vi.fn(),
	onConfirmFiles: vi.fn(),
	onRemoveFile: vi.fn(),
	onSubmit: vi.fn(),
	showNoSolution: false,
	submitFailed: false,
	submitting: false,
	suggestedDetails: [],
	summary: '',
	systemStatuses: [{key: 'unstable', name: 'Unstable'}],
	version: '7.4.13',
	...overrides,
});

function TicketStepWithState({
	analysisUnavailable,
}: Pick<TicketStepProps, 'analysisUnavailable'>) {
	const [description, setDescription] = useState(
		'The home page fails to load'
	);
	const [details, setDetails] = useState({
		componentKey: '',
		summary: '',
		systemStatusKey: '',
	});

	return (
		<TicketStep
			{...getProps({analysisUnavailable})}
			description={description}
			details={details}
			onChangeDescription={setDescription}
			onChangeDetail={(detail, value) =>
				setDetails((current) => ({...current, [detail]: value}))
			}
			summary={details.summary}
		/>
	);
}

describe('[FLOW-TICKET-WIZARD] TicketStep fallback alert', () => {
	it('keeps the alert on the page while the customer changes the fields', () => {
		render(<TicketStepWithState analysisUnavailable />);

		const alert = screen.getByRole('alert');

		expect(alert).toHaveTextContent(
			'AI suggestions are not available. Enter the missing details to create the ticket.'
		);

		fireEvent.change(screen.getByRole('textbox', {name: /Summary/}), {
			target: {value: 'Home page fails'},
		});
		fireEvent.change(
			screen.getByRole('textbox', {name: /What Seems to Be the Problem/}),
			{target: {value: 'The home page fails to load after the upgrade'}}
		);
		fireEvent.change(
			screen.getByRole('combobox', {name: /System Status/}),
			{
				target: {value: 'unstable'},
			}
		);

		expect(screen.getByRole('textbox', {name: /Summary/})).toHaveValue(
			'Home page fails'
		);
		expect(
			screen.getByRole('combobox', {name: /System Status/})
		).toHaveValue('unstable');
		expect(screen.getByRole('alert')).toBe(alert);
		expect(alert).toBeInTheDocument();
	});

	it('shows no alert when the analysis worked', () => {
		render(<TicketStepWithState analysisUnavailable={false} />);

		expect(screen.queryByRole('alert')).toBeNull();
	});
});
