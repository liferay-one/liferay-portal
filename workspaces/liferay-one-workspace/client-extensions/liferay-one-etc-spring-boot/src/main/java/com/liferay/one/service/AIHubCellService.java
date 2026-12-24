/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.AgentCallResult;
import com.liferay.one.util.StubAgentUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import io.netty.channel.ConnectTimeoutException;
import io.netty.handler.timeout.ReadTimeoutException;

import java.net.SocketTimeoutException;
import java.net.URI;

import java.time.Duration;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONException;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import reactor.core.publisher.Mono;

import reactor.netty.http.client.HttpClientRequest;

/**
 * @author Ibai Ruiz
 */
@Component
public class AIHubCellService extends OneBaseService {

	public AgentCallResult runAgent(Map<String, String> context, Jwt jwt) {
		if ((jwt == null) || Validator.isNull(jwt.getTokenValue())) {
			return AgentCallResult.createUnavailableAgentCallResult(
				AgentCallResult.ERROR_CODE_UNAUTHORIZED);
		}

		if (Validator.isNull(_agentERC)) {
			return AgentCallResult.createUnavailableAgentCallResult(
				AgentCallResult.ERROR_CODE_NOT_CONFIGURED);
		}

		if (_stub) {
			return AgentCallResult.createCompletedAgentCallResult(
				StubAgentUtil.getOutput(context));
		}

		String cellURL = _removeTrailingSlashes(StringUtil.trim(_cellURL));

		if (!cellURL.isEmpty() && !_isWebURL(cellURL)) {
			return _logUnavailable(
				AgentCallResult.ERROR_CODE_NOT_CONFIGURED,
				"a Cell URL that is not a web address");
		}

		try {
			long startTime = System.currentTimeMillis();

			String tokensResponse = _post(
				"Bearer " + jwt.getTokenValue(), StringPool.BLANK,
				_getURI(cellURL, "/o/ai-hub-cell/v1.0/authorization-tokens"),
				null);

			JSONObject tokensJSONObject = new JSONObject(
				Validator.isNull(tokensResponse) ? "{}" : tokensResponse);

			String accessToken = tokensJSONObject.optString(
				"accessToken", StringPool.BLANK);
			String serviceURL = _removeTrailingSlashes(
				StringUtil.trim(
					tokensJSONObject.optString(
						"serviceURL", StringPool.BLANK)));

			if (Validator.isNull(accessToken) || !_isWebURL(serviceURL)) {
				_log.warn(
					"The AI Hub Cell tokens have no access token or service " +
						"URL");

				return AgentCallResult.createUnavailableAgentCallResult(
					AgentCallResult.ERROR_CODE_SERVER);
			}

			String response = _post(
				"Bearer " + accessToken,
				new JSONObject(
				).put(
					"agentDefinitionExternalReferenceCode", _agentERC
				).put(
					"asynchronous", false
				).put(
					"context",
					new JSONObject(
						(context == null) ? new HashMap<String, String>() :
							context)
				).toString(),
				_getURI(serviceURL, _AGENT_PATH),
				tokensJSONObject.optString("userToken", StringPool.BLANK));

			if (_log.isInfoEnabled()) {
				_log.info(
					StringBundler.concat(
						"AI Hub agent ", _agentERC, " answered in ",
						System.currentTimeMillis() - startTime, " ms"));
			}

			return AgentCallResult.createCompletedAgentCallResult(
				_getOutput(response));
		}
		catch (WebClientResponseException webClientResponseException) {
			HttpStatusCode httpStatusCode =
				webClientResponseException.getStatusCode();

			return _logUnavailable(
				_getErrorCode(httpStatusCode.value()),
				"status " + httpStatusCode);
		}
		catch (JSONException jsonException) {
			if (_log.isDebugEnabled()) {
				_log.debug("The AI Hub Cell answer is not JSON", jsonException);
			}

			return _logUnavailable(
				AgentCallResult.ERROR_CODE_SERVER,
				"an answer that is not JSON");
		}
		catch (Exception exception) {
			Class<?> exceptionClass = exception.getClass();

			if (_isTimeout(exception)) {
				return _logUnavailable(
					AgentCallResult.ERROR_CODE_TIMEOUT,
					exceptionClass.getSimpleName());
			}

			return _logUnavailable(
				AgentCallResult.ERROR_CODE_NETWORK,
				exceptionClass.getSimpleName());
		}
	}

	@Override
	protected ExchangeFilterFunction getWebClientExchangeFilterFunction() {
		ExchangeFilterFunction exchangeFilterFunction =
			super.getWebClientExchangeFilterFunction();

		return exchangeFilterFunction.andThen(
			ExchangeFilterFunction.ofRequestProcessor(
				clientRequest -> Mono.just(
					ClientRequest.from(
						clientRequest
					).httpRequest(
						clientHttpRequest -> {
							Object nativeRequest =
								clientHttpRequest.getNativeRequest();

							if (nativeRequest instanceof
									HttpClientRequest httpClientRequest) {

								httpClientRequest.responseTimeout(
									_getResponseTimeout(clientRequest.url()));
							}
						}
					).build())));
	}

	private String _getErrorCode(int statusCode) {
		if ((statusCode == 401) || (statusCode == 403)) {
			return AgentCallResult.ERROR_CODE_UNAUTHORIZED;
		}

		if (statusCode == 429) {
			return AgentCallResult.ERROR_CODE_RATE_LIMITED;
		}

		if ((statusCode == 408) || (statusCode == 504)) {
			return AgentCallResult.ERROR_CODE_TIMEOUT;
		}

		return AgentCallResult.ERROR_CODE_SERVER;
	}

	private String _getOutput(String response) {
		if (Validator.isNull(response)) {
			return StringPool.BLANK;
		}

		Object output = new JSONObject(
			response
		).opt(
			"output"
		);

		if (JSONObject.NULL.equals(output)) {
			return StringPool.BLANK;
		}

		return output.toString();
	}

	private Duration _getResponseTimeout(URI uri) {
		String path = uri.getPath();

		if ((path != null) && path.endsWith(_AGENT_PATH)) {
			if (_timeoutSeconds > 0) {
				return Duration.ofSeconds(_timeoutSeconds);
			}

			return Duration.ofSeconds(150);
		}

		return Duration.ofSeconds(20);
	}

	private URI _getURI(String baseURL, String path) {
		if (baseURL.isEmpty()) {
			UriComponents uriComponents = UriComponentsBuilder.fromPath(
				path
			).build();

			return uriComponents.toUri();
		}

		UriComponents uriComponents = UriComponentsBuilder.fromUriString(
			baseURL
		).path(
			path
		).build();

		return uriComponents.toUri();
	}

	private boolean _isTimeout(Throwable throwable) {
		for (int i = 0; (throwable != null) && (i < 10); i++) {
			if (throwable instanceof ConnectTimeoutException ||
				throwable instanceof ReadTimeoutException ||
				throwable instanceof SocketTimeoutException ||
				throwable instanceof TimeoutException) {

				return true;
			}

			throwable = throwable.getCause();
		}

		return false;
	}

	private boolean _isWebURL(String url) {
		try {
			URI uri = URI.create(url);

			if (Validator.isNull(uri.getHost())) {
				return false;
			}

			String scheme = uri.getScheme();

			if (Objects.equals(scheme, "http") ||
				Objects.equals(scheme, "https")) {

				return true;
			}

			return false;
		}
		catch (IllegalArgumentException illegalArgumentException) {
			if (_log.isDebugEnabled()) {
				_log.debug("Unable to parse the URL", illegalArgumentException);
			}

			return false;
		}
	}

	private AgentCallResult _logUnavailable(String errorCode, String reason) {
		_log.warn(
			StringBundler.concat(
				"Unable to run the AI Hub agent (", errorCode, "): ", reason));

		return AgentCallResult.createUnavailableAgentCallResult(errorCode);
	}

	private String _post(
		String authorization, String body, URI uri, String userToken) {

		Map<String, String> headers = new HashMap<>();

		headers.put(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
		headers.put(HttpHeaders.AUTHORIZATION, authorization);
		headers.put(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

		if (Validator.isNotNull(userToken)) {
			headers.put("Liferay-AI-Hub-Cell-On-Behalf-Of", userToken);
		}

		return post(body, headers, uri);
	}

	private String _removeTrailingSlashes(String url) {
		Matcher matcher = _trailingSlashesPattern.matcher(url);

		return matcher.replaceFirst(StringPool.BLANK);
	}

	private static final String _AGENT_PATH = "/o/ai-hub/v1.0/agent-instances";

	private static final Log _log = LogFactory.getLog(AIHubCellService.class);

	private static final Pattern _trailingSlashesPattern = Pattern.compile(
		"/+$");

	@Value("${liferay.one.ticket.wizard.analysis.agent.erc:}")
	private String _agentERC;

	@Value("${liferay.one.ai.hub.cell.url:}")
	private String _cellURL;

	@Value("${liferay.one.ai.hub.cell.stub:false}")
	private boolean _stub;

	@Value("${liferay.one.ticket.wizard.analysis.timeout.seconds:150}")
	private long _timeoutSeconds;

}