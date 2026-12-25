/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import {
	hasUnconfirmedFiles,
	toAnalysisRequest,
	toEngineerRequest,
	toFixRequest,
	toTicketRequest,
} from './ticketRequestUtils';
import {createTicketWizardState} from './ticketWizardStateUtils';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';

import type {TicketContext} from './getTicketContext';
import type {TicketWizardState} from './ticketWizardStateUtils';

const analysisRequest = {
	description: 'Search fails.',
	environmentExternalReferenceCode: 'ENV-1',
	offeringKey: 'DXP',
	version: '2025.Q1.5',
};

const context: TicketContext = {
	complete: true,
	environment: {externalReferenceCode: 'ENV-1'} as ProjectEnvironment,
	environmentType: '',
	installedVersion: '2025.Q1.5',
	knownVersion: '2025.Q1.5',
	needsEnvironment: false,
	needsOffering: false,
	offering: {
		components: [],
		key: 'DXP',
		name: 'Liferay Self-Hosted',
		versionRequired: true,
	},
	version: '2025.Q1.5',
};

const details = {
	componentKey: '',
	summary: 'Search fails',
	systemStatusKey: 'unstable',
};

const files = [new File(['log'], 'liferay.log')];

const knownIssue = {
	fixStatus: 'available',
	key: 'LPD-1',
	summary: 'Search fails',
	title: 'Search',
} as const;

const state: TicketWizardState = {
	...createTicketWizardState('PRJCT-1'),
	analysis: {
		answer: {sources: [], text: 'Compare the clocks.'},
		knownIssue,
		status: 'suggested',
		suggestion: {},
	},
	description: ' Search fails. ',
	files,
};

describe('[MOD-TICKETWIZARD-TICKETREQUESTUTILS] ticketRequestUtils', () => {
	it('joins the context and the description', () => {
		expect(toAnalysisRequest(context, ' Search fails. ')).toEqual(
			analysisRequest
		);
		expect(
			toAnalysisRequest(
				{...context, environment: undefined, offering: undefined},
				'Search fails.'
			)
		).toMatchObject({
			environmentExternalReferenceCode: '',
			offeringKey: '',
		});
	});

	it('adds the details and the files for the support engineer', () => {
		expect(toEngineerRequest(context, state, details)).toEqual({
			...analysisRequest,
			componentKey: '',
			files,
			summary: 'Search fails',
			systemStatusKey: 'unstable',
		});
	});

	it('finds files that the user did not confirm', () => {
		const otherFile = new File(['log'], 'other.log');

		expect(hasUnconfirmedFiles({...state, files: []})).toBe(false);
		expect(hasUnconfirmedFiles(state)).toBe(true);
		expect(hasUnconfirmedFiles({...state, confirmedFiles: files})).toBe(
			false
		);
		expect(
			hasUnconfirmedFiles({
				...state,
				confirmedFiles: files,
				files: [...files, otherFile],
			})
		).toBe(true);
	});

	it('adds the known issue and the details to a fix request', () => {
		expect(toFixRequest(context, knownIssue, state, details)).toEqual({
			...analysisRequest,
			componentKey: '',
			files,
			issueKey: 'LPD-1',
			summary: 'Search',
			systemStatusKey: 'unstable',
		});
		expect(
			toFixRequest(
				context,
				{...knownIssue, key: undefined},
				state,
				details
			).issueKey
		).toBe('');
	});

	it('adds the details without a decision of the user', () => {
		expect(toTicketRequest(context, details, state)).toEqual({
			...analysisRequest,
			...details,
			answerRejected: false,
			confirmedIssueKey: '',
			dismissedIssueKey: '',
			files,
		});
	});

	it('adds the decisions of the user', () => {
		expect(
			toTicketRequest(context, details, {
				...state,
				answerStatus: 'rejected',
				knownIssueStatus: 'confirmed',
			})
		).toMatchObject({
			answerRejected: true,
			confirmedIssueKey: 'LPD-1',
			dismissedIssueKey: '',
		});
		expect(
			toTicketRequest(context, details, {
				...state,
				knownIssueStatus: 'dismissed',
			})
		).toMatchObject({confirmedIssueKey: '', dismissedIssueKey: 'LPD-1'});
	});
});
