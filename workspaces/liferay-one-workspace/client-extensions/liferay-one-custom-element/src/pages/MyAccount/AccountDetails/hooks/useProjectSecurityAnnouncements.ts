/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useMemo} from 'react';
import {useAccount} from '~/context/AccountContext';
import {useFetch} from '~/hooks/useFetch';
import SearchBuilder from '~/services/fetcher/SearchBuilder';

import type {APIResponse} from '~/types/api';
import type {ProjectSecurityAnnouncementsRow} from '~/types/projects';

type ProjectItem = {
	externalReferenceCode: string;
	id: number;
	name: string;
	r_productVersionToProject_c_productVersionERC?: string;
	subscribeToSecurityAnnouncements?: boolean;
};

const ACCOUNT_PROJECTS_PAGE_SIZE = -1;

export default function useProjectSecurityAnnouncements() {
	const {account, loading} = useAccount();

	const accountId = account?.id;

	const {data, error, isLoading, mutate} = useFetch<APIResponse<ProjectItem>>(
		accountId ? '/o/c/projects' : null,
		{
			params: {
				fields: 'externalReferenceCode,id,name,r_productVersionToProject_c_productVersionERC,subscribeToSecurityAnnouncements',
				filter: SearchBuilder.eq(
					'r_accountEntryToProject_accountEntryId',
					String(accountId)
				),
				pageSize: ACCOUNT_PROJECTS_PAGE_SIZE,
				sort: 'name:asc',
			},
		}
	);

	const projects = useMemo<ProjectSecurityAnnouncementsRow[]>(
		() =>
			(data?.items ?? []).map((project) => ({
				externalReferenceCode: project.externalReferenceCode,
				id: project.id,
				name: project.name,
				productVersionExternalReferenceCode:
					project.r_productVersionToProject_c_productVersionERC ?? '',
				subscribeToSecurityAnnouncements: Boolean(
					project.subscribeToSecurityAnnouncements
				),
			})),
		[data]
	);

	return {
		accountId,
		error,
		isLoading: loading || isLoading,
		mutate,
		projects,
	};
}
