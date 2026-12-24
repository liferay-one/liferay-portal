/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import AnswerCard from './AnswerCard';

import type {TicketAnswer} from '~/types/ticketWizard';

function renderAnswer(answer: TicketAnswer) {
	return render(
		<AnswerCard
			answer={answer}
			onReject={vi.fn()}
			onSolve={vi.fn()}
			rejected={false}
		/>
	);
}

describe('[FLOW-TICKET-WIZARD] AnswerCard', () => {
	it('links only to Liferay sites and drops the other sources', () => {
		renderAnswer({
			sources: [
				{
					title: 'Search guide',
					url: 'https://learn.liferay.com/search',
				},
				{title: 'Outside page', url: 'https://example.com/search'},
				{
					title: 'Page without HTTPS',
					url: 'http://learn.liferay.com/search',
				},
			],
			text: 'Restart the server.',
		});

		expect(
			screen.getAllByRole('link').map((link) => link.getAttribute('href'))
		).toEqual(['https://learn.liferay.com/search']);
		expect(screen.getByText('Search guide')).toBeInTheDocument();
		expect(screen.queryByText('Outside page')).toBeNull();
		expect(screen.queryByText('Page without HTTPS')).toBeNull();
	});

	it('shows no source list when no source is a Liferay site', () => {
		renderAnswer({
			sources: [
				{title: 'Outside page', url: 'https://example.com/search'},
			],
			text: 'Restart the server.',
		});

		expect(screen.queryByText('Sources')).toBeNull();
		expect(screen.queryByRole('link')).toBeNull();
	});

	it('shows the answer as text and links only to Liferay sites', () => {
		renderAnswer({
			sources: [],
			text: 'Read [the guide](https://learn.liferay.com/guide) or [this page](https://example.com/page). <img src=x onerror=alert(1)>',
		});

		expect(
			screen.getAllByRole('link').map((link) => link.getAttribute('href'))
		).toEqual(['https://learn.liferay.com/guide']);
		expect(screen.getByText('this page')).toBeInTheDocument();
		expect(screen.queryByRole('img')).toBeNull();
		expect(
			screen.getByText(/<img src=x onerror=alert\(1\)>/)
		).toBeInTheDocument();
	});
});
