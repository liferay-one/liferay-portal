/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {Suspense} from 'react';
import {MemoryRouter, useRoutes} from 'react-router';
import {describe, expect, it, vi} from 'vitest';
import {toRouteObjects} from '~/utils/routeUtils';

import {ticketWizardRoutes} from './ticketWizardRoutes';

function outletMock(label: string) {
	return async () => {
		const {Fragment, createElement} = await import('react');
		const {Outlet} = await import('react-router');

		return {
			default: () =>
				createElement(
					Fragment,
					null,
					createElement('span', null, label),
					createElement(Outlet)
				),
		};
	};
}

vi.mock('./TicketWizard', () => ({default: () => 'TicketWizard page'}));
vi.mock('~/components/ProjectLinkRedirect/ProjectLinkRedirect', () => ({
	default: () => 'ProjectLinkRedirect',
}));
vi.mock(
	'~/components/ProjectRouteLayout/ProjectRouteLayout',
	outletMock('ProjectRouteLayout')
);
vi.mock('~/components/ProjectRouteRedirect/ProjectRouteRedirect', () => ({
	default: () => 'ProjectRouteRedirect',
}));
vi.mock('~/context/AccountContext', async () => ({
	AccountProvider: (await outletMock('AccountProvider')()).default,
}));

function TicketWizardRoutesUnderTest() {
	return useRoutes(toRouteObjects(ticketWizardRoutes));
}

function renderAt(pathname: string) {
	return render(
		<MemoryRouter initialEntries={[pathname]}>
			<Suspense fallback={null}>
				<TicketWizardRoutesUnderTest />
			</Suspense>
		</MemoryRouter>
	);
}

describe('ticketWizardRoutes', () => {
	it.each(['/', '/unknown/path'])(
		'[ROUTE-TICKET-WIZARD-PROJECT] opens the last viewed project for %s',
		async (pathname) => {
			renderAt(pathname);

			expect(
				await screen.findByText('ProjectRouteRedirect')
			).toBeInTheDocument();
			expect(
				screen.queryByText('AccountProvider')
			).not.toBeInTheDocument();
		}
	);

	it.each([
		['ROUTE-TICKET-WIZARD-ACCOUNTERC', '/ACCNT-1'],
		['ROUTE-TICKET-WIZARD-PROJECT', '/ACCNT-1/project'],
	])(
		'[%s] opens the last viewed project of the account for %s',
		async (_id, pathname) => {
			renderAt(pathname);

			expect(
				await screen.findByText('ProjectRouteRedirect')
			).toBeInTheDocument();
			expect(screen.getByText('AccountProvider')).toBeInTheDocument();
		}
	);

	it('[ROUTE-TICKET-WIZARD-PROJECTERC] renders the wizard under the account and the project layout', async () => {
		renderAt('/ACCNT-1/project/PRJCT-1');

		expect(
			await screen.findByText('TicketWizard page')
		).toBeInTheDocument();
		expect(screen.getByText('AccountProvider')).toBeInTheDocument();
		expect(screen.getByText('ProjectRouteLayout')).toBeInTheDocument();
	});

	it('[ROUTE-TICKET-WIZARD-PROJECT-PROJECTERC] renders ProjectLinkRedirect for a link without an account', async () => {
		renderAt('/project/PRJCT-1');

		expect(
			await screen.findByText('ProjectLinkRedirect')
		).toBeInTheDocument();
		expect(screen.queryByText('AccountProvider')).not.toBeInTheDocument();
	});
});
