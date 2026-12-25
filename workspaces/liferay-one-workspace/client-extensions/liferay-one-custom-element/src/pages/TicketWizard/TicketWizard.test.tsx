/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, fireEvent, render, screen, within} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';
import {getTicketOptions} from '~/services/spring-boot/TicketWizard';

import TicketWizard from './TicketWizard';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';
import type {
	EngineerReason,
	KnownIssue,
	TicketAnalysis,
	TicketAnalysisRequest,
	TicketAnalysisStage,
	TicketAnswer,
	TicketOption,
	TicketOptions,
} from '~/types/ticketWizard';

const {fakeAnalysis, fakeService, useTicketWizardData} = vi.hoisted(() => {
	const CLOUD_COMPONENTS: TicketOption[] = [
		{key: 'backups', name: 'Backups'},
		{key: 'deployment', name: 'Deployment'},
		{key: 'networking', name: 'Networking'},
	];

	const DXP_COMPONENTS: TicketOption[] = [
		{key: 'commerce', name: 'Commerce'},
		{key: 'content', name: 'Content'},
		{key: 'login', name: 'Login'},
		{key: 'search', name: 'Search'},
		{key: 'upgrade', name: 'Upgrade'},
	];

	const ENGINEER_REASON_PATTERNS: [EngineerReason, RegExp][] = [
		['critical', /\b(down|outage)\b/i],
		['human-requested', /\btalk to (a|an) (human|person)\b/i],
		['liferay-action', /\brestore\b/i],
		['low-confidence', /low confidence/i],
	];

	const ANSWER: TicketAnswer = {
		sources: [
			{
				title: 'Liferay Learn: Clustering for High Availability',
				url: 'https://learn.liferay.com/',
			},
			{
				title: 'Liferay Learn: Troubleshooting',
				url: 'https://learn.liferay.com/',
			},
		],
		text: [
			'This looks like a session problem in a **cluster**.',
			'',
			'1. Make sure that every node uses the same session settings.',
			'2. Make sure that the load balancer keeps each user on one node, or enable session replication.',
			'3. Compare the clocks of all nodes. A difference can end sessions early.',
			'',
			'Run `date` on each node to compare the clocks.',
		].join('\n'),
	};

	const KNOWN_ISSUE: KnownIssue = {
		fixStatus: 'available',
		fixVersion: '2025.Q1.7',
		key: 'LPD-12345',
		summary:
			'Sessions end early when the clocks of the nodes in a cluster are different.',
		title: 'A Cluster Signs Out Users at Random',
		url: 'https://liferay.atlassian.net/browse/LPD-12345',
	};

	const OPTIONS: TicketOptions = {
		offerings: [
			{
				components: [],
				key: 'AI Hub',
				name: 'Liferay AI Hub',
				versionRequired: false,
			},
			{
				components: [],
				key: 'analytics',
				name: 'Liferay Analytics Cloud',
				versionRequired: false,
			},
			{
				components: DXP_COMPONENTS,
				key: 'cloud-native',
				name: 'Liferay Cloud Native',
				versionRequired: true,
			},
			{
				components: [...CLOUD_COMPONENTS, ...DXP_COMPONENTS],
				key: 'PaaS',
				name: 'Liferay PaaS',
				versionRequired: true,
			},
			{
				components: [...CLOUD_COMPONENTS, ...DXP_COMPONENTS],
				key: 'saas',
				name: 'Liferay SaaS',
				versionRequired: false,
			},
			{
				components: DXP_COMPONENTS,
				key: 'self-hosted',
				name: 'Liferay Self-Hosted',
				versionRequired: true,
			},
		],
		supportRegion: 'Spain',
		systemStatuses: [
			{key: 'completely-shutdown', name: 'Completely shutdown'},
			{
				key: 'severely-impacted',
				name: 'Severely impacted or inoperable',
			},
			{key: 'unstable', name: 'Unstable with periodic interruptions'},
			{
				key: 'limited-capabilities',
				name: 'Functioning with limited capabilities',
			},
			{
				key: 'fully-functional',
				name: 'Fully functional with observed errors',
			},
		],
	};

	const SENTENCE_PATTERN = /^.*?(?:[.!?](?=\s|$)|[。！？])/;

	const wait = () => new Promise((resolve) => setTimeout(resolve, 700));

	const normalizeKey = (key: string) =>
		key.toLowerCase().replace(/[^a-z0-9]+/g, '-');

	const getSolution = (
		text: string,
		version: string
	): {answer?: TicketAnswer; knownIssue?: KnownIssue} => {
		if (/exception|stack ?trace|\bbugs?\b/i.test(text)) {
			return {
				knownIssue:
					version === KNOWN_ISSUE.fixVersion
						? {...KNOWN_ISSUE, includedInVersion: version}
						: KNOWN_ISSUE,
			};
		}

		if (/\b(access|billing|invoice|licen[cs]e|renewal)\b/i.test(text)) {
			return {};
		}

		return {answer: ANSWER};
	};

	return {
		fakeAnalysis: {
			analyzeTicketDescription: async (
				projectERC: string,
				{description, offeringKey, version}: TicketAnalysisRequest,
				onStageChange: (stage: TicketAnalysisStage) => void = () => {}
			): Promise<TicketAnalysis> => {
				onStageChange('checking-liferay-documentation');

				await wait();

				if (!projectERC || /ai unavailable/i.test(description)) {
					return {status: 'unavailable'};
				}

				const text = description.trim();

				if (text.split(/\s+/).length < 6) {
					return {
						questions: [
							'What did you do before the problem occurred?',
							'What did you expect to occur?',
							'What message or behavior do you see?',
						],
						status: 'needs-details',
					};
				}

				const reason = ENGINEER_REASON_PATTERNS.find(([, pattern]) =>
					pattern.test(text)
				)?.[0];

				if (reason) {
					return {reason, status: 'needs-engineer'};
				}

				onStageChange('looking-for-known-issues');

				await wait();

				onStageChange('preparing-your-ticket');

				await wait();

				const components =
					OPTIONS.offerings.find(
						({key}) =>
							normalizeKey(key) === normalizeKey(offeringKey)
					)?.components ?? [];

				return {
					...getSolution(text, version),
					status: 'suggested',
					suggestion: {
						componentKey: components.find(({key}) =>
							text.toLowerCase().includes(key)
						)?.key,
						summary: text.match(SENTENCE_PATTERN)?.[0] ?? text,
						systemStatusKey: 'limited-capabilities',
					},
				};
			},
		},
		fakeService: {
			askSupportEngineer: vi.fn(
				async (_projectERC: string, {summary}: {summary: string}) => ({
					summary,
					ticketId: 'TW-2',
				})
			),
			createTicket: async (
				_projectERC: string,
				{summary}: {summary: string}
			) => ({summary, ticketId: 'TW-1'}),
			getTicketOptions: async () => OPTIONS,
			requestFix: vi.fn(
				async (
					_projectERC: string,
					{issueKey, summary}: {issueKey: string; summary: string}
				) => ({hotfixKey: issueKey, summary, ticketId: 'TW-3'})
			),
		},
		useTicketWizardData: vi.fn(),
	};
});

vi.mock('./hooks/useTicketWizardData', () => ({default: useTicketWizardData}));
vi.mock('~/context/PropertiesContext', () => ({
	useProperties: () => ({
		jiraFLSPortalURL: 'https://jira.example.com/first-line-support',
	}),
}));
vi.mock('~/hooks/useJiraTicketURL', () => ({
	default: (ticketId: string) => `https://jira.example.com/${ticketId}`,
}));
vi.mock('~/pages/BusinessEvents/hooks/useGetLiferayVersions', () => ({
	default: () => ({
		loading: false,
		productVersions: [{label: '2025.Q1.5', value: '1'}],
	}),
}));
vi.mock('~/services/actions/TicketAnalysis', () => fakeAnalysis);
vi.mock('~/services/spring-boot/TicketWizard', async (importOriginal) => ({
	...(await importOriginal<
		typeof import('~/services/spring-boot/TicketWizard')
	>()),
	...fakeService,
}));

const DESCRIPTION = 'The site signs out users at random since Monday.';

const FILES_CAPTION =
	'Files you added when describing your problem. Remove any you do not want to send, or add more.';

const FILES_HINT =
	'Check the box above to confirm that your files contain no personal data.';

const FIRST_LINE_SUPPORT_MESSAGE =
	'Your support partner handles the tickets of this project. Go to the First Line Support Portal (Opens in a new tab)';

const NO_ACTIVE_SUBSCRIPTION_MESSAGE =
	'This project has no active support subscription. Contact your Liferay representative.';

const PROJECT = {externalReferenceCode: 'PRJCT-1', id: 1, name: 'Project 1'};

const dxpEnvironment = {
	externalReferenceCode: 'ENV-1',
	name: 'Sample DXP',
	offering: 'On-Prem',
	productVersion: '',
	type: 'production',
} as ProjectEnvironment;

const saasEnvironment = {
	externalReferenceCode: 'ENV-2',
	name: 'Sample SaaS',
	offering: 'SaaS',
	productVersion: '',
	type: 'production',
} as ProjectEnvironment;

const otherSaasEnvironment = {
	externalReferenceCode: 'ENV-3',
	name: 'Other SaaS',
	offering: 'SaaS',
	productVersion: '',
	type: 'production',
} as ProjectEnvironment;

const OTHER_PROJECT = {
	externalReferenceCode: 'PRJCT-2',
	id: 2,
	name: 'Project 2',
};

async function mockData(overrides = {}) {
	useTicketWizardData.mockReturnValue({
		accountName: 'Sample Account',
		canCreateTicket: true,
		contact: 'Sample User, user@example.com',
		environments: [saasEnvironment],
		loading: false,
		project: PROJECT,
		projects: [PROJECT],
		retry: vi.fn(),
		ticketOptions: await getTicketOptions(),
		...overrides,
	});
}

function renderPage() {
	return render(
		<MemoryRouter initialEntries={['/ACCNT-1/project/PRJCT-1']}>
			<Routes>
				<Route
					element={<TicketWizard />}
					path="/:accountERC/project/:projectERC"
				/>
			</Routes>
		</MemoryRouter>
	);
}

async function clickButton(name: RegExp | string) {
	await act(async () => {
		fireEvent.click(screen.getByRole('button', {name}));
	});
}

async function clickConfirmation() {
	await act(async () => {
		fireEvent.click(
			screen.getByRole('checkbox', {
				name: /does not contain any personal/,
			})
		);
	});
}

function createRefusal(code: string) {
	const error = new FetcherError('Refused');

	error.info = {detail: code};

	return error;
}

async function findAnswer(description: string) {
	await clickButton('Next');

	fireEvent.change(
		screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'}),
		{target: {value: description}}
	);

	await clickButton('Find an Answer');
}

function fillSummary(summary: string) {
	fireEvent.change(screen.getByLabelText(/^Summary/), {
		target: {value: summary},
	});
}

async function finishAnalysis() {
	await act(() => vi.runAllTimersAsync());
}

async function analyze(description: string) {
	await findAnswer(description);

	await finishAnalysis();
}

function getStepNames() {
	return within(screen.getByRole('navigation', {name: 'Progress'}))
		.getAllByRole('button')
		.map((button) => button.getAttribute('aria-label'));
}

describe('[FLOW-TICKET-WIZARD] TicketWizard', () => {
	beforeEach(async () => {
		vi.useFakeTimers();

		await mockData();
	});

	afterEach(() => {
		vi.useRealTimers();
	});

	it('tells a customer who asks for a person that a support engineer continues', async () => {
		renderPage();

		await analyze('Our search page fails, we want to talk to a person.');

		expect(
			screen.getByText(
				'You asked for a support engineer. A support engineer continues from here.'
			)
		).toBeInTheDocument();
	});

	it('shows the support context that One has', async () => {
		renderPage();

		expect(
			screen.getByRole('heading', {
				level: 1,
				name: 'Get Help from Liferay Support',
			})
		).toBeInTheDocument();
		expect(screen.queryByText(/This page uses sample/)).toBeNull();
		expect(screen.getByLabelText('Account')).toHaveValue('Sample Account');
		expect(screen.getByLabelText('Project')).toHaveValue('PRJCT-1');
		expect(screen.getByLabelText('Environment')).toHaveValue('ENV-2');
		expect(screen.getByLabelText('Offering')).toHaveValue('Liferay SaaS');
		expect(screen.getByLabelText('Offering')).toHaveAttribute('readonly');
		expect(screen.getByLabelText('Liferay Version')).toHaveValue('');
		expect(screen.getByLabelText('Liferay Version')).toHaveAttribute(
			'readonly'
		);
		expect(
			screen.getByText('Sample User, user@example.com')
		).toBeInTheDocument();

		const context = within(
			screen.getByRole('group', {name: 'Your Support Context'})
		);

		expect(context.getByText('Liferay SaaS')).toBeInTheDocument();
		expect(context.getByText('Support Region: Spain')).toBeInTheDocument();
		expect(getStepNames()).toEqual(['Step 1: Context', 'Step 2: Describe']);
	});

	it('shows the five context fields in order, with no Cancel button', async () => {
		await mockData({
			environments: [{...saasEnvironment, productVersion: '2025.Q1.5'}],
		});

		renderPage();

		const section = screen.getByRole('region', {
			name: 'Your Support Context',
		});

		expect(
			Array.from(section.querySelectorAll('label'), (label) =>
				label.textContent?.trim()
			)
		).toEqual([
			'Account',
			'Project',
			'Environment',
			'Offering',
			'Liferay Version',
		]);
		expect(screen.getByLabelText('Liferay Version')).toHaveValue(
			'2025.Q1.5'
		);
		expect(screen.getByLabelText('Liferay Version')).toHaveAttribute(
			'readonly'
		);
		expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull();
	});

	it('shows no offering and no version before the user picks the environment', async () => {
		await mockData({environments: [saasEnvironment, dxpEnvironment]});

		renderPage();

		expect(screen.getByLabelText('Offering')).toHaveValue('');
		expect(screen.getByLabelText('Offering')).toHaveAttribute('readonly');
		expect(screen.getByLabelText('Liferay Version')).toHaveValue('');
		expect(screen.getByLabelText('Liferay Version')).toHaveAttribute(
			'readonly'
		);
		expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();
	});

	it('uses the wording of the design and the name One Liferay', async () => {
		await mockData({
			environments: [{...dxpEnvironment, productVersion: '2025.Q1.5'}],
		});

		renderPage();

		for (const text of [
			'Describe the problem and we will look for a solution. If you still need help, we will prepare a support ticket for you.',
			'These details come from your One Liferay account. Please make sure they match the project this request is about.',
			'From your One Liferay account.',
			'We use AI to analyze your request, and it can make mistakes. Please check any answer it gives before you act on it.',
		]) {
			expect(screen.getByText(text)).toBeInTheDocument();
		}

		await clickButton('Next');

		expect(
			screen.getByPlaceholderText(
				'Say what happened, what you expected, when it started, and who is affected.'
			)
		).toBeInTheDocument();

		for (const tip of [
			'Say what you saw, not what you think caused it.',
			'Say what you expected to happen instead.',
			'Say when it started and what changed: an upgrade, a deployment, a setting.',
			'Paste the exact error message or log lines. Do not paraphrase them.',
			'Say who is affected and how badly: one user, a team, all of production.',
			'Since the upgrade on Nov 28, the home page takes about 12 seconds on Production EU for all users. The log shows no errors and nothing else changed.',
		]) {
			expect(screen.getByText(tip)).toBeInTheDocument();
		}
	});

	it('keeps the support context in the header after the first step', async () => {
		renderPage();

		expect(
			screen.queryByRole('button', {name: 'Change: Your Support Context'})
		).toBeNull();

		await clickButton('Next');

		const context = within(
			screen.getByRole('group', {name: 'Your Support Context'})
		);

		expect(context.getByText('Sample Account')).toBeInTheDocument();
		expect(context.getByText('Project 1')).toBeInTheDocument();
		expect(context.queryByText('Liferay SaaS')).toBeNull();
		expect(context.getByText('Sample SaaS')).toBeInTheDocument();

		await clickButton('Change: Your Support Context');

		expect(screen.getByLabelText('Account')).toHaveValue('Sample Account');
		expect(
			screen.queryByRole('button', {name: 'Change: Your Support Context'})
		).toBeNull();
	});

	it('offers Cancel and Save Changes when Change reopens the context', async () => {
		renderPage();

		await clickButton('Next');
		await clickButton('Change: Your Support Context');

		expect(
			screen.getByText('Update the details for this request.')
		).toBeInTheDocument();
		expect(screen.getByRole('button', {name: 'Cancel'})).toBeEnabled();
		expect(
			screen.getByRole('button', {name: 'Save Changes'})
		).toBeEnabled();
		expect(screen.queryByRole('button', {name: 'Next'})).toBeNull();

		await clickButton('Save Changes');

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toBeInTheDocument();
	});

	it('returns to the results when the context did not change', async () => {
		renderPage();

		await analyze(DESCRIPTION);

		const heading = screen.getByRole('heading', {level: 2}).textContent;

		await clickButton('Change: Your Support Context');
		await clickButton('Save Changes');

		expect(screen.getByRole('heading', {level: 2})).toHaveTextContent(
			heading as string
		);
	});

	it('keeps the context and the results on Cancel', async () => {
		await mockData({environments: [saasEnvironment, otherSaasEnvironment]});

		renderPage();

		fireEvent.change(screen.getByLabelText('Environment'), {
			target: {value: 'ENV-2'},
		});

		await analyze(DESCRIPTION);

		const heading = screen.getByRole('heading', {level: 2}).textContent;

		await clickButton('Change: Your Support Context');

		fireEvent.change(screen.getByLabelText('Environment'), {
			target: {value: 'ENV-3'},
		});

		await clickButton('Cancel');

		expect(screen.getByRole('heading', {level: 2})).toHaveTextContent(
			heading as string
		);
		expect(
			within(
				screen.getByRole('group', {name: 'Your Support Context'})
			).getByText('Sample SaaS')
		).toBeInTheDocument();
	});

	it('continues from Describe after a saved change of the context', async () => {
		await mockData({environments: [saasEnvironment, otherSaasEnvironment]});

		renderPage();

		fireEvent.change(screen.getByLabelText('Environment'), {
			target: {value: 'ENV-2'},
		});

		await analyze(DESCRIPTION);

		await clickButton('Change: Your Support Context');

		fireEvent.change(screen.getByLabelText('Environment'), {
			target: {value: 'ENV-3'},
		});

		await clickButton('Save Changes');

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue(DESCRIPTION);
		expect(getStepNames()).toEqual([
			'Step 1: Context. Completed',
			'Step 2: Describe',
		]);
	});

	it('goes back to the first project on Cancel', async () => {
		await mockData({projects: [PROJECT, OTHER_PROJECT]});

		renderPage();

		await clickButton('Next');
		await clickButton('Change: Your Support Context');

		fireEvent.change(screen.getByLabelText('Project'), {
			target: {value: 'PRJCT-2'},
		});

		expect(screen.getByLabelText('Project')).toHaveValue('PRJCT-2');

		await clickButton('Cancel');

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toBeInTheDocument();

		await clickButton('Change: Your Support Context');

		expect(screen.getByLabelText('Project')).toHaveValue('PRJCT-1');
	});

	it('continues from Describe after a saved change of project', async () => {
		await mockData({projects: [PROJECT, OTHER_PROJECT]});

		renderPage();

		await analyze(DESCRIPTION);

		await clickButton('Change: Your Support Context');

		fireEvent.change(screen.getByLabelText('Project'), {
			target: {value: 'PRJCT-2'},
		});

		await clickButton('Save Changes');

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue(DESCRIPTION);
	});

	it('returns to the ticket form after a change from it', async () => {
		renderPage();

		await clickButton('Create a Ticket');

		fillSummary('Users are signed out');

		await clickButton('Change: Your Support Context');
		await clickButton('Cancel');

		expect(screen.getByLabelText(/^Summary/)).toHaveValue(
			'Users are signed out'
		);

		await clickButton('Change: Your Support Context');
		await clickButton('Save Changes');

		expect(screen.getByLabelText(/^Summary/)).toHaveValue(
			'Users are signed out'
		);
	});

	it('shows the support context in one row: account, project, version, environment', async () => {
		await mockData({
			environments: [{...dxpEnvironment, productVersion: '2024.Q1.1'}],
		});

		renderPage();

		await clickButton('Next');

		const context = within(
			screen.getByRole('group', {name: 'Your Support Context'})
		);

		expect(
			context.getAllByRole('term').map(({textContent}) => textContent)
		).toEqual(['Account', 'Project', 'Liferay Version', 'Environment']);
		expect(
			context
				.getAllByRole('definition')
				.map(({textContent}) => textContent)
		).toEqual(['Sample Account', 'Project 1', '2024.Q1.1', 'Sample DXP']);
		expect(context.queryByText('Offering')).toBeNull();
		expect(context.queryByText('Liferay Self-Hosted')).toBeNull();
		expect(
			context.getByRole('button', {name: 'Change: Your Support Context'})
		).toBeInTheDocument();
	});

	it('leaves out the context items that One does not know', async () => {
		renderPage();

		await clickButton('Next');

		const context = within(
			screen.getByRole('group', {name: 'Your Support Context'})
		);

		expect(
			context.getAllByRole('term').map(({textContent}) => textContent)
		).toEqual(['Account', 'Project', 'Environment']);
	});

	it('gives an answer that solves the problem without a ticket', async () => {
		renderPage();

		await findAnswer(DESCRIPTION);

		expect(
			screen.getByRole('heading', {name: 'What We Found'})
		).toHaveFocus();
		expect(screen.getByRole('status')).toHaveTextContent(
			'Checking Liferay Documentation'
		);

		await finishAnalysis();

		expect(screen.getByRole('status')).toHaveTextContent(
			'The results are ready.'
		);

		const answer = screen.getByRole('article', {name: 'Likely Answer'});

		expect(within(answer).getAllByRole('listitem').length).toBeGreaterThan(
			3
		);
		expect(
			within(answer).getByRole('link', {
				name: 'Liferay Learn: Troubleshooting (Opens in a new tab)',
			})
		).toHaveAttribute('href', 'https://learn.liferay.com/');

		await clickButton('This Solved It');

		expect(
			screen.getByRole('heading', {name: 'Glad That Helped'})
		).toBeInTheDocument();
		expect(getStepNames()).toEqual([
			'Step 1: Context. Completed',
			'Step 2: Describe. Completed',
			'Step 3: Solution. Completed',
			'Step 4: Done. Completed',
		]);

		await clickButton('Start Another Request');

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue('');
	});

	it('prepares and creates a ticket when the answer does not help', async () => {
		renderPage();

		await analyze(DESCRIPTION);

		await clickButton('Not Quite');

		expect(screen.getByRole('textbox', {name: /Summary/})).toHaveValue(
			DESCRIPTION
		);
		expect(screen.getByLabelText(/System Status/)).toHaveValue(
			'limited-capabilities'
		);
		expect(screen.getAllByText('Suggested')).toHaveLength(2);

		fireEvent.change(screen.getByRole('textbox', {name: /Summary/}), {
			target: {value: 'Users are signed out'},
		});

		expect(screen.getAllByText('Suggested')).toHaveLength(1);

		await clickButton('Create Ticket');

		expect(screen.getAllByText('This field is required.')).toHaveLength(1);
		expect(screen.getByLabelText(/Component/)).toHaveFocus();

		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});

		await clickButton('Create Ticket');

		expect(
			screen.getByRole('heading', {name: 'Ticket TW-1 Created'})
		).toBeInTheDocument();
		expect(screen.queryByText('Users are signed out')).toBeNull();
		expect(
			screen.getByRole('link', {name: /View Ticket TW-1/})
		).toHaveAttribute('href', 'https://jira.example.com/TW-1');
		expect(
			screen.queryByText('Your ticket is with Liferay Support.')
		).toBeNull();
		expect(getStepNames()).toEqual([
			'Step 1: Context. Completed',
			'Step 2: Describe. Completed',
			'Step 3: Solution. Completed',
			'Step 4: Ticket. Completed',
		]);
		expect(
			screen.getByRole('button', {name: 'Create a Ticket'})
		).toBeEnabled();
		expect(
			screen.queryByRole('button', {name: 'Change: Your Support Context'})
		).toBeNull();
	});

	it('shows the exit button at the last step, and a second ticket starts empty', async () => {
		renderPage();

		await analyze(DESCRIPTION);

		await clickButton('Not Quite');

		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});

		await clickButton('Create Ticket');

		expect(
			screen.getByRole('heading', {name: 'Ticket TW-1 Created'})
		).toBeInTheDocument();

		await clickButton('Create a Ticket');

		expect(screen.getByLabelText(/^Summary/)).toHaveValue('');
		expect(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			})
		).toHaveValue('');
		expect(
			screen.queryByRole('heading', {name: 'Ticket TW-1 Created'})
		).toBeNull();
		expect(
			screen.queryByRole('button', {name: 'Change: Your Support Context'})
		).toBeNull();

		await clickButton('Back');

		expect(
			screen.getByRole('heading', {name: 'Ticket TW-1 Created'})
		).toBeInTheDocument();
	});

	it('lets the user complete the description on the ticket step', async () => {
		renderPage();

		await analyze(DESCRIPTION);

		await clickButton('Not Quite');

		const steps = getStepNames();

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue(DESCRIPTION);
		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toBeRequired();
		expect(
			screen.getByText(
				/^Add anything that helps Support: steps to reproduce, the exact error, when it started\. The ticket also gets the account \(Sample Account\), .*the environment and system status below, what this assistant already checked\.$/
			)
		).toBeInTheDocument();

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: `${DESCRIPTION} It started on Monday.`}}
		);

		expect(getStepNames()).toEqual(steps);
		expect(screen.getByRole('textbox', {name: /Summary/})).toHaveValue(
			DESCRIPTION
		);
		expect(screen.getByLabelText(/System Status/)).toHaveValue(
			'limited-capabilities'
		);
		expect(screen.getAllByText('Suggested')).toHaveLength(2);

		await clickButton(/^Step 2: Describe/);

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue(`${DESCRIPTION} It started on Monday.`);
	});

	it('asks for the description when the user empties it on the ticket step', async () => {
		renderPage();

		await analyze(DESCRIPTION);

		await clickButton('Not Quite');

		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});
		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: '  '}}
		);

		await clickButton('Create Ticket');

		expect(screen.getAllByText('This field is required.')).toHaveLength(1);
		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveFocus();
		expect(
			screen.getByText(
				'Check the highlighted fields to create your ticket.'
			)
		).toBeInTheDocument();
		expect(screen.queryByText('Ticket TW-1 Created')).toBeNull();

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: 'Users are signed out at random.'}}
		);

		expect(
			screen.queryByText(
				'Check the highlighted fields to create your ticket.'
			)
		).toBeNull();

		await clickButton('Create Ticket');

		expect(screen.getByText('Ticket TW-1 Created')).toBeInTheDocument();
	});

	it('names what the ticket also gets without the assistant when AI is unavailable', async () => {
		await mockData({environments: [dxpEnvironment]});

		renderPage();

		fireEvent.change(screen.getByLabelText('Liferay Version'), {
			target: {value: '2025.Q1.5'},
		});

		await analyze('AI unavailable. The login page shows an error.');

		expect(
			screen.getByText(
				/^Add anything that helps Support: .* The ticket also gets the account \(Sample Account\), the offering \(.+\), the Liferay version \(2025\.Q1\.5\), the environment and system status below\.$/
			)
		).toBeInTheDocument();
	});

	it('requests the fix of a known issue', async () => {
		renderPage();

		await analyze('The log shows an exception after each sign in.');

		const issue = screen.getByRole('article', {name: 'Known Issue'});

		expect(
			within(issue).getByText('Fix Available in 2025.Q1.7')
		).toBeInTheDocument();
		expect(
			within(issue).getByRole('link', {
				name: /View LPD-12345 in Liferay Jira/,
			})
		).toHaveAttribute(
			'href',
			'https://liferay.atlassian.net/browse/LPD-12345'
		);
		expect(
			within(issue)
				.getAllByRole('button')
				.map(({textContent}) => textContent)
		).toEqual(['Back', 'This Is Not My Problem', 'Request the Fix']);

		await clickButton('Request the Fix');

		expect(
			screen.getByRole('heading', {name: 'Fix Requested'})
		).toBeInTheDocument();
		expect(
			screen.getByText(
				'We created TW-3 to request the fix for LPD-12345.'
			)
		).toBeInTheDocument();
		expect(
			screen.getByText(
				'We will notify you in One Liferay and on your ticket when the fix is ready.'
			)
		).toBeInTheDocument();
		expect(screen.queryByText(/We also requested a hotfix/)).toBeNull();
		expect(getStepNames()).toEqual([
			'Step 1: Context. Completed',
			'Step 2: Describe. Completed',
			'Step 3: Solution. Completed',
			'Step 4: Ticket. Completed',
		]);
		expect(
			screen.getByRole('button', {name: 'Create a Ticket'})
		).toBeEnabled();
	});

	it('opens the ticket when the known issue is not the problem', async () => {
		renderPage();

		await analyze('The log shows an exception after each sign in.');

		await clickButton('This Is Not My Problem');

		expect(
			screen.getByRole('heading', {name: 'Create a Ticket'})
		).toHaveFocus();
	});

	it('offers no fix request when the version already has the fix', async () => {
		await mockData({
			environments: [{...dxpEnvironment, productVersion: '2025.Q1.7'}],
		});

		renderPage();

		await analyze('The log shows an exception after each sign in.');

		expect(
			screen.queryByRole('button', {name: 'Request the Fix'})
		).toBeNull();

		await clickButton('I Still See the Problem');

		expect(
			screen.getByRole('heading', {name: 'Create a Ticket'})
		).toHaveFocus();
	});

	it('words the intro of the ticket form as drawn', async () => {
		renderPage();

		await analyze('We need a new license for our second server.');

		expect(
			screen.getByText(
				'We prepared these details based on your description. Please review them and correct anything that is not accurate.'
			)
		).toBeInTheDocument();
	});

	it('offers the exit path as Create a Ticket and says what it already has', async () => {
		renderPage();

		expect(
			screen.queryByRole('button', {name: 'Ask a Support Engineer'})
		).toBeNull();

		await clickButton('Create a Ticket');

		expect(
			screen.getByText(
				'We added your account, project, Liferay version and environment. Tell us about the problem and a support engineer will pick it up.'
			)
		).toBeInTheDocument();
		expect(
			screen.queryByRole('button', {name: 'Create a Ticket'})
		).toBeNull();
	});

	it('goes directly to the ticket when there is no solution', async () => {
		renderPage();

		await analyze('We need a new license for our second server.');

		expect(
			screen.getByText(
				'We did not find an answer or a known issue, so we prepared a ticket for you.'
			)
		).toBeInTheDocument();
		expect(getStepNames()).toEqual([
			'Step 1: Context. Completed',
			'Step 2: Describe. Completed',
			'Step 3: Solution. Skipped',
			'Step 4: Ticket',
		]);

		await clickButton('Step 2: Describe. Completed');

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue('We need a new license for our second server.');
	});

	it('asks for the version first and for the details when AI is unavailable', async () => {
		await mockData({environments: [dxpEnvironment]});

		renderPage();

		expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();

		fireEvent.change(screen.getByLabelText('Liferay Version'), {
			target: {value: '2025.Q1.5'},
		});

		await analyze('AI unavailable. The login page shows an error.');

		expect(
			screen.getByText(
				'AI suggestions are not available. Enter the missing details to create the ticket.'
			)
		).toBeInTheDocument();
		expect(screen.getByRole('textbox', {name: /Summary/})).toHaveValue(
			'AI unavailable.'
		);
		expect(screen.queryByText('Suggested')).toBeNull();

		await clickButton('Create Ticket');

		expect(screen.getAllByText('This field is required.')).toHaveLength(2);
		expect(
			screen.getByText(
				'Check the highlighted fields to create your ticket.'
			)
		).toBeInTheDocument();

		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});
		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'unstable'},
		});

		expect(
			screen.queryByText(
				'Check the highlighted fields to create your ticket.'
			)
		).toBeNull();

		await clickButton('Create Ticket');

		expect(screen.getByText('Ticket TW-1 Created')).toBeInTheDocument();
	});

	it('shows the questions and waits for a better description', async () => {
		renderPage();

		await analyze('It does not work');

		expect(
			screen.getByText('What message or behavior do you see?')
		).toBeInTheDocument();
		expect(
			screen.getByText('How to Describe Your Problem').closest('details')
		).not.toHaveAttribute('open');
		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue('It does not work');

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: DESCRIPTION}}
		);

		await clickButton('Find an Answer');

		await finishAnalysis();

		expect(
			screen.getByRole('article', {name: 'Likely Answer'})
		).toBeInTheDocument();
	});

	it('gives hints while the user writes', async () => {
		renderPage();

		await clickButton('Next');

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: 'The search page shows a very strange error.'}}
		);

		expect(screen.queryByText('Tips to Make This Clearer')).toBeNull();

		await finishAnalysis();

		expect(
			screen.getByText('Tips to Make This Clearer')
		).toBeInTheDocument();
		expect(
			screen.getByText('Paste the exact error message in quotes.')
		).toBeInTheDocument();
	});

	it('attaches files in the description and in the ticket', async () => {
		renderPage();

		await clickButton('Next');

		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{
				target: {
					files: [
						new File(['log'], 'liferay.log'),
						new File(['tool'], 'tool.exe'),
					],
				},
			}
		);

		fireEvent.paste(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{clipboardData: {files: [new File(['image'], 'image.png')]}}
		);

		const files = screen.getByRole('list', {name: 'Attachments'});

		expect(
			within(files)
				.getAllByRole('listitem')
				.map(({textContent}) => textContent)
		).toEqual(['liferay.log3 BRemove', 'image.png5 BRemove']);

		await clickButton('Remove: image.png');

		fireEvent.drop(screen.getByText('Drag and drop files here or'), {
			dataTransfer: {
				files: [new File(['tool'], 'setup.exe')],
				types: ['Files'],
			},
		});

		await finishAnalysis();

		expect(
			screen.getByText('setup.exe is not a supported file type.')
		).toBeInTheDocument();

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: 'We need a new license for our second server.'}}
		);

		expect(
			screen.getByRole('button', {name: 'Find an Answer'})
		).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'Find an Answer'})
		).toHaveAccessibleDescription(FILES_HINT);

		await clickConfirmation();

		expect(screen.queryByText(FILES_HINT)).toBeNull();

		await clickButton('Find an Answer');

		await finishAnalysis();

		expect(screen.getByText('liferay.log')).toBeInTheDocument();
		expect(screen.getByRole('checkbox')).toBeChecked();

		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{target: {files: [new File(['data'], 'thread-dump.txt')]}}
		);

		expect(screen.getByText('thread-dump.txt')).toBeInTheDocument();
		expect(screen.getByRole('checkbox')).not.toBeChecked();
		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).toHaveAccessibleDescription(FILES_HINT);

		await clickButton('Remove: thread-dump.txt');

		expect(screen.queryByText(FILES_HINT)).toBeNull();
		expect(screen.queryByText('thread-dump.txt')).toBeNull();
		expect(screen.getByText('liferay.log')).toBeInTheDocument();
		expect(screen.getByRole('checkbox')).toBeChecked();

		fireEvent.change(screen.getByRole('combobox', {name: /Component/}), {
			target: {value: 'commerce'},
		});

		await clickButton('Create Ticket');

		expect(screen.getByText('Ticket TW-1 Created')).toBeInTheDocument();
	});

	it('shows the attachments after the description and before the tips', async () => {
		renderPage();

		await clickButton('Next');

		const description = screen.getByRole('textbox', {
			name: 'What Seems to Be the Problem?',
		});
		const attachments = screen.getByRole('group', {name: /Attachments/});
		const tips = screen.getByText('How to Describe Your Problem');

		expect(
			description.compareDocumentPosition(attachments) &
				Node.DOCUMENT_POSITION_FOLLOWING
		).toBeTruthy();
		expect(
			attachments.compareDocumentPosition(tips) &
				Node.DOCUMENT_POSITION_FOLLOWING
		).toBeTruthy();

		expect(within(attachments).getByText('Optional')).toBeInTheDocument();
		expect(
			within(attachments).getByText('Drag and drop files here or')
		).toBeInTheDocument();
		expect(
			within(attachments).getByRole('button', {name: 'Select Files'})
		).toBeInTheDocument();
		expect(
			within(attachments).getByText(
				'Logs, screenshots, HAR files or thread dumps. Up to 10 files, 25 MB each.'
			)
		).toBeInTheDocument();

		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{target: {files: [new File(['log'], 'liferay.log')]}}
		);

		const files = within(attachments).getByRole('list', {
			name: 'Attachments',
		});

		expect(within(files).getByText('liferay.log')).toBeInTheDocument();
		expect(within(files).getByText('3 B')).toBeInTheDocument();
		expect(
			within(files).getByRole('button', {name: 'Remove: liferay.log'})
		).toHaveTextContent('Remove');
		expect(
			attachments.compareDocumentPosition(screen.getByRole('checkbox')) &
				Node.DOCUMENT_POSITION_CONTAINED_BY
		).toBeTruthy();
	});

	it('reminds the user of the files from the description on the ticket step', async () => {
		renderPage();

		await clickButton('Next');

		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{target: {files: [new File(['log'], 'liferay.log')]}}
		);

		expect(screen.queryByText(FILES_CAPTION)).toBeNull();

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: 'We need a new license for our second server.'}}
		);

		await clickConfirmation();

		await clickButton('Find an Answer');

		await finishAnalysis();

		expect(screen.getByText(FILES_CAPTION)).toBeInTheDocument();
		expect(screen.getByText('liferay.log')).toBeInTheDocument();

		await clickButton('Remove: liferay.log');

		expect(screen.queryByText(FILES_CAPTION)).toBeNull();
	});

	it('asks for the confirmation only when there is a file', async () => {
		renderPage();

		await clickButton('Next');

		expect(screen.queryByRole('checkbox')).toBeNull();

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: DESCRIPTION}}
		);
		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{target: {files: [new File(['log'], 'liferay.log')]}}
		);

		expect(
			screen.getByRole('button', {name: 'Find an Answer'})
		).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'Find an Answer'})
		).toHaveAccessibleDescription(FILES_HINT);

		await clickButton('Create a Ticket');

		expect(screen.queryByRole('checkbox')).toBeNull();

		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{target: {files: [new File(['data'], 'thread-dump.txt')]}}
		);

		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).toHaveAccessibleDescription(FILES_HINT);
		expect(screen.queryByText(FILES_CAPTION)).toBeNull();

		await clickConfirmation();

		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).toBeEnabled();
		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).not.toHaveAccessibleDescription();

		await clickButton('Back');

		expect(
			screen.getByRole('button', {name: 'Find an Answer'})
		).toBeDisabled();

		await clickButton('Remove: liferay.log');

		expect(screen.queryByRole('checkbox')).toBeNull();
		expect(
			screen.getByRole('button', {name: 'Find an Answer'})
		).toBeEnabled();
	});

	it('asks for the confirmation of a later file before the fix request', async () => {
		renderPage();

		await analyze('The log shows an exception after each sign in.');

		expect(screen.queryByRole('checkbox')).toBeNull();

		await clickButton('This Is Not My Problem');

		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{target: {files: [new File(['log'], 'liferay.log')]}}
		);

		await clickButton('Back');

		expect(
			screen.getByRole('button', {name: 'Request the Fix'})
		).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'Request the Fix'})
		).toHaveAccessibleDescription(FILES_HINT);

		await clickConfirmation();

		expect(screen.queryByText(FILES_HINT)).toBeNull();

		await clickButton('Request the Fix');

		expect(
			screen.getByRole('heading', {name: 'Fix Requested'})
		).toBeInTheDocument();
	});

	it('sends an urgent problem to a support engineer', async () => {
		renderPage();

		await analyze('Our production site is down since this morning.');

		expect(
			screen.getByText(
				'This problem is urgent. A support engineer must look at it now.'
			)
		).toBeInTheDocument();
		expect(screen.getByLabelText(/^Summary/)).toHaveValue(
			'Our production site is down since this morning.'
		);
		expect(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			})
		).toHaveValue('Our production site is down since this morning.');

		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});
		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'severely-impacted'},
		});

		await clickButton('Create Ticket');

		expect(screen.getByText('Ticket TW-2 Created')).toBeInTheDocument();
	});

	it('asks for the component and the system status before it creates a support engineer ticket', async () => {
		renderPage();

		await analyze('Our production site is down since this morning.');

		expect(screen.getByLabelText(/Component/)).toHaveValue('');
		expect(screen.getByLabelText(/System Status/)).toHaveValue('');

		await clickButton('Create Ticket');

		expect(screen.getAllByText('This field is required.')).toHaveLength(2);
		expect(
			screen.getByText(
				'Check the highlighted fields to create your ticket.'
			)
		).toBeInTheDocument();
		expect(screen.getByLabelText(/Component/)).toHaveFocus();
		expect(screen.queryByText('Ticket TW-2 Created')).toBeNull();

		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});

		expect(screen.getAllByText('This field is required.')).toHaveLength(1);

		await clickButton('Create Ticket');

		expect(screen.getByLabelText(/System Status/)).toHaveFocus();
		expect(screen.queryByText('Ticket TW-2 Created')).toBeNull();

		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'severely-impacted'},
		});

		expect(screen.queryByText('This field is required.')).toBeNull();
		expect(
			screen.queryByText(
				'Check the highlighted fields to create your ticket.'
			)
		).toBeNull();

		await clickButton('Create Ticket');

		expect(screen.getByText('Ticket TW-2 Created')).toBeInTheDocument();
	});

	it('asks only for the system status when the offering has no components', async () => {
		await mockData({
			environments: [{...saasEnvironment, offering: 'AI Hub'}],
		});

		renderPage();

		await clickButton('Create a Ticket');

		expect(screen.queryByLabelText(/Component/)).toBeNull();
		expect(screen.getByLabelText(/System Status/)).toHaveValue('');
	});

	it('keeps what the user entered when the user leaves the exit form and comes back', async () => {
		renderPage();

		await clickButton('Create a Ticket');

		fillSummary('Users are signed out');
		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'search'},
		});
		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'unstable'},
		});

		await clickButton('Back');
		await clickButton('Create a Ticket');

		expect(screen.getByLabelText(/^Summary/)).toHaveValue(
			'Users are signed out'
		);
		expect(screen.getByLabelText(/Component/)).toHaveValue('search');
		expect(screen.getByLabelText(/System Status/)).toHaveValue('unstable');
	});

	it('opens the ticket form empty from the header and returns to the step before', async () => {
		renderPage();

		await clickButton('Next');

		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: DESCRIPTION}}
		);
		fireEvent.change(
			screen.getByLabelText('Attachments', {selector: 'input'}),
			{target: {files: [new File(['log'], 'liferay.log')]}}
		);

		await clickButton('Create a Ticket');

		expect(
			screen.getByRole('heading', {name: 'Create a Ticket'})
		).toHaveFocus();
		expect(getStepNames()).toEqual([
			'Step 1: Context. Completed',
			'Step 2: Ticket',
		]);
		expect(screen.getByLabelText(/^Summary/)).toHaveValue('');
		expect(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			})
		).toHaveValue('');
		expect(screen.getByLabelText(/Component/)).toHaveValue('');
		expect(screen.getByLabelText(/System Status/)).toHaveValue('');
		expect(screen.queryByText('Suggested')).toBeNull();
		expect(screen.queryByText('liferay.log')).toBeNull();
		expect(screen.queryByRole('checkbox')).toBeNull();
		expect(
			screen.queryByRole('button', {name: 'Create a Ticket'})
		).toBeNull();
		expect(
			screen.getByRole('group', {name: 'Your Support Context'})
		).toBeInTheDocument();

		await clickButton('Back');

		expect(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			})
		).toHaveValue(DESCRIPTION);
		expect(screen.getByText('liferay.log')).toBeInTheDocument();
		expect(
			screen.getByRole('button', {name: 'Create a Ticket'})
		).toBeInTheDocument();
	});

	it('asks for the summary and the description on the exit form', async () => {
		renderPage();

		await clickButton('Create a Ticket');

		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});
		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'unstable'},
		});

		await clickButton('Create Ticket');

		expect(screen.getAllByText('This field is required.')).toHaveLength(2);
		expect(screen.getByLabelText(/^Summary/)).toHaveFocus();

		fillSummary('Users are signed out');

		await clickButton('Create Ticket');

		expect(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			})
		).toHaveFocus();
	});

	it('sends the exit form as a support engineer request and shows the created ticket', async () => {
		fakeService.askSupportEngineer.mockClear();

		renderPage();

		await clickButton('Create a Ticket');

		fillSummary('Users are signed out');
		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: DESCRIPTION}}
		);
		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});
		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'unstable'},
		});

		await clickButton('Create Ticket');

		expect(
			screen.getByRole('heading', {name: 'Ticket TW-2 Created'})
		).toBeInTheDocument();
		expect(getStepNames()).toEqual([
			'Step 1: Context. Completed',
			'Step 2: Ticket. Completed',
		]);
		expect(
			screen.getByRole('button', {name: 'Create a Ticket'})
		).toBeInTheDocument();
		expect(fakeService.askSupportEngineer).toHaveBeenCalledWith(
			'PRJCT-1',
			expect.objectContaining({
				componentKey: 'login',
				description: DESCRIPTION,
				summary: 'Users are signed out',
				systemStatusKey: 'unstable',
			})
		);
	});

	it('disables the exit form while the context is not complete', async () => {
		await mockData({environments: []});

		renderPage();

		await clickButton('Create a Ticket');

		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'Create Ticket'})
		).toHaveAccessibleDescription(
			'Complete the support context before you create the ticket.'
		);
	});

	it('stops the analysis when the user goes back', async () => {
		renderPage();

		await findAnswer(DESCRIPTION);

		await clickButton('Back');

		await finishAnalysis();

		expect(
			screen.getByRole('textbox', {name: 'What Seems to Be the Problem?'})
		).toHaveValue(DESCRIPTION);
		expect(screen.queryByRole('article')).toBeNull();
	});

	it('lets the user correct the version that One has', async () => {
		await mockData({
			environments: [{...dxpEnvironment, productVersion: '2024.Q1.1'}],
		});

		renderPage();

		expect(screen.getByLabelText('Liferay Version')).toHaveAttribute(
			'readonly'
		);

		await clickButton('Change: Liferay Version');

		fireEvent.change(screen.getByLabelText('Liferay Version'), {
			target: {value: '2025.Q1.5'},
		});

		expect(
			within(
				screen.getByRole('group', {name: 'Your Support Context'})
			).getByText('2025.Q1.5')
		).toBeInTheDocument();
	});

	it('asks for the environment when the project has several', async () => {
		await mockData({environments: [dxpEnvironment, saasEnvironment]});

		renderPage();

		expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();
		expect(
			screen.getByText('Complete the information above to continue.')
		).toBeInTheDocument();

		fireEvent.change(screen.getByLabelText('Environment'), {
			target: {value: 'ENV-2'},
		});

		expect(screen.getByRole('button', {name: 'Next'})).toBeEnabled();
	});

	it('asks for the offering and the type of environment when the project has no environments', async () => {
		await mockData({environments: []});

		renderPage();

		expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();
		expect(
			within(screen.getByLabelText('Environment'))
				.getAllByRole('option')
				.map((option) => option.textContent)
		).toEqual(['Select the Option', 'Production', 'Non-Production']);

		fireEvent.change(screen.getByLabelText('Offering'), {
			target: {value: 'saas'},
		});

		expect(screen.getByRole('button', {name: 'Next'})).toBeDisabled();

		fireEvent.change(screen.getByLabelText('Environment'), {
			target: {value: 'non-production'},
		});

		expect(screen.getByRole('button', {name: 'Next'})).toBeEnabled();
	});

	it('sends the type of environment of a project without environments', async () => {
		fakeService.askSupportEngineer.mockClear();
		await mockData({environments: []});

		renderPage();

		fireEvent.change(screen.getByLabelText('Offering'), {
			target: {value: 'saas'},
		});
		fireEvent.change(screen.getByLabelText('Environment'), {
			target: {value: 'non-production'},
		});

		await clickButton('Next');
		await clickButton('Create a Ticket');

		expect(
			within(
				screen.getByRole('group', {name: 'Your Support Context'})
			).getByText('Non-Production')
		).toBeInTheDocument();

		fillSummary('Users are signed out');
		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: DESCRIPTION}}
		);
		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});
		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'unstable'},
		});

		await clickButton('Create Ticket');

		expect(fakeService.askSupportEngineer).toHaveBeenCalledWith(
			'PRJCT-1',
			expect.objectContaining({
				environmentExternalReferenceCode: '',
				environmentType: 'non-production',
				offeringKey: 'saas',
			})
		);
	});

	it.each([
		['FIRST_LINE_SUPPORT', FIRST_LINE_SUPPORT_MESSAGE],
		['NO_ACTIVE_SUBSCRIPTION', NO_ACTIVE_SUBSCRIPTION_MESSAGE],
	])(
		'says why a project cannot use the wizard and stops there: %s',
		async (projectRefusalCode, message) => {
			await mockData({projectRefusalCode});

			renderPage();

			const project = screen.getByLabelText('Project');

			expect(project).toBeInvalid();
			expect(project).toHaveAccessibleDescription(message);
			expect(screen.getByRole('alert')).toHaveTextContent(message);

			const next = screen.getByRole('button', {name: 'Next'});

			expect(next).toBeDisabled();
			expect(next).toHaveAccessibleDescription(message);

			expect(
				screen.getByRole('button', {name: 'Create a Ticket'})
			).toBeDisabled();
			expect(
				screen.getByRole('button', {name: 'Step 2: Describe'})
			).toBeDisabled();
		}
	);

	it('does not ask for more details of a project that cannot use the wizard', async () => {
		await mockData({
			environments: [],
			projectRefusalCode: 'NO_ACTIVE_SUBSCRIPTION',
		});

		renderPage();

		expect(
			screen.queryByText('Complete the information above to continue.')
		).toBeNull();
	});

	it('waits for the check of the project', async () => {
		await mockData({checkingProject: true});

		renderPage();

		const next = screen.getByRole('button', {name: 'Next'});

		expect(next).toBeDisabled();
		expect(next).toHaveAttribute('aria-busy', 'true');
		expect(
			screen.getByRole('button', {name: 'Create a Ticket'})
		).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'Step 2: Describe'})
		).toBeDisabled();
		expect(screen.queryByRole('alert')).toBeNull();
	});

	it('checks the project that the customer picks', async () => {
		await mockData({projects: [PROJECT, OTHER_PROJECT]});

		const data = useTicketWizardData();

		useTicketWizardData.mockImplementation((projectERC: string) => ({
			...data,
			projectRefusalCode:
				projectERC === 'PRJCT-2' ? 'NO_ACTIVE_SUBSCRIPTION' : undefined,
		}));

		renderPage();

		await clickButton('Next');
		await clickButton('Change: Your Support Context');

		fireEvent.change(screen.getByLabelText('Project'), {
			target: {value: 'PRJCT-2'},
		});

		expect(screen.getByRole('alert')).toHaveTextContent(
			NO_ACTIVE_SUBSCRIPTION_MESSAGE
		);
		expect(
			screen.getByRole('button', {name: 'Save Changes'})
		).toBeDisabled();
		expect(screen.getByRole('button', {name: 'Cancel'})).toBeEnabled();

		fireEvent.change(screen.getByLabelText('Project'), {
			target: {value: 'PRJCT-1'},
		});

		expect(screen.queryByRole('alert')).toBeNull();
		expect(
			screen.getByRole('button', {name: 'Save Changes'})
		).toBeEnabled();
	});

	it('says why the backend refuses a ticket of the project', async () => {
		fakeService.askSupportEngineer.mockRejectedValueOnce(
			createRefusal('FIRST_LINE_SUPPORT')
		);

		renderPage();

		await clickButton('Create a Ticket');

		fillSummary('Users are signed out');
		fireEvent.change(
			screen.getByRole('textbox', {
				name: 'What Seems to Be the Problem?',
			}),
			{target: {value: DESCRIPTION}}
		);
		fireEvent.change(screen.getByLabelText(/Component/), {
			target: {value: 'login'},
		});
		fireEvent.change(screen.getByLabelText(/System Status/), {
			target: {value: 'unstable'},
		});

		await clickButton('Create Ticket');

		expect(screen.getByRole('alert')).toHaveTextContent(
			FIRST_LINE_SUPPORT_MESSAGE
		);
		expect(
			within(screen.getByRole('alert')).getByRole('link')
		).toHaveAttribute(
			'href',
			'https://jira.example.com/first-line-support'
		);
	});

	it('says why the backend refuses a fix request of the project', async () => {
		fakeService.requestFix
			.mockRejectedValueOnce(createRefusal('NO_ACTIVE_SUBSCRIPTION'))
			.mockRejectedValueOnce(createRefusal('JIRA_UNAVAILABLE'));

		renderPage();

		await analyze('The log shows an exception after each sign in.');

		await clickButton('Request the Fix');

		expect(screen.getByRole('alert')).toHaveTextContent(
			NO_ACTIVE_SUBSCRIPTION_MESSAGE
		);

		await clickButton('Request the Fix');

		expect(screen.getByRole('alert')).toHaveTextContent(
			'The fix was not requested. Try again.'
		);
	});

	it('shows no access to a user who cannot create a ticket', async () => {
		await mockData({canCreateTicket: false});

		renderPage();

		expect(screen.queryByRole('button', {name: 'Next'})).toBeNull();
	});

	it('offers a retry when the ticket options do not load', async () => {
		const retry = vi.fn();

		await mockData({error: new Error('Unavailable'), retry});

		renderPage();

		await clickButton('Try Again');

		expect(retry).toHaveBeenCalledTimes(1);
	});
});
