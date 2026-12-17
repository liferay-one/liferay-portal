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

import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ryan Schuhler
 */
@DisplayName(
	"[REST-POST-OBJECT-ACTION-SECURITY-REPORT-UNSUBSCRIPTION-CREATE] ObjectActionSecurityReportUnsubscriptionCreateRestController"
)
public class ObjectActionSecurityReportUnsubscriptionCreateRestControllerTest {

	@BeforeEach
	public void setUp() {
		_objectActionSecurityReportUnsubscriptionCreateRestController =
			new ObjectActionSecurityReportUnsubscriptionCreateRestController();

		ReflectionTestUtils.setField(
			_objectActionSecurityReportUnsubscriptionCreateRestController,
			"_securityReportSubscriptionService",
			_securityReportSubscriptionService);
	}

	@Test
	public void testPost() throws Exception {
		_objectActionSecurityReportUnsubscriptionCreateRestController.post(
			_createJSON());

		InOrder inOrder = Mockito.inOrder(_securityReportSubscriptionService);

		inOrder.verify(
			_securityReportSubscriptionService
		).deleteSecurityReportSubscriptions(
			_ENTRY_ID, _USER_ID
		);

		inOrder.verify(
			_securityReportSubscriptionService
		).updateSecurityReportUnsubscriptionRequestStatus(
			SecurityReportSubscriptionService.REQUEST_STATUS_COMPLETED,
			_ENTRY_ID
		);

		Mockito.verifyNoMoreInteractions(_securityReportSubscriptionService);
	}

	@Test
	public void testPostSetsFailedRequestStatusWhenDeleteFails()
		throws Exception {

		RuntimeException runtimeException = new RuntimeException();

		Mockito.doThrow(
			runtimeException
		).when(
			_securityReportSubscriptionService
		).deleteSecurityReportSubscriptions(
			_ENTRY_ID, _USER_ID
		);

		Assertions.assertSame(
			runtimeException,
			Assertions.assertThrows(
				RuntimeException.class,
				() ->
					_objectActionSecurityReportUnsubscriptionCreateRestController.
						post(_createJSON())));

		Mockito.verify(
			_securityReportSubscriptionService
		).updateSecurityReportUnsubscriptionRequestStatus(
			SecurityReportSubscriptionService.REQUEST_STATUS_FAILED, _ENTRY_ID
		);

		Mockito.verify(
			_securityReportSubscriptionService, Mockito.never()
		).updateSecurityReportUnsubscriptionRequestStatus(
			SecurityReportSubscriptionService.REQUEST_STATUS_COMPLETED,
			_ENTRY_ID
		);
	}

	@Test
	public void testPostThrowsDeleteExceptionWhenFailedRequestStatusFails()
		throws Exception {

		RuntimeException runtimeException1 = new RuntimeException();

		Mockito.doThrow(
			runtimeException1
		).when(
			_securityReportSubscriptionService
		).deleteSecurityReportSubscriptions(
			_ENTRY_ID, _USER_ID
		);

		IllegalStateException illegalStateException =
			new IllegalStateException();

		Mockito.doThrow(
			illegalStateException
		).when(
			_securityReportSubscriptionService
		).updateSecurityReportUnsubscriptionRequestStatus(
			SecurityReportSubscriptionService.REQUEST_STATUS_FAILED, _ENTRY_ID
		);

		RuntimeException runtimeException2 = Assertions.assertThrows(
			RuntimeException.class,
			() ->
				_objectActionSecurityReportUnsubscriptionCreateRestController.
					post(_createJSON()));

		Assertions.assertSame(runtimeException1, runtimeException2);
		Assertions.assertArrayEquals(
			new Throwable[] {illegalStateException},
			runtimeException2.getSuppressed());
	}

	@Test
	public void testPostThrowsWhenObjectEntryIsMissing() {
		Assertions.assertThrows(
			JSONException.class,
			() ->
				_objectActionSecurityReportUnsubscriptionCreateRestController.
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
				_objectActionSecurityReportUnsubscriptionCreateRestController.
					post("not json"));

		Mockito.verifyNoInteractions(_securityReportSubscriptionService);
	}

	@Test
	public void testPostThrowsWhenUserIdIsMissing() {
		Assertions.assertThrows(
			JSONException.class,
			() ->
				_objectActionSecurityReportUnsubscriptionCreateRestController.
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

	private ObjectActionSecurityReportUnsubscriptionCreateRestController
		_objectActionSecurityReportUnsubscriptionCreateRestController;
	private final SecurityReportSubscriptionService
		_securityReportSubscriptionService = Mockito.mock(
			SecurityReportSubscriptionService.class);

}