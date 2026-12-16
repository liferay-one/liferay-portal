/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.model.Property;
import com.liferay.one.okta.service.OktaService;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Allen Ziegenfus
 */
@DisplayName("[SVC-CLOUDNATIVEOKTASERVICE] CloudNativeOktaService")
public class CloudNativeOktaServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		_cloudNativeOktaService = new CloudNativeOktaService();

		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_backfillEnabled", true);
		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_devOpsGroupId", _devOpsGroupId);
		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_devOpsGroupName", _devOpsGroupName);
		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_groupCreatedPubsubSubscriberEnabled",
			true);
		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_oktaService", _oktaService);
		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_propertyService", _propertyService);
		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_userAccountService",
			_userAccountService);

		_account = new Account();

		_account.setExternalReferenceCode(_accountExternalReferenceCode);
		_account.setId(_accountId);

		Mockito.when(
			_accountService.fetchAccount(_accountId)
		).thenReturn(
			_account
		);
	}

	@Test
	public void testAddGroupMembersAddsOnlyTheUsersWithTheRole()
		throws Exception {

		UserAccount userAccount1 = _createUserAccount(
			RoleConstants.NAME_CNE_TASKS);
		UserAccount userAccount2 = _createUserAccount(
			RoleConstants.NAME_CNE_MONITORING);

		Mockito.when(
			_userAccountService.getAccountUserAccounts(_accountId)
		).thenReturn(
			List.of(userAccount1, userAccount2)
		);

		_cloudNativeOktaService.addGroupMembers(
			_account, CloudNativeApplicationConstants.KEY_TASKS, _groupId);

		Mockito.verify(
			_oktaService
		).addUserToGroupById(
			userAccount1.getEmailAddress(), _groupId
		);
		Mockito.verify(
			_oktaService, Mockito.never()
		).addUserToGroupById(
			userAccount2.getEmailAddress(), _groupId
		);
	}

	@Test
	public void testAddGroupMembersThrowsAfterAddingTheOtherUsers()
		throws Exception {

		UserAccount userAccount1 = _createUserAccount(
			RoleConstants.NAME_CNE_VIEWER);
		UserAccount userAccount2 = _createUserAccount(
			RoleConstants.NAME_CNE_VIEWER);

		Mockito.when(
			_userAccountService.getAccountUserAccounts(_accountId)
		).thenReturn(
			List.of(userAccount1, userAccount2)
		);

		Mockito.doThrow(
			new RuntimeException()
		).when(
			_oktaService
		).addUserToGroupById(
			userAccount1.getEmailAddress(), _groupId
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _cloudNativeOktaService.addGroupMembers(
				_account, CloudNativeApplicationConstants.KEY_VIEWER,
				_groupId));

		Mockito.verify(
			_oktaService
		).addUserToGroupById(
			userAccount2.getEmailAddress(), _groupId
		);
	}

	@Test
	public void testAddGroupMembersIgnoresAnUnknownApplicationKey()
		throws Exception {

		_cloudNativeOktaService.addGroupMembers(
			_account, _randomString(), _groupId);

		Mockito.verifyNoInteractions(_oktaService, _userAccountService);
	}

	@Test
	public void testCreateApplicationSendsTheDevOpsGroupAndTheGroupPrefix()
		throws Exception {

		_cloudNativeOktaService.createApplication(_account, _subdomain);

		Mockito.verify(
			_oktaService
		).createApplication(
			_accountExternalReferenceCode, List.of(_devOpsGroupName),
			List.of(_devOpsGroupName), List.of("cne-" + _subdomain + "-"),
			_subdomain
		);
	}

	@Test
	public void testGetApplicationKeysReturnsTheKeysWithAGroupID()
		throws Exception {

		Mockito.when(
			_propertyService.getAccountProperties(_accountId)
		).thenReturn(
			List.of(
				_createGroupProperty(
					CloudNativeApplicationConstants.KEY_TASKS, _randomString()),
				_createGroupProperty(
					CloudNativeApplicationConstants.KEY_CD, ""),
				_createProperty(_randomString(), _randomString()))
		);

		Assertions.assertEquals(
			List.of(CloudNativeApplicationConstants.KEY_TASKS),
			_cloudNativeOktaService.getApplicationKeys(_account));
	}

	@Test
	public void testGetGroupName() {
		Assertions.assertEquals(
			"cne-" + _subdomain + "-monitoring",
			_cloudNativeOktaService.getGroupName(
				CloudNativeApplicationConstants.KEY_MONITORING, _subdomain));
	}

	@Test
	public void testOnApplicationReadyDoesNothingWhenTheBackfillIsDisabled()
		throws Exception {

		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_backfillEnabled", false);

		_cloudNativeOktaService.onApplicationReady();

		Mockito.verifyNoInteractions(_oktaService, _propertyService);
	}

	@Test
	public void testOnApplicationReadyDoesNothingWhenTheSubscriberIsDisabled()
		throws Exception {

		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_groupCreatedPubsubSubscriberEnabled",
			false);

		_cloudNativeOktaService.onApplicationReady();

		Mockito.verifyNoInteractions(_oktaService, _propertyService);
	}

	@Test
	public void testOnApplicationReadyProvisionsTheAccounts() throws Exception {
		_mockAccount(_oktaApplicationId);

		_cloudNativeOktaService.onApplicationReady();

		_verifyProvisioned(CloudNativeApplicationConstants.KEYS);
	}

	@Test
	public void testProvisionAccountsCreatesOnlyTheMissingGroups()
		throws Exception {

		_mockAccount(
			_oktaApplicationId,
			_createGroupProperty(
				CloudNativeApplicationConstants.KEY_CD, _randomString()),
			_createGroupProperty(
				CloudNativeApplicationConstants.KEY_VIEWER, _randomString()));

		Assertions.assertEquals(
			List.of(_accountExternalReferenceCode),
			_cloudNativeOktaService.provisionAccounts());

		_verifyProvisioned(
			List.of(
				CloudNativeApplicationConstants.KEY_MONITORING,
				CloudNativeApplicationConstants.KEY_TASKS));
	}

	@Test
	public void testProvisionAccountsProvisionsAnAccountWithoutGroups()
		throws Exception {

		_mockAccount(_oktaApplicationId);

		Assertions.assertEquals(
			List.of(_accountExternalReferenceCode),
			_cloudNativeOktaService.provisionAccounts());

		_verifyProvisioned(CloudNativeApplicationConstants.KEYS);
	}

	@Test
	public void testProvisionAccountsSkipsAMissingAccount() throws Exception {
		_mockAccount(_oktaApplicationId);

		Mockito.when(
			_accountService.fetchAccount(_accountId)
		).thenReturn(
			null
		);

		Assertions.assertEquals(
			List.of(), _cloudNativeOktaService.provisionAccounts());

		Mockito.verifyNoInteractions(_oktaService);
	}

	@Test
	public void testProvisionAccountsSkipsAnAccountWithAllGroups()
		throws Exception {

		List<Property> properties = new ArrayList<>();

		for (String applicationKey : CloudNativeApplicationConstants.KEYS) {
			properties.add(
				_createGroupProperty(applicationKey, _randomString()));
		}

		_mockAccount(_oktaApplicationId, properties.toArray(new Property[0]));

		Assertions.assertEquals(
			List.of(), _cloudNativeOktaService.provisionAccounts());

		Mockito.verifyNoInteractions(_oktaService);
	}

	@Test
	public void testProvisionAccountsSkipsAnAccountWithoutOktaApplication()
		throws Exception {

		_mockAccount("");

		Assertions.assertEquals(
			List.of(), _cloudNativeOktaService.provisionAccounts());

		Mockito.verifyNoInteractions(_oktaService);
	}

	@Test
	public void testProvisionAccountsDoesNothingWhenTheSubscriberIsDisabled()
		throws Exception {

		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_groupCreatedPubsubSubscriberEnabled",
			false);

		Assertions.assertEquals(
			List.of(), _cloudNativeOktaService.provisionAccounts());

		Mockito.verifyNoInteractions(_oktaService, _propertyService);
	}

	@Test
	public void testProvisionAccountsWithoutDevOpsGroupIDStillCreatesGroups()
		throws Exception {

		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_devOpsGroupId", "");

		_mockAccount(_oktaApplicationId);

		_cloudNativeOktaService.provisionAccounts();

		Mockito.verify(
			_oktaService, Mockito.never()
		).assignGroupToApplication(
			Mockito.anyString(), Mockito.anyString()
		);

		List<String> applicationKeys = CloudNativeApplicationConstants.KEYS;

		Mockito.verify(
			_oktaService, Mockito.times(applicationKeys.size())
		).createGroup(
			Mockito.eq(_accountExternalReferenceCode),
			Mockito.eq(_oktaApplicationId), Mockito.anyString(),
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testProvisionGroupsDoesNothingWhenTheSubscriberIsDisabled()
		throws Exception {

		ReflectionTestUtils.setField(
			_cloudNativeOktaService, "_groupCreatedPubsubSubscriberEnabled",
			false);

		_cloudNativeOktaService.provisionGroups(_account, _oktaApplicationId);

		Mockito.verifyNoInteractions(_oktaService, _propertyService);
	}

	@Test
	public void testProvisionGroupsDoesNothingWithoutSubdomain()
		throws Exception {

		_cloudNativeOktaService.provisionGroups(_account, _oktaApplicationId);

		Mockito.verifyNoInteractions(_oktaService);
	}

	@Test
	public void testSyncAccountRoleAddsTheUserWhenTheRoleIsAssigned()
		throws Exception {

		UserAccount userAccount = _createUserAccount();

		_mockGroupID(CloudNativeApplicationConstants.KEY_CD, _groupId);

		_cloudNativeOktaService.syncAccountRole(
			_account, RoleConstants.NAME_CNE_CONTINUOUS_DELIVERY, true,
			userAccount);

		Mockito.verify(
			_oktaService
		).addUserToGroupById(
			userAccount.getEmailAddress(), _groupId
		);
	}

	@Test
	public void testSyncAccountRoleDoesNothingWithoutGroup() throws Exception {
		_mockGroupID(CloudNativeApplicationConstants.KEY_TASKS, "");

		_cloudNativeOktaService.syncAccountRole(
			_account, RoleConstants.NAME_CNE_TASKS, true, _createUserAccount());

		Mockito.verifyNoInteractions(_oktaService);
	}

	@Test
	public void testSyncAccountRoleIgnoresOtherRoles() throws Exception {
		_cloudNativeOktaService.syncAccountRole(
			_account, RoleConstants.NAME_CLOUD_NATIVE_CONTACT, true,
			_createUserAccount());

		Mockito.verifyNoInteractions(_oktaService, _propertyService);
	}

	@Test
	public void testSyncAccountRoleRemovesTheUserWhenTheRoleIsUnassigned()
		throws Exception {

		UserAccount userAccount = _createUserAccount();

		_mockGroupID(CloudNativeApplicationConstants.KEY_MONITORING, _groupId);

		_cloudNativeOktaService.syncAccountRole(
			_account, RoleConstants.NAME_CNE_MONITORING, false, userAccount);

		Mockito.verify(
			_oktaService
		).removeUserFromGroupById(
			userAccount.getEmailAddress(), _groupId
		);
	}

	@Test
	public void testSyncAccountRoleLogsAFailedAdd() throws Exception {
		UserAccount userAccount = _createUserAccount();

		_mockGroupID(CloudNativeApplicationConstants.KEY_VIEWER, _groupId);

		Mockito.doThrow(
			new RuntimeException()
		).when(
			_oktaService
		).addUserToGroupById(
			userAccount.getEmailAddress(), _groupId
		);

		Assertions.assertDoesNotThrow(
			() -> _cloudNativeOktaService.syncAccountRole(
				_account, RoleConstants.NAME_CNE_VIEWER, true, userAccount));
	}

	@Test
	public void testSyncAccountRoleThrowsAFailedRemoval() throws Exception {
		UserAccount userAccount = _createUserAccount();

		_mockGroupID(CloudNativeApplicationConstants.KEY_TASKS, _groupId);

		Mockito.doThrow(
			new RuntimeException()
		).when(
			_oktaService
		).removeUserFromGroupById(
			userAccount.getEmailAddress(), _groupId
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _cloudNativeOktaService.syncAccountRole(
				_account, RoleConstants.NAME_CNE_TASKS, false, userAccount));
	}

	private Property _createGroupProperty(String applicationKey, String value) {
		return _createProperty(
			PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
				applicationKey,
			value);
	}

	private Property _createProperty(String name, String value) {
		return new Property(
			new JSONObject(
			).put(
				"id", _threadLocalRandom.nextLong(1, Long.MAX_VALUE)
			).put(
				"name", name
			).put(
				"r_accountEntryToProperty_accountEntryId", _accountId
			).put(
				"value", value
			));
	}

	private UserAccount _createUserAccount(String... accountRoleNames) {
		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(_randomString() + "@example.com");
		userAccount.setId(_threadLocalRandom.nextLong(1, Long.MAX_VALUE));

		RoleBrief[] roleBriefs = new RoleBrief[accountRoleNames.length];

		for (int i = 0; i < accountRoleNames.length; i++) {
			RoleBrief roleBrief = new RoleBrief();

			roleBrief.setName(accountRoleNames[i]);

			roleBriefs[i] = roleBrief;
		}

		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setId(_accountId);
		accountBrief.setRoleBriefs(roleBriefs);

		userAccount.setAccountBriefs(new AccountBrief[] {accountBrief});

		return userAccount;
	}

	private void _mockAccount(
			String oktaApplicationId, Property... groupProperties)
		throws Exception {

		Mockito.when(
			_propertyService.getProperties(Mockito.anyString())
		).thenReturn(
			List.of(
				_createProperty(
					PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN, _subdomain))
		);
		Mockito.when(
			_propertyService.getPropertyValue(
				_accountId, PropertyConstants.NAME_OKTA_APPLICATION)
		).thenReturn(
			oktaApplicationId
		);
		Mockito.when(
			_propertyService.getPropertyValue(
				_accountId, PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN)
		).thenReturn(
			_subdomain
		);
		Mockito.when(
			_propertyService.getAccountProperties(_accountId)
		).thenReturn(
			List.of(groupProperties)
		);

		for (Property property : groupProperties) {
			Mockito.when(
				_propertyService.getPropertyValue(
					_accountId, property.getName())
			).thenReturn(
				property.getValue()
			);
		}
	}

	private void _mockGroupID(String applicationKey, String groupId)
		throws Exception {

		Mockito.when(
			_propertyService.getPropertyValue(
				_accountId,
				PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
					applicationKey)
		).thenReturn(
			groupId
		);
	}

	private String _randomString() {
		return String.valueOf(UUID.randomUUID());
	}

	private void _verifyProvisioned(List<String> applicationKeys)
		throws Exception {

		Mockito.verify(
			_oktaService
		).setGroupsClaim(
			_oktaApplicationId, List.of(_devOpsGroupName),
			List.of("cne-" + _subdomain + "-")
		);
		Mockito.verify(
			_oktaService
		).assignGroupToApplication(
			_oktaApplicationId, _devOpsGroupId
		);

		for (String applicationKey : CloudNativeApplicationConstants.KEYS) {
			Mockito.verify(
				_oktaService,
				Mockito.times(applicationKeys.contains(applicationKey) ? 1 : 0)
			).createGroup(
				Mockito.eq(_accountExternalReferenceCode),
				Mockito.eq(_oktaApplicationId), Mockito.eq(applicationKey),
				Mockito.anyString(),
				Mockito.eq("cne-" + _subdomain + "-" + applicationKey)
			);
		}
	}

	private Account _account;
	private final String _accountExternalReferenceCode = _randomString();
	private final long _accountId = ThreadLocalRandom.current(
	).nextLong(
		1, Long.MAX_VALUE
	);
	private final AccountService _accountService = Mockito.mock(
		AccountService.class);
	private CloudNativeOktaService _cloudNativeOktaService;
	private final String _devOpsGroupId = _randomString();
	private final String _devOpsGroupName = _randomString();
	private final String _groupId = _randomString();
	private final String _oktaApplicationId = _randomString();
	private final OktaService _oktaService = Mockito.mock(OktaService.class);
	private final PropertyService _propertyService = Mockito.mock(
		PropertyService.class);
	private final String _subdomain = _randomString(
	).substring(
		0, 8
	);
	private final ThreadLocalRandom _threadLocalRandom =
		ThreadLocalRandom.current();
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}