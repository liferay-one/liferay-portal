/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {getSolution} from '~/pages/TicketWizard/utils/ticketWizardStateUtils';

import type {TicketContext} from '~/pages/TicketWizard/utils/getTicketContext';
import type {TicketDetails} from '~/pages/TicketWizard/utils/ticketDetailsUtils';
import type {
	TicketDraft,
	TicketWizardState,
} from '~/pages/TicketWizard/utils/ticketWizardStateUtils';
import type {
	EngineerRequest,
	FixRequest,
	KnownIssue,
	TicketAnalysisRequest,
	TicketRequest,
} from '~/types/ticketWizard';

export function hasUnconfirmedFiles({
	confirmedFiles,
	files,
}: Pick<TicketDraft, 'confirmedFiles' | 'files'>): boolean {
	return files.some((file) => !confirmedFiles.includes(file));
}

export function toAnalysisRequest(
	context: TicketContext,
	description: string
): TicketAnalysisRequest {
	return {
		description: description.trim(),
		environmentExternalReferenceCode:
			context.environment?.externalReferenceCode ?? '',
		...(context.environmentType && {
			environmentType: context.environmentType,
		}),
		offeringKey: context.offering?.key ?? '',
		version: context.version,
	};
}

export function toEngineerRequest(
	context: TicketContext,
	{description, files}: Pick<TicketDraft, 'description' | 'files'>,
	{componentKey, summary, systemStatusKey}: TicketDetails
): EngineerRequest {
	return {
		...toAnalysisRequest(context, description),
		componentKey,
		files,
		summary,
		systemStatusKey,
	};
}

export function toFixRequest(
	context: TicketContext,
	{key = '', title}: KnownIssue,
	state: TicketWizardState,
	{
		componentKey,
		systemStatusKey,
	}: Pick<TicketDetails, 'componentKey' | 'systemStatusKey'>
): FixRequest {
	return {
		...toAnalysisRequest(context, state.description),
		componentKey,
		files: state.files,
		issueKey: key,
		summary: title,
		systemStatusKey,
	};
}

export function toTicketRequest(
	context: TicketContext,
	details: TicketDetails,
	state: TicketWizardState
): TicketRequest {
	const {answer, knownIssue} = getSolution(state);

	const issueKey = knownIssue?.key ?? '';

	return {
		...toAnalysisRequest(context, state.description),
		...details,
		answerRejected: Boolean(answer) && state.answerStatus === 'rejected',
		confirmedIssueKey:
			state.knownIssueStatus === 'confirmed' ? issueKey : '',
		dismissedIssueKey:
			state.knownIssueStatus === 'dismissed' ? issueKey : '',
		files: state.files,
	};
}
