/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Property;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;
import com.liferay.one.util.ActivationCodeUtil;
import com.liferay.one.util.ContractUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * @author Amos Fong
 */
@Component
public class ProvisioningEnvironmentService {

	public void deletePendingCloudNativeEnvironments(long accountId)
		throws Exception {

		_propertyService.deleteAccountProperties(
			accountId,
			PropertyConstants.NAME_CLOUD_NATIVE_PENDING_ENVIRONMENTS);
	}

	public void provisionCloudNativeEnvironments(
			Account account, List<Contract> contracts, boolean paasExperience,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems)
		throws Exception {

		boolean cloudNative = false;
		Contract contract = null;

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			if (!CommerceProductConstants.namesCloudNativeProducts.contains(
					salesforceOpportunityLineItem.getProductName())) {

				continue;
			}

			cloudNative = true;

			contract = ContractUtil.fetchContract(
				contracts, salesforceOpportunityLineItem.getEndDateInstant(),
				salesforceOpportunityLineItem.getServiceDateInstant());

			if (contract != null) {
				break;
			}
		}

		if (cloudNative && (contract == null) && (contracts.size() == 1)) {
			contract = contracts.get(0);
		}

		if (contract == null) {
			return;
		}

		Map<String, String> propertyValues = _getPropertyValues(account);

		if (propertyValues.containsKey(
				PropertyConstants.NAME_CLOUD_NATIVE_PENDING_ENVIRONMENTS)) {

			return;
		}

		List<Environment> environments = _getCloudNativeEnvironments(account);

		if (!environments.isEmpty()) {
			return;
		}

		if (paasExperience && _isWaitingForOktaGroups(propertyValues)) {
			_propertyService.addProperty(
				account.getId(),
				PropertyConstants.NAME_CLOUD_NATIVE_PENDING_ENVIRONMENTS,
				new JSONObject(
				).put(
					"addedTime", System.currentTimeMillis()
				).put(
					"contractExternalReferenceCode",
					contract.getExternalReferenceCode()
				).put(
					"projectExternalReferenceCode",
					contract.getProjectExternalReferenceCode()
				).toString());

			if (_log.isInfoEnabled()) {
				_log.info(
					StringBundler.concat(
						"Waiting for the Okta groups of account ",
						account.getExternalReferenceCode(),
						" before adding its cloud native environments"));
			}

			return;
		}

		_addCloudNativeEnvironments(
			account, contract.getExternalReferenceCode(),
			contract.getProjectExternalReferenceCode());
	}

	@Scheduled(
		cron = "${liferay.one.cloud.native.pending.environments.provision.cron}"
	)
	public void provisionPendingCloudNativeEnvironments() {
		List<Property> properties = null;

		try {
			properties = _propertyService.getProperties(
				StringBundler.concat(
					"name eq '",
					PropertyConstants.NAME_CLOUD_NATIVE_PENDING_ENVIRONMENTS,
					"'"));
		}
		catch (Exception exception) {
			_log.error(
				"Unable to get the pending cloud native environments",
				exception);

			return;
		}

		for (Property property : properties) {
			try {
				_provisionPendingCloudNativeEnvironments(property);
			}
			catch (Exception exception) {
				_log.error(
					"Unable to add the pending cloud native environments of " +
						"property " + property.getPropertyId(),
					exception);
			}
		}
	}

	private boolean _addCloudNativeEnvironments(
			Account account, String contractExternalReferenceCode,
			String projectExternalReferenceCode)
		throws Exception {

		List<String> types = new ArrayList<>();

		for (Environment environment : _getCloudNativeEnvironments(account)) {
			types.add(environment.getType());
		}

		boolean added = true;

		for (String type : EnvironmentConstants.types) {
			if (types.contains(type)) {
				continue;
			}

			try {
				_environmentService.addPendingEnvironment(
					account.getId(), ActivationCodeUtil.generate(),
					contractExternalReferenceCode,
					EnvironmentConstants.OFFERING_CLOUD_NATIVE,
					projectExternalReferenceCode, type, 0);
			}
			catch (Exception exception) {
				added = false;

				_log.error(
					StringBundler.concat(
						"Unable to add the ", type,
						" cloud native environment for account ",
						account.getExternalReferenceCode()),
					exception);
			}
		}

		return added;
	}

	private List<Environment> _getCloudNativeEnvironments(Account account)
		throws Exception {

		return _environmentService.getEnvironments(
			StringBundler.concat(
				"(r_accountEntryToEnvironment_accountEntryId eq '",
				account.getId(), "') and (offering eq '",
				EnvironmentConstants.OFFERING_CLOUD_NATIVE, "')"));
	}

	private Map<String, String> _getPropertyValues(Account account)
		throws Exception {

		Map<String, String> propertyValues = new HashMap<>();

		for (Property property :
				_propertyService.getAccountProperties(account.getId())) {

			propertyValues.putIfAbsent(property.getName(), property.getValue());
		}

		return propertyValues;
	}

	private boolean _isWaitingForOktaGroups(
		Map<String, String> propertyValues) {

		if (!_groupCreatedPubsubSubscriberEnabled ||
			Validator.isNull(
				propertyValues.get(
					PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN))) {

			return false;
		}

		for (String applicationKey : CloudNativeApplicationConstants.KEYS) {
			if (Validator.isNull(
					propertyValues.get(
						PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
							applicationKey))) {

				return true;
			}
		}

		return false;
	}

	private void _provisionPendingCloudNativeEnvironments(Property property)
		throws Exception {

		Account account = _accountService.fetchAccount(
			property.getAccountEntryId());

		if (account == null) {
			_propertyService.deleteProperty(property.getPropertyId());

			return;
		}

		JSONObject jsonObject = new JSONObject(property.getValue());

		if (_isWaitingForOktaGroups(_getPropertyValues(account))) {
			long addedTime = jsonObject.optLong("addedTime");

			if ((addedTime > 0) &&
				((System.currentTimeMillis() - addedTime) > _WARNING_TIME) &&
				_warnedPropertyIds.add(property.getPropertyId()) &&
				_log.isWarnEnabled()) {

				_log.warn(
					StringBundler.concat(
						"The cloud native environments of account ",
						account.getExternalReferenceCode(),
						" have been waiting for its Okta groups for more than ",
						"a day"));
			}

			return;
		}

		if (_addCloudNativeEnvironments(
				account, jsonObject.optString("contractExternalReferenceCode"),
				jsonObject.optString("projectExternalReferenceCode"))) {

			_propertyService.deleteProperty(property.getPropertyId());

			if (_log.isInfoEnabled()) {
				_log.info(
					"Added the pending cloud native environments of account " +
						account.getExternalReferenceCode());
			}
		}
	}

	private static final long _WARNING_TIME = TimeUnit.DAYS.toMillis(1);

	private static final Log _log = LogFactory.getLog(
		ProvisioningEnvironmentService.class);

	@Autowired
	private AccountService _accountService;

	@Autowired
	private EnvironmentService _environmentService;

	@Value("${liferay.one.okta.group.created.pubsub.subscriber.enabled:false}")
	private boolean _groupCreatedPubsubSubscriberEnabled;

	@Autowired
	private PropertyService _propertyService;

	private final Set<Long> _warnedPropertyIds = ConcurrentHashMap.newKeySet();

}