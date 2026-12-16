/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.okta.pubsub;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.jira.exception.AccountNotFoundException;
import com.liferay.one.okta.service.OktaService;
import com.liferay.one.pubsub.Message;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CloudNativeOktaService;
import com.liferay.one.service.PropertyService;
import com.liferay.one.util.KeyedLock;

import java.util.Collections;

import org.json.JSONException;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Allen Ziegenfus
 */
@DisplayName(
	"[SUB-OKTAGROUPCREATEDPUBSUBSUBSCRIBER] OktaGroupCreatedPubsubSubscriber"
)
public class OktaGroupCreatedPubsubSubscriberTest {

	@BeforeEach
	public void setUp() throws Exception {
		_subscriber = new OktaGroupCreatedPubsubSubscriber();

		_accountService = Mockito.mock(AccountService.class);
		_cloudNativeOktaService = Mockito.mock(CloudNativeOktaService.class);
		_oktaService = Mockito.mock(OktaService.class);
		_propertyService = Mockito.mock(PropertyService.class);

		Account account = new Account();

		account.setId(_ACCOUNT_ID);

		Mockito.when(
			_accountService.fetchAccountByExternalReferenceCode(_ACCOUNT_KEY)
		).thenReturn(
			account
		);

		Mockito.when(
			_propertyService.getPropertyValue(
				_ACCOUNT_ID, PropertyConstants.NAME_OKTA_APPLICATION)
		).thenReturn(
			_OKTA_APPLICATION_ID
		);

		ReflectionTestUtils.setField(
			_subscriber, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_subscriber, "_cloudNativeOktaService", _cloudNativeOktaService);
		ReflectionTestUtils.setField(
			_subscriber, "_keyedLock", new KeyedLock());
		ReflectionTestUtils.setField(_subscriber, "_oktaService", _oktaService);
		ReflectionTestUtils.setField(_subscriber, "_projectId", "test-project");
		ReflectionTestUtils.setField(
			_subscriber, "_propertyService", _propertyService);
		ReflectionTestUtils.setField(
			_subscriber, "_subscription", "test-subscription");
		ReflectionTestUtils.setField(_subscriber, "_topic", "test-topic");
	}

	@Test
	public void testReceiveAddsOktaGroupProperty() throws Exception {
		_receiveMessage(_ACCOUNT_KEY, "monitoring", _GROUP_ID);

		Mockito.verify(
			_propertyService
		).addProperty(
			_ACCOUNT_ID, "cloud-native:okta-group:monitoring", _GROUP_ID
		);

		Mockito.verifyNoInteractions(_oktaService);
	}

	@Test
	public void testReceiveDeletesOktaGroupWhenAccountHasNoOktaApplication()
		throws Exception {

		Mockito.when(
			_propertyService.getPropertyValue(
				_ACCOUNT_ID, PropertyConstants.NAME_OKTA_APPLICATION)
		).thenReturn(
			null
		);

		_receiveMessage(_ACCOUNT_KEY, "cd", _GROUP_ID);

		Mockito.verify(
			_oktaService
		).deleteGroup(
			_GROUP_ID
		);

		Mockito.verify(
			_propertyService, Mockito.never()
		).addProperty(
			Mockito.anyLong(), Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testReceiveKeepsExistingOktaGroupPropertyAndDeletesGroup()
		throws Exception {

		Mockito.when(
			_propertyService.getPropertyValue(
				_ACCOUNT_ID, "cloud-native:okta-group:cd")
		).thenReturn(
			"existing-group-id"
		);

		_receiveMessage(_ACCOUNT_KEY, "cd", _GROUP_ID);

		Mockito.verify(
			_propertyService, Mockito.never()
		).addProperty(
			Mockito.anyLong(), Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_oktaService
		).deleteGroup(
			_GROUP_ID
		);

		Mockito.verifyNoMoreInteractions(_oktaService);
	}

	@Test
	public void testReceiveAddsTheMembersAgainOnRedelivery() throws Exception {
		Mockito.when(
			_propertyService.getPropertyValue(
				_ACCOUNT_ID, "cloud-native:okta-group:tasks")
		).thenReturn(
			_GROUP_ID
		);

		_receiveMessage(_ACCOUNT_KEY, "tasks", _GROUP_ID);

		Mockito.verify(
			_propertyService, Mockito.never()
		).addProperty(
			Mockito.anyLong(), Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_oktaService, Mockito.never()
		).deleteGroup(
			Mockito.any()
		);

		Mockito.verify(
			_cloudNativeOktaService
		).addGroupMembers(
			Mockito.any(), Mockito.eq("tasks"), Mockito.eq(_GROUP_ID)
		);
	}

	@Test
	public void testReceiveThrowsOnMalformedPayload() {
		Message message = new Message(
			Collections.emptyMap(), "not json", "test-topic");

		Assertions.assertThrows(
			JSONException.class, () -> _subscriber.receive(message));
	}

	@Test
	public void testReceiveThrowsOnUnknownApplicationKey() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _receiveMessage(_ACCOUNT_KEY, "unknown", _GROUP_ID));

		Mockito.verifyNoInteractions(
			_accountService, _oktaService, _propertyService);
	}

	@Test
	public void testReceiveThrowsWhenAccountKeyIsMissing() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _receiveMessage("", "cd", _GROUP_ID));
	}

	@Test
	public void testReceiveThrowsWhenAccountNotFound() throws Exception {
		Mockito.when(
			_accountService.fetchAccountByExternalReferenceCode(
				"unknown-account-key")
		).thenReturn(
			null
		);

		Assertions.assertThrows(
			AccountNotFoundException.class,
			() -> _receiveMessage("unknown-account-key", "cd", _GROUP_ID));

		Mockito.verifyNoInteractions(_propertyService);
	}

	@Test
	public void testReceiveThrowsWhenApplicationKeyIsMissing() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _receiveMessage(_ACCOUNT_KEY, "", _GROUP_ID));
	}

	@Test
	public void testReceiveThrowsWhenGroupIdIsMissing() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _receiveMessage(_ACCOUNT_KEY, "cd", ""));
	}

	private void _receiveMessage(
			String accountKey, String applicationKey, String groupId)
		throws Exception {

		Message message = new Message(
			Collections.emptyMap(),
			new JSONObject(
			).put(
				"accountKey", accountKey
			).put(
				"applicationKey", applicationKey
			).put(
				"groupId", groupId
			).put(
				"groupName", "cne-abcdefgh-" + applicationKey
			).toString(),
			"test-topic");

		_subscriber.receive(message);
	}

	private static final long _ACCOUNT_ID = 1000L;

	private static final String _ACCOUNT_KEY = "ACCOUNT-1";

	private static final String _GROUP_ID = "00g-group-1234";

	private static final String _OKTA_APPLICATION_ID = "0oa-cloud-native";

	private AccountService _accountService;
	private CloudNativeOktaService _cloudNativeOktaService;
	private OktaService _oktaService;
	private PropertyService _propertyService;
	private OktaGroupCreatedPubsubSubscriber _subscriber;

}