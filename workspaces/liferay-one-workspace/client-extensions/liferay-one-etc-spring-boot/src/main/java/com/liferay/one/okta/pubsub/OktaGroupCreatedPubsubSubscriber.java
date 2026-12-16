/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.okta.pubsub;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.jira.exception.AccountNotFoundException;
import com.liferay.one.okta.service.OktaService;
import com.liferay.one.pubsub.Message;
import com.liferay.one.pubsub.subscriber.BasePubsubSubscriber;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CloudNativeOktaService;
import com.liferay.one.service.PropertyService;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.Validator;

import java.util.Objects;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @author Allen Ziegenfus
 */
@Component
@ConditionalOnProperty(
	havingValue = "true",
	name = "liferay.one.okta.group.created.pubsub.subscriber.enabled"
)
public class OktaGroupCreatedPubsubSubscriber extends BasePubsubSubscriber {

	@Override
	public String getTopic() {
		return _topic;
	}

	@Override
	public void receive(Message message) throws Exception {
		JSONObject jsonObject = new JSONObject(message.getPayload());

		String accountKey = jsonObject.optString("accountKey");
		String applicationKey = jsonObject.optString("applicationKey");
		String groupId = jsonObject.optString("groupId");

		if (Validator.isNull(accountKey) || Validator.isNull(applicationKey) ||
			Validator.isNull(groupId)) {

			throw new IllegalArgumentException(
				"Missing accountKey, applicationKey, or groupId in the Okta " +
					"group created message");
		}

		if (!CloudNativeApplicationConstants.KEYS.contains(applicationKey)) {
			throw new IllegalArgumentException(
				"Unknown applicationKey " + applicationKey +
					" in the Okta group created message");
		}

		Account account = _accountService.fetchAccountByExternalReferenceCode(
			accountKey);

		if (account == null) {
			throw new AccountNotFoundException(
				"No account exists for external reference code " + accountKey);
		}

		String propertyName =
			PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
				applicationKey;

		_keyedLock.withLock(
			StringBundler.concat(
				propertyName, StringPool.POUND, account.getId()),
			() -> _addOktaGroup(
				account, accountKey, applicationKey, groupId,
				propertyName));
	}

	@Override
	protected String getProjectId() {
		return _projectId;
	}

	@Override
	protected String getSubscriptionName() {
		return _subscription;
	}

	@Override
	protected boolean isAutoCreateSubscription() {
		return true;
	}

	private void _addOktaGroup(
			Account account, String accountKey, String applicationKey,
			String groupId, String propertyName)
		throws Exception {

		String oktaApplicationId = _propertyService.getPropertyValue(
			account.getId(), PropertyConstants.NAME_OKTA_APPLICATION);

		if (Validator.isNull(oktaApplicationId)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Deleting Okta group ", groupId, " for account ",
						accountKey, " because the account has no Okta ",
						"application"));
			}

			_oktaService.deleteGroup(groupId);

			return;
		}

		String oktaGroupId = _propertyService.getPropertyValue(
			account.getId(), propertyName);

		if (Validator.isNull(oktaGroupId)) {
			_propertyService.addProperty(account.getId(), propertyName, groupId);
		}
		else if (!Objects.equals(oktaGroupId, groupId)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Deleting Okta group ", groupId, " for account ",
						accountKey, " because the account already has group ",
						oktaGroupId, " for ", applicationKey));
			}

			_oktaService.deleteGroup(groupId);

			return;
		}

		_cloudNativeOktaService.addGroupMembers(
			account, applicationKey, groupId);
	}

	private static final Log _log = LogFactory.getLog(
		OktaGroupCreatedPubsubSubscriber.class);

	@Autowired
	private AccountService _accountService;

	@Autowired
	private CloudNativeOktaService _cloudNativeOktaService;

	@Autowired
	private KeyedLock _keyedLock;

	@Autowired
	private OktaService _oktaService;

	@Value("${liferay.one.okta.pubsub.project.id}")
	private String _projectId;

	@Autowired
	private PropertyService _propertyService;

	@Value("${liferay.one.okta.group.created.pubsub.subscriber.subscription}")
	private String _subscription;

	@Value("${liferay.one.okta.group.created.pubsub.subscriber.topic}")
	private String _topic;

}