/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.jira.service.KnownIssueService;
import com.liferay.one.service.AgentOrganizationService;
import com.liferay.one.service.TicketAnalysisService;
import com.liferay.one.util.AgentAPIKeyValidator;
import com.liferay.petra.string.StringBundler;

import java.nio.charset.StandardCharsets;

import java.util.List;
import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName(
	"[REST-POST-AGENT-LPDS-SEARCH] [REST-POST-AGENT-MATCHES] " +
		"[REST-POST-AGENT-ORGANIZATIONS] TicketWizardAgentRestController"
)
public class TicketWizardAgentRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(_agentAPIKeyValidator, "_apiKey", "key-1");

		ReflectionTestUtils.setField(
			_ticketWizardAgentRestController, "_agentAPIKeyValidator",
			_agentAPIKeyValidator);
		ReflectionTestUtils.setField(
			_ticketWizardAgentRestController, "_agentOrganizationService",
			_agentOrganizationService);
		ReflectionTestUtils.setField(
			_ticketWizardAgentRestController, "_knownIssueService",
			_knownIssueService);
		ReflectionTestUtils.setField(
			_ticketWizardAgentRestController, "_ticketAnalysisService",
			_ticketAnalysisService);

		Mockito.when(
			_knownIssueService.search(Mockito.anyString())
		).thenReturn(
			new JSONObject(
			).put(
				"count", 0
			).put(
				"issues", new JSONArray()
			)
		);

		Mockito.when(
			_agentOrganizationService.getOrganizations(Mockito.anyString())
		).thenReturn(
			List.of()
		);
	}

	@Test
	public void testPostLPDsSearchAnswersAnEmptyResultWhenJiraIsUnavailable()
		throws Exception {

		Mockito.when(
			_knownIssueService.search(Mockito.anyString())
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, String.valueOf(UUID.randomUUID()))
		);

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postLPDsSearch(
				_post(
					_getLPDsSearchBody(
						"key-1", String.valueOf(UUID.randomUUID()))));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(0, jsonObject.getInt("count"));
		Assertions.assertEquals(
			"JIRA_UNAVAILABLE", jsonObject.getString("error"));
		Assertions.assertEquals(
			0,
			jsonObject.getJSONArray(
				"issues"
			).length());
	}

	@Test
	public void testPostLPDsSearchAnswersTheResultOfTheSearch()
		throws Exception {

		Mockito.when(
			_knownIssueService.search("text ~ \"logout\"")
		).thenReturn(
			new JSONObject(
			).put(
				"count", 1
			).put(
				"issues",
				new JSONArray(
				).put(
					new JSONObject(
					).put(
						"key", "LPD-1"
					)
				)
			)
		);

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postLPDsSearch(
				_post(_getLPDsSearchBody("key-1", "  text ~ \"logout\"  ")));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		HttpHeaders httpHeaders = responseEntity.getHeaders();

		Assertions.assertEquals(
			MediaType.APPLICATION_JSON, httpHeaders.getContentType());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(1, jsonObject.getInt("count"));
		Assertions.assertEquals(
			"LPD-1",
			jsonObject.getJSONArray(
				"issues"
			).getJSONObject(
				0
			).getString(
				"key"
			));

		Mockito.verify(
			_knownIssueService
		).search(
			"text ~ \"logout\""
		);
	}

	@Test
	public void testPostLPDsSearchMovesTheRunOfTheUserWhenTheBodyHasAUser()
		throws Exception {

		JSONObject bodyJSONObject = new JSONObject(
			_getLPDsSearchBody("key-1", String.valueOf(UUID.randomUUID()))
		).put(
			"user",
			new JSONObject(
			).put(
				"emailAddress", "user@example.com"
			)
		);

		_ticketWizardAgentRestController.postLPDsSearch(
			_post(bodyJSONObject.toString()));

		Mockito.verify(
			_ticketAnalysisService
		).onKnownIssueSearch(
			"user@example.com"
		);
	}

	@Test
	public void testPostLPDsSearchReadsABodyThatIsNotValidJSON()
		throws Exception {

		_ticketWizardAgentRestController.postLPDsSearch(
			_post(
				"{\n\t\"apiKey\": \"key-1\",\n\t\"jql\": \"text ~ \"slow\" " +
					"ORDER BY created\",\n\t\"request\": \"Pages \"hang\"\"" +
						"\n}"));

		Mockito.verify(
			_knownIssueService
		).search(
			"text ~ \"slow\" ORDER BY created"
		);
	}

	@Test
	public void testPostLPDsSearchRefusesABodyOfMoreThanTwoMegabytes()
		throws Exception {

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		mockHttpServletRequest.setContent(new byte[(2 * 1024 * 1024) + 1]);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _ticketWizardAgentRestController.postLPDsSearch(
					mockHttpServletRequest));

		Assertions.assertEquals(
			HttpStatus.PAYLOAD_TOO_LARGE,
			responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_knownIssueService, _ticketAnalysisService);
	}

	@Test
	public void testPostLPDsSearchRefusesACallWhenTheKeySettingIsEmpty()
		throws Exception {

		ReflectionTestUtils.setField(_agentAPIKeyValidator, "_apiKey", "");

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postLPDsSearch(
				_post(
					_getLPDsSearchBody("", String.valueOf(UUID.randomUUID()))));

		_assertRefused(responseEntity);
	}

	@Test
	public void testPostLPDsSearchRefusesAMissingAndAWrongKey()
		throws Exception {

		_assertRefused(
			_ticketWizardAgentRestController.postLPDsSearch(_post("")));
		_assertRefused(
			_ticketWizardAgentRestController.postLPDsSearch(
				_post(
					_getLPDsSearchBody(
						"key-2", String.valueOf(UUID.randomUUID())))));
		_assertRefused(
			_ticketWizardAgentRestController.postLPDsSearch(
				_post(
					new JSONObject(
					).put(
						"apiKey", 12345
					).put(
						"jql", String.valueOf(UUID.randomUUID())
					).toString())));
		_assertRefused(
			_ticketWizardAgentRestController.postLPDsSearch(
				_post(
					new JSONObject(
					).put(
						"jql", String.valueOf(UUID.randomUUID())
					).toString())));
	}

	@Test
	public void testPostLPDsSearchWithoutAUserLeavesTheRunsAlone()
		throws Exception {

		_ticketWizardAgentRestController.postLPDsSearch(
			_post(
				_getLPDsSearchBody(
					"key-1", String.valueOf(UUID.randomUUID()))));

		Mockito.verifyNoInteractions(_ticketAnalysisService);
	}

	@Test
	public void testPostMatchesAnswersThatNothingWasSavedForAnUnknownRun()
		throws Exception {

		Mockito.when(
			_ticketAnalysisService.onMatches(
				Mockito.anyList(), Mockito.anyString())
		).thenReturn(
			false
		);

		JSONObject jsonObject = _getBodyJSONObject(
			_ticketWizardAgentRestController.postMatches(
				_post(
					_getMatchesBody(
						"key-1", "user@example.com",
						"Perfect match: LPD-12345"))));

		Assertions.assertFalse(jsonObject.has("lpdKeys"));
		Assertions.assertFalse(jsonObject.getBoolean("saved"));
	}

	@Test
	public void testPostMatchesAnswersThatNothingWasSavedWithoutAPerfectMatch()
		throws Exception {

		Mockito.when(
			_ticketAnalysisService.onMatches(
				Mockito.anyList(), Mockito.anyString())
		).thenReturn(
			true
		);

		JSONObject jsonObject = _getBodyJSONObject(
			_ticketWizardAgentRestController.postMatches(
				_post(
					_getMatchesBody(
						"key-1", "user@example.com", "Perfect match: none"))));

		Assertions.assertFalse(jsonObject.has("lpdKeys"));
		Assertions.assertFalse(jsonObject.getBoolean("saved"));

		Mockito.verify(
			_ticketAnalysisService
		).onMatches(
			List.of(), "user@example.com"
		);
	}

	@Test
	public void testPostMatchesReadsAUserThatIsAJSONText() throws Exception {
		Mockito.when(
			_ticketAnalysisService.onMatches(
				Mockito.anyList(), Mockito.anyString())
		).thenReturn(
			true
		);

		JSONObject bodyJSONObject = new JSONObject(
			_getMatchesBody(
				"key-1", String.valueOf(UUID.randomUUID()),
				"Perfect match: LPD-2")
		).put(
			"user", "{\"id\": 1, \"emailAddress\": \"user@example.com\"}"
		);

		_ticketWizardAgentRestController.postMatches(
			_post(bodyJSONObject.toString()));

		Mockito.verify(
			_ticketAnalysisService
		).onMatches(
			List.of("LPD-2"), "user@example.com"
		);
	}

	@Test
	public void testPostMatchesRefusesAWrongKey() throws Exception {
		_assertRefused(
			_ticketWizardAgentRestController.postMatches(
				_post(
					_getMatchesBody(
						"key-2", "user@example.com", "Perfect match: LPD-1"))));
	}

	@Test
	public void testPostMatchesSavesTheKeysOfThePerfectMatchOfTheRun()
		throws Exception {

		Mockito.when(
			_ticketAnalysisService.onMatches(
				Mockito.anyList(), Mockito.anyString())
		).thenReturn(
			true
		);

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postMatches(
				_post(
					_getMatchesBody(
						"key-1", "user@example.com",
						"I found known issues.\n\nPerfect match: LPD-12345, " +
							"LPD-678")));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			"LPD-12345,LPD-678", jsonObject.getString("lpdKeys"));
		Assertions.assertTrue(jsonObject.getBoolean("saved"));

		Mockito.verify(
			_ticketAnalysisService
		).onMatches(
			List.of("LPD-12345", "LPD-678"), "user@example.com"
		);
	}

	@Test
	public void testPostMatchesWithoutAUserLeavesTheRunsAlone()
		throws Exception {

		JSONObject jsonObject = _getBodyJSONObject(
			_ticketWizardAgentRestController.postMatches(
				_post(
					new JSONObject(
					).put(
						"apiKey", "key-1"
					).put(
						"response", "Perfect match: LPD-1"
					).toString())));

		Assertions.assertFalse(jsonObject.getBoolean("saved"));

		Mockito.verifyNoInteractions(_ticketAnalysisService);
	}

	@Test
	public void testPostOrganizationsAnswersAnErrorWhenTheServiceFails()
		throws Exception {

		Mockito.when(
			_agentOrganizationService.getOrganizations(Mockito.anyString())
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postOrganizations(
				_post(
					_getOrganizationsBody(
						"key-1", "user@example.com", "type: issue")));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			"ORGANIZATIONS_UNAVAILABLE", jsonObject.getString("error"));
		Assertions.assertEquals(
			0,
			jsonObject.getJSONArray(
				"items"
			).length());

		Mockito.verify(
			_ticketAnalysisService
		).onTriage(
			"type: issue", "user@example.com"
		);
	}

	@Test
	public void testPostOrganizationsAnswersAnErrorWhenTheUserIsMissing()
		throws Exception {

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postOrganizations(
				_post(
					new JSONObject(
					).put(
						"apiKey", "key-1"
					).put(
						"triage", "type: issue"
					).toString()));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals("USER_REQUIRED", jsonObject.getString("error"));
		Assertions.assertEquals(
			0,
			jsonObject.getJSONArray(
				"items"
			).length());

		Mockito.verifyNoInteractions(
			_agentOrganizationService, _ticketAnalysisService);
	}

	@Test
	public void testPostOrganizationsAnswersTheOrganizationsOfTheUser()
		throws Exception {

		Mockito.when(
			_ticketAnalysisService.onTriage(
				Mockito.anyString(), Mockito.anyString())
		).thenReturn(
			true
		);

		Mockito.when(
			_agentOrganizationService.getOrganizations("user@example.com")
		).thenReturn(
			List.of(
				new JSONObject(
				).put(
					"entitlements", String.valueOf(UUID.randomUUID())
				).put(
					"externalReferenceCode", "PROJECT-1"
				).put(
					"liferayVersion", ""
				).put(
					"name", String.valueOf(UUID.randomUUID())
				))
		);

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postOrganizations(
				_post(
					_getOrganizationsBody(
						"key-1", "user@example.com",
						"type: issue\ncritical: no")));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		HttpHeaders httpHeaders = responseEntity.getHeaders();

		Assertions.assertEquals(
			MediaType.APPLICATION_JSON, httpHeaders.getContentType());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertFalse(jsonObject.has("error"));

		JSONArray itemsJSONArray = jsonObject.getJSONArray("items");

		Assertions.assertEquals(1, itemsJSONArray.length());
		Assertions.assertEquals(
			"PROJECT-1",
			itemsJSONArray.getJSONObject(
				0
			).getString(
				"externalReferenceCode"
			));

		Mockito.verify(
			_ticketAnalysisService
		).onTriage(
			"type: issue\ncritical: no", "user@example.com"
		);
	}

	@Test
	public void testPostOrganizationsKeepsTheTriageOfTheRunWhenTheTriageIsBlank()
		throws Exception {

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postOrganizations(
				_post(
					_getOrganizationsBody(
						"key-1", "user@example.com", "  \n ")));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verifyNoInteractions(_ticketAnalysisService);

		Mockito.verify(
			_agentOrganizationService
		).getOrganizations(
			"user@example.com"
		);
	}

	@Test
	public void testPostOrganizationsReadsABodyThatIsNotValidJSON()
		throws Exception {

		_ticketWizardAgentRestController.postOrganizations(
			_post(
				StringBundler.concat(
					"{\n\t\"apiKey\": \"key-1\",\n\t\"chatId\": \"\",\n\t",
					"\"triage\": \"type: issue\nsummary: \"slow\" pages\",",
					"\n\t\"user\": \"{\"emailAddress\": ",
					"\"user@example.com\"}\"\n}")));

		Mockito.verify(
			_ticketAnalysisService
		).onTriage(
			"type: issue\nsummary: \"slow\" pages", "user@example.com"
		);

		Mockito.verify(
			_agentOrganizationService
		).getOrganizations(
			"user@example.com"
		);
	}

	@Test
	public void testPostOrganizationsRefusesAWrongKey() throws Exception {
		_assertRefused(
			_ticketWizardAgentRestController.postOrganizations(
				_post(
					_getOrganizationsBody(
						"key-2", "user@example.com", "type: issue"))));
	}

	@Test
	public void testPostOrganizationsStillAnswersWhenTheUserHasNoRun()
		throws Exception {

		Mockito.when(
			_ticketAnalysisService.onTriage(
				Mockito.anyString(), Mockito.anyString())
		).thenReturn(
			false
		);

		ResponseEntity<String> responseEntity =
			_ticketWizardAgentRestController.postOrganizations(
				_post(
					_getOrganizationsBody(
						"key-1", "user@example.com", "type: issue")));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
		Assertions.assertEquals(
			0,
			_getBodyJSONObject(
				responseEntity
			).getJSONArray(
				"items"
			).length());
	}

	private void _assertRefused(ResponseEntity<String> responseEntity) {
		Assertions.assertEquals(
			HttpStatus.UNAUTHORIZED, responseEntity.getStatusCode());
		Assertions.assertEquals(
			"INVALID_API_KEY",
			_getBodyJSONObject(
				responseEntity
			).getString(
				"error"
			));

		Mockito.verifyNoInteractions(
			_agentOrganizationService, _knownIssueService,
			_ticketAnalysisService);
	}

	private JSONObject _getBodyJSONObject(
		ResponseEntity<String> responseEntity) {

		return new JSONObject(responseEntity.getBody());
	}

	private String _getLPDsSearchBody(String apiKey, String jql) {
		return new JSONObject(
		).put(
			"apiKey", apiKey
		).put(
			"jql", jql
		).put(
			"request", String.valueOf(UUID.randomUUID())
		).toString();
	}

	private String _getMatchesBody(
		String apiKey, String emailAddress, String response) {

		return new JSONObject(
		).put(
			"apiKey", apiKey
		).put(
			"chatId", ""
		).put(
			"response", response
		).put(
			"triage", String.valueOf(UUID.randomUUID())
		).put(
			"user",
			new JSONObject(
			).put(
				"emailAddress", emailAddress
			)
		).toString();
	}

	private String _getOrganizationsBody(
		String apiKey, String emailAddress, String triage) {

		return new JSONObject(
		).put(
			"apiKey", apiKey
		).put(
			"chatId", ""
		).put(
			"triage", triage
		).put(
			"user",
			new JSONObject(
			).put(
				"emailAddress", emailAddress
			)
		).toString();
	}

	private MockHttpServletRequest _post(String body) {
		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest(
				"POST", String.valueOf(UUID.randomUUID()));

		mockHttpServletRequest.setContent(
			body.getBytes(StandardCharsets.UTF_8));

		return mockHttpServletRequest;
	}

	private final AgentAPIKeyValidator _agentAPIKeyValidator =
		new AgentAPIKeyValidator();
	private final AgentOrganizationService _agentOrganizationService =
		Mockito.mock(AgentOrganizationService.class);
	private final KnownIssueService _knownIssueService = Mockito.mock(
		KnownIssueService.class);
	private final TicketAnalysisService _ticketAnalysisService = Mockito.mock(
		TicketAnalysisService.class);
	private final TicketWizardAgentRestController
		_ticketWizardAgentRestController =
			new TicketWizardAgentRestController();

}