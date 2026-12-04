/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useSWR from 'swr';
import SearchBuilder from '~/services/fetcher/SearchBuilder';
import {queryGraphQL, toGraphQLString} from '~/services/graphql/GraphQL';

import type {APIResponse} from '~/types/api';

const useAccountProject = (
	accountId: number | undefined,
	projectExternalReferenceCode: string
) =>
	useSWR(
		accountId && projectExternalReferenceCode
			? `/graphql/account-project/${accountId}/${projectExternalReferenceCode}`
			: null,
		() =>
			queryGraphQL<{projects: APIResponse<{name: string}>}>(
				`c { projects(filter: ${toGraphQLString(
					new SearchBuilder()
						.eq(
							'externalReferenceCode',
							projectExternalReferenceCode
						)
						.and()
						.eq(
							'r_accountEntryToProject_accountEntryId',
							String(accountId)
						)
						.build()
				)}, pageSize: 1) { items { name } } }`
			).then((data) => data.projects.items[0] ?? null)
	);

export default useAccountProject;
