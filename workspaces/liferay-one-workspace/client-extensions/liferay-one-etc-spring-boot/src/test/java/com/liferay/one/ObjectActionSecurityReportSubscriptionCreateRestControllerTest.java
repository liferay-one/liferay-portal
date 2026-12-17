/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.service.SecurityReportSubscriptionService;

import org.json.JSONException;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ryan Schuhler
 */
@DisplayName(
	"[REST-POST-OBJECT-ACTION-SECURITY-REPORT-SUBSCRIPTION-CREATE] ObjectActionSecurityReportSubscriptionCreateRestController"
)
public class ObjectActionSecurityReportSubscriptionCreateRestControllerTest {

	@BeforeEach
	public void setUp() {
		_objectActionSecurityReportSubscriptionCreateRestController =
			new ObjectActionSecurityReportSubscriptionCreateRestController();

		ReflectionTestUtils.setField(
			_objectActionSecurityReportSubscriptionCreateRestController,
			"_securityReportSubscriptionService",
			_securityReportSubscriptionService);
	}

	@Test
	public void testPost() throws Exception {
		_objectActionSecurityReportSubscriptionCreateRestController.post(
			_createJSON());

		Mockito.verify(
			_securityReportSubscriptionService
		).deleteEarlierSecurityReportSubscriptions(
			_ENTRY_ID, _USER_ID
		);

		Mockito.verifyNoMoreInteractions(_securityReportSubscriptionService);
	}

	@Test
	public void testPostThrowsWhenObjectEntryIsMissing() {
		Assertions.assertThrows(
			JSONException.class,
			() ->
				_objectActionSecurityReportSubscriptionCreateRestController.
					post(
						new JSONObject(
						).put(
							"classPK", _ENTRY_ID
						).toString()));

		Mockito.verifyNoInteractions(_securityReportSubscriptionService);
	}

	@Test
	public void testPostThrowsWhenPayloadIsMalformed() {
		Assertions.assertThrows(
			JSONException.class,
			() ->
				_objectActionSecurityReportSubscriptionCreateRestController.
					post("not json"));

		Mockito.verifyNoInteractions(_securityReportSubscriptionService);
	}

	@Test
	public void testPostThrowsWhenUserIdIsMissing() {
		Assertions.assertThrows(
			JSONException.class,
			() ->
				_objectActionSecurityReportSubscriptionCreateRestController.
					post(
						new JSONObject(
						).put(
							"classPK", _ENTRY_ID
						).put(
							"objectEntry", new JSONObject()
						).toString()));

		Mockito.verifyNoInteractions(_securityReportSubscriptionService);
	}

	private String _createJSON() {
		return new JSONObject(
		).put(
			"classPK", _ENTRY_ID
		).put(
			"objectEntry",
			new JSONObject(
			).put(
				"userId", _USER_ID
			)
		).toString();
	}

	private static final long _ENTRY_ID = 2000L;

	private static final long _USER_ID = 1000L;

	private ObjectActionSecurityReportSubscriptionCreateRestController
		_objectActionSecurityReportSubscriptionCreateRestController;
	private final SecurityReportSubscriptionService
		_securityReportSubscriptionService = Mockito.mock(
			SecurityReportSubscriptionService.class);

}