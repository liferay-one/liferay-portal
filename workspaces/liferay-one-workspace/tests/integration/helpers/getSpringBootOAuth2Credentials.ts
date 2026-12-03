/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {APIRequestContext, expect} from '@playwright/test';

const SPRING_BOOT_OAUTH_APPLICATION_ERC = 'liferay-one-etc-spring-boot-oahs';

export async function getSpringBootOAuth2Credentials(
	request: APIRequestContext,
	baseURL: string
): Promise<{clientId: string; clientSecret: string} | undefined> {
	const clientSecret = process.env.SPRING_BOOT_OAUTH_CLIENT_SECRET;

	if (!clientSecret) {
		return undefined;
	}

	const clientId = process.env.SPRING_BOOT_OAUTH_CLIENT_ID;

	if (clientId) {
		return {clientId, clientSecret};
	}

	const response = await request.get(
		`${baseURL}/o/oauth2/application?externalReferenceCode=${SPRING_BOOT_OAUTH_APPLICATION_ERC}`
	);

	expect(response.ok(), await response.text()).toBeTruthy();

	return {
		clientId: ((await response.json()) as {client_id: string}).client_id,
		clientSecret,
	};
}
