/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.model.Property;
import com.liferay.one.okta.service.OktaService;
import com.liferay.one.util.UserAccountUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * @author Allen Ziegenfus
 */
@Component
public class CloudNativeOktaService {

	public void addGroupMembers(
			Account account, String applicationKey, String groupId)
		throws Exception {

		String accountRoleName =
			CloudNativeApplicationConstants.accountRoleNames.get(
				applicationKey);

		if (accountRoleName == null) {
			return;
		}

		Exception exception1 = null;

		for (UserAccount userAccount :
				_userAccountService.getAccountUserAccounts(account.getId())) {

			if (!UserAccountUtil.getAccountRoleNames(
					userAccount, account.getId()
				).contains(
					accountRoleName
				)) {

				continue;
			}

			try {
				_oktaService.addUserToGroupById(
					userAccount.getEmailAddress(), groupId);
			}
			catch (Exception exception2) {
				_log.error(
					StringBundler.concat(
						"Unable to add user ", userAccount.getId(),
						" to Okta group ", groupId),
					exception2);

				if (exception1 == null) {
					exception1 = exception2;
				}
			}
		}

		if (exception1 != null) {
			throw exception1;
		}
	}

	public void createApplication(Account account, String subdomain)
		throws Exception {

		_oktaService.createApplication(
			account.getExternalReferenceCode(), List.of(_devOpsGroupName),
			List.of(_devOpsGroupName), List.of(getGroupNamePrefix(subdomain)),
			subdomain);
	}

	public List<String> getApplicationKeys(Account account) throws Exception {
		List<String> applicationKeys = new ArrayList<>();

		List<Property> properties = _propertyService.getAccountProperties(
			account.getId());

		for (String applicationKey : CloudNativeApplicationConstants.KEYS) {
			String name =
				PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
					applicationKey;

			for (Property property : properties) {
				if (name.equals(property.getName()) &&
					Validator.isNotNull(property.getValue())) {

					applicationKeys.add(applicationKey);

					break;
				}
			}
		}

		return applicationKeys;
	}

	public String getGroupName(String applicationKey, String subdomain) {
		return getGroupNamePrefix(subdomain) + applicationKey;
	}

	public String getGroupNamePrefix(String subdomain) {
		return StringBundler.concat("cne-", subdomain, "-");
	}

	@Async
	@EventListener(ApplicationReadyEvent.class)
	public void onApplicationReady() {
		if (!_backfillEnabled) {
			return;
		}

		if (!_groupCreatedPubsubSubscriberEnabled) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to provision Cloud Native Okta groups because " +
						"the Okta group created subscriber is disabled");
			}

			return;
		}

		try {
			provisionAccounts();
		}
		catch (Exception exception) {
			_log.error(
				"Unable to provision Cloud Native Okta groups", exception);
		}
	}

	public List<String> provisionAccounts() throws Exception {
		List<String> accountKeys = new ArrayList<>();

		if (!_groupCreatedPubsubSubscriberEnabled) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to provision Cloud Native Okta groups because " +
						"the Okta group created subscriber is disabled");
			}

			return accountKeys;
		}

		for (Property property :
				_propertyService.getProperties(
					StringBundler.concat(
						"name eq '",
						PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN, "'"))) {

			Account account = _accountService.fetchAccount(
				property.getAccountEntryId());

			if (account == null) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to provision Cloud Native Okta groups for ",
							"property ", property.getPropertyId(),
							" because no account exists"));
				}

				continue;
			}

			try {
				if (_provisionAccount(account, property.getValue())) {
					accountKeys.add(account.getExternalReferenceCode());
				}
			}
			catch (Exception exception) {
				_log.error(
					"Unable to request Cloud Native Okta groups for account " +
						account.getExternalReferenceCode(),
					exception);
			}
		}

		return accountKeys;
	}

	public void provisionGroups(Account account, String oktaApplicationId)
		throws Exception {

		if (!_groupCreatedPubsubSubscriberEnabled) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to provision Cloud Native Okta groups for ",
						"account ", account.getExternalReferenceCode(),
						" because the Okta group created subscriber is ",
						"disabled"));
			}

			return;
		}

		String subdomain = _propertyService.getPropertyValue(
			account.getId(), PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN);

		if (Validator.isNull(subdomain)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to provision Cloud Native Okta groups for ",
						"account ", account.getExternalReferenceCode(),
						" because it has no subdomain"));
			}

			return;
		}

		for (String applicationKey : CloudNativeApplicationConstants.KEYS) {
			String groupId = _propertyService.getPropertyValue(
				account.getId(),
				PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
					applicationKey);

			if (Validator.isNotNull(groupId)) {
				continue;
			}

			_oktaService.createGroup(
				account.getExternalReferenceCode(), oktaApplicationId,
				applicationKey,
				StringBundler.concat(
					"CNE ",
					CloudNativeApplicationConstants.labels.get(applicationKey),
					" access for ", subdomain),
				getGroupName(applicationKey, subdomain));
		}
	}

	public void syncAccountRole(
			Account account, String accountRoleName, boolean assigned,
			UserAccount userAccount)
		throws Exception {

		String applicationKey = CloudNativeApplicationConstants.getKey(
			accountRoleName);

		if (applicationKey == null) {
			return;
		}

		try {
			String groupId = _propertyService.getPropertyValue(
				account.getId(),
				PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
					applicationKey);

			if (Validator.isNull(groupId)) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to sync role ", accountRoleName,
							" of user ", userAccount.getId(), " to Okta ",
							"because account ",
							account.getExternalReferenceCode(),
							" has no Okta group for ", applicationKey));
				}

				return;
			}

			if (assigned) {
				_oktaService.addUserToGroupById(
					userAccount.getEmailAddress(), groupId);
			}
			else {
				_oktaService.removeUserFromGroupById(
					userAccount.getEmailAddress(), groupId);
			}
		}
		catch (Exception exception) {
			if (!assigned) {
				throw exception;
			}

			_log.error(
				StringBundler.concat(
					"Unable to sync role ", accountRoleName, " of user ",
					userAccount.getId(), " to Okta for account ",
					account.getId()),
				exception);
		}
	}

	private boolean _provisionAccount(Account account, String subdomain)
		throws Exception {

		String oktaApplicationId = _propertyService.getPropertyValue(
			account.getId(), PropertyConstants.NAME_OKTA_APPLICATION);

		if (Validator.isNull(oktaApplicationId)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to provision Cloud Native Okta groups for ",
						"account ", account.getExternalReferenceCode(),
						" because it has no Okta application"));
			}

			return false;
		}

		List<String> applicationKeys = getApplicationKeys(account);

		if (applicationKeys.size() ==
				CloudNativeApplicationConstants.KEYS.size()) {

			return false;
		}

		_oktaService.setGroupsClaim(
			oktaApplicationId, List.of(_devOpsGroupName),
			List.of(getGroupNamePrefix(subdomain)));

		if (Validator.isNull(_devOpsGroupId)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to assign the Cloud Native DevOps Okta group ",
						"to account ", account.getExternalReferenceCode(),
						" because no DevOps group ID is configured"));
			}
		}
		else {
			_oktaService.assignGroupToApplication(
				oktaApplicationId, _devOpsGroupId);
		}

		provisionGroups(account, oktaApplicationId);

		if (_log.isInfoEnabled()) {
			_log.info(
				"Requested Cloud Native Okta groups for account " +
					account.getExternalReferenceCode());
		}

		return true;
	}

	private static final Log _log = LogFactory.getLog(
		CloudNativeOktaService.class);

	@Autowired
	private AccountService _accountService;

	@Value("${liferay.one.okta.cloud.native.backfill.enabled:false}")
	private boolean _backfillEnabled;

	@Value("${liferay.one.okta.cloud.native.devops.group.id:}")
	private String _devOpsGroupId;

	@Value(
		"${liferay.one.okta.cloud.native.devops.group.name:Systems - CNE - DevOps}"
	)
	private String _devOpsGroupName;

	@Value("${liferay.one.okta.group.created.pubsub.subscriber.enabled:false}")
	private boolean _groupCreatedPubsubSubscriberEnabled;

	@Autowired
	private OktaService _oktaService;

	@Autowired
	private PropertyService _propertyService;

	@Autowired
	private UserAccountService _userAccountService;

}