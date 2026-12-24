/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {accountsQuery, currentAccountQuery} from '~/hooks/useAccounts';
import {preloadDataQuery} from '~/hooks/useDataQuery';
import {
	accountLevelContractsQuery,
	projectContractsQuery,
	projectEntitlementsQuery,
	projectProductsQuery,
} from '~/hooks/useProjectCommerce';
import {projectOrdersQuery} from '~/hooks/useProjectOrders';
import {activationKeySummaryQuery} from '~/pages/MyAccount/Projects/LicenseKeys/hooks/useActivationKeySummary';
import {
	userProjectMembershipsQuery,
	userProjectsQuery,
} from '~/pages/MyAccount/Projects/hooks/useUserProjects';
import {toActivationKeyScope} from '~/pages/MyAccount/Projects/utils/toActivationKeyScope';
import HeadlessAdminUser, {
	MY_USER_ACCOUNT_URL,
} from '~/services/headless/HeadlessAdminUser';
import {Liferay} from '~/services/liferay/liferay';
import {UserAccountModel} from '~/services/models/UserAccountModel';
import hasOrganizationAccess from '~/utils/hasOrganizationAccess';

import type {Account, UserAccount} from '~/types/accounts';

const ACTIVATION_SECTION = 'activation';

const MY_ACCOUNT_ROUTE = 'my-account';

const PROJECT_LIST_ROUTES = new Set([
	'business-events',
	'ticket-attachments',
	'ticket-wizard',
]);

const TICKET_ATTACHMENTS_PROJECT_LIST_PATHS = new Set(['', 'new']);

const TICKET_ATTACHMENTS_PROJECT_PATH_PATTERN =
	/^(project\/[^/]+|(?!(erc|id|new)\/)[^/]+\/project(\/.*)?)$/;

const TICKET_ATTACHMENTS_ROUTE = 'ticket-attachments';

const preloadedRoutes = new Set<string>();

function parseHash() {
	const [
		accountExternalReferenceCode = '',
		section = '',
		projectExternalReferenceCode = '',
		projectSection = '',
	] = window.location.hash.replace(/^#\/?/, '').split('/');

	return {
		accountExternalReferenceCode,
		projectExternalReferenceCode:
			section === 'project' ? projectExternalReferenceCode : '',
		projectSection,
	};
}

function getHashPath() {
	return window.location.hash.replace(/^#\/?/, '').replace(/\/$/, '');
}

function hasProjectOrders(route: string) {
	if (route !== TICKET_ATTACHMENTS_ROUTE) {
		return true;
	}

	const hashPath = getHashPath();

	return (
		TICKET_ATTACHMENTS_PROJECT_LIST_PATHS.has(hashPath) ||
		TICKET_ATTACHMENTS_PROJECT_PATH_PATTERN.test(hashPath)
	);
}

function getContractScopedProjectExternalReferenceCode(): string {
	const {projectExternalReferenceCode, projectSection} = parseHash();

	if (projectSection && projectSection !== 'products') {
		return '';
	}

	return projectExternalReferenceCode;
}

function getActivationKeyScope() {
	const {
		accountExternalReferenceCode,
		projectExternalReferenceCode,
		projectSection,
	} = parseHash();

	if (projectSection !== ACTIVATION_SECTION) {
		return undefined;
	}

	return toActivationKeyScope(
		accountExternalReferenceCode,
		projectExternalReferenceCode
	);
}

function preloadProjectOrders(
	accountId: number | string,
	currentAccount?: Promise<Account>,
	myUserAccount?: Promise<UserAccount>
) {
	Promise.all([currentAccount, myUserAccount])
		.then(([account, userAccount]) => {
			if (!userAccount) {
				return;
			}

			const organizationAccess = hasOrganizationAccess(
				account,
				new UserAccountModel(userAccount)
			);

			preloadDataQuery(
				projectOrdersQuery(
					organizationAccess
						? account?.externalReferenceCode
						: undefined,
					accountId
				)
			);
		})
		.catch(() => undefined);
}

export default function preloadAppData(route: string) {
	const accountId = Liferay.CommerceContext?.account?.accountId;
	const userId = Liferay.ThemeDisplay.getUserId();

	if (
		!Liferay.ThemeDisplay.isSignedIn() ||
		!accountId ||
		preloadedRoutes.has(route)
	) {
		return;
	}

	preloadedRoutes.add(route);

	const myUserAccount = preloadDataQuery({
		fetcher: HeadlessAdminUser.getMyUserAccount,
		key: MY_USER_ACCOUNT_URL,
	});
	const currentAccount = preloadDataQuery(currentAccountQuery(accountId));
	preloadDataQuery(accountsQuery(accountId));

	if (PROJECT_LIST_ROUTES.has(route)) {
		preloadDataQuery(userProjectsQuery(accountId));
		preloadDataQuery(userProjectMembershipsQuery(accountId, userId));

		if (hasProjectOrders(route)) {
			preloadProjectOrders(accountId, currentAccount, myUserAccount);
		}

		return;
	}

	if (route !== MY_ACCOUNT_ROUTE) {
		return;
	}

	preloadDataQuery(userProjectsQuery(accountId));
	preloadDataQuery(userProjectMembershipsQuery(accountId, userId));
	preloadDataQuery(accountLevelContractsQuery(accountId));
	preloadDataQuery(
		projectContractsQuery(parseHash().projectExternalReferenceCode)
	);
	preloadDataQuery(
		projectEntitlementsQuery(
			getContractScopedProjectExternalReferenceCode()
		)
	);
	currentAccount
		?.then((account) => {
			if (account?.externalReferenceCode) {
				preloadDataQuery(
					projectProductsQuery(account.externalReferenceCode)
				);
			}
		})
		.catch(() => undefined);

	const activationKeyScope = getActivationKeyScope();

	if (activationKeyScope) {
		preloadDataQuery(activationKeySummaryQuery(activationKeyScope));
	}

	preloadProjectOrders(accountId, currentAccount, myUserAccount);
}
