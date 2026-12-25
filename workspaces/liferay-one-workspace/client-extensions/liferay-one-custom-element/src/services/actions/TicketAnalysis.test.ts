/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {analyzeTicketDescription, getAnalysisLanguage} from './TicketAnalysis';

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

describe('[CLIENT-ACTIONS-TICKETANALYSIS] TicketAnalysis with the backend', () => {
	const analysisPath = '/ticket-wizard/projects/PRJCT-1/analysis';

	const suggested = {
		answer: {
			sources: [
				{title: 'Liferay Learn', url: 'https://learn.liferay.com/'},
			],
			text: 'Compare the clocks of the nodes.',
		},
		knownIssue: {
			fixStatus: 'available',
			fixVersion: '2025.Q1.7',
			key: 'LPD-1',
			summary: 'Sessions end early.',
			title: 'Sessions end early',
		},
		status: 'suggested',
		suggestion: {
			componentKey: 'search',
			summary: 'Search fails',
			systemStatusKey: 'unstable',
		},
	};

	function respond(body: unknown, status = 200) {
		oAuth2Fetch.mockResolvedValueOnce(
			new Response(JSON.stringify(body), {status})
		);
	}

	function hangUntilAborted() {
		oAuth2Fetch.mockImplementationOnce(
			(_resource, {signal}) =>
				new Promise((_resolve, reject) => {
					signal.addEventListener('abort', () =>
						reject(new DOMException('Aborted', 'AbortError'))
					);
				})
		);
	}

	function runOf(stage: string, done = false, result?: unknown) {
		return {done, runId: 'RUN-1', stage, ...(result ? {result} : {})};
	}

	beforeEach(() => {
		vi.useFakeTimers();
	});

	afterEach(() => {
		fromUserAgentApplication.mockClear();
		oAuth2Fetch.mockReset();

		vi.useRealTimers();
	});

	it('starts a run, follows its stages, and gives the result', async () => {
		respond(runOf('checking-liferay-documentation'));
		respond(runOf('looking-for-known-issues'));
		respond(runOf('preparing-your-ticket', true, suggested));

		const onStageChange = vi.fn();

		const analysis = analyzeTicketDescription(
			'PRJCT-1',
			request,
			onStageChange
		);

		await vi.runAllTimersAsync();

		await expect(analysis).resolves.toEqual(suggested);
		expect(onStageChange.mock.calls.flat()).toEqual([
			'checking-liferay-documentation',
			'looking-for-known-issues',
			'preparing-your-ticket',
		]);
		expect(oAuth2Fetch).toHaveBeenCalledTimes(3);

		const [[startResource, startOptions], [pollResource, pollOptions]] =
			oAuth2Fetch.mock.calls;

		expect(startResource).toBe(analysisPath);
		expect(startOptions.method).toBe('POST');
		expect(JSON.parse(startOptions.body)).toEqual({
			...request,
			language: 'en',
		});
		expect(startOptions.signal).toBeUndefined();
		expect(pollResource).toBe(`${analysisPath}/RUN-1`);
		expect(pollOptions.method).toBeUndefined();
	});

	it('gives the result at once when the run is already done', async () => {
		respond(runOf('preparing-your-ticket', true, suggested));

		await expect(
			analyzeTicketDescription('PRJCT-1', request)
		).resolves.toEqual(suggested);
		expect(oAuth2Fetch).toHaveBeenCalledTimes(1);
	});

	it('sends the language of the page with the description', async () => {
		respond(runOf('preparing-your-ticket', true, suggested));

		await analyzeTicketDescription('PRJCT-1', request);

		expect(JSON.parse(oAuth2Fetch.mock.calls[0][1].body).language).toBe(
			'en'
		);
	});

	it.each([
		['es_ES', 'es'],
		['ja_JP', 'ja'],
		['pt_BR', 'pt'],
		['en_US', 'en'],
		['EN-us', 'en'],
		['', 'en'],
		[undefined, 'en'],
	])('gives the language of %s as %s', (languageId, language) => {
		expect(getAnalysisLanguage(languageId)).toBe(language);
	});

	it.each([
		['a run with no result', undefined, {status: 'unavailable'}],
		['an unknown status', {status: 'other'}, {status: 'unavailable'}],
		[
			'the unavailable status',
			{status: 'unavailable'},
			{status: 'unavailable'},
		],
		[
			'questions',
			{questions: ['Why?'], status: 'needs-details'},
			{questions: ['Why?'], status: 'needs-details'},
		],
		[
			'questions that are missing',
			{status: 'needs-details'},
			{questions: [], status: 'needs-details'},
		],
		[
			'a person that the customer asked for',
			{reason: 'human-requested', status: 'needs-engineer'},
			{reason: 'human-requested', status: 'needs-engineer'},
		],
		[
			'a reason that the page does not know',
			{reason: 'other', status: 'needs-engineer'},
			{reason: 'low-confidence', status: 'needs-engineer'},
		],
		[
			'a suggestion that is missing',
			{status: 'suggested'},
			{status: 'suggested', suggestion: {}},
		],
	])('reads %s', async (_name, result, expected) => {
		respond(runOf('preparing-your-ticket', true, result));

		await expect(
			analyzeTicketDescription('PRJCT-1', request)
		).resolves.toEqual(expected);
	});

	it('ignores a stage that the page does not know', async () => {
		respond(runOf('another-stage'));
		respond(runOf('preparing-your-ticket', true, suggested));

		const onStageChange = vi.fn();

		const analysis = analyzeTicketDescription(
			'PRJCT-1',
			request,
			onStageChange
		);

		await vi.runAllTimersAsync();
		await analysis;

		expect(onStageChange.mock.calls.flat()).toEqual([
			'preparing-your-ticket',
		]);
	});

	it.each([
		[404, 'TICKET_WIZARD_ANALYSIS_DISABLED'],
		[429, 'TOO_MANY_REQUESTS'],
		[400, 'INVALID_REQUEST'],
	])(
		'gives AI unavailable when the start answers %i',
		async (status, detail) => {
			respond({detail}, status);

			await expect(
				analyzeTicketDescription('PRJCT-1', request)
			).resolves.toEqual({status: 'unavailable'});
			expect(oAuth2Fetch).toHaveBeenCalledTimes(1);
		}
	);

	it('gives AI unavailable without a project and calls nothing', async () => {
		await expect(analyzeTicketDescription('', request)).resolves.toEqual({
			status: 'unavailable',
		});
		expect(oAuth2Fetch).not.toHaveBeenCalled();
	});

	it('gives AI unavailable and stops the run when a poll fails', async () => {
		respond(runOf('checking-liferay-documentation'));
		respond({detail: 'JIRA_UNAVAILABLE'}, 500);
		respond({});

		const analysis = analyzeTicketDescription('PRJCT-1', request);

		await vi.runAllTimersAsync();

		await expect(analysis).resolves.toEqual({status: 'unavailable'});

		const [resource, options] = oAuth2Fetch.mock.calls[2];

		expect(oAuth2Fetch).toHaveBeenCalledTimes(3);
		expect(resource).toBe(`${analysisPath}/RUN-1`);
		expect(options.method).toBe('DELETE');
	});

	it('does not stop a run that the service no longer has', async () => {
		respond(runOf('checking-liferay-documentation'));
		respond({detail: 'ANALYSIS_NOT_FOUND'}, 404);

		const analysis = analyzeTicketDescription('PRJCT-1', request);

		await vi.runAllTimersAsync();

		await expect(analysis).resolves.toEqual({status: 'unavailable'});
		expect(oAuth2Fetch).toHaveBeenCalledTimes(2);
	});

	it('stops the run and polls no more when the signal aborts between polls', async () => {
		respond(runOf('checking-liferay-documentation'));
		respond({});

		const controller = new AbortController();

		const outcome = analyzeTicketDescription(
			'PRJCT-1',
			request,
			undefined,
			controller.signal
		).catch((error) => error);

		await vi.advanceTimersByTimeAsync(500);

		controller.abort();

		await vi.advanceTimersByTimeAsync(0);

		expect(await outcome).toMatchObject({name: 'AbortError'});

		await vi.advanceTimersByTimeAsync(10000);

		expect(oAuth2Fetch).toHaveBeenCalledTimes(2);

		const [resource, options] = oAuth2Fetch.mock.calls[1];

		expect(resource).toBe(`${analysisPath}/RUN-1`);
		expect(options.method).toBe('DELETE');
	});

	it('stops the run when the signal aborts a poll that is in flight', async () => {
		respond(runOf('checking-liferay-documentation'));
		hangUntilAborted();
		respond({});

		const controller = new AbortController();

		const outcome = analyzeTicketDescription(
			'PRJCT-1',
			request,
			undefined,
			controller.signal
		).catch((error) => error);

		await vi.advanceTimersByTimeAsync(2000);

		expect(oAuth2Fetch).toHaveBeenCalledTimes(2);
		expect(oAuth2Fetch.mock.calls[1][1].signal).toBe(controller.signal);

		controller.abort();

		await vi.advanceTimersByTimeAsync(0);

		expect(await outcome).toMatchObject({name: 'AbortError'});
		expect(oAuth2Fetch).toHaveBeenCalledTimes(3);
		expect(oAuth2Fetch.mock.calls[2][1].method).toBe('DELETE');
	});

	it('stops nothing when the signal aborts before the run starts', async () => {
		hangUntilAborted();

		const controller = new AbortController();

		const outcome = analyzeTicketDescription(
			'PRJCT-1',
			request,
			undefined,
			controller.signal
		).catch((error) => error);

		await vi.advanceTimersByTimeAsync(0);

		expect(oAuth2Fetch.mock.calls[0][1].signal).toBe(controller.signal);

		controller.abort();

		await vi.advanceTimersByTimeAsync(0);

		expect(await outcome).toMatchObject({name: 'AbortError'});
		expect(oAuth2Fetch).toHaveBeenCalledTimes(1);
	});
});
