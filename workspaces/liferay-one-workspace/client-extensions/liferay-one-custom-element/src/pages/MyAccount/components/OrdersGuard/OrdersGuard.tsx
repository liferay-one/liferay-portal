/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Navigate, Outlet} from 'react-router';
import {useOrdersEnabled} from '~/hooks/useOrdersEnabled';

export default function OrdersGuard() {
	if (!useOrdersEnabled()) {
		return <Navigate replace to="../project" />;
	}

	return <Outlet />;
}
