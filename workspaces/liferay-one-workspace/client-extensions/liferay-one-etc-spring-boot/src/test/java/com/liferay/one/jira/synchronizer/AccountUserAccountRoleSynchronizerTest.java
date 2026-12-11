/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.synchronizer;

import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.jira.constants.AccountContactRoleAssignmentConstants;
import com.liferay.one.jira.constants.ContactRoleConstants;
import com.liferay.one.jira.converter.AccountContactRoleAssignmentConverter;
import com.liferay.one.jira.converter.AccountConverter;
import com.liferay.one.jira.converter.ContactConverter;
import com.liferay.one.jira.converter.ContactRoleConverter;
import com.liferay.one.jira.model.JiraAssetObject;
import com.liferay.one.jira.service.JiraAssetService;
import com.liferay.one.jira.util.AQLUtil;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.service.ProjectMembershipService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.LinkedHashMapBuilder;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Drew Brokke
 */
@DisplayName(
	"[SYNC-ACCOUNTUSERACCOUNTROLESYNCHRONIZER] " +
		"AccountUserAccountRoleSynchronizer"
)
public class AccountUserAccountRoleSynchronizerTest {

	@BeforeEach
	public void setUp() throws Exception {
		_accountUserAccountRoleSynchronizer =
			new AccountUserAccountRoleSynchronizer();

		_jiraAssetService = Mockito.mock(JiraAssetService.class);

		Mockito.when(
			_jiraAssetService.fetchReferenceObjectId(
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			"1"
		);

		_accountContactRoleAssignmentConverter = Mockito.mock(
			AccountContactRoleAssignmentConverter.class);

		Mockito.when(
			_accountContactRoleAssignmentConverter.getName(
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenAnswer(
			invocation -> StringBundler.concat(
				invocation.getArgument(2), ";", invocation.getArgument(1), ";",
				invocation.getArgument(0))
		);

		Mockito.when(
			_accountContactRoleAssignmentConverter.toAssetObject(
				Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyBoolean(), Mockito.any())
		).thenReturn(
			Mockito.mock(JiraAssetObject.class)
		);

		Mockito.when(
			_accountContactRoleAssignmentConverter.isSyncEnabled()
		).thenReturn(
			true
		);

		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer,
			"_accountContactRoleAssignmentConverter",
			_accountContactRoleAssignmentConverter);

		AccountConverter accountConverter = Mockito.mock(
			AccountConverter.class);

		Mockito.when(
			accountConverter.getObjectTypeName()
		).thenReturn(
			"Account"
		);

		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer, "_accountConverter",
			accountConverter);

		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer, "_contactConverter",
			Mockito.mock(ContactConverter.class));

		_contactRoleConverter = Mockito.mock(ContactRoleConverter.class);

		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer, "_contactRoleConverter",
			_contactRoleConverter);

		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer, "_jiraAssetService",
			_jiraAssetService);
		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer, "_keyedLock", new KeyedLock());

		_projectMembershipService = Mockito.mock(
			ProjectMembershipService.class);

		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer, "_projectMembershipService",
			_projectMembershipService);

		_userAccountService = Mockito.mock(UserAccountService.class);

		ReflectionTestUtils.setField(
			_accountUserAccountRoleSynchronizer, "_userAccountService",
			_userAccountService);
	}

	@Test
	public void testSoftDeleteByAccount() {
		_accountUserAccountRoleSynchronizer.softDeleteByAccount("account-erc");

		Mockito.verify(
			_jiraAssetService
		).softDeleteByAttribute(
			_accountContactRoleAssignmentConverter,
			AccountContactRoleAssignmentConstants.
				ATTRIBUTE_NAME_ACCOUNT_EXTERNAL_KEY,
			"account-erc"
		);
	}

	@Test
	public void testSoftDeleteByUserAccount() {
		_accountUserAccountRoleSynchronizer.softDeleteByUserAccount(
			"user-account-erc");

		Mockito.verify(
			_jiraAssetService
		).softDeleteByAttribute(
			_accountContactRoleAssignmentConverter,
			AccountContactRoleAssignmentConstants.
				ATTRIBUTE_NAME_CONTACT_EXTERNAL_KEY,
			"user-account-erc"
		);
	}

	@Test
	public void testSyncAssignRoleMarksAssignmentUndeleted() throws Exception {
		_accountUserAccountRoleSynchronizer.syncAssignRole(
			_ROLE_EXTERNAL_KEY, _USER_ACCOUNT_EXTERNAL_KEY,
			_ACCOUNT_EXTERNAL_KEY);

		Mockito.verify(
			_accountContactRoleAssignmentConverter
		).toAssetObject(
			Mockito.eq(_ROLE_EXTERNAL_KEY),
			Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
			Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(false), Mockito.any()
		);

		Mockito.verify(
			_jiraAssetService
		).upsert(
			Mockito.eq(_accountContactRoleAssignmentConverter), Mockito.any(),
			Mockito.any(), Mockito.isNull()
		);
	}

	@Test
	public void testSyncAssignRoleMatchesAssignmentByContactRoleContactAndAccount()
		throws Exception {

		Mockito.when(
			_jiraAssetService.fetchReferenceObjectId(
				Mockito.isA(AccountConverter.class), Mockito.any(),
				Mockito.any())
		).thenReturn(
			"3"
		);

		Mockito.when(
			_jiraAssetService.fetchReferenceObjectId(
				Mockito.isA(ContactConverter.class), Mockito.any(),
				Mockito.any())
		).thenReturn(
			"2"
		);

		Mockito.when(
			_jiraAssetService.fetchReferenceObjectId(
				Mockito.isA(ContactRoleConverter.class), Mockito.any(),
				Mockito.any())
		).thenReturn(
			"1"
		);

		_accountUserAccountRoleSynchronizer.syncAssignRole(
			_ROLE_EXTERNAL_KEY, _USER_ACCOUNT_EXTERNAL_KEY,
			_ACCOUNT_EXTERNAL_KEY);

		ArgumentCaptor<Consumer<AQLUtil.Builder>> consumerArgumentCaptor =
			ArgumentCaptor.forClass(Consumer.class);

		Mockito.verify(
			_jiraAssetService
		).upsert(
			Mockito.eq(_accountContactRoleAssignmentConverter), Mockito.any(),
			consumerArgumentCaptor.capture(), Mockito.isNull()
		);

		AQLUtil.Builder aqlBuilder = AQLUtil.builder("base");

		Consumer<AQLUtil.Builder> consumer = consumerArgumentCaptor.getValue();

		consumer.accept(aqlBuilder);

		Assertions.assertEquals(
			"base AND \"Account\" = 3 AND \"Contact\" = 2 AND \"Contact " +
				"Role\" = 1",
			aqlBuilder.build());
	}

	@Test
	public void testSyncAssignRoleSkipsAssignmentsUpdatedSinceStartDate()
		throws Exception {

		Date startDate = new Date();

		_accountUserAccountRoleSynchronizer.syncAssignRole(
			_ROLE_EXTERNAL_KEY, _USER_ACCOUNT_EXTERNAL_KEY,
			_ACCOUNT_EXTERNAL_KEY, startDate);

		_assertSkipsAssignmentsUpdatedSinceStartDate(startDate);
	}

	@Test
	public void testSyncAssignRoleSkipsMissingReference() throws Exception {
		_whenAccountReferenceMissing();

		_accountUserAccountRoleSynchronizer.syncAssignRole(
			_ROLE_EXTERNAL_KEY, _USER_ACCOUNT_EXTERNAL_KEY,
			_ACCOUNT_EXTERNAL_KEY);

		_assertSkipsMissingReference(
			"assign role role-erc for user account user-account-erc on " +
				"account account-erc");
	}

	@Test
	public void testSyncAssignRoleSkipsWhenSyncDisabled() throws Exception {
		Mockito.when(
			_accountContactRoleAssignmentConverter.isSyncEnabled()
		).thenReturn(
			false
		);

		_accountUserAccountRoleSynchronizer.syncAssignRole(
			_ROLE_EXTERNAL_KEY, _USER_ACCOUNT_EXTERNAL_KEY,
			_ACCOUNT_EXTERNAL_KEY);

		Mockito.verifyNoInteractions(_jiraAssetService);
	}

	@Test
	public void testSyncAssignRoleWritesProjectRolesAsSupportRoles()
		throws Exception {

		for (Map.Entry<String, String> entry :
				_contactRoleExternalKeysByRoleExternalKey.entrySet()) {

			_accountUserAccountRoleSynchronizer.syncAssignRole(
				entry.getKey(), _USER_ACCOUNT_EXTERNAL_KEY,
				_ACCOUNT_EXTERNAL_KEY);

			Mockito.verify(
				_accountContactRoleAssignmentConverter
			).toAssetObject(
				Mockito.eq(entry.getValue()),
				Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
				Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(false),
				Mockito.any()
			);

			Mockito.verify(
				_jiraAssetService
			).fetchReferenceObjectId(
				Mockito.eq(_contactRoleConverter), Mockito.eq(entry.getValue()),
				Mockito.any()
			);
		}
	}

	@Test
	public void testSyncRolesAssignsRolesThenUnassignsStaleRoles()
		throws Exception {

		AccountUserAccountRoleSynchronizer accountUserAccountRoleSynchronizer =
			Mockito.spy(_accountUserAccountRoleSynchronizer);

		Date startDate = new Date();

		accountUserAccountRoleSynchronizer.syncRoles(
			_ACCOUNT_EXTERNAL_KEY,
			_getRoleExternalKeysByUserAccountExternalKey(), startDate);

		InOrder inOrder = Mockito.inOrder(
			_accountContactRoleAssignmentConverter,
			accountUserAccountRoleSynchronizer);

		inOrder.verify(
			_accountContactRoleAssignmentConverter
		).toAssetObject(
			Mockito.eq("role-erc-1"), Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
			Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(false), Mockito.any()
		);

		inOrder.verify(
			_accountContactRoleAssignmentConverter
		).toAssetObject(
			Mockito.eq("role-erc-2"), Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
			Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(false), Mockito.any()
		);

		inOrder.verify(
			accountUserAccountRoleSynchronizer
		).syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY,
			_getRoleExternalKeysByUserAccountExternalKey(), startDate
		);
	}

	@Test
	public void testSyncRolesContinuesWhenAssignRoleFails() throws Exception {
		AccountUserAccountRoleSynchronizer accountUserAccountRoleSynchronizer =
			Mockito.spy(_accountUserAccountRoleSynchronizer);

		Mockito.when(
			_accountContactRoleAssignmentConverter.toAssetObject(
				Mockito.eq("role-erc-1"), Mockito.any(), Mockito.any(),
				Mockito.anyBoolean(), Mockito.any())
		).thenThrow(
			new RuntimeException("Unable to assign role")
		);

		Date startDate = new Date();

		accountUserAccountRoleSynchronizer.syncRoles(
			_ACCOUNT_EXTERNAL_KEY,
			_getRoleExternalKeysByUserAccountExternalKey(), startDate);

		Mockito.verify(
			_accountContactRoleAssignmentConverter
		).toAssetObject(
			Mockito.eq("role-erc-2"), Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
			Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(false), Mockito.any()
		);

		Mockito.verify(
			accountUserAccountRoleSynchronizer
		).syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY,
			_getRoleExternalKeysByUserAccountExternalKey(), startDate
		);
	}

	@Test
	public void testSyncRolesSkipsAssignmentsUpdatedSinceStartDate()
		throws Exception {

		Date startDate = new Date();

		_accountUserAccountRoleSynchronizer.syncRoles(
			_ACCOUNT_EXTERNAL_KEY,
			Collections.singletonMap(
				_USER_ACCOUNT_EXTERNAL_KEY,
				Collections.singleton(_ROLE_EXTERNAL_KEY)),
			startDate);

		_assertSkipsAssignmentsUpdatedSinceStartDate(startDate);
	}

	@Test
	public void testSyncUnassignRoleMarksAssignmentDeleted() throws Exception {
		_accountUserAccountRoleSynchronizer.syncUnassignRole(
			_ROLE_EXTERNAL_KEY, _USER_ACCOUNT_EXTERNAL_KEY,
			_ACCOUNT_EXTERNAL_KEY);

		Mockito.verify(
			_accountContactRoleAssignmentConverter
		).toAssetObject(
			Mockito.eq(_ROLE_EXTERNAL_KEY),
			Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
			Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(true), Mockito.any()
		);

		Mockito.verify(
			_jiraAssetService
		).upsert(
			Mockito.eq(_accountContactRoleAssignmentConverter), Mockito.any(),
			Mockito.any(), Mockito.isNull()
		);
	}

	@Test
	public void testSyncUnassignRoleSkipsMissingReference() throws Exception {
		_whenAccountReferenceMissing();

		_accountUserAccountRoleSynchronizer.syncUnassignRole(
			_ROLE_EXTERNAL_KEY, _USER_ACCOUNT_EXTERNAL_KEY,
			_ACCOUNT_EXTERNAL_KEY);

		_assertSkipsMissingReference(
			"unassign role role-erc for user account user-account-erc on " +
				"account account-erc");
	}

	@Test
	public void testSyncUnassignRoleUnassignsSupportRoles() throws Exception {
		for (Map.Entry<String, String> entry :
				_contactRoleExternalKeysByRoleExternalKey.entrySet()) {

			_accountUserAccountRoleSynchronizer.syncUnassignRole(
				entry.getKey(), _USER_ACCOUNT_EXTERNAL_KEY,
				_ACCOUNT_EXTERNAL_KEY);

			Mockito.verify(
				_accountContactRoleAssignmentConverter
			).toAssetObject(
				Mockito.eq(entry.getValue()),
				Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
				Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(true),
				Mockito.any()
			);
		}
	}

	@Test
	public void testSyncUnassignStaleRolesBaseAQL() throws Exception {
		AtomicReference<String> aqlAtomicReference = _captureAQL();

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY, Collections.emptyMap(), new Date());

		Assertions.assertEquals(
			"base AND \"Account External Key\" = \"account-erc\" AND " +
				"\"Deleted\" = false",
			aqlAtomicReference.get());
	}

	@Test
	public void testSyncUnassignStaleRolesKeepsAssignedAccountRoles()
		throws Exception {

		UserAccount userAccount = _mockUserAccount();

		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setExternalReferenceCode(_ACCOUNT_EXTERNAL_KEY);

		RoleBrief roleBrief = new RoleBrief();

		roleBrief.setExternalReferenceCode(_ROLE_EXTERNAL_KEY);

		accountBrief.setRoleBriefs(new RoleBrief[] {roleBrief});

		userAccount.setAccountBriefs(new AccountBrief[] {accountBrief});

		_assertKept();
	}

	@Test
	public void testSyncUnassignStaleRolesKeepsAssignedProjectRoles()
		throws Exception {

		UserAccount userAccount = _mockUserAccount();

		Mockito.when(
			_projectMembershipService.fetchProjectMembership(
				_ACCOUNT_EXTERNAL_KEY, _ROLE_EXTERNAL_KEY, userAccount.getId())
		).thenReturn(
			Mockito.mock(ProjectMembership.class)
		);

		_assertKept();
	}

	@Test
	public void testSyncUnassignStaleRolesKeepsAssignedSupportRoles()
		throws Exception {

		UserAccount userAccount = _mockUserAccount();

		Mockito.when(
			_projectMembershipService.fetchProjectMembership(
				_ACCOUNT_EXTERNAL_KEY, RoleConstants.ERC_PROJECT_ADMIN,
				userAccount.getId())
		).thenReturn(
			Mockito.mock(ProjectMembership.class)
		);

		JiraAssetObject jiraAssetObject = _mockAssignment(
			ContactRoleConstants.EXTERNAL_KEY_SUPPORT_ADMINISTRATOR);

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenReturn(
			Collections.singletonList(jiraAssetObject)
		);

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY, Collections.emptyMap(), new Date());

		Mockito.verify(
			_jiraAssetService, Mockito.never()
		).upsert(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testSyncUnassignStaleRolesKeepsUnverifiableRoles()
		throws Exception {

		Mockito.when(
			_userAccountService.fetchUserAccountByExternalReferenceCode(
				_USER_ACCOUNT_EXTERNAL_KEY)
		).thenThrow(
			new Exception("Unable to get user account")
		);

		_assertKept();
	}

	@Test
	public void testSyncUnassignStaleRolesSkipsCaseDifferingCurrentAssignments()
		throws Exception {

		_assertSkipped(StringUtil.toUpperCase(_NAME));
	}

	@Test
	public void testSyncUnassignStaleRolesSkipsCurrentAssignments()
		throws Exception {

		_assertSkipped(_NAME);
	}

	@Test
	public void testSyncUnassignStaleRolesSkipsCurrentSupportRoleAssignments()
		throws Exception {

		JiraAssetObject jiraAssetObject = _mockAssignment(
			ContactRoleConstants.EXTERNAL_KEY_SUPPORT_REQUESTER);

		Mockito.when(
			jiraAssetObject.getAttributeValue(
				AccountContactRoleAssignmentConstants.ATTRIBUTE_NAME_NAME)
		).thenReturn(
			StringBundler.concat(
				ContactRoleConstants.EXTERNAL_KEY_SUPPORT_REQUESTER, ";",
				_USER_ACCOUNT_EXTERNAL_KEY, ";", _ACCOUNT_EXTERNAL_KEY)
		);

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenReturn(
			Collections.singletonList(jiraAssetObject)
		);

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY,
			Collections.singletonMap(
				_USER_ACCOUNT_EXTERNAL_KEY,
				Collections.singleton(RoleConstants.ERC_PROJECT_REQUESTER)),
			new Date());

		Mockito.verify(
			_jiraAssetService, Mockito.never()
		).upsert(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testSyncUnassignStaleRolesSkipsFreshAssignments()
		throws Exception {

		JiraAssetObject jiraAssetObject = _mockAssignment(_ROLE_EXTERNAL_KEY);

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenReturn(
			Collections.singletonList(jiraAssetObject)
		);

		Date startDate = new Date();

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY, Collections.emptyMap(), startDate);

		BiPredicate<JiraAssetObject, JiraAssetObject> biPredicate =
			_captureShouldSkipUpdateBiPredicate();

		JiraAssetObject existingJiraAssetObject = Mockito.mock(
			JiraAssetObject.class);

		Mockito.when(
			_jiraAssetService.isUpdatedSince(
				_accountContactRoleAssignmentConverter, startDate,
				existingJiraAssetObject)
		).thenReturn(
			true
		);

		Assertions.assertTrue(
			biPredicate.test(
				existingJiraAssetObject, Mockito.mock(JiraAssetObject.class)));
	}

	@Test
	public void testSyncUnassignStaleRolesSkipsWhenSyncDisabled() {
		Mockito.when(
			_accountContactRoleAssignmentConverter.isSyncEnabled()
		).thenReturn(
			false
		);

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY,
			_getRoleExternalKeysByUserAccountExternalKey(), new Date());

		Mockito.verifyNoInteractions(_jiraAssetService, _userAccountService);
	}

	@Test
	public void testSyncUnassignStaleRolesSoftDeletesStaleAssignments()
		throws Exception {

		JiraAssetObject jiraAssetObject = _mockAssignment(_ROLE_EXTERNAL_KEY);

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenReturn(
			Collections.singletonList(jiraAssetObject)
		);

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY,
			Collections.singletonMap(
				_USER_ACCOUNT_EXTERNAL_KEY,
				Collections.singleton("other-role-erc")),
			new Date());

		Mockito.verify(
			_accountContactRoleAssignmentConverter
		).toAssetObject(
			Mockito.eq(_ROLE_EXTERNAL_KEY),
			Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
			Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(true), Mockito.any()
		);

		Mockito.verify(
			_jiraAssetService
		).upsert(
			Mockito.eq(_accountContactRoleAssignmentConverter), Mockito.any(),
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testSyncUnassignStaleRolesSoftDeletesUnassignedSupportRoles()
		throws Exception {

		_mockUserAccount();

		JiraAssetObject jiraAssetObject = _mockAssignment(
			ContactRoleConstants.EXTERNAL_KEY_SUPPORT_USER);

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenReturn(
			Collections.singletonList(jiraAssetObject)
		);

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY, Collections.emptyMap(), new Date());

		Mockito.verify(
			_accountContactRoleAssignmentConverter
		).toAssetObject(
			Mockito.eq(ContactRoleConstants.EXTERNAL_KEY_SUPPORT_USER),
			Mockito.eq(_USER_ACCOUNT_EXTERNAL_KEY),
			Mockito.eq(_ACCOUNT_EXTERNAL_KEY), Mockito.eq(true), Mockito.any()
		);
	}

	private void _assertKept() {
		JiraAssetObject jiraAssetObject = _mockAssignment(_ROLE_EXTERNAL_KEY);

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenReturn(
			Collections.singletonList(jiraAssetObject)
		);

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY, Collections.emptyMap(), new Date());

		Mockito.verify(
			_jiraAssetService, Mockito.never()
		).upsert(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	private void _assertSkipped(String name) {
		JiraAssetObject jiraAssetObject = _mockAssignment(_ROLE_EXTERNAL_KEY);

		Mockito.when(
			jiraAssetObject.getAttributeValue(
				AccountContactRoleAssignmentConstants.ATTRIBUTE_NAME_NAME)
		).thenReturn(
			name
		);

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenReturn(
			Collections.singletonList(jiraAssetObject)
		);

		_accountUserAccountRoleSynchronizer.syncUnassignStaleRoles(
			_ACCOUNT_EXTERNAL_KEY,
			Collections.singletonMap(
				_USER_ACCOUNT_EXTERNAL_KEY,
				Collections.singleton(_ROLE_EXTERNAL_KEY)),
			new Date());

		Mockito.verify(
			_jiraAssetService, Mockito.never()
		).upsert(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	private void _assertSkipsAssignmentsUpdatedSinceStartDate(Date startDate) {
		BiPredicate<JiraAssetObject, JiraAssetObject> biPredicate =
			_captureShouldSkipUpdateBiPredicate();

		JiraAssetObject existingJiraAssetObject = Mockito.mock(
			JiraAssetObject.class);

		Assertions.assertFalse(
			biPredicate.test(
				existingJiraAssetObject, Mockito.mock(JiraAssetObject.class)));

		Mockito.when(
			_jiraAssetService.isUpdatedSince(
				_accountContactRoleAssignmentConverter, startDate,
				existingJiraAssetObject)
		).thenReturn(
			true
		);

		Assertions.assertTrue(
			biPredicate.test(
				existingJiraAssetObject, Mockito.mock(JiraAssetObject.class)));
	}

	private void _assertSkipsMissingReference(String operation) {
		Mockito.verify(
			_jiraAssetService
		).fetchReferenceObjectId(
			Mockito.isA(AccountConverter.class), Mockito.any(),
			Mockito.eq(operation)
		);

		Mockito.verify(
			_jiraAssetService, Mockito.never()
		).fetchReferenceObjectId(
			Mockito.isA(ContactConverter.class), Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_jiraAssetService, Mockito.never()
		).upsert(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	private AtomicReference<String> _captureAQL() {
		AtomicReference<String> aqlAtomicReference = new AtomicReference<>();

		Mockito.when(
			_jiraAssetService.getJiraAssetObjects(Mockito.any(), Mockito.any())
		).thenAnswer(
			invocation -> {
				Consumer<AQLUtil.Builder> consumer = invocation.getArgument(1);

				AQLUtil.Builder aqlBuilder = AQLUtil.builder("base");

				consumer.accept(aqlBuilder);

				aqlAtomicReference.set(aqlBuilder.build());

				return Collections.emptyList();
			}
		);

		return aqlAtomicReference;
	}

	private BiPredicate<JiraAssetObject, JiraAssetObject>
		_captureShouldSkipUpdateBiPredicate() {

		ArgumentCaptor<BiPredicate<JiraAssetObject, JiraAssetObject>>
			biPredicateArgumentCaptor = ArgumentCaptor.forClass(
				BiPredicate.class);

		Mockito.verify(
			_jiraAssetService
		).upsert(
			Mockito.eq(_accountContactRoleAssignmentConverter), Mockito.any(),
			Mockito.any(), biPredicateArgumentCaptor.capture()
		);

		return biPredicateArgumentCaptor.getValue();
	}

	private Map<String, Set<String>>
		_getRoleExternalKeysByUserAccountExternalKey() {

		return Collections.singletonMap(
			_USER_ACCOUNT_EXTERNAL_KEY,
			new LinkedHashSet<>(Arrays.asList("role-erc-1", "role-erc-2")));
	}

	private JiraAssetObject _mockAssignment(String roleExternalKey) {
		JiraAssetObject jiraAssetObject = Mockito.mock(JiraAssetObject.class);

		Mockito.when(
			jiraAssetObject.getAttributeValue(
				AccountContactRoleAssignmentConstants.
					ATTRIBUTE_NAME_CONTACT_EXTERNAL_KEY)
		).thenReturn(
			_USER_ACCOUNT_EXTERNAL_KEY
		);

		Mockito.when(
			jiraAssetObject.getAttributeValue(
				AccountContactRoleAssignmentConstants.
					ATTRIBUTE_NAME_CONTACT_ROLE_EXTERNAL_KEY)
		).thenReturn(
			roleExternalKey
		);

		return jiraAssetObject;
	}

	private UserAccount _mockUserAccount() throws Exception {
		UserAccount userAccount = new UserAccount();

		userAccount.setId(42L);

		Mockito.when(
			_userAccountService.fetchUserAccountByExternalReferenceCode(
				_USER_ACCOUNT_EXTERNAL_KEY)
		).thenReturn(
			userAccount
		);

		return userAccount;
	}

	private void _whenAccountReferenceMissing() {
		Mockito.when(
			_jiraAssetService.fetchReferenceObjectId(
				Mockito.isA(AccountConverter.class), Mockito.any(),
				Mockito.any())
		).thenReturn(
			null
		);
	}

	private static final String _ACCOUNT_EXTERNAL_KEY = "account-erc";

	private static final String _NAME = "role-erc;user-account-erc;account-erc";

	private static final String _ROLE_EXTERNAL_KEY = "role-erc";

	private static final String _USER_ACCOUNT_EXTERNAL_KEY = "user-account-erc";

	private static final Map<String, String>
		_contactRoleExternalKeysByRoleExternalKey = LinkedHashMapBuilder.put(
			RoleConstants.ERC_PROJECT_ADMIN, "KOR-3970202"
		).put(
			RoleConstants.ERC_PROJECT_REQUESTER, "KOR-36607"
		).put(
			RoleConstants.ERC_PROJECT_USER, "KOR-36608"
		).build();

	private AccountContactRoleAssignmentConverter
		_accountContactRoleAssignmentConverter;
	private AccountUserAccountRoleSynchronizer
		_accountUserAccountRoleSynchronizer;
	private ContactRoleConverter _contactRoleConverter;
	private JiraAssetService _jiraAssetService;
	private ProjectMembershipService _projectMembershipService;
	private UserAccountService _userAccountService;

}