/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.client.extension.util.spring.boot3.client.LiferayOAuth2AccessTokenManager;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.util.HTTPTimeoutUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.time.Duration;

import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import reactor.util.retry.Retry;

/**
 * @author Keven Leone
 */
@Component
public class AIHubService extends OneBaseService {

	public String getAIHubRegion(String value) {
		if (Validator.isNull(value)) {
			return null;
		}

		String aiHubRegion = StringUtil.toUpperCase(value.trim());

		if (aiHubRegion.equals(EnvironmentConstants.AI_HUB_REGION_EU) ||
			aiHubRegion.equals(EnvironmentConstants.AI_HUB_REGION_US)) {

			return aiHubRegion;
		}

		return null;
	}

	public String getAIHubURL(String aiHubRegion) {
		return _getHomePageURL(aiHubRegion);
	}

	public JSONObject patchProvisioning(
		String aiHubRegion, String externalReferenceCode,
		JSONObject jsonObject) {

		try {
			return _patchProvisioning(
				aiHubRegion, externalReferenceCode, jsonObject);
		}
		catch (WebClientResponseException webClientResponseException) {
			_log.error(
				StringBundler.concat(
					"Unable to update AI Hub account with external reference ",
					"code ", externalReferenceCode, " ",
					webClientResponseException.getResponseBodyAsString()));

			return null;
		}
	}

	public JSONObject patchProvisioningTier(
		String aiHubRegion, String externalReferenceCode, String tier) {

		return _patchProvisioning(
			aiHubRegion, externalReferenceCode,
			new JSONObject(
			).put(
				"tier", tier
			));
	}

	public JSONObject provision(String aiHubRegion, JSONObject jsonObject) {
		String homePageURL = _getHomePageURL(aiHubRegion);

		if (!jsonObject.has("identityProviderName")) {
			jsonObject.put(
				"identityProviderName",
				_identityProviderNamePattern.matcher(
					jsonObject.optString("accountEntryName")
				).replaceAll(
					""
				));
		}

		JSONArray userAccountsJSONArray = jsonObject.optJSONArray(
			"userAccounts");

		if (userAccountsJSONArray != null) {
			for (int i = 0; i < userAccountsJSONArray.length(); i++) {
				JSONObject userAccountJSONObject =
					userAccountsJSONArray.optJSONObject(i);

				if ((userAccountJSONObject == null) ||
					userAccountJSONObject.has("screenName")) {

					continue;
				}

				userAccountJSONObject.put(
					"screenName",
					_getScreenName(
						userAccountJSONObject.optString("emailAddress")));
			}
		}

		String authorization =
			_liferayOAuth2AccessTokenManager.getAuthorization(
				_getExternalReferenceCode(aiHubRegion));

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Provisioning AI Hub account ",
					jsonObject.optString("accountEntryName"), " in region ",
					_getAIHubRegionName(aiHubRegion), " at ", homePageURL));
		}

		try {
			String response = post(
				authorization, jsonObject.toString(),
				UriComponentsBuilder.fromUriString(
					homePageURL
				).path(
					"/o/ai-hub/v1.0/provisioning"
				).build(
				).toUri());

			if (_log.isInfoEnabled()) {
				_log.info(
					"AI Hub provisioned " +
						jsonObject.optString("accountEntryName"));
			}

			return new JSONObject(response);
		}
		catch (WebClientResponseException webClientResponseException) {
			_log.error(
				"Unable to provision AI Hub" +
					webClientResponseException.getResponseBodyAsString());

			return null;
		}
	}

	public void purchaseQuotaPrepaidBlock(
		long accountEntryId, String aiHubRegion, JSONObject jsonObject) {

		String homePageURL = _getHomePageURL(aiHubRegion);

		String authorization =
			_liferayOAuth2AccessTokenManager.getAuthorization(
				_getExternalReferenceCode(aiHubRegion));

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Purchasing AI Hub prepaid block ", jsonObject,
					" for account ", accountEntryId, " in region ",
					_getAIHubRegionName(aiHubRegion), " at ", homePageURL));
		}

		String response = post(
			authorization, jsonObject.toString(),
			UriComponentsBuilder.fromUriString(
				homePageURL
			).path(
				"/o/ai-hub-pricing/v1.0/accounts/" + accountEntryId +
					"/quota-blocks/purchase"
			).build(
			).toUri());

		if (response == null) {
			throw new IllegalStateException(
				StringBundler.concat(
					"Unable to purchase AI Hub prepaid block ", jsonObject,
					" for account ", accountEntryId));
		}

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"AI Hub prepaid block ", jsonObject, " for account ",
					accountEntryId, " returned ", response));
		}
	}

	public JSONObject putAIHubEnvironment(
		String aiHubRegion, String externalReferenceCode,
		JSONObject jsonObject) {

		jsonObject.put(
			"aiHubURL", _getHomePageURL(aiHubRegion)
		).put(
			"region", _getAIHubRegionName(aiHubRegion)
		);

		try {
			return new JSONObject(
				put(
					getAuthorization(), jsonObject.toString(),
					UriComponentsBuilder.fromPath(
						"/o/c/environments/by-external-reference-code" +
							"/{externalReferenceCode}"
					).buildAndExpand(
						externalReferenceCode
					).toUri()));
		}
		catch (Exception exception) {
			_log.error(
				"Unable to put AI Hub environment " + externalReferenceCode,
				exception);

			return null;
		}
	}

	@Override
	protected ExchangeFilterFunction getWebClientExchangeFilterFunction() {
		ExchangeFilterFunction exchangeFilterFunction =
			HTTPTimeoutUtil.getExchangeFilterFunction();

		return exchangeFilterFunction.andThen(
			(clientRequest, exchangeFunction) -> exchangeFunction.exchange(
				clientRequest
			).retryWhen(
				Retry.fixedDelay(
					_RETRY_MAX_ATTEMPTS, Duration.ofSeconds(5)
				).doBeforeRetry(
					retrySignal -> {
						if (_log.isInfoEnabled()) {
							_log.info(
								StringBundler.concat(
									"Retrying ", clientRequest.url(),
									" (attempt ",
									retrySignal.totalRetries() + 1, "/",
									_RETRY_MAX_ATTEMPTS, ")"));
						}
					}
				)
			));
	}

	private String _getAIHubRegionName(String aiHubRegion) {
		if (Validator.isNull(aiHubRegion)) {
			return EnvironmentConstants.AI_HUB_REGION_US;
		}

		return aiHubRegion;
	}

	private String _getExternalReferenceCode(String aiHubRegion) {
		String aiHubRegionName = _getAIHubRegionName(aiHubRegion);

		if (aiHubRegionName.equals(EnvironmentConstants.AI_HUB_REGION_EU)) {
			return _EXTERNAL_REFERENCE_CODE_EU;
		}

		if (aiHubRegionName.equals(EnvironmentConstants.AI_HUB_REGION_US)) {
			return _EXTERNAL_REFERENCE_CODE_US;
		}

		throw new IllegalArgumentException(
			"Unsupported AI Hub region " + aiHubRegion);
	}

	private String _getHomePageURL(String aiHubRegion) {
		String aiHubRegionName = _getAIHubRegionName(aiHubRegion);

		if (!aiHubRegionName.equals(EnvironmentConstants.AI_HUB_REGION_EU) &&
			!aiHubRegionName.equals(EnvironmentConstants.AI_HUB_REGION_US)) {

			throw new IllegalArgumentException(
				"Unsupported AI Hub region " + aiHubRegion);
		}

		String homePageURL = _externalAIHubUSHomePageURL;

		if (aiHubRegionName.equals(EnvironmentConstants.AI_HUB_REGION_EU)) {
			homePageURL = _externalAIHubEUHomePageURL;
		}

		// An empty home page URL makes the web client call the One DXP, so
		// fail before any request is sent

		if (Validator.isNull(homePageURL)) {
			throw new IllegalStateException(
				"No AI Hub home page URL is configured for region " +
					aiHubRegionName);
		}

		return homePageURL;
	}

	private String _getScreenName(String emailAddress) {
		int index = emailAddress.indexOf('@');

		if (index > 0) {
			emailAddress = emailAddress.substring(0, index);
		}

		return _screenNamePattern.matcher(
			emailAddress
		).replaceAll(
			"-"
		);
	}

	private JSONObject _patchProvisioning(
		String aiHubRegion, String externalReferenceCode,
		JSONObject jsonObject) {

		String homePageURL = _getHomePageURL(aiHubRegion);

		String authorization =
			_liferayOAuth2AccessTokenManager.getAuthorization(
				_getExternalReferenceCode(aiHubRegion));

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Updating AI Hub account with external reference code ",
					externalReferenceCode, " in region ",
					_getAIHubRegionName(aiHubRegion), " at ", homePageURL));
		}

		String response = patch(
			authorization, jsonObject.toString(),
			UriComponentsBuilder.fromUriString(
				homePageURL
			).path(
				"/o/ai-hub/v1.0/provisioning/by-external-reference-code" +
					"/{externalReferenceCode}"
			).buildAndExpand(
				externalReferenceCode
			).toUri());

		if (_log.isInfoEnabled()) {
			_log.info(
				"Updated AI Hub account with external reference code " +
					externalReferenceCode);
		}

		if (Validator.isNull(response)) {
			return new JSONObject();
		}

		return new JSONObject(response);
	}

	private static final String _EXTERNAL_REFERENCE_CODE_EU =
		"external-ai-hub-eu";

	private static final String _EXTERNAL_REFERENCE_CODE_US =
		"external-ai-hub-us";

	private static final long _RETRY_MAX_ATTEMPTS = 3;

	private static final Log _log = LogFactory.getLog(AIHubService.class);

	private static final Pattern _identityProviderNamePattern = Pattern.compile(
		"[^A-Za-z0-9]");
	private static final Pattern _screenNamePattern = Pattern.compile(
		"[^A-Za-z0-9._-]");

	@Value("${external.ai.hub.eu.oauth2.headless.server.home.page.url:}")
	private String _externalAIHubEUHomePageURL;

	@Value("${external.ai.hub.us.oauth2.headless.server.home.page.url:}")
	private String _externalAIHubUSHomePageURL;

	@Autowired
	private LiferayOAuth2AccessTokenManager _liferayOAuth2AccessTokenManager;

}