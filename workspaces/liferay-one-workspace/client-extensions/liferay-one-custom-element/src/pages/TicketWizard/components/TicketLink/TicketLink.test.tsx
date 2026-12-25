/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import TicketLink from './TicketLink';

describe('[FLOW-TICKET-WIZARD] TicketLink', () => {
	it('links to a Liferay site in a new tab', () => {
		render(
			<TicketLink url="https://learn.liferay.com/w/dxp">
				Read the guide
			</TicketLink>
		);

		const link = screen.getByRole('link', {
			name: 'Read the guide (Opens in a new tab)',
		});

		expect(link).toHaveAttribute('href', 'https://learn.liferay.com/w/dxp');
		expect(link).toHaveAttribute('target', '_blank');
	});

	it.each([
		'https://example.com/guide',
		'http://learn.liferay.com/guide',
		'javascript:alert(1)',
		'not a URL',
	])('shows only the text for %s', (url) => {
		render(<TicketLink url={url}>Read the guide</TicketLink>);

		expect(screen.getByText('Read the guide')).toBeInTheDocument();
		expect(screen.queryByRole('link')).toBeNull();
	});
});
