/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountRole;
import com.liferay.headless.admin.user.client.dto.v1_0.Organization;
import com.liferay.headless.admin.user.client.dto.v1_0.OrganizationBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.Role;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.jira.synchronizer.AccountSynchronizer;
import com.liferay.one.jira.synchronizer.AccountUserAccountRoleSynchronizer;
import com.liferay.one.jira.synchronizer.AccountUserAccountSynchronizer;
import com.liferay.one.jira.synchronizer.OrganizationSynchronizer;
import com.liferay.one.jira.synchronizer.OrganizationUserAccountRoleSynchronizer;
import com.liferay.one.jira.synchronizer.OrganizationUserAccountSynchronizer;
import com.liferay.one.jira.synchronizer.UserAccountSynchronizer;
import com.liferay.one.model.Project;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.okta.service.OktaService;
import com.liferay.one.util.FindUtil;
import com.liferay.one.util.UserAccountUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import javax.annotation.PreDestroy;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Amos Fong
 */
@Component
public class UserAssignmentService {

	public boolean assignAccount(Account account, long userId)
		throws Exception {

		if (_userAccountService.hasAccountUserAccount(
				account.getId(), userId)) {

			return false;
		}

		_oktaService.activateContact(userId);

		_accountService.addAccountUserAccount(account.getId(), userId);

		_syncAccountMembershipToJSM(account, userId);

		_syncUserGroups(userId);

		return true;
	}

	public void assignAccountRole(
			Account account, AccountRole accountRole, long userId)
		throws Exception {

		UserAccount userAccount = _userAccountService.getUserAccount(userId);

		Set<String> accountRoleNames = UserAccountUtil.getAccountRoleNames(
			userAccount, account.getId());

		if (accountRoleNames.contains(accountRole.getName())) {
			return;
		}

		if (!UserAccountUtil.hasAccountMembership(
				userAccount, account.getId())) {

			_oktaService.activateContact(userId);

			_accountService.addAccountUserAccount(account.getId(), userId);
		}

		_accountService.addAccountUserAccountRole(
			account.getId(), accountRole.getId(), userId);

		_syncAccountMembershipToJSM(account, userId);

		_sendPartnerAccountRoleEmail(
			account, accountRole.getName(), true, userAccount);

		_syncCloudNativeOktaApplication(
			account, accountRole.getName(), true, userAccount);

		_cloudNativeOktaService.syncAccountRole(
			account, accountRole.getName(), true, userAccount);

		_syncUserGroups(userId);
	}

	public void assignCloudNativeOktaApplication(
			Account account, String oktaApplicationId)
		throws Exception {

		for (UserAccount userAccount :
				_userAccountService.getAccountUserAccounts(account.getId())) {

			Set<String> accountRoleNames = UserAccountUtil.getAccountRoleNames(
				userAccount, account.getId());

			if (!accountRoleNames.contains(
					RoleConstants.NAME_CLOUD_NATIVE_CONTACT)) {

				continue;
			}

			try {
				_oktaService.assignUserToApplication(
					oktaApplicationId, userAccount.getEmailAddress());
			}
			catch (Exception exception) {
				_log.error(
					StringBundler.concat(
						"Unable to assign user ", userAccount.getId(),
						" to Cloud Native Okta application ",
						oktaApplicationId),
					exception);
			}
		}
	}

	public void assignOrganization(long organizationId, long userId)
		throws Exception {

		UserAccount userAccount = _userAccountService.getUserAccount(userId);

		if (_hasOrganization(organizationId, userAccount)) {
			return;
		}

		boolean oktaGroupOrganization = _isOktaGroupOrganization(
			organizationId);

		if (!oktaGroupOrganization) {
			_oktaService.activateContact(userId);
		}

		_organizationService.addOrganizationUserAccountByEmailAddress(
			userAccount.getEmailAddress(), organizationId);

		if (oktaGroupOrganization) {
			return;
		}

		_syncOrganizationUserAccountsToJSM(
			_organizationService.getOrganization(organizationId), userId);
	}

	public void assignOrganizationRole(
			long organizationId, long organizationRoleId, long userId)
		throws Exception {

		_roleService.addOrganizationUserAccountRole(
			organizationId, organizationRoleId, userId);

		_syncOrganizationRoleToJSM(
			true, organizationId, organizationRoleId, userId);
	}

	public void assignProjectRole(
			Project project, String projectRoleExternalReferenceCode,
			long userId)
		throws Exception {

		String projectExternalReferenceCode =
			project.getExternalReferenceCode();

		ProjectMembership projectMembership =
			_projectMembershipService.fetchProjectMembership(
				projectExternalReferenceCode, projectRoleExternalReferenceCode,
				userId);

		if (projectMembership != null) {
			return;
		}

		if (!_userAccountService.hasAccountUserAccount(
				project.getAccountId(), userId)) {

			_oktaService.activateContact(userId);

			_accountService.addAccountUserAccount(
				project.getAccountId(), userId);
		}

		_projectMembershipService.addProjectMembership(
			projectExternalReferenceCode, projectRoleExternalReferenceCode,
			userId);

		_executeSync(
			() -> {
				_syncProjectMembershipToJSM(
					true, project, projectRoleExternalReferenceCode, userId);

				_syncUserGroups(userId);
			});
	}

	@PreDestroy
	public void destroy() throws InterruptedException {
		_executorService.shutdown();

		if (_executorService.awaitTermination(
				_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {

			return;
		}

		List<Runnable> runnables = _executorService.shutdownNow();

		_log.error(
			StringBundler.concat(
				"Unable to finish ", runnables.size(),
				" queued user assignment syncs before shutdown"));
	}

	public void syncOktaGroupOrganizations(long userId) throws Exception {
		UserAccount userAccount = _userAccountService.getUserAccount(userId);

		Set<String> groupIds = new HashSet<>(
			_oktaService.getContactGroupIds(userAccount.getEmailAddress()));

		Set<Long> groupOrganizationIds = new HashSet<>();
		Set<Long> linkedOrganizationIds = new HashSet<>();

		Map<Long, String> oktaGroupIds = _organizationService.getOktaGroupIds();

		for (Map.Entry<Long, String> entry : oktaGroupIds.entrySet()) {
			linkedOrganizationIds.add(entry.getKey());

			if (!groupIds.contains(entry.getValue())) {
				continue;
			}

			groupOrganizationIds.add(entry.getKey());
		}

		for (long organizationId : groupOrganizationIds) {
			assignOrganization(organizationId, userId);
		}

		OrganizationBrief[] organizationBriefs =
			userAccount.getOrganizationBriefs();

		if (organizationBriefs == null) {
			return;
		}

		for (OrganizationBrief organizationBrief : organizationBriefs) {
			long organizationId = organizationBrief.getId();

			if (!linkedOrganizationIds.contains(organizationId) ||
				groupOrganizationIds.contains(organizationId)) {

				continue;
			}

			unassignOrganization(organizationId, userId);
		}
	}

	public void unassignAccount(Account account, long userId) throws Exception {
		UserAccount userAccount = _userAccountService.getUserAccount(userId);

		AccountBrief accountBrief = FindUtil.findFirst(
			userAccount.getAccountBriefs(),
			accountBrief1 -> Objects.equals(
				account.getId(), accountBrief1.getId()));

		if (accountBrief == null) {
			return;
		}

		RoleBrief[] roleBriefs = accountBrief.getRoleBriefs();

		if (roleBriefs != null) {
			for (RoleBrief roleBrief : roleBriefs) {
				_cloudNativeOktaService.syncAccountRole(
					account, roleBrief.getName(), false, userAccount);
			}
		}

		List<Runnable> runnables = new ArrayList<>();

		for (ProjectMembership projectMembership :
				_projectMembershipService.getProjectMemberships(
					account.getId(), userId)) {

			Project project = _projectService.fetchProject(
				projectMembership.getProjectExternalReferenceCode());

			if (project == null) {
				continue;
			}

			String roleExternalReferenceCode =
				projectMembership.getRoleExternalReferenceCode();

			if (!_projectMembershipService.deleteProjectMembership(
					project.getExternalReferenceCode(),
					roleExternalReferenceCode, userId)) {

				continue;
			}

			runnables.add(
				() -> _syncProjectMembershipToJSM(
					false, project, roleExternalReferenceCode, userId));
		}

		_accountService.removeAccountUserAccount(account.getId(), userId);

		if (roleBriefs != null) {
			for (RoleBrief roleBrief : roleBriefs) {
				runnables.add(
					() -> _syncAccountRoleUnassignmentToJSM(
						account, roleBrief.getExternalReferenceCode(),
						userAccount));

				_sendPartnerAccountRoleEmail(
					account, roleBrief.getName(), false, userAccount);

				_syncCloudNativeOktaApplication(
					account, roleBrief.getName(), false, userAccount);
			}
		}

		_subscriptionEntryService.deleteAccountActivationKeySubscriptionEntries(
			account.getId(), userId);

		runnables.add(() -> _syncAccountMembershipToJSM(account, userId));
		runnables.add(() -> _syncUserGroups(userId));

		_executeSync(() -> runnables.forEach(Runnable::run));
	}

	public void unassignAccountRole(
			Account account, AccountRole accountRole, long userId)
		throws Exception {

		UserAccount userAccount = _userAccountService.getUserAccount(userId);

		Set<String> accountRoleNames = UserAccountUtil.getAccountRoleNames(
			userAccount, account.getId());

		if (!accountRoleNames.contains(accountRole.getName())) {
			return;
		}

		_cloudNativeOktaService.syncAccountRole(
			account, accountRole.getName(), false, userAccount);

		_accountService.removeAccountUserAccountRole(
			account.getId(), accountRole.getId(), userId);

		_syncAccountRoleUnassignmentToJSM(
			account, accountRole.getExternalReferenceCode(), userAccount);

		_syncAccountMembershipToJSM(account, userId);

		_sendPartnerAccountRoleEmail(
			account, accountRole.getName(), false, userAccount);

		_syncCloudNativeOktaApplication(
			account, accountRole.getName(), false, userAccount);

		_syncUserGroups(userId);
	}

	public void unassignOrganization(long organizationId, long userId)
		throws Exception {

		UserAccount userAccount = _userAccountService.getUserAccount(userId);

		if (!_hasOrganization(organizationId, userAccount)) {
			return;
		}

		Organization organization = _organizationService.getOrganization(
			organizationId);

		_organizationService.removeOrganizationUserAccountByEmailAddress(
			userAccount.getEmailAddress(), organizationId);

		if (_isOktaGroupOrganization(organizationId)) {
			return;
		}

		_syncOrganizationRolesUnassignmentToJSM(organization, userAccount);

		_syncOrganizationUserAccountsToJSM(organization, userId);
	}

	public void unassignOrganizationRole(
			long organizationId, long organizationRoleId, long userId)
		throws Exception {

		_roleService.removeOrganizationUserAccountRole(
			organizationId, organizationRoleId, userId);

		_syncOrganizationRoleToJSM(
			false, organizationId, organizationRoleId, userId);
	}

	public void unassignProjectRole(
			Project project, String projectRoleExternalReferenceCode,
			long userId)
		throws Exception {

		if (!_projectMembershipService.deleteProjectMembership(
				project.getExternalReferenceCode(),
				projectRoleExternalReferenceCode, userId)) {

			return;
		}

		_executeSync(
			() -> {
				_syncProjectMembershipToJSM(
					false, project, projectRoleExternalReferenceCode, userId);

				_syncUserGroups(userId);
			});
	}

	private void _executeSync(Runnable runnable) {
		try {
			_executorService.execute(runnable);
		}
		catch (RejectedExecutionException rejectedExecutionException) {
			_log.error(
				"Unable to queue user assignment sync",
				rejectedExecutionException);
		}
	}

	private boolean _hasOrganization(
		long organizationId, UserAccount userAccount) {

		OrganizationBrief[] organizationBriefs =
			userAccount.getOrganizationBriefs();

		if (organizationBriefs == null) {
			return false;
		}

		for (OrganizationBrief organizationBrief : organizationBriefs) {
			if (Objects.equals(organizationBrief.getId(), organizationId)) {
				return true;
			}
		}

		return false;
	}

	private boolean _isOktaGroupOrganization(long organizationId) {
		try {
			Map<Long, String> oktaGroupIds =
				_organizationService.getOktaGroupIds();

			return oktaGroupIds.containsKey(organizationId);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to get the organizations linked to Okta groups",
				exception);

			return false;
		}
	}

	private void _sendPartnerAccountRoleEmail(
		Account account, String accountRoleName, boolean assigned,
		UserAccount userAccount) {

		if (!RoleConstants.namesPartnerAccountRoles.contains(accountRoleName)) {
			return;
		}

		String roleAction = _ROLE_ACTION_UNASSIGNED;

		if (assigned) {
			roleAction = _ROLE_ACTION_ASSIGNED;
		}

		try {
			_provisioningEmailService.sendPartnerUserUpdateEmail(
				account, userAccount, accountRoleName, roleAction);
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to send partner user update email for account ",
					"role ", accountRoleName, " and user ",
					userAccount.getId()),
				exception);
		}
	}

	private void _syncAccountMembershipToJSM(Account account, long userId) {
		try {
			_accountUserAccountSynchronizer.syncAccountUserAccountMembership(
				account, _userAccountService.getUserAccount(userId));
		}
		catch (Exception exception) {
			_log.error(
				"Unable to sync membership for user " + userId + " to JSM",
				exception);
		}
	}

	private void _syncAccountRoleUnassignmentToJSM(
		Account account, String accountRoleExternalReferenceCode,
		UserAccount userAccount) {

		try {
			_accountUserAccountRoleSynchronizer.syncUnassignRole(
				accountRoleExternalReferenceCode,
				userAccount.getExternalReferenceCode(),
				account.getExternalReferenceCode());
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to sync contact role unassignment ",
					accountRoleExternalReferenceCode, " for user ",
					userAccount.getId(), " to JSM"),
				exception);
		}
	}

	private void _syncCloudNativeOktaApplication(
		Account account, String accountRoleName, boolean assigned,
		UserAccount userAccount) {

		if (!Objects.equals(
				accountRoleName, RoleConstants.NAME_CLOUD_NATIVE_CONTACT)) {

			return;
		}

		try {
			String oktaApplicationId = _propertyService.getPropertyValue(
				account.getId(), PropertyConstants.NAME_OKTA_APPLICATION);

			if (Validator.isNull(oktaApplicationId)) {
				return;
			}

			if (assigned) {
				_oktaService.assignUserToApplication(
					oktaApplicationId, userAccount.getEmailAddress());
			}
			else {
				_oktaService.unassignUserFromApplication(
					oktaApplicationId, userAccount.getEmailAddress());
			}
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to sync Cloud Native Okta application for user ",
					userAccount.getId(), " and account ", account.getId()),
				exception);
		}
	}

	private void _syncOrganizationRoleToJSM(
		boolean assigned, long organizationId, long organizationRoleId,
		long userId) {

		try {
			Organization organization = _organizationService.getOrganization(
				organizationId);
			Role role = _roleService.getRole(organizationRoleId);
			UserAccount userAccount = _userAccountService.getUserAccount(
				userId);

			if (assigned) {
				_organizationUserAccountRoleSynchronizer.syncAssignRole(
					role.getExternalReferenceCode(),
					userAccount.getExternalReferenceCode(),
					organization.getExternalReferenceCode());
			}
			else {
				_organizationUserAccountRoleSynchronizer.syncUnassignRole(
					role.getExternalReferenceCode(),
					userAccount.getExternalReferenceCode(),
					organization.getExternalReferenceCode());
			}

			_organizationUserAccountSynchronizer.
				syncOrganizationUserAccountMembership(
					organization, userAccount);
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to sync organization role ", organizationRoleId,
					" for user ", userId, " to JSM"),
				exception);
		}
	}

	private void _syncOrganizationRolesUnassignmentToJSM(
		Organization organization, UserAccount userAccount) {

		OrganizationBrief organizationBrief = FindUtil.findFirst(
			userAccount.getOrganizationBriefs(),
			organizationBrief1 -> Objects.equals(
				organization.getExternalReferenceCode(),
				organizationBrief1.getExternalReferenceCode()));

		if (organizationBrief == null) {
			return;
		}

		RoleBrief[] roleBriefs = organizationBrief.getRoleBriefs();

		if (roleBriefs == null) {
			return;
		}

		for (RoleBrief roleBrief : roleBriefs) {
			try {
				_organizationUserAccountRoleSynchronizer.syncUnassignRole(
					roleBrief.getExternalReferenceCode(),
					userAccount.getExternalReferenceCode(),
					organization.getExternalReferenceCode());
			}
			catch (Exception exception) {
				_log.error(
					StringBundler.concat(
						"Unable to sync organization contact role ",
						"unassignment for role ",
						roleBrief.getExternalReferenceCode(), " to JSM"),
					exception);
			}
		}
	}

	private void _syncOrganizationUserAccountsToJSM(
		Organization organization, long userId) {

		try {
			UserAccount userAccount = _userAccountService.getUserAccount(
				userId);

			_userAccountSynchronizer.syncUserAccountOrganizations(userAccount);
			_userAccountSynchronizer.syncUserAccountRoles(userAccount);

			_organizationSynchronizer.syncOrganizationUserAccounts(
				organization);
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to sync organization membership for user ", userId,
					" and organization ",
					organization.getExternalReferenceCode(), " to JSM"),
				exception);
		}
	}

	private void _syncProjectMembershipToJSM(
		boolean assigned, Project project,
		String projectRoleExternalReferenceCode, long userId) {

		try {
			boolean synced = _accountSynchronizer.syncProjectUserAccounts(
				project);

			_accountSynchronizer.syncAccountUserAccounts(
				_accountService.getAccount(
					project.getAccountExternalReferenceCode()));

			UserAccount userAccount = _userAccountService.getUserAccount(
				userId);

			_userAccountSynchronizer.syncUserAccountAccounts(userAccount);
			_userAccountSynchronizer.syncUserAccountRoles(userAccount);

			if (!synced) {
				return;
			}

			if (assigned) {
				_accountUserAccountRoleSynchronizer.syncAssignRole(
					projectRoleExternalReferenceCode,
					userAccount.getExternalReferenceCode(),
					project.getExternalReferenceCode());
			}
			else {
				_accountUserAccountRoleSynchronizer.syncUnassignRole(
					projectRoleExternalReferenceCode,
					userAccount.getExternalReferenceCode(),
					project.getExternalReferenceCode());
			}
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to sync project membership for user ", userId,
					" and project ", project.getExternalReferenceCode(),
					" to JSM"),
				exception);
		}
	}

	private void _syncUserGroups(long userId) {
		try {
			_userGroupService.syncUserAccountUserGroups(userId);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to sync user groups for user " + userId, exception);
		}
	}

	private static final String _ROLE_ACTION_ASSIGNED = "Assigned";

	private static final String _ROLE_ACTION_UNASSIGNED = "Unassigned";

	private static final long _SHUTDOWN_TIMEOUT_SECONDS = 20;

	private static final Log _log = LogFactory.getLog(
		UserAssignmentService.class);

	@Autowired
	private AccountService _accountService;

	@Autowired
	private AccountSynchronizer _accountSynchronizer;

	@Autowired
	private AccountUserAccountRoleSynchronizer
		_accountUserAccountRoleSynchronizer;

	@Autowired
	private AccountUserAccountSynchronizer _accountUserAccountSynchronizer;

	@Autowired
	private CloudNativeOktaService _cloudNativeOktaService;

	private final ExecutorService _executorService =
		Executors.newSingleThreadExecutor(
			runnable -> new Thread(runnable, "User Assignment Sync"));

	@Autowired
	private OktaService _oktaService;

	@Autowired
	private OrganizationService _organizationService;

	@Autowired
	private OrganizationSynchronizer _organizationSynchronizer;

	@Autowired
	private OrganizationUserAccountRoleSynchronizer
		_organizationUserAccountRoleSynchronizer;

	@Autowired
	private OrganizationUserAccountSynchronizer
		_organizationUserAccountSynchronizer;

	@Autowired
	private ProjectMembershipService _projectMembershipService;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private PropertyService _propertyService;

	@Autowired
	private ProvisioningEmailService _provisioningEmailService;

	@Autowired
	private RoleService _roleService;

	@Autowired
	private SubscriptionEntryService _subscriptionEntryService;

	@Autowired
	private UserAccountService _userAccountService;

	@Autowired
	private UserAccountSynchronizer _userAccountSynchronizer;

	@Autowired
	private UserGroupService _userGroupService;

}