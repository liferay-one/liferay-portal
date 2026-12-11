/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.synchronizer;

import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.OrganizationBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.Phone;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.jira.constants.ContactConstants;
import com.liferay.one.jira.converter.AccountConverter;
import com.liferay.one.jira.converter.ContactConverter;
import com.liferay.one.jira.converter.ContactRoleConverter;
import com.liferay.one.jira.converter.PhoneConverter;
import com.liferay.one.jira.converter.TeamConverter;
import com.liferay.one.jira.model.JiraAssetObject;
import com.liferay.one.jira.service.JiraAssetService;
import com.liferay.one.service.OrganizationService;
import com.liferay.one.service.ProjectMembershipService;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;

import java.util.Date;
import java.util.List;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Drew Brokke
 */
@Component
public class UserAccountSynchronizer {

	public void deleteUserAccount(String externalReferenceCode) {
		_keyedLock.withLock(
			externalReferenceCode,
			() -> {
				if (_log.isInfoEnabled()) {
					_log.info(
						"Deleting user account " + externalReferenceCode +
							" from JSM");
				}

				try {
					_accountUserAccountRoleSynchronizer.softDeleteByUserAccount(
						externalReferenceCode);
				}
				catch (Exception exception) {
					_log.error(
						StringBundler.concat(
							"Unable to soft delete account contact role ",
							"assignments for user account ",
							externalReferenceCode),
						exception);
				}

				try {
					_organizationUserAccountRoleSynchronizer.
						softDeleteByUserAccount(externalReferenceCode);
				}
				catch (Exception exception) {
					_log.error(
						StringBundler.concat(
							"Unable to soft delete team contact role ",
							"assignments for user account ",
							externalReferenceCode),
						exception);
				}

				_jiraAssetService.delete(
					_contactConverter, externalReferenceCode);
			});
	}

	public void syncUserAccount(UserAccount userAccount) {
		syncUserAccount(userAccount, null);
	}

	public void syncUserAccount(UserAccount userAccount, Date startDate) {
		_keyedLock.withLock(
			userAccount.getExternalReferenceCode(),
			() -> _syncUserAccount(
				_createUserAccountSyncModel(userAccount), startDate));
	}

	public void syncUserAccountAccounts(UserAccount userAccount) {
		if (_log.isInfoEnabled()) {
			_log.info(
				"Syncing accounts for user account " +
					userAccount.getExternalReferenceCode() + " to JSM");
		}

		UserAccountSyncModel userAccountSyncModel = _createUserAccountSyncModel(
			userAccount);

		JiraAssetObject jiraAssetObject = _contactConverter.toAssetObject(
			userAccount);

		jiraAssetObject.setAttributeValue(
			ContactConstants.ATTRIBUTE_NAME_ACCOUNT,
			_getAccountObjectIds(userAccountSyncModel));

		_keyedLock.withLock(
			userAccount.getExternalReferenceCode(),
			() -> _upsert(jiraAssetObject, userAccount));
	}

	public void syncUserAccountOrganizations(UserAccount userAccount) {
		if (_log.isInfoEnabled()) {
			_log.info(
				"Syncing organizations for user account " +
					userAccount.getExternalReferenceCode() + " to JSM");
		}

		UserAccountSyncModel userAccountSyncModel = _createUserAccountSyncModel(
			userAccount);

		JiraAssetObject jiraAssetObject = _contactConverter.toAssetObject(
			userAccount);

		jiraAssetObject.setAttributeValue(
			ContactConstants.ATTRIBUTE_NAME_TEAMS,
			_jiraAssetService.fetchReferenceObjectIds(
				_teamConverter, userAccountSyncModel.getJSMOrganizationBriefs(),
				OrganizationBrief::getExternalReferenceCode));

		_keyedLock.withLock(
			userAccount.getExternalReferenceCode(),
			() -> _upsert(jiraAssetObject, userAccount));
	}

	public void syncUserAccountRoles(UserAccount userAccount) {
		if (_log.isInfoEnabled()) {
			_log.info(
				"Syncing roles for user account " +
					userAccount.getExternalReferenceCode() + " to JSM");
		}

		UserAccountSyncModel userAccountSyncModel = _createUserAccountSyncModel(
			userAccount);

		JiraAssetObject jiraAssetObject = _contactConverter.toAssetObject(
			userAccount);

		jiraAssetObject.setAttributeValue(
			ContactConstants.ATTRIBUTE_NAME_CONTACT_ROLES,
			_jiraAssetService.fetchReferenceObjectIds(
				_contactRoleConverter, userAccountSyncModel.getRoleBriefs(),
				RoleBrief::getExternalReferenceCode));

		_keyedLock.withLock(
			userAccount.getExternalReferenceCode(),
			() -> _upsert(jiraAssetObject, userAccount));
	}

	private UserAccountSyncModel _createUserAccountSyncModel(
		UserAccount userAccount) {

		return new UserAccountSyncModel(
			_organizationService, _projectMembershipService, userAccount);
	}

	private List<String> _getAccountObjectIds(
		UserAccountSyncModel userAccountSyncModel) {

		return _jiraAssetService.fetchReferenceObjectIds(
			_accountConverter,
			userAccountSyncModel.getAccountExternalReferenceCodes(),
			externalReferenceCode -> externalReferenceCode);
	}

	private void _syncContactRoleAssignments(
		UserAccountSyncModel userAccountSyncModel, Date startDate) {

		for (AccountBrief accountBrief :
				userAccountSyncModel.getAccountBriefs()) {

			RoleBrief[] roleBriefs = accountBrief.getRoleBriefs();

			if (roleBriefs == null) {
				continue;
			}

			for (RoleBrief roleBrief : roleBriefs) {
				try {
					_accountUserAccountRoleSynchronizer.syncAssignRole(
						roleBrief.getExternalReferenceCode(),
						userAccountSyncModel.getExternalReferenceCode(),
						accountBrief.getExternalReferenceCode(), startDate);
				}
				catch (Exception exception) {
					_log.error(
						StringBundler.concat(
							"Unable to sync account contact role assignment ",
							"for role ", roleBrief.getExternalReferenceCode(),
							" for user account ",
							userAccountSyncModel.getExternalReferenceCode(),
							" on account ",
							accountBrief.getExternalReferenceCode()),
						exception);
				}
			}
		}
	}

	private void _syncOrganizationRoleAssignments(
		UserAccountSyncModel userAccountSyncModel, Date startDate) {

		List<OrganizationBrief> organizationBriefs =
			userAccountSyncModel.getJSMOrganizationBriefs();

		if (organizationBriefs == null) {
			return;
		}

		for (OrganizationBrief organizationBrief : organizationBriefs) {
			RoleBrief[] roleBriefs = organizationBrief.getRoleBriefs();

			if (roleBriefs == null) {
				continue;
			}

			for (RoleBrief roleBrief : roleBriefs) {
				try {
					_organizationUserAccountRoleSynchronizer.syncAssignRole(
						roleBrief.getExternalReferenceCode(),
						userAccountSyncModel.getExternalReferenceCode(),
						organizationBrief.getExternalReferenceCode(),
						startDate);
				}
				catch (Exception exception) {
					_log.error(
						StringBundler.concat(
							"Unable to sync organization contact role ",
							"assignment for role ",
							roleBrief.getExternalReferenceCode(),
							" for user account ",
							userAccountSyncModel.getExternalReferenceCode(),
							" on organization ",
							organizationBrief.getExternalReferenceCode()),
						exception);
				}
			}
		}
	}

	private void _syncUserAccount(
		UserAccountSyncModel userAccountSyncModel, Date startDate) {

		UserAccount userAccount = userAccountSyncModel.getUserAccount();

		if (_log.isInfoEnabled()) {
			_log.info(
				"Syncing user account " +
					userAccount.getExternalReferenceCode() + " to JSM");
		}

		JiraAssetObject jiraAssetObject = _contactConverter.toAssetObject(
			userAccount);

		jiraAssetObject.setAttributeValue(
			ContactConstants.ATTRIBUTE_NAME_ACCOUNT,
			_getAccountObjectIds(userAccountSyncModel));
		jiraAssetObject.setAttributeValue(
			ContactConstants.ATTRIBUTE_NAME_CONTACT_ROLES,
			_jiraAssetService.fetchReferenceObjectIds(
				_contactRoleConverter, userAccountSyncModel.getRoleBriefs(),
				RoleBrief::getExternalReferenceCode));
		jiraAssetObject.setAttributeValue(
			ContactConstants.ATTRIBUTE_NAME_TEAMS,
			_jiraAssetService.fetchReferenceObjectIds(
				_teamConverter, userAccountSyncModel.getJSMOrganizationBriefs(),
				OrganizationBrief::getExternalReferenceCode));
		jiraAssetObject.setAttributeValue(
			ContactConstants.ATTRIBUTE_NAME_PHONES,
			_jiraAssetService.getOrCreateReferenceObjectIds(
				_phoneConverter, userAccountSyncModel.getTelephones(),
				Phone::getPhoneNumber, _phoneConverter::toAssetObject));

		_upsert(jiraAssetObject, userAccount);

		_syncContactRoleAssignments(userAccountSyncModel, startDate);
		_syncOrganizationRoleAssignments(userAccountSyncModel, startDate);
	}

	private void _upsert(
		JiraAssetObject jiraAssetObject, UserAccount userAccount) {

		_jiraAssetService.upsert(
			_contactConverter, jiraAssetObject,
			aqlBuilder -> aqlBuilder.andEquals(
				userAccount.getEmailAddress(),
				ContactConstants.ATTRIBUTE_NAME_EMAIL_ADDRESS
			).andNotLike(
				_NAME_PREFIX_DUPLICATE, ContactConstants.ATTRIBUTE_NAME_NAME
			),
			null);
	}

	private static final String _NAME_PREFIX_DUPLICATE = "DUPLICATE of";

	private static final Log _log = LogFactory.getLog(
		UserAccountSynchronizer.class);

	@Autowired
	private AccountConverter _accountConverter;

	@Autowired
	private AccountUserAccountRoleSynchronizer
		_accountUserAccountRoleSynchronizer;

	@Autowired
	private ContactConverter _contactConverter;

	@Autowired
	private ContactRoleConverter _contactRoleConverter;

	@Autowired
	private JiraAssetService _jiraAssetService;

	@Autowired
	private KeyedLock _keyedLock;

	@Autowired
	private OrganizationService _organizationService;

	@Autowired
	private OrganizationUserAccountRoleSynchronizer
		_organizationUserAccountRoleSynchronizer;

	@Autowired
	private PhoneConverter _phoneConverter;

	@Autowired
	private ProjectMembershipService _projectMembershipService;

	@Autowired
	private TeamConverter _teamConverter;

}