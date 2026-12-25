/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.AnalysisRun;
import com.liferay.one.model.AnalysisRunStatus;
import com.liferay.one.model.Environment;
import com.liferay.one.model.TicketAnalysisInput;
import com.liferay.one.model.TicketAnalysisResult;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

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
@DisplayName("[SVC-TICKETWIZARDANALYSISSERVICE] TicketWizardAnalysisService")
public class TicketWizardAnalysisServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardAnalysisService, "_descriptionMaxLength", 20000);
		ReflectionTestUtils.setField(
			_ticketWizardAnalysisService, "_environmentService",
			_environmentService);
		ReflectionTestUtils.setField(
			_ticketWizardAnalysisService, "_rateLimitPerHour", 3);
		ReflectionTestUtils.setField(
			_ticketWizardAnalysisService, "_ticketAnalysisService",
			_ticketAnalysisService);
		ReflectionTestUtils.setField(
			_ticketWizardAnalysisService, "_ticketCreator", _ticketCreator);
		ReflectionTestUtils.setField(
			_ticketWizardAnalysisService, "_ticketWizardOptionsService",
			_ticketWizardOptionsService);

		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenReturn(
			new TicketOptions(
				List.of(
					new TicketOfferingOption(
						List.of(new TicketOption("content", "Content")),
						"cloud-native", "Cloud Native", true),
					new TicketOfferingOption(
						List.of(new TicketOption("backups", "Backups")), "saas",
						"SaaS", false)),
				List.of(new TicketOption("unstable", "Unstable")))
		);

		Environment environment = _createEnvironment(
			_PROJECT_ERC, "production");

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_ERC)
		).thenReturn(
			environment
		);

		Mockito.when(
			_ticketAnalysisService.start(
				Mockito.any(), Mockito.any(), Mockito.anyString())
		).thenAnswer(
			invocationOnMock -> new AnalysisRun(
				"run-" + _counter.incrementAndGet(), 0,
				invocationOnMock.getArgument(2, String.class))
		);
	}

	@Test
	public void testGetDeploymentReadsTheKindOfTheOffering() {
		Assertions.assertEquals(
			"unknown", TicketWizardAnalysisService.getDeployment(""));
		Assertions.assertEquals(
			"unknown", TicketWizardAnalysisService.getDeployment("Analytics"));
		Assertions.assertEquals(
			"self_hosted",
			TicketWizardAnalysisService.getDeployment("Cloud Native"));
		Assertions.assertEquals(
			"paas", TicketWizardAnalysisService.getDeployment("Liferay PaaS"));
		Assertions.assertEquals(
			"saas", TicketWizardAnalysisService.getDeployment("Liferay SaaS"));
		Assertions.assertEquals(
			"paas", TicketWizardAnalysisService.getDeployment("PaaS"));
		Assertions.assertEquals(
			"saas", TicketWizardAnalysisService.getDeployment("SaaS"));
		Assertions.assertEquals(
			"unknown", TicketWizardAnalysisService.getDeployment("SaaSify"));
		Assertions.assertEquals(
			"self_hosted",
			TicketWizardAnalysisService.getDeployment("Self-Hosted"));
		Assertions.assertEquals(
			"unknown", TicketWizardAnalysisService.getDeployment(null));
	}

	@Test
	public void testGetEnvironmentNameReadsTheTypeOfTheEnvironment() {
		Assertions.assertEquals(
			"Non-Production",
			TicketWizardAnalysisService.getEnvironmentName(
				_createEnvironment(_PROJECT_ERC, "")));
		Assertions.assertEquals(
			"Production",
			TicketWizardAnalysisService.getEnvironmentName(
				_createEnvironment(_PROJECT_ERC, " Production ")));
		Assertions.assertEquals(
			"Production",
			TicketWizardAnalysisService.getEnvironmentName(
				_createEnvironment(_PROJECT_ERC, "production")));
		Assertions.assertEquals(
			"Non-Production",
			TicketWizardAnalysisService.getEnvironmentName(
				_createEnvironment(_PROJECT_ERC, "uat")));
	}

	@Test
	public void testGetLanguageAcceptsTheFourLanguagesAndFallsBackToEnglish() {
		Assertions.assertEquals(
			"en", TicketWizardAnalysisService.getLanguage(""));
		Assertions.assertEquals(
			"ja", TicketWizardAnalysisService.getLanguage(" JA "));
		Assertions.assertEquals(
			"pt", TicketWizardAnalysisService.getLanguage("Pt"));
		Assertions.assertEquals(
			"en", TicketWizardAnalysisService.getLanguage("en"));
		Assertions.assertEquals(
			"es", TicketWizardAnalysisService.getLanguage("es"));
		Assertions.assertEquals(
			"en", TicketWizardAnalysisService.getLanguage("es-ES"));
		Assertions.assertEquals(
			"en", TicketWizardAnalysisService.getLanguage("zh"));
		Assertions.assertEquals(
			"en", TicketWizardAnalysisService.getLanguage(null));
	}

	@Test
	public void testGetStatusAnswersTheResultOfACompletedRun() {
		AnalysisRun analysisRun = new AnalysisRun(
			"run-9", 0, "user@example.com");

		analysisRun.complete(
			TicketAnalysisResult.needsDetails(
				List.of(String.valueOf(UUID.randomUUID()))));

		Mockito.when(
			_ticketAnalysisService.getAnalysisRun("run-9", "user@example.com")
		).thenReturn(
			analysisRun
		);

		AnalysisRunStatus analysisRunStatus =
			_ticketWizardAnalysisService.getStatus("run-9", "user@example.com");

		Assertions.assertTrue(analysisRunStatus.isDone());

		Map<String, Object> result = analysisRunStatus.getResult();

		Assertions.assertEquals("needs-details", result.get("status"));
	}

	@Test
	public void testGetStatusAnswersTheStageOfARunThatIsStillRunning() {
		AnalysisRun analysisRun = new AnalysisRun(
			"run-9", 0, "user@example.com");

		analysisRun.advanceStage(AnalysisRun.STAGE_LOOKING_FOR_KNOWN_ISSUES);

		Mockito.when(
			_ticketAnalysisService.getAnalysisRun("run-9", "user@example.com")
		).thenReturn(
			analysisRun
		);

		AnalysisRunStatus analysisRunStatus =
			_ticketWizardAnalysisService.getStatus("run-9", "user@example.com");

		Assertions.assertFalse(analysisRunStatus.isDone());
		Assertions.assertEquals(
			AnalysisRun.STAGE_LOOKING_FOR_KNOWN_ISSUES,
			analysisRunStatus.getStage());
	}

	@Test
	public void testGetStatusOfAnUnknownRunIsNotFound() {
		_assertNotFound(
			() -> _ticketWizardAnalysisService.getStatus(
				"run-9", "user@example.com"));
	}

	@Test
	public void testGetStatusWithRunOfAnotherUser() {
		AnalysisRunStore analysisRunStore = new AnalysisRunStore();

		TicketAnalysisService ticketAnalysisService =
			new TicketAnalysisService();

		ReflectionTestUtils.setField(
			ticketAnalysisService, "_analysisRunStore", analysisRunStore);
		ReflectionTestUtils.setField(
			_ticketWizardAnalysisService, "_ticketAnalysisService",
			ticketAnalysisService);

		AnalysisRun analysisRun = analysisRunStore.start("user@example.com");

		String runId = analysisRun.getRunId();

		AnalysisRunStatus analysisRunStatus =
			_ticketWizardAnalysisService.getStatus(runId, "USER@example.com ");

		Assertions.assertEquals(runId, analysisRunStatus.getRunId());

		_assertNotFound(
			() -> _ticketWizardAnalysisService.getStatus(
				runId, "other@example.com"));

		_assertNotFound(
			() -> _ticketWizardAnalysisService.getStatus(
				"run-other", "user@example.com"));
		_assertNotFound(
			() -> _ticketWizardAnalysisService.stop(
				runId, "other@example.com"));

		Assertions.assertFalse(analysisRun.isStopped());

		_ticketWizardAnalysisService.stop(runId, "user@example.com");

		Assertions.assertTrue(analysisRun.isStopped());

		_assertNotFound(
			() -> _ticketWizardAnalysisService.getStatus(
				runId, "user@example.com"));
	}

	@Test
	public void testStartAcceptsAnEnvironmentTypeForAProjectWithoutRecords()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.remove("environmentExternalReferenceCode");
		jsonObject.put("environmentType", "non-production");

		_start(jsonObject, "user@example.com");

		TicketAnalysisInput ticketAnalysisInput = _captureTicketAnalysisInput();

		Assertions.assertEquals(
			"Non-Production", ticketAnalysisInput.getEnvironment());

		Mockito.verify(
			_environmentService
		).getProjectEnvironments(
			_PROJECT_ERC
		);
	}

	@Test
	public void testStartAnswersARunThatIsNotDone() throws Exception {
		Jwt jwt = Mockito.mock(Jwt.class);

		AnalysisRunStatus analysisRunStatus =
			_ticketWizardAnalysisService.start(
				_createBody().toString(), jwt, _PROJECT_ERC,
				"user@example.com");

		Assertions.assertFalse(analysisRunStatus.isDone());
		Assertions.assertEquals("run-1", analysisRunStatus.getRunId());
		Assertions.assertEquals(
			AnalysisRun.STAGE_CHECKING_DOCUMENTATION,
			analysisRunStatus.getStage());

		Mockito.verify(
			_ticketAnalysisService
		).start(
			Mockito.same(jwt), Mockito.any(), Mockito.eq("user@example.com")
		);
	}

	@Test
	public void testStartDoesNotCountARefusedRequest() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put("description", " ");

		_assertBadRequest("INVALID_REQUEST", jsonObject, "description");
		_assertBadRequest("INVALID_REQUEST", jsonObject, "description");
		_assertBadRequest("INVALID_REQUEST", jsonObject, "description");
		_assertBadRequest("INVALID_REQUEST", jsonObject, "description");
		_assertBadRequest("INVALID_REQUEST", jsonObject, "description");

		_start(_createBody(), "user@example.com");
		_start(_createBody(), "user@example.com");
		_start(_createBody(), "user@example.com");

		Mockito.verify(
			_ticketAnalysisService, Mockito.times(3)
		).start(
			Mockito.any(), Mockito.any(), Mockito.anyString()
		);
	}

	@Test
	public void testStartDoesNotRequireTheVersion() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put("version", "");

		_start(jsonObject, "user@example.com");

		TicketAnalysisInput ticketAnalysisInput = _captureTicketAnalysisInput();

		Assertions.assertEquals("", ticketAnalysisInput.getVersion());

		jsonObject.put(
			"offeringKey", "saas"
		).put(
			"version", "7.4"
		);

		_start(jsonObject, "user@example.com");

		ticketAnalysisInput = _captureTicketAnalysisInput();

		Assertions.assertEquals("7.4", ticketAnalysisInput.getVersion());
	}

	@Test
	public void testStartGivesTheCountBackWhenTheRunCannotStart()
		throws Exception {

		Mockito.when(
			_ticketAnalysisService.start(
				Mockito.any(), Mockito.any(), Mockito.anyString())
		).thenThrow(
			new IllegalArgumentException(String.valueOf(UUID.randomUUID())),
			new IllegalArgumentException(String.valueOf(UUID.randomUUID())),
			new IllegalArgumentException(String.valueOf(UUID.randomUUID()))
		).thenAnswer(
			invocationOnMock -> new AnalysisRun(
				"run-1", 0, invocationOnMock.getArgument(2, String.class))
		);

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _start(_createBody(), "user@example.com"));
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _start(_createBody(), "user@example.com"));
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _start(_createBody(), "user@example.com"));

		AnalysisRunStatus analysisRunStatus = _start(
			_createBody(), "user@example.com");

		Assertions.assertEquals("run-1", analysisRunStatus.getRunId());
	}

	@Test
	public void testStartGoesOnWhenTheProjectCannotBeChecked()
		throws Exception {

		Mockito.when(
			_ticketCreator.fetchProjectRefusalCode(_PROJECT_ERC)
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE")
		);

		AnalysisRunStatus analysisRunStatus = _start(
			_createBody(), "user@example.com");

		Assertions.assertEquals("run-1", analysisRunStatus.getRunId());
	}

	@Test
	public void testStartKeepsTheDescriptionAsTheCustomerWroteIt()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put("description", "  {code}*bold*{code}\n\nSecond line ");

		_start(jsonObject, "user@example.com");

		TicketAnalysisInput ticketAnalysisInput = _captureTicketAnalysisInput();

		Assertions.assertEquals(
			"  {code}*bold*{code}\n\nSecond line ",
			ticketAnalysisInput.getDescription());
	}

	@Test
	public void testStartLimitsTheStartsOfAUserEachHour() throws Exception {
		_start(_createBody(), "user@example.com");
		_start(_createBody(), "user@example.com");
		_start(_createBody(), "user@example.com");

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _start(_createBody(), "User@Example.com "));

		Assertions.assertEquals(
			"TOO_MANY_REQUESTS", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.TOO_MANY_REQUESTS,
			responseStatusException.getStatusCode());

		AnalysisRunStatus analysisRunStatus = _start(
			_createBody(), "other@example.com");

		Assertions.assertEquals("run-4", analysisRunStatus.getRunId());

		Mockito.verify(
			_ticketAnalysisService, Mockito.times(4)
		).start(
			Mockito.any(), Mockito.any(), Mockito.anyString()
		);
	}

	@Test
	public void testStartPropagatesAFailureOfTheOptions() throws Exception {
		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _start(_createBody(), "user@example.com"));

		Mockito.verifyNoInteractions(_ticketAnalysisService);
	}

	@Test
	public void testStartRefusesABodyThatIsNotJSON() {
		_assertInvalidBody("");
		_assertInvalidBody("[1]");
		_assertInvalidBody("not json");

		Mockito.verifyNoInteractions(_ticketAnalysisService);
	}

	@Test
	public void testStartRefusesAFieldOfTheWrongType() {
		JSONObject jsonObject = _createBody();

		jsonObject.put("language", 5);

		_assertBadRequest("INVALID_REQUEST", jsonObject, "language");
	}

	@Test
	public void testStartRefusesAProjectThatCannotUseTheWizard()
		throws Exception {

		Mockito.when(
			_ticketCreator.fetchProjectRefusalCode(_PROJECT_ERC)
		).thenReturn(
			"NO_ACTIVE_SUBSCRIPTION"
		);

		_assertNoActiveSubscription();
		_assertNoActiveSubscription();
		_assertNoActiveSubscription();
		_assertNoActiveSubscription();
		_assertNoActiveSubscription();

		Mockito.verifyNoInteractions(_ticketAnalysisService);
	}

	@Test
	public void testStartRefusesARequestWithoutAnEnvironment() {
		JSONObject jsonObject = _createBody();

		jsonObject.remove("environmentExternalReferenceCode");

		_assertBadRequest(
			"INVALID_REQUEST", jsonObject, "environmentExternalReferenceCode");
	}

	@Test
	public void testStartRefusesATooLongDescription() throws Exception {
		JSONObject jsonObject = _createBody();

		jsonObject.put("description", "a".repeat(20001));

		_assertBadRequest("INVALID_REQUEST", jsonObject, "description");

		jsonObject.put("description", "a".repeat(20000));

		_start(jsonObject, "user@example.com");

		Mockito.verify(
			_ticketAnalysisService
		).start(
			Mockito.any(), Mockito.any(), Mockito.anyString()
		);
	}

	@Test
	public void testStartRefusesAnEnvironmentOfAnotherProject()
		throws Exception {

		Environment environment = _createEnvironment(
			String.valueOf(UUID.randomUUID()), "production");

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode("ENV-2")
		).thenReturn(
			environment
		);

		JSONObject jsonObject = _createBody();

		jsonObject.put("environmentExternalReferenceCode", "ENV-2");

		_assertBadRequest(
			"INVALID_ENVIRONMENT", jsonObject,
			"environmentExternalReferenceCode");
	}

	@Test
	public void testStartRefusesAnEnvironmentTypeForAProjectWithRecords()
		throws Exception {

		List<Environment> environments = List.of(
			_createEnvironment(_PROJECT_ERC, "production"));

		Mockito.when(
			_environmentService.getProjectEnvironments(_PROJECT_ERC)
		).thenReturn(
			environments
		);

		JSONObject jsonObject = _createBody();

		jsonObject.remove("environmentExternalReferenceCode");
		jsonObject.put("environmentType", "production");

		_assertBadRequest("INVALID_ENVIRONMENT", jsonObject, "environmentType");
	}

	@Test
	public void testStartRefusesAnUnknownEnvironment() {
		JSONObject jsonObject = _createBody();

		jsonObject.put("environmentExternalReferenceCode", "ENV-9");

		_assertBadRequest(
			"INVALID_ENVIRONMENT", jsonObject,
			"environmentExternalReferenceCode");
	}

	@Test
	public void testStartRefusesAnUnknownOffering() {
		JSONObject jsonObject = _createBody();

		jsonObject.put("offeringKey", "unknown");

		_assertBadRequest("INVALID_OFFERING", jsonObject, "offeringKey");
	}

	@Test
	public void testStartRefusesTheFieldsThatAreMissingOrWrong() {
		JSONObject jsonObject = new JSONObject();

		jsonObject.put("version", "x1");

		_assertBadRequest(
			"INVALID_REQUEST", jsonObject, "description",
			"environmentExternalReferenceCode", "offeringKey", "version");

		Mockito.verifyNoInteractions(_ticketAnalysisService);
	}

	@Test
	public void testStartSendsTheDeploymentTheEnvironmentAndTheLanguage()
		throws Exception {

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"language", "ES"
		).put(
			"offeringKey", "saas"
		);

		_start(jsonObject, "user@example.com");

		TicketAnalysisInput ticketAnalysisInput = _captureTicketAnalysisInput();

		Assertions.assertEquals("saas", ticketAnalysisInput.getDeployment());
		Assertions.assertEquals(
			"Production", ticketAnalysisInput.getEnvironment());
		Assertions.assertEquals("es", ticketAnalysisInput.getLanguage());
		Assertions.assertEquals("saas", ticketAnalysisInput.getOfferingKey());
		Assertions.assertEquals("7.4", ticketAnalysisInput.getVersion());
	}

	@Test
	public void testStartSendsTheOtherNameForAnotherEnvironmentType()
		throws Exception {

		Environment environment = _createEnvironment(_PROJECT_ERC, "uat");

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode("ENV-2")
		).thenReturn(
			environment
		);

		JSONObject jsonObject = _createBody();

		jsonObject.put(
			"environmentExternalReferenceCode", "ENV-2"
		).put(
			"language", "xx"
		);

		_start(jsonObject, "user@example.com");

		TicketAnalysisInput ticketAnalysisInput = _captureTicketAnalysisInput();

		Assertions.assertEquals(
			"self_hosted", ticketAnalysisInput.getDeployment());
		Assertions.assertEquals(
			"Non-Production", ticketAnalysisInput.getEnvironment());
		Assertions.assertEquals("en", ticketAnalysisInput.getLanguage());
	}

	@Test
	public void testStopOfAnUnknownRunIsNotFound() {
		_assertNotFound(
			() -> _ticketWizardAnalysisService.stop(
				"run-9", "user@example.com"));
	}

	@Test
	public void testStopStopsTheRunOfTheUser() {
		Mockito.when(
			_ticketAnalysisService.stop("run-9", "user@example.com")
		).thenReturn(
			true
		);

		_ticketWizardAnalysisService.stop("run-9", "user@example.com");

		Mockito.verify(
			_ticketAnalysisService
		).stop(
			"run-9", "user@example.com"
		);
	}

	private void _assertBadRequest(
		String code, JSONObject jsonObject, String... fields) {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _start(jsonObject, "user@example.com"));

		Assertions.assertEquals(code, responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		ProblemDetail problemDetail = responseStatusException.getBody();

		Map<String, Object> properties = problemDetail.getProperties();

		Assertions.assertEquals(List.of(fields), properties.get("fields"));
	}

	private void _assertInvalidBody(String body) {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardAnalysisService.start(
					body, null, _PROJECT_ERC, "user@example.com"));

		Assertions.assertEquals(
			"INVALID_REQUEST", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		ProblemDetail problemDetail = responseStatusException.getBody();

		Map<String, Object> properties = problemDetail.getProperties();

		Assertions.assertEquals(List.of("body"), properties.get("fields"));
	}

	private void _assertNoActiveSubscription() {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _start(_createBody(), "user@example.com"));

		Assertions.assertEquals(
			"NO_ACTIVE_SUBSCRIPTION", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());
	}

	private void _assertNotFound(Executable executable) {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(
			"ANALYSIS_NOT_FOUND", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());
	}

	private TicketAnalysisInput _captureTicketAnalysisInput() {
		ArgumentCaptor<TicketAnalysisInput> argumentCaptor =
			ArgumentCaptor.forClass(TicketAnalysisInput.class);

		Mockito.verify(
			_ticketAnalysisService, Mockito.atLeastOnce()
		).start(
			Mockito.any(), argumentCaptor.capture(), Mockito.anyString()
		);

		List<TicketAnalysisInput> ticketAnalysisInputs =
			argumentCaptor.getAllValues();

		return ticketAnalysisInputs.get(ticketAnalysisInputs.size() - 1);
	}

	private JSONObject _createBody() {
		return new JSONObject(
		).put(
			"description", String.valueOf(UUID.randomUUID())
		).put(
			"environmentExternalReferenceCode", _ENVIRONMENT_ERC
		).put(
			"language", "en"
		).put(
			"offeringKey", "cloud-native"
		).put(
			"version", "7.4"
		);
	}

	private Environment _createEnvironment(String projectERC, String type) {
		Environment environment = Mockito.mock(Environment.class);

		Mockito.when(
			environment.getProjectExternalReferenceCode()
		).thenReturn(
			projectERC
		);

		Mockito.when(
			environment.getType()
		).thenReturn(
			type
		);

		return environment;
	}

	private AnalysisRunStatus _start(JSONObject jsonObject, String userKey)
		throws Exception {

		return _ticketWizardAnalysisService.start(
			jsonObject.toString(), null, _PROJECT_ERC, userKey);
	}

	private static final String _ENVIRONMENT_ERC = String.valueOf(
		UUID.randomUUID());

	private static final String _PROJECT_ERC = String.valueOf(
		UUID.randomUUID());

	private final AtomicInteger _counter = new AtomicInteger();
	private final EnvironmentService _environmentService = Mockito.mock(
		EnvironmentService.class);
	private final TicketAnalysisService _ticketAnalysisService = Mockito.mock(
		TicketAnalysisService.class);
	private final TicketCreator _ticketCreator = Mockito.mock(
		TicketCreator.class);
	private final TicketWizardAnalysisService _ticketWizardAnalysisService =
		new TicketWizardAnalysisService();
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		Mockito.mock(TicketWizardOptionsService.class);

}