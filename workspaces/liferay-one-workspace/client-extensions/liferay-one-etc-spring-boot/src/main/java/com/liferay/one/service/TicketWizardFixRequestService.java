/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.jira.service.KnownIssueService;
import com.liferay.one.model.FixRequestCreated;
import com.liferay.one.model.TicketCreated;
import com.liferay.one.util.KnownIssueUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.json.JSONException;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@Service
public class TicketWizardFixRequestService {

	public FixRequestCreated createFixRequest(
			String body, Jwt jwt, String projectExternalReferenceCode)
		throws Exception {

		JSONObject jsonObject = null;

		try {
			jsonObject = new JSONObject(body);
		}
		catch (JSONException jsonException) {
			ResponseStatusException responseStatusException =
				new ResponseStatusException(
					HttpStatus.BAD_REQUEST, "INVALID_REQUEST", jsonException);

			ProblemDetail problemDetail = responseStatusException.getBody();

			problemDetail.setProperty("fields", List.of("body"));

			throw responseStatusException;
		}

		Set<String> fields = new LinkedHashSet<>();

		String description = _getString(fields, jsonObject, "description");

		String rawIssueKey = _getString(fields, jsonObject, "issueKey");

		String issueKey = rawIssueKey.trim();

		if (!KnownIssueUtil.isPublicKey(issueKey)) {
			fields.add("issueKey");
		}

		if (!fields.isEmpty()) {
			throw _createBadRequestException(
				"INVALID_REQUEST", fields.toArray(new String[0]));
		}

		JSONObject issueJSONObject = _getIssueJSONObject(issueKey);

		JSONObject fixStatusJSONObject = KnownIssueUtil.getFixStatus(
			issueJSONObject);

		if (Objects.equals(
				fixStatusJSONObject.optString("fixStatus"), "none")) {

			throw new ResponseStatusException(
				HttpStatus.CONFLICT, "NO_FIX_AVAILABLE");
		}

		String title = _getTitle(issueJSONObject, issueKey);

		jsonObject.put(
			"confirmedIssueKey", issueKey
		).put(
			"description",
			_getDescription(
				description, fixStatusJSONObject, issueJSONObject, issueKey,
				title)
		).put(
			"summary", _getSummary(issueKey, title)
		);

		jsonObject.remove("answerRejected");
		jsonObject.remove("dismissedIssueKey");

		if (_isMissing(jsonObject.opt("systemStatusKey")) &&
			!_fixSystemStatusKey.isBlank()) {

			jsonObject.put("systemStatusKey", _fixSystemStatusKey.trim());
		}

		TicketCreated ticketCreated = _ticketWizardService.createTicket(
			jsonObject.toString(), jwt, projectExternalReferenceCode);

		return new FixRequestCreated(
			issueKey, ticketCreated.getSummary(), ticketCreated.getTicketId(),
			ticketCreated.getWarnings());
	}

	private ResponseStatusException _createBadRequestException(
		String reason, String... fields) {

		ResponseStatusException responseStatusException =
			new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);

		if (fields.length > 0) {
			ProblemDetail problemDetail = responseStatusException.getBody();

			problemDetail.setProperty("fields", List.of(fields));
		}

		return responseStatusException;
	}

	private String _getDescription(
		String description, JSONObject fixStatusJSONObject,
		JSONObject issueJSONObject, String issueKey, String title) {

		StringBundler sb = new StringBundler();

		sb.append(
			"Fix request: the customer asked for the fix of a known issue.\n");

		if (!description.isBlank()) {
			sb.append(description.trim());
			sb.append(StringPool.NEW_LINE);
		}

		sb.append("Known issue: ");
		sb.append(issueKey);
		sb.append("\nKnown issue title: ");
		sb.append(title);
		sb.append(StringPool.NEW_LINE);

		String plainSummary = KnownIssueUtil.getPlainSummary(
			issueJSONObject.optString("description"));

		if (!plainSummary.isEmpty()) {
			sb.append("Known issue summary: ");
			sb.append(plainSummary);
			sb.append(StringPool.NEW_LINE);
		}

		sb.append("Fix status: ");
		sb.append(fixStatusJSONObject.optString("fixStatus"));

		String fixVersion = fixStatusJSONObject.optString("fixVersion");

		if (!fixVersion.isEmpty()) {
			sb.append(" (fix version: ");
			sb.append(fixVersion);
			sb.append(StringPool.CLOSE_PARENTHESIS);
		}

		return sb.toString();
	}

	private JSONObject _getIssueJSONObject(String issueKey) {
		List<JSONObject> issueJSONObjects = _knownIssueService.getIssues(
			List.of(issueKey));

		if (issueJSONObjects.isEmpty()) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, "KNOWN_ISSUE_NOT_FOUND");
		}

		return issueJSONObjects.get(0);
	}

	private String _getString(
		Set<String> fields, JSONObject jsonObject, String name) {

		Object value = jsonObject.opt(name);

		if (_isMissing(value)) {
			return "";
		}

		if (value instanceof String) {
			return (String)value;
		}

		fields.add(name);

		return "";
	}

	private String _getSummary(String issueKey, String title) {
		String summary = StringBundler.concat(
			"Fix request: ", issueKey, StringPool.SPACE, title);

		int maxLength = Math.max(255 - _summaryPrefix.length(), 1);

		if (summary.length() > maxLength) {
			summary = summary.substring(0, maxLength);
		}

		return summary.trim();
	}

	private String _getTitle(JSONObject issueJSONObject, String issueKey) {
		String summary = StringUtil.trim(issueJSONObject.optString("summary"));

		if (summary.isEmpty()) {
			return issueKey;
		}

		return summary;
	}

	private boolean _isMissing(Object value) {
		if ((value == null) || JSONObject.NULL.equals(value)) {
			return true;
		}

		if (value instanceof String) {
			String string = (String)value;

			return string.isBlank();
		}

		return false;
	}

	@Value("${liferay.one.ticket.wizard.fix.system.status.key:}")
	private String _fixSystemStatusKey;

	@Autowired
	private KnownIssueService _knownIssueService;

	@Value("${liferay.one.ticket.wizard.ticket.summary.prefix:}")
	private String _summaryPrefix;

	@Autowired
	private TicketWizardService _ticketWizardService;

}