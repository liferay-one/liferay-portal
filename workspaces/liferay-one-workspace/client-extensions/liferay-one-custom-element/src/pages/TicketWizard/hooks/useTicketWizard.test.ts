/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useTicketWizard from './useTicketWizard';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';
import type {TicketAnalysis} from '~/types/ticketWizard';

const {
	analyzeTicketDescription,
	askSupportEngineer,
	createTicket,
	getTicketWizardErrorCode,
	requestFix,
} = vi.hoisted(() => ({
	analyzeTicketDescription: vi.fn(),
	askSupportEngineer: vi.fn(),
	createTicket: vi.fn(),
	getTicketWizardErrorCode: vi.fn(),
	requestFix: vi.fn(),
}));

vi.mock('~/services/actions/TicketAnalysis', () => ({
	analyzeTicketDescription,
}));
vi.mock('~/services/spring-boot/TicketWizard', () => ({
	askSupportEngineer,
	createTicket,
	getTicketWizardErrorCode,
	requestFix,
}));

const ANALYSIS_REQUEST = {
	description: 'The search page shows an error.',
	environmentExternalReferenceCode: 'ENV-1',
	offeringKey: 'DXP',
	version: '2025.Q1.5',
};

const SUGGESTED: TicketAnalysis = {
	status: 'suggested',
	suggestion: {
		componentKey: 'search',
		summary: 'Search fails',
		systemStatusKey: 'unstable',
	},
};

const ANSWERED: TicketAnalysis = {
	...SUGGESTED,
	answer: {sources: [], text: 'Compare the clocks.'},
};

const KNOWN_ISSUE = {
	fixStatus: 'available',
	key: 'LPD-1',
	summary: 'Search fails',
	title: 'Search',
} as const;

const LOG_FILE = new File(['log'], 'liferay.log');

const OLD_LOG_FILE = new File(['log'], 'old.log');

const ticketOptions = {
	offerings: [
		{
			components: [{key: 'search', name: 'Search'}],
			key: 'DXP',
			name: 'Liferay Self-Hosted',
			versionRequired: true,
		},
	],
	supportRegion: 'Spain',
	systemStatuses: [{key: 'unstable', name: 'Unstable'}],
};

const environments = [
	{
		externalReferenceCode: 'ENV-1',
		offering: 'DXP',
		productVersion: '2025.Q1.5',
	} as ProjectEnvironment,
];

function renderWizard() {
	return renderHook(
		({projectERC}) =>
			useTicketWizard({environments, projectERC, ticketOptions}),
		{initialProps: {projectERC: 'PRJCT-1'}}
	);
}

function fillExitForm(result: ReturnType<typeof renderWizard>['result']) {
	act(() => result.current.changeDetail('summary', 'Users are signed out'));
	act(() => result.current.changeDetail('componentKey', 'search'));
	act(() => result.current.changeDetail('systemStatusKey', 'unstable'));
}

async function renderAnalyzedWizard() {
	const view = renderWizard();

	act(() =>
		view.result.current.changeDescription(ANALYSIS_REQUEST.description)
	);

	await act(() => view.result.current.analyze());

	return view;
}

describe('[HOOK-TICKETWIZARD-USETICKETWIZARD] useTicketWizard', () => {
	beforeEach(() => {
		analyzeTicketDescription.mockReset().mockResolvedValue(SUGGESTED);
		askSupportEngineer
			.mockReset()
			.mockResolvedValue({summary: 'Search fails', ticketId: 'HC-2'});
		createTicket
			.mockReset()
			.mockResolvedValue({summary: 'Search fails', ticketId: 'HC-1'});
		getTicketWizardErrorCode.mockReset().mockResolvedValue('');
		requestFix
			.mockReset()
			.mockResolvedValue({summary: 'Search', ticketId: 'HC-3'});
	});

	it('sends the context with the description and opens the ticket', async () => {
		const {result} = await renderAnalyzedWizard();

		expect(analyzeTicketDescription).toHaveBeenCalledWith(
			'PRJCT-1',
			ANALYSIS_REQUEST,
			expect.any(Function),
			expect.any(AbortSignal)
		);
		expect(result.current.state.step).toBe('ticket');
		expect(result.current.askedDetails).toEqual([
			'summary',
			'componentKey',
			'systemStatusKey',
		]);
		expect(result.current.emptyDetails).toEqual([]);
	});

	it('sends the version that the user selects', async () => {
		const {result} = renderWizard();

		act(() => result.current.changeVersion('2025.Q2.1'));

		expect(result.current.context).toMatchObject({
			knownVersion: '2025.Q1.5',
			version: '2025.Q2.1',
		});

		await act(() => result.current.analyze());

		expect(analyzeTicketDescription.mock.calls[0][1].version).toBe(
			'2025.Q2.1'
		);
	});

	it('shows the progress of the analysis', async () => {
		analyzeTicketDescription.mockImplementation(
			(_projectERC, _request, onStageChange) => {
				onStageChange('looking-for-known-issues');

				return new Promise(() => {});
			}
		);

		const {result} = renderWizard();

		act(() => {
			result.current.analyze();
		});

		expect(result.current.state).toMatchObject({
			analysisStage: 'looking-for-known-issues',
			status: 'analyzing',
			step: 'solution',
		});

		act(() => result.current.cancelAnalysis());

		expect(result.current.state).toMatchObject({
			status: 'idle',
			step: 'describe',
		});
	});

	it('analyzes again only after a change', async () => {
		analyzeTicketDescription.mockResolvedValue(ANSWERED);

		const {result} = await renderAnalyzedWizard();

		act(() => result.current.openStep('describe'));

		await act(() => result.current.analyze());

		expect(analyzeTicketDescription).toHaveBeenCalledTimes(1);
		expect(result.current.state.step).toBe('solution');

		act(() => result.current.changeDescription('Another problem occurs.'));

		await act(() => result.current.analyze());

		expect(analyzeTicketDescription).toHaveBeenCalledTimes(2);
	});

	it('opens the ticket again when there was no solution', async () => {
		const {result} = await renderAnalyzedWizard();

		act(() => result.current.openStep('describe'));

		await act(() => result.current.analyze());

		expect(analyzeTicketDescription).toHaveBeenCalledTimes(1);
		expect(result.current.state.step).toBe('ticket');
	});

	it('asks for the details when the analysis fails', async () => {
		analyzeTicketDescription.mockRejectedValue(new Error('Unavailable'));

		const {result} = await renderAnalyzedWizard();

		expect(result.current.state).toMatchObject({
			analysis: {status: 'unavailable'},
			step: 'ticket',
			suggestedDetails: [],
		});
		expect(result.current.details.summary).toBe(
			ANALYSIS_REQUEST.description
		);
		expect(result.current.emptyDetails).toEqual([
			'componentKey',
			'systemStatusKey',
		]);
	});

	it('asks again after the questions', async () => {
		analyzeTicketDescription.mockResolvedValueOnce({
			questions: ['Why?'],
			status: 'needs-details',
		});

		const {result} = await renderAnalyzedWizard();

		expect(result.current.state.step).toBe('describe');

		await act(() => result.current.analyze());

		expect(result.current.state.step).toBe('ticket');
	});

	it('requests the fix of a known issue and tries again after a failure', async () => {
		analyzeTicketDescription.mockResolvedValue({
			...SUGGESTED,
			knownIssue: KNOWN_ISSUE,
		});
		requestFix.mockRejectedValueOnce(new Error('Unavailable'));

		const {result} = await renderAnalyzedWizard();

		act(() => result.current.addFiles([LOG_FILE]));
		act(() => result.current.confirmFiles(true));

		await act(() => result.current.requestFix());

		expect(result.current.state).toMatchObject({
			status: 'idle',
			step: 'solution',
			submitFailed: true,
		});

		await act(() => result.current.requestFix());

		expect(requestFix).toHaveBeenLastCalledWith('PRJCT-1', {
			...ANALYSIS_REQUEST,
			componentKey: 'search',
			files: [LOG_FILE],
			issueKey: 'LPD-1',
			requestId: expect.any(String),
			summary: 'Search',
			systemStatusKey: 'unstable',
		});
		expect(requestFix.mock.calls[1][1].requestId).toBe(
			requestFix.mock.calls[0][1].requestId
		);
		expect(result.current.state).toMatchObject({
			outcome: 'fix-requested',
			step: 'done',
			ticket: {ticketId: 'HC-3'},
		});
		expect(createTicket).not.toHaveBeenCalled();
	});

	it('sends another request ID for the fix request after a change', async () => {
		analyzeTicketDescription.mockResolvedValue({
			...SUGGESTED,
			knownIssue: KNOWN_ISSUE,
		});
		requestFix
			.mockRejectedValueOnce(new Error('Unavailable'))
			.mockRejectedValueOnce(new Error('Unavailable'));

		const {result} = await renderAnalyzedWizard();

		await act(() => result.current.requestFix());

		act(() => result.current.addFiles([LOG_FILE]));
		act(() => result.current.confirmFiles(true));

		await act(() => result.current.requestFix());

		const [first, second] = requestFix.mock.calls.map(
			([, {requestId}]) => requestId
		);

		expect(first).toEqual(expect.any(String));
		expect(second).toEqual(expect.any(String));
		expect(second).not.toBe(first);

		await act(() => result.current.requestFix());

		expect(requestFix.mock.calls[2][1].requestId).toBe(second);
	});

	it('sends no file before the user confirms that it has no personal data', async () => {
		analyzeTicketDescription.mockResolvedValue({
			...SUGGESTED,
			knownIssue: KNOWN_ISSUE,
		});

		const {result} = await renderAnalyzedWizard();

		act(() => result.current.addFiles([LOG_FILE]));
		act(() => result.current.confirmFiles(true));
		act(() => result.current.addFiles([OLD_LOG_FILE]));

		expect(result.current.filesUnconfirmed).toBe(true);

		await act(() => result.current.requestFix());
		await act(() => result.current.submit());

		act(() => result.current.toggleExitForm(true));

		fillExitForm(result);

		act(() => result.current.changeDescription('Call me'));
		act(() => result.current.addFiles([OLD_LOG_FILE]));

		await act(() => result.current.askEngineer());

		expect(askSupportEngineer).not.toHaveBeenCalled();
		expect(createTicket).not.toHaveBeenCalled();
		expect(requestFix).not.toHaveBeenCalled();

		act(() => result.current.toggleExitForm(false));
		act(() => result.current.removeFile(OLD_LOG_FILE));

		expect(result.current.filesUnconfirmed).toBe(false);

		act(() => result.current.confirmFiles(false));

		expect(result.current.filesUnconfirmed).toBe(true);
	});

	it('requests no fix without a known issue', async () => {
		const {result} = await renderAnalyzedWizard();

		await act(() => result.current.requestFix());

		expect(requestFix).not.toHaveBeenCalled();
	});

	it('ends without a ticket when the answer solves the problem', async () => {
		analyzeTicketDescription.mockResolvedValue(ANSWERED);

		const {result} = await renderAnalyzedWizard();

		act(() => result.current.solve());

		expect(result.current.state).toMatchObject({
			outcome: 'solved',
			step: 'done',
		});
		expect(createTicket).not.toHaveBeenCalled();
	});

	it('ignores a late analysis of another project and keeps the description', async () => {
		let resolveAnalysis: (analysis: TicketAnalysis) => void = () => {};

		analyzeTicketDescription.mockReturnValue(
			new Promise((resolve) => {
				resolveAnalysis = resolve;
			})
		);

		const {rerender, result} = renderWizard();

		act(() =>
			result.current.changeDescription(ANALYSIS_REQUEST.description)
		);

		act(() => {
			result.current.analyze();
		});

		rerender({projectERC: 'PRJCT-2'});

		expect(result.current.state.status).toBe('idle');

		await act(async () => resolveAnalysis(SUGGESTED));

		expect(result.current.state.analysis).toBeUndefined();
		expect(result.current.state).toMatchObject({
			description: ANALYSIS_REQUEST.description,
			projectERC: 'PRJCT-2',
			step: 'context',
		});
	});

	it('creates the ticket with the details and the decisions', async () => {
		analyzeTicketDescription.mockResolvedValue({
			...ANSWERED,
			knownIssue: KNOWN_ISSUE,
		});

		const {result} = await renderAnalyzedWizard();

		act(() => result.current.addFiles([LOG_FILE, OLD_LOG_FILE]));
		act(() => result.current.removeFile(OLD_LOG_FILE));
		act(() => result.current.confirmFiles(true));
		act(() => result.current.rejectAnswer());

		expect(result.current.state.step).toBe('solution');

		act(() => result.current.decideKnownIssue(true));

		expect(result.current.state.step).toBe('ticket');

		await act(() => result.current.submit());

		expect(createTicket).toHaveBeenCalledWith('PRJCT-1', {
			...ANALYSIS_REQUEST,
			answerRejected: true,
			componentKey: 'search',
			confirmedIssueKey: 'LPD-1',
			dismissedIssueKey: '',
			files: [LOG_FILE],
			requestId: expect.any(String),
			summary: 'Search fails',
			systemStatusKey: 'unstable',
		});
		expect(result.current.state).toMatchObject({
			step: 'done',
			ticket: {ticketId: 'HC-1'},
		});
	});

	it('keeps the request ID of a ticket that failed', async () => {
		createTicket.mockRejectedValueOnce(new Error('Unavailable'));

		const {result} = await renderAnalyzedWizard();

		await act(() => result.current.submit());
		await act(() => result.current.submit());

		const [[, first], [, second]] = createTicket.mock.calls;

		expect(first.requestId).toEqual(expect.any(String));
		expect(second.requestId).toBe(first.requestId);
	});

	it('gives a new request ID when the user changes a detail after a failure', async () => {
		createTicket.mockRejectedValueOnce(new Error('Unavailable'));

		const {result} = await renderAnalyzedWizard();

		await act(() => result.current.submit());

		act(() => result.current.changeDetail('summary', 'Another summary'));

		await act(() => result.current.submit());

		const [[, first], [, second]] = createTicket.mock.calls;

		expect(second.requestId).not.toBe(first.requestId);
	});

	it('keeps the error code of a refused ticket', async () => {
		createTicket.mockRejectedValueOnce(new Error('Too many'));
		getTicketWizardErrorCode.mockResolvedValueOnce('TOO_MANY_REQUESTS');

		const {result} = await renderAnalyzedWizard();

		await act(() => result.current.submit());

		expect(result.current.state).toMatchObject({
			submitErrorCode: 'TOO_MANY_REQUESTS',
			submitFailed: true,
		});

		await act(() => result.current.submit());

		expect(result.current.state.submitErrorCode).toBeUndefined();
	});

	it('does not create a ticket with an empty detail', async () => {
		const {result} = await renderAnalyzedWizard();

		act(() => result.current.changeDetail('systemStatusKey', ''));

		await act(() => result.current.submit());

		expect(createTicket).not.toHaveBeenCalled();
	});

	it('keeps the details when the creation fails', async () => {
		createTicket.mockRejectedValueOnce(new Error('Unavailable'));

		const {result} = await renderAnalyzedWizard();

		await act(() => result.current.submit());

		expect(result.current.state).toMatchObject({
			details: {systemStatusKey: 'unstable'},
			status: 'idle',
			step: 'ticket',
			submitFailed: true,
		});

		await act(() => result.current.submit());

		expect(result.current.state.step).toBe('done');
	});

	it('sends the exit form to a support engineer', async () => {
		const {result} = renderWizard();

		act(() => result.current.toggleExitForm(true));

		fillExitForm(result);

		act(() => result.current.changeDescription(' Call me '));
		act(() => result.current.addFiles([LOG_FILE]));
		act(() => result.current.confirmFiles(true));

		await act(() => result.current.askEngineer());

		expect(askSupportEngineer).toHaveBeenCalledWith('PRJCT-1', {
			...ANALYSIS_REQUEST,
			componentKey: 'search',
			description: 'Call me',
			files: [LOG_FILE],
			requestId: expect.any(String),
			summary: 'Users are signed out',
			systemStatusKey: 'unstable',
		});
		expect(result.current.state).toMatchObject({
			description: '',
			exitDraft: {description: '', files: []},
			exitFormOpen: false,
			files: [LOG_FILE],
			outcome: 'engineer-asked',
			step: 'done',
			ticket: {ticketId: 'HC-2'},
		});
	});

	it('does not send an exit form with an empty field', async () => {
		const {result} = renderWizard();

		act(() => result.current.toggleExitForm(true));

		await act(() => result.current.askEngineer());

		expect(askSupportEngineer).not.toHaveBeenCalled();
		expect(result.current.exit.emptyDetails).toContain('summary');
	});

	it('keeps the exit form apart from the description and the details of the wizard', async () => {
		const {result} = await renderAnalyzedWizard();

		act(() => result.current.toggleExitForm(true));

		expect(result.current.exit.details).toEqual({
			componentKey: '',
			summary: '',
			systemStatusKey: '',
		});

		act(() => result.current.changeDescription('Something else'));

		act(() => result.current.toggleExitForm(false));

		expect(result.current.state.description).toBe(
			ANALYSIS_REQUEST.description
		);
		expect(result.current.state.analysis?.status).toBe('suggested');
		expect(result.current.state.exitDraft.description).toBe(
			'Something else'
		);
	});

	it('keeps the request ID of an engineer request that failed, and gives a new one after a change', async () => {
		askSupportEngineer.mockRejectedValue(new Error('Unavailable'));

		const {result} = renderWizard();

		act(() => result.current.toggleExitForm(true));

		fillExitForm(result);

		act(() => result.current.changeDescription('Call me'));

		await act(() => result.current.askEngineer());
		await act(() => result.current.askEngineer());

		act(() => result.current.changeDescription('Call me today'));

		await act(() => result.current.askEngineer());

		const [[, first], [, second], [, third]] =
			askSupportEngineer.mock.calls;

		expect(first.requestId).toEqual(expect.any(String));
		expect(second.requestId).toBe(first.requestId);
		expect(third.requestId).not.toBe(first.requestId);
	});

	describe('when the analysis is still running', () => {
		let resolveAnalysis: (analysis: TicketAnalysis) => void = () => {};

		function getSignal(call = 0): AbortSignal {
			return analyzeTicketDescription.mock.calls[call][3];
		}

		function startAnalysis(view: ReturnType<typeof renderWizard>) {
			act(() =>
				view.result.current.changeDescription(
					ANALYSIS_REQUEST.description
				)
			);

			act(() => {
				view.result.current.analyze();
			});
		}

		beforeEach(() => {
			analyzeTicketDescription.mockReset().mockReturnValue(
				new Promise((resolve) => {
					resolveAnalysis = resolve;
				})
			);
		});

		it('aborts it when the user cancels, and ignores its late result', async () => {
			const view = renderWizard();

			startAnalysis(view);

			expect(getSignal().aborted).toBe(false);

			act(() => view.result.current.cancelAnalysis());

			expect(getSignal().aborted).toBe(true);

			await act(async () => resolveAnalysis(SUGGESTED));

			expect(view.result.current.state).toMatchObject({
				status: 'idle',
				step: 'describe',
			});
			expect(view.result.current.state.analysis).toBeUndefined();
		});

		it('aborts it when the project changes', () => {
			const view = renderWizard();

			startAnalysis(view);

			view.rerender({projectERC: 'PRJCT-2'});

			expect(getSignal().aborted).toBe(true);
		});

		it('aborts it when the page closes', () => {
			const view = renderWizard();

			startAnalysis(view);

			view.unmount();

			expect(getSignal().aborted).toBe(true);
		});

		it('aborts it when the user asks a support engineer', async () => {
			const view = renderWizard();

			startAnalysis(view);

			act(() => view.result.current.toggleExitForm(true));

			fillExitForm(view.result);

			act(() => view.result.current.changeDescription('Call me'));

			await act(() => view.result.current.askEngineer());

			expect(getSignal().aborted).toBe(true);
			expect(askSupportEngineer).toHaveBeenCalledTimes(1);
		});

		it('aborts it when another analysis starts', () => {
			const view = renderWizard();

			startAnalysis(view);

			act(() => {
				view.result.current.analyze();
			});

			expect(getSignal(0).aborted).toBe(true);
			expect(getSignal(1).aborted).toBe(false);
		});

		it('keeps its result when it finishes', async () => {
			const view = renderWizard();

			startAnalysis(view);

			await act(async () => resolveAnalysis(ANSWERED));

			expect(getSignal().aborted).toBe(true);
			expect(view.result.current.state).toMatchObject({
				analysis: {status: 'suggested'},
				status: 'idle',
				step: 'solution',
			});
		});

		it('drops the result of an analysis that was aborted by the service', async () => {
			analyzeTicketDescription.mockReset().mockImplementation(
				(_projectERC, _request, _onStageChange, signal) =>
					new Promise((_resolve, reject) => {
						signal.addEventListener('abort', () =>
							reject(new DOMException('Aborted', 'AbortError'))
						);
					})
			);

			const view = renderWizard();

			startAnalysis(view);

			act(() => view.result.current.cancelAnalysis());

			await act(async () => {});

			expect(view.result.current.state).toMatchObject({
				status: 'idle',
				step: 'describe',
			});
			expect(view.result.current.state.analysis).toBeUndefined();
		});
	});
});
