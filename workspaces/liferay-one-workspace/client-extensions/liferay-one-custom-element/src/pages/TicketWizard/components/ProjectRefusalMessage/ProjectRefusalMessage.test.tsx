/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectRefusalMessage from './ProjectRefusalMessage';

const {useProperties} = vi.hoisted(() => ({useProperties: vi.fn()}));

vi.mock('~/context/PropertiesContext', () => ({useProperties}));

describe('[FLOW-TICKET-WIZARD] ProjectRefusalMessage', () => {
	beforeEach(() => {
		useProperties.mockReturnValue({
			jiraFLSPortalURL: 'https://jira.example.com/first-line-support',
		});
	});

	it('names the support partner and links to the First Line Support portal in a new tab', () => {
		const {container} = render(
			<ProjectRefusalMessage code="FIRST_LINE_SUPPORT" />
		);

		expect(container).toHaveTextContent(
			'Your support partner handles the tickets of this project. Go to the First Line Support Portal'
		);

		const link = screen.getByRole('link', {
			name: 'Go to the First Line Support Portal (Opens in a new tab)',
		});

		expect(link).toHaveAttribute(
			'href',
			'https://jira.example.com/first-line-support'
		);
		expect(link).toHaveAttribute('target', '_blank');
	});

	it('leaves the link out when the portal is not set', () => {
		useProperties.mockReturnValue({jiraFLSPortalURL: null});

		const {container} = render(
			<ProjectRefusalMessage code="FIRST_LINE_SUPPORT" />
		);

		expect(container).toHaveTextContent(
			/^Your support partner handles the tickets of this project\.$/
		);
		expect(screen.queryByRole('link')).toBeNull();
	});

	it('sends a customer without an active subscription to Liferay', () => {
		const {container} = render(
			<ProjectRefusalMessage code="NO_ACTIVE_SUBSCRIPTION" />
		);

		expect(container).toHaveTextContent(
			/^This project has no active support subscription\. Contact your Liferay representative\.$/
		);
		expect(screen.queryByRole('link')).toBeNull();
	});

	it('shows nothing for another code', () => {
		const {container} = render(
			<ProjectRefusalMessage code="JIRA_UNAVAILABLE" />
		);

		expect(container).toBeEmptyDOMElement();
	});
});
