/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.permission;

import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Catalog;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.one.service.UserAccountService;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * @author Beatriz Costa
 */
@Component
public class ProductPermission {

	public void check(Jwt jwt, Product product) throws Exception {
		if (!_contains(product, _userAccountService.getMyUserAccount(jwt))) {
			throw new PrincipalException();
		}
	}

	private boolean _contains(Product product, UserAccount userAccount) {
		Catalog catalog = product.getCatalog();

		if (catalog == null) {
			return false;
		}

		AccountBrief[] accountBriefs = userAccount.getAccountBriefs();

		if (accountBriefs == null) {
			return false;
		}

		for (AccountBrief accountBrief : accountBriefs) {
			if (Objects.equals(accountBrief.getId(), catalog.getAccountId())) {
				return true;
			}
		}

		return false;
	}

	@Autowired
	private UserAccountService _userAccountService;

}