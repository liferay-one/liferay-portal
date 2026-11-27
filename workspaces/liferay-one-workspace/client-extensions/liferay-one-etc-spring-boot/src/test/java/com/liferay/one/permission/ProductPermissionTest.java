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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Beatriz Costa
 */
@DisplayName("[PERM-PRODUCTPERMISSION] ProductPermission")
public class ProductPermissionTest {

	@BeforeEach
	public void setUp() {
		_productPermission = new ProductPermission();

		ReflectionTestUtils.setField(
			_productPermission, "_userAccountService", _userAccountService);
	}

	@Test
	public void testCheckAllowsCatalogAccountMember() throws Exception {
		_whenGetMyUserAccount(_ACCOUNT_ID);

		_productPermission.check(_jwt, _createProduct(_ACCOUNT_ID));
	}

	@Test
	public void testCheckDeniesMissingCatalog() throws Exception {
		_whenGetMyUserAccount(_ACCOUNT_ID);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productPermission.check(_jwt, new Product()));
	}

	@Test
	public void testCheckDeniesOtherAccount() throws Exception {
		_whenGetMyUserAccount(99L);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productPermission.check(_jwt, _createProduct(_ACCOUNT_ID)));
	}

	@Test
	public void testCheckDeniesUserWithoutAccounts() throws Exception {
		Mockito.when(
			_userAccountService.getMyUserAccount(_jwt)
		).thenReturn(
			new UserAccount()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productPermission.check(_jwt, _createProduct(_ACCOUNT_ID)));
	}

	private Product _createProduct(long accountId) {
		Product product = new Product();

		Catalog catalog = new Catalog();

		catalog.setAccountId(() -> accountId);

		product.setCatalog(() -> catalog);

		return product;
	}

	private void _whenGetMyUserAccount(long accountId) throws Exception {
		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setId(accountId);

		UserAccount userAccount = new UserAccount();

		userAccount.setAccountBriefs(new AccountBrief[] {accountBrief});

		Mockito.when(
			_userAccountService.getMyUserAccount(_jwt)
		).thenReturn(
			userAccount
		);
	}

	private static final long _ACCOUNT_ID = 42L;

	private final Jwt _jwt = Mockito.mock(Jwt.class);
	private ProductPermission _productPermission;
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}