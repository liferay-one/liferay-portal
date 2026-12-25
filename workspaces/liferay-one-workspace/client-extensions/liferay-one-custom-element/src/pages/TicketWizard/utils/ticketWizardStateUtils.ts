/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {EMPTY_TICKET_DETAILS} from '~/pages/TicketWizard/utils/ticketDetailsUtils';

import type {TicketFileProblem} from '~/pages/TicketWizard/utils/addTicketFiles';
import type {
	TicketDetail,
	TicketDetails,
} from '~/pages/TicketWizard/utils/ticketDetailsUtils';
import type {
	CreatedTicket,
	EnvironmentType,
	KnownIssue,
	TicketAnalysis,
	TicketAnalysisStage,
	TicketAnswer,
	TicketOutcome,
} from '~/types/ticketWizard';

export const TICKET_WIZARD_STEPS = [
	'context',
	'describe',
	'solution',
	'ticket',
	'done',
] as const;

const OPENING_STEPS: TicketWizardStep[] = ['context', 'describe'];

const EXIT_FORM_STEPS: TicketWizardStep[] = ['context', 'ticket'];

export type TicketWizardStep = (typeof TICKET_WIZARD_STEPS)[number];

export type TicketWizardStepStatus =
	| 'complete'
	| 'current'
	| 'skipped'
	| 'upcoming';

export type TicketDraft = {
	confirmedFiles: File[];
	description: string;
	details: TicketDetails;
	fileProblems: TicketFileProblem[];
	files: File[];
};

export type ContextVisit = Pick<
	TicketWizardState,
	| 'analysis'
	| 'answerStatus'
	| 'confirmedFiles'
	| 'details'
	| 'environmentERC'
	| 'environmentType'
	| 'exitFormOpen'
	| 'knownIssueStatus'
	| 'offeringKey'
	| 'projectERC'
	| 'reachedSteps'
	| 'step'
	| 'submitErrorCode'
	| 'submitFailed'
	| 'suggestedDetails'
	| 'version'
> & {canceled?: boolean};

export type TicketWizardState = {
	analysis?: TicketAnalysis;
	analysisId: number;
	analysisStage: TicketAnalysisStage;
	answerStatus: 'open' | 'rejected';
	confirmedFiles: File[];
	contextVisit?: ContextVisit;
	description: string;
	details: TicketDetails;
	environmentERC: string;
	environmentType: EnvironmentType | '';
	exitDraft: TicketDraft;
	exitFormOpen: boolean;
	fileProblems: TicketFileProblem[];
	files: File[];
	knownIssueStatus: 'confirmed' | 'dismissed' | 'open';
	offeringKey: string;
	outcome?: TicketOutcome;
	projectERC: string;
	reachedSteps: TicketWizardStep[];
	status: 'analyzing' | 'idle' | 'submitting';
	step: TicketWizardStep;
	submitErrorCode?: string;
	submitFailed: boolean;
	suggestedDetails: TicketDetail[];
	ticket?: CreatedTicket;
	version: string;
};

export type TicketWizardAction =
	| {analysis: TicketAnalysis; analysisId: number; type: 'analysis-finished'}
	| {
			analysisId: number;
			stage: TicketAnalysisStage;
			type: 'analysis-stage-changed';
	  }
	| {analysisId: number; type: 'analysis-started'}
	| {confirmed: boolean; type: 'known-issue-decided'}
	| {type: 'context-change-canceled'}
	| {type: 'context-change-saved'}
	| {type: 'context-change-started'}
	| {description: string; type: 'description-changed'}
	| {detail: TicketDetail; type: 'detail-changed'; value: string}
	| {environmentERC: string; type: 'environment-changed'}
	| {environmentType: EnvironmentType | ''; type: 'environment-type-changed'}
	| {file: File; type: 'file-removed'}
	| {files: File[]; type: 'files-added'}
	| {files: File[]; type: 'files-confirmed'}
	| {offeringKey: string; type: 'offering-changed'}
	| {open: boolean; type: 'exit-form-toggled'}
	| {outcome: TicketOutcome; ticket: CreatedTicket; type: 'ticket-created'}
	| {projectERC: string; type: 'project-changed'}
	| {step: TicketWizardStep; type: 'step-opened'}
	| {type: 'analysis-canceled'}
	| {type: 'answer-rejected'}
	| {type: 'answer-solved'}
	| {type: 'restarted'}
	| {code?: string; type: 'submit-failed'}
	| {type: 'submit-started'}
	| {type: 'version-changed'; version: string};

export const EMPTY_TICKET_DRAFT: TicketDraft = {
	confirmedFiles: [],
	description: '',
	details: EMPTY_TICKET_DETAILS,
	fileProblems: [],
	files: [],
};

export function createTicketWizardState(projectERC: string): TicketWizardState {
	return {
		analysisId: 0,
		analysisStage: 'checking-liferay-documentation',
		answerStatus: 'open',
		confirmedFiles: [],
		description: '',
		details: EMPTY_TICKET_DETAILS,
		environmentERC: '',
		environmentType: '',
		exitDraft: EMPTY_TICKET_DRAFT,
		exitFormOpen: false,
		fileProblems: [],
		files: [],
		knownIssueStatus: 'open',
		offeringKey: '',
		projectERC,
		reachedSteps: OPENING_STEPS,
		status: 'idle',
		step: 'context',
		submitFailed: false,
		suggestedDetails: [],
		version: '',
	};
}

export function getSolution({analysis}: TicketWizardState): {
	answer?: TicketAnswer;
	knownIssue?: KnownIssue;
} {
	return analysis?.status === 'suggested'
		? {answer: analysis.answer, knownIssue: analysis.knownIssue}
		: {};
}

export function hasSolution(state: TicketWizardState): boolean {
	return Object.values(getSolution(state)).some(Boolean);
}

export function isSolutionOpen(state: TicketWizardState): boolean {
	const {answer, knownIssue} = getSolution(state);

	return (
		(Boolean(answer) && state.answerStatus === 'open') ||
		(Boolean(knownIssue) && state.knownIssueStatus === 'open')
	);
}

export function leavesSolution(
	decision: 'answer' | 'known-issue',
	state: TicketWizardState
): boolean {
	const {answer, knownIssue} = getSolution(state);

	return decision === 'answer'
		? !knownIssue || state.knownIssueStatus !== 'open'
		: !answer || state.answerStatus !== 'open';
}

export function canOpenStep(
	contextComplete: boolean,
	state: TicketWizardState,
	step: TicketWizardStep
): boolean {
	if (state.status !== 'idle' || state.step === 'done' || step === 'done') {
		return false;
	}

	if (step === 'context') {
		return true;
	}

	if (step === 'describe') {
		return contextComplete;
	}

	if (step === 'solution') {
		return contextComplete && hasSolution(state);
	}

	const analysisStatus = state.analysis?.status ?? 'needs-details';

	return (
		contextComplete &&
		!['needs-details', 'needs-engineer'].includes(analysisStatus) &&
		!isSolutionOpen(state)
	);
}

function hasFinishedWithTicket(state: TicketWizardState): boolean {
	return state.step === 'done' && Boolean(state.ticket);
}

export function getProgressSteps(state: TicketWizardState): TicketWizardStep[] {
	if (state.exitFormOpen) {
		return EXIT_FORM_STEPS;
	}

	if (!hasFinishedWithTicket(state)) {
		return state.reachedSteps;
	}

	if (state.outcome === 'engineer-asked') {
		return EXIT_FORM_STEPS;
	}

	return TICKET_WIZARD_STEPS.filter(
		(step) =>
			step === 'ticket' ||
			(step !== 'done' && state.reachedSteps.includes(step))
	);
}

export function getStepStatus(
	state: TicketWizardState,
	step: TicketWizardStep
): TicketWizardStepStatus {
	if (state.exitFormOpen) {
		return step === 'ticket' ? 'current' : 'complete';
	}

	if (
		step === state.step ||
		(step === 'ticket' && hasFinishedWithTicket(state))
	) {
		return 'current';
	}

	if (step === 'solution' && !hasSolution(state)) {
		return 'skipped';
	}

	if (
		TICKET_WIZARD_STEPS.indexOf(step) >
		TICKET_WIZARD_STEPS.indexOf(state.step)
	) {
		return 'upcoming';
	}

	if (step === 'ticket' && state.outcome !== 'ticket-created') {
		return 'skipped';
	}

	return 'complete';
}

export function dropAnalysis(state: TicketWizardState): TicketWizardState {
	return {
		...state,
		analysis: undefined,
		answerStatus: 'open',
		details: EMPTY_TICKET_DETAILS,
		knownIssueStatus: 'open',
		reachedSteps: OPENING_STEPS,
		submitErrorCode: undefined,
		submitFailed: false,
		suggestedDetails: [],
	};
}

export function openStep(
	state: TicketWizardState,
	step: TicketWizardStep
): TicketWizardState {
	return {
		...state,
		fileProblems: [],
		reachedSteps: TICKET_WIZARD_STEPS.filter(
			(wizardStep) =>
				wizardStep === step || state.reachedSteps.includes(wizardStep)
		),
		step,
	};
}
