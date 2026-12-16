/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayDropDown from '@clayui/drop-down';
import {ClayCheckbox} from '@clayui/form';
import ClayIcon from '@clayui/icon';
import {useState} from 'react';
import {useMeasuredWidth} from '~/hooks/useMeasuredWidth';
import i18n, {translate} from '~/i18n';
import {
	getMembershipRoleNames,
	hasAdministratorRole,
	isAdministratorRole,
	isPartnerRole,
} from '~/pages/MyAccount/AccountMembers/accountRoles';
import getRoleLabel from '~/pages/MyAccount/AccountMembers/utils/getRoleLabel';
import HeadlessAdminUser from '~/services/headless/HeadlessAdminUser';
import {Liferay} from '~/services/liferay/liferay';
import Accounts from '~/services/spring-boot/Accounts';
import {MANAGEABLE_ACCOUNT_ROLES} from '~/utils/accountRoleConstants';

import '../../AccountMembers.css';

import type {RoleBrief} from '~/types/accounts';

type EditPermissionsModalProps = {
	accountExternalReferenceCode: string;
	adminCount: number;
	cloudNativeRoleNames: string[];
	memberName: string;
	memberRoleBriefs: RoleBrief[];
	mutate: () => Promise<unknown>;
	onClose: () => void;
	roleNames: string[];
	userId: number;
};

const EditPermissionsModal = ({
	accountExternalReferenceCode,
	adminCount,
	cloudNativeRoleNames,
	memberName,
	memberRoleBriefs,
	mutate,
	onClose,
	roleNames,
	userId,
}: EditPermissionsModalProps) => {
	const currentRoleNames = [
		...getMembershipRoleNames(memberRoleBriefs),
		...cloudNativeRoleNames.filter((roleName) =>
			memberRoleBriefs.some(({name}) => name === roleName)
		),
	];

	const isLastAdmin =
		hasAdministratorRole(memberRoleBriefs) && adminCount <= 1;

	const [active, setActive] = useState(false);
	const [selectedRoles, setSelectedRoles] =
		useState<string[]>(currentRoleNames);

	const {ref: rolesRef, width: menuWidth} =
		useMeasuredWidth<HTMLDivElement>(active);

	const isRoleLocked = (roleName: string) =>
		isLastAdmin &&
		isAdministratorRole(roleName) &&
		currentRoleNames.includes(roleName);

	const toggleRole = (roleName: string) => {
		if (isRoleLocked(roleName)) {
			return;
		}

		setSelectedRoles((previous) => {
			if (previous.includes(roleName)) {
				return previous.filter((value) => value !== roleName);
			}

			if (isPartnerRole(roleName)) {
				return [
					...previous.filter((value) => !isPartnerRole(value)),
					roleName,
				];
			}

			return [...previous, roleName];
		});
	};

	const clearRoles = () =>
		setSelectedRoles(
			selectedRoles.filter((roleName) => isRoleLocked(roleName))
		);

	const triggerLabel = selectedRoles.length
		? selectedRoles.map(getRoleLabel).join(', ')
		: translate('none');

	const onSubmit = async (event: React.FormEvent) => {
		event.preventDefault();

		if (isLastAdmin && !selectedRoles.some(isAdministratorRole)) {
			Liferay.Util.openToast({
				message: i18n.translate(
					'at-least-one-account-admin-is-required-assign-another-account-admin-before-changing-this-role'
				),
				title: i18n.translate('error'),
				type: 'danger',
			});

			return;
		}

		try {
			const {items: accountRoles} =
				await HeadlessAdminUser.getAccountRoles(
					accountExternalReferenceCode
				);

			const memberRoleNameSet = new Set(
				memberRoleBriefs.map(({name}) => name)
			);
			const selectedRoleNameSet = new Set(selectedRoles);

			const accountRoleIds = accountRoles
				.filter(
					(accountRole) =>
						selectedRoleNameSet.has(accountRole.name) ||
						selectedRoleNameSet.has(accountRole.displayName) ||
						(memberRoleNameSet.has(accountRole.name) &&
							!MANAGEABLE_ACCOUNT_ROLES.includes(
								accountRole.name
							) &&
							!cloudNativeRoleNames.includes(accountRole.name))
				)
				.map(({id}) => id);

			await Accounts.putUserAccountsAccountRoles(
				accountExternalReferenceCode,
				userId,
				accountRoleIds
			);

			await mutate();

			Liferay.Util.openToast({
				message: i18n.translate('permissions-successfully-updated'),
				title: i18n.translate('success'),
			});

			onClose();
		}
		catch {
			Liferay.Util.openToast({
				message: i18n.translate('unable-to-update-permissions'),
				title: i18n.translate('error'),
				type: 'danger',
			});
		}
	};

	return (
		<form id="edit-permissions" onSubmit={onSubmit}>
			<label className="account-members-roles-label">
				{i18n.sub('x-roles', memberName)}
			</label>

			<div ref={rolesRef}>
				<ClayDropDown
					active={active}
					className="account-members-roles-dropdown"
					closeOnClick={false}
					menuElementAttrs={{
						className: 'account-members-roles-menu',
						style: menuWidth ? {width: menuWidth} : undefined,
					}}
					onActiveChange={setActive}
					trigger={
						<button
							className="account-members-roles-trigger align-items-center d-flex form-control justify-content-between"
							type="button"
						>
							<span>{triggerLabel}</span>

							<ClayIcon symbol="caret-bottom" />
						</button>
					}
				>
					<ClayDropDown.ItemList>
						{(() => {
							const standardRoles = roleNames.filter(
								(roleName) => !isPartnerRole(roleName)
							);
							const partnerRoles = roleNames.filter((roleName) =>
								isPartnerRole(roleName)
							);
							const hasPartnerRoles = !!partnerRoles.length;

							const renderItem = (roleName: string) => (
								<ClayDropDown.Item
									disabled={isRoleLocked(roleName)}
									key={roleName}
									onClick={() => toggleRole(roleName)}
								>
									<ClayCheckbox
										checked={selectedRoles.includes(
											roleName
										)}
										disabled={isRoleLocked(roleName)}
										label={getRoleLabel(roleName)}
										onChange={() => toggleRole(roleName)}
									/>
								</ClayDropDown.Item>
							);

							return (
								<>
									{hasPartnerRoles && (
										<li className="dropdown-subheader">
											{translate('account-roles')}
										</li>
									)}

									{standardRoles.map(renderItem)}

									{hasPartnerRoles && (
										<>
											<ClayDropDown.Divider />

											<li className="dropdown-subheader">
												{translate('partner-roles')}
											</li>

											{partnerRoles.map(renderItem)}
										</>
									)}

									{!!cloudNativeRoleNames.length && (
										<>
											<ClayDropDown.Divider />

											<li className="dropdown-subheader">
												{translate('cne-applications')}
											</li>

											{cloudNativeRoleNames.map(
												renderItem
											)}
										</>
									)}
								</>
							);
						})()}

						<ClayDropDown.Divider />

						<ClayDropDown.Item
							disabled={isLastAdmin}
							onClick={clearRoles}
						>
							<ClayCheckbox
								checked={!selectedRoles.length}
								disabled={isLastAdmin}
								label={translate('none')}
								onChange={clearRoles}
							/>
						</ClayDropDown.Item>
					</ClayDropDown.ItemList>
				</ClayDropDown>
			</div>

			{isLastAdmin && (
				<p className="mt-2 text-neutral-7">
					{translate(
						'at-least-one-account-admin-is-required-assign-another-account-admin-before-changing-this-role'
					)}
				</p>
			)}
		</form>
	);
};

export default EditPermissionsModal;
