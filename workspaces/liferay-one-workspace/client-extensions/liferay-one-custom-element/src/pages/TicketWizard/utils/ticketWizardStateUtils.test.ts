/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import reduceTicketWizardState from './reduceTicketWizardState';
import {
	canOpenStep,
	createTicketWizardState,
	getProgressSteps,
	getSolution,
	getStepStatus,
	hasSolution,
	leavesSolution,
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

describe('[MOD-TICKETWIZARD-TICKETWIZARDSTATEUTILS] ticketWizardStateUtils', () => {
	describe('canOpenStep', () => {
		it('opens the description only with a complete context', () => {
			expect(canOpenStep(false, state, 'describe')).toBe(false);
			expect(canOpenStep(true, state, 'describe')).toBe(true);
			expect(canOpenStep(false, state, 'context')).toBe(true);
		});

		it('opens the solution only when there is one', () => {
			expect(canOpenStep(true, state, 'solution')).toBe(false);
			expect(canOpenStep(true, ticketReady, 'solution')).toBe(false);
			expect(canOpenStep(true, answered, 'solution')).toBe(true);
			expect(canOpenStep(false, answered, 'solution')).toBe(false);
		});

		it('opens the ticket only after an analysis that gives one', () => {
			expect(canOpenStep(true, state, 'ticket')).toBe(false);
			expect(canOpenStep(true, questioned, 'ticket')).toBe(false);
			expect(canOpenStep(true, ticketReady, 'ticket')).toBe(true);
		});

		it('opens the ticket only after the user decides on the solution', () => {
			expect(canOpenStep(true, answered, 'ticket')).toBe(false);
			expect(
				canOpenStep(
					true,
					reduce(answered, {type: 'answer-rejected'}),
					'ticket'
				)
			).toBe(true);
		});

		it('opens no step during a request and after the end', () => {
			expect(canOpenStep(true, analyzing, 'context')).toBe(false);
			expect(canOpenStep(true, created, 'context')).toBe(false);
			expect(canOpenStep(true, ticketReady, 'done')).toBe(false);
		});
	});

	describe('getSolution', () => {
		it('gives the answer and the known issue of the analysis', () => {
			expect(getSolution(bothFound)).toEqual({answer, knownIssue});
			expect(getSolution(state)).toEqual({});
			expect(hasSolution(answered)).toBe(true);
			expect(hasSolution(ticketReady)).toBe(false);
		});
	});

	describe('getStepStatus', () => {
		it('shows the steps before and after the current step', () => {
			expect(getStepStatus(answered, 'describe')).toBe('complete');
			expect(getStepStatus(answered, 'solution')).toBe('current');
			expect(getStepStatus(answered, 'ticket')).toBe('upcoming');
		});

		it('shows a step without content as skipped', () => {
			expect(getStepStatus(ticketReady, 'solution')).toBe('skipped');
			expect(
				getStepStatus(
					reduce(answered, {type: 'answer-solved'}),
					'ticket'
				)
			).toBe('skipped');
			expect(getStepStatus(created, 'ticket')).toBe('current');
		});
	});

	describe('getProgressSteps', () => {
		it('shows the steps that the user reached while the wizard is open', () => {
			expect(getProgressSteps(answered)).toEqual([
				'context',
				'describe',
				'solution',
			]);
		});

		it('ends on the ticket step when a ticket exists', () => {
			expect(getProgressSteps(created)).toEqual([
				'context',
				'describe',
				'solution',
				'ticket',
			]);
			expect(getStepStatus(created, 'solution')).toBe('skipped');

			const requested = reduce(bothFound, {
				outcome: 'fix-requested',
				ticket: {summary: 'Search', ticketId: 'HC-3'},
				type: 'ticket-created',
			});

			expect(getProgressSteps(requested)).toEqual([
				'context',
				'describe',
				'solution',
				'ticket',
			]);
			expect(getStepStatus(requested, 'solution')).toBe('complete');
		});

		it('keeps the done step when the answer solved the problem', () => {
			expect(
				getProgressSteps(reduce(answered, {type: 'answer-solved'}))
			).toEqual(['context', 'describe', 'solution', 'done']);
		});
	});

	describe('leavesSolution', () => {
		it('leaves the solution when no other decision is open', () => {
			expect(leavesSolution('answer', answered)).toBe(true);
			expect(leavesSolution('answer', bothFound)).toBe(false);
			expect(leavesSolution('known-issue', bothFound)).toBe(false);
			expect(
				leavesSolution(
					'known-issue',
					reduce(bothFound, {type: 'answer-rejected'})
				)
			).toBe(true);
		});
	});
});
