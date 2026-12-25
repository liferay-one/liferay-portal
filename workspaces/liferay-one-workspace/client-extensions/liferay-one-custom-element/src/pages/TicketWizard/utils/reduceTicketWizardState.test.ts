/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import reduceTicketWizardState from './reduceTicketWizardState';
import {
	createTicketWizardState,
	getProgressSteps,
	getStepStatus,
} from './ticketWizardStateUtils';

import type {TicketAnalysis} from '~/types/ticketWizard';

import type {
	TicketWizardAction,
	TicketWizardState,
} from './ticketWizardStateUtils';

const answer = {sources: [], text: 'Compare the clocks.'};

const knownIssue = {
	fixStatus: 'none',
	key: 'LPD-1',
	summary: 'Search fails',
	title: 'Search',
} as const;

const logFile = new File(['log'], 'liferay.log');

const suggestion = {summary: 'Search fails', systemStatusKey: 'unstable'};

const state: TicketWizardState = {
	...createTicketWizardState('PRJCT-1'),
	description: 'Search fails with an error.',
	environmentERC: 'ENV-1',
	step: 'describe',
	version: '2025.Q1.5',
};

const analyzing = reduce(state, {analysisId: 2, type: 'analysis-started'});

const ticketReady = finish({status: 'suggested', suggestion});

const answered = finish({answer, status: 'suggested', suggestion});

const bothFound = finish({answer, knownIssue, status: 'suggested', suggestion});

const created = reduce(ticketReady, {
	outcome: 'ticket-created',
	ticket: {summary: 'Search fails', ticketId: 'HC-1'},
	type: 'ticket-created',
});

const questioned = finish({questions: ['Why?'], status: 'needs-details'});

function finish(analysis: TicketAnalysis) {
	return reduce(analyzing, {
		analysis,
		analysisId: 2,
		type: 'analysis-finished',
	});
}

function reduce(source: TicketWizardState, ...actions: TicketWizardAction[]) {
	return actions.reduce(reduceTicketWizardState, source);
}

describe('[MOD-TICKETWIZARD-REDUCETICKETWIZARDSTATE] reduceTicketWizardState', () => {
	describe('a change of the context', () => {
		const changing = reduce(answered, {type: 'context-change-started'});

		const changed = reduce(changing, {
			environmentERC: 'ENV-2',
			type: 'environment-changed',
		});

		it('opens the context step with the results in place', () => {
			expect(changing.step).toBe('context');
			expect(changing.exitFormOpen).toBe(false);
			expect(changing.analysis).toEqual(answered.analysis);
			expect(changing.contextVisit?.step).toBe('solution');
		});

		it('goes back to the step of the user when nothing changed', () => {
			const saved = reduce(changing, {type: 'context-change-saved'});

			expect(saved.step).toBe('solution');
			expect(saved.analysis).toEqual(answered.analysis);
			expect(saved.contextVisit).toBeUndefined();
		});

		it('continues from the description when a change drops the results', () => {
			const saved = reduce(changed, {type: 'context-change-saved'});

			expect(saved.step).toBe('describe');
			expect(saved.environmentERC).toBe('ENV-2');
			expect(saved.analysis).toBeUndefined();
			expect(saved.description).toBe(answered.description);
		});

		it('discards the changes on cancel', () => {
			const canceled = reduce(changed, {
				type: 'context-change-canceled',
			});

			expect(canceled.step).toBe('solution');
			expect(canceled.environmentERC).toBe('ENV-1');
			expect(canceled.version).toBe(answered.version);
			expect(canceled.analysis).toEqual(answered.analysis);
			expect(canceled.reachedSteps).toEqual(answered.reachedSteps);
			expect(canceled.contextVisit).toBeUndefined();
		});

		it('opens the ticket form again after a change from it', () => {
			const exitForm = reduce(state, {
				open: true,
				type: 'exit-form-toggled',
			});

			for (const type of [
				'context-change-canceled',
				'context-change-saved',
			] as const) {
				const left = reduce(
					exitForm,
					{type: 'context-change-started'},
					{type}
				);

				expect(left.exitFormOpen).toBe(true);
				expect(left.step).toBe('describe');
			}
		});

		it('continues from the description after a change of project', () => {
			const saved = reduce(
				changing,
				{projectERC: 'PRJCT-2', type: 'project-changed'},
				{type: 'context-change-saved'}
			);

			expect(saved.projectERC).toBe('PRJCT-2');
			expect(saved.step).toBe('describe');
		});

		it('restores the context when the user cancels and the project is back', () => {
			const waiting = reduce(
				changing,
				{projectERC: 'PRJCT-2', type: 'project-changed'},
				{type: 'context-change-canceled'}
			);

			expect(waiting.projectERC).toBe('PRJCT-2');
			expect(waiting.step).toBe('context');

			const canceled = reduce(waiting, {
				projectERC: 'PRJCT-1',
				type: 'project-changed',
			});

			expect(canceled.projectERC).toBe('PRJCT-1');
			expect(canceled.step).toBe('solution');
			expect(canceled.environmentERC).toBe('ENV-1');
			expect(canceled.analysis).toEqual(answered.analysis);
			expect(canceled.contextVisit).toBeUndefined();
		});

		it('ends the visit when the user opens another step', () => {
			const opened = reduce(changing, {
				step: 'describe',
				type: 'step-opened',
			});

			expect(opened.contextVisit).toBeUndefined();
			expect(
				reduce(changing, {step: 'context', type: 'step-opened'})
					.contextVisit
			).toBeDefined();
		});
	});

	it('opens the solution while the analysis runs', () => {
		expect(analyzing).toMatchObject({
			analysisStage: 'checking-liferay-documentation',
			reachedSteps: ['context', 'describe', 'solution'],
			status: 'analyzing',
			step: 'solution',
		});
		expect(
			reduce(analyzing, {
				analysisId: 2,
				stage: 'preparing-your-ticket',
				type: 'analysis-stage-changed',
			}).analysisStage
		).toBe('preparing-your-ticket');
	});

	it('stays on the solution when there is one', () => {
		expect(answered).toMatchObject({
			details: {systemStatusKey: 'unstable'},
			status: 'idle',
			step: 'solution',
			suggestedDetails: ['summary', 'systemStatusKey'],
		});
	});

	it.each([
		['finds no solution', {status: 'suggested', suggestion}],
		['is unavailable', {status: 'unavailable'}],
	] as [string, TicketAnalysis][])(
		'opens the ticket when the analysis %s',
		(_case, analysis) => {
			expect(finish(analysis)).toMatchObject({
				status: 'idle',
				step: 'ticket',
			});
		}
	);

	it('returns to the description when the analysis asks for more', () => {
		expect(questioned).toMatchObject({
			exitFormOpen: false,
			reachedSteps: ['context', 'describe'],
			status: 'idle',
			step: 'describe',
		});
	});

	it('opens the exit form with the description when the analysis needs an engineer', () => {
		expect(
			finish({reason: 'critical', status: 'needs-engineer'})
		).toMatchObject({
			exitDraft: {
				description: 'Search fails with an error.',
				details: {summary: 'Search fails with an error.'},
			},
			exitFormOpen: true,
			status: 'idle',
			step: 'describe',
		});
	});

	it('ignores an old or canceled analysis', () => {
		const analysis: TicketAnalysis = {status: 'unavailable'};

		expect(
			reduce(analyzing, {
				analysis,
				analysisId: 1,
				type: 'analysis-finished',
			})
		).toBe(analyzing);
		expect(
			reduce(analyzing, {
				analysisId: 1,
				stage: 'preparing-your-ticket',
				type: 'analysis-stage-changed',
			})
		).toBe(analyzing);

		const canceled = reduce(analyzing, {type: 'analysis-canceled'});

		expect(canceled).toMatchObject({status: 'idle', step: 'describe'});
		expect(
			reduce(canceled, {
				analysis,
				analysisId: 2,
				type: 'analysis-finished',
			})
		).toBe(canceled);
		expect(reduce(state, {type: 'analysis-canceled'})).toBe(state);
	});

	it('opens the ticket after the user decides on each solution', () => {
		const rejected = reduce(bothFound, {type: 'answer-rejected'});

		expect(rejected).toMatchObject({
			answerStatus: 'rejected',
			step: 'solution',
		});
		expect(
			reduce(rejected, {confirmed: true, type: 'known-issue-decided'})
		).toMatchObject({knownIssueStatus: 'confirmed', step: 'ticket'});
		expect(
			reduce(finish({knownIssue, status: 'suggested', suggestion}), {
				confirmed: false,
				type: 'known-issue-decided',
			})
		).toMatchObject({knownIssueStatus: 'dismissed', step: 'ticket'});
	});

	it('ends without a ticket when the answer solves the problem', () => {
		const solved = reduce(answered, {type: 'answer-solved'});

		expect(solved).toMatchObject({outcome: 'solved', step: 'done'});
		expect(solved.ticket).toBeUndefined();
	});

	it('ends without the ticket step when the user requests a fix', () => {
		const requested = reduce(bothFound, {
			outcome: 'fix-requested',
			ticket: {summary: 'Search', ticketId: 'HC-3'},
			type: 'ticket-created',
		});

		expect(requested).toMatchObject({
			outcome: 'fix-requested',
			reachedSteps: ['context', 'describe', 'solution', 'done'],
		});
		expect(getStepStatus(requested, 'ticket')).toBe('current');
	});

	it('keeps the accepted files and shows the refused ones on one step', () => {
		const withFiles = reduce(state, {
			files: [logFile, new File([''], 'tool.exe')],
			type: 'files-added',
		});

		expect(withFiles).toMatchObject({
			fileProblems: [{fileName: 'tool.exe', reason: 'type'}],
			files: [logFile],
		});
		expect(
			reduce(withFiles, {step: 'context', type: 'step-opened'})
		).toMatchObject({fileProblems: [], files: [logFile]});
		expect(
			reduce(withFiles, {file: logFile, type: 'file-removed'})
		).toMatchObject({fileProblems: [], files: []});
	});

	it.each([
		['environment', {environmentERC: 'ENV-2', type: 'environment-changed'}],
		['offering', {offeringKey: 'DXP', type: 'offering-changed'}],
		['project', {projectERC: 'PRJCT-2', type: 'project-changed'}],
		['version', {type: 'version-changed', version: '2025.Q2.1'}],
	] as const)('drops the results when the %s changes', (_name, action) => {
		const next = reduce(answered, {type: 'answer-rejected'}, action);

		expect(next.analysis).toBeUndefined();
		expect(next.answerStatus).toBe('open');
		expect(next.details.systemStatusKey).toBe('');
		expect(next.reachedSteps).toEqual(['context', 'describe']);
	});

	it('drops the results when the description changes before the ticket step', () => {
		const next = reduce(answered, {
			description: 'Another',
			type: 'description-changed',
		});

		expect(next.step).toBe('solution');
		expect(next.analysis).toBeUndefined();
		expect(next.answerStatus).toBe('open');
		expect(next.details.systemStatusKey).toBe('');
		expect(next.reachedSteps).toEqual(['context', 'describe']);
	});

	it('drops the version of the previous environment', () => {
		expect(
			reduce(state, {
				environmentERC: 'ENV-2',
				type: 'environment-changed',
			}).version
		).toBe('');
	});

	it('keeps the offering and the version when the type of environment changes', () => {
		const next = reduce(state, {
			environmentType: 'production',
			type: 'environment-type-changed',
		});

		expect(next.environmentType).toBe('production');
		expect(next.offeringKey).toBe(state.offeringKey);
		expect(next.version).toBe(state.version);
	});

	it('drops the results when the type of environment changes', () => {
		const next = reduce(answered, {
			environmentType: 'non-production',
			type: 'environment-type-changed',
		});

		expect(next.analysis).toBeUndefined();
	});

	it('keeps the questions while the user edits the description', () => {
		expect(
			reduce(questioned, {
				description: 'Because',
				type: 'description-changed',
			})
		).toMatchObject({
			analysis: {questions: ['Why?']},
			description: 'Because',
		});
	});

	it('keeps the ticket while the user edits the description on the ticket step', () => {
		expect(ticketReady.step).toBe('ticket');

		const edited = reduce(
			ticketReady,
			{detail: 'summary', type: 'detail-changed', value: 'Mine'},
			{
				description: 'Search fails badly.',
				type: 'description-changed',
			}
		);

		expect(edited).toMatchObject({
			analysis: ticketReady.analysis,
			description: 'Search fails badly.',
			details: {summary: 'Mine'},
			reachedSteps: ticketReady.reachedSteps,
			step: 'ticket',
			suggestedDetails: ['systemStatusKey'],
		});
	});

	it('does not show a corrected detail as suggested', () => {
		expect(
			reduce(ticketReady, {
				detail: 'summary',
				type: 'detail-changed',
				value: 'Another',
			})
		).toMatchObject({
			details: {summary: 'Another'},
			suggestedDetails: ['systemStatusKey'],
		});
	});

	it('keeps the description and returns to the context when the project changes', () => {
		expect(
			reduce(answered, {
				projectERC: 'PRJCT-2',
				type: 'project-changed',
			})
		).toEqual({
			...createTicketWizardState('PRJCT-2'),
			description: 'Search fails with an error.',
		});
	});

	it('drops the description of a finished request when the project changes', () => {
		expect(
			reduce(created, {
				projectERC: 'PRJCT-2',
				type: 'project-changed',
			}).description
		).toBe('');
	});

	it('keeps what the user wrote in the exit form and the step when the user closes it', () => {
		const closed = reduce(
			answered,
			{open: true, type: 'exit-form-toggled'},
			{description: 'Call me', type: 'description-changed'},
			{detail: 'summary', type: 'detail-changed', value: 'Sign in'},
			{files: [logFile], type: 'files-added'},
			{open: false, type: 'exit-form-toggled'}
		);

		expect(closed).toMatchObject({
			exitDraft: {
				description: 'Call me',
				details: {summary: 'Sign in'},
				files: [logFile],
			},
			exitFormOpen: false,
			step: 'solution',
		});
		expect(closed.description).toBe(answered.description);
		expect(closed.details).toBe(answered.details);
		expect(closed.files).toEqual([]);
		expect(closed.analysis).toBe(answered.analysis);
	});

	it('stops the analysis when the user opens the exit form', () => {
		const sent = reduce(
			analyzing,
			{open: true, type: 'exit-form-toggled'},
			{description: 'Call me', type: 'description-changed'},
			{files: [logFile], type: 'files-added'},
			{type: 'submit-started'},
			{
				outcome: 'engineer-asked',
				ticket: {summary: 'Search fails', ticketId: 'HC-2'},
				type: 'ticket-created',
			}
		);

		expect(sent).toMatchObject({
			exitFormOpen: false,
			files: [logFile],
			outcome: 'engineer-asked',
			reachedSteps: ['context', 'describe', 'done'],
			status: 'idle',
			step: 'done',
			ticket: {ticketId: 'HC-2'},
		});
		expect(sent.exitDraft).toEqual(
			createTicketWizardState('PRJCT-1').exitDraft
		);
		expect(getProgressSteps(sent)).toEqual(['context', 'ticket']);
	});

	it('keeps the exit form when the project changes before a ticket exists', () => {
		const filled = reduce(
			state,
			{open: true, type: 'exit-form-toggled'},
			{description: 'Call me', type: 'description-changed'}
		);

		expect(
			reduce(filled, {
				projectERC: 'PRJCT-2',
				type: 'project-changed',
			}).exitDraft.description
		).toBe('Call me');
	});

	it('shows the context and the ticket while the exit form is open', () => {
		const open = reduce(answered, {
			open: true,
			type: 'exit-form-toggled',
		});

		expect(getProgressSteps(open)).toEqual(['context', 'ticket']);
		expect(getStepStatus(open, 'context')).toBe('complete');
		expect(getStepStatus(open, 'ticket')).toBe('current');
	});

	it('keeps the details when the ticket creation fails', () => {
		expect(
			reduce(
				ticketReady,
				{type: 'submit-started'},
				{type: 'submit-failed'}
			)
		).toEqual({...ticketReady, submitFailed: true});
	});

	it('keeps the error code of a refused ticket until the next try', () => {
		const failed = reduce(
			ticketReady,
			{type: 'submit-started'},
			{code: 'TOO_MANY_REQUESTS', type: 'submit-failed'}
		);

		expect(failed).toMatchObject({
			submitErrorCode: 'TOO_MANY_REQUESTS',
			submitFailed: true,
		});
		expect(
			reduce(failed, {type: 'submit-started'}).submitErrorCode
		).toBeUndefined();
	});

	it('starts a new request at the description with the same context', () => {
		expect(reduce(created, {type: 'restarted'})).toEqual({
			...createTicketWizardState('PRJCT-1'),
			environmentERC: 'ENV-1',
			step: 'describe',
			version: '2025.Q1.5',
		});
		expect(
			reduce(
				{...created, environmentType: 'production'},
				{type: 'restarted'}
			).environmentType
		).toBe('production');
	});
});
