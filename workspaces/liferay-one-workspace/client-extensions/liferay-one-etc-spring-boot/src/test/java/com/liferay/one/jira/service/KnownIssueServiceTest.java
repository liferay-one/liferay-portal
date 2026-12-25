/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import com.liferay.one.model.ReleaseNotes;
import com.liferay.one.service.ReleaseNotesService;
import com.liferay.petra.string.StringBundler;

import java.net.URI;

import java.nio.charset.StandardCharsets;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
@DisplayName("[SVC-KNOWNISSUESERVICE] KnownIssueService")
public class KnownIssueServiceTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_testService, "_jiraURL", "https://jira.example.com");
		ReflectionTestUtils.setField(
			_testService, "_maxDescriptionLength", 600);
		ReflectionTestUtils.setField(_testService, "_maxResults", 10);
		ReflectionTestUtils.setField(_testService, "_projectKeys", "LPD,LPE");
		ReflectionTestUtils.setField(
			_testService, "_releaseNotesService", _releaseNotesService);
	}

	@Test
	public void testGetIssuesAnswersInTheOrderOfTheKeys() {
		_testService.responses.add(
			_createIssuesJSON(
				_createIssueJSONObject("LPD-2"),
				_createIssueJSONObject("LPD-1")));

		List<JSONObject> issueJSONObjects = _testService.getIssues(
			List.of("lpd-1", " LPD-2 ", "LPD-1", "LPS-3", "x", "LPE-9"));

		Assertions.assertEquals(2, issueJSONObjects.size());
		Assertions.assertEquals(
			"LPD-1",
			issueJSONObjects.get(
				0
			).get(
				"key"
			));
		Assertions.assertEquals(
			"LPD-2",
			issueJSONObjects.get(
				1
			).get(
				"key"
			));

		Assertions.assertEquals(1, _testService.bodies.size());
		Assertions.assertEquals(
			"(key IN (\"LPD-1\", \"LPD-2\", \"LPE-9\")) AND project IN (LPD, " +
				"LPE) ORDER BY created DESC",
			new JSONObject(
				_testService.bodies.get(0)
			).getString(
				"jql"
			));
	}

	@Test
	public void testGetIssuesAsksOnceMoreWithoutTheKeysThatDoNotExist() {
		String body = StringBundler.concat(
			"{\"errorMessages\": [\"An issue with key 'LPD-2' does not exist ",
			"for field 'key'.\"]}");

		_testService.responses.add(
			new WebClientResponseException(
				400, "Bad Request", null, body.getBytes(StandardCharsets.UTF_8),
				StandardCharsets.UTF_8));

		_testService.responses.add(
			_createIssuesJSON(
				_createIssueJSONObject("LPD-3"),
				_createIssueJSONObject("LPD-1")));

		List<JSONObject> issueJSONObjects = _testService.getIssues(
			List.of("LPD-1", "LPD-2", "LPD-3"));

		Assertions.assertEquals(2, issueJSONObjects.size());
		Assertions.assertEquals(
			"LPD-1",
			issueJSONObjects.get(
				0
			).get(
				"key"
			));
		Assertions.assertEquals(
			"LPD-3",
			issueJSONObjects.get(
				1
			).get(
				"key"
			));

		Assertions.assertEquals(2, _testService.bodies.size());

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(1));

		String jql = bodyJSONObject.getString("jql");

		Assertions.assertTrue(
			jql.startsWith("(key IN (\"LPD-1\", \"LPD-3\"))"));
	}

	@Test
	public void testGetIssuesIsEmptyForAnErrorThatIsNotAboutTheKeys() {
		_testService.responses.add(
			new WebClientResponseException(
				400, "Bad Request", null,
				"{\"errorMessages\": [\"Something else.\"]}".getBytes(
					StandardCharsets.UTF_8),
				StandardCharsets.UTF_8));

		Assertions.assertEquals(
			List.of(), _testService.getIssues(List.of("LPD-1", "LPD-2")));
		Assertions.assertEquals(1, _testService.bodies.size());
	}

	@Test
	public void testGetIssuesIsEmptyWhenNoKeyIsInTheProjects() {
		Assertions.assertEquals(
			List.of(), _testService.getIssues(List.of("LPS-1", "x", "")));
		Assertions.assertEquals(List.of(), _testService.getIssues(List.of()));
		Assertions.assertEquals(List.of(), _testService.getIssues(null));

		Assertions.assertEquals(List.of(), _testService.requests);
	}

	@Test
	public void testGetIssuesReadsAtMostTheBoundOfTheSearch() {
		ReflectionTestUtils.setField(_testService, "_maxResults", 2);

		_testService.responses.add(_createIssuesJSON());

		_testService.getIssues(List.of("LPD-1", "LPD-2", "LPD-3"));

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(0));

		String jql = bodyJSONObject.getString("jql");

		Assertions.assertTrue(
			jql.startsWith("(key IN (\"LPD-1\", \"LPD-2\"))"));
	}

	@Test
	public void testGetKnownIssueEventsMarksTheIssuesThatTheVersionHas() {
		_releaseNotesService.releaseNotes = new ReleaseNotes(
			Set.of("LPD-1"), String.valueOf(UUID.randomUUID()), "2026.Q1.7");

		_testService.responses.add(
			_createIssuesJSON(
				_createIssueJSONObject("LPD-1", "One"),
				_createIssueJSONObject("LPD-2", "Two")));

		List<JSONObject> eventJSONObjects = _testService.getKnownIssueEvents(
			List.of("LPD-1", "LPD-2"), "2026.Q1.7");

		Assertions.assertEquals("2026.Q1.7", _releaseNotesService.version);
		Assertions.assertEquals(2, eventJSONObjects.size());

		JSONObject firstEventJSONObject = eventJSONObjects.get(0);

		Assertions.assertEquals("LPD-1", firstEventJSONObject.get("id"));
		Assertions.assertEquals("known_bug", firstEventJSONObject.get("type"));

		JSONObject firstBugJSONObject = firstEventJSONObject.getJSONObject(
			"bug");

		Assertions.assertEquals(
			"2026.Q1.7", firstBugJSONObject.get("alreadyIn"));
		Assertions.assertEquals(
			"available", firstBugJSONObject.get("fixStatus"));
		Assertions.assertEquals(
			"2026.Q1.7", firstBugJSONObject.get("fixVersion"));
		Assertions.assertEquals("One", firstBugJSONObject.get("title"));
		Assertions.assertEquals(
			"https://liferay.atlassian.net/browse/LPD-1",
			firstBugJSONObject.get("url"));

		JSONObject secondBugJSONObject = eventJSONObjects.get(
			1
		).getJSONObject(
			"bug"
		);

		Assertions.assertFalse(secondBugJSONObject.has("alreadyIn"));
		Assertions.assertEquals("Two", secondBugJSONObject.get("title"));
	}

	@Test
	public void testGetKnownIssueEventsOnlyHasTheKeysWhenJiraFails() {
		_testService.responses.add(
			new WebClientResponseException(
				503, String.valueOf(UUID.randomUUID()), null, null, null));

		List<JSONObject> eventJSONObjects = _testService.getKnownIssueEvents(
			List.of("LPD-1", "LPS-2", "LPD-3"), "2026.Q1.7");

		Assertions.assertEquals(2, eventJSONObjects.size());
		Assertions.assertEquals(
			"LPD-1",
			eventJSONObjects.get(
				0
			).get(
				"id"
			));

		JSONObject bugJSONObject = eventJSONObjects.get(
			0
		).getJSONObject(
			"bug"
		);

		Assertions.assertEquals("none", bugJSONObject.get("fixStatus"));
		Assertions.assertEquals("LPD-1", bugJSONObject.get("title"));

		Assertions.assertEquals(
			"LPD-3",
			eventJSONObjects.get(
				1
			).get(
				"id"
			));
	}

	@Test
	public void testGetKnownIssueEventsWithoutKeysDoesNotCallJira() {
		Assertions.assertEquals(
			List.of(),
			_testService.getKnownIssueEvents(List.of(), "2026.Q1.7"));
		Assertions.assertEquals(
			List.of(),
			_testService.getKnownIssueEvents(List.of("LPS-1"), "2026.Q1.7"));
		Assertions.assertEquals(
			List.of(), _testService.getKnownIssueEvents(null, "2026.Q1.7"));

		Assertions.assertEquals(List.of(), _testService.requests);
	}

	@Test
	public void testGetKnownIssueEventsWithoutNotesHasNoAlreadyIn() {
		_testService.responses.add(
			_createIssuesJSON(_createIssueJSONObject("LPD-1")));

		List<JSONObject> eventJSONObjects = _testService.getKnownIssueEvents(
			List.of("LPD-1"), "7.4.13");

		Assertions.assertFalse(
			eventJSONObjects.get(
				0
			).getJSONObject(
				"bug"
			).has(
				"alreadyIn"
			));
	}

	@Test
	public void testSearchAnswersAJQLErrorOfJira() {
		_testService.responses.add(
			new WebClientResponseException(
				400, "Bad Request", null,
				"{\"errorMessages\": [\"Error in the JQL.\", \"Second.\"]}".
					getBytes(StandardCharsets.UTF_8),
				StandardCharsets.UTF_8));

		JSONObject resultJSONObject = _testService.search("a = 1");

		Assertions.assertEquals(0, resultJSONObject.get("count"));
		Assertions.assertEquals(
			"Error in the JQL. Second.", resultJSONObject.get("error"));
		Assertions.assertEquals(
			0,
			resultJSONObject.getJSONArray(
				"issues"
			).length());
	}

	@Test
	public void testSearchAnswersAnErrorThatIsNotJSONWithAShortText() {
		String body = "x".repeat(500);

		_testService.responses.add(
			new WebClientResponseException(
				400, "Bad Request", null, body.getBytes(StandardCharsets.UTF_8),
				StandardCharsets.UTF_8));

		JSONObject resultJSONObject = _testService.search("a = 1");

		Assertions.assertEquals(
			"x".repeat(300), resultJSONObject.getString("error"));
	}

	@Test
	public void testSearchCleansTheFieldsOfTheIssues() {
		ReflectionTestUtils.setField(_testService, "_maxDescriptionLength", 20);

		_testService.responses.add(
			_createIssuesJSON(
				new JSONObject(
				).put(
					"fields",
					new JSONObject(
					).put(
						"description",
						"Use {{the monospace}} text and a long end."
					).put(
						"fixVersions",
						new JSONArray(
						).put(
							new JSONObject(
							).put(
								"name", "2026.Q1.2"
							)
						).put(
							new JSONObject(
							).put(
								"name", "master"
							)
						)
					).put(
						"resolution",
						new JSONObject(
						).put(
							"name", "Fixed"
						)
					).put(
						"status",
						new JSONObject(
						).put(
							"name", "Closed"
						)
					).put(
						"summary", "A {{title}}"
					)
				).put(
					"key", "LPD-1"
				),
				new JSONObject(
				).put(
					"fields",
					new JSONObject(
					).put(
						"description", JSONObject.NULL
					).put(
						"resolution", JSONObject.NULL
					)
				).put(
					"key", "LPE-2"
				)));

		JSONObject resultJSONObject = _testService.search("a = 1");

		Assertions.assertEquals(2, resultJSONObject.get("count"));

		JSONArray issuesJSONArray = resultJSONObject.getJSONArray("issues");

		JSONObject firstJSONObject = issuesJSONArray.getJSONObject(0);

		Assertions.assertEquals(
			"Use the monospace te", firstJSONObject.get("description"));
		Assertions.assertEquals(
			List.of("2026.Q1.2", "master"),
			firstJSONObject.getJSONArray(
				"fixVersions"
			).toList());
		Assertions.assertEquals("LPD-1", firstJSONObject.get("key"));
		Assertions.assertEquals("Fixed", firstJSONObject.get("resolution"));
		Assertions.assertEquals("Closed", firstJSONObject.get("status"));
		Assertions.assertEquals("A title", firstJSONObject.get("summary"));

		JSONObject secondJSONObject = issuesJSONArray.getJSONObject(1);

		Assertions.assertEquals("", secondJSONObject.get("description"));
		Assertions.assertEquals(
			0,
			secondJSONObject.getJSONArray(
				"fixVersions"
			).length());
		Assertions.assertEquals("", secondJSONObject.get("resolution"));
		Assertions.assertEquals("", secondJSONObject.get("status"));
		Assertions.assertEquals("", secondJSONObject.get("summary"));
	}

	@Test
	public void testSearchDropsAnIssueOfAnotherProject() {
		_testService.responses.add(
			_createIssuesJSON(
				_createIssueJSONObject("LPD-1"),
				_createIssueJSONObject("LPS-2"),
				_createIssueJSONObject("LPE-3")));

		JSONObject resultJSONObject = _testService.search("a = 1");

		Assertions.assertEquals(2, resultJSONObject.get("count"));
		Assertions.assertEquals(
			"LPE-3",
			resultJSONObject.getJSONArray(
				"issues"
			).getJSONObject(
				1
			).get(
				"key"
			));
	}

	@Test
	public void testSearchFailsWhenJiraIsNotAvailable() {
		_testService.responses.add(
			new WebClientResponseException(
				503, String.valueOf(UUID.randomUUID()), null, null, null));

		_assertUnavailable(() -> _testService.search("a = 1"));

		_testService.responses.add(
			new IllegalStateException(String.valueOf(UUID.randomUUID())));

		_assertUnavailable(() -> _testService.search("a = 1"));

		_testService.responses.add("not json");

		_assertUnavailable(() -> _testService.search("a = 1"));

		_testService.responses.add("{\"issues\": [\"x\"]}");

		_assertUnavailable(() -> _testService.search("a = 1"));
	}

	@Test
	public void testSearchFailsWhenTheJiraAccountIsNotSet() {
		_testService.authorizationException = new IllegalStateException(
			String.valueOf(UUID.randomUUID()));

		_assertUnavailable(() -> _testService.search("a = 1"));

		Assertions.assertEquals(List.of(), _testService.requests);
	}

	@Test
	public void testSearchHasNoIssuesWhenJiraFindsNone() {
		_testService.responses.add("{\"issues\": []}");

		JSONObject resultJSONObject = _testService.search("a = 1");

		Assertions.assertEquals(0, resultJSONObject.get("count"));
		Assertions.assertFalse(resultJSONObject.has("error"));

		_testService.responses.add("{}");

		Assertions.assertEquals(
			0,
			_testService.search(
				"a = 1"
			).get(
				"count"
			));
	}

	@Test
	public void testSearchIsBoundedToTheProjectsAndTheFields() {
		_testService.responses.add(
			_createIssuesJSON(_createIssueJSONObject("LPD-1")));

		JSONObject resultJSONObject = _testService.search(
			"text ~ \"search\" ORDER BY key ASC");

		Assertions.assertEquals(1, resultJSONObject.get("count"));

		Assertions.assertEquals(
			List.of("POST /rest/api/2/search/jql"), _testService.requests);

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(0));

		Assertions.assertEquals(
			List.of(
				"description", "fixVersions", "resolution", "status",
				"summary"),
			bodyJSONObject.getJSONArray(
				"fields"
			).toList());
		Assertions.assertEquals(
			"(text ~ \"search\") AND project IN (LPD, LPE) ORDER BY key ASC",
			bodyJSONObject.get("jql"));
		Assertions.assertEquals(10, bodyJSONObject.get("maxResults"));

		Map<String, String> headers = _testService.headers.get(0);

		Assertions.assertEquals("application/json", headers.get("Accept"));
		Assertions.assertEquals("Basic test", headers.get("Authorization"));
		Assertions.assertEquals(
			"application/json", headers.get("Content-Type"));

		URI uri = _testService.uris.get(0);

		Assertions.assertEquals(
			"https://jira.example.com/rest/api/2/search/jql", uri.toString());
	}

	@Test
	public void testSearchRefusesAJQLThatCouldEscapeTheProjects() {
		_assertSearchRefuses("");
		_assertSearchRefuses("a = 1) OR (project = LPS");
		_assertSearchRefuses("a = \"open");

		Assertions.assertEquals(List.of(), _testService.requests);
	}

	@Test
	public void testSearchUsesThePropertiesOfTheProjectsAndTheBound() {
		ReflectionTestUtils.setField(_testService, "_maxResults", 3);
		ReflectionTestUtils.setField(_testService, "_projectKeys", " lpd , ");

		_testService.responses.add(
			_createIssuesJSON(_createIssueJSONObject("LPD-1")));

		_testService.search("a = 1");

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(0));

		Assertions.assertEquals(
			"(a = 1) AND project IN (LPD) ORDER BY created DESC",
			bodyJSONObject.get("jql"));
		Assertions.assertEquals(3, bodyJSONObject.get("maxResults"));
	}

	private void _assertSearchRefuses(String jql) {
		JSONObject resultJSONObject = _testService.search(jql);

		Assertions.assertEquals(0, resultJSONObject.get("count"));

		String error = resultJSONObject.getString("error");

		Assertions.assertFalse(error.isEmpty());
	}

	private void _assertUnavailable(Executable executable) {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(
			"JIRA_UNAVAILABLE", responseStatusException.getReason());
		Assertions.assertEquals(
			HttpStatus.BAD_GATEWAY, responseStatusException.getStatusCode());
	}

	private JSONObject _createIssueJSONObject(String key) {
		return _createIssueJSONObject(key, String.valueOf(UUID.randomUUID()));
	}

	private JSONObject _createIssueJSONObject(String key, String summary) {
		return new JSONObject(
		).put(
			"fields",
			new JSONObject(
			).put(
				"fixVersions",
				new JSONArray(
				).put(
					new JSONObject(
					).put(
						"name", "2026.Q1.7"
					)
				)
			).put(
				"status",
				new JSONObject(
				).put(
					"name", "Closed"
				)
			).put(
				"summary", summary
			)
		).put(
			"key", key
		);
	}

	private String _createIssuesJSON(JSONObject... issueJSONObjects) {
		JSONArray jsonArray = new JSONArray();

		for (JSONObject issueJSONObject : issueJSONObjects) {
			jsonArray.put(issueJSONObject);
		}

		return new JSONObject(
		).put(
			"issues", jsonArray
		).toString();
	}

	private final TestReleaseNotesService _releaseNotesService =
		new TestReleaseNotesService();
	private final TestService _testService = new TestService();

	private static class TestReleaseNotesService extends ReleaseNotesService {

		@Override
		public ReleaseNotes getReleaseNotes(String version) {
			this.version = version;

			return releaseNotes;
		}

		public ReleaseNotes releaseNotes;
		public String version;

	}

	private static class TestService extends KnownIssueService {

		public RuntimeException authorizationException;
		public final List<String> bodies = new ArrayList<>();
		public final List<Map<String, String>> headers = new ArrayList<>();
		public final List<String> requests = new ArrayList<>();
		public final Deque<Object> responses = new ArrayDeque<>();
		public final List<URI> uris = new ArrayList<>();

		@Override
		protected String getAuthorization() {
			if (authorizationException != null) {
				throw authorizationException;
			}

			return "Basic test";
		}

		@Override
		protected String post(
			String body, Map<String, String> headers, URI uri) {

			bodies.add(body);
			this.headers.add(headers);
			uris.add(uri);
			requests.add("POST " + uri.getPath());

			Object response = responses.poll();

			if (response instanceof RuntimeException) {
				throw (RuntimeException)response;
			}

			if (response == null) {
				return "{}";
			}

			return (String)response;
		}

	}

}