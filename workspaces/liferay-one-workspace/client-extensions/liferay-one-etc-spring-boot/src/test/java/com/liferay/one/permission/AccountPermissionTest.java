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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Amos Fong
 */
@DisplayName("[PERM-ACCOUNTPERMISSION] AccountPermission")
public class AccountPermissionTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_accountPermission, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_accountPermission, "_entitlementService", _entitlementService);
		ReflectionTestUtils.setField(
			_accountPermission, "_userAccountService", _userAccountService);
	}

	@Test
	public void testCheckAccountRoleAllowsProvisioningContactWorker()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_CONTACT_WORKER)
			});

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		Assertions.assertDoesNotThrow(
			() -> _accountPermission.checkAccountRole(
				_EXTERNAL_REFERENCE_CODE, null,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR));
	}

	@Test
	public void testCheckAccountRoleAllowsProvisioningWorker()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_WORKER)
			});

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		Assertions.assertDoesNotThrow(
			() -> _accountPermission.checkAccountRole(
				_EXTERNAL_REFERENCE_CODE, null,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR));
		Assertions.assertFalse(
			_accountPermission.containsAccountRole(
				_EXTERNAL_REFERENCE_CODE,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR, userAccount));
	}

	@Test
	public void testCheckAccountRoleRejectsPartnerAccountAdmin()
		throws Exception {

		_mockPartnerEntitlement(true);

		UserAccount userAccount = _createUserAccount(
			_EXTERNAL_REFERENCE_CODE, RoleConstants.NAME_PARTNER_ACCOUNT_ADMIN);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.UPDATE, null,
				userAccount));

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _accountPermission.checkAccountRole(
				_EXTERNAL_REFERENCE_CODE, null,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR));
	}

	@Test
	public void testCheckAssignMembersAllowsAccountAdministrator()
		throws Exception {

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createUserAccount(
				_EXTERNAL_REFERENCE_CODE,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR)
		);

		Assertions.assertDoesNotThrow(
			() -> _accountPermission.check(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null));
	}

	@Test
	public void testCheckAssignMembersRejectsAccountMember() throws Exception {
		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createUserAccount(
				_EXTERNAL_REFERENCE_CODE, RoleConstants.NAME_ACCOUNT_MEMBER)
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _accountPermission.check(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null));
	}

	@Test
	public void testCheckSyncToJSMAllowsAdministratorAndProvisioningRoles()
		throws Exception {

		for (String roleName :
				new String[] {
					RoleConstants.NAME_ADMINISTRATOR,
					RoleConstants.NAME_PROVISIONING_ADMINISTRATOR,
					RoleConstants.NAME_PROVISIONING_WORKER
				}) {

			UserAccount userAccount = _createUserAccount(null, null);

			userAccount.setRoleBriefs(
				new RoleBrief[] {_createRoleBrief(roleName)});

			Mockito.when(
				_userAccountService.getMyUserAccount(null)
			).thenReturn(
				userAccount
			);

			Assertions.assertDoesNotThrow(
				() -> _accountPermission.checkSyncToJSM(null));
		}
	}

	@Test
	public void testCheckSyncToJSMRejectsLiferayStaffAndAccountAdministrator()
		throws Exception {

		UserAccount userAccount = _createUserAccount(
			_EXTERNAL_REFERENCE_CODE, RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_LIFERAY_STAFF)
			});

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _accountPermission.checkSyncToJSM(null));
	}

	@Test
	public void testCheckSyncToJSMRejectsProvisioningContactWorker()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_CONTACT_WORKER)
			});

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _accountPermission.checkSyncToJSM(null));
	}

	@Test
	public void testCheckViewOrdersRejectsAccountUserWithoutOrderRole()
		throws Exception {

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createUserAccount(_EXTERNAL_REFERENCE_CODE, "Project Requester")
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _accountPermission.checkViewOrders(
				_EXTERNAL_REFERENCE_CODE, null));
	}

	@Test
	public void testContainsAccountRoleAllowsAccountAdministrator() {
		Assertions.assertTrue(
			_accountPermission.containsAccountRole(
				_EXTERNAL_REFERENCE_CODE,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR,
				_createUserAccount(
					_EXTERNAL_REFERENCE_CODE,
					RoleConstants.NAME_ACCOUNT_ADMINISTRATOR)));
	}

	@Test
	public void testContainsAccountRoleAllowsAdministratorWithoutAccount() {
		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_ADMINISTRATOR)
			});

		Assertions.assertTrue(
			_accountPermission.containsAccountRole(
				_EXTERNAL_REFERENCE_CODE,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR, userAccount));
	}

	@Test
	public void testContainsAccountRoleRejectsAccountAdministratorOfAnotherAccount() {
		Assertions.assertFalse(
			_accountPermission.containsAccountRole(
				_EXTERNAL_REFERENCE_CODE,
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR,
				_createUserAccount(
					"ACC-OTHER", RoleConstants.NAME_ACCOUNT_ADMINISTRATOR)));
	}

	@Test
	public void testContainsAllowsAccountAdministratorToUpdate()
		throws Exception {

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.UPDATE, null,
				_createUserAccount(
					_EXTERNAL_REFERENCE_CODE,
					RoleConstants.NAME_ACCOUNT_ADMINISTRATOR)));
	}

	@Test
	public void testContainsAllowsAccountMemberWithoutRoleToView()
		throws Exception {

		UserAccount userAccount = _createUserAccount(
			_EXTERNAL_REFERENCE_CODE, null);

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null, userAccount));

		Mockito.verifyNoInteractions(_accountService, _entitlementService);
	}

	@Test
	public void testContainsAllowsAdministratorWithoutAccount()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_ADMINISTRATOR)
			});

		Assertions.assertTrue(
			_accountPermission.contains(
				null, ActionKeys.ASSIGN_MEMBERS, null, userAccount));
	}

	@Test
	public void testContainsAllowsLiferayStaffToView() throws Exception {
		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_LIFERAY_STAFF)
			});

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null, userAccount));
	}

	@Test
	public void testContainsAllowsOrganizationMemberToView() throws Exception {
		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setOrganizationBriefs(
			new OrganizationBrief[] {_createOrganizationBrief()});

		_mockAccount();

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null, userAccount));
	}

	@Test
	public void testContainsAllowsPartnerAccountManagerOfPartnerAccount()
		throws Exception {

		_mockPartnerEntitlement(true);

		for (String roleName : RoleConstants.namesPartnerAccountManager) {
			UserAccount userAccount = _createUserAccount(
				_EXTERNAL_REFERENCE_CODE, roleName);

			for (String actionId : _ACTION_IDS) {
				Assertions.assertTrue(
					_accountPermission.contains(
						_EXTERNAL_REFERENCE_CODE, actionId, null, userAccount),
					roleName + " " + actionId);
			}
		}
	}

	@Test
	public void testContainsAllowsPartnerRolesToView() throws Exception {
		for (String roleName : RoleConstants.namesPartnerAccountRoles) {
			Assertions.assertTrue(
				_accountPermission.contains(
					_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null,
					_createUserAccount(_EXTERNAL_REFERENCE_CODE, roleName)),
				roleName);
		}
	}

	@Test
	public void testContainsAllowsProvisioningAdministrator() throws Exception {
		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_ADMINISTRATOR)
			});

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
				userAccount));
	}

	@Test
	public void testContainsAllowsProvisioningContactWorkerToAssignMembers()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_CONTACT_WORKER)
			});

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
				userAccount));
	}

	@Test
	public void testContainsAllowsProvisioningContactWorkerToView()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_CONTACT_WORKER)
			});

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null, userAccount));
	}

	@Test
	public void testContainsAllowsProvisioningWorkerToAssignMembers()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_WORKER)
			});

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
				userAccount));
	}

	@Test
	public void testContainsAllowsProvisioningWorkerToView() throws Exception {
		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_WORKER)
			});

		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null, userAccount));
	}

	@Test
	public void testContainsAllowsSSAAdminToAssignMembers() throws Exception {
		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
				_createUserAccount(
					_EXTERNAL_REFERENCE_CODE, RoleConstants.NAME_SSA_ADMIN)));
	}

	@Test
	public void testContainsAllowsSupportRoleToView() throws Exception {
		Assertions.assertTrue(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null,
				_createUserAccount(
					_EXTERNAL_REFERENCE_CODE,
					RoleConstants.NAME_ACCOUNT_MEMBER)));
	}

	@Test
	public void testContainsRejectsAccountAdministratorOfAnotherAccount()
		throws Exception {

		Assertions.assertFalse(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
				_createUserAccount(
					"ACC-2", RoleConstants.NAME_ACCOUNT_ADMINISTRATOR)));
	}

	@Test
	public void testContainsRejectsLiferayStaffToUpdate() throws Exception {
		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_LIFERAY_STAFF)
			});

		_mockAccount();

		Assertions.assertFalse(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.UPDATE, null,
				userAccount));
	}

	@Test
	public void testContainsRejectsOrganizationMemberToAssignMembers()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setOrganizationBriefs(
			new OrganizationBrief[] {_createOrganizationBrief()});

		_mockAccount();

		Assertions.assertFalse(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
				userAccount));

		Mockito.verifyNoInteractions(_accountService);
	}

	@Test
	public void testContainsRejectsPartnerAccountManagerOfNonpartnerAccount()
		throws Exception {

		_mockAccount();
		_mockPartnerEntitlement(false);

		for (String roleName : RoleConstants.namesPartnerAccountManager) {
			UserAccount userAccount = _createUserAccount(
				_EXTERNAL_REFERENCE_CODE, roleName);

			Assertions.assertFalse(
				_accountPermission.contains(
					_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
					userAccount),
				roleName);
			Assertions.assertFalse(
				_accountPermission.contains(
					_EXTERNAL_REFERENCE_CODE, ActionKeys.UPDATE, null,
					userAccount),
				roleName);
		}
	}

	@Test
	public void testContainsRejectsPartnerRolesToAssignMembersAndUpdate()
		throws Exception {

		_mockAccount();
		_mockPartnerEntitlement(true);

		for (String roleName : RoleConstants.namesPartnerAccountRoles) {
			if (RoleConstants.namesPartnerAccountManager.contains(roleName)) {
				continue;
			}

			UserAccount userAccount = _createUserAccount(
				_EXTERNAL_REFERENCE_CODE, roleName);

			Assertions.assertFalse(
				_accountPermission.contains(
					_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null,
					userAccount),
				roleName);
			Assertions.assertFalse(
				_accountPermission.contains(
					_EXTERNAL_REFERENCE_CODE, ActionKeys.UPDATE, null,
					userAccount),
				roleName);
		}
	}

	@Test
	public void testContainsRejectsProvisioningContactWorkerToUpdate()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_CONTACT_WORKER)
			});

		_mockAccount();

		Assertions.assertFalse(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.UPDATE, null,
				userAccount));
	}

	@Test
	public void testContainsRejectsProvisioningWorkerToUpdate()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_WORKER)
			});

		_mockAccount();

		Assertions.assertFalse(
			_accountPermission.contains(
				_EXTERNAL_REFERENCE_CODE, ActionKeys.UPDATE, null,
				userAccount));
	}

	@Test
	public void testContainsViewOrdersAllowsAccountOrderRoles()
		throws Exception {

		for (String roleName : RoleConstants.namesAccountOrderViewers) {
			Assertions.assertTrue(
				_accountPermission.containsViewOrders(
					_EXTERNAL_REFERENCE_CODE, null,
					_createUserAccount(_EXTERNAL_REFERENCE_CODE, roleName)),
				roleName);
		}
	}

	@Test
	public void testContainsViewOrdersAllowsGlobalOrderRoles()
		throws Exception {

		for (String roleName :
				new String[] {
					RoleConstants.NAME_ADMINISTRATOR,
					RoleConstants.NAME_FINANCE_ADMINISTRATOR,
					RoleConstants.NAME_LIFERAY_STAFF,
					RoleConstants.NAME_PROVISIONING_ADMINISTRATOR
				}) {

			UserAccount userAccount = _createUserAccount(null, null);

			userAccount.setRoleBriefs(
				new RoleBrief[] {_createRoleBrief(roleName)});

			Assertions.assertTrue(
				_accountPermission.containsViewOrders(
					_EXTERNAL_REFERENCE_CODE, null, userAccount),
				roleName);
		}
	}

	@Test
	public void testContainsViewOrdersAllowsOrganizationMember()
		throws Exception {

		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setOrganizationBriefs(
			new OrganizationBrief[] {_createOrganizationBrief()});

		_mockAccount();

		Assertions.assertTrue(
			_accountPermission.containsViewOrders(
				_EXTERNAL_REFERENCE_CODE, null, userAccount));
	}

	@Test
	public void testContainsViewOrdersRejectsAccountUserWithoutOrderRole()
		throws Exception {

		for (String roleName :
				new String[] {
					"Account App Publisher", "Project Requester", null
				}) {

			UserAccount userAccount = _createUserAccount(
				_EXTERNAL_REFERENCE_CODE, roleName);

			userAccount.setOrganizationBriefs(
				new OrganizationBrief[] {_createOrganizationBrief()});

			Assertions.assertFalse(
				_accountPermission.containsViewOrders(
					_EXTERNAL_REFERENCE_CODE, null, userAccount),
				String.valueOf(roleName));
		}

		Mockito.verifyNoInteractions(_accountService);
	}

	@Test
	public void testContainsViewOrdersRejectsAccountUserWithoutRoleBriefs()
		throws Exception {

		UserAccount userAccount = _createUserAccount(
			_EXTERNAL_REFERENCE_CODE, null);

		AccountBrief[] accountBriefs = userAccount.getAccountBriefs();

		accountBriefs[0].setRoleBriefs((RoleBrief[])null);

		Assertions.assertFalse(
			_accountPermission.containsViewOrders(
				_EXTERNAL_REFERENCE_CODE, null, userAccount));
	}

	@Test
	public void testContainsViewOrdersRejectsOtherUsers() throws Exception {
		UserAccount userAccount = _createUserAccount(null, null);

		userAccount.setRoleBriefs(
			new RoleBrief[] {
				_createRoleBrief(RoleConstants.NAME_PROVISIONING_WORKER)
			});

		_mockAccount();

		Assertions.assertFalse(
			_accountPermission.containsViewOrders(
				_EXTERNAL_REFERENCE_CODE, null, userAccount));
	}

	private OrganizationBrief _createOrganizationBrief() {
		OrganizationBrief organizationBrief = new OrganizationBrief();

		organizationBrief.setId(_ORGANIZATION_ID);

		return organizationBrief;
	}

	private RoleBrief _createRoleBrief(String name) {
		RoleBrief roleBrief = new RoleBrief();

		roleBrief.setName(name);

		return roleBrief;
	}

	private UserAccount _createUserAccount(
		String accountExternalReferenceCode, String accountRoleName) {

		UserAccount userAccount = new UserAccount();

		userAccount.setAccountBriefs(new AccountBrief[0]);
		userAccount.setOrganizationBriefs(new OrganizationBrief[0]);
		userAccount.setRoleBriefs(new RoleBrief[0]);

		if (accountExternalReferenceCode == null) {
			return userAccount;
		}

		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setExternalReferenceCode(accountExternalReferenceCode);
		accountBrief.setId(_ACCOUNT_ID);

		if (accountRoleName == null) {
			accountBrief.setRoleBriefs(new RoleBrief[0]);
		}
		else {
			accountBrief.setRoleBriefs(
				new RoleBrief[] {_createRoleBrief(accountRoleName)});
		}

		userAccount.setAccountBriefs(new AccountBrief[] {accountBrief});

		return userAccount;
	}

	private void _mockAccount() throws Exception {
		Account account = new Account();

		account.setOrganizationIds(new Long[] {_ORGANIZATION_ID});

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);
	}

	private void _mockPartnerEntitlement(boolean partner) throws Exception {
		Mockito.when(
			_entitlementService.hasEntitlement(
				_ACCOUNT_ID, EntitlementConstants.NAME_PARTNER)
		).thenReturn(
			partner
		);
	}

	private static final long _ACCOUNT_ID = 33333;

	private static final String[] _ACTION_IDS = {
		ActionKeys.ASSIGN_MEMBERS, ActionKeys.UPDATE, ActionKeys.VIEW
	};

	private static final String _EXTERNAL_REFERENCE_CODE = "ACC-1";

	private static final long _ORGANIZATION_ID = 44444;

	private final AccountPermission _accountPermission =
		new AccountPermission();
	private final AccountService _accountService = Mockito.mock(
		AccountService.class);
	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}