/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Suspense} from 'react';
import {HashRouter, useRoutes} from 'react-router';
import useRequireSignIn from '~/hooks/useRequireSignIn';
import {toRouteObjects} from '~/utils/routeUtils';

import {ticketWizardRoutes} from './ticketWizardRoutes';

function TicketWizardRoutes() {
	return useRoutes(toRouteObjects(ticketWizardRoutes));
}

export default function TicketWizardRouter() {
	const isSignedIn = useRequireSignIn();

	if (!isSignedIn) {
		return null;
	}

	return (
		<HashRouter>
			<Suspense fallback={null}>
				<TicketWizardRoutes />
			</Suspense>
		</HashRouter>
	);
}
