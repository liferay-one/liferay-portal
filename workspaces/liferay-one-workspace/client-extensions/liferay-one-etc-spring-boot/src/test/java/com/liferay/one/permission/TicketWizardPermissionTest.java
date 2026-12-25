/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.permission;

import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.service.UserAccountService;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;

import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[PERM-TICKETWIZARDPERMISSION] TicketWizardPermission")
public class TicketWizardPermissionTest {

	@Test
	public void testCheckAsksTheProjectPermissionForAUserWithoutRoles()
		throws Exception {

		TicketWizardPermission ticketWizardPermission =
			_createTicketWizardPermission(new RoleBrief[0]);

		ticketWizardPermission.check(_PROJECT_ERC, null);

		Mockito.verify(
			_projectPermission
		).check(
			ActionKeys.UPDATE, null, _PROJECT_ERC
		);
	}

	@Test
	public void testCheckAsksTheProjectPermissionForAnAccountAdministrator()
		throws Exception {

		TicketWizardPermission ticketWizardPermission =
			_createTicketWizardPermission(
				_createRoleBriefs(RoleConstants.NAME_ACCOUNT_ADMINISTRATOR));

		ticketWizardPermission.check(_PROJECT_ERC, null);

		Mockito.verify(
			_projectPermission
		).check(
			ActionKeys.UPDATE, null, _PROJECT_ERC
		);
	}

	@Test
	public void testCheckAsksTheProjectPermissionWhenTheRolesAreAbsent()
		throws Exception {

		TicketWizardPermission ticketWizardPermission =
			_createTicketWizardPermission(null);

		ticketWizardPermission.check(_PROJECT_ERC, null);

		Mockito.verify(
			_projectPermission
		).check(
			ActionKeys.UPDATE, null, _PROJECT_ERC
		);
	}

	@Test
	public void testCheckGrantsLiferayStaffWithoutTheProjectPermission()
		throws Exception {

		TicketWizardPermission ticketWizardPermission =
			_createTicketWizardPermission(
				_createRoleBriefs(RoleConstants.NAME_LIFERAY_STAFF));

		ticketWizardPermission.check(_PROJECT_ERC, null);

		Mockito.verifyNoInteractions(_projectPermission);
	}

	@Test
	public void testCheckGrantsProvisioningWorkerWithoutTheProjectPermission()
		throws Exception {

		TicketWizardPermission ticketWizardPermission =
			_createTicketWizardPermission(
				_createRoleBriefs(
					RoleConstants.NAME_ACCOUNT_ADMINISTRATOR,
					RoleConstants.NAME_PROVISIONING_WORKER));

		ticketWizardPermission.check(_PROJECT_ERC, null);

		Mockito.verifyNoInteractions(_projectPermission);
	}

	@Test
	public void testCheckThrowsWhenTheProjectPermissionDenies()
		throws Exception {

		TicketWizardPermission ticketWizardPermission =
			_createTicketWizardPermission(new RoleBrief[0]);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_projectPermission
		).check(
			ActionKeys.UPDATE, null, _PROJECT_ERC
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> ticketWizardPermission.check(_PROJECT_ERC, null));
	}

	private RoleBrief[] _createRoleBriefs(String... roleNames) {
		RoleBrief[] roleBriefs = new RoleBrief[roleNames.length];

		for (int i = 0; i < roleNames.length; i++) {
			RoleBrief roleBrief = new RoleBrief();

			roleBrief.setName(roleNames[i]);

			roleBriefs[i] = roleBrief;
		}

		return roleBriefs;
	}

	private TicketWizardPermission _createTicketWizardPermission(
			RoleBrief[] roleBriefs)
		throws Exception {

		TicketWizardPermission ticketWizardPermission =
			new TicketWizardPermission();

		UserAccount userAccount = new UserAccount();

		userAccount.setRoleBriefs(roleBriefs);

		UserAccountService userAccountService = Mockito.mock(
			UserAccountService.class);

		Mockito.when(
			userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);

		ReflectionTestUtils.setField(
			ticketWizardPermission, "_projectPermission", _projectPermission);
		ReflectionTestUtils.setField(
			ticketWizardPermission, "_userAccountService", userAccountService);

		return ticketWizardPermission;
	}

	private static final String _PROJECT_ERC = String.valueOf(
		UUID.randomUUID());

	private final ProjectPermission _projectPermission = Mockito.mock(
		ProjectPermission.class);

}