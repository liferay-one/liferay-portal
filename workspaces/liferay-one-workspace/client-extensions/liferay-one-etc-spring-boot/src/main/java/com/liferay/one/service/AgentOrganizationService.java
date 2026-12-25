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
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * @author Ibai Ruiz
 */
@Service
public class AgentOrganizationService {

	public List<JSONObject> getOrganizations(String emailAddress)
		throws Exception {

		List<JSONObject> organizationJSONObjects = new ArrayList<>();

		UserAccount userAccount =
			_userAccountService.fetchUserAccountByEmailAddress(emailAddress);

		if (userAccount == null) {
			return organizationJSONObjects;
		}

		Map<String, Project> projects = _getProjects(userAccount);

		for (Project project : projects.values()) {
			if (organizationJSONObjects.size() >= 20) {
				break;
			}

			if (!_projectPermission.contains(
					ActionKeys.UPDATE, null, project.getExternalReferenceCode(),
					userAccount)) {

				continue;
			}

			organizationJSONObjects.add(_toJSONObject(project));
		}

		organizationJSONObjects.sort(
			Comparator.comparing(
				organizationJSONObject -> StringUtil.toLowerCase(
					organizationJSONObject.optString("name"), Locale.ROOT)));

		return organizationJSONObjects;
	}

	private Map<String, Project> _getProjects(UserAccount userAccount)
		throws Exception {

		Map<String, Project> projects = new LinkedHashMap<>();

		AccountBrief[] accountBriefs = userAccount.getAccountBriefs();

		if (accountBriefs != null) {
			for (int i = 0;
				 (i < accountBriefs.length) && (i < 20) &&
				 (projects.size() < _MAX_CANDIDATES); i++) {

				Long accountId = accountBriefs[i].getId();

				if (accountId == null) {
					continue;
				}

				for (Project project : _projectService.getProjects(accountId)) {
					if (projects.size() >= _MAX_CANDIDATES) {
						break;
					}

					projects.putIfAbsent(
						project.getExternalReferenceCode(), project);
				}
			}
		}

		Long userId = userAccount.getId();

		if ((userId == null) || (projects.size() >= _MAX_CANDIDATES)) {
			return projects;
		}

		for (ProjectMembership projectMembership :
				_projectMembershipService.getProjectMembershipsByUserId(
					userId)) {

			String projectExternalReferenceCode =
				projectMembership.getProjectExternalReferenceCode();

			if (Validator.isNull(projectExternalReferenceCode) ||
				projects.containsKey(projectExternalReferenceCode)) {

				continue;
			}

			if (projects.size() >= _MAX_CANDIDATES) {
				break;
			}

			Project project = _projectService.fetchProject(
				projectExternalReferenceCode);

			if (project == null) {
				continue;
			}

			projects.put(projectExternalReferenceCode, project);
		}

		return projects;
	}

	private JSONObject _toJSONObject(Project project) throws Exception {
		Set<String> entitlementNames = new TreeSet<>();

		for (Entitlement entitlement :
				_entitlementService.getProjectEntitlements(
					project.getExternalReferenceCode())) {

			if (Validator.isNull(entitlement.getName())) {
				continue;
			}

			entitlementNames.add(entitlement.getName());
		}

		return new JSONObject(
		).put(
			"entitlements", StringUtil.merge(entitlementNames, ", ")
		).put(
			"externalReferenceCode", project.getExternalReferenceCode()
		).put(
			"liferayVersion", StringPool.BLANK
		).put(
			"name", project.getName()
		);
	}

	private static final int _MAX_CANDIDATES = 50;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private ProjectMembershipService _projectMembershipService;

	@Autowired
	private ProjectPermission _projectPermission;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private UserAccountService _userAccountService;

}