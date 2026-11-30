/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {UserAccountModel} from '~/services/models/UserAccountModel';
import type {Account} from '~/types/accounts';

function hasOrganizationAccess(
	account?: Pick<Account, 'organizationIds'>,
	userAccountModel?: UserAccountModel
): boolean {
	return Boolean(
		account &&
			userAccountModel &&
			!userAccountModel.isCurrentAccountUser &&
			userAccountModel.isOrganizationMember(account.organizationIds)
	);
}

export default hasOrganizationAccess;
