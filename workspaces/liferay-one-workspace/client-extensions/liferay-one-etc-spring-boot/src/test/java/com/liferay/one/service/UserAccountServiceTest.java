/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.client.extension.util.spring.boot3.client.LiferayOAuth2AccessTokenManager;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.admin.user.client.problem.Problem;
import com.liferay.headless.admin.user.client.resource.v1_0.UserAccountResource;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.OktaUnavailableException;
import com.liferay.one.okta.model.OktaUser;
import com.liferay.one.okta.service.OktaService;
import com.liferay.one.util.UserAccountUtil;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * @author Ryan Schuhler
 */
public class UserAccountServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		UserAccountResource.Builder builder = Mockito.mock(
			UserAccountResource.Builder.class, Mockito.RETURNS_SELF);

		Mockito.when(
			builder.build()
		).thenReturn(
			_userAccountResource
		);

		_userAccountResourceMockedStatic.when(
			UserAccountResource::builder
		).thenReturn(
			builder
		);

		ReflectionTestUtils.setField(
			_userAccountService, "_liferayOAuth2AccessTokenManager",
			Mockito.mock(LiferayOAuth2AccessTokenManager.class));
		ReflectionTestUtils.setField(
			_userAccountService, "lxcDXPMainDomain", "localhost:8080");
		ReflectionTestUtils.setField(
			_userAccountService, "_oktaService", _oktaService);
	}

	@AfterEach
	public void tearDown() {
		RequestContextHolder.resetRequestAttributes();

		_userAccountResourceMockedStatic.close();
	}

	@Test
	public void testAddUserAccountKeepsGeneratedERCWhenOktaContactHasNoUUID()
		throws Exception {

		Mockito.when(
			_oktaService.fetchContactByEmailAddress(_EMAIL_ADDRESS)
		).thenReturn(
			Mockito.mock(OktaUser.class)
		);

		UserAccount userAccount = _addUserAccount();

		Assertions.assertNull(userAccount.getExternalReferenceCode());
		Assertions.assertNull(UserAccountUtil.getUuid(userAccount));

		Mockito.verify(
			_userAccountResource, Mockito.never()
		).getUserAccountByExternalReferenceCode(
			Mockito.any()
		);
	}

	@Test
	public void testAddUserAccountKeepsGeneratedERCWhenOktaFails()
		throws Exception {

		Mockito.when(
			_oktaService.fetchContactByEmailAddress(_EMAIL_ADDRESS)
		).thenThrow(
			new OktaUnavailableException("Okta is unavailable")
		);

		UserAccount userAccount = _addUserAccount();

		Assertions.assertNull(userAccount.getExternalReferenceCode());
		Assertions.assertNull(UserAccountUtil.getUuid(userAccount));
	}

	@Test
	public void testAddUserAccountKeepsGeneratedERCWhenOktaHasNoContact()
		throws Exception {

		UserAccount userAccount = _addUserAccount();

		Assertions.assertNull(userAccount.getExternalReferenceCode());
		Assertions.assertNull(UserAccountUtil.getUuid(userAccount));
	}

	@Test
	public void testAddUserAccountKeepsGeneratedERCWhenUUIDIsInUse()
		throws Exception {

		_whenOktaContact();

		Mockito.when(
			_userAccountResource.getUserAccountByExternalReferenceCode(
				_OKTA_UUID)
		).thenReturn(
			_createUserAccount(_USER_ID)
		);

		UserAccount userAccount = _addUserAccount();

		Assertions.assertNull(userAccount.getExternalReferenceCode());
		Assertions.assertNull(UserAccountUtil.getUuid(userAccount));
	}

	@Test
	public void testAddUserAccountKeepsGeneratedERCWhenUserLookupFails()
		throws Exception {

		_whenOktaContact();

		Problem problem = new Problem();

		problem.setStatus("INTERNAL_SERVER_ERROR");

		Mockito.when(
			_userAccountResource.getUserAccountByExternalReferenceCode(
				_OKTA_UUID)
		).thenThrow(
			new Problem.ProblemException(problem)
		);

		UserAccount userAccount = _addUserAccount();

		Assertions.assertNull(userAccount.getExternalReferenceCode());
		Assertions.assertNull(UserAccountUtil.getUuid(userAccount));
	}

	@Test
	public void testAddUserAccountUsesOktaUUIDAsERC() throws Exception {
		_whenOktaContact();

		Problem problem = new Problem();

		problem.setStatus("NOT_FOUND");

		Mockito.when(
			_userAccountResource.getUserAccountByExternalReferenceCode(
				_OKTA_UUID)
		).thenThrow(
			new Problem.ProblemException(problem)
		);

		UserAccount userAccount = _addUserAccount();

		Assertions.assertEquals(
			_OKTA_UUID, userAccount.getExternalReferenceCode());
		Assertions.assertEquals(
			_OKTA_UUID, UserAccountUtil.getUuid(userAccount));
	}

	@Test
	public void testFetchUserAccount() throws Exception {
		UserAccount userAccount = _createUserAccount(_USER_ID);

		Mockito.when(
			_userAccountResource.getUserAccount(_USER_ID)
		).thenReturn(
			userAccount
		);

		Assertions.assertSame(
			userAccount, _userAccountService.fetchUserAccount(_USER_ID));
	}

	@Test
	public void testFetchUserAccountReturnsNullWhenUserDoesNotExist()
		throws Exception {

		Problem problem = new Problem();

		problem.setStatus("NOT_FOUND");

		Mockito.when(
			_userAccountResource.getUserAccount(_USER_ID)
		).thenThrow(
			new Problem.ProblemException(problem)
		);

		Assertions.assertNull(_userAccountService.fetchUserAccount(_USER_ID));
	}

	@Test
	public void testGetMyUserAccountIgnoresOwnUserID() throws Exception {
		_whenMyUserAccount(RoleConstants.NAME_ADMINISTRATOR);
		_setRequest("GET", _USER_ID);

		UserAccount userAccount = _userAccountService.getMyUserAccount(_jwt);

		Assertions.assertEquals(_USER_ID, userAccount.getId());

		Mockito.verify(
			_userAccountResource, Mockito.never()
		).getUserAccount(
			Mockito.anyLong()
		);
	}

	@Test
	public void testGetMyUserAccountRejectsNonadministrator() throws Exception {
		_whenMyUserAccount(RoleConstants.NAME_PROVISIONING_ADMINISTRATOR);
		_setRequest("GET", _DO_AS_USER_ID);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _userAccountService.getMyUserAccount(_jwt));
	}

	@Test
	public void testGetMyUserAccountReturnsImpersonatedUser() throws Exception {
		Mockito.when(
			_userAccountResource.getUserAccount(_DO_AS_USER_ID)
		).thenReturn(
			_createUserAccount(_DO_AS_USER_ID)
		);

		_whenMyUserAccount(RoleConstants.NAME_ADMINISTRATOR);
		_setRequest("GET", _DO_AS_USER_ID);

		UserAccount userAccount = _userAccountService.getMyUserAccount(_jwt);

		Assertions.assertEquals(_DO_AS_USER_ID, userAccount.getId());
		Assertions.assertSame(
			userAccount, _userAccountService.getMyUserAccount(_jwt));

		Mockito.verify(
			_userAccountResource
		).getMyUserAccount();

		Mockito.verify(
			_userAccountResource
		).getUserAccount(
			_DO_AS_USER_ID
		);
	}

	@Test
	public void testGetMyUserAccountReturnsRealUserWithoutDoAsUserID()
		throws Exception {

		_whenMyUserAccount(RoleConstants.NAME_ADMINISTRATOR);

		UserAccount userAccount = _userAccountService.getMyUserAccount(_jwt);

		Assertions.assertEquals(_USER_ID, userAccount.getId());

		_setRequest("GET", null);

		userAccount = _userAccountService.getMyUserAccount(_jwt);

		Assertions.assertEquals(_USER_ID, userAccount.getId());
	}

	private UserAccount _addUserAccount() throws Exception {
		_userAccountService.addUserAccount(_EMAIL_ADDRESS, "Test", "Test");

		ArgumentCaptor<UserAccount> argumentCaptor = ArgumentCaptor.forClass(
			UserAccount.class);

		Mockito.verify(
			_userAccountResource
		).postUserAccount(
			Mockito.isNull(), Mockito.isNull(), argumentCaptor.capture()
		);

		return argumentCaptor.getValue();
	}

	private UserAccount _createUserAccount(long id, String... roleNames) {
		UserAccount userAccount = new UserAccount();

		userAccount.setId(id);

		RoleBrief[] roleBriefs = new RoleBrief[roleNames.length];

		for (int i = 0; i < roleNames.length; i++) {
			RoleBrief roleBrief = new RoleBrief();

			roleBrief.setName(roleNames[i]);

			roleBriefs[i] = roleBrief;
		}

		userAccount.setRoleBriefs(roleBriefs);

		return userAccount;
	}

	private void _setRequest(String method, Long doAsUserId) {
		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest(method, "/projects");

		if (doAsUserId != null) {
			mockHttpServletRequest.setParameter(
				"doAsUserId", String.valueOf(doAsUserId));
		}

		RequestContextHolder.setRequestAttributes(
			new ServletRequestAttributes(mockHttpServletRequest));
	}

	private void _whenMyUserAccount(String roleName) throws Exception {
		Mockito.when(
			_userAccountResource.getMyUserAccount()
		).thenReturn(
			_createUserAccount(_USER_ID, roleName)
		);
	}

	private void _whenOktaContact() throws Exception {
		OktaUser oktaUser = Mockito.mock(OktaUser.class);

		Mockito.when(
			oktaUser.getUuid()
		).thenReturn(
			_OKTA_UUID
		);

		Mockito.when(
			_oktaService.fetchContactByEmailAddress(_EMAIL_ADDRESS)
		).thenReturn(
			oktaUser
		);
	}

	private static final long _DO_AS_USER_ID = 200L;

	private static final String _EMAIL_ADDRESS = "test@example.com";

	private static final String _OKTA_UUID = "okta-uuid";

	private static final long _USER_ID = 100L;

	private final Jwt _jwt = Mockito.mock(Jwt.class);
	private final OktaService _oktaService = Mockito.mock(OktaService.class);
	private final UserAccountResource _userAccountResource = Mockito.mock(
		UserAccountResource.class);
	private final MockedStatic<UserAccountResource>
		_userAccountResourceMockedStatic = Mockito.mockStatic(
			UserAccountResource.class);
	private final UserAccountService _userAccountService =
		new UserAccountService();

}