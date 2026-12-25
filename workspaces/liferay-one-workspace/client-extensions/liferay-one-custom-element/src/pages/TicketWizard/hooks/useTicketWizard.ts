/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useEffect, useReducer, useRef} from 'react';
import getTicketContext from '~/pages/TicketWizard/utils/getTicketContext';
import reduceTicketWizardState from '~/pages/TicketWizard/utils/reduceTicketWizardState';
import {resolveTicketDetails} from '~/pages/TicketWizard/utils/ticketDetailsUtils';
import {
	hasUnconfirmedFiles,
	toAnalysisRequest,
	toEngineerRequest,
	toFixRequest,
	toTicketRequest,
} from '~/pages/TicketWizard/utils/ticketRequestUtils';
import {
	canOpenStep,
	createTicketWizardState,
	getSolution,
	hasSolution,
} from '~/pages/TicketWizard/utils/ticketWizardStateUtils';
import {analyzeTicketDescription} from '~/services/actions/TicketAnalysis';
import {
	askSupportEngineer,
	createTicket,
	getTicketWizardErrorCode,
	requestFix,
} from '~/services/spring-boot/TicketWizard';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';
import type {UserProject} from '~/pages/MyAccount/Projects/types';
import type {TicketDetail} from '~/pages/TicketWizard/utils/ticketDetailsUtils';
import type {TicketWizardStep} from '~/pages/TicketWizard/utils/ticketWizardStateUtils';
import type {
	CreatedTicket,
	EngineerRequest,
	EnvironmentType,
	FixRequest,
	TicketAnalysis,
	TicketOptions,
	TicketOutcome,
	TicketRequest,
} from '~/types/ticketWizard';

type UseTicketWizardOptions = {
	environments: ProjectEnvironment[];
	project?: UserProject;
	projectERC: string;
	ticketOptions: TicketOptions;
};

function createRequestId() {
	return crypto.randomUUID();
}

function getRequestSignature({
	files,
	...request
}: EngineerRequest | FixRequest | TicketRequest) {
	return JSON.stringify({...request, files: files.map(({name}) => name)});
}

export default function useTicketWizard({
	environments,
	project,
	projectERC,
	ticketOptions,
}: UseTicketWizardOptions) {
	const analysisAbortRef = useRef<AbortController>();

	const analysisIdRef = useRef(0);

	const engineerRequestIdRef = useRef<{id: string; signature: string}>();

	const fixRequestIdRef = useRef<{id: string; signature: string}>();

	const ticketRequestIdRef = useRef<{id: string; signature: string}>();

	const [state, dispatch] = useReducer(
		reduceTicketWizardState,
		projectERC,
		createTicketWizardState
	);

	if (state.projectERC !== projectERC) {
		dispatch({projectERC, type: 'project-changed'});
	}

	useEffect(() => {
		if (state.status !== 'analyzing') {
			analysisAbortRef.current?.abort();
		}
	}, [state.status]);

	useEffect(() => () => analysisAbortRef.current?.abort(), []);

	const context = getTicketContext({
		environmentERC: state.environmentERC,
		environmentType: state.environmentType,
		environments,
		offeringKey: state.offeringKey,
		offerings: ticketOptions.offerings,
		project,
		version: state.version,
	});

	const {askedDetails, details, emptyDetails} = resolveTicketDetails({
		context,
		details: state.details,
		systemStatuses: ticketOptions.systemStatuses,
	});

	const exit = resolveTicketDetails({
		context,
		details: state.exitDraft.details,
		systemStatuses: ticketOptions.systemStatuses,
	});

	const form = state.exitFormOpen ? state.exitDraft : state;

	const filesUnconfirmed = hasUnconfirmedFiles(form);

	const analyze = async () => {
		if (state.analysis?.status === 'suggested') {
			dispatch({
				step: hasSolution(state) ? 'solution' : 'ticket',
				type: 'step-opened',
			});

			return;
		}

		analysisAbortRef.current?.abort();

		const analysisAbort = new AbortController();

		analysisAbortRef.current = analysisAbort;

		analysisIdRef.current += 1;

		const analysisId = analysisIdRef.current;

		dispatch({analysisId, type: 'analysis-started'});

		let analysis: TicketAnalysis;

		try {
			analysis = await analyzeTicketDescription(
				projectERC,
				toAnalysisRequest(context, state.description),
				(stage) =>
					dispatch({
						analysisId,
						stage,
						type: 'analysis-stage-changed',
					}),
				analysisAbort.signal
			);
		}
		catch {
			analysis = {status: 'unavailable'};
		}

		if (analysisAbort.signal.aborted) {
			return;
		}

		dispatch({analysis, analysisId, type: 'analysis-finished'});
	};

	const send = async (
		outcome: TicketOutcome,
		request: () => Promise<CreatedTicket>
	) => {
		if (filesUnconfirmed) {
			return;
		}

		dispatch({type: 'submit-started'});

		try {
			const ticket = await request();

			dispatch({outcome, ticket, type: 'ticket-created'});
		}
		catch (error) {
			dispatch({
				code: await getTicketWizardErrorCode(error),
				type: 'submit-failed',
			});
		}
	};

	return {
		addFiles: (files: File[]) => dispatch({files, type: 'files-added'}),
		analyze,
		askEngineer: async () => {
			if (!exit.emptyDetails.length && state.status !== 'submitting') {
				const engineerRequest = toEngineerRequest(
					context,
					state.exitDraft,
					exit.details
				);

				const signature = getRequestSignature(engineerRequest);

				if (engineerRequestIdRef.current?.signature !== signature) {
					engineerRequestIdRef.current = {
						id: createRequestId(),
						signature,
					};
				}

				await send('engineer-asked', async () => {
					const ticket = await askSupportEngineer(projectERC, {
						...engineerRequest,
						requestId: engineerRequestIdRef.current?.id,
					});

					engineerRequestIdRef.current = undefined;

					return ticket;
				});
			}
		},
		askedDetails,
		canOpenStep: (step: TicketWizardStep) =>
			canOpenStep(context.complete, state, step),
		cancelAnalysis: () => dispatch({type: 'analysis-canceled'}),
		cancelContextChange: () => dispatch({type: 'context-change-canceled'}),
		changeDescription: (description: string) =>
			dispatch({description, type: 'description-changed'}),
		changeDetail: (detail: TicketDetail, value: string) =>
			dispatch({detail, type: 'detail-changed', value}),
		changeEnvironment: (environmentERC: string) =>
			dispatch({environmentERC, type: 'environment-changed'}),
		changeEnvironmentType: (environmentType: EnvironmentType | '') =>
			dispatch({environmentType, type: 'environment-type-changed'}),
		changeOffering: (offeringKey: string) =>
			dispatch({offeringKey, type: 'offering-changed'}),
		changeVersion: (version: string) =>
			dispatch({type: 'version-changed', version}),
		confirmFiles: (confirmed: boolean) =>
			dispatch({
				files: confirmed ? form.files : [],
				type: 'files-confirmed',
			}),
		context,
		decideKnownIssue: (confirmed: boolean) =>
			dispatch({confirmed, type: 'known-issue-decided'}),
		details,
		emptyDetails,
		exit,
		filesUnconfirmed,
		openStep: (step: TicketWizardStep) =>
			dispatch({step, type: 'step-opened'}),
		rejectAnswer: () => dispatch({type: 'answer-rejected'}),
		removeFile: (file: File) => dispatch({file, type: 'file-removed'}),
		requestFix: async () => {
			const {knownIssue} = getSolution(state);

			if (knownIssue && state.status === 'idle') {
				const fixRequest = toFixRequest(
					context,
					knownIssue,
					state,
					details
				);

				const signature = getRequestSignature(fixRequest);

				if (fixRequestIdRef.current?.signature !== signature) {
					fixRequestIdRef.current = {
						id: createRequestId(),
						signature,
					};
				}

				await send('fix-requested', async () => {
					const ticket = await requestFix(projectERC, {
						...fixRequest,
						requestId: fixRequestIdRef.current?.id,
					});

					fixRequestIdRef.current = undefined;

					return ticket;
				});
			}
		},
		restart: () => dispatch({type: 'restarted'}),
		saveContextChange: () => dispatch({type: 'context-change-saved'}),
		solve: () => dispatch({type: 'answer-solved'}),
		startContextChange: () => dispatch({type: 'context-change-started'}),
		state,
		submit: async () => {
			if (!emptyDetails.length && state.status === 'idle') {
				const ticketRequest = toTicketRequest(context, details, state);

				const signature = getRequestSignature(ticketRequest);

				if (ticketRequestIdRef.current?.signature !== signature) {
					ticketRequestIdRef.current = {
						id: createRequestId(),
						signature,
					};
				}

				await send('ticket-created', async () => {
					const ticket = await createTicket(projectERC, {
						...ticketRequest,
						requestId: ticketRequestIdRef.current?.id,
					});

					ticketRequestIdRef.current = undefined;

					return ticket;
				});
			}
		},
		toggleExitForm: (open: boolean) =>
			dispatch({open, type: 'exit-form-toggled'}),
	};
}
