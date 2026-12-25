/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import java.net.URI;

import java.util.ArrayList;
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

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-JIRACUSTOMERSERVICE] JiraCustomerService")
public class JiraCustomerServiceTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_testService, "_jiraUserAttributeName", "Jira User");
		ReflectionTestUtils.setField(
			_testService, "_schemaName", String.valueOf(UUID.randomUUID()));
		ReflectionTestUtils.setField(_testService, "_workspaceId", "ws-1");

		_testService.getResponse = _createContactJSON("Jira User", "account-1");
		_testService.postResponse =
			"{\"values\": [{\"id\": \"12\"}], \"last\": true}";
	}

	@Test
	public void testGetJiraAccountIdFailsWhenJiraIsNotAvailable() {
		_testService.getException = new WebClientResponseException(
			503, String.valueOf(UUID.randomUUID()), null, null, null);

		_assertStatus(
			() -> _testService.getJiraAccountId("user@example.com"),
			HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
	}

	@Test
	public void testGetJiraAccountIdFailsWhenTheAnswerIsNotJSON() {
		_testService.postResponse = "not json";

		_assertStatus(
			() -> _testService.getJiraAccountId("user@example.com"),
			HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
	}

	@Test
	public void testGetJiraAccountIdReadsTheAttributeOfTheProperty() {
		String attributeName = String.valueOf(UUID.randomUUID());

		ReflectionTestUtils.setField(
			_testService, "_jiraUserAttributeName", attributeName);

		_testService.getResponse = _createContactJSON(
			attributeName, "account-2");

		Assertions.assertEquals(
			"account-2", _testService.getJiraAccountId("user@example.com"));
	}

	@Test
	public void testGetJiraAccountIdReadsTheJiraUserOfTheContact() {
		Assertions.assertEquals(
			"account-1", _testService.getJiraAccountId("user@example.com"));

		Assertions.assertEquals(
			List.of(
				"POST /jsm/assets/workspace/ws-1/v1/object/aql",
				"GET /jsm/assets/workspace/ws-1/v1/object/12"),
			_testService.requests);

		URI uri = _testService.uris.get(0);

		Assertions.assertEquals("maxResults=1", uri.getQuery());

		String qlQuery = new JSONObject(
			_testService.bodies.get(0)
		).getString(
			"qlQuery"
		);

		Assertions.assertTrue(qlQuery.contains("Contact"));
		Assertions.assertTrue(qlQuery.contains("Email Address"));
		Assertions.assertTrue(qlQuery.contains("user@example.com"));
	}

	@Test
	public void testGetJiraAccountIdRefusesAContactWithoutAJiraUser() {
		_testService.getResponse = _createContactJSON(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));

		_assertReporterError("user@example.com");

		_testService.getResponse = new JSONObject(
		).put(
			"attributes",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"objectAttributeValues", new JSONArray()
				).put(
					"objectTypeAttribute",
					new JSONObject(
					).put(
						"name", "Jira User"
					)
				)
			)
		).toString();

		_assertReporterError("user@example.com");

		_testService.getResponse = new JSONObject(
		).toString();

		_assertReporterError("user@example.com");
	}

	@Test
	public void testGetJiraAccountIdRefusesAnAddressThatIsNotSafe() {
		_assertReporterError("");
		_assertReporterError("a b@example.com");
		_assertReporterError("a\"@example.com");
		_assertReporterError("no-at-sign");
		_assertReporterError("user@exa mple.com");
		_assertReporterError(null);

		Assertions.assertTrue(_testService.requests.isEmpty());
	}

	@Test
	public void testGetJiraAccountIdRefusesAnUnknownContact() {
		_testService.postResponse = "{\"values\": [], \"last\": true}";

		_assertReporterError("user@example.com");

		Assertions.assertEquals(
			List.of("POST /jsm/assets/workspace/ws-1/v1/object/aql"),
			_testService.requests);

		_testService.postResponse = "{}";

		_assertReporterError("user@example.com");
	}

	private void _assertReporterError(String emailAddress) {
		_assertStatus(
			() -> _testService.getJiraAccountId(emailAddress),
			HttpStatus.BAD_REQUEST, "JIRA_REPORTER_ERROR");
	}

	private void _assertStatus(
		Executable executable, HttpStatus httpStatus, String reason) {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(reason, responseStatusException.getReason());
		Assertions.assertEquals(
			httpStatus, responseStatusException.getStatusCode());
	}

	private String _createContactJSON(
		String attributeName, String searchValue) {

		return new JSONObject(
		).put(
			"attributes",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"objectAttributeValues",
					new JSONArray(
					).put(
						new JSONObject(
						).put(
							"searchValue", searchValue
						)
					)
				).put(
					"objectTypeAttribute",
					new JSONObject(
					).put(
						"name", attributeName
					)
				)
			)
		).toString();
	}

	private final TestService _testService = new TestService();

	private static class TestService extends JiraCustomerService {

		public final List<String> bodies = new ArrayList<>();
		public RuntimeException getException;
		public String getResponse = "{}";
		public String postResponse = "{}";
		public final List<String> requests = new ArrayList<>();
		public final List<URI> uris = new ArrayList<>();

		@Override
		protected String get(String authorization, URI uri) {
			uris.add(uri);
			requests.add("GET " + uri.getPath());

			if (getException != null) {
				throw getException;
			}

			return getResponse;
		}

		@Override
		protected String getAuthorization() {
			return String.valueOf(UUID.randomUUID());
		}

		@Override
		protected String post(
			String body, Map<String, String> headers, URI uri) {

			bodies.add(body);
			uris.add(uri);
			requests.add("POST " + uri.getPath());

			return postResponse;
		}

	}

}