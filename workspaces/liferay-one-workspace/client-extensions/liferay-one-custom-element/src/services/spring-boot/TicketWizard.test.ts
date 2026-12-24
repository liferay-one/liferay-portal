/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {afterEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import {
	askSupportEngineer,
	createTicket,
	getProjectRefusalCode,
	getSupportRegion,
	getTicketOptions,
	getTicketWizardErrorCode,
	requestFix,
} from './TicketWizard';

const {fromUserAgentApplication, oAuth2Fetch} = vi.hoisted(() => {
	const oAuth2Fetch = vi.fn();

	return {
		fromUserAgentApplication: vi.fn(() =>
			Promise.resolve({fetch: oAuth2Fetch})
		),
		oAuth2Fetch,
	};
});

vi.mock('@liferay/oauth2-provider-web/client', () => ({
	FromUserAgentApplication: fromUserAgentApplication,
	getUserAgentApplication: vi.fn(),
}));

const request = {
	description:
		'The search page signs out users after the upgrade to 2025.q1.5. It worked before.',
	environmentExternalReferenceCode: 'ENV-1',
	offeringKey: 'DXP',
	version: '',
};

describe('[CLIENT-SPRING-BOOT-TICKETWIZARD] TicketWizard with the backend', () => {
	const ticketRequest = {
		...request,
		answerRejected: false,
		componentKey: 'search',
		confirmedIssueKey: '',
		dismissedIssueKey: '',
		files: [new File(['a'], 'a.log')],
		requestId: 'request-1',
		summary: 'Search fails',
		systemStatusKey: 'unstable',
	};

	const engineerRequest = {
		...request,
		componentKey: 'search',
		files: [new File(['a'], 'a.log')],
		requestId: 'request-3',
		summary: 'Search fails',
		systemStatusKey: 'unstable',
	};

	const fixRequest = {
		...request,
		componentKey: 'search',
		files: [new File(['a'], 'a.log')],
		issueKey: 'LPD-1',
		requestId: 'request-2',
		summary: 'Sessions end early',
		systemStatusKey: 'unstable',
	};

	afterEach(() => {
		fromUserAgentApplication.mockClear();
		oAuth2Fetch.mockReset();
	});

	it('reads the options from the options endpoint and leaves the region empty', async () => {
		const options = {
			offerings: [
				{
					components: [],
					key: 'saas',
					name: 'SaaS',
					versionRequired: false,
				},
			],
			systemStatuses: [{key: 'unstable', name: 'Unstable'}],
		};

		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify(options), {status: 200})
		);

		await expect(getTicketOptions()).resolves.toEqual({
			...options,
			supportRegion: '',
		});
		expect(oAuth2Fetch).toHaveBeenCalledWith(
			'/ticket-wizard/options',
			undefined
		);
	});

	it('reads the support region of the account', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(
				JSON.stringify({supportLanguage: 'en', supportRegion: 'Spain'}),
				{status: 200}
			)
		);

		await expect(getSupportRegion('ACCNT/1')).resolves.toBe('Spain');
		expect(oAuth2Fetch).toHaveBeenCalledWith(
			'/accounts/ACCNT%2F1/support-info',
			undefined
		);

		oAuth2Fetch.mockResolvedValue(new Response('{}', {status: 200}));

		await expect(getSupportRegion('ACCNT-1')).resolves.toBe('');
	});

	it.each([
		[{eligible: true}, ''],
		[{eligible: false, reason: 'FIRST_LINE_SUPPORT'}, 'FIRST_LINE_SUPPORT'],
		[
			{eligible: false, reason: 'NO_ACTIVE_SUBSCRIPTION'},
			'NO_ACTIVE_SUBSCRIPTION',
		],
		[{eligible: false}, ''],
	])(
		'reads why a project cannot use the wizard from %o',
		async (eligibility, code) => {
			oAuth2Fetch.mockResolvedValue(
				new Response(JSON.stringify(eligibility), {status: 200})
			);

			await expect(getProjectRefusalCode('PRJCT/1')).resolves.toBe(code);
			expect(oAuth2Fetch).toHaveBeenCalledWith(
				'/ticket-wizard/projects/PRJCT%2F1/eligibility',
				{signal: expect.any(AbortSignal)}
			);
		}
	);

	it('gives no answer for a project when the check fails', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({detail: 'JIRA_UNAVAILABLE'}), {
				status: 502,
			})
		);

		let code = '';

		try {
			await getProjectRefusalCode('PRJCT-1');
		}
		catch (error) {
			code = await getTicketWizardErrorCode(error);
		}

		expect(code).toBe('JIRA_UNAVAILABLE');
	});

	it('stops waiting for the check of a project after ten seconds', async () => {
		const controller = new AbortController();

		const timeout = vi
			.spyOn(AbortSignal, 'timeout')
			.mockReturnValue(controller.signal);

		oAuth2Fetch.mockImplementation(
			(_resource, {signal}) =>
				new Promise((_resolve, reject) => {
					signal.addEventListener('abort', () =>
						reject(new DOMException('Timed out', 'TimeoutError'))
					);
				})
		);

		const check = getProjectRefusalCode('PRJCT-1');

		await vi.waitFor(() => expect(oAuth2Fetch).toHaveBeenCalled());

		controller.abort();

		await expect(check).rejects.toMatchObject({name: 'TimeoutError'});
		expect(timeout).toHaveBeenCalledWith(10000);

		timeout.mockRestore();
	});

	it('posts the ticket without the files and answers the ticket', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(
				JSON.stringify({
					summary: 'Search fails',
					ticketId: 'SUP-1',
					warnings: [],
				}),
				{status: 200}
			)
		);

		await expect(createTicket('PRJCT-1', ticketRequest)).resolves.toEqual({
			summary: 'Search fails',
			ticketId: 'SUP-1',
			warnings: [],
		});

		const [resource, options] = oAuth2Fetch.mock.calls[0];

		expect(resource).toBe('/ticket-wizard/projects/PRJCT-1/tickets');
		expect(options.method).toBe('POST');
		expect(JSON.parse(options.body)).toEqual({
			answerRejected: false,
			componentKey: 'search',
			confirmedIssueKey: '',
			description: request.description,
			dismissedIssueKey: '',
			environmentExternalReferenceCode: 'ENV-1',
			offeringKey: 'DXP',
			requestId: 'request-1',
			summary: 'Search fails',
			systemStatusKey: 'unstable',
			version: '',
		});
	});

	it('posts the type of environment of a project without environments', async () => {
		oAuth2Fetch.mockImplementation(
			async () =>
				new Response(
					JSON.stringify({
						summary: 'Search fails',
						ticketId: 'SUP-1',
					}),
					{status: 200}
				)
		);

		const picked = {
			environmentExternalReferenceCode: '',
			environmentType: 'non-production' as const,
		};

		await createTicket('PRJCT-1', {...ticketRequest, ...picked});
		await askSupportEngineer('PRJCT-1', {...engineerRequest, ...picked});
		await requestFix('PRJCT-1', {...fixRequest, ...picked});

		expect(
			oAuth2Fetch.mock.calls.map(
				([, options]) => JSON.parse(options.body).environmentType
			)
		).toEqual(['non-production', 'non-production', 'non-production']);
	});

	it('refuses a ticket without a summary before the call', async () => {
		await expect(
			createTicket('PRJCT-1', {...ticketRequest, summary: ''})
		).rejects.toThrow();

		expect(oAuth2Fetch).not.toHaveBeenCalled();
	});

	it('reads the error code of a refused ticket', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({detail: 'TOO_MANY_REQUESTS'}), {
				status: 429,
			})
		);

		let code = '';

		try {
			await createTicket('PRJCT-1', ticketRequest);
		}
		catch (error) {
			code = await getTicketWizardErrorCode(error);
		}

		expect(code).toBe('TOO_MANY_REQUESTS');
	});

	it('gives an empty error code for an error that is not from the service', async () => {
		const fetcherError = new FetcherError('Failed');

		fetcherError.info = {detail: 'JIRA_REPORTER_ERROR'};

		expect(await getTicketWizardErrorCode(fetcherError)).toBe(
			'JIRA_REPORTER_ERROR'
		);
		expect(
			await getTicketWizardErrorCode(Promise.reject(fetcherError))
		).toBe('JIRA_REPORTER_ERROR');
		expect(await getTicketWizardErrorCode(new Error('Failed'))).toBe('');
		expect(await getTicketWizardErrorCode(new FetcherError('x'))).toBe('');
		expect(await getTicketWizardErrorCode(undefined)).toBe('');
	});

	it('posts the engineer request without the files and answers the ticket', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(
				JSON.stringify({
					summary: 'Search fails',
					ticketId: 'SUP-3',
					warnings: [],
				}),
				{status: 200}
			)
		);

		await expect(
			askSupportEngineer('PRJCT-1', engineerRequest)
		).resolves.toEqual({
			summary: 'Search fails',
			ticketId: 'SUP-3',
			warnings: [],
		});

		const [resource, options] = oAuth2Fetch.mock.calls[0];

		expect(resource).toBe(
			'/ticket-wizard/projects/PRJCT-1/support-engineer-requests'
		);
		expect(options.method).toBe('POST');
		expect(JSON.parse(options.body)).toEqual({
			componentKey: 'search',
			description: request.description,
			environmentExternalReferenceCode: 'ENV-1',
			offeringKey: 'DXP',
			requestId: 'request-3',
			summary: 'Search fails',
			systemStatusKey: 'unstable',
			version: '',
		});
	});

	it('asks a support engineer with only the description and the summary', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(
				JSON.stringify({summary: 'Call me', ticketId: 'SUP-4'}),
				{status: 200}
			)
		);

		await askSupportEngineer('PRJCT-1', {
			...engineerRequest,
			componentKey: undefined,
			description: 'Call me',
			summary: 'Call me',
			systemStatusKey: undefined,
		});

		expect(JSON.parse(oAuth2Fetch.mock.calls[0][1].body)).toMatchObject({
			description: 'Call me',
			summary: 'Call me',
		});
	});

	it('refuses an engineer request without a project or a description before the call', async () => {
		await expect(askSupportEngineer('', engineerRequest)).rejects.toThrow(
			'without a description'
		);
		await expect(
			askSupportEngineer('PRJCT-1', {
				...engineerRequest,
				description: ' ',
			})
		).rejects.toThrow('without a description');

		expect(oAuth2Fetch).not.toHaveBeenCalled();
	});

	it('reads the error code of a refused engineer request', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({detail: 'INVALID_COMPONENT'}), {
				status: 400,
			})
		);

		let code = '';

		try {
			await askSupportEngineer('PRJCT-1', engineerRequest);
		}
		catch (error) {
			code = await getTicketWizardErrorCode(error);
		}

		expect(code).toBe('INVALID_COMPONENT');
	});

	it('posts the fix request without the files and the summary and answers the ticket', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(
				JSON.stringify({
					hotfixKey: 'LPD-1',
					summary: 'Fix request: LPD-1 Sessions end early',
					ticketId: 'SUP-2',
					warnings: [],
				}),
				{status: 200}
			)
		);

		await expect(requestFix('PRJCT-1', fixRequest)).resolves.toEqual({
			hotfixKey: 'LPD-1',
			summary: 'Fix request: LPD-1 Sessions end early',
			ticketId: 'SUP-2',
			warnings: [],
		});

		const [resource, options] = oAuth2Fetch.mock.calls[0];

		expect(resource).toBe('/ticket-wizard/projects/PRJCT-1/fix-requests');
		expect(options.method).toBe('POST');
		expect(JSON.parse(options.body)).toEqual({
			componentKey: 'search',
			description: request.description,
			environmentExternalReferenceCode: 'ENV-1',
			issueKey: 'LPD-1',
			offeringKey: 'DXP',
			requestId: 'request-2',
			systemStatusKey: 'unstable',
			version: '',
		});
	});

	it('refuses a fix request without a known issue or a project before the call', async () => {
		await expect(
			requestFix('PRJCT-1', {...fixRequest, issueKey: ''})
		).rejects.toThrow('without a known issue');
		await expect(requestFix('', fixRequest)).rejects.toThrow(
			'without a known issue'
		);

		expect(oAuth2Fetch).not.toHaveBeenCalled();
	});

	it('reads the error code of a fix request without a fix', async () => {
		oAuth2Fetch.mockResolvedValue(
			new Response(JSON.stringify({detail: 'NO_FIX_AVAILABLE'}), {
				status: 409,
			})
		);

		let code = '';

		try {
			await requestFix('PRJCT-1', fixRequest);
		}
		catch (error) {
			code = await getTicketWizardErrorCode(error);
		}

		expect(code).toBe('NO_FIX_AVAILABLE');
	});
});
