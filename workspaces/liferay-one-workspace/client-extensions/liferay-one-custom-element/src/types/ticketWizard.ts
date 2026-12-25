/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

export type CreatedTicket = {
	hotfixKey?: string;
	summary: string;
	ticketId: string;
	warnings?: string[];
};

export type EngineerReason =
	| 'critical'
	| 'human-requested'
	| 'liferay-action'
	| 'low-confidence';

export type EngineerRequest = TicketAnalysisRequest & {
	componentKey?: string;
	files: File[];
	requestId?: string;
	summary: string;
	systemStatusKey?: string;
};

export type EnvironmentType = 'non-production' | 'production';

export type FixRequest = TicketAnalysisRequest & {
	componentKey?: string;
	files: File[];
	issueKey: string;
	requestId?: string;
	summary: string;
	systemStatusKey?: string;
};

export type KnownIssue = {
	fixStatus: 'available' | 'in-progress' | 'none';
	fixVersion?: string;
	includedInVersion?: string;
	key?: string;
	summary: string;
	title: string;
	url?: string;
};

export type TicketAnalysis =
	| {
			answer?: TicketAnswer;
			knownIssue?: KnownIssue;
			status: 'suggested';
			suggestion: TicketSuggestion;
	  }
	| {questions: string[]; status: 'needs-details'}
	| {reason: EngineerReason; status: 'needs-engineer'}
	| {status: 'unavailable'};

export type TicketAnalysisRequest = {
	description: string;
	environmentExternalReferenceCode: string;
	environmentType?: EnvironmentType;
	offeringKey: string;
	version: string;
};

export type TicketAnalysisRun = {
	done: boolean;
	result?: TicketAnalysis;
	runId: string;
	stage: TicketAnalysisStage;
};

export type TicketAnalysisStage =
	| 'checking-liferay-documentation'
	| 'looking-for-known-issues'
	| 'preparing-your-ticket';

export type TicketAnswer = {
	sources: {title: string; url: string}[];
	text: string;
};

export type TicketOffering = TicketOption & {
	components: TicketOption[];
	versionRequired: boolean;
};

export type TicketOption = {
	key: string;
	name: string;
};

export type TicketOptions = {
	offerings: TicketOffering[];
	supportRegion: string;
	systemStatuses: TicketOption[];
};

export type TicketOutcome =
	| 'engineer-asked'
	| 'fix-requested'
	| 'solved'
	| 'ticket-created';

export type TicketProjectEligibility = {
	eligible: boolean;
	reason?: string;
};

export type TicketRequest = TicketAnalysisRequest & {
	answerRejected: boolean;
	componentKey: string;
	confirmedIssueKey: string;
	dismissedIssueKey: string;
	files: File[];
	requestId?: string;
	summary: string;
	systemStatusKey: string;
};

export type TicketSuggestion = {
	componentKey?: string;
	summary?: string;
	systemStatusKey?: string;
};
