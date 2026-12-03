/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.permission;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.OrganizationBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.UserAccountService;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.util.ArrayUtil;

import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * @author Jenny Chen
 */
@Component
public class AccountPermission {

	public void check(
			String accountExternalReferenceCode, String actionId, Jwt jwt)
		throws Exception {

		if (!contains(
				accountExternalReferenceCode, actionId, jwt,
				_userAccountService.getMyUserAccount(jwt))) {

			throw new PrincipalException();
		}
	}

	public void checkAccountRole(
			String accountExternalReferenceCode, Jwt jwt, String roleName)
		throws Exception {

		UserAccount userAccount = _userAccountService.getMyUserAccount(jwt);

		if (!_canAssignAllAccountMembers(userAccount) &&
			!containsAccountRole(
				accountExternalReferenceCode, roleName, userAccount)) {

			throw new PrincipalException();
		}
	}

	public void checkSyncToJSM(Jwt jwt) throws Exception {
		UserAccount userAccount = _userAccountService.getMyUserAccount(jwt);

		if (!_isPortalManager(userAccount) &&
			!_isProvisioningWorker(userAccount)) {

			throw new PrincipalException(
				"Only an administrator, a Provisioning Administrator, or a " +
					"Provisioning Worker can sync an account to JSM");
		}
	}

	public void checkViewOrders(String accountExternalReferenceCode, Jwt jwt)
		throws Exception {

		if (!containsViewOrders(
				accountExternalReferenceCode, jwt,
				_userAccountService.getMyUserAccount(jwt))) {

			throw new PrincipalException();
		}
	}

	public boolean contains(
			String accountExternalReferenceCode, String actionId, Jwt jwt,
			UserAccount userAccount)
		throws Exception {

		if (_isPortalManager(userAccount) ||
			(actionId.equals(ActionKeys.ASSIGN_MEMBERS) &&
			 _canAssignAllAccountMembers(userAccount)) ||
			(actionId.equals(ActionKeys.VIEW) &&
			 _canViewAllAccounts(userAccount))) {

			return true;
		}

		for (AccountBrief accountBrief : userAccount.getAccountBriefs()) {
			if (!Objects.equals(
					accountExternalReferenceCode,
					accountBrief.getExternalReferenceCode())) {

				continue;
			}

			if (actionId.equals(ActionKeys.VIEW)) {
				return true;
			}

			boolean partnerAccountManager = false;

			for (RoleBrief roleBrief : accountBrief.getRoleBriefs()) {
				if (RoleConstants.namesPartnerAccountManager.contains(
						roleBrief.getName())) {

					partnerAccountManager = true;
				}

				if (RoleConstants.namesAccountManager.contains(
						roleBrief.getName()) &&
					actionId.equals(ActionKeys.ASSIGN_MEMBERS)) {

					return true;
				}

				if (Objects.equals(
						roleBrief.getName(),
						RoleConstants.NAME_ACCOUNT_ADMINISTRATOR) &&
					actionId.equals(ActionKeys.UPDATE)) {

					return true;
				}
			}

			if (partnerAccountManager &&
				(actionId.equals(ActionKeys.ASSIGN_MEMBERS) ||
				 actionId.equals(ActionKeys.UPDATE)) &&
				_entitlementService.hasEntitlement(
					accountBrief.getId(), EntitlementConstants.NAME_PARTNER)) {

				return true;
			}
		}

		if (actionId.equals(ActionKeys.ASSIGN_MEMBERS)) {
			return false;
		}

		Account account = _accountService.getAccount(
			accountExternalReferenceCode, jwt);

		for (OrganizationBrief organizationBrief :
				userAccount.getOrganizationBriefs()) {

			if (ArrayUtil.contains(
					account.getOrganizationIds(), organizationBrief.getId())) {

				return true;
			}
		}

		return false;
	}

	public boolean containsAccountRole(
		String accountExternalReferenceCode, String roleName,
		UserAccount userAccount) {

		if (_isPortalManager(userAccount)) {
			return true;
		}

		for (AccountBrief accountBrief : userAccount.getAccountBriefs()) {
			if (!Objects.equals(
					accountExternalReferenceCode,
					accountBrief.getExternalReferenceCode())) {

				continue;
			}

			for (RoleBrief roleBrief : accountBrief.getRoleBriefs()) {
				if (Objects.equals(roleBrief.getName(), roleName)) {
					return true;
				}
			}
		}

		return false;
	}

	public boolean containsViewOrders(
			String accountExternalReferenceCode, Jwt jwt,
			UserAccount userAccount)
		throws Exception {

		if (_canViewAllOrders(userAccount)) {
			return true;
		}

		for (AccountBrief accountBrief : userAccount.getAccountBriefs()) {
			if (!Objects.equals(
					accountExternalReferenceCode,
					accountBrief.getExternalReferenceCode())) {

				continue;
			}

			RoleBrief[] roleBriefs = accountBrief.getRoleBriefs();

			if (roleBriefs == null) {
				return false;
			}

			for (RoleBrief roleBrief : roleBriefs) {
				if (RoleConstants.namesAccountOrderViewers.contains(
						roleBrief.getName())) {

					return true;
				}
			}

			return false;
		}

		Account account = _accountService.getAccount(
			accountExternalReferenceCode, jwt);

		for (OrganizationBrief organizationBrief :
				userAccount.getOrganizationBriefs()) {

			if (ArrayUtil.contains(
					account.getOrganizationIds(), organizationBrief.getId())) {

				return true;
			}
		}

		return false;
	}

	private boolean _canAssignAllAccountMembers(UserAccount userAccount) {
		for (RoleBrief roleBrief : userAccount.getRoleBriefs()) {
			if (RoleConstants.namesAccountContactManagers.contains(
					roleBrief.getName())) {

				return true;
			}
		}

		return false;
	}

	private boolean _canViewAllAccounts(UserAccount userAccount) {
		for (RoleBrief roleBrief : userAccount.getRoleBriefs()) {
			String roleBriefName = roleBrief.getName();

			if (roleBriefName.equals(RoleConstants.NAME_LIFERAY_STAFF) ||
				RoleConstants.namesAccountContactManagers.contains(
					roleBriefName)) {

				return true;
			}
		}

		return false;
	}

	private boolean _canViewAllOrders(UserAccount userAccount) {
		if (_isPortalManager(userAccount)) {
			return true;
		}

		for (RoleBrief roleBrief : userAccount.getRoleBriefs()) {
			String roleBriefName = roleBrief.getName();

			if (roleBriefName.equals(
					RoleConstants.NAME_FINANCE_ADMINISTRATOR) ||
				roleBriefName.equals(RoleConstants.NAME_LIFERAY_STAFF)) {

				return true;
			}
		}

		return false;
	}

	private boolean _isPortalManager(UserAccount userAccount) {
		for (RoleBrief roleBrief : userAccount.getRoleBriefs()) {
			String roleBriefName = roleBrief.getName();

			if (roleBriefName.equals(RoleConstants.NAME_ADMINISTRATOR) ||
				roleBriefName.equals(
					RoleConstants.NAME_PROVISIONING_ADMINISTRATOR)) {

				return true;
			}
		}

		return false;
	}

	private boolean _isProvisioningWorker(UserAccount userAccount) {
		for (RoleBrief roleBrief : userAccount.getRoleBriefs()) {
			if (Objects.equals(
					roleBrief.getName(),
					RoleConstants.NAME_PROVISIONING_WORKER)) {

				return true;
			}
		}

		return false;
	}

	@Autowired
	private AccountService _accountService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private UserAccountService _userAccountService;

}