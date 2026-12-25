/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useEffect, useRef, useState} from 'react';
import AccountAvatar from '~/components/AccountAvatar/AccountAvatar';
import EntitySelector, {
	SelectorItem,
} from '~/components/EntitySelector/EntitySelector';
import {useOneContext} from '~/context/OneContextProvider';
import {useAccounts, useCurrentAccount} from '~/hooks/useAccounts';
import i18n from '~/i18n';
import {Liferay} from '~/services/liferay/liferay';
import {setCurrentAccount} from '~/utils/setCurrentAccount';

const SEARCH_DELAY = 400;

const ACCOUNT_SECTIONS = [
	'account-details',
	'account-members',
	'orders',
	'project-members',
];

const PROJECT_HASH_PATTERN = /^#\/[^/]+\/project(\/|$)/;

export default function AccountSelector() {
	const account = Liferay.CommerceContext?.account;
	const currentAccountId = account?.accountId;

	const {userAccountModel} = useOneContext();

	const canViewAllAccounts = userAccountModel.canViewAllAccounts;

	const [searchValue, setSearchValue] = useState('');
	const [debouncedSearch, setDebouncedSearch] = useState('');

	useEffect(() => {
		const timeout = setTimeout(
			() => setDebouncedSearch(searchValue.trim()),
			SEARCH_DELAY
		);

		return () => clearTimeout(timeout);
	}, [searchValue]);

	const {data: currentAccount} = useCurrentAccount();

	const {data, isLoading: loading} = useAccounts(
		debouncedSearch,
		canViewAllAccounts
	);

	const totalAccountCountRef = useRef<number>();

	if (!debouncedSearch && data?.totalCount !== undefined) {
		totalAccountCountRef.current = data.totalCount;
	}

	const readOnly =
		Boolean(currentAccountId) && totalAccountCountRef.current === 1;

	if (
		!Liferay.ThemeDisplay.isSignedIn() ||
		(!currentAccountId && !canViewAllAccounts)
	) {
		return null;
	}

	if (totalAccountCountRef.current === undefined) {
		return null;
	}

	const items: SelectorItem[] = (data?.items ?? []).map((item) => ({
		icon: (
			<AccountAvatar logoURL={item.logoURL} size={24} type={item.type} />
		),
		id: String(item.id),
		name: item.name,
		subtitle: item.type,
	}));

	const name = currentAccountId
		? currentAccount?.name ?? account?.accountName ?? ''
		: i18n.translate('select-account');

	async function handleSelect(accountId: string) {
		if (accountId === String(currentAccountId)) {
			return;
		}

		await setCurrentAccount(accountId);

		const externalReferenceCode = (data?.items ?? []).find(
			(item) => String(item.id) === accountId
		)?.externalReferenceCode;

		if (
			externalReferenceCode &&
			document.querySelector(
				'liferay-one-custom-element[route="my-account"]'
			)
		) {
			const [, section] = window.location.hash
				.replace(/^#\/?/, '')
				.split('/');

			window.location.hash = ACCOUNT_SECTIONS.includes(section)
				? `#/${externalReferenceCode}/${section}`
				: `#/${externalReferenceCode}`;
		}

		if (
			externalReferenceCode &&
			(document.querySelector(
				'liferay-one-custom-element[route="business-events"], liferay-one-custom-element[route="ticket-wizard"]'
			) ||
				(document.querySelector(
					'liferay-one-custom-element[route="ticket-attachments"]'
				) &&
					PROJECT_HASH_PATTERN.test(window.location.hash)))
		) {
			window.location.hash = `#/${externalReferenceCode}/project`;
		}

		window.location.reload();
	}

	return (
		<EntitySelector
			ariaLabel={i18n.translate('select-account')}
			items={items}
			label={i18n.translate('account')}
			loading={loading}
			name={name}
			onSearchChange={setSearchValue}
			onSelect={handleSelect}
			readOnly={readOnly}
			searchValue={searchValue}
			selectedId={currentAccountId ? String(currentAccountId) : undefined}
			triggerIcon={
				<AccountAvatar
					logoURL={currentAccount?.logoURL}
					size={32}
					type={currentAccount?.type}
				/>
			}
			variant="compact"
		/>
	);
}
