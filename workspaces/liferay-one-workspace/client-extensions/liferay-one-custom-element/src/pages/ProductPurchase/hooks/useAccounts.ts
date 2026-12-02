/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useMemo, useState} from 'react';
import useSWR from 'swr';
import {useOneContext} from '~/context/OneContextProvider';
import {AccountTypes} from '~/enums/Account';
import fetcher from '~/services/fetcher/fetcher';
import HeadlessAdminUser from '~/services/headless/HeadlessAdminUser';
import {Liferay} from '~/services/liferay/liferay';
import {ORDERING_ACCOUNT_ROLES} from '~/utils/accountRoleConstants';

import type {Account, AccountBrief} from '~/types/accounts';

function canOrder(account: Account, accountBrief?: AccountBrief) {
	if (account.type === AccountTypes.PERSON) {
		return true;
	}

	return !!accountBrief?.roleBriefs?.some((roleBrief) =>
		ORDERING_ACCOUNT_ROLES.includes(roleBrief.name)
	);
}

const EMPTY_ACCOUNT = {} as Account;

const useAccounts = () => {
	const {myUserAccount, userAccountModel} = useOneContext();
	const [selectedAccount, setSelectedAccount] = useState<Account>({
		id: Liferay.CommerceContext.account?.accountId as number,
		name: Liferay.CommerceContext.account?.accountName as string,
	} as Account);

	const accountBriefs = useMemo(
		() => myUserAccount?.accountBriefs || [],
		[myUserAccount?.accountBriefs]
	);

	const {data: memberAccounts = [], isLoading} = useSWR(
		{accountBriefs, key: '/accounts-briefs/'},
		() =>
			Promise.all(
				accountBriefs.map((accountBrief) =>
					fetcher<Account>(
						`/o/headless-admin-user/v1.0/accounts/${accountBrief.id}?nestedFields=accountUserAccounts`
					)
				)
			)
	);

	const canOrderOnEveryAccount = Boolean(
		userAccountModel?.isAdmin ||
			userAccountModel?.isProvisioningAdministrator
	);

	const accounts = useMemo(
		() =>
			canOrderOnEveryAccount
				? memberAccounts
				: memberAccounts.filter((account) =>
						canOrder(
							account,
							accountBriefs.find(
								(accountBrief) => accountBrief.id === account.id
							)
						)
					),
		[accountBriefs, canOrderOnEveryAccount, memberAccounts]
	);

	const isSelectedAccountUnorderable =
		!isLoading &&
		memberAccounts.some(({id}) => id === selectedAccount.id) &&
		!accounts.some(({id}) => id === selectedAccount.id);

	const {data: selectedAccountWithERC} = useSWR(
		selectedAccount.id &&
			!selectedAccount.externalReferenceCode &&
			!isSelectedAccountUnorderable
			? {accounts, key: '/accounts-with-erc/', selectedAccount}
			: null,
		async ({selectedAccount}) => {
			const account = accounts.find(({id}) => selectedAccount.id === id);

			if (account) {
				return account;
			}

			return HeadlessAdminUser.getAccount(selectedAccount.id);
		}
	);

	return {
		accounts,
		isLoading,
		memberAccounts,
		selectedAccount: isSelectedAccountUnorderable
			? EMPTY_ACCOUNT
			: ((selectedAccountWithERC || selectedAccount) as Account),
		setSelectedAccount,
	};
};

export default useAccounts;
