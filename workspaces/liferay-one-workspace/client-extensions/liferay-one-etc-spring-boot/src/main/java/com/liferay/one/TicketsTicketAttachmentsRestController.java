/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.NoSuchAccountException;
import com.liferay.one.jira.exception.OrganizationNotFoundException;
import com.liferay.one.jira.model.JiraOrganization;
import com.liferay.one.jira.model.JiraSupportIssue;
import com.liferay.one.jira.service.JiraIssueService;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.one.service.UserAccountService;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;

import java.security.Principal;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Karoline Silva
 */
@RequestMapping("/tickets/{ticketId}/ticket-attachments")
@RestController
public class TicketsTicketAttachmentsRestController
	extends OneBaseRestController {

	@GetMapping("/download-access-check")
	public ResponseEntity<String> getDownloadAccessCheck(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("ticketId") String ticketId)
		throws Exception {

		JiraSupportIssue jiraSupportIssue =
			_jiraIssueService.getJiraSupportIssue(ticketId);

		if (jiraSupportIssue == null) {
			return new ResponseEntity<>(
				"INVALID_TICKET_NUMBER", HttpStatus.NOT_FOUND);
		}

		JiraOrganization jiraOrganization =
			jiraSupportIssue.getJiraOrganization();

		_checkPermission(
			ActionKeys.VIEW, jwt, jiraOrganization.getExternalKey());

		return new ResponseEntity<>(StringPool.BLANK, HttpStatus.OK);
	}

	@GetMapping("/upload-access-check")
	public ResponseEntity<String> getUploadAccessCheck(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("ticketId") String ticketId)
		throws Exception {

		if (!_jiraIssueService.isJiraSupportIssueKey(ticketId)) {
			return new ResponseEntity<>(
				"INVALID_TICKET_NUMBER", HttpStatus.NOT_FOUND);
		}

		JiraSupportIssue jiraSupportIssue = _fetchJiraSupportIssue(ticketId);

		if (jiraSupportIssue == null) {
			return new ResponseEntity<>(
				"INVALID_TICKET_NUMBER", HttpStatus.NOT_FOUND);
		}

		JiraOrganization jiraOrganization =
			jiraSupportIssue.getJiraOrganization();

		String projectExternalReferenceCode = jiraOrganization.getExternalKey();

		if (!_hasPermission(
				ActionKeys.VIEW, jwt, projectExternalReferenceCode)) {

			return new ResponseEntity<>(
				"INVALID_TICKET_NUMBER", HttpStatus.NOT_FOUND);
		}

		if (jiraSupportIssue.isClosed()) {
			return new ResponseEntity<>(
				"TICKET_IS_CLOSED", HttpStatus.BAD_REQUEST);
		}

		_checkPermission(ActionKeys.UPDATE, jwt, projectExternalReferenceCode);

		return new ResponseEntity<>(StringPool.BLANK, HttpStatus.OK);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<String> handleException(Exception exception) {
		_log.error(exception);

		return new ResponseEntity<>(
			"UNEXPECTED_ERROR", HttpStatus.INTERNAL_SERVER_ERROR);
	}

	@ExceptionHandler(OrganizationNotFoundException.class)
	public ResponseEntity<String> handleException(
		OrganizationNotFoundException organizationNotFoundException) {

		_log.error(organizationNotFoundException);

		return new ResponseEntity<>(
			"JIRA_ORGANIZATION_ERROR", HttpStatus.INTERNAL_SERVER_ERROR);
	}

	@ExceptionHandler(PrincipalException.class)
	public ResponseEntity<String> handleException(
		Principal principal, PrincipalException principalException) {

		_log.error(principalException);

		return new ResponseEntity<>("FORBIDDEN_ACCESS", HttpStatus.FORBIDDEN);
	}

	private void _checkPermission(
			String actionId, Jwt jwt, String projectExternalReferenceCode)
		throws Exception {

		if (!_hasPermission(actionId, jwt, projectExternalReferenceCode)) {
			throw new PrincipalException();
		}
	}

	private JiraSupportIssue _fetchJiraSupportIssue(String ticketId) {
		try {
			return _jiraIssueService.getJiraSupportIssue(ticketId);
		}
		catch (OrganizationNotFoundException organizationNotFoundException) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to get the organization of Jira issue " + ticketId,
					organizationNotFoundException);
			}

			return null;
		}
	}

	private boolean _hasPermission(
			String actionId, Jwt jwt, String projectExternalReferenceCode)
		throws Exception {

		UserAccount userAccount = _userAccountService.getMyUserAccount(jwt);

		for (RoleBrief roleBrief : userAccount.getRoleBriefs()) {
			String roleBriefName = roleBrief.getName();

			if (roleBriefName.equals(RoleConstants.NAME_PROVISIONING_WORKER)) {
				return true;
			}
		}

		try {
			return _projectPermission.contains(
				actionId, jwt, projectExternalReferenceCode, userAccount);
		}
		catch (NoSuchAccountException noSuchAccountException) {
			if (_log.isDebugEnabled()) {
				_log.debug(noSuchAccountException);
			}

			return false;
		}
	}

	private static final Log _log = LogFactory.getLog(
		TicketsTicketAttachmentsRestController.class);

	@Autowired
	private JiraIssueService _jiraIssueService;

	@Autowired
	private ProjectPermission _projectPermission;

	@Autowired
	private UserAccountService _userAccountService;

}