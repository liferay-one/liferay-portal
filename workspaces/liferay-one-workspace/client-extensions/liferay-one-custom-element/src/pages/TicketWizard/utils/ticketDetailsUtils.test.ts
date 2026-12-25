/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import {
	EMPTY_TICKET_DETAILS,
	SUMMARY_MAXIMUM_LENGTH,
	getInitialTicketDetails,
	getSuggestedDetails,
	resolveTicketDetails,
} from './ticketDetailsUtils';

import type {TicketContext} from './getTicketContext';

const context: TicketContext = {
	complete: true,
	environmentType: '',
	installedVersion: '2025.Q1.5',
	knownVersion: '2025.Q1.5',
	needsEnvironment: false,
	needsOffering: false,
	offering: {
		components: [{key: 'search', name: 'Search'}],
		key: 'DXP',
		name: 'Liferay Self-Hosted',
		versionRequired: true,
	},
	version: '2025.Q1.5',
};

const details = {
	componentKey: 'search',
	summary: 'Search fails',
	systemStatusKey: 'unstable',
};

const systemStatuses = [{key: 'unstable', name: 'Unstable'}];

describe('[MOD-TICKETWIZARD-TICKETDETAILSUTILS] ticketDetailsUtils', () => {
	describe('getInitialTicketDetails', () => {
		it('drafts the summary from the description', () => {
			expect(
				getInitialTicketDetails('Search fails. It shows an error.')
			).toEqual({...EMPTY_TICKET_DETAILS, summary: 'Search fails.'});
		});

		it('fills in the suggested details', () => {
			expect(getInitialTicketDetails('It fails.', details)).toEqual(
				details
			);
		});

		it('cuts a suggested summary to the maximum length', () => {
			expect(
				getInitialTicketDetails('It fails.', {
					summary: 'a'.repeat(300),
				}).summary
			).toHaveLength(SUMMARY_MAXIMUM_LENGTH);
		});
	});

	describe('getSuggestedDetails', () => {
		it('lists only the details that have a suggestion', () => {
			expect(
				getSuggestedDetails({
					componentKey: '',
					summary: 'Search fails',
					systemStatusKey: undefined,
				})
			).toEqual(['summary']);
		});
	});

	describe('resolveTicketDetails', () => {
		it('asks for the details that One does not have', () => {
			expect(
				resolveTicketDetails({
					context,
					details: {...EMPTY_TICKET_DETAILS, summary: ' Draft '},
					systemStatuses,
				})
			).toEqual({
				askedDetails: ['summary', 'componentKey', 'systemStatusKey'],
				details: {...EMPTY_TICKET_DETAILS, summary: 'Draft'},
				emptyDetails: ['componentKey', 'systemStatusKey'],
			});
		});

		it('does not ask for a component when the offering has none', () => {
			expect(
				resolveTicketDetails({
					context: {
						...context,
						offering: {
							components: [],
							key: 'SaaS',
							name: 'Liferay SaaS',
							versionRequired: false,
						},
					},
					details,
					systemStatuses,
				})
			).toEqual({
				askedDetails: ['summary', 'systemStatusKey'],
				details: {...details, componentKey: ''},
				emptyDetails: [],
			});
		});

		it('ignores a value that support does not accept', () => {
			expect(
				resolveTicketDetails({
					context,
					details: {
						...details,
						componentKey: 'unknown',
						systemStatusKey: 'unknown',
					},
					systemStatuses,
				}).emptyDetails
			).toEqual(['componentKey', 'systemStatusKey']);
		});
	});
});
