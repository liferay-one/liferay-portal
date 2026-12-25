/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.Environment;
import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
@DisplayName("[SVC-TICKETWIZARDSERVICE] TicketWizardService engineer request")
public class TicketWizardServiceEngineerRequestTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardService, "_descriptionMaxLength", 200);
		ReflectionTestUtils.setField(
			_ticketWizardService, "_engineerSystemStatusKey", "unstable");
		ReflectionTestUtils.setField(
			_ticketWizardService, "_environmentService", _environmentService);
		ReflectionTestUtils.setField(
			_ticketWizardService, "_rateLimitPerHour", 3);
		ReflectionTestUtils.setField(
			_ticketWizardService, "_summaryPrefix", "");
		ReflectionTestUtils.setField(
			_ticketWizardService, "_ticketCreator", _ticketCreator);
		ReflectionTestUtils.setField(
			_ticketWizardService, "_ticketWizardOptionsService",
			_ticketWizardOptionsService);

		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenReturn(
			new TicketOptions(
				List.of(
					new TicketOfferingOption(
						List.of(new TicketOption("backups", "Backups")), "saas",
						"SaaS", false),
					new TicketOfferingOption(
						List.of(), "analytics", "Analytics", false)),
				List.of(
					new TicketOption("unstable", "Unstable"),
					new TicketOption("fully-functional", "Fully functional")))
		);

		Environment environment = Mockito.mock(Environment.class);

		Mockito.when(
			environment.getProjectExternalReferenceCode()
		).thenReturn(
			_ERC_PROJECT
		);

		Mockito.when(
			environment.getType()
		).thenReturn(
			"production"
		);

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ERC_ENVIRONMENT)
		).thenReturn(
			environment
		);

		Mockito.when(
			_ticketCreator.createTicket(
				Mockito.any(), Mockito.any(), Mockito.anyString(),
				Mockito.anyString(), Mockito.any())
		).thenAnswer(
			invocationOnMock -> new TicketCreated(
				invocationOnMock.getArgument(3, String.class), "SUP-1",
				List.of())
		);
	}

	@Test
	public void testCreateEngineerRequestAcceptsAnEnvironmentType()
		throws Exception {

		JSONObject jsonObject = _createBodyWithout(
			"environmentExternalReferenceCode");

		_createEngineerRequest(
			jsonObject.put("environmentType", "non-production"));

		List<String> texts = _getTexts(_captureDescription());

		Assertions.assertTrue(
			texts.contains("Environment type: non-production"));
	}

	@Test
	public void testCreateEngineerRequestAddsTheMarkerAndTheNote()
		throws Exception {

		TicketCreated ticketCreated = _createEngineerRequest(
			_createBody().put("note", "  Please call me.  "));

		Assertions.assertEquals(
			"The printer fails.", ticketCreated.getSummary());
		Assertions.assertEquals("SUP-1", ticketCreated.getTicketId());

		Assertions.assertEquals(
			List.of(
				_MARKER, "Note from the customer: Please call me.",
				"The printer fails.", "Offering: Analytics",
				"Environment type: production", "System status: Unstable"),
			_getTexts(_captureDescription()));
	}

	@Test
	public void testCreateEngineerRequestCutsALongDerivedSummary()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardService, "_descriptionMaxLength", 500);

		TicketCreated ticketCreated = _createEngineerRequest(
			_createBody().put("description", "y".repeat(150)));

		Assertions.assertEquals("y".repeat(120), ticketCreated.getSummary());
	}

	@Test
	public void testCreateEngineerRequestKeepsAGivenSummaryAndSystemStatus()
		throws Exception {

		TicketCreated ticketCreated = _createEngineerRequest(
			_createBody(
			).put(
				"summary", "Printer fails"
			).put(
				"systemStatusKey", "fully-functional"
			));

		Assertions.assertEquals("Printer fails", ticketCreated.getSummary());

		List<String> texts = _getTexts(_captureDescription());

		Assertions.assertEquals(
			"System status: Fully functional", texts.get(4));
	}

	@Test
	public void testCreateEngineerRequestRefusesAMissingSystemStatusWithoutAProperty() {
		ReflectionTestUtils.setField(
			_ticketWizardService, "_engineerSystemStatusKey", "");

		_assertBadRequest(
			List.of("systemStatusKey"),
			() -> _createEngineerRequest(_createBody()));
	}

	@Test
	public void testCreateEngineerRequestRefusesAnEmptyText() {
		_assertBadRequest(
			List.of("description"),
			() -> _createEngineerRequest(
				_createBody(
				).put(
					"description", "  "
				).put(
					"note", " "
				)));
		_assertBadRequest(
			List.of("description"),
			() -> _createEngineerRequest(_createBodyWithout("description")));

		Mockito.verifyNoInteractions(_ticketCreator);
	}

	@Test
	public void testCreateEngineerRequestRefusesAnInvalidBody() {
		_assertBadRequest(
			List.of("body"),
			() -> _ticketWizardService.createEngineerRequest(
				"not json", null, _ERC_PROJECT));
		_assertBadRequest(
			List.of("description"),
			() -> _createEngineerRequest(
				_createBody().put("description", "x".repeat(201))));
		_assertBadRequest(
			List.of("description"),
			() -> _createEngineerRequest(_createBody().put("description", 5)));
		_assertBadRequest(
			List.of("note"),
			() -> _createEngineerRequest(
				_createBody().put("note", "x".repeat(201))));
		_assertBadRequest(
			List.of("note"),
			() -> _createEngineerRequest(_createBody().put("note", 5)));

		Mockito.verifyNoInteractions(_ticketCreator);
	}

	@Test
	public void testCreateEngineerRequestSharesTheRulesOfATicket()
		throws Exception {

		_assertBadRequest(
			List.of("offeringKey"),
			() -> _createEngineerRequest(_createBody().put("offeringKey", "")));

		JSONObject jsonObject = _createBody();

		jsonObject.put("environmentExternalReferenceCode", "ENV-9");

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _createEngineerRequest(jsonObject));

		Assertions.assertEquals(
			"INVALID_ENVIRONMENT", responseStatusException.getReason());

		_createEngineerRequest(_createBody());
		_createEngineerRequest(_createBody());
		_createEngineerRequest(_createBody());

		responseStatusException = Assertions.assertThrows(
			ResponseStatusException.class,
			() -> _createEngineerRequest(_createBody()));

		Assertions.assertEquals(
			HttpStatus.TOO_MANY_REQUESTS,
			responseStatusException.getStatusCode());
	}

	@Test
	public void testCreateEngineerRequestUsesTheNoteWhenThereIsNoDescription()
		throws Exception {

		TicketCreated ticketCreated = _createEngineerRequest(
			_createBodyWithout(
				"description"
			).put(
				"note", "Please help.\nIt is urgent."
			));

		Assertions.assertEquals("Please help.", ticketCreated.getSummary());

		Assertions.assertEquals(
			List.of(
				_MARKER, "Please help.", "It is urgent.", "Offering: Analytics",
				"Environment type: production", "System status: Unstable"),
			_getTexts(_captureDescription()));
	}

	private void _assertBadRequest(List<String> fields, Executable executable) {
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

	private JSONObject _captureDescription() {
		ArgumentCaptor<JSONObject> argumentCaptor = ArgumentCaptor.forClass(
			JSONObject.class);

		Mockito.verify(
			_ticketCreator
		).createTicket(
			argumentCaptor.capture(), Mockito.any(), Mockito.anyString(),
			Mockito.anyString(), Mockito.any()
		);

		return argumentCaptor.getValue();
	}

	private JSONObject _createBody() {
		return new JSONObject(
		).put(
			"description", "The printer fails."
		).put(
			"environmentExternalReferenceCode", _ERC_ENVIRONMENT
		).put(
			"offeringKey", "analytics"
		);
	}

	private JSONObject _createBodyWithout(String name) {
		JSONObject jsonObject = _createBody();

		jsonObject.remove(name);

		return jsonObject;
	}

	private TicketCreated _createEngineerRequest(JSONObject jsonObject)
		throws Exception {

		return _ticketWizardService.createEngineerRequest(
			jsonObject.toString(), _jwt, _ERC_PROJECT);
	}

	private List<String> _getTexts(JSONObject descriptionJSONObject) {
		List<String> texts = new ArrayList<>();

		JSONArray jsonArray = descriptionJSONObject.getJSONArray("content");

		for (int i = 0; i < jsonArray.length(); i++) {
			texts.add(
				jsonArray.getJSONObject(
					i
				).getJSONArray(
					"content"
				).getJSONObject(
					0
				).getString(
					"text"
				));
		}

		return texts;
	}

	private static final String _ERC_ENVIRONMENT = "ENV-1";

	private static final String _ERC_PROJECT = "PRJCT-1";

	private static final String _MARKER =
		"Support engineer request: the customer asked for a person to read " +
			"this ticket.";

	private final EnvironmentService _environmentService = Mockito.mock(
		EnvironmentService.class);
	private final Jwt _jwt = Jwt.withTokenValue(
		"token"
	).header(
		"alg", "none"
	).subject(
		"user-1"
	).build();
	private final TicketCreator _ticketCreator = Mockito.mock(
		TicketCreator.class);
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		Mockito.mock(TicketWizardOptionsService.class);
	private final TicketWizardService _ticketWizardService =
		new TicketWizardService();

}