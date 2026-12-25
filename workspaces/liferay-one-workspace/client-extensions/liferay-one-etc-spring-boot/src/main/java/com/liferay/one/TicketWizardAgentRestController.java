/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.jira.service.KnownIssueService;
import com.liferay.one.service.AgentOrganizationService;
import com.liferay.one.service.TicketAnalysisService;
import com.liferay.one.util.AgentAPIKeyValidator;
import com.liferay.one.util.AgentBodyUtil;
import com.liferay.one.util.ChatUserUtil;
import com.liferay.one.util.PerfectMatchUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.StringUtil;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;

import java.util.List;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@RequestMapping("/agent")
@RestController
public class TicketWizardAgentRestController extends OneBaseRestController {

	@ExceptionHandler(ResponseStatusException.class)
	@Override
	public ResponseEntity<?> handleException(
		ResponseStatusException responseStatusException) {

		return TicketWizardResponseStatusHandler.handle(
			responseStatusException);
	}

	@PostMapping("/lpds/search")
	public ResponseEntity<String> postLPDsSearch(
			HttpServletRequest httpServletRequest)
		throws Exception {

		JSONObject bodyJSONObject = _parse(
			httpServletRequest, List.of("apiKey", "jql", "request", "user"));

		if (!_agentAPIKeyValidator.isValid(bodyJSONObject.opt("apiKey"))) {
			return _toUnauthorizedResponseEntity("/agent/lpds/search");
		}

		String emailAddress = ChatUserUtil.getEmailAddress(
			bodyJSONObject.opt("user"));

		boolean runFound = false;

		if (!emailAddress.isEmpty()) {
			runFound = _ticketAnalysisService.onKnownIssueSearch(emailAddress);
		}

		JSONObject resultJSONObject;

		try {
			resultJSONObject = _knownIssueService.search(
				StringUtil.trim(bodyJSONObject.optString("jql")));
		}
		catch (Exception exception) {
			_logFailure(exception, "/agent/lpds/search");

			resultJSONObject = new JSONObject(
			).put(
				"count", 0
			).put(
				"error", "JIRA_UNAVAILABLE"
			).put(
				"issues", new JSONArray()
			);
		}

		_logCallback("/agent/lpds/search", runFound);

		return _toResponseEntity(resultJSONObject);
	}

	@PostMapping("/matches")
	public ResponseEntity<String> postMatches(
			HttpServletRequest httpServletRequest)
		throws Exception {

		JSONObject bodyJSONObject = _parse(
			httpServletRequest,
			List.of("apiKey", "chatId", "response", "triage", "user"));

		if (!_agentAPIKeyValidator.isValid(bodyJSONObject.opt("apiKey"))) {
			return _toUnauthorizedResponseEntity("/agent/matches");
		}

		String emailAddress = ChatUserUtil.getEmailAddress(
			bodyJSONObject.opt("user"));

		List<String> keys = PerfectMatchUtil.getKeys(
			bodyJSONObject.optString("response"));

		boolean runFound = false;

		if (!emailAddress.isEmpty()) {
			runFound = _ticketAnalysisService.onMatches(keys, emailAddress);
		}

		_logCallback("/agent/matches", runFound);

		JSONObject resultJSONObject = new JSONObject();

		boolean saved = false;

		if (runFound && !keys.isEmpty()) {
			saved = true;
		}

		resultJSONObject.put("saved", saved);

		if (saved) {
			resultJSONObject.put("lpdKeys", StringUtil.merge(keys, ","));
		}

		return _toResponseEntity(resultJSONObject);
	}

	@PostMapping("/organizations")
	public ResponseEntity<String> postOrganizations(
			HttpServletRequest httpServletRequest)
		throws Exception {

		JSONObject bodyJSONObject = _parse(
			httpServletRequest, List.of("apiKey", "chatId", "triage", "user"));

		if (!_agentAPIKeyValidator.isValid(bodyJSONObject.opt("apiKey"))) {
			return _toUnauthorizedResponseEntity("/agent/organizations");
		}

		String emailAddress = ChatUserUtil.getEmailAddress(
			bodyJSONObject.opt("user"));

		if (emailAddress.isEmpty()) {
			return _toResponseEntity(
				new JSONObject(
				).put(
					"error", "USER_REQUIRED"
				).put(
					"items", new JSONArray()
				));
		}

		String triage = bodyJSONObject.optString("triage");

		_logCallback(
			"/agent/organizations",
			!triage.isBlank() &&
			_ticketAnalysisService.onTriage(triage, emailAddress));

		try {
			return _toResponseEntity(
				new JSONObject(
				).put(
					"items",
					new JSONArray(
						_agentOrganizationService.getOrganizations(
							emailAddress))
				));
		}
		catch (Exception exception) {
			_logFailure(exception, "/agent/organizations");

			return _toResponseEntity(
				new JSONObject(
				).put(
					"error", "ORGANIZATIONS_UNAVAILABLE"
				).put(
					"items", new JSONArray()
				));
		}
	}

	private void _logCallback(String route, boolean runFound) {
		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Ticket wizard agent callback ", route, ": ",
					runFound ? "a run was found for the user" :
						"no run was found for the user"));
		}
	}

	private void _logFailure(Exception exception, String route) {
		if (_log.isWarnEnabled()) {
			Class<?> exceptionClass = exception.getClass();

			_log.warn(
				StringBundler.concat(
					"Ticket wizard agent callback ", route, " failed: ",
					exceptionClass.getSimpleName()));
		}
	}

	private JSONObject _parse(
			HttpServletRequest httpServletRequest, List<String> keys)
		throws Exception {

		ServletInputStream servletInputStream =
			httpServletRequest.getInputStream();

		byte[] bytes = servletInputStream.readNBytes(_MAX_BODY_BYTES + 1);

		if (bytes.length > _MAX_BODY_BYTES) {
			throw new ResponseStatusException(
				HttpStatus.PAYLOAD_TOO_LARGE, "BODY_TOO_LARGE");
		}

		return AgentBodyUtil.parse(
			new String(bytes, StandardCharsets.UTF_8), keys);
	}

	private ResponseEntity<String> _toResponseEntity(
		JSONObject resultJSONObject) {

		return ResponseEntity.ok(
		).contentType(
			MediaType.APPLICATION_JSON
		).body(
			resultJSONObject.toString()
		);
	}

	private ResponseEntity<String> _toUnauthorizedResponseEntity(String route) {
		if (_log.isWarnEnabled()) {
			_log.warn(
				StringBundler.concat(
					"Ticket wizard agent callback ", route,
					" refused: the API key is missing or wrong"));
		}

		return ResponseEntity.status(
			HttpStatus.UNAUTHORIZED
		).contentType(
			MediaType.APPLICATION_JSON
		).body(
			new JSONObject(
			).put(
				"error", "INVALID_API_KEY"
			).toString()
		);
	}

	private static final int _MAX_BODY_BYTES = 2 * 1024 * 1024;

	private static final Log _log = LogFactory.getLog(
		TicketWizardAgentRestController.class);

	@Autowired
	private AgentAPIKeyValidator _agentAPIKeyValidator;

	@Autowired
	private AgentOrganizationService _agentOrganizationService;

	@Autowired
	private KnownIssueService _knownIssueService;

	@Autowired
	private TicketAnalysisService _ticketAnalysisService;

}