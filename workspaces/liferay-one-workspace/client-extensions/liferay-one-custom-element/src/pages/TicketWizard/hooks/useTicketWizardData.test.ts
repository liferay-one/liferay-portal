/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useTicketWizardData from './useTicketWizardData';

const {
	getProjectRefusalCode,
	getSupportRegion,
	getTicketOptions,
	useAccount,
	useDataQuery,
	useHasAllEventsPermissions,
	useOneContext,
	useProjectEnvironments,
	useProjectsWithOrders,
} = vi.hoisted(() => ({
	getProjectRefusalCode: vi.fn(),
	getSupportRegion: vi.fn(),
	getTicketOptions: vi.fn(),
	useAccount: vi.fn(),
	useDataQuery: vi.fn(),
	useHasAllEventsPermissions: vi.fn(),
	useOneContext: vi.fn(),
	useProjectEnvironments: vi.fn(),
	useProjectsWithOrders: vi.fn(),
}));

vi.mock('~/context/AccountContext', () => ({useAccount}));
vi.mock('~/context/OneContextProvider', () => ({useOneContext}));
vi.mock('~/hooks/useDataQuery', () => ({useDataQuery}));
vi.mock('~/hooks/useProjectEnvironments', () => ({useProjectEnvironments}));
vi.mock('~/pages/BusinessEvents/hooks/useHasAllEventsPermissions', () => ({
	default: useHasAllEventsPermissions,
}));
vi.mock('~/pages/MyAccount/Projects/projects', () => ({
	useProjectsWithOrders,
}));
vi.mock('~/services/spring-boot/TicketWizard', () => ({
	getProjectRefusalCode,
	getSupportRegion,
	getTicketOptions,
}));

type Query = {
	fetcher: () => Promise<unknown>;
	key: null | string;
};

function getProjectQuery() {
	return useDataQuery.mock.calls.at(-2)?.[0] as Query;
}

function getQuery() {
	return useDataQuery.mock.calls.at(-1)?.[0] as Query;
}

const PROJECT = {externalReferenceCode: 'PRJCT-1', id: 1, name: 'Sample'};

const TICKET_OPTIONS = {
	offerings: [],
	supportRegion: 'Spain',
	systemStatuses: [{key: 'unstable', name: 'Unstable'}],
};

function mockProjectCheck(projectCheck: object) {
	useDataQuery.mockImplementation(({key}: Query) =>
		key === 'ticket-project-refusal-PRJCT-1'
			? projectCheck
			: {data: TICKET_OPTIONS, isLoading: false, mutate: vi.fn()}
	);
}

describe('[HOOK-TICKETWIZARD-USETICKETWIZARDDATA] useTicketWizardData', () => {
	beforeEach(() => {
		useAccount.mockReturnValue({
			account: {id: 12, name: 'Sample Account'},
			loading: false,
		});
		useDataQuery.mockReturnValue({
			data: TICKET_OPTIONS,
			isLoading: false,
			mutate: vi.fn(),
		});
		useHasAllEventsPermissions.mockReturnValue({
			hasAllEventsPermissions: true,
			loading: false,
		});
		useOneContext.mockReturnValue({
			myUserAccount: {
				emailAddress: 'user@example.com',
				name: 'Sample User',
			},
		});
		useProjectEnvironments.mockReturnValue({
			environments: [
				{
					externalReferenceCode: 'ENV-1',
					projectExternalReferenceCode: 'PRJCT-1',
				},
				{
					externalReferenceCode: 'ENV-2',
					projectExternalReferenceCode: 'PRJCT-2',
				},
			],
			loading: false,
		});
		useProjectsWithOrders.mockReturnValue({
			loading: false,
			projects: [PROJECT],
		});
	});

	it('gives the account, the project, and the environments of the project', () => {
		const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(useProjectEnvironments).toHaveBeenCalledWith(12);
		expect(useHasAllEventsPermissions).toHaveBeenCalledWith('PRJCT-1');
		expect(result.current).toMatchObject({
			accountName: 'Sample Account',
			canCreateTicket: true,
			contact: 'Sample User, user@example.com',
			loading: false,
			project: PROJECT,
			ticketOptions: TICKET_OPTIONS,
		});
		expect(
			result.current.environments.map(
				({externalReferenceCode}) => externalReferenceCode
			)
		).toEqual(['ENV-1']);
	});

	it('reads no options before the account is known', () => {
		renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(useDataQuery).toHaveBeenCalledWith({
			fetcher: expect.any(Function),
			key: null,
		});
	});

	it('reads the options and the region of the account and joins them', async () => {
		useAccount.mockReturnValue({
			account: {
				externalReferenceCode: 'ACCNT-1',
				id: 12,
				name: 'Sample Account',
			},
			loading: false,
		});
		getTicketOptions.mockResolvedValue({
			offerings: [],
			supportRegion: '',
			systemStatuses: [],
		});
		getSupportRegion.mockResolvedValue('Spain');

		renderHook(() => useTicketWizardData('PRJCT-1'));

		const {fetcher, key} = getQuery();

		expect(key).toBe('ticket-options-ACCNT-1');
		await expect(fetcher()).resolves.toEqual({
			offerings: [],
			supportRegion: 'Spain',
			systemStatuses: [],
		});
		expect(getSupportRegion).toHaveBeenCalledWith('ACCNT-1');
	});

	it('leaves the region empty when the region does not load', async () => {
		useAccount.mockReturnValue({
			account: {externalReferenceCode: 'ACCNT-1', id: 12},
			loading: false,
		});
		getTicketOptions.mockResolvedValue({
			offerings: [],
			supportRegion: '',
			systemStatuses: [],
		});
		getSupportRegion.mockRejectedValue(new Error('Unavailable'));

		renderHook(() => useTicketWizardData('PRJCT-1'));

		await expect(getQuery().fetcher()).resolves.toMatchObject({
			supportRegion: '',
		});
	});

	it('checks the project once, with no retry', async () => {
		getProjectRefusalCode.mockResolvedValue('NO_ACTIVE_SUBSCRIPTION');

		renderHook(() => useTicketWizardData('PRJCT-1'));

		const {fetcher, key} = getProjectQuery();

		expect(key).toBe('ticket-project-refusal-PRJCT-1');
		expect(useDataQuery).toHaveBeenCalledWith(
			expect.objectContaining({key}),
			{shouldRetryOnError: false}
		);
		await expect(fetcher()).resolves.toBe('NO_ACTIVE_SUBSCRIPTION');
		expect(getProjectRefusalCode).toHaveBeenCalledWith('PRJCT-1');
	});

	it('checks nothing before the customer picks a project', () => {
		renderHook(() => useTicketWizardData(''));

		expect(getProjectQuery().key).toBeNull();
	});

	it('does not hold the page while the project is checked', () => {
		mockProjectCheck({isLoading: true});

		const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(result.current.checkingProject).toBe(true);
		expect(result.current.loading).toBe(false);
	});

	it.each(['FIRST_LINE_SUPPORT', 'NO_ACTIVE_SUBSCRIPTION'])(
		'gives the reason %s of a project that cannot use the wizard',
		(code) => {
			mockProjectCheck({data: code, isLoading: false});

			const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

			expect(result.current.checkingProject).toBe(false);
			expect(result.current.projectRefusalCode).toBe(code);
		}
	);

	it.each([
		['the project can use the wizard', {data: '', isLoading: false}],
		[
			'the check fails',
			{error: new Error('Unavailable'), isLoading: false},
		],
		[
			'the page does not know the reason',
			{data: 'ANOTHER_REASON', isLoading: false},
		],
	])('lets the customer continue when %s', (_name, projectCheck) => {
		mockProjectCheck(projectCheck);

		const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(result.current).toMatchObject({
			checkingProject: false,
			error: undefined,
			projectRefusalCode: undefined,
		});
	});

	it('gives no contact before the user account loads', () => {
		useOneContext.mockReturnValue({});

		const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(result.current.contact).toBe('');
	});

	it('does not let a user without the permission create a ticket', () => {
		useHasAllEventsPermissions.mockReturnValue({
			hasAllEventsPermissions: false,
			loading: false,
		});

		const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(result.current.canCreateTicket).toBe(false);
	});

	it.each([
		['account', () => useAccount.mockReturnValue({loading: true})],
		[
			'environments',
			() =>
				useProjectEnvironments.mockReturnValue({
					environments: [],
					loading: true,
				}),
		],
		[
			'permission',
			() =>
				useHasAllEventsPermissions.mockReturnValue({
					hasAllEventsPermissions: false,
					loading: true,
				}),
		],
		[
			'projects',
			() =>
				useProjectsWithOrders.mockReturnValue({
					loading: true,
					projects: [],
				}),
		],
		[
			'ticket options',
			() => useDataQuery.mockReturnValue({isLoading: true}),
		],
	])('waits for the %s', (_name, mockLoading) => {
		mockLoading();

		const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(result.current.loading).toBe(true);
	});

	it('gives the error and a retry when the ticket options do not load', () => {
		const error = new Error('Unavailable');
		const mutate = vi.fn();

		useDataQuery.mockReturnValue({error, isLoading: false, mutate});

		const {result} = renderHook(() => useTicketWizardData('PRJCT-1'));

		expect(result.current.error).toBe(error);
		expect(result.current.ticketOptions).toEqual({
			offerings: [],
			supportRegion: '',
			systemStatuses: [],
		});

		result.current.retry();

		expect(mutate).toHaveBeenCalledTimes(1);
	});
});
