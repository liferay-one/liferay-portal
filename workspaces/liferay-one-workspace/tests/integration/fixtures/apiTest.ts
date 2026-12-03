/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {test} from '@playwright/test';

import {
	DEFAULT_ADMIN_EMAIL,
	DEFAULT_ADMIN_PASSWORD,
} from '../../utils/constants';
import {APIHelpers} from '../helpers/APIHelpers';
import {getSpringBootOAuth2Credentials} from '../helpers/getSpringBootOAuth2Credentials';

export const apiTest = test.extend<{api: APIHelpers}>({
	api: async ({request}, use) => {
		const clientId = process.env.OAUTH_CLIENT_ID;
		const clientSecret = process.env.OAUTH_CLIENT_SECRET;
		const springBootOAuth2 = await getSpringBootOAuth2Credentials(
			request,
			process.env.BASE_URL ?? 'http://localhost:8080'
		);

		const helpers = new APIHelpers(request, {
			...(clientId && clientSecret
				? {oAuth2: {clientId, clientSecret}}
				: {
						basicAuth: {
							password: DEFAULT_ADMIN_PASSWORD,
							user: DEFAULT_ADMIN_EMAIL,
						},
					}),
			springBootOAuth2,
		});

		await use(helpers);
	},
});
