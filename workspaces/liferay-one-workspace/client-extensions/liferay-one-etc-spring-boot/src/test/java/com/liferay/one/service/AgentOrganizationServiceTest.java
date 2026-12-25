/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Project;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.portal.kernel.security.permission.ActionKeys;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-AGENTORGANIZATIONSERVICE] AgentOrganizationService")
public class AgentOrganizationServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_agentOrganizationService, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			_agentOrganizationService, "_projectMembershipService",
			_projectMembershipService);
		ReflectionTestUtils.setField(
			_agentOrganizationService, "_projectPermission",
			_projectPermission);
		ReflectionTestUtils.setField(
			_agentOrganizationService, "_projectService", _projectService);
		ReflectionTestUtils.setField(
			_agentOrganizationService, "_userAccountService",
			_userAccountService);

		_userAccount.setAccountBriefs(
			new AccountBrief[] {_createAccountBrief(10)});
		_userAccount.setId(55L);

		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(
				"user@example.com")
		).thenReturn(
			_userAccount
		);

		Mockito.when(
			_projectMembershipService.getProjectMembershipsByUserId(55)
		).thenReturn(
			List.of()
		);

		Mockito.when(
			_projectPermission.contains(
				Mockito.eq(ActionKeys.UPDATE), Mockito.isNull(),
				Mockito.anyString(), Mockito.any())
		).thenReturn(
			true
		);

		Mockito.when(
			_entitlementService.getProjectEntitlements(Mockito.anyString())
		).thenReturn(
			List.of()
		);
	}

	@Test
	public void testGetOrganizationsAnswersAtMostTwentyOrganizations()
		throws Exception {

		List<Project> projects = new ArrayList<>();

		for (int i = 1; i <= 30; i++) {
			projects.add(
				_createProject(
					String.valueOf(UUID.randomUUID()),
					String.valueOf(UUID.randomUUID())));
		}

		Mockito.when(
			_projectService.getProjects(10)
		).thenReturn(
			projects
		);

		List<JSONObject> organizationJSONObjects =
			_agentOrganizationService.getOrganizations("user@example.com");

		Assertions.assertEquals(20, organizationJSONObjects.size());

		Mockito.verify(
			_entitlementService, Mockito.times(20)
		).getProjectEntitlements(
			Mockito.anyString()
		);
	}

	@Test
	public void testGetOrganizationsChecksAtMostFiftyProjects()
		throws Exception {

		List<Project> projects = new ArrayList<>();

		for (int i = 1; i <= 60; i++) {
			projects.add(
				_createProject(
					String.valueOf(UUID.randomUUID()),
					String.valueOf(UUID.randomUUID())));
		}

		Mockito.when(
			_projectService.getProjects(10)
		).thenReturn(
			projects
		);

		Mockito.when(
			_projectPermission.contains(
				Mockito.eq(ActionKeys.UPDATE), Mockito.isNull(),
				Mockito.anyString(), Mockito.any())
		).thenReturn(
			false
		);

		Assertions.assertEquals(
			List.of(),
			_agentOrganizationService.getOrganizations("user@example.com"));

		Mockito.verify(
			_projectPermission, Mockito.times(50)
		).contains(
			Mockito.eq(ActionKeys.UPDATE), Mockito.isNull(),
			Mockito.anyString(), Mockito.any()
		);

		Mockito.verify(
			_projectMembershipService, Mockito.never()
		).getProjectMembershipsByUserId(
			Mockito.anyLong()
		);
	}

	@Test
	public void testGetOrganizationsChecksUpdatePermissionWithServiceAccount()
		throws Exception {

		_givenProjects(
			_createProject("PROJECT-1", String.valueOf(UUID.randomUUID())));

		_agentOrganizationService.getOrganizations("user@example.com");

		Mockito.verify(
			_projectPermission
		).contains(
			ActionKeys.UPDATE, null, "PROJECT-1", _userAccount
		);
	}

	@Test
	public void testGetOrganizationsReadsAtMostTwentyAccounts()
		throws Exception {

		AccountBrief[] accountBriefs = new AccountBrief[25];

		for (int i = 0; i < accountBriefs.length; i++) {
			accountBriefs[i] = _createAccountBrief(100 + i);
		}

		_userAccount.setAccountBriefs(accountBriefs);

		Mockito.when(
			_projectService.getProjects(Mockito.anyLong())
		).thenReturn(
			List.of()
		);

		_agentOrganizationService.getOrganizations("user@example.com");

		Mockito.verify(
			_projectService, Mockito.times(20)
		).getProjects(
			Mockito.anyLong()
		);
	}

	@Test
	public void testGetOrganizationsSkipsBlankAndRepeatedEntitlementNames()
		throws Exception {

		_givenProjects(
			_createProject("PROJECT-1", String.valueOf(UUID.randomUUID())));
		_givenEntitlements(
			"PROJECT-1", _createEntitlement("Cloud"), _createEntitlement(""),
			_createEntitlement(null), _createEntitlement("Cloud"));

		List<JSONObject> organizationJSONObjects =
			_agentOrganizationService.getOrganizations("user@example.com");

		JSONObject organizationJSONObject = organizationJSONObjects.get(0);

		Assertions.assertEquals(
			"Cloud", organizationJSONObject.getString("entitlements"));
	}

	@Test
	public void testGetOrganizationsSortsByName() throws Exception {
		_givenProjects(
			_createProject("PROJECT-1", "zeta"),
			_createProject("PROJECT-2", "Alpha"),
			_createProject("PROJECT-3", "beta"));

		Assertions.assertEquals(
			List.of("PROJECT-2", "PROJECT-3", "PROJECT-1"),
			_getExternalReferenceCodes(
				_agentOrganizationService.getOrganizations(
					"user@example.com")));
	}

	@Test
	public void testGetOrganizationsWhenAccountIdIsNull() throws Exception {
		AccountBrief accountBrief = new AccountBrief();

		_userAccount.setAccountBriefs(new AccountBrief[] {accountBrief});

		Assertions.assertEquals(
			List.of(),
			_agentOrganizationService.getOrganizations("user@example.com"));

		Mockito.verifyNoInteractions(_projectService);
	}

	@Test
	public void testGetOrganizationsWhenProjectEntitlementsAreEmpty()
		throws Exception {

		_givenProjects(
			_createProject("PROJECT-1", String.valueOf(UUID.randomUUID())));

		List<JSONObject> organizationJSONObjects =
			_agentOrganizationService.getOrganizations("user@example.com");

		JSONObject organizationJSONObject = organizationJSONObjects.get(0);

		Assertions.assertEquals(
			"", organizationJSONObject.getString("entitlements"));
	}

	@Test
	public void testGetOrganizationsWhenServiceFails() throws Exception {
		Mockito.when(
			_projectService.getProjects(10)
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _agentOrganizationService.getOrganizations(
				"user@example.com"));
	}

	@Test
	public void testGetOrganizationsWhenUpdatePermissionIsMissing()
		throws Exception {

		_givenProjects(
			_createProject("PROJECT-1", String.valueOf(UUID.randomUUID())),
			_createProject("PROJECT-2", String.valueOf(UUID.randomUUID())));

		Mockito.when(
			_projectPermission.contains(
				ActionKeys.UPDATE, null, "PROJECT-1", _userAccount)
		).thenReturn(
			false
		);

		List<JSONObject> organizationJSONObjects =
			_agentOrganizationService.getOrganizations("user@example.com");

		Assertions.assertEquals(1, organizationJSONObjects.size());
		Assertions.assertEquals(
			"PROJECT-2",
			organizationJSONObjects.get(
				0
			).getString(
				"externalReferenceCode"
			));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getProjectEntitlements(
			"PROJECT-1"
		);
	}

	@Test
	public void testGetOrganizationsWhenUserAccountBriefsAndIdAreNull()
		throws Exception {

		_userAccount.setAccountBriefs((AccountBrief[])null);
		_userAccount.setId((Long)null);

		Assertions.assertEquals(
			List.of(),
			_agentOrganizationService.getOrganizations("user@example.com"));

		Mockito.verifyNoInteractions(
			_projectMembershipService, _projectService);
	}

	@Test
	public void testGetOrganizationsWhenUserAccountIsNull() throws Exception {
		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(
				"nobody@example.com")
		).thenReturn(
			null
		);

		Assertions.assertEquals(
			List.of(),
			_agentOrganizationService.getOrganizations("nobody@example.com"));

		Mockito.verifyNoInteractions(
			_entitlementService, _projectMembershipService, _projectPermission,
			_projectService);
	}

	@Test
	public void testGetOrganizationsWithAccountProject() throws Exception {
		_givenProjects(_createProject("PROJECT-1", "Project One"));
		_givenEntitlements(
			"PROJECT-1", _createEntitlement("Premium Support"),
			_createEntitlement("DXP Self-Hosted"));

		List<JSONObject> organizationJSONObjects =
			_agentOrganizationService.getOrganizations("user@example.com");

		Assertions.assertEquals(1, organizationJSONObjects.size());

		JSONObject organizationJSONObject = organizationJSONObjects.get(0);

		Assertions.assertEquals(
			"DXP Self-Hosted, Premium Support",
			organizationJSONObject.getString("entitlements"));
		Assertions.assertEquals(
			"PROJECT-1",
			organizationJSONObject.getString("externalReferenceCode"));
		Assertions.assertEquals(
			"", organizationJSONObject.getString("liferayVersion"));
		Assertions.assertEquals(
			"Project One", organizationJSONObject.getString("name"));
		Assertions.assertEquals(4, organizationJSONObject.length());
	}

	@Test
	public void testGetOrganizationsWithMembershipProject() throws Exception {
		_givenProjects(_createProject("PROJECT-1", "Project One"));

		List<ProjectMembership> projectMemberships = List.of(
			_createProjectMembership(""), _createProjectMembership("PROJECT-1"),
			_createProjectMembership("PROJECT-3"),
			_createProjectMembership("PROJECT-4"));

		Mockito.when(
			_projectMembershipService.getProjectMembershipsByUserId(55)
		).thenReturn(
			projectMemberships
		);

		Project project = _createProject("PROJECT-3", "Project Three");

		Mockito.when(
			_projectService.fetchProject("PROJECT-3")
		).thenReturn(
			project
		);

		Mockito.when(
			_projectService.fetchProject("PROJECT-4")
		).thenReturn(
			null
		);

		List<JSONObject> organizationJSONObjects =
			_agentOrganizationService.getOrganizations("user@example.com");

		Assertions.assertEquals(
			List.of("PROJECT-1", "PROJECT-3"),
			_getExternalReferenceCodes(organizationJSONObjects));

		Mockito.verify(
			_projectService, Mockito.never()
		).fetchProject(
			"PROJECT-1"
		);

		Mockito.verify(
			_projectService
		).fetchProject(
			"PROJECT-3"
		);
	}

	private AccountBrief _createAccountBrief(long id) {
		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setId(id);

		return accountBrief;
	}

	private Entitlement _createEntitlement(String name) {
		Entitlement entitlement = Mockito.mock(Entitlement.class);

		Mockito.when(
			entitlement.getName()
		).thenReturn(
			name
		);

		return entitlement;
	}

	private Project _createProject(String externalReferenceCode, String name) {
		Project project = Mockito.mock(Project.class);

		Mockito.when(
			project.getExternalReferenceCode()
		).thenReturn(
			externalReferenceCode
		);

		Mockito.when(
			project.getName()
		).thenReturn(
			name
		);

		return project;
	}

	private ProjectMembership _createProjectMembership(
		String projectExternalReferenceCode) {

		ProjectMembership projectMembership = Mockito.mock(
			ProjectMembership.class);

		Mockito.when(
			projectMembership.getProjectExternalReferenceCode()
		).thenReturn(
			projectExternalReferenceCode
		);

		return projectMembership;
	}

	private List<String> _getExternalReferenceCodes(
		List<JSONObject> organizationJSONObjects) {

		return TransformUtil.transform(
			organizationJSONObjects,
			organizationJSONObject -> organizationJSONObject.getString(
				"externalReferenceCode"));
	}

	private void _givenEntitlements(
			String projectExternalReferenceCode, Entitlement... entitlements)
		throws Exception {

		Mockito.when(
			_entitlementService.getProjectEntitlements(
				projectExternalReferenceCode)
		).thenReturn(
			List.of(entitlements)
		);
	}

	private void _givenProjects(Project... projects) throws Exception {
		Mockito.when(
			_projectService.getProjects(10)
		).thenReturn(
			List.of(projects)
		);
	}

	private final AgentOrganizationService _agentOrganizationService =
		new AgentOrganizationService();
	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);
	private final ProjectMembershipService _projectMembershipService =
		Mockito.mock(ProjectMembershipService.class);
	private final ProjectPermission _projectPermission = Mockito.mock(
		ProjectPermission.class);
	private final ProjectService _projectService = Mockito.mock(
		ProjectService.class);
	private final UserAccount _userAccount = new UserAccount();
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}