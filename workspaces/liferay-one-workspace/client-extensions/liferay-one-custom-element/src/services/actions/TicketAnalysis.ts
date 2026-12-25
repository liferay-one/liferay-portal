/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Liferay} from '~/services/liferay/liferay';

import TicketWizard, {
	getTicketWizardErrorCode,
} from '../spring-boot/TicketWizard';

import type {
	TicketAnalysis,
	TicketAnalysisRequest,
	TicketAnalysisRun,
	TicketAnalysisStage,
} from '~/types/ticketWizard';

const ANALYSIS_POLL_INTERVAL = 1500;

const ANALYSIS_STAGES: TicketAnalysisStage[] = [
	'checking-liferay-documentation',
	'looking-for-known-issues',
	'preparing-your-ticket',
];

const ENGINEER_REASONS: string[] = [
	'critical',
	'human-requested',
	'liferay-action',
	'low-confidence',
];

function createAbortError() {
	return new DOMException('The analysis was canceled', 'AbortError');
}

function toTicketAnalysis(result?: TicketAnalysis): TicketAnalysis {
	switch (result?.status) {
		case 'needs-details':
			return {
				questions: Array.isArray(result.questions)
					? result.questions
					: [],
				status: 'needs-details',
			};
		case 'needs-engineer':
			return {
				reason: ENGINEER_REASONS.includes(result.reason)
					? result.reason
					: 'low-confidence',
				status: 'needs-engineer',
			};
		case 'suggested':
			return {...result, suggestion: result.suggestion ?? {}};
		default:
			return {status: 'unavailable'};
	}
}

function waitForNextPoll(signal?: AbortSignal) {
	return new Promise<void>((resolve, reject) => {
		if (signal?.aborted) {
			reject(createAbortError());

			return;
		}

		const timer = setTimeout(() => {
			signal?.removeEventListener('abort', onAbort);

			resolve();
		}, ANALYSIS_POLL_INTERVAL);

		function onAbort() {
			clearTimeout(timer);

			reject(createAbortError());
		}

		signal?.addEventListener('abort', onAbort, {once: true});
	});
}

async function analyzeWithBackend(
	projectExternalReferenceCode: string,
	request: TicketAnalysisRequest,
	onStageChange: (stage: TicketAnalysisStage) => void,
	signal?: AbortSignal
): Promise<TicketAnalysis> {
	let runId = '';

	const reportStage = ({stage}: TicketAnalysisRun) => {
		if (ANALYSIS_STAGES.includes(stage)) {
			onStageChange(stage);
		}
	};

	try {
		let run = await TicketWizard.startAnalysis(
			projectExternalReferenceCode,
			{...request, language: getAnalysisLanguage()},
			signal
		);

		runId = run.runId;

		reportStage(run);

		while (!run.done) {
			await waitForNextPoll(signal);

			run = await TicketWizard.getAnalysis(
				projectExternalReferenceCode,
				runId,
				signal
			);

			reportStage(run);
		}

		return toTicketAnalysis(run.result);
	}
	catch (error) {
		const errorCode = await getTicketWizardErrorCode(error);

		if (runId && errorCode !== 'ANALYSIS_NOT_FOUND') {
			TicketWizard.stopAnalysis(
				projectExternalReferenceCode,
				runId
			).catch(() => {});
		}

		if (signal?.aborted) {
			throw error;
		}

		return {status: 'unavailable'};
	}
}

export async function analyzeTicketDescription(
	projectExternalReferenceCode: string,
	request: TicketAnalysisRequest,
	onStageChange: (stage: TicketAnalysisStage) => void = () => {},
	signal?: AbortSignal
): Promise<TicketAnalysis> {
	if (!projectExternalReferenceCode) {
		return {status: 'unavailable'};
	}

	return analyzeWithBackend(
		projectExternalReferenceCode,
		request,
		onStageChange,
		signal
	);
}

export function getAnalysisLanguage(languageId?: string) {
	const pageLanguageId =
		languageId ||
		Liferay.ThemeDisplay?.getLanguageId?.() ||
		Liferay.ThemeDisplay?.getDefaultLanguageId?.() ||
		'en_US';

	return pageLanguageId.slice(0, 2).toLowerCase();
}
