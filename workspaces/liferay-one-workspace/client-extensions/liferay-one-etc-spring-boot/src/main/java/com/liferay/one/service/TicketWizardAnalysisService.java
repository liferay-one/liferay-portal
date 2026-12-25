/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.model.AnalysisRun;
import com.liferay.one.model.AnalysisRunStatus;
import com.liferay.one.model.Environment;
import com.liferay.one.model.TicketAnalysisInput;
import com.liferay.one.model.TicketAnalysisRequest;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOptions;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.time.Duration;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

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
public class TicketWizardAnalysisService {

	public static String getDeployment(String offeringName) {
		if (Validator.isNull(offeringName)) {
			return "unknown";
		}

		String name = StringUtil.toLowerCase(
			StringUtil.trim(offeringName), Locale.ROOT);

		if (name.startsWith(_OFFERING_PREFIX)) {
			name = name.substring(_OFFERING_PREFIX.length());
		}

		Matcher saasMatcher = _saasPattern.matcher(name);

		if (saasMatcher.find()) {
			return "saas";
		}

		Matcher paasMatcher = _paasPattern.matcher(name);

		if (paasMatcher.find()) {
			return "paas";
		}

		if (name.startsWith("self-hosted") || name.startsWith("cloud native")) {
			return "self_hosted";
		}

		return "unknown";
	}

	public static String getEnvironmentName(Environment environment) {
		return _getEnvironmentName(environment.getType());
	}

	public static String getLanguage(String language) {
		if (Validator.isNull(language)) {
			return _DEFAULT_LANGUAGE;
		}

		String languageId = StringUtil.toLowerCase(
			StringUtil.trim(language), Locale.ROOT);

		if (_languages.contains(languageId)) {
			return languageId;
		}

		return _DEFAULT_LANGUAGE;
	}

	public AnalysisRunStatus getStatus(String runId, String userKey) {
		AnalysisRun analysisRun = _ticketAnalysisService.getAnalysisRun(
			runId, userKey);

		if (analysisRun == null) {
			throw _createNotFoundException();
		}

		return AnalysisRunStatus.of(analysisRun);
	}

	public AnalysisRunStatus start(
			String body, Jwt jwt, String projectExternalReferenceCode,
			String userKey)
		throws Exception {

		TicketAnalysisRequest ticketAnalysisRequest = _parse(body);

		_validateFields(ticketAnalysisRequest);

		TicketOfferingOption ticketOfferingOption = _getTicketOfferingOption(
			ticketAnalysisRequest.getOfferingKey(),
			_ticketWizardOptionsService.getTicketOptions());

		if (ticketOfferingOption == null) {
			throw _createBadRequestException("INVALID_OFFERING", "offeringKey");
		}

		String environmentName = _getEnvironmentName(
			projectExternalReferenceCode, ticketAnalysisRequest);

		AtomicInteger atomicInteger = _countStart(userKey);

		try {
			_checkProject(projectExternalReferenceCode);

			TicketAnalysisInput ticketAnalysisInput = new TicketAnalysisInput(
				getDeployment(ticketOfferingOption.getName()),
				ticketAnalysisRequest.getDescription(), environmentName,
				getLanguage(ticketAnalysisRequest.getLanguage()),
				ticketAnalysisRequest.getOfferingKey(),
				ticketAnalysisRequest.getVersion());

			return AnalysisRunStatus.of(
				_ticketAnalysisService.start(
					jwt, ticketAnalysisInput, userKey));
		}
		catch (RuntimeException runtimeException) {
			atomicInteger.decrementAndGet();

			throw runtimeException;
		}
	}

	public void stop(String runId, String userKey) {
		if (!_ticketAnalysisService.stop(runId, userKey)) {
			throw _createNotFoundException();
		}
	}

	private static String _getEnvironmentName(String environmentType) {
		if (StringUtil.equalsIgnoreCase(
				StringUtil.trim(environmentType), "production")) {

			return "Production";
		}

		return "Non-Production";
	}

	private void _checkProject(String projectExternalReferenceCode) {
		String projectRefusalCode = null;

		try {
			projectRefusalCode = _ticketCreator.fetchProjectRefusalCode(
				projectExternalReferenceCode);
		}
		catch (RuntimeException runtimeException) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to check project " + projectExternalReferenceCode +
						" before an analysis",
					runtimeException);
			}
		}

		if (projectRefusalCode != null) {
			throw new ResponseStatusException(
				HttpStatus.CONFLICT, projectRefusalCode);
		}
	}

	private AtomicInteger _countStart(String userKey) {
		AtomicInteger atomicInteger = _startCounts.get(
			StringUtil.toLowerCase(StringUtil.trim(userKey), Locale.ROOT),
			key -> new AtomicInteger());

		if (atomicInteger.incrementAndGet() > _rateLimitPerHour) {
			atomicInteger.decrementAndGet();

			throw new ResponseStatusException(
				HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS");
		}

		return atomicInteger;
	}

	private ResponseStatusException _createBadRequestException(
		String code, String... fields) {

		ResponseStatusException responseStatusException =
			new ResponseStatusException(HttpStatus.BAD_REQUEST, code);

		if (fields.length > 0) {
			ProblemDetail problemDetail = responseStatusException.getBody();

			problemDetail.setProperty("fields", List.of(fields));
		}

		return responseStatusException;
	}

	private ResponseStatusException _createNotFoundException() {
		return new ResponseStatusException(
			HttpStatus.NOT_FOUND, "ANALYSIS_NOT_FOUND");
	}

	private String _getEnvironmentName(
			String projectExternalReferenceCode,
			TicketAnalysisRequest ticketAnalysisRequest)
		throws Exception {

		String environmentExternalReferenceCode =
			ticketAnalysisRequest.getEnvironmentExternalReferenceCode();

		if (environmentExternalReferenceCode.isEmpty()) {
			List<Environment> environments =
				_environmentService.getProjectEnvironments(
					projectExternalReferenceCode);

			if (!environments.isEmpty()) {
				throw _createBadRequestException(
					"INVALID_ENVIRONMENT", "environmentType");
			}

			return _getEnvironmentName(
				ticketAnalysisRequest.getEnvironmentType());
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

		return getEnvironmentName(environment);
	}

	private TicketOfferingOption _getTicketOfferingOption(
		String offeringKey, TicketOptions ticketOptions) {

		for (TicketOfferingOption ticketOfferingOption :
				ticketOptions.getOfferings()) {

			if (Objects.equals(offeringKey, ticketOfferingOption.getKey())) {
				return ticketOfferingOption;
			}
		}

		return null;
	}

	private TicketAnalysisRequest _parse(String body) {
		try {
			return new TicketAnalysisRequest(new JSONObject(body));
		}
		catch (JSONException jsonException) {
			ResponseStatusException responseStatusException =
				new ResponseStatusException(
					HttpStatus.BAD_REQUEST, "INVALID_REQUEST", jsonException);

			ProblemDetail problemDetail = responseStatusException.getBody();

			problemDetail.setProperty("fields", List.of("body"));

			throw responseStatusException;
		}
	}

	private void _validateFields(TicketAnalysisRequest ticketAnalysisRequest) {
		Set<String> fields = new LinkedHashSet<>(
			ticketAnalysisRequest.getMalformedFields());

		String description = ticketAnalysisRequest.getDescription();

		if (description.isBlank() ||
			(description.length() > _descriptionMaxLength)) {

			fields.add("description");
		}

		String environmentExternalReferenceCode =
			ticketAnalysisRequest.getEnvironmentExternalReferenceCode();

		if (environmentExternalReferenceCode.isEmpty()) {
			String environmentType = ticketAnalysisRequest.getEnvironmentType();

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

		String offeringKey = ticketAnalysisRequest.getOfferingKey();

		if (offeringKey.isEmpty()) {
			fields.add("offeringKey");
		}

		String version = ticketAnalysisRequest.getVersion();

		Matcher matcher = _versionPattern.matcher(version);

		if (!version.isEmpty() && !matcher.matches()) {
			fields.add("version");
		}

		if (!fields.isEmpty()) {
			throw _createBadRequestException(
				"INVALID_REQUEST", fields.toArray(new String[0]));
		}
	}

	private static final String _DEFAULT_LANGUAGE = "en";

	private static final String _OFFERING_PREFIX = "liferay ";

	private static final Log _log = LogFactory.getLog(
		TicketWizardAnalysisService.class);

	private static final Set<String> _languages = Set.of(
		"en", "es", "ja", "pt");
	private static final Pattern _paasPattern = Pattern.compile("^paas\\b");
	private static final Pattern _saasPattern = Pattern.compile("^saas\\b");

	@Value("${liferay.one.ticket.wizard.ticket.description.max.length:20000}")
	private int _descriptionMaxLength;

	@Autowired
	private EnvironmentService _environmentService;

	@Value("${liferay.one.ticket.wizard.analysis.rate.limit.per.hour:20}")
	private int _rateLimitPerHour;

	private final Cache<String, AtomicInteger> _startCounts =
		Caffeine.newBuilder(
		).expireAfterWrite(
			Duration.ofHours(1)
		).maximumSize(
			100000
		).build();

	@Autowired
	private TicketAnalysisService _ticketAnalysisService;

	@Autowired
	private TicketCreator _ticketCreator;

	@Autowired
	private TicketWizardOptionsService _ticketWizardOptionsService;

	private final Pattern _versionPattern = Pattern.compile(
		"[0-9][0-9A-Za-z .-]{0,49}");

}