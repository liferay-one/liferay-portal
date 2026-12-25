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

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-JIRASERVICEDESKSERVICE] JiraServiceDeskService")
public class JiraServiceDeskServiceTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_testService, "_jiraURL", "https://jira.example.com");

		_testService.postResponse = "{\"issueKey\": \"SUP-7\"}";
	}

	@Test
	public void testAddInternalCommentRefusesAKeyThatIsNotValid() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _testService.addInternalComment(
				String.valueOf(UUID.randomUUID()), "../SUP-7"));

		Assertions.assertTrue(_testService.requests.isEmpty());
	}

	@Test
	public void testAddInternalCommentSendsAPrivateComment() {
		_testService.addInternalComment("First line\nSecond line", "SUP-7");

		Assertions.assertEquals(
			List.of("POST /rest/servicedeskapi/request/SUP-7/comment"),
			_testService.requests);
		Assertions.assertEquals(
			"Basic test", _testService.headers.get(HttpHeaders.AUTHORIZATION));

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(0));

		Assertions.assertEquals(
			"First line\nSecond line", bodyJSONObject.getString("body"));
		Assertions.assertFalse(bodyJSONObject.getBoolean("public"));
		Assertions.assertEquals(2, bodyJSONObject.length());
	}

	@Test
	public void testCreateRequestRaisesTheRequestOnBehalfOfTheCustomer() {
		Assertions.assertEquals(
			"SUP-7",
			_testService.createRequest(
				"account-1",
				new JSONObject(
				).put(
					"customfield_5", "ws-1:77"
				).put(
					"summary", "Printer fails"
				),
				"type-1", "desk-1"));

		Assertions.assertEquals(
			List.of("POST /rest/servicedeskapi/request"),
			_testService.requests);
		Assertions.assertEquals(
			"Basic test", _testService.headers.get(HttpHeaders.AUTHORIZATION));

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(0));

		Assertions.assertTrue(bodyJSONObject.getBoolean("isAdfRequest"));
		Assertions.assertEquals(
			"account-1", bodyJSONObject.getString("raiseOnBehalfOf"));

		JSONObject requestFieldValuesJSONObject = bodyJSONObject.getJSONObject(
			"requestFieldValues");

		Assertions.assertEquals(
			"ws-1:77", requestFieldValuesJSONObject.getString("customfield_5"));
		Assertions.assertEquals(
			"Printer fails", requestFieldValuesJSONObject.getString("summary"));
		Assertions.assertEquals(2, requestFieldValuesJSONObject.length());

		Assertions.assertEquals(
			"type-1", bodyJSONObject.getString("requestTypeId"));
		Assertions.assertEquals(
			"desk-1", bodyJSONObject.getString("serviceDeskId"));
	}

	@Test
	public void testCreateRequestRefusesAnAnswerWithoutAValidKey() {
		_testService.postResponse = "{\"issueKey\": \"not a key\"}";

		String raiseOnBehalfOf = String.valueOf(UUID.randomUUID());
		String requestTypeId = String.valueOf(UUID.randomUUID());
		String serviceDeskId = String.valueOf(UUID.randomUUID());

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _testService.createRequest(
				raiseOnBehalfOf, new JSONObject(), requestTypeId,
				serviceDeskId));

		_testService.postResponse = "{}";

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _testService.createRequest(
				raiseOnBehalfOf, new JSONObject(), requestTypeId,
				serviceDeskId));
	}

	@Test
	public void testUpdateIssueRefusesAKeyThatIsNotValid() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _testService.updateIssue(new JSONObject(), "../SUP-7"));

		Assertions.assertTrue(_testService.requests.isEmpty());
	}

	@Test
	public void testUpdateIssueSendsTheBodyToTheIssue() {
		_testService.updateIssue(
			new JSONObject(
			).put(
				"fields", new JSONObject()
			),
			"SUP-7");

		Assertions.assertEquals(
			List.of("PUT /rest/api/3/issue/SUP-7"), _testService.requests);

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(0));

		JSONObject fieldsJSONObject = bodyJSONObject.getJSONObject("fields");

		Assertions.assertTrue(fieldsJSONObject.isEmpty());

		Assertions.assertEquals(1, bodyJSONObject.length());
	}

	private final TestService _testService = new TestService();

	private static class TestService extends JiraServiceDeskService {

		public final List<String> bodies = new ArrayList<>();
		public Map<String, String> headers;
		public String postResponse = "{}";
		public final List<String> requests = new ArrayList<>();

		@Override
		protected String getAuthorization() {
			return "Basic test";
		}

		@Override
		protected String post(
			String body, Map<String, String> headers, URI uri) {

			bodies.add(body);
			requests.add("POST " + uri.getPath());

			this.headers = headers;

			return postResponse;
		}

		@Override
		protected String put(
			String body, Map<String, String> headers, URI uri) {

			bodies.add(body);
			requests.add("PUT " + uri.getPath());

			this.headers = headers;

			return "";
		}

	}

}