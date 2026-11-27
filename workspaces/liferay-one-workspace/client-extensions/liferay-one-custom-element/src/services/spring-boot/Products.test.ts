/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {afterEach, describe, expect, it, vi} from 'vitest';

import Products from './Products';

const {oAuth2Fetch} = vi.hoisted(() => ({oAuth2Fetch: vi.fn()}));

vi.mock('@liferay/oauth2-provider-web/client', () => ({
	FromUserAgentApplication: () => Promise.resolve({fetch: oAuth2Fetch}),
	getUserAgentApplication: vi.fn(),
}));

describe('[CLIENT-SPRING-BOOT-PRODUCTS] Products', () => {
	afterEach(() => {
		oAuth2Fetch.mockReset();
	});

	it('posts the submit of a product', async () => {
		oAuth2Fetch.mockResolvedValue(new Response(null, {status: 204}));

		await Products.postSubmit(1001, true);

		expect(oAuth2Fetch.mock.calls[0][0]).toBe(
			'/products/1001/submit?solution=true'
		);
		expect(oAuth2Fetch.mock.calls[0][1]).toMatchObject({method: 'POST'});
	});
});
