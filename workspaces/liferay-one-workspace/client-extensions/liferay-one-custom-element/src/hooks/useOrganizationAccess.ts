/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useOneContext} from '~/context/OneContextProvider';
import {useCurrentAccount} from '~/hooks/useAccounts';
import hasOrganizationAccess from '~/utils/hasOrganizationAccess';

export function useOrganizationAccess() {
	const {myUserAccount, myUserAccountLoading, userAccountModel} =
		useOneContext();

	const {data: currentAccount, isLoading: currentAccountLoading} =
		useCurrentAccount();

	const loading = currentAccountLoading || myUserAccountLoading;

	const organizationAccess =
		!loading &&
		Boolean(myUserAccount) &&
		hasOrganizationAccess(currentAccount, userAccountModel);

	return {
		accountExternalReferenceCode: organizationAccess
			? currentAccount?.externalReferenceCode
			: undefined,
		loading,
		organizationAccess,
	};
}
