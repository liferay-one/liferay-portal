/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.permission;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.util.UserAccountUtil;
import com.liferay.portal.kernel.security.permission.ActionKeys;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * @author Ibai Ruiz
 */
@Component
public class TicketWizardPermission {

	public void check(String externalReferenceCode, Jwt jwt) throws Exception {
		UserAccount userAccount = _userAccountService.getMyUserAccount(jwt);

		if (UserAccountUtil.hasRole(
				userAccount, RoleConstants.NAME_LIFERAY_STAFF,
				RoleConstants.NAME_PROVISIONING_WORKER)) {

			return;
		}

		_projectPermission.check(ActionKeys.UPDATE, jwt, externalReferenceCode);
	}

	@Autowired
	private ProjectPermission _projectPermission;

	@Autowired
	private UserAccountService _userAccountService;

}