/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import addTicketFiles from '~/pages/TicketWizard/utils/addTicketFiles';
import {
	getInitialTicketDetails,
	getSuggestedDetails,
} from '~/pages/TicketWizard/utils/ticketDetailsUtils';
import {
	EMPTY_TICKET_DRAFT,
	canOpenStep,
	createTicketWizardState,
	dropAnalysis,
	hasSolution,
	isSolutionOpen,
	openStep,
} from '~/pages/TicketWizard/utils/ticketWizardStateUtils';

import type {
	ContextVisit,
	TicketDraft,
	TicketWizardAction,
	TicketWizardState,
} from '~/pages/TicketWizard/utils/ticketWizardStateUtils';
import type {TicketAnalysis} from '~/types/ticketWizard';

function cancelAnalysis(state: TicketWizardState): TicketWizardState {
	return state.status === 'analyzing'
		? {...dropAnalysis(state), status: 'idle', step: 'describe'}
		: state;
}

function finishAnalysis(
	analysis: TicketAnalysis,
	state: TicketWizardState
): TicketWizardState {
	if (
		analysis.status === 'needs-details' ||
		analysis.status === 'needs-engineer'
	) {
		const canceledState = {...cancelAnalysis(state), analysis};

		return analysis.status === 'needs-engineer'
			? openExitFormFromDescription(canceledState)
			: canceledState;
	}

	const suggestion =
		analysis.status === 'suggested' ? analysis.suggestion : {};

	const finishedState: TicketWizardState = {
		...state,
		analysis,
		details: getInitialTicketDetails(state.description, suggestion),
		status: 'idle',
		suggestedDetails: getSuggestedDetails(suggestion),
	};

	return hasSolution(finishedState)
		? finishedState
		: openStep(finishedState, 'ticket');
}

function toContextVisit(state: TicketWizardState): ContextVisit {
	return {
		analysis: state.analysis,
		answerStatus: state.answerStatus,
		confirmedFiles: state.confirmedFiles,
		details: state.details,
		environmentERC: state.environmentERC,
		environmentType: state.environmentType,
		exitFormOpen: state.exitFormOpen,
		knownIssueStatus: state.knownIssueStatus,
		offeringKey: state.offeringKey,
		projectERC: state.projectERC,
		reachedSteps: state.reachedSteps,
		step: state.step,
		submitErrorCode: state.submitErrorCode,
		submitFailed: state.submitFailed,
		suggestedDetails: state.suggestedDetails,
		version: state.version,
	};
}

function restoreContextVisit(
	state: TicketWizardState,
	{canceled: _canceled, ...visit}: ContextVisit
): TicketWizardState {
	return {...state, ...visit, contextVisit: undefined};
}

function cancelContextChange(state: TicketWizardState): TicketWizardState {
	const {contextVisit} = state;

	if (!contextVisit) {
		return state;
	}

	if (contextVisit.projectERC !== state.projectERC) {
		return {...state, contextVisit: {...contextVisit, canceled: true}};
	}

	return restoreContextVisit(state, contextVisit);
}

function saveContextChange(state: TicketWizardState): TicketWizardState {
	const {contextVisit} = state;

	if (!contextVisit) {
		return state;
	}

	const savedState = {...state, contextVisit: undefined};

	if (contextVisit.projectERC !== state.projectERC) {
		return openStep(savedState, 'describe');
	}

	return openStep(
		{...savedState, exitFormOpen: contextVisit.exitFormOpen},
		canOpenStep(true, savedState, contextVisit.step)
			? contextVisit.step
			: 'describe'
	);
}

function startContextChange(state: TicketWizardState): TicketWizardState {
	const contextVisit = state.contextVisit
		? {...state.contextVisit, exitFormOpen: state.exitFormOpen}
		: toContextVisit(state);

	return openStep(
		{
			...state,
			contextVisit,
			exitDraft: {...state.exitDraft, fileProblems: []},
			exitFormOpen: false,
			submitErrorCode: undefined,
			submitFailed: false,
		},
		'context'
	);
}

function openExitFormFromDescription(
	state: TicketWizardState
): TicketWizardState {
	if (state.exitFormOpen) {
		return state;
	}

	const {details} = state.exitDraft;

	return {
		...state,
		exitDraft: {
			confirmedFiles: state.confirmedFiles,
			description: state.description,
			details: {
				...details,
				summary:
					details.summary ||
					getInitialTicketDetails(state.description).summary,
			},
			fileProblems: [],
			files: state.files,
		},
		exitFormOpen: true,
	};
}

function openTicketAfterDecision(state: TicketWizardState): TicketWizardState {
	return isSolutionOpen(state) ? state : openStep(state, 'ticket');
}

function reduceTicketDraft(
	draft: TicketDraft,
	action: TicketWizardAction
): TicketDraft | undefined {
	switch (action.type) {
		case 'description-changed':
			return {...draft, description: action.description};
		case 'detail-changed':
			return {
				...draft,
				details: {...draft.details, [action.detail]: action.value},
			};
		case 'file-removed':
			return {
				...draft,
				fileProblems: [],
				files: draft.files.filter((file) => file !== action.file),
			};
		case 'files-added':
			return {...draft, ...addTicketFiles(draft.files, action.files)};
		case 'files-confirmed':
			return {...draft, confirmedFiles: action.files};
		default:
			return undefined;
	}
}

export default function reduceTicketWizardState(
	state: TicketWizardState,
	action: TicketWizardAction
): TicketWizardState {
	const exitDraft = state.exitFormOpen
		? reduceTicketDraft(state.exitDraft, action)
		: undefined;

	if (exitDraft) {
		return {...state, exitDraft};
	}

	switch (action.type) {
		case 'analysis-canceled':
			return cancelAnalysis(state);
		case 'analysis-finished':
			return action.analysisId === state.analysisId &&
				state.status === 'analyzing'
				? finishAnalysis(action.analysis, state)
				: state;
		case 'analysis-stage-changed':
			return action.analysisId === state.analysisId
				? {...state, analysisStage: action.stage}
				: state;
		case 'analysis-started':
			return openStep(
				{
					...dropAnalysis(state),
					analysisId: action.analysisId,
					analysisStage: 'checking-liferay-documentation',
					status: 'analyzing',
				},
				'solution'
			);
		case 'answer-rejected':
			return openTicketAfterDecision({
				...state,
				answerStatus: 'rejected',
			});
		case 'answer-solved':
			return openStep({...state, outcome: 'solved'}, 'done');
		case 'description-changed':
			return {
				...(state.analysis?.status === 'needs-details' ||
				state.step === 'ticket'
					? state
					: dropAnalysis(state)),
				description: action.description,
			};
		case 'detail-changed':
			return {
				...state,
				details: {...state.details, [action.detail]: action.value},
				suggestedDetails: state.suggestedDetails.filter(
					(detail) => detail !== action.detail
				),
			};
		case 'context-change-canceled':
			return cancelContextChange(state);
		case 'context-change-saved':
			return saveContextChange(state);
		case 'context-change-started':
			return startContextChange(state);
		case 'environment-changed':
			return {
				...dropAnalysis(state),
				environmentERC: action.environmentERC,
				offeringKey: '',
				version: '',
			};
		case 'environment-type-changed':
			return {
				...dropAnalysis(state),
				environmentType: action.environmentType,
			};
		case 'file-removed':
			return {
				...state,
				fileProblems: [],
				files: state.files.filter((file) => file !== action.file),
			};
		case 'files-added':
			return {...state, ...addTicketFiles(state.files, action.files)};
		case 'files-confirmed':
			return {...state, confirmedFiles: action.files};
		case 'exit-form-toggled':
			return {
				...state,
				exitDraft: {...state.exitDraft, fileProblems: []},
				exitFormOpen: action.open,
				submitErrorCode: undefined,
				submitFailed: false,
			};
		case 'known-issue-decided':
			return openTicketAfterDecision({
				...state,
				knownIssueStatus: action.confirmed ? 'confirmed' : 'dismissed',
			});
		case 'offering-changed':
			return {...dropAnalysis(state), offeringKey: action.offeringKey};
		case 'project-changed': {
			const projectState = {
				...createTicketWizardState(action.projectERC),
				contextVisit: state.contextVisit,
				description: state.outcome ? '' : state.description,
				exitDraft: state.outcome ? EMPTY_TICKET_DRAFT : state.exitDraft,
				files: state.outcome ? [] : state.files,
			};

			const {contextVisit} = projectState;

			return contextVisit?.canceled &&
				contextVisit.projectERC === action.projectERC
				? restoreContextVisit(projectState, contextVisit)
				: projectState;
		}
		case 'restarted':
			return {
				...createTicketWizardState(state.projectERC),
				environmentERC: state.environmentERC,
				environmentType: state.environmentType,
				offeringKey: state.offeringKey,
				step: 'describe',
				version: state.version,
			};
		case 'step-opened':
			return openStep(
				action.step === 'context'
					? state
					: {...state, contextVisit: undefined},
				action.step
			);
		case 'submit-failed':
			return {
				...state,
				status: 'idle',
				submitErrorCode: action.code,
				submitFailed: true,
			};
		case 'submit-started':
			return {
				...cancelAnalysis(state),
				status: 'submitting',
				submitErrorCode: undefined,
				submitFailed: false,
			};
		case 'ticket-created':
			return openStep(
				{
					...state,
					contextVisit: undefined,
					exitDraft: EMPTY_TICKET_DRAFT,
					exitFormOpen: false,
					files:
						action.outcome === 'engineer-asked'
							? state.exitDraft.files
							: state.files,
					outcome: action.outcome,
					status: 'idle',
					ticket: action.ticket,
				},
				'done'
			);
		case 'version-changed':
			return {...dropAnalysis(state), version: action.version};
		default:
			return state;
	}
}
