/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {lazy} from 'react';
import {Navigate} from 'react-router';
import ProjectLinkRedirect from '~/components/ProjectLinkRedirect/ProjectLinkRedirect';
import ProjectRouteLayout from '~/components/ProjectRouteLayout/ProjectRouteLayout';
import ProjectRouteRedirect from '~/components/ProjectRouteRedirect/ProjectRouteRedirect';
import {AccountProvider} from '~/context/AccountContext';
import {translate} from '~/i18n';
import {getTicketWizardPath} from '~/pages/TicketWizard/utils/getTicketWizardPath';
import {AppRoute} from '~/utils/routeUtils';

const TicketWizard = lazy(() => import('./TicketWizard'));

const TITLE = translate('get-help-from-liferay-support');

const redirect = (
	<ProjectRouteRedirect getPath={getTicketWizardPath} title={TITLE} />
);

export const ticketWizardRoutes: AppRoute[] = [
	{element: redirect, index: true},
	{
		element: (
			<ProjectLinkRedirect getPath={getTicketWizardPath} title={TITLE} />
		),
		path: 'project/:projectERC',
	},
	{
		children: [
			{element: <Navigate replace to="project" />, index: true},
			{
				children: [
					{element: redirect, index: true},
					{
						children: [{element: <TicketWizard />, index: true}],
						element: <ProjectRouteLayout title={TITLE} />,
						path: ':projectERC',
					},
				],
				path: 'project',
			},
		],
		element: <AccountProvider />,
		path: ':accountERC',
	},
	{element: <Navigate replace to="/" />, path: '*'},
];
