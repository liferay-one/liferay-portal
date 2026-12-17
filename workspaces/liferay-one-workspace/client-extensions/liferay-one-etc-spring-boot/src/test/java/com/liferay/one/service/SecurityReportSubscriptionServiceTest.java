/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import java.net.URI;

import java.nio.charset.StandardCharsets;

import java.time.Duration;
import java.time.Instant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * @author Ryan Schuhler
 */
@DisplayName(
	"[SVC-SECURITYREPORTSUBSCRIPTIONSERVICE] SecurityReportSubscriptionService"
)
public class SecurityReportSubscriptionServiceTest {

	@BeforeEach
	public void setUp() {
		_securityReportSubscriptionService =
			new TestSecurityReportSubscriptionService();
	}

	@Test
	public void testDeleteEarlierSecurityReportSubscriptions()
		throws Exception {

		_securityReportSubscriptionService.items.put(
			_getSecurityReportSubscriptionsKey(_USER_ID),
			List.of(
				_createSecurityReportSubscriptionJSONObject(_NOW, 1L),
				_createSecurityReportSubscriptionJSONObject(_NOW, 2L),
				_createSecurityReportSubscriptionJSONObject(_NOW, 3L)));

		_securityReportSubscriptionService.
			deleteEarlierSecurityReportSubscriptions(2L, _USER_ID);

		Assertions.assertEquals(
			List.of(_getSecurityReportSubscriptionURI(1L)),
			_securityReportSubscriptionService.deleteURIs);
	}

	@Test
	public void testDeleteSecurityReportSubscriptions() throws Exception {
		_setUpSecurityReportUnsubscription(_NOW, 4L);

		_securityReportSubscriptionService.items.put(
			_getSecurityReportSubscriptionsKey(_USER_ID),
			List.of(
				_createSecurityReportSubscriptionJSONObject(
					_NOW.minus(Duration.ofDays(1)), 1L),
				_createSecurityReportSubscriptionJSONObject(
					_NOW.minus(Duration.ofHours(1)), 2L),
				_createSecurityReportSubscriptionJSONObject(
					_NOW.plus(Duration.ofMinutes(1)), 3L)));

		_securityReportSubscriptionService.deleteSecurityReportSubscriptions(
			4L, _USER_ID);

		Assertions.assertEquals(
			List.of(
				_getSecurityReportSubscriptionURI(1L),
				_getSecurityReportSubscriptionURI(2L)),
			_securityReportSubscriptionService.deleteURIs);
	}

	@Test
	public void testDeleteSecurityReportSubscriptionsIgnoresNotFound()
		throws Exception {

		_setUpSecurityReportUnsubscription(_NOW, 4L);

		_securityReportSubscriptionService.items.put(
			_getSecurityReportSubscriptionsKey(_USER_ID),
			List.of(
				_createSecurityReportSubscriptionJSONObject(
					_NOW.minus(Duration.ofDays(1)), 1L),
				_createSecurityReportSubscriptionJSONObject(
					_NOW.minus(Duration.ofDays(1)), 2L)));

		_securityReportSubscriptionService.deleteWebClientResponseExceptions.
			put(
				_getSecurityReportSubscriptionURI(1L),
				_createWebClientResponseException(HttpStatus.NOT_FOUND));

		_securityReportSubscriptionService.deleteSecurityReportSubscriptions(
			4L, _USER_ID);

		Assertions.assertEquals(
			List.of(
				_getSecurityReportSubscriptionURI(1L),
				_getSecurityReportSubscriptionURI(2L)),
			_securityReportSubscriptionService.deleteURIs);
	}

	@Test
	public void testDeleteSecurityReportSubscriptionsThrowsServerError()
		throws Exception {

		_setUpSecurityReportUnsubscription(_NOW, 4L);

		_securityReportSubscriptionService.items.put(
			_getSecurityReportSubscriptionsKey(_USER_ID),
			List.of(
				_createSecurityReportSubscriptionJSONObject(
					_NOW.minus(Duration.ofDays(1)), 1L)));

		WebClientResponseException webClientResponseException =
			_createWebClientResponseException(HttpStatus.INTERNAL_SERVER_ERROR);

		_securityReportSubscriptionService.deleteWebClientResponseExceptions.
			put(
				_getSecurityReportSubscriptionURI(1L),
				webClientResponseException);

		Assertions.assertSame(
			webClientResponseException,
			Assertions.assertThrows(
				WebClientResponseException.class,
				() ->
					_securityReportSubscriptionService.
						deleteSecurityReportSubscriptions(4L, _USER_ID)));
	}

	@Test
	public void testScheduledProcessSecurityReportSubscriptions()
		throws Exception {

		_securityReportSubscriptionService.items.put(
			_SECURITY_REPORT_SUBSCRIPTIONS_PATH + "|null",
			List.of(
				_createCreatorJSONObject(1L, _USER_ID),
				_createCreatorJSONObject(2L, _OTHER_USER_ID),
				_createCreatorJSONObject(3L, _USER_ID),
				new JSONObject(
				).put(
					"id", 7L
				)));
		_securityReportSubscriptionService.items.put(
			_getSecurityReportSubscriptionsKey(_OTHER_USER_ID),
			List.of(
				_createSecurityReportSubscriptionJSONObject(
					_NOW.minus(Duration.ofDays(2)), 2L),
				_createSecurityReportSubscriptionJSONObject(_NOW, 6L)));
		_securityReportSubscriptionService.items.put(
			_getSecurityReportSubscriptionsKey(_USER_ID),
			List.of(
				_createSecurityReportSubscriptionJSONObject(
					_NOW.minus(Duration.ofDays(2)), 1L),
				_createSecurityReportSubscriptionJSONObject(_NOW, 3L)));
		_securityReportSubscriptionService.items.put(
			_SECURITY_REPORT_UNSUBSCRIPTIONS_PATH + "|requestStatus ne " +
				"'completed'",
			List.of(
				_createSecurityReportUnsubscriptionJSONObject(
					_NOW.minus(Duration.ofDays(1)), 4L,
					SecurityReportSubscriptionService.REQUEST_STATUS_FAILED,
					_OTHER_USER_ID),
				_createSecurityReportUnsubscriptionJSONObject(
					_NOW.minus(Duration.ofMinutes(1)), 5L,
					SecurityReportSubscriptionService.REQUEST_STATUS_PENDING,
					_USER_ID),
				new JSONObject(
				).put(
					"dateCreated",
					_NOW.minus(
						Duration.ofDays(1)
					).toString()
				).put(
					"id", 8L
				),
				new JSONObject(
				).put(
					"creator",
					new JSONObject(
					).put(
						"id", _OTHER_USER_ID
					)
				).put(
					"dateCreated",
					_NOW.minus(
						Duration.ofDays(1)
					).toString()
				).put(
					"id", 9L
				)));

		_securityReportSubscriptionService.
			scheduledProcessSecurityReportSubscriptions();

		Assertions.assertEquals(
			Set.of(
				_getSecurityReportSubscriptionURI(1L),
				_getSecurityReportSubscriptionURI(2L)),
			new HashSet<>(_securityReportSubscriptionService.deleteURIs));
		Assertions.assertEquals(
			List.of(
				URI.create(_SECURITY_REPORT_UNSUBSCRIPTIONS_PATH + "/4"),
				URI.create(_SECURITY_REPORT_UNSUBSCRIPTIONS_PATH + "/9")),
			_securityReportSubscriptionService.patchURIs);
	}

	@Test
	public void testUpdateSecurityReportUnsubscriptionRequestStatus()
		throws Exception {

		_securityReportSubscriptionService.
			updateSecurityReportUnsubscriptionRequestStatus(
				SecurityReportSubscriptionService.REQUEST_STATUS_COMPLETED, 4L);

		Assertions.assertEquals(
			List.of(URI.create(_SECURITY_REPORT_UNSUBSCRIPTIONS_PATH + "/4")),
			_securityReportSubscriptionService.patchURIs);

		JSONObject jsonObject = new JSONObject(
			_securityReportSubscriptionService.patchBodies.get(0));

		Assertions.assertEquals(
			SecurityReportSubscriptionService.REQUEST_STATUS_COMPLETED,
			jsonObject.getString("requestStatus"));
	}

	private JSONObject _createCreatorJSONObject(long id, long userId) {
		return new JSONObject(
		).put(
			"creator",
			new JSONObject(
			).put(
				"id", userId
			)
		).put(
			"id", id
		);
	}

	private JSONObject _createSecurityReportSubscriptionJSONObject(
		Instant dateCreatedInstant, long id) {

		return new JSONObject(
		).put(
			"dateCreated", dateCreatedInstant.toString()
		).put(
			"id", id
		);
	}

	private JSONObject _createSecurityReportUnsubscriptionJSONObject(
		Instant dateCreatedInstant, long id, String requestStatus,
		long userId) {

		return new JSONObject(
		).put(
			"creator",
			new JSONObject(
			).put(
				"id", userId
			)
		).put(
			"dateCreated", dateCreatedInstant.toString()
		).put(
			"id", id
		).put(
			"requestStatus",
			new JSONObject(
			).put(
				"key", requestStatus
			)
		);
	}

	private WebClientResponseException _createWebClientResponseException(
		HttpStatus httpStatus) {

		return WebClientResponseException.create(
			httpStatus.value(), httpStatus.getReasonPhrase(), new HttpHeaders(),
			new byte[0], StandardCharsets.UTF_8);
	}

	private URI _getSecurityReportSubscriptionURI(long id) {
		return URI.create(_SECURITY_REPORT_SUBSCRIPTIONS_PATH + "/" + id);
	}

	private String _getSecurityReportSubscriptionsKey(long userId) {
		return _SECURITY_REPORT_SUBSCRIPTIONS_PATH + "|creatorId eq " + userId;
	}

	private void _setUpSecurityReportUnsubscription(
		Instant dateCreatedInstant, long id) {

		_securityReportSubscriptionService.responses.put(
			URI.create(
				_SECURITY_REPORT_UNSUBSCRIPTIONS_PATH + "/" + id +
					"?fields=dateCreated"),
			new JSONObject(
			).put(
				"dateCreated", dateCreatedInstant.toString()
			).toString());
	}

	private static final Instant _NOW = Instant.now();

	private static final long _OTHER_USER_ID = 2000L;

	private static final String _SECURITY_REPORT_SUBSCRIPTIONS_PATH =
		"/o/c/securityreportsubscriptions";

	private static final String _SECURITY_REPORT_UNSUBSCRIPTIONS_PATH =
		"/o/c/securityreportunsubscriptions";

	private static final long _USER_ID = 1000L;

	private TestSecurityReportSubscriptionService
		_securityReportSubscriptionService;

	private static class TestSecurityReportSubscriptionService
		extends SecurityReportSubscriptionService {

		public final List<URI> deleteURIs = new ArrayList<>();
		public final Map<URI, WebClientResponseException>
			deleteWebClientResponseExceptions = new HashMap<>();
		public final Map<String, List<JSONObject>> items = new HashMap<>();
		public final List<String> patchBodies = new ArrayList<>();
		public final List<URI> patchURIs = new ArrayList<>();
		public final Map<URI, String> responses = new HashMap<>();

		@Override
		protected String delete(String authorization, String body, URI uri) {
			deleteURIs.add(uri);

			WebClientResponseException webClientResponseException =
				deleteWebClientResponseExceptions.get(uri);

			if (webClientResponseException != null) {
				throw webClientResponseException;
			}

			return "{}";
		}

		@Override
		protected String get(String authorization, URI uri) {
			return responses.get(uri);
		}

		@Override
		protected <T> List<T> getAllProjectedItems(
			String path, String fields, String filterString,
			Function<JSONObject, T> function) {

			List<T> list = new ArrayList<>();

			for (JSONObject jsonObject :
					items.getOrDefault(path + "|" + filterString, List.of())) {

				list.add(function.apply(jsonObject));
			}

			return list;
		}

		@Override
		protected String getAuthorization() {
			return "Bearer test";
		}

		@Override
		protected String patch(String authorization, String body, URI uri) {
			patchBodies.add(body);
			patchURIs.add(uri);

			return "{}";
		}

	}

}