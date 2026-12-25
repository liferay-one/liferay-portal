/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.one.model.AccountSupportInfo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * @author Ibai Ruiz
 */
@Component
public class AccountSupportInfoService {

	@Cacheable("accountSupportInfo")
	public AccountSupportInfo getAccountSupportInfo(
			String accountExternalReferenceCode)
		throws Exception {

		Account account = _accountService.getAccount(
			accountExternalReferenceCode);

		return _commerceOrderService.getAccountSupportInfo(
			account.getId(), account.getDefaultBillingAddressId());
	}

	@Autowired
	private AccountService _accountService;

	@Autowired
	private CommerceOrderService _commerceOrderService;

}