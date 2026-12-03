/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Liferay} from '~/services/liferay/liferay';

import type {
	AccountRoleType,
	RegularRoleType,
	UserAccount,
} from '~/types/accounts';

export class UserAccountModel {
	constructor(
		protected userAccount: UserAccount,
		private ssaAccountExternalReferenceCode?: string
	) {}

	get accountBriefs() {
		return this.userAccount?.accountBriefs ?? [];
	}

	get accountName() {
		return this.userAccount.name;
	}

	get accountType() {
		return this.userAccount.type;
	}

	get canManageAccountAdmin() {
		return Boolean(
			this.isAdmin ||
				this.isProvisioningAdministrator ||
				this.isProvisioningWorker
		);
	}

	get canManageAllAccountMembers() {
		return Boolean(
			this.canManageAllAccounts ||
				this.isProvisioningContactWorker ||
				this.isProvisioningWorker
		);
	}

	get canManageAllAccounts() {
		return Boolean(this.isAdmin || this.isProvisioningAdministrator);
	}

	get canViewAccountAdmin() {
		return Boolean(this.canManageAccountAdmin || this.isLiferayStaff);
	}

	get canViewAllAccounts() {
		return Boolean(
			this.isAdmin ||
				this.isFinanceAdministrator ||
				this.isLiferayStaff ||
				this.isProvisioningAdministrator ||
				this.isProvisioningContactWorker ||
				this.isProvisioningWorker
		);
	}

	get canViewAllOrders() {
		return Boolean(
			this.canManageAllAccounts ||
				this.isFinanceAdministrator ||
				this.isLiferayStaff
		);
	}

	get isAccountAdministrator() {
		return this.hasAccountRole('Account Administrator');
	}

	get isAccountMember() {
		return this.hasAccountRole('Account Member');
	}

	get isAdmin() {
		return this.hasRegularRole('Administrator');
	}

	get isCurrentAccountUser() {
		return this.accountBriefs.some(
			(accountBrief) =>
				accountBrief.id === Liferay.CommerceContext.account?.accountId
		);
	}

	get isFinanceAdministrator() {
		return this.hasRegularRole('Finance Administrator');
	}

	get isProvisioningAdministrator() {
		return this.hasRegularRole('Provisioning Administrator');
	}

	get isProvisioningContactWorker() {
		return this.hasRegularRole('Provisioning Contact Worker');
	}

	get isProvisioningWorker() {
		return this.hasRegularRole('Provisioning Worker');
	}

	get isLiferayStaff() {
		return this.hasRegularRole('Liferay Staff');
	}

	get isSolutionPublisher() {
		return this.hasAccountRole('Account Solution Publisher');
	}

	get isSSAAdmin() {
		return this.hasSSAAccountRole('SSA Administrator') || this.isAdmin;
	}

	get isSSAUser() {
		return this.hasSSAAccountRole('SSA User');
	}

	hasAccountRoleName(roleName: string) {
		return this.accountBriefs.some(
			(accountBrief) =>
				accountBrief.id ===
					Liferay.CommerceContext.account?.accountId &&
				accountBrief.roleBriefs.some(
					(roleBrief) => roleBrief.name === roleName
				)
		);
	}

	isOrganizationMember(organizationIds: number[] = []) {
		return (this.userAccount?.organizationBriefs ?? []).some(
			(organizationBrief) =>
				organizationIds.includes(organizationBrief.id)
		);
	}

	private hasAccountRole(roleName: AccountRoleType) {
		return this.hasAccountRoleName(roleName);
	}

	private hasRegularRole(roleName: RegularRoleType) {
		return this.userAccount?.roleBriefs.some(
			(role) => role?.name === roleName
		);
	}

	private hasSSAAccountRole(roleName: AccountRoleType) {
		return this.accountBriefs.some(
			(accountBrief) =>
				accountBrief.externalReferenceCode ===
					this.ssaAccountExternalReferenceCode &&
				accountBrief.roleBriefs.some(
					(roleBrief) => roleBrief.name === roleName
				)
		);
	}
}
