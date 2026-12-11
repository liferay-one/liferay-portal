/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.synchronizer;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.Organization;
import com.liferay.one.jira.constants.AccountTeamRoleAssignmentConstants;
import com.liferay.one.jira.constants.TeamRoleConstants;
import com.liferay.one.jira.converter.AccountConverter;
import com.liferay.one.jira.converter.AccountTeamRoleAssignmentConverter;
import com.liferay.one.jira.converter.TeamConverter;
import com.liferay.one.jira.model.JiraAssetObject;
import com.liferay.one.jira.service.JiraAssetService;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.OrganizationService;
import com.liferay.one.util.FindUtil;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;

import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Drew Brokke
 */
@Component
public class AccountOrganizationSynchronizer {

	public void softDeleteByAccount(String accountExternalKey) {
		_jiraAssetService.softDeleteByAttribute(
			_accountTeamRoleAssignmentConverter,
			AccountTeamRoleAssignmentConstants.
				ATTRIBUTE_NAME_ACCOUNT_EXTERNAL_KEY,
			accountExternalKey);
	}

	public void softDeleteByOrganization(String organizationExternalKey) {
		_jiraAssetService.softDeleteByAttribute(
			_accountTeamRoleAssignmentConverter,
			AccountTeamRoleAssignmentConstants.ATTRIBUTE_NAME_TEAM_EXTERNAL_KEY,
			organizationExternalKey);
	}

	public void syncAssignOrganization(
			String organizationExternalKey, String accountExternalKey)
		throws Exception {

		syncAssignOrganization(
			organizationExternalKey, accountExternalKey, null);
	}

	public void syncAssignOrganization(
			String organizationExternalKey, String accountExternalKey,
			Date startDate)
		throws Exception {

		BiPredicate<JiraAssetObject, JiraAssetObject> biPredicate = null;

		if (startDate != null) {
			biPredicate = (existingJiraAssetObject, newJiraAssetObject) ->
				_jiraAssetService.isUpdatedSince(
					_accountTeamRoleAssignmentConverter, startDate,
					existingJiraAssetObject);
		}

		BiPredicate<JiraAssetObject, JiraAssetObject>
			shouldSkipUpdateBiPredicate = biPredicate;

		_keyedLock.withLock(
			accountExternalKey,
			() -> _syncAssignment(
				organizationExternalKey, accountExternalKey, false,
				shouldSkipUpdateBiPredicate));
	}

	public void syncOrganizations(
		String accountExternalKey, Set<String> organizationExternalKeys,
		Date startDate) {

		for (String organizationExternalKey : organizationExternalKeys) {
			try {
				syncAssignOrganization(
					organizationExternalKey, accountExternalKey, startDate);
			}
			catch (Exception exception) {
				_log.error(
					StringBundler.concat(
						"Unable to assign organization ",
						organizationExternalKey, " to account ",
						accountExternalKey),
					exception);
			}
		}

		try {
			syncUnassignStaleOrganizations(
				accountExternalKey, organizationExternalKeys, startDate);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to unassign stale organizations from account " +
					accountExternalKey,
				exception);
		}
	}

	public void syncUnassignOrganization(
			String organizationExternalKey, String accountExternalKey)
		throws Exception {

		_keyedLock.withLock(
			accountExternalKey,
			() -> _syncAssignment(
				organizationExternalKey, accountExternalKey, true, null));
	}

	public void syncUnassignStaleOrganizations(
		String accountExternalKey, Set<String> organizationExternalKeys,
		Date startDate) {

		if (!_accountTeamRoleAssignmentConverter.isSyncEnabled()) {
			return;
		}

		List<JiraAssetObject> jiraAssetObjects =
			_jiraAssetService.getJiraAssetObjects(
				_accountTeamRoleAssignmentConverter,
				aqlBuilder -> aqlBuilder.andEquals(
					accountExternalKey,
					AccountTeamRoleAssignmentConstants.
						ATTRIBUTE_NAME_ACCOUNT_EXTERNAL_KEY
				).andEquals(
					false,
					AccountTeamRoleAssignmentConstants.ATTRIBUTE_NAME_DELETED
				));

		for (JiraAssetObject jiraAssetObject : jiraAssetObjects) {
			String organizationExternalKey = jiraAssetObject.getAttributeValue(
				AccountTeamRoleAssignmentConstants.
					ATTRIBUTE_NAME_TEAM_EXTERNAL_KEY);

			if (FindUtil.containsIgnoreCase(
					organizationExternalKeys, organizationExternalKey)) {

				continue;
			}

			try {
				if (_isOrganizationAssigned(
						organizationExternalKey, accountExternalKey)) {

					if (_log.isWarnEnabled()) {
						_log.warn(
							StringBundler.concat(
								"Skipping stale organization ",
								organizationExternalKey, " on account ",
								accountExternalKey,
								" because it is still assigned"));
					}

					continue;
				}

				_keyedLock.withLock(
					accountExternalKey,
					() -> _syncAssignment(
						organizationExternalKey, accountExternalKey, true,
						(existingJiraAssetObject, newJiraAssetObject) ->
							_jiraAssetService.isUpdatedSince(
								_accountTeamRoleAssignmentConverter, startDate,
								existingJiraAssetObject)));
			}
			catch (Exception exception) {
				_log.error(
					StringBundler.concat(
						"Unable to unassign stale organization ",
						organizationExternalKey, " from account ",
						accountExternalKey),
					exception);
			}
		}
	}

	private boolean _isOrganizationAssigned(
			String organizationExternalKey, String accountExternalKey)
		throws Exception {

		Account account = _accountService.fetchAccountByExternalReferenceCode(
			accountExternalKey);

		if (account == null) {
			return false;
		}

		Set<String> assignedOrganizationExternalKeys = new LinkedHashSet<>();

		for (Organization organization :
				_organizationService.getAccountOrganizations(account.getId())) {

			assignedOrganizationExternalKeys.add(
				organization.getExternalReferenceCode());
		}

		return FindUtil.containsIgnoreCase(
			assignedOrganizationExternalKeys, organizationExternalKey);
	}

	private void _syncAssignment(
		String organizationExternalKey, String accountExternalKey,
		boolean deleted,
		BiPredicate<JiraAssetObject, JiraAssetObject>
			shouldSkipUpdateBiPredicate) {

		if (!_accountTeamRoleAssignmentConverter.isSyncEnabled()) {
			return;
		}

		if (_log.isInfoEnabled()) {
			if (deleted) {
				_log.info(
					StringBundler.concat(
						"Unassigning account ", accountExternalKey,
						" from organization ", organizationExternalKey));
			}
			else {
				_log.info(
					StringBundler.concat(
						"Assigning account ", accountExternalKey,
						" to organization ", organizationExternalKey));
			}
		}

		JiraAssetObject jiraAssetObject =
			_accountTeamRoleAssignmentConverter.toAssetObject(
				TeamRoleConstants.EXTERNAL_KEY_FIRST_LINE_SUPPORT,
				organizationExternalKey, accountExternalKey, deleted,
				new Date());

		jiraAssetObject.setAttributeValue(
			AccountTeamRoleAssignmentConstants.ATTRIBUTE_NAME_TEAM_ROLE,
			_teamRoleSynchronizer.getFirstLineSupportTeamRoleObjectId());

		String assignmentDescription = StringBundler.concat(
			"assign account ", accountExternalKey, " to organization ",
			organizationExternalKey);

		if (deleted) {
			assignmentDescription = StringBundler.concat(
				"unassign account ", accountExternalKey, " from organization ",
				organizationExternalKey);
		}

		String teamObjectId = _jiraAssetService.fetchReferenceObjectId(
			_teamConverter, organizationExternalKey, assignmentDescription);

		if (teamObjectId == null) {
			return;
		}

		String accountObjectId = _jiraAssetService.fetchReferenceObjectId(
			_accountConverter, accountExternalKey, assignmentDescription);

		if (accountObjectId == null) {
			return;
		}

		jiraAssetObject.setAttributeValue(
			AccountTeamRoleAssignmentConstants.ATTRIBUTE_NAME_TEAM,
			teamObjectId);
		jiraAssetObject.setAttributeValue(
			AccountTeamRoleAssignmentConstants.ATTRIBUTE_NAME_ACCOUNT,
			accountObjectId);

		_jiraAssetService.upsert(
			_accountTeamRoleAssignmentConverter, jiraAssetObject,
			shouldSkipUpdateBiPredicate);
	}

	private static final Log _log = LogFactory.getLog(
		AccountOrganizationSynchronizer.class);

	@Autowired
	private AccountConverter _accountConverter;

	@Autowired
	private AccountService _accountService;

	@Autowired
	private AccountTeamRoleAssignmentConverter
		_accountTeamRoleAssignmentConverter;

	@Autowired
	private JiraAssetService _jiraAssetService;

	@Autowired
	private KeyedLock _keyedLock;

	@Autowired
	private OrganizationService _organizationService;

	@Autowired
	private TeamConverter _teamConverter;

	@Autowired
	private TeamRoleSynchronizer _teamRoleSynchronizer;

}