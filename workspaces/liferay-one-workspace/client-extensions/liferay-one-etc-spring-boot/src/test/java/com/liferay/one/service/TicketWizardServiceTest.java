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
import com.liferay.one.model.TicketProjectEligibility;
import com.liferay.one.model.TicketRequest;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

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
@DisplayName("[SVC-TICKETWIZARDSERVICE] TicketWizardService")
public class TicketWizardServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardService, "_descriptionMaxLength", 20000);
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
						List.of(
							new TicketOption("content", "Content"),
							new TicketOption("login", "Login")),
						"cloud-native", "Cloud Native", true),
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
				invocationOnMock.getArgument(3, String.class),
				"SUP-" + _counter.incrementAndGet(), List.of())
		);
	}

	@Test
	public void testCreateTicketAcceptsAnEnvironmentTypeForAProjectWithoutRecords()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.remove("environmentExternalReferenceCode");
		jsonObject.put("environmentType", "non-production");

		_createTicket(_createJwt("user-1"), jsonObject);

		List<String> texts = _getTexts(_captureDescription());

		Assertions.assertTrue(
			texts.contains("Environment type: non-production"));

		Mockito.verify(
			_environmentService
		).getProjectEnvironments(
			_ERC_PROJECT
		);

		Mockito.verify(
			_environmentService, Mockito.never()
		).fetchEnvironmentByExternalReferenceCode(
			Mockito.anyString()
		);
	}

	@Test
	public void testCreateTicketBuildsTheDescriptionAsPlainParagraphs()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"description", "First line {code}*bold*{code}\n\n  \nSecond line");

		TicketCreated ticketCreated = _createTicket(
			_createJwt("user-1"), jsonObject);

		Assertions.assertEquals("Printer fails", ticketCreated.getSummary());
		Assertions.assertEquals("SUP-1", ticketCreated.getTicketId());

		Assertions.assertEquals(
			List.of(
				"First line {code}*bold*{code}", "Second line",
				"Offering: Cloud Native", "Version: 7.4",
				"Environment type: production", "Component: Content",
				"System status: Unstable"),
			_getTexts(_captureDescription()));
	}

	@Test
	public void testCreateTicketCarriesTheDecisionsOfTheCustomer()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"answerRejected", true
		).put(
			"confirmedIssueKey", "LPD-123"
		).put(
			"dismissedIssueKey", "LPD-456"
		);

		_createTicket(_createJwt("user-1"), jsonObject);

		Assertions.assertEquals(
			List.of(
				"The printer fails.", "Offering: Cloud Native", "Version: 7.4",
				"Environment type: production", "Component: Content",
				"System status: Unstable"),
			_getTexts(_captureDescription()));

		ArgumentCaptor<TicketRequest> ticketRequestArgumentCaptor =
			ArgumentCaptor.forClass(TicketRequest.class);

		Mockito.verify(
			_ticketCreator
		).createTicket(
			Mockito.any(), Mockito.any(), Mockito.anyString(),
			Mockito.anyString(), ticketRequestArgumentCaptor.capture()
		);

		TicketRequest ticketRequest = ticketRequestArgumentCaptor.getValue();

		Assertions.assertTrue(ticketRequest.isAnswerRejected());
		Assertions.assertEquals(
			"LPD-123", ticketRequest.getConfirmedIssueKey());
		Assertions.assertEquals(
			"LPD-456", ticketRequest.getDismissedIssueKey());
	}

	@Test
	public void testCreateTicketCreatesAgainAfterAFailureWithTheSameRequestId()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("requestId", "request-0001");

		Mockito.when(
			_ticketCreator.createTicket(
				Mockito.any(), Mockito.any(), Mockito.anyString(),
				Mockito.anyString(), Mockito.any())
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, String.valueOf(UUID.randomUUID()))
		).thenReturn(
			new TicketCreated(
				String.valueOf(UUID.randomUUID()), "SUP-9", List.of())
		);

		Assertions.assertThrows(
			ResponseStatusException.class,
			() -> _createTicket(_createJwt("user-1"), jsonObject));

		TicketCreated ticketCreated = _createTicket(
			_createJwt("user-1"), jsonObject);

		Assertions.assertEquals("SUP-9", ticketCreated.getTicketId());
	}

	@Test
	public void testCreateTicketCreatesOnceForConcurrentCallsWithOneRequestId()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("requestId", "request-0001");

		AtomicInteger atomicInteger = new AtomicInteger();

		Mockito.when(
			_ticketCreator.createTicket(
				Mockito.any(), Mockito.any(), Mockito.anyString(),
				Mockito.anyString(), Mockito.any())
		).thenAnswer(
			invocationOnMock -> {
				Thread.sleep(100);

				return new TicketCreated(
					String.valueOf(UUID.randomUUID()),
					"SUP-" + atomicInteger.incrementAndGet(), List.of());
			}
		);

		CountDownLatch countDownLatch = new CountDownLatch(1);
		ExecutorService executorService = Executors.newFixedThreadPool(6);

		try {
			List<Future<TicketCreated>> futures = new ArrayList<>();

			for (int i = 0; i < 6; i++) {
				futures.add(
					executorService.submit(
						() -> {
							countDownLatch.await();

							return _createTicket(
								_createJwt("user-1"), jsonObject);
						}));
			}

			countDownLatch.countDown();

			for (Future<TicketCreated> future : futures) {
				TicketCreated ticketCreated = future.get();

				Assertions.assertEquals("SUP-1", ticketCreated.getTicketId());
			}
		}
		finally {
			executorService.shutdown();
		}

		Assertions.assertEquals(1, atomicInteger.get());
	}

	@Test
	public void testCreateTicketDoesNotCountARepeatedRequestInTheLimit()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardService, "_rateLimitPerHour", 1);

		JSONObject jsonObject = _createBody();

		jsonObject.put("requestId", "request-0001");

		_createTicket(_createJwt("user-1"), jsonObject);
		_createTicket(_createJwt("user-1"), jsonObject);
	}

	@Test
	public void testCreateTicketDoesNotNameAVersionForAnOfferingWithoutOne()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"componentKey", ""
		).put(
			"offeringKey", "analytics"
		).put(
			"version", ""
		);

		_createTicket(_createJwt("user-1"), jsonObject);

		List<String> texts = _getTexts(_captureDescription());

		Assertions.assertTrue(texts.contains("Offering: Analytics"));
		Assertions.assertFalse(
			texts.stream(
			).anyMatch(
				text ->
					text.startsWith("Version:") || text.startsWith("Component:")
			));
	}

	@Test
	public void testCreateTicketDoesNotReadTheOptionsOrTheEnvironmentForABadBody()
		throws Exception {

		_assertBadRequest(
			"INVALID_REQUEST", List.of("body"),
			() -> _ticketWizardService.createTicket(
				"not json", _createJwt("user-1"), _ERC_PROJECT));

		Mockito.verifyNoInteractions(
			_environmentService, _ticketCreator, _ticketWizardOptionsService);
	}

	@Test
	public void testCreateTicketKeepsTheRequestIdOfEachUserApart()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("requestId", "request-0001");

		TicketCreated firstTicketCreated = _createTicket(
			_createJwt("user-1"), jsonObject);
		TicketCreated secondTicketCreated = _createTicket(
			_createJwt("user-2"), jsonObject);

		Assertions.assertNotSame(firstTicketCreated, secondTicketCreated);
		Assertions.assertNotEquals(
			firstTicketCreated.getTicketId(),
			secondTicketCreated.getTicketId());
	}

	@Test
	public void testCreateTicketLimitsOnlyTheTicketsThatItCreated()
		throws Exception {

		Mockito.when(
			_ticketCreator.fetchProjectRefusalCode(_ERC_PROJECT)
		).thenReturn(
			"FIRST_LINE_SUPPORT"
		);

		_assertCreateTicketFails(HttpStatus.CONFLICT, "FIRST_LINE_SUPPORT");
		_assertCreateTicketFails(HttpStatus.CONFLICT, "FIRST_LINE_SUPPORT");
		_assertCreateTicketFails(HttpStatus.CONFLICT, "FIRST_LINE_SUPPORT");
		_assertCreateTicketFails(HttpStatus.CONFLICT, "FIRST_LINE_SUPPORT");
		_assertCreateTicketFails(HttpStatus.CONFLICT, "FIRST_LINE_SUPPORT");

		Mockito.verify(
			_ticketCreator, Mockito.never()
		).createTicket(
			Mockito.any(), Mockito.any(), Mockito.anyString(),
			Mockito.anyString(), Mockito.any()
		);

		Mockito.when(
			_ticketCreator.fetchProjectRefusalCode(_ERC_PROJECT)
		).thenReturn(
			null
		);

		Mockito.when(
			_ticketCreator.createTicket(
				Mockito.any(), Mockito.any(), Mockito.anyString(),
				Mockito.anyString(), Mockito.any())
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE")
		);

		_assertCreateTicketFails(HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		_assertCreateTicketFails(HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		_assertCreateTicketFails(HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		_assertCreateTicketFails(HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		_assertCreateTicketFails(HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
	}

	@Test
	public void testCreateTicketLimitsTheTicketsOfAUserForEachHour()
		throws Exception {

		_createTicket(_createJwt("user-1"), _createBody());
		_createTicket(_createJwt("user-1"), _createBody());
		_createTicket(_createJwt("user-1"), _createBody());

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _createTicket(_createJwt("user-1"), _createBody()));

		Assertions.assertEquals(
			"TOO_MANY_REQUESTS", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.TOO_MANY_REQUESTS,
			responseStatusException.getStatusCode());

		_createTicket(_createJwt("user-2"), _createBody());

		Mockito.verify(
			_ticketCreator, Mockito.times(4)
		).createTicket(
			Mockito.any(), Mockito.any(), Mockito.anyString(),
			Mockito.anyString(), Mockito.any()
		);
	}

	@Test
	public void testCreateTicketPassesTheRequestToTheTicketCreator()
		throws Exception {

		Jwt jwt = _createJwt("user-1");

		_createTicket(jwt, _createBody());

		ArgumentCaptor<TicketRequest> ticketRequestArgumentCaptor =
			ArgumentCaptor.forClass(TicketRequest.class);

		Mockito.verify(
			_ticketCreator
		).createTicket(
			Mockito.any(), Mockito.eq(jwt), Mockito.eq(_ERC_PROJECT),
			Mockito.eq("Printer fails"), ticketRequestArgumentCaptor.capture()
		);

		TicketRequest ticketRequest = ticketRequestArgumentCaptor.getValue();

		Assertions.assertEquals("content", ticketRequest.getComponentKey());
		Assertions.assertEquals("cloud-native", ticketRequest.getOfferingKey());
		Assertions.assertEquals("unstable", ticketRequest.getSystemStatusKey());
	}

	@Test
	public void testCreateTicketPutsThePrefixBeforeTheSummary()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardService, "_summaryPrefix", "[TEST] ");

		TicketCreated ticketCreated = _createTicket(
			_createJwt("user-1"), _createBody());

		Assertions.assertEquals(
			"[TEST] Printer fails", ticketCreated.getSummary());
	}

	@Test
	public void testCreateTicketReadsTheEnvironmentOnce() throws Exception {
		_createTicket(_createJwt("user-1"), _createBody());

		Mockito.verify(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			_ERC_ENVIRONMENT
		);
	}

	@Test
	public void testCreateTicketReadsTheTypeOfTheRecordWhenBothAreSent()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("environmentType", "non-production");

		_createTicket(_createJwt("user-1"), jsonObject);

		List<String> texts = _getTexts(_captureDescription());

		Assertions.assertTrue(texts.contains("Environment type: production"));

		Mockito.verify(
			_environmentService, Mockito.never()
		).getProjectEnvironments(
			Mockito.anyString()
		);
	}

	@Test
	public void testCreateTicketRejectsABlankDescription() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put("description", " \n ");

		_assertBadRequest(
			"INVALID_REQUEST", List.of("description"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAComponentForAnOfferingWithoutComponents()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"componentKey", "content"
		).put(
			"offeringKey", "analytics"
		).put(
			"version", ""
		);

		_assertBadRequest(
			"INVALID_COMPONENT", List.of("componentKey"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAComponentOfAnotherOffering()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("componentKey", "backups");

		_assertBadRequest(
			"INVALID_COMPONENT", List.of("componentKey"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAFieldOfTheWrongType() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"description", 42
		).put(
			"summary", new JSONArray()
		);

		_assertBadRequest(
			"INVALID_REQUEST", List.of("description", "summary"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAMissingComponent() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.remove("componentKey");

		_assertBadRequest(
			"INVALID_COMPONENT", List.of("componentKey"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAMissingVersionForAnOfferingWithVersions()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("version", "");

		_assertBadRequest(
			"INVALID_REQUEST", List.of("version"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsARequestWithoutAnEnvironment()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.remove("environmentExternalReferenceCode");

		_assertBadRequest(
			"INVALID_REQUEST", List.of("environmentExternalReferenceCode"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsASummaryThatTheSummaryPrefixMakesTooLong()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardService, "_summaryPrefix", "[TEST] ");

		JSONObject jsonObject = _createBody();

		jsonObject.put("summary", "x".repeat(250));

		_assertBadRequest(
			"INVALID_REQUEST", List.of("summary"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));

		jsonObject.put("summary", "x".repeat(248));

		_createTicket(_createJwt("user-1"), jsonObject);
	}

	@Test
	public void testCreateTicketRejectsAUserWithoutASubject() throws Exception {
		Jwt jwt = Jwt.withTokenValue(
			"token"
		).claim(
			"scope", "test"
		).header(
			"alg", "none"
		).build();

		Assertions.assertThrows(
			PrincipalException.class, () -> _createTicket(jwt, _createBody()));

		Mockito.verifyNoInteractions(_ticketCreator);
	}

	@Test
	public void testCreateTicketRejectsAVersionForAnOfferingWithoutVersions()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"componentKey", "backups"
		).put(
			"offeringKey", "saas"
		);

		_assertBadRequest(
			"INVALID_REQUEST", List.of("version"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAnEnvironmentOfAnotherProject()
		throws Exception {

		_assertBadRequest(
			"INVALID_ENVIRONMENT", List.of("environmentExternalReferenceCode"),
			() -> _ticketWizardService.createTicket(
				_createBody().toString(), _createJwt("user-1"), "PRJCT-2"));

		Mockito.verifyNoInteractions(_ticketCreator);
	}

	@Test
	public void testCreateTicketRejectsAnEnvironmentTypeForAProjectWithRecords()
		throws Exception {

		List<Environment> environments = List.of(
			Mockito.mock(Environment.class));

		Mockito.when(
			_environmentService.getProjectEnvironments(_ERC_PROJECT)
		).thenReturn(
			environments
		);

		JSONObject jsonObject = _createBody();

		jsonObject.remove("environmentExternalReferenceCode");
		jsonObject.put("environmentType", "production");

		_assertBadRequest(
			"INVALID_ENVIRONMENT", List.of("environmentType"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));

		Mockito.verifyNoInteractions(_ticketCreator);
	}

	@Test
	public void testCreateTicketRejectsAnUnknownEnvironment() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put("environmentExternalReferenceCode", "ENV-404");

		_assertBadRequest(
			"INVALID_ENVIRONMENT", List.of("environmentExternalReferenceCode"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAnUnknownEnvironmentType()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.remove("environmentExternalReferenceCode");
		jsonObject.put("environmentType", "staging");

		_assertBadRequest(
			"INVALID_REQUEST", List.of("environmentType"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAnUnknownOffering() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put("offeringKey", "unknown");

		_assertBadRequest(
			"INVALID_OFFERING", List.of("offeringKey"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsAnUnknownSystemStatus()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("systemStatusKey", "unknown");

		_assertBadRequest(
			"INVALID_SYSTEM_STATUS", List.of("systemStatusKey"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));
	}

	@Test
	public void testCreateTicketRejectsEveryFieldWithTheWrongShape()
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardService, "_descriptionMaxLength", 10);

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"answerRejected", "yes"
		).put(
			"confirmedIssueKey", "lpd-1"
		).put(
			"description", "This text is too long"
		).put(
			"dismissedIssueKey", "LPD-1 and more"
		).put(
			"environmentExternalReferenceCode", " "
		).put(
			"offeringKey", ""
		).put(
			"requestId", "a b"
		).put(
			"summary", "x".repeat(256)
		).put(
			"systemStatusKey", JSONObject.NULL
		).put(
			"version", "seven"
		);

		_assertBadRequest(
			"INVALID_REQUEST",
			List.of(
				"answerRejected", "description", "summary",
				"environmentExternalReferenceCode", "offeringKey",
				"systemStatusKey", "version", "confirmedIssueKey",
				"dismissedIssueKey", "requestId"),
			() -> _createTicket(_createJwt("user-1"), jsonObject));

		Mockito.verifyNoInteractions(_ticketCreator);
	}

	@Test
	public void testCreateTicketRepeatsARequestIdOnlyOnce() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put("requestId", "request-0001");

		TicketCreated ticketCreated = _createTicket(
			_createJwt("user-1"), jsonObject);

		Assertions.assertSame(
			ticketCreated, _createTicket(_createJwt("user-1"), jsonObject));
		Assertions.assertSame(
			ticketCreated, _createTicket(_createJwt("user-1"), jsonObject));
		Assertions.assertSame(
			ticketCreated, _createTicket(_createJwt("user-1"), jsonObject));
		Assertions.assertSame(
			ticketCreated, _createTicket(_createJwt("user-1"), jsonObject));
		Assertions.assertSame(
			ticketCreated, _createTicket(_createJwt("user-1"), jsonObject));

		Mockito.verify(
			_ticketCreator
		).createTicket(
			Mockito.any(), Mockito.any(), Mockito.anyString(),
			Mockito.anyString(), Mockito.any()
		);
	}

	@Test
	public void testGetProjectEligibilityAnswersTheReasonOfTheTicketCreator() {
		TicketProjectEligibility ticketProjectEligibility =
			_ticketWizardService.getProjectEligibility(_ERC_PROJECT);

		Assertions.assertTrue(ticketProjectEligibility.isEligible());
		Assertions.assertNull(ticketProjectEligibility.getReason());

		Mockito.when(
			_ticketCreator.fetchProjectRefusalCode(_ERC_PROJECT)
		).thenReturn(
			"NO_ACTIVE_SUBSCRIPTION"
		);

		ticketProjectEligibility = _ticketWizardService.getProjectEligibility(
			_ERC_PROJECT);

		Assertions.assertFalse(ticketProjectEligibility.isEligible());
		Assertions.assertEquals(
			"NO_ACTIVE_SUBSCRIPTION", ticketProjectEligibility.getReason());
	}

	private void _assertBadRequest(
		String code, List<String> fields, Executable executable) {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(code, responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		ProblemDetail problemDetail = responseStatusException.getBody();

		Map<String, Object> properties = problemDetail.getProperties();

		Assertions.assertEquals(fields, properties.get("fields"));
	}

	private void _assertCreateTicketFails(
		HttpStatus httpStatus, String reason) {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _createTicket(_createJwt("user-1"), _createBody()));

		Assertions.assertEquals(reason, responseStatusException.getReason());
		Assertions.assertEquals(
			httpStatus, responseStatusException.getStatusCode());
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
			"componentKey", "content"
		).put(
			"description", "The printer fails."
		).put(
			"environmentExternalReferenceCode", _ERC_ENVIRONMENT
		).put(
			"offeringKey", "cloud-native"
		).put(
			"summary", "Printer fails"
		).put(
			"systemStatusKey", "unstable"
		).put(
			"version", "7.4"
		);
	}

	private Jwt _createJwt(String subject) {
		return Jwt.withTokenValue(
			"token"
		).header(
			"alg", "none"
		).subject(
			subject
		).build();
	}

	private TicketCreated _createTicket(Jwt jwt, JSONObject jsonObject)
		throws Exception {

		return _ticketWizardService.createTicket(
			jsonObject.toString(), jwt, _ERC_PROJECT);
	}

	private List<String> _getTexts(JSONObject descriptionJSONObject) {
		List<String> texts = new ArrayList<>();

		Assertions.assertEquals("doc", descriptionJSONObject.getString("type"));
		Assertions.assertEquals(1, descriptionJSONObject.getInt("version"));

		JSONArray jsonArray = descriptionJSONObject.getJSONArray("content");

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject jsonObject = jsonArray.getJSONObject(i);

			Assertions.assertEquals("paragraph", jsonObject.getString("type"));

			texts.add(
				jsonObject.getJSONArray(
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

	private final AtomicInteger _counter = new AtomicInteger();
	private final EnvironmentService _environmentService = Mockito.mock(
		EnvironmentService.class);
	private final TicketCreator _ticketCreator = Mockito.mock(
		TicketCreator.class);
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		Mockito.mock(TicketWizardOptionsService.class);
	private final TicketWizardService _ticketWizardService =
		new TicketWizardService();

}