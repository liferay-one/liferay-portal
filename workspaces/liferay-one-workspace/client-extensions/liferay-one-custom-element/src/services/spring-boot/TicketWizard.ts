/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import FetcherError from '~/services/fetcher/FetcherError';

import {OneSpringBootOAuth2} from './OAuth2Client';

import type {
	CreatedTicket,
	EngineerRequest,
	FixRequest,
	TicketAnalysisRequest,
	TicketAnalysisRun,
	TicketOptions,
	TicketProjectEligibility,
	TicketRequest,
} from '~/types/ticketWizard';

const ELIGIBILITY_TIMEOUT = 10000;

class TicketWizardOAuth2 extends OneSpringBootOAuth2 {
	askSupportEngineer(
		projectExternalReferenceCode: string,
		body: EngineerBody
	) {
		return this.post<CreatedTicket>(
			`/projects/${encodeURIComponent(projectExternalReferenceCode)}/support-engineer-requests`,
			body
		);
	}

	createTicket(projectExternalReferenceCode: string, body: TicketBody) {
		return this.post<CreatedTicket>(
			`/projects/${encodeURIComponent(projectExternalReferenceCode)}/tickets`,
			body
		);
	}

	getAnalysis(
		projectExternalReferenceCode: string,
		runId: string,
		signal?: AbortSignal
	) {
		return this.get<TicketAnalysisRun>(
			`/projects/${encodeURIComponent(projectExternalReferenceCode)}/analysis/${encodeURIComponent(runId)}`,
			{signal}
		);
	}

	getEligibility(projectExternalReferenceCode: string) {
		return this.get<TicketProjectEligibility>(
			`/projects/${encodeURIComponent(projectExternalReferenceCode)}/eligibility`,
			{signal: AbortSignal.timeout(ELIGIBILITY_TIMEOUT)}
		);
	}

	getOptions() {
		return this.get<Omit<TicketOptions, 'supportRegion'>>('/options');
	}

	requestFix(projectExternalReferenceCode: string, body: FixBody) {
		return this.post<CreatedTicket>(
			`/projects/${encodeURIComponent(projectExternalReferenceCode)}/fix-requests`,
			body
		);
	}

	startAnalysis(
		projectExternalReferenceCode: string,
		body: AnalysisBody,
		signal?: AbortSignal
	) {
		return this.post<TicketAnalysisRun>(
			`/projects/${encodeURIComponent(projectExternalReferenceCode)}/analysis`,
			body,
			{signal}
		);
	}

	stopAnalysis(projectExternalReferenceCode: string, runId: string) {
		return this.delete(
			`/projects/${encodeURIComponent(projectExternalReferenceCode)}/analysis/${encodeURIComponent(runId)}`
		);
	}
}

class AccountSupportInfoOAuth2 extends OneSpringBootOAuth2 {
	getSupportInfo(accountExternalReferenceCode: string) {
		return this.get<{supportLanguage?: string; supportRegion?: string}>(
			`/${encodeURIComponent(accountExternalReferenceCode)}/support-info`
		);
	}
}

type AnalysisBody = TicketAnalysisRequest & {language: string};

type EngineerBody = Pick<
	EngineerRequest,
	| 'componentKey'
	| 'description'
	| 'environmentExternalReferenceCode'
	| 'environmentType'
	| 'offeringKey'
	| 'requestId'
	| 'summary'
	| 'systemStatusKey'
	| 'version'
>;

type FixBody = Pick<
	FixRequest,
	| 'componentKey'
	| 'description'
	| 'environmentExternalReferenceCode'
	| 'environmentType'
	| 'issueKey'
	| 'offeringKey'
	| 'requestId'
	| 'systemStatusKey'
	| 'version'
>;

type TicketBody = Pick<
	TicketRequest,
	| 'answerRejected'
	| 'componentKey'
	| 'confirmedIssueKey'
	| 'description'
	| 'dismissedIssueKey'
	| 'environmentExternalReferenceCode'
	| 'environmentType'
	| 'offeringKey'
	| 'requestId'
	| 'summary'
	| 'systemStatusKey'
	| 'version'
>;

const AccountSupportInfo = new AccountSupportInfoOAuth2('/accounts');

const TicketWizard = new TicketWizardOAuth2('/ticket-wizard');

function toEngineerBody({
	componentKey,
	description,
	environmentExternalReferenceCode,
	environmentType,
	offeringKey,
	requestId,
	summary,
	systemStatusKey,
	version,
}: EngineerRequest): EngineerBody {
	return {
		componentKey,
		description,
		environmentExternalReferenceCode,
		environmentType,
		offeringKey,
		requestId,
		summary,
		systemStatusKey,
		version,
	};
}

function toFixBody({
	componentKey,
	description,
	environmentExternalReferenceCode,
	environmentType,
	issueKey,
	offeringKey,
	requestId,
	systemStatusKey,
	version,
}: FixRequest): FixBody {
	return {
		componentKey,
		description,
		environmentExternalReferenceCode,
		environmentType,
		issueKey,
		offeringKey,
		requestId,
		systemStatusKey,
		version,
	};
}

function toTicketBody({
	answerRejected,
	componentKey,
	confirmedIssueKey,
	description,
	dismissedIssueKey,
	environmentExternalReferenceCode,
	environmentType,
	offeringKey,
	requestId,
	summary,
	systemStatusKey,
	version,
}: TicketRequest): TicketBody {
	return {
		answerRejected,
		componentKey,
		confirmedIssueKey,
		description,
		dismissedIssueKey,
		environmentExternalReferenceCode,
		environmentType,
		offeringKey,
		requestId,
		summary,
		systemStatusKey,
		version,
	};
}

export async function askSupportEngineer(
	projectExternalReferenceCode: string,
	engineerRequest: EngineerRequest
): Promise<CreatedTicket> {
	const {description} = engineerRequest;

	if (!projectExternalReferenceCode || !description.trim()) {
		throw new Error('Unable to create a ticket without a description');
	}

	return TicketWizard.askSupportEngineer(
		projectExternalReferenceCode,
		toEngineerBody(engineerRequest)
	);
}

export async function createTicket(
	projectExternalReferenceCode: string,
	ticketRequest: TicketRequest
): Promise<CreatedTicket> {
	const {summary} = ticketRequest;

	if (!projectExternalReferenceCode || !summary) {
		throw new Error('Unable to create a ticket without a summary');
	}

	return TicketWizard.createTicket(
		projectExternalReferenceCode,
		toTicketBody(ticketRequest)
	);
}

export async function getProjectRefusalCode(
	projectExternalReferenceCode: string
): Promise<string> {
	const {eligible, reason} = await TicketWizard.getEligibility(
		projectExternalReferenceCode
	);

	return eligible ? '' : reason ?? '';
}

export async function getSupportRegion(
	accountExternalReferenceCode: string
): Promise<string> {
	const {supportRegion} = await AccountSupportInfo.getSupportInfo(
		accountExternalReferenceCode
	);

	return supportRegion ?? '';
}

export async function getTicketOptions(): Promise<TicketOptions> {
	return {...(await TicketWizard.getOptions()), supportRegion: ''};
}

export async function getTicketWizardErrorCode(
	error: unknown
): Promise<string> {
	let reason: unknown;

	try {
		reason = await error;
	}
	catch (rejection) {
		reason = rejection;
	}

	return reason instanceof FetcherError &&
		typeof reason.info?.detail === 'string'
		? reason.info.detail
		: '';
}

export async function requestFix(
	projectExternalReferenceCode: string,
	fixRequest: FixRequest
): Promise<CreatedTicket> {
	if (!projectExternalReferenceCode || !fixRequest.issueKey) {
		throw new Error('Unable to request a fix without a known issue');
	}

	return TicketWizard.requestFix(
		projectExternalReferenceCode,
		toFixBody(fixRequest)
	);
}

export default TicketWizard;
