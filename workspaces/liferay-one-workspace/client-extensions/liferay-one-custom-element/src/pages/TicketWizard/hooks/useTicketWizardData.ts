/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useMemo} from 'react';
import {useAccount} from '~/context/AccountContext';
import {useOneContext} from '~/context/OneContextProvider';
import {useDataQuery} from '~/hooks/useDataQuery';
import {useProjectEnvironments} from '~/hooks/useProjectEnvironments';
import useHasAllEventsPermissions from '~/pages/BusinessEvents/hooks/useHasAllEventsPermissions';
import {useProjectsWithOrders} from '~/pages/MyAccount/Projects/projects';
import {filterEnvironmentsByProject} from '~/pages/MyAccount/Projects/utils/filterEnvironmentsByProject';
import getProjectRefusalMessageKey from '~/pages/TicketWizard/utils/getProjectRefusalMessageKey';
import {
	getProjectRefusalCode,
	getSupportRegion,
	getTicketOptions,
} from '~/services/spring-boot/TicketWizard';

import type {TicketOptions} from '~/types/ticketWizard';

const EMPTY_TICKET_OPTIONS: TicketOptions = {
	offerings: [],
	supportRegion: '',
	systemStatuses: [],
};

async function getTicketOptionsWithRegion(
	accountExternalReferenceCode: string
): Promise<TicketOptions> {
	const [ticketOptions, supportRegion] = await Promise.all([
		getTicketOptions(),
		getSupportRegion(accountExternalReferenceCode).catch(() => ''),
	]);

	return {...ticketOptions, supportRegion};
}

export default function useTicketWizardData(projectERC: string) {
	const {account, loading: accountLoading} = useAccount();

	const {environments: accountEnvironments, loading: environmentsLoading} =
		useProjectEnvironments(account?.id);

	const {myUserAccount} = useOneContext();

	const {hasAllEventsPermissions, loading: permissionsLoading} =
		useHasAllEventsPermissions(projectERC);

	const {data: projectRefusalCode, isLoading: checkingProject} = useDataQuery(
		{
			fetcher: () => getProjectRefusalCode(projectERC),
			key: projectERC ? `ticket-project-refusal-${projectERC}` : null,
		},
		{shouldRetryOnError: false}
	);

	const {
		data: ticketOptions = EMPTY_TICKET_OPTIONS,
		error,
		isLoading: ticketOptionsLoading,
		mutate,
	} = useDataQuery({
		fetcher: () =>
			getTicketOptionsWithRegion(account?.externalReferenceCode ?? ''),
		key: account?.externalReferenceCode
			? `ticket-options-${account.externalReferenceCode}`
			: null,
	});

	const {loading: projectsLoading, projects} = useProjectsWithOrders();

	const environments = useMemo(
		() => filterEnvironmentsByProject(projectERC, accountEnvironments),
		[accountEnvironments, projectERC]
	);

	return {
		accountName: account?.name ?? '',
		canCreateTicket: hasAllEventsPermissions,
		checkingProject,
		contact: [myUserAccount?.name, myUserAccount?.emailAddress]
			.filter(Boolean)
			.join(', '),
		environments,
		error,
		loading:
			accountLoading ||
			environmentsLoading ||
			permissionsLoading ||
			projectsLoading ||
			ticketOptionsLoading,
		project: projects.find(
			({externalReferenceCode}) => externalReferenceCode === projectERC
		),
		projectRefusalCode: getProjectRefusalMessageKey(projectRefusalCode)
			? projectRefusalCode
			: undefined,
		projects,
		retry: () => mutate(),
		ticketOptions,
	};
}
