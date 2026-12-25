/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.one.CacheConfiguration;
import com.liferay.one.exception.NoSuchAccountException;
import com.liferay.one.model.AccountSupportInfo;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.aop.framework.ProxyFactory;
import org.springframework.cache.annotation.AnnotationCacheOperationSource;
import org.springframework.cache.interceptor.CacheInterceptor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-ACCOUNTSUPPORTINFOSERVICE] AccountSupportInfoService")
public class AccountSupportInfoServiceTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_accountSupportInfoService, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_accountSupportInfoService, "_commerceOrderService",
			_commerceOrderService);
	}

	@Test
	public void testGetAccountSupportInfo() throws Exception {
		Account account = new Account();

		account.setDefaultBillingAddressId(_threadLocalRandom.nextLong());
		account.setId(_threadLocalRandom.nextLong());

		Mockito.when(
			_accountService.getAccount(_accountExternalReferenceCode)
		).thenReturn(
			account
		);

		AccountSupportInfo accountSupportInfo = new AccountSupportInfo(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));

		Mockito.when(
			_commerceOrderService.getAccountSupportInfo(
				account.getId(), account.getDefaultBillingAddressId())
		).thenReturn(
			accountSupportInfo
		);

		Assertions.assertSame(
			accountSupportInfo,
			_accountSupportInfoService.getAccountSupportInfo(
				_accountExternalReferenceCode));
	}

	@Test
	public void testGetAccountSupportInfoReadsTheAccountOnceForRepeatedCalls()
		throws Exception {

		Account account = new Account();

		account.setId(_threadLocalRandom.nextLong());

		Mockito.when(
			_accountService.getAccount(_accountExternalReferenceCode)
		).thenReturn(
			account
		);

		AccountSupportInfo accountSupportInfo = new AccountSupportInfo(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));

		Mockito.when(
			_commerceOrderService.getAccountSupportInfo(account.getId(), null)
		).thenReturn(
			accountSupportInfo
		);

		CacheConfiguration cacheConfiguration = new CacheConfiguration();
		CacheInterceptor cacheInterceptor = new CacheInterceptor();

		cacheInterceptor.setCacheManager(cacheConfiguration.cacheManager());
		cacheInterceptor.setCacheOperationSource(
			new AnnotationCacheOperationSource());

		cacheInterceptor.afterPropertiesSet();
		cacheInterceptor.afterSingletonsInstantiated();

		ProxyFactory proxyFactory = new ProxyFactory(
			_accountSupportInfoService);

		proxyFactory.addAdvice(cacheInterceptor);
		proxyFactory.setProxyTargetClass(true);

		AccountSupportInfoService accountSupportInfoService =
			(AccountSupportInfoService)proxyFactory.getProxy();

		Assertions.assertSame(
			accountSupportInfo,
			accountSupportInfoService.getAccountSupportInfo(
				_accountExternalReferenceCode));
		Assertions.assertSame(
			accountSupportInfo,
			accountSupportInfoService.getAccountSupportInfo(
				_accountExternalReferenceCode));

		Mockito.verify(
			_accountService
		).getAccount(
			_accountExternalReferenceCode
		);
	}

	@Test
	public void testGetAccountSupportInfoWhenTheAccountDefaultBillingAddressIdIsNull()
		throws Exception {

		Account account = new Account();

		account.setId(_threadLocalRandom.nextLong());

		Mockito.when(
			_accountService.getAccount(_accountExternalReferenceCode)
		).thenReturn(
			account
		);

		AccountSupportInfo accountSupportInfo = new AccountSupportInfo(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));

		Mockito.when(
			_commerceOrderService.getAccountSupportInfo(account.getId(), null)
		).thenReturn(
			accountSupportInfo
		);

		Assertions.assertSame(
			accountSupportInfo,
			_accountSupportInfoService.getAccountSupportInfo(
				_accountExternalReferenceCode));
	}

	@Test
	public void testGetAccountSupportInfoWhenTheAccountDoesNotExist()
		throws Exception {

		Mockito.when(
			_accountService.getAccount(_accountExternalReferenceCode)
		).thenThrow(
			new NoSuchAccountException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertThrows(
			NoSuchAccountException.class,
			() -> _accountSupportInfoService.getAccountSupportInfo(
				_accountExternalReferenceCode));

		Mockito.verifyNoInteractions(_commerceOrderService);
	}

	private final String _accountExternalReferenceCode = String.valueOf(
		UUID.randomUUID());
	private final AccountService _accountService = Mockito.mock(
		AccountService.class);
	private final AccountSupportInfoService _accountSupportInfoService =
		new AccountSupportInfoService();
	private final CommerceOrderService _commerceOrderService = Mockito.mock(
		CommerceOrderService.class);
	private final ThreadLocalRandom _threadLocalRandom =
		ThreadLocalRandom.current();

}