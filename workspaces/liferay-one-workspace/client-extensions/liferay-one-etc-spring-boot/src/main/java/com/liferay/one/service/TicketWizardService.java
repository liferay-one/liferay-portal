/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.jira.util.JiraDocumentUtil;
import com.liferay.one.model.Environment;
import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.model.TicketProjectEligibility;
import com.liferay.one.model.TicketRequest;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.time.Duration;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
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
public class TicketWizardService {

	public TicketCreated createEngineerRequest(
			String body, Jwt jwt, String projectExternalReferenceCode)
		throws Exception {

		JSONObject jsonObject = null;

		try {
			jsonObject = new JSONObject(body);
		}
		catch (JSONException jsonException) {
			throw _createBadRequestException(
				"INVALID_REQUEST", jsonException, "body");
		}

		Set<String> fields = new LinkedHashSet<>();

		String description = _getString(fields, jsonObject, "description");

		String note = _getString(fields, jsonObject, "note");

		note = note.trim();

		if (note.length() > _descriptionMaxLength) {
			fields.add("note");
		}

		if (!fields.isEmpty()) {
			throw _createBadRequestException(
				"INVALID_REQUEST", fields.toArray(new String[0]));
		}

		String text = description;

		if (text.isBlank()) {
			text = note;
		}

		if (text.isBlank()) {
			throw _createBadRequestException("INVALID_REQUEST", "description");
		}

		if (_isMissing(jsonObject.opt("summary"))) {
			jsonObject.put("summary", _getSummary(text));
		}

		if (_isMissing(jsonObject.opt("systemStatusKey")) &&
			!_engineerSystemStatusKey.isBlank()) {

			jsonObject.put("systemStatusKey", _engineerSystemStatusKey.trim());
		}

		StringBundler sb = new StringBundler(
			"Support engineer request: the customer asked for a person to " +
				"read this ticket.");

		sb.append(StringPool.NEW_LINE);

		if (!note.isEmpty() && !description.isBlank()) {
			sb.append("Note from the customer: ");
			sb.append(note);
			sb.append(StringPool.NEW_LINE);
		}

		sb.append(text);

		jsonObject.put("description", sb.toString());

		return createTicket(
			jsonObject.toString(), jwt, projectExternalReferenceCode);
	}

	public TicketCreated createTicket(
			String body, Jwt jwt, String projectExternalReferenceCode)
		throws Exception {

		TicketRequest ticketRequest;

		try {
			ticketRequest = new TicketRequest(new JSONObject(body));
		}
		catch (JSONException jsonException) {
			throw _createBadRequestException(
				"INVALID_REQUEST", jsonException, "body");
		}

		_validateFields(ticketRequest);

		TicketOptions ticketOptions =
			_ticketWizardOptionsService.getTicketOptions();

		TicketOfferingOption ticketOfferingOption = _validateOptions(
			ticketOptions, ticketRequest);

		String environmentType = _getEnvironmentType(
			projectExternalReferenceCode, ticketRequest);

		String summary = _summaryPrefix + ticketRequest.getSummary();

		JSONObject descriptionJSONObject = _createDescriptionJSONObject(
			environmentType, ticketOfferingOption, ticketOptions,
			ticketRequest);

		String userKey = _getUserKey(jwt);

		String requestId = ticketRequest.getRequestId();

		if (requestId.isEmpty()) {
			return _createTicket(
				descriptionJSONObject, jwt, projectExternalReferenceCode,
				summary, ticketRequest, userKey);
		}

		return _createdTickets.get(
			userKey + StringPool.COLON + requestId,
			key -> _createTicket(
				descriptionJSONObject, jwt, projectExternalReferenceCode,
				summary, ticketRequest, userKey));
	}

	public TicketProjectEligibility getProjectEligibility(
		String projectExternalReferenceCode) {

		return new TicketProjectEligibility(
			_ticketCreator.fetchProjectRefusalCode(
				projectExternalReferenceCode));
	}

	private void _checkProject(String projectExternalReferenceCode) {
		String refusalCode = _ticketCreator.fetchProjectRefusalCode(
			projectExternalReferenceCode);

		if (refusalCode != null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, refusalCode);
		}
	}

	private ResponseStatusException _createBadRequestException(
		String code, String... fields) {

		return _createBadRequestException(code, (Throwable)null, fields);
	}

	private ResponseStatusException _createBadRequestException(
		String code, Throwable throwable, String... fields) {

		ResponseStatusException responseStatusException =
			new ResponseStatusException(
				HttpStatus.BAD_REQUEST, code, throwable);

		if (fields.length > 0) {
			ProblemDetail problemDetail = responseStatusException.getBody();

			problemDetail.setProperty("fields", List.of(fields));
		}

		return responseStatusException;
	}

	private JSONObject _createDescriptionJSONObject(
		String environmentType, TicketOfferingOption ticketOfferingOption,
		TicketOptions ticketOptions, TicketRequest ticketRequest) {

		JSONArray jsonArray = new JSONArray();

		String description = ticketRequest.getDescription();

		for (String line : description.split("\\R")) {
			if (line.isBlank()) {
				continue;
			}

			jsonArray.put(JiraDocumentUtil.createParagraph(line, false));
		}

		jsonArray.put(
			JiraDocumentUtil.createParagraph(
				"Offering: " + ticketOfferingOption.getName(), false));

		String version = ticketRequest.getVersion();

		if (!version.isEmpty()) {
			jsonArray.put(
				JiraDocumentUtil.createParagraph("Version: " + version, false));
		}

		jsonArray.put(
			JiraDocumentUtil.createParagraph(
				"Environment type: " + environmentType, false));

		String componentKey = ticketRequest.getComponentKey();

		if (!componentKey.isEmpty()) {
			TicketOption componentTicketOption = _getTicketOption(
				componentKey, ticketOfferingOption.getComponents());

			jsonArray.put(
				JiraDocumentUtil.createParagraph(
					"Component: " + componentTicketOption.getName(), false));
		}

		TicketOption systemStatusTicketOption = _getTicketOption(
			ticketRequest.getSystemStatusKey(),
			ticketOptions.getSystemStatuses());

		jsonArray.put(
			JiraDocumentUtil.createParagraph(
				"System status: " + systemStatusTicketOption.getName(), false));

		return new JSONObject(
		).put(
			"content", jsonArray
		).put(
			"type", "doc"
		).put(
			"version", 1
		);
	}

	private TicketCreated _createTicket(
		JSONObject descriptionJSONObject, Jwt jwt,
		String projectExternalReferenceCode, String summary,
		TicketRequest ticketRequest, String userKey) {

		AtomicInteger atomicInteger = _ticketCounts.get(
			userKey, key -> new AtomicInteger());

		if (atomicInteger.incrementAndGet() > _rateLimitPerHour) {
			atomicInteger.decrementAndGet();

			throw new ResponseStatusException(
				HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS");
		}

		try {
			_checkProject(projectExternalReferenceCode);

			return _ticketCreator.createTicket(
				descriptionJSONObject, jwt, projectExternalReferenceCode,
				summary, ticketRequest);
		}
		catch (RuntimeException runtimeException) {
			atomicInteger.decrementAndGet();

			throw runtimeException;
		}
	}

	private String _getEnvironmentType(
			String projectExternalReferenceCode, TicketRequest ticketRequest)
		throws Exception {

		String environmentExternalReferenceCode =
			ticketRequest.getEnvironmentExternalReferenceCode();

		if (environmentExternalReferenceCode.isEmpty()) {
			List<Environment> environments =
				_environmentService.getProjectEnvironments(
					projectExternalReferenceCode);

			if (!environments.isEmpty()) {
				throw _createBadRequestException(
					"INVALID_ENVIRONMENT", "environmentType");
			}

			return ticketRequest.getEnvironmentType();
		}

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				environmentExternalReferenceCode);

		if ((environment == null) ||
			!projectExternalReferenceCode.equals(
				environment.getProjectExternalReferenceCode())) {

			throw _createBadRequestException(
				"INVALID_ENVIRONMENT", "environmentExternalReferenceCode");
		}

		return environment.getType();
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

	private String _getSummary(String text) {
		for (String line : text.split("\\R")) {
			if (line.isBlank()) {
				continue;
			}

			String summary = line.trim();

			if (summary.length() > _ENGINEER_SUMMARY_MAX_LENGTH) {
				summary = summary.substring(0, _ENGINEER_SUMMARY_MAX_LENGTH);
			}

			return summary.trim();
		}

		return "";
	}

	private TicketOption _getTicketOption(
		String key, List<? extends TicketOption> ticketOptions) {

		for (TicketOption ticketOption : ticketOptions) {
			if (key.equals(ticketOption.getKey())) {
				return ticketOption;
			}
		}

		return null;
	}

	private String _getUserKey(Jwt jwt) throws Exception {
		String subject = jwt.getSubject();

		if ((subject == null) || subject.isBlank()) {
			throw new PrincipalException();
		}

		return subject;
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

	private void _validateFields(TicketRequest ticketRequest) {
		Set<String> fields = new LinkedHashSet<>(
			ticketRequest.getMalformedFields());

		String description = ticketRequest.getDescription();

		if (description.isBlank() ||
			(description.length() > _descriptionMaxLength)) {

			fields.add("description");
		}

		String summary = ticketRequest.getSummary();

		if (summary.isEmpty() ||
			((_summaryPrefix.length() + summary.length()) > 255)) {

			fields.add("summary");
		}

		String environmentExternalReferenceCode =
			ticketRequest.getEnvironmentExternalReferenceCode();

		if (environmentExternalReferenceCode.isEmpty()) {
			String environmentType = ticketRequest.getEnvironmentType();

			if (environmentType.isEmpty()) {
				fields.add("environmentExternalReferenceCode");
			}
			else if (!environmentType.equals(
						EnvironmentConstants.TYPE_NONPRODUCTION) &&
					 !environmentType.equals(
						 EnvironmentConstants.TYPE_PRODUCTION)) {

				fields.add("environmentType");
			}
		}

		String offeringKey = ticketRequest.getOfferingKey();

		if (offeringKey.isEmpty()) {
			fields.add("offeringKey");
		}

		String systemStatusKey = ticketRequest.getSystemStatusKey();

		if (systemStatusKey.isEmpty()) {
			fields.add("systemStatusKey");
		}

		String version = ticketRequest.getVersion();

		Matcher versionMatcher = _versionPattern.matcher(version);

		if (!version.isEmpty() && !versionMatcher.matches()) {
			fields.add("version");
		}

		_validateIssueKey(
			fields, ticketRequest.getConfirmedIssueKey(), "confirmedIssueKey");
		_validateIssueKey(
			fields, ticketRequest.getDismissedIssueKey(), "dismissedIssueKey");

		String requestId = ticketRequest.getRequestId();

		Matcher requestIdMatcher = _requestIdPattern.matcher(requestId);

		if (!requestId.isEmpty() && !requestIdMatcher.matches()) {
			fields.add("requestId");
		}

		if (!fields.isEmpty()) {
			throw _createBadRequestException(
				"INVALID_REQUEST", fields.toArray(new String[0]));
		}
	}

	private void _validateIssueKey(
		Set<String> fields, String issueKey, String name) {

		Matcher matcher = _issueKeyPattern.matcher(issueKey);

		if (!issueKey.isEmpty() && !matcher.matches()) {
			fields.add(name);
		}
	}

	private TicketOfferingOption _validateOptions(
		TicketOptions ticketOptions, TicketRequest ticketRequest) {

		TicketOfferingOption ticketOfferingOption = null;

		String offeringKey = ticketRequest.getOfferingKey();

		for (TicketOfferingOption curTicketOfferingOption :
				ticketOptions.getOfferings()) {

			if (!Objects.equals(
					offeringKey, curTicketOfferingOption.getKey())) {

				continue;
			}

			ticketOfferingOption = curTicketOfferingOption;

			break;
		}

		if (ticketOfferingOption == null) {
			throw _createBadRequestException("INVALID_OFFERING", "offeringKey");
		}

		String componentKey = ticketRequest.getComponentKey();

		List<TicketOption> componentTicketOptions =
			ticketOfferingOption.getComponents();

		TicketOption componentTicketOption = _getTicketOption(
			componentKey, componentTicketOptions);

		if (componentTicketOptions.isEmpty()) {
			if (!componentKey.isEmpty()) {
				throw _createBadRequestException(
					"INVALID_COMPONENT", "componentKey");
			}
		}
		else if (componentTicketOption == null) {
			throw _createBadRequestException(
				"INVALID_COMPONENT", "componentKey");
		}

		TicketOption systemStatusTicketOption = _getTicketOption(
			ticketRequest.getSystemStatusKey(),
			ticketOptions.getSystemStatuses());

		if (systemStatusTicketOption == null) {
			throw _createBadRequestException(
				"INVALID_SYSTEM_STATUS", "systemStatusKey");
		}

		String version = ticketRequest.getVersion();

		boolean versionGiven = !version.isEmpty();

		if (ticketOfferingOption.isVersionRequired() != versionGiven) {
			throw _createBadRequestException("INVALID_REQUEST", "version");
		}

		return ticketOfferingOption;
	}

	private static final int _ENGINEER_SUMMARY_MAX_LENGTH = 120;

	private final Cache<String, TicketCreated> _createdTickets =
		Caffeine.newBuilder(
		).expireAfterWrite(
			Duration.ofMinutes(10)
		).maximumSize(
			10000
		).build();

	@Value("${liferay.one.ticket.wizard.ticket.description.max.length:20000}")
	private int _descriptionMaxLength;

	@Value("${liferay.one.ticket.wizard.engineer.system.status.key:}")
	private String _engineerSystemStatusKey;

	@Autowired
	private EnvironmentService _environmentService;

	private final Pattern _issueKeyPattern = Pattern.compile(
		"[A-Z][A-Z0-9_]*-[0-9]+");

	@Value("${liferay.one.ticket.wizard.ticket.rate.limit.per.hour:10}")
	private int _rateLimitPerHour;

	private final Pattern _requestIdPattern = Pattern.compile(
		"[A-Za-z0-9_-]{1,64}");

	@Value("${liferay.one.ticket.wizard.ticket.summary.prefix:}")
	private String _summaryPrefix;

	private final Cache<String, AtomicInteger> _ticketCounts =
		Caffeine.newBuilder(
		).expireAfterWrite(
			Duration.ofHours(1)
		).maximumSize(
			100000
		).build();

	@Autowired
	private TicketCreator _ticketCreator;

	@Autowired
	private TicketWizardOptionsService _ticketWizardOptionsService;

	private final Pattern _versionPattern = Pattern.compile(
		"[0-9][0-9A-Za-z .-]{0,49}");

}