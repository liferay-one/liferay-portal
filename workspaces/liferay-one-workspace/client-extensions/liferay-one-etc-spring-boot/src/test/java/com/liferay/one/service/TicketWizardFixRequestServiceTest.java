/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.jira.service.KnownIssueService;
import com.liferay.one.model.FixRequestCreated;
import com.liferay.one.model.TicketCreated;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-TICKETWIZARDFIXREQUESTSERVICE] Fix request")
public class TicketWizardFixRequestServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardFixRequestService, "_fixSystemStatusKey",
			String.valueOf(UUID.randomUUID()));
		ReflectionTestUtils.setField(
			_ticketWizardFixRequestService, "_knownIssueService",
			_knownIssueService);
		ReflectionTestUtils.setField(
			_ticketWizardFixRequestService, "_summaryPrefix", "");
		ReflectionTestUtils.setField(
			_ticketWizardFixRequestService, "_ticketWizardService",
			_ticketWizardService);

		Mockito.when(
			_ticketWizardService.createTicket(
				Mockito.anyString(), Mockito.any(), Mockito.anyString())
		).thenAnswer(
			invocationOnMock -> new TicketCreated(
				new JSONObject(
					invocationOnMock.getArgument(0, String.class)
				).getString(
					"summary"
				),
				"SUP-1", List.of("DRY_RUN"))
		);

		_stubIssues(_createIssue());
	}

	@Test
	public void testCreateFixRequestAnswersTheIssueKeyAsTheHotfixKey()
		throws Exception {

		FixRequestCreated fixRequestCreated = _createFixRequest(_createBody());

		Assertions.assertEquals("LPD-1", fixRequestCreated.getHotfixKey());
		Assertions.assertEquals(
			"Fix request: LPD-1 Search fails", fixRequestCreated.getSummary());
		Assertions.assertEquals("SUP-1", fixRequestCreated.getTicketId());
		Assertions.assertEquals(
			List.of("DRY_RUN"), fixRequestCreated.getWarnings());
	}

	@Test
	public void testCreateFixRequestCutsTheSummaryToTheLimit()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardFixRequestService, "_summaryPrefix", "[Wizard] ");

		JSONObject issueJSONObject = _createIssue();

		issueJSONObject.put("summary", "y".repeat(300));

		_stubIssues(issueJSONObject);

		FixRequestCreated fixRequestCreated = _createFixRequest(_createBody());

		String summary = fixRequestCreated.getSummary();

		Assertions.assertEquals(246, summary.length());
		Assertions.assertTrue(summary.startsWith("Fix request: LPD-1 yyy"));
	}

	@Test
	public void testCreateFixRequestForwardsTheFieldsOfTheTicket()
		throws Exception {

		_createFixRequest(
			_createBody(
			).put(
				"componentKey", "search"
			).put(
				"requestId", "request-1"
			).put(
				"systemStatusKey", "fully-functional"
			));

		JSONObject jsonObject = _captureBody();

		Assertions.assertEquals("search", jsonObject.getString("componentKey"));
		Assertions.assertEquals(
			"ENV-1", jsonObject.getString("environmentExternalReferenceCode"));
		Assertions.assertEquals("dxp", jsonObject.getString("offeringKey"));
		Assertions.assertEquals("request-1", jsonObject.getString("requestId"));
		Assertions.assertEquals(
			"fully-functional", jsonObject.getString("systemStatusKey"));
		Assertions.assertEquals("2025.Q1.5", jsonObject.getString("version"));
	}

	@Test
	public void testCreateFixRequestIgnoresTheDecisionOfTheClient()
		throws Exception {

		_createFixRequest(
			_createBody(
			).put(
				"answerRejected", true
			).put(
				"confirmedIssueKey", "LPD-8"
			).put(
				"dismissedIssueKey", "LPD-9"
			).put(
				"summary", String.valueOf(UUID.randomUUID())
			));

		JSONObject jsonObject = _captureBody();

		Assertions.assertFalse(jsonObject.has("answerRejected"));
		Assertions.assertEquals(
			"LPD-1", jsonObject.getString("confirmedIssueKey"));
		Assertions.assertFalse(jsonObject.has("dismissedIssueKey"));
		Assertions.assertEquals(
			"Fix request: LPD-1 Search fails", jsonObject.getString("summary"));
	}

	@Test
	public void testCreateFixRequestKeepsTheTextOfTheCustomerAndTheIssue()
		throws Exception {

		_createFixRequest(_createBody());

		JSONObject jsonObject = _captureBody();

		String description = jsonObject.getString("description");

		Assertions.assertEquals(
			List.of(
				"Fix request: the customer asked for the fix of a known issue.",
				"The search page fails.", "Known issue: LPD-1",
				"Known issue title: Search fails",
				"Known issue summary: Sessions end early.",
				"Fix status: available (fix version: 2025.Q1.7)"),
			List.of(description.split("\n")));
	}

	@Test
	public void testCreateFixRequestLeavesOutTheSystemStatusWithoutAProperty()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardFixRequestService, "_fixSystemStatusKey", "");

		_createFixRequest(_createBody());

		JSONObject jsonObject = _captureBody();

		Assertions.assertFalse(jsonObject.has("systemStatusKey"));
	}

	@Test
	public void testCreateFixRequestRefusesAnInvalidBody() {
		_assertBadRequest(
			() -> _createFixRequest(
				_createBody(
				).put(
					"description", 5
				).put(
					"issueKey", "LPD-x"
				)),
			List.of("description", "issueKey"));
		_assertBadRequest(
			() -> _createFixRequest(_createBody().put("issueKey", "")),
			List.of("issueKey"));
		_assertBadRequest(
			() -> _createFixRequest(
				_createBody().put("issueKey", "LPD-1 OR project = LPS")),
			List.of("issueKey"));
		_assertBadRequest(
			() -> _createFixRequest(_createBody().put("issueKey", "LPE-1")),
			List.of("issueKey"));
		_assertBadRequest(
			() -> _createFixRequest(_createBody().put("issueKey", "lpd-1")),
			List.of("issueKey"));
		_assertBadRequest(
			() -> _createFixRequest(_createBody().put("issueKey", 5)),
			List.of("issueKey"));
		_assertBadRequest(
			() -> _ticketWizardFixRequestService.createFixRequest(
				"not json", _jwt, _PROJECT_ERC),
			List.of("body"));

		Mockito.verifyNoInteractions(_knownIssueService, _ticketWizardService);
	}

	@Test
	public void testCreateFixRequestRefusesAnIssueWithNoFix() {
		JSONObject issueJSONObject = _createIssue();

		issueJSONObject.put("fixVersions", new JSONArray());

		_stubIssues(issueJSONObject);

		_assertStatus(
			() -> _createFixRequest(_createBody()), HttpStatus.CONFLICT,
			"NO_FIX_AVAILABLE");

		Mockito.verifyNoInteractions(_ticketWizardService);
	}

	@Test
	public void testCreateFixRequestRefusesAnUnknownIssue() {
		_stubIssues();

		_assertStatus(
			() -> _createFixRequest(_createBody()), HttpStatus.NOT_FOUND,
			"KNOWN_ISSUE_NOT_FOUND");

		Mockito.verifyNoInteractions(_ticketWizardService);
	}

	@Test
	public void testCreateFixRequestRereadsTheIssueByKey() throws Exception {
		_createFixRequest(_createBody());

		Mockito.verify(
			_knownIssueService
		).getIssues(
			List.of("LPD-1")
		);

		Mockito.verifyNoMoreInteractions(_knownIssueService);
	}

	@Test
	public void testCreateFixRequestSharesTheRulesOfATicket() throws Exception {
		ResponseStatusException responseStatusException =
			new ResponseStatusException(
				HttpStatus.BAD_REQUEST, "INVALID_OFFERING");

		Mockito.doThrow(
			responseStatusException
		).when(
			_ticketWizardService
		).createTicket(
			Mockito.anyString(), Mockito.any(), Mockito.anyString()
		);

		_assertStatus(
			() -> _createFixRequest(_createBody()), HttpStatus.BAD_REQUEST,
			"INVALID_OFFERING");
	}

	@Test
	public void testCreateFixRequestStopsWhenJiraIsUnavailable() {
		Mockito.when(
			_knownIssueService.getIssues(List.of("LPD-1"))
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE")
		);

		_assertStatus(
			() -> _createFixRequest(_createBody()), HttpStatus.BAD_GATEWAY,
			"JIRA_UNAVAILABLE");

		Mockito.verifyNoInteractions(_ticketWizardService);
	}

	@Test
	public void testCreateFixRequestTakesAFixInProgress() throws Exception {
		JSONObject issueJSONObject = _createIssue();

		issueJSONObject.put(
			"fixVersions", new JSONArray()
		).put(
			"status", "In Review"
		);

		_stubIssues(issueJSONObject);

		_createFixRequest(_createBody());

		JSONObject jsonObject = _captureBody();

		String description = jsonObject.getString("description");

		Assertions.assertTrue(description.endsWith("Fix status: in-progress"));
	}

	@Test
	public void testCreateFixRequestTakesNoDescription() throws Exception {
		_createFixRequest(_createBody().put("description", "  "));

		JSONObject jsonObject = _captureBody();

		String description = jsonObject.getString("description");

		Assertions.assertEquals(
			List.of(
				"Fix request: the customer asked for the fix of a known issue.",
				"Known issue: LPD-1", "Known issue title: Search fails",
				"Known issue summary: Sessions end early.",
				"Fix status: available (fix version: 2025.Q1.7)"),
			List.of(description.split("\n")));
	}

	private void _assertBadRequest(Executable executable, List<String> fields) {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(
			"INVALID_REQUEST", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		ProblemDetail problemDetail = responseStatusException.getBody();

		Map<String, Object> properties = problemDetail.getProperties();

		Assertions.assertEquals(fields, properties.get("fields"));
	}

	private void _assertStatus(
		Executable executable, HttpStatus httpStatus, String reason) {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(reason, responseStatusException.getReason());
		Assertions.assertEquals(
			httpStatus, responseStatusException.getStatusCode());
	}

	private JSONObject _captureBody() throws Exception {
		ArgumentCaptor<String> argumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_ticketWizardService
		).createTicket(
			argumentCaptor.capture(), Mockito.any(), Mockito.eq(_PROJECT_ERC)
		);

		return new JSONObject(argumentCaptor.getValue());
	}

	private JSONObject _createBody() {
		return new JSONObject(
		).put(
			"description", "The search page fails."
		).put(
			"environmentExternalReferenceCode", "ENV-1"
		).put(
			"issueKey", "LPD-1"
		).put(
			"offeringKey", "dxp"
		).put(
			"version", "2025.Q1.5"
		);
	}

	private FixRequestCreated _createFixRequest(JSONObject jsonObject)
		throws Exception {

		return _ticketWizardFixRequestService.createFixRequest(
			jsonObject.toString(), _jwt, _PROJECT_ERC);
	}

	private JSONObject _createIssue() {
		return new JSONObject(
		).put(
			"description", "Sessions end early."
		).put(
			"fixVersions",
			new JSONArray(
			).put(
				"2025.Q1.7"
			)
		).put(
			"key", "LPD-1"
		).put(
			"resolution", ""
		).put(
			"status", "Open"
		).put(
			"summary", "Search fails"
		);
	}

	private void _stubIssues(JSONObject... issueJSONObjects) {
		List<JSONObject> issueJSONObjectsList = List.of(issueJSONObjects);

		Mockito.when(
			_knownIssueService.getIssues(List.of("LPD-1"))
		).thenReturn(
			issueJSONObjectsList
		);
	}

	private static final String _PROJECT_ERC = String.valueOf(
		UUID.randomUUID());

	private final Jwt _jwt = Jwt.withTokenValue(
		String.valueOf(UUID.randomUUID())
	).header(
		"alg", "none"
	).subject(
		String.valueOf(UUID.randomUUID())
	).build();
	private final KnownIssueService _knownIssueService = Mockito.mock(
		KnownIssueService.class);
	private final TicketWizardFixRequestService _ticketWizardFixRequestService =
		new TicketWizardFixRequestService();
	private final TicketWizardService _ticketWizardService = Mockito.mock(
		TicketWizardService.class);

}