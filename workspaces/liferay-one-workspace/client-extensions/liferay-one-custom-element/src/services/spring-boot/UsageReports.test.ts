/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {afterEach, describe, expect, it, vi} from 'vitest';

import UsageReports from './UsageReports';

const {oAuth2Fetch} = vi.hoisted(() => ({oAuth2Fetch: vi.fn()}));

vi.mock('@liferay/oauth2-provider-web/client', () => ({
	FromUserAgentApplication: () => Promise.resolve({fetch: oAuth2Fetch}),
	getUserAgentApplication: vi.fn(),
}));

describe('[CLIENT-SPRING-BOOT-USAGEREPORTS] UsageReports', () => {
	afterEach(() => {
		oAuth2Fetch.mockReset();
	});

	it('reads the settings, posts the recalculation of one usage report, and posts the generation of the overage orders', async () => {
		oAuth2Fetch.mockImplementation(() =>
			Promise.resolve(new Response(JSON.stringify({}), {status: 200}))
		);

		await UsageReports.getSettings();
		await UsageReports.recalculateOverage('REPORT 1');
		await UsageReports.generateOverageOrders();

		expect(
			oAuth2Fetch.mock.calls.map(([resource, options]) => [
				resource,
				options?.method,
			])
		).toEqual([
			['/admin/usage-reports/settings', undefined],
			['/admin/usage-reports/REPORT%201/recalculate-overage', 'POST'],
			['/admin/usage-reports/generate-overage-orders', 'POST'],
		]);
	});

	it('gives the error detail of a refused recalculation', async () => {
		oAuth2Fetch.mockImplementation(() =>
			Promise.reject(
				new Response(JSON.stringify({detail: 'It has overage order'}), {
					status: 409,
				})
			)
		);

		await expect(
			UsageReports.recalculateOverage('REPORT-1')
		).rejects.toMatchObject({
			info: {detail: 'It has overage order'},
			status: 409,
		});
		await expect(
			UsageReports.generateOverageOrders()
		).rejects.toMatchObject({status: 409});
	});
});
