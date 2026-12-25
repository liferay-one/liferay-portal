/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import getFirstSentence from '~/pages/TicketWizard/utils/getFirstSentence';

import type {TicketContext} from '~/pages/TicketWizard/utils/getTicketContext';
import type {TicketOption, TicketSuggestion} from '~/types/ticketWizard';

const DRAFT_SUMMARY_MAXIMUM_LENGTH = 120;

export const SUMMARY_MAXIMUM_LENGTH = 255;

export const EMPTY_TICKET_DETAILS: TicketDetails = {
	componentKey: '',
	summary: '',
	systemStatusKey: '',
};

export type TicketDetail = 'componentKey' | 'summary' | 'systemStatusKey';

export type TicketDetails = Record<TicketDetail, string>;

type ResolveTicketDetailsOptions = {
	context: TicketContext;
	details: TicketDetails;
	systemStatuses: TicketOption[];
};

type ResolvedTicketDetails = {
	askedDetails: TicketDetail[];
	details: TicketDetails;
	emptyDetails: TicketDetail[];
};

function getOptionKey(key: string, options: TicketOption[]): string {
	return options.some((option) => option.key === key) ? key : '';
}

export function getInitialTicketDetails(
	description: string,
	suggestion: TicketSuggestion = {}
): TicketDetails {
	const suggestedSummary = (suggestion.summary ?? '')
		.trim()
		.slice(0, SUMMARY_MAXIMUM_LENGTH);

	return {
		componentKey: suggestion.componentKey ?? '',
		summary:
			suggestedSummary ||
			getFirstSentence(DRAFT_SUMMARY_MAXIMUM_LENGTH, description),
		systemStatusKey: suggestion.systemStatusKey ?? '',
	};
}

export function getSuggestedDetails(
	suggestion: TicketSuggestion
): TicketDetail[] {
	return (Object.keys(EMPTY_TICKET_DETAILS) as TicketDetail[]).filter(
		(detail) => suggestion[detail]?.trim()
	);
}

export function resolveTicketDetails({
	context,
	details,
	systemStatuses,
}: ResolveTicketDetailsOptions): ResolvedTicketDetails {
	const components = context.offering?.components ?? [];

	const askedDetails: TicketDetail[] = components.length
		? ['summary', 'componentKey', 'systemStatusKey']
		: ['summary', 'systemStatusKey'];

	const resolvedDetails: TicketDetails = {
		componentKey: getOptionKey(details.componentKey, components),
		summary: details.summary.trim(),
		systemStatusKey: getOptionKey(details.systemStatusKey, systemStatuses),
	};

	return {
		askedDetails,
		details: resolvedDetails,
		emptyDetails: askedDetails.filter((detail) => !resolvedDetails[detail]),
	};
}
