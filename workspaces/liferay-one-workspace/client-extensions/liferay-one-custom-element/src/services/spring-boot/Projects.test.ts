/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {afterEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';
import {downloadFile} from '~/utils/downloadFileUtils';

import Projects from './Projects';

const {oAuth2Fetch} = vi.hoisted(() => ({oAuth2Fetch: vi.fn()}));

vi.mock('@liferay/oauth2-provider-web/client', () => ({
	FromUserAgentApplication: () => Promise.resolve({fetch: oAuth2Fetch}),
	getUserAgentApplication: vi.fn(),
}));

vi.mock('~/utils/downloadFileUtils', () => ({
	downloadFile: vi.fn(),
}));

async function getError(promise: Promise<unknown>) {
	return promise.then(
		() => {
			throw new Error('Expected a rejection');
		},
		(error) => error
	);
}

describe('[CLIENT-SPRING-BOOT-PROJECTS] Projects', () => {
	afterEach(() => {
		oAuth2Fetch.mockReset();
		vi.mocked(downloadFile).mockReset();
	});

	it('gets the DXP activation codes of the project', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({environmentTypes: []}))
		);

		await expect(
			Projects.getDXPActivationCodes('PRJCT-1')
		).resolves.toEqual({environmentTypes: []});

		expect(oAuth2Fetch.mock.calls[0][0]).toBe(
			'/projects/PRJCT-1/dxp/activation-codes'
		);
	});

	it('gets the subscription upgrades of the project', async () => {
		const subscriptionUpgrades = [
			{
				contractEndDate: '2027-10-31T00:00:00Z',
				currentSkuExternalReferenceCode: 'SKU-DXP',
				key: 'liferay-platform-cmp',
				targetProduct: 'CMP',
				targetSkuExternalReferenceCode: 'SKU-CMP',
				type: 'cmp',
			},
		];

		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify(subscriptionUpgrades))
		);

		await expect(
			Projects.getSubscriptionUpgrades('PRJCT-1')
		).resolves.toEqual(subscriptionUpgrades);

		expect(oAuth2Fetch.mock.calls[0][0]).toBe(
			'/projects/PRJCT-1/subscription-upgrades'
		);
	});

	it('gets the price of a subscription upgrade of a project', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({total: 9150.68}))
		);

		await expect(
			Projects.getSubscriptionUpgradePrice(
				'PRJCT-1',
				'liferay-platform-cmp'
			)
		).resolves.toEqual({total: 9150.68});

		expect(oAuth2Fetch.mock.calls[0][0]).toBe(
			'/projects/PRJCT-1/subscription-upgrades/liferay-platform-cmp/price'
		);
	});

	it('encodes the project ERC and the upgrade key in the price path', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({total: 9150.68}))
		);

		await Projects.getSubscriptionUpgradePrice('PRJCT/1', 'cmp?x#y');

		expect(oAuth2Fetch.mock.calls[0][0]).toBe(
			'/projects/PRJCT%2F1/subscription-upgrades/cmp%3Fx%23y/price'
		);
	});

	it('patches the active flag of a DXP environment', async () => {
		oAuth2Fetch.mockResolvedValue(new Response(null, {status: 204}));

		await Projects.patchDXPEnvironmentActive('PRJCT-1', 'ENV-1', false);

		expect(oAuth2Fetch.mock.calls[0][0]).toBe(
			'/projects/PRJCT-1/dxp/environments/ENV-1/active'
		);
		expect(oAuth2Fetch.mock.calls[0][1]).toMatchObject({
			body: '{"active":false}',
			method: 'PATCH',
		});
	});

	it('posts the type and parses the generated DXP activation code', async () => {
		const activationCode = {
			activationCode: 'CODE',
			activationMode: '',
			activationStatus: 'pending',
			environmentId: 'ENV-1',
			installationId: '',
			type: 'backup',
		};

		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify(activationCode))
		);

		await expect(
			Projects.postDXPActivationCodes('PRJCT-1', 'backup')
		).resolves.toEqual(activationCode);

		expect(oAuth2Fetch).toHaveBeenCalledWith(
			'/projects/PRJCT-1/dxp/activation-codes',
			{body: '{"type":"backup"}', earlyReturn: true, method: 'POST'}
		);
	});

	it('downloads the DXP offline bundle for the activation token', async () => {
		const response = new Response('zip', {status: 200});

		oAuth2Fetch.mockResolvedValue(response);

		await Projects.downloadDXPOfflineActivationBundle(
			'PRJCT-1',
			'CODE',
			'TOKEN',
			'2027.Q1'
		);

		expect(oAuth2Fetch).toHaveBeenCalledWith(
			'/projects/PRJCT-1/dxp/offline-activation-bundle',
			{
				body: JSON.stringify({
					activationCode: 'CODE',
					activationToken: 'TOKEN',
					dxpVersion: '2027.Q1',
				}),
				earlyReturn: true,
				method: 'POST',
			}
		);
		expect(downloadFile).toHaveBeenCalledWith(
			'2027.Q1-activation.zip',
			response
		);
	});

	it('throws a FetcherError with the status when a DXP request fails', async () => {
		oAuth2Fetch.mockImplementation(() =>
			Promise.resolve(new Response('', {status: 409}))
		);

		const downloadError = await getError(
			Projects.downloadDXPOfflineActivationBundle(
				'PRJCT-1',
				'CODE',
				'TOKEN',
				'2027.Q1'
			)
		);

		expect(downloadError).toBeInstanceOf(FetcherError);
		expect(downloadError.status).toBe(409);
		expect(downloadFile).not.toHaveBeenCalled();

		oAuth2Fetch.mockImplementation(() =>
			Promise.resolve(new Response('', {status: 422}))
		);

		const postError = await getError(
			Projects.postDXPActivationCodes('PRJCT-1', 'production')
		);

		expect(postError).toBeInstanceOf(FetcherError);
		expect(postError.status).toBe(422);
	});

	it('patches only the licensing settings that it is given', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({allowSelfProvisioning: false}), {
				status: 200,
			})
		);

		await Projects.patchLicensingSettings('PRJCT-1', {
			allowSelfProvisioning: false,
		});

		const [resource, options] = oAuth2Fetch.mock.calls[0];

		expect(resource).toBe('/projects/PRJCT-1/licensing-settings');
		expect(options).toEqual(
			expect.objectContaining({
				body: '{"allowSelfProvisioning":false}',
				method: 'PATCH',
			})
		);
	});

	it('patches the security announcements of a project', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(
				JSON.stringify({
					externalReferenceCode: 'PRJCT-1',
					productVersionExternalReferenceCode: 'DXP 7.4',
					subscribeToSecurityAnnouncements: true,
				}),
				{status: 200}
			)
		);

		await Projects.patchSecurityAnnouncements('PRJCT-1', {
			subscribeToSecurityAnnouncements: true,
		});

		const [resource, options] = oAuth2Fetch.mock.calls[0];

		expect(resource).toBe('/projects/PRJCT-1/security-announcements');
		expect(options).toEqual(
			expect.objectContaining({
				body: '{"subscribeToSecurityAnnouncements":true}',
				method: 'PATCH',
			})
		);
	});
});
