/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.synchronizer;

import com.liferay.headless.admin.user.client.custom.field.CustomField;
import com.liferay.headless.admin.user.client.custom.field.CustomValue;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.Organization;
import com.liferay.one.constants.CustomFieldConstants;
import com.liferay.one.jira.constants.TeamConstants;
import com.liferay.one.jira.converter.AccountConverter;
import com.liferay.one.jira.converter.ContactConverter;
import com.liferay.one.jira.converter.TeamConverter;
import com.liferay.one.jira.model.JiraAssetObject;
import com.liferay.one.jira.service.JiraAssetService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.util.KeyedLock;

import java.util.Collections;
import java.util.Date;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Drew Brokke
 */
@DisplayName("[SYNC-ORGANIZATIONSYNCHRONIZER] OrganizationSynchronizer")
@ExtendWith(OutputCaptureExtension.class)
public class OrganizationSynchronizerTest {

	@BeforeEach
	public void setUp() throws Exception {
		_organizationSynchronizer = new OrganizationSynchronizer();

		_jiraAssetService = Mockito.mock(JiraAssetService.class);

		Mockito.when(
			_jiraAssetService.fetchReferenceObjectIds(
				Mockito.any(), Mockito.isNull(), Mockito.any())
		).thenReturn(
			null
		);

		Mockito.when(
			_jiraAssetService.getOrCreateReferenceObjectIds(
				Mockito.any(), Mockito.isNull(), Mockito.any(), Mockito.any())
		).thenReturn(
			null
		);

		_jiraAssetObject = Mockito.mock(JiraAssetObject.class);

		TeamConverter teamConverter = Mockito.mock(TeamConverter.class);

		Mockito.when(
			teamConverter.toAssetObject(Mockito.any(Organization.class))
		).thenReturn(
			_jiraAssetObject
		);

		_userAccountService = Mockito.mock(UserAccountService.class);

		Mockito.when(
			_userAccountService.getOrganizationUserAccounts(Mockito.anyLong())
		).thenReturn(
			Collections.emptyList()
		);

		_accountOrganizationSynchronizer = Mockito.mock(
			AccountOrganizationSynchronizer.class);
		_organizationUserAccountRoleSynchronizer = Mockito.mock(
			OrganizationUserAccountRoleSynchronizer.class);

		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_accountConverter",
			Mockito.mock(AccountConverter.class));
		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_accountOrganizationSynchronizer",
			_accountOrganizationSynchronizer);
		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_contactConverter",
			Mockito.mock(ContactConverter.class));
		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_jiraAssetService", _jiraAssetService);
		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_keyedLock", new KeyedLock());
		ReflectionTestUtils.setField(
			_organizationSynchronizer,
			"_organizationUserAccountRoleSynchronizer",
			_organizationUserAccountRoleSynchronizer);
		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_teamConverter", teamConverter);
		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_teamRoleSynchronizer",
			Mockito.mock(TeamRoleSynchronizer.class));
		ReflectionTestUtils.setField(
			_organizationSynchronizer, "_userAccountService",
			_userAccountService);
	}

	@Test
	public void testDeleteOrganizationContinuesWhenSoftDeleteFails() {
		Mockito.doThrow(
			new RuntimeException()
		).when(
			_accountOrganizationSynchronizer
		).softDeleteByOrganization(
			Mockito.any()
		);

		Mockito.doThrow(
			new RuntimeException()
		).when(
			_organizationUserAccountRoleSynchronizer
		).softDeleteByOrganization(
			Mockito.any()
		);

		_organizationSynchronizer.deleteOrganization(_EXTERNAL_REFERENCE_CODE);

		Mockito.verify(
			_organizationUserAccountRoleSynchronizer
		).softDeleteByOrganization(
			_EXTERNAL_REFERENCE_CODE
		);

		Mockito.verify(
			_jiraAssetService
		).delete(
			Mockito.any(), Mockito.eq(_EXTERNAL_REFERENCE_CODE)
		);
	}

	@Test
	public void testDeleteOrganizationSoftDeletesAssignmentsFirst() {
		_organizationSynchronizer.deleteOrganization(_EXTERNAL_REFERENCE_CODE);

		InOrder inOrder = Mockito.inOrder(
			_accountOrganizationSynchronizer, _jiraAssetService,
			_organizationUserAccountRoleSynchronizer);

		inOrder.verify(
			_accountOrganizationSynchronizer
		).softDeleteByOrganization(
			_EXTERNAL_REFERENCE_CODE
		);

		inOrder.verify(
			_organizationUserAccountRoleSynchronizer
		).softDeleteByOrganization(
			_EXTERNAL_REFERENCE_CODE
		);

		inOrder.verify(
			_jiraAssetService
		).delete(
			Mockito.any(), Mockito.eq(_EXTERNAL_REFERENCE_CODE)
		);
	}

	@Test
	public void testDeleteOrganizationWaitsForSyncOrganization()
		throws Exception {

		LockSerializationTestHelper lockSerializationTestHelper =
			new LockSerializationTestHelper();

		Mockito.doAnswer(
			lockSerializationTestHelper.block("upsert")
		).when(
			_jiraAssetService
		).upsert(
			Mockito.any(), Mockito.any()
		);

		Mockito.doAnswer(
			lockSerializationTestHelper.record("delete")
		).when(
			_jiraAssetService
		).delete(
			Mockito.any(), Mockito.any()
		);

		Organization organization = new Organization();

		organization.setExternalReferenceCode(_EXTERNAL_REFERENCE_CODE);

		lockSerializationTestHelper.assertSerialized(
			() -> _organizationSynchronizer.syncOrganization(organization),
			() -> _organizationSynchronizer.deleteOrganization(
				_EXTERNAL_REFERENCE_CODE),
			"upsert", "delete");
	}

	@Test
	public void testSyncOrganizationAssignsAccountsSinceStartDate()
		throws Exception {

		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setExternalReferenceCode("account-erc");

		Organization organization = new Organization();

		organization.setAccountBriefs(new AccountBrief[] {accountBrief});
		organization.setExternalReferenceCode(_EXTERNAL_REFERENCE_CODE);
		organization.setId("1");

		_organizationSynchronizer.syncOrganization(organization);

		Mockito.verify(
			_accountOrganizationSynchronizer
		).syncAssignOrganization(
			Mockito.eq(_EXTERNAL_REFERENCE_CODE), Mockito.eq("account-erc"),
			Mockito.any(Date.class)
		);
	}

	@Test
	public void testSyncOrganizationLogsAssignmentFailure(
			CapturedOutput capturedOutput)
		throws Exception {

		Mockito.doThrow(
			new IllegalStateException("Unable to reach JSM")
		).when(
			_accountOrganizationSynchronizer
		).syncAssignOrganization(
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setExternalReferenceCode("account-erc");

		Organization organization = _createOrganization();

		organization.setAccountBriefs(new AccountBrief[] {accountBrief});

		_organizationSynchronizer.syncOrganization(organization);

		String output = capturedOutput.getOut();

		Assertions.assertTrue(output.contains("ERROR"), output);
		Assertions.assertTrue(
			output.contains(
				"Unable to sync account organization assignment for " +
					"organization " + _EXTERNAL_REFERENCE_CODE +
						" and account account-erc"),
			output);
		Assertions.assertTrue(
			output.contains(
				IllegalStateException.class.getName() +
					": Unable to reach JSM"),
			output);
	}

	@Test
	public void testSyncOrganizationSkipsContactsWhenUserAccountFails()
		throws Exception {

		Mockito.when(
			_userAccountService.getOrganizationUserAccounts(Mockito.anyLong())
		).thenThrow(
			new RuntimeException()
		);

		_assertSkipsAttribute(TeamConstants.ATTRIBUTE_NAME_CONTACTS);
	}

	@Test
	public void testSyncOrganizationSkipsOktaGroupOrganization()
		throws Exception {

		_organizationSynchronizer.syncOrganization(
			_createOktaGroupOrganization());

		Mockito.verifyNoInteractions(
			_accountOrganizationSynchronizer, _jiraAssetObject,
			_jiraAssetService);
	}

	@Test
	public void testSyncOrganizationUserAccountsSkipsOktaGroupOrganization()
		throws Exception {

		_organizationSynchronizer.syncOrganizationUserAccounts(
			_createOktaGroupOrganization());

		Mockito.verifyNoInteractions(
			_jiraAssetObject, _jiraAssetService, _userAccountService);
	}

	@Test
	public void testSyncOrganizationUserAccountsUpsertsUserAccountReferences()
		throws Exception {

		_organizationSynchronizer.syncOrganizationUserAccounts(
			_createOrganization());

		Mockito.verify(
			_jiraAssetObject
		).setAttributeValue(
			Mockito.eq(TeamConstants.ATTRIBUTE_NAME_CONTACTS), Mockito.any()
		);

		Mockito.verify(
			_jiraAssetService
		).upsert(
			Mockito.any(), Mockito.eq(_jiraAssetObject)
		);
	}

	private void _assertSkipsAttribute(String attributeName) {
		_organizationSynchronizer.syncOrganization(_createOrganization());

		Mockito.verify(
			_jiraAssetObject
		).setAttributeValue(
			Mockito.eq(attributeName), Mockito.isNull()
		);

		Mockito.verify(
			_jiraAssetObject, Mockito.never()
		).setAttributeValue(
			Mockito.eq(attributeName), Mockito.notNull()
		);

		Mockito.verify(
			_jiraAssetObject
		).setAttributeValue(
			Mockito.eq(TeamConstants.ATTRIBUTE_NAME_TEAM_ROLES), Mockito.any()
		);

		Mockito.verify(
			_jiraAssetService
		).upsert(
			Mockito.any(), Mockito.eq(_jiraAssetObject)
		);
	}

	private Organization _createOktaGroupOrganization() {
		Organization organization = _createOrganization();

		CustomValue customValue = new CustomValue();

		customValue.setData("00g1okta");

		CustomField customField = new CustomField();

		customField.setCustomValue(customValue);
		customField.setName(CustomFieldConstants.NAME_OKTA_GROUP_ID);

		organization.setCustomFields(new CustomField[] {customField});

		return organization;
	}

	private Organization _createOrganization() {
		Organization organization = new Organization();

		organization.setExternalReferenceCode(_EXTERNAL_REFERENCE_CODE);
		organization.setId("1");

		return organization;
	}

	private static final String _EXTERNAL_REFERENCE_CODE =
		"test-external-reference-code";

	private AccountOrganizationSynchronizer _accountOrganizationSynchronizer;
	private JiraAssetObject _jiraAssetObject;
	private JiraAssetService _jiraAssetService;
	private OrganizationSynchronizer _organizationSynchronizer;
	private OrganizationUserAccountRoleSynchronizer
		_organizationUserAccountRoleSynchronizer;
	private UserAccountService _userAccountService;

}