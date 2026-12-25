/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.AgentCallResult;
import com.liferay.one.util.StubAgentUtil;

import io.netty.channel.ConnectTimeoutException;
import io.netty.handler.timeout.ReadTimeoutException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;

import java.nio.charset.StandardCharsets;

import java.time.Duration;
import java.time.Instant;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.reactive.ClientHttpRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import reactor.core.publisher.Mono;

import reactor.netty.http.client.HttpClientRequest;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-AIHUBCELLSERVICE] AIHubCellService")
public class AIHubCellServiceTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(_testService, "_agentERC", "TEST_AGENT");
		ReflectionTestUtils.setField(_testService, "_cellURL", "");
		ReflectionTestUtils.setField(_testService, "_stub", false);
		ReflectionTestUtils.setField(_testService, "_timeoutSeconds", 150L);
	}

	@Test
	public void testGetWebClientExchangeFilterFunctionDoesNotRetry() {
		AtomicInteger attempts = new AtomicInteger();

		Mono<ClientResponse> mono = _filter(
			new AtomicReference<>(),
			clientRequest -> Mono.defer(
				() -> {
					attempts.incrementAndGet();

					return Mono.error(new IllegalStateException());
				}),
			"https://cell.example.com/o/ai-hub/v1.0/agent-instances");

		Assertions.assertThrows(IllegalStateException.class, mono::block);

		Assertions.assertEquals(1, attempts.get());
	}

	@Test
	public void testGetWebClientExchangeFilterFunctionSetsTheResponseTimeouts() {
		Assertions.assertEquals(
			Duration.ofSeconds(20),
			_getResponseTimeout("/o/ai-hub-cell/v1.0/authorization-tokens"));
		Assertions.assertEquals(
			Duration.ofSeconds(150),
			_getResponseTimeout(
				"https://cell.example.com/o/ai-hub/v1.0/agent-instances"));

		ReflectionTestUtils.setField(_testService, "_timeoutSeconds", 30L);

		Assertions.assertEquals(
			Duration.ofSeconds(20),
			_getResponseTimeout("/o/ai-hub-cell/v1.0/authorization-tokens"));
		Assertions.assertEquals(
			Duration.ofSeconds(30),
			_getResponseTimeout(
				"https://cell.example.com/o/ai-hub/v1.0/agent-instances"));

		ReflectionTestUtils.setField(_testService, "_timeoutSeconds", 0L);

		Assertions.assertEquals(
			Duration.ofSeconds(150),
			_getResponseTimeout(
				"https://cell.example.com/o/ai-hub/v1.0/agent-instances"));
	}

	@Test
	public void testRunAgentCallsTheTokenRouteAndThenTheAgentRoute() {
		_testService.responses.add(_createTokensJSON("access-1", "user-1"));
		_testService.responses.add("{\"output\": \"The answer\"}");

		AgentCallResult agentCallResult = _testService.runAgent(
			_createContext("My request"), _createJwt("user-jwt"));

		Assertions.assertEquals("The answer", agentCallResult.getOutput());
		Assertions.assertFalse(agentCallResult.isUnavailable());

		Assertions.assertEquals(
			List.of(
				"POST /o/ai-hub-cell/v1.0/authorization-tokens",
				"POST /o/ai-hub/v1.0/agent-instances"),
			_testService.requests);

		URI tokensURI = _testService.uris.get(0);

		Assertions.assertNull(tokensURI.getHost());

		Assertions.assertEquals("", _testService.bodies.get(0));

		Map<String, String> tokensHeaders = _testService.headers.get(0);

		Assertions.assertEquals(
			"Bearer user-jwt", tokensHeaders.get(HttpHeaders.AUTHORIZATION));
		Assertions.assertFalse(
			tokensHeaders.containsKey("Liferay-AI-Hub-Cell-On-Behalf-Of"));

		URI agentURI = _testService.uris.get(1);

		Assertions.assertEquals(
			"https://cell.example.com/o/ai-hub/v1.0/agent-instances",
			agentURI.toString());

		Map<String, String> agentHeaders = _testService.headers.get(1);

		Assertions.assertEquals(
			"Bearer access-1", agentHeaders.get(HttpHeaders.AUTHORIZATION));
		Assertions.assertEquals(
			"application/json", agentHeaders.get(HttpHeaders.CONTENT_TYPE));
		Assertions.assertEquals(
			"user-1", agentHeaders.get("Liferay-AI-Hub-Cell-On-Behalf-Of"));

		JSONObject bodyJSONObject = new JSONObject(_testService.bodies.get(1));

		Assertions.assertEquals(
			"TEST_AGENT",
			bodyJSONObject.get("agentDefinitionExternalReferenceCode"));
		Assertions.assertEquals(false, bodyJSONObject.get("asynchronous"));
		Assertions.assertEquals(
			"My request",
			bodyJSONObject.getJSONObject(
				"context"
			).get(
				"request"
			));
	}

	@Test
	public void testRunAgentGivesACodeForAFailedAgentCallAndDoesNotRetry() {
		_assertStatuses(true);
	}

	@Test
	public void testRunAgentGivesACodeForAFailedTokenCallAndDoesNotRetry() {
		_assertStatuses(false);
	}

	@Test
	public void testRunAgentIsNotConfiguredWithAnInvalidCellURL() {
		_assertInvalidCellURL("/relative/path");
		_assertInvalidCellURL("ftp://mock.example.com");
		_assertInvalidCellURL("http://[bad");
		_assertInvalidCellURL("mock.example.com");
	}

	@Test
	public void testRunAgentIsUnavailableWhenTheAnswerIsNotJSON() {
		_testService.responses.add("<html>Bad gateway</html>");

		_assertUnavailable(_runAgent(), 1, AgentCallResult.ERROR_CODE_SERVER);

		_testService.requests.clear();
		_testService.responses.clear();

		_testService.responses.add(_createTokensJSON());
		_testService.responses.add("<html>Bad gateway</html>");

		_assertUnavailable(_runAgent(), 2, AgentCallResult.ERROR_CODE_SERVER);
	}

	@Test
	public void testRunAgentIsUnavailableWithoutAnAccessTokenOrAServiceURL() {
		_assertRefusedTokensResponse("");
		_assertRefusedTokensResponse(
			"{\"accessToken\": \"\", \"serviceURL\": " +
				"\"https://cell.example.com\"}");
		_assertRefusedTokensResponse("{\"accessToken\": \"access-1\"}");
		_assertRefusedTokensResponse(
			"{\"serviceURL\": \"https://cell.example.com\"}");
		_assertRefusedTokensResponse("{}");
	}

	@Test
	public void testRunAgentIsUnavailableWithoutAnAgent() {
		ReflectionTestUtils.setField(_testService, "_agentERC", " ");

		_assertUnavailable(
			_runAgent(), 0, AgentCallResult.ERROR_CODE_NOT_CONFIGURED);

		ReflectionTestUtils.setField(_testService, "_agentERC", null);

		_assertUnavailable(
			_runAgent(), 0, AgentCallResult.ERROR_CODE_NOT_CONFIGURED);
	}

	@Test
	public void testRunAgentIsUnavailableWithoutTheTokenOfTheUser() {
		_assertUnavailable(
			_testService.runAgent(
				_createContext(String.valueOf(UUID.randomUUID())), null),
			0, AgentCallResult.ERROR_CODE_UNAUTHORIZED);

		_assertUnavailable(
			_testService.runAgent(
				_createContext(String.valueOf(UUID.randomUUID())),
				_createBlankJwt()),
			0, AgentCallResult.ERROR_CODE_UNAUTHORIZED);

		ReflectionTestUtils.setField(_testService, "_stub", true);

		_assertUnavailable(
			_testService.runAgent(
				_createContext(String.valueOf(UUID.randomUUID())), null),
			0, AgentCallResult.ERROR_CODE_UNAUTHORIZED);
	}

	@Test
	public void testRunAgentMakesNoCallInStubMode() {
		ReflectionTestUtils.setField(_testService, "_stub", true);

		AgentCallResult agentCallResult = _testService.runAgent(
			_createContext("It broke"),
			_createJwt(String.valueOf(UUID.randomUUID())));

		Assertions.assertEquals(
			StubAgentUtil.getOutput(_createContext("It broke")),
			agentCallResult.getOutput());
		Assertions.assertFalse(agentCallResult.isUnavailable());

		Assertions.assertEquals(List.of(), _testService.requests);
	}

	@Test
	public void testRunAgentMapsATimeoutAndTheOtherFailuresToACode() {
		_assertFailure(
			AgentCallResult.ERROR_CODE_NETWORK,
			_createWebClientRequestException(new ConnectException()));
		_assertFailure(
			AgentCallResult.ERROR_CODE_NETWORK,
			new IllegalStateException(String.valueOf(UUID.randomUUID())));
		_assertFailure(
			AgentCallResult.ERROR_CODE_TIMEOUT,
			_createWebClientRequestException(ReadTimeoutException.INSTANCE));
		_assertFailure(
			AgentCallResult.ERROR_CODE_TIMEOUT,
			_createWebClientRequestException(
				new ConnectTimeoutException(
					String.valueOf(UUID.randomUUID()))));
		_assertFailure(
			AgentCallResult.ERROR_CODE_TIMEOUT,
			_createWebClientRequestException(new SocketTimeoutException()));
		_assertFailure(
			AgentCallResult.ERROR_CODE_TIMEOUT,
			new RuntimeException(new RuntimeException(new TimeoutException())));
	}

	@Test
	public void testRunAgentReadsTheOutputAsText() {
		_assertOutput("", "");
		_assertOutput("", "{\"output\": \"\"}");
		_assertOutput("", "{\"output\": null}");
		_assertOutput("", "{}");
		_assertOutput("12", "{\"output\": 12}");
		_assertOutput("[1,\"two\"]", "{\"output\": [1, \"two\"]}");
		_assertOutput("{\"a\":1}", "{\"output\": {\"a\": 1}}");
	}

	@Test
	public void testRunAgentRefusesAServiceURLThatIsNotAWebAddress() {
		_assertRefusedServiceURL("//cell.example.com");
		_assertRefusedServiceURL("/o/relative");
		_assertRefusedServiceURL("file:///etc/passwd");
		_assertRefusedServiceURL("ftp://cell.example.com");
		_assertRefusedServiceURL("https://");
		_assertRefusedServiceURL("javascript:alert(1)");
		_assertRefusedServiceURL("not a url");
	}

	@Test
	public void testRunAgentRemovesTheSlashesAtTheEndOfTheServiceURL() {
		_testService.responses.add(
			new JSONObject(
			).put(
				"accessToken", String.valueOf(UUID.randomUUID())
			).put(
				"serviceURL", " http://cell.example.com:8080/base// "
			).toString());
		_testService.responses.add("{}");

		AgentCallResult agentCallResult = _runAgent();

		Assertions.assertFalse(agentCallResult.isUnavailable());

		URI uri = _testService.uris.get(1);

		Assertions.assertEquals(
			"http://cell.example.com:8080/base/o/ai-hub/v1.0/agent-instances",
			uri.toString());
	}

	@Test
	public void testRunAgentSendsAnEmptyContextWithoutOne() {
		_testService.responses.add(_createTokensJSON());
		_testService.responses.add("{}");

		AgentCallResult agentCallResult = _testService.runAgent(
			null, _createJwt(String.valueOf(UUID.randomUUID())));

		Assertions.assertFalse(agentCallResult.isUnavailable());

		Assertions.assertEquals(
			0,
			new JSONObject(
				_testService.bodies.get(1)
			).getJSONObject(
				"context"
			).length());
	}

	@Test
	public void testRunAgentSendsNoOnBehalfOfHeaderWithoutAUserToken() {
		_testService.responses.add(
			"{\"accessToken\": \"" + String.valueOf(UUID.randomUUID()) +
				"\", \"serviceURL\": \"https://cell.example.com\"}");
		_testService.responses.add("{}");

		AgentCallResult agentCallResult = _runAgent();

		Assertions.assertFalse(agentCallResult.isUnavailable());

		Map<String, String> headers = _testService.headers.get(1);

		Assertions.assertFalse(
			headers.containsKey("Liferay-AI-Hub-Cell-On-Behalf-Of"));
	}

	@Test
	public void testRunAgentUsesTheAgentOfTheProperty() {
		ReflectionTestUtils.setField(_testService, "_agentERC", "OTHER_AGENT");

		_testService.responses.add(_createTokensJSON());
		_testService.responses.add("{}");

		AgentCallResult agentCallResult = _runAgent();

		Assertions.assertFalse(agentCallResult.isUnavailable());

		Assertions.assertEquals(
			"OTHER_AGENT",
			new JSONObject(
				_testService.bodies.get(1)
			).get(
				"agentDefinitionExternalReferenceCode"
			));
	}

	@Test
	public void testRunAgentUsesTheCellURLOfTheProperty() {
		ReflectionTestUtils.setField(
			_testService, "_cellURL", " https://mock.example.com:9443/cell// ");

		_testService.responses.add(_createTokensJSON());
		_testService.responses.add("{}");

		AgentCallResult agentCallResult = _runAgent();

		Assertions.assertFalse(agentCallResult.isUnavailable());

		String cellURL = "https://mock.example.com:9443/cell";
		URI uri = _testService.uris.get(0);

		Assertions.assertEquals(
			cellURL + "/o/ai-hub-cell/v1.0/authorization-tokens",
			uri.toString());
	}

	private void _assertFailure(String errorCode, Exception exception) {
		_testService.requests.clear();
		_testService.responses.clear();

		_testService.responses.add(exception);

		_assertUnavailable(_runAgent(), 1, errorCode);
	}

	private void _assertInvalidCellURL(String cellURL) {
		ReflectionTestUtils.setField(_testService, "_cellURL", cellURL);

		_assertUnavailable(
			_runAgent(), 0, AgentCallResult.ERROR_CODE_NOT_CONFIGURED);
	}

	private void _assertOutput(String output, String response) {
		_testService.responses.add(_createTokensJSON());
		_testService.responses.add(response);

		AgentCallResult agentCallResult = _runAgent();

		Assertions.assertEquals(output, agentCallResult.getOutput());
		Assertions.assertFalse(agentCallResult.isUnavailable());
	}

	private void _assertRefusedServiceURL(String serviceURL) {
		_assertRefusedTokensResponse(
			new JSONObject(
			).put(
				"accessToken", String.valueOf(UUID.randomUUID())
			).put(
				"serviceURL", serviceURL
			).put(
				"userToken", String.valueOf(UUID.randomUUID())
			).toString());
	}

	private void _assertRefusedTokensResponse(String response) {
		_testService.requests.clear();
		_testService.responses.clear();

		_testService.responses.add(response);

		_assertUnavailable(_runAgent(), 1, AgentCallResult.ERROR_CODE_SERVER);
	}

	private void _assertStatus(
		boolean agentCall, String errorCode, int statusCode) {

		_testService.requests.clear();
		_testService.responses.clear();

		int calls = 1;

		if (agentCall) {
			_testService.responses.add(_createTokensJSON());

			calls = 2;
		}

		String body = String.valueOf(UUID.randomUUID());

		_testService.responses.add(
			new WebClientResponseException(
				statusCode, String.valueOf(UUID.randomUUID()), null,
				body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

		_assertUnavailable(_runAgent(), calls, errorCode);
	}

	private void _assertStatuses(boolean agentCall) {
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_RATE_LIMITED, 429);
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_SERVER, 404);
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_SERVER, 500);
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_SERVER, 502);
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_TIMEOUT, 408);
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_TIMEOUT, 504);
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_UNAUTHORIZED, 401);
		_assertStatus(agentCall, AgentCallResult.ERROR_CODE_UNAUTHORIZED, 403);
	}

	private void _assertUnavailable(
		AgentCallResult agentCallResult, int calls, String errorCode) {

		Assertions.assertEquals(errorCode, agentCallResult.getErrorCode());
		Assertions.assertEquals("", agentCallResult.getOutput());
		Assertions.assertTrue(agentCallResult.isUnavailable());

		Assertions.assertEquals(calls, _testService.requests.size());
	}

	private Jwt _createBlankJwt() {
		Jwt jwt = Mockito.mock(Jwt.class);

		Mockito.when(
			jwt.getTokenValue()
		).thenReturn(
			" "
		);

		return jwt;
	}

	private Map<String, String> _createContext(String request) {
		Map<String, String> context = new HashMap<>();

		context.put("request", request);

		return context;
	}

	private Jwt _createJwt(String tokenValue) {
		return Jwt.withTokenValue(
			tokenValue
		).claim(
			"sub", String.valueOf(UUID.randomUUID())
		).header(
			"alg", "none"
		).issuedAt(
			Instant.now()
		).build();
	}

	private String _createTokensJSON() {
		return _createTokensJSON(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));
	}

	private String _createTokensJSON(String accessToken, String userToken) {
		return new JSONObject(
		).put(
			"accessToken", accessToken
		).put(
			"serviceURL", "https://cell.example.com"
		).put(
			"userToken", userToken
		).toString();
	}

	private WebClientRequestException _createWebClientRequestException(
		Throwable throwable) {

		return new WebClientRequestException(
			throwable, HttpMethod.POST, URI.create("https://cell.example.com"),
			new HttpHeaders());
	}

	private Mono<ClientResponse> _filter(
		AtomicReference<ClientRequest> clientRequestAtomicReference,
		Function<ClientRequest, Mono<ClientResponse>> function, String url) {

		ExchangeFilterFunction exchangeFilterFunction =
			_testService.getWebClientExchangeFilterFunction();

		return exchangeFilterFunction.filter(
			ClientRequest.create(
				HttpMethod.POST, URI.create(url)
			).build(),
			clientRequest -> {
				clientRequestAtomicReference.set(clientRequest);

				return function.apply(clientRequest);
			});
	}

	private Duration _getResponseTimeout(String url) {
		ClientResponse clientResponse = Mockito.mock(ClientResponse.class);

		Mockito.when(
			clientResponse.statusCode()
		).thenReturn(
			HttpStatus.OK
		);

		AtomicReference<ClientRequest> clientRequestAtomicReference =
			new AtomicReference<>();

		_filter(
			clientRequestAtomicReference,
			clientRequest -> Mono.just(clientResponse), url
		).block();

		ClientHttpRequest clientHttpRequest = Mockito.mock(
			ClientHttpRequest.class);

		HttpClientRequest httpClientRequest = Mockito.mock(
			HttpClientRequest.class);

		Mockito.when(
			clientHttpRequest.getCookies()
		).thenReturn(
			new LinkedMultiValueMap<>()
		);

		Mockito.when(
			clientHttpRequest.getHeaders()
		).thenReturn(
			new HttpHeaders()
		);

		Mockito.when(
			clientHttpRequest.getNativeRequest()
		).thenReturn(
			httpClientRequest
		);

		Mockito.when(
			clientHttpRequest.setComplete()
		).thenReturn(
			Mono.empty()
		);

		ClientRequest clientRequest = clientRequestAtomicReference.get();

		clientRequest.writeTo(
			clientHttpRequest, ExchangeStrategies.withDefaults()
		).block();

		ArgumentCaptor<Duration> durationArgumentCaptor =
			ArgumentCaptor.forClass(Duration.class);

		Mockito.verify(
			httpClientRequest
		).responseTimeout(
			durationArgumentCaptor.capture()
		);

		return durationArgumentCaptor.getValue();
	}

	private AgentCallResult _runAgent() {
		return _testService.runAgent(
			_createContext(String.valueOf(UUID.randomUUID())),
			_createJwt(String.valueOf(UUID.randomUUID())));
	}

	private final TestService _testService = new TestService();

	private static class TestService extends AIHubCellService {

		public final List<String> bodies = new ArrayList<>();
		public final List<Map<String, String>> headers = new ArrayList<>();
		public final List<String> requests = new ArrayList<>();
		public final Deque<Object> responses = new ArrayDeque<>();
		public final List<URI> uris = new ArrayList<>();

		@Override
		protected String post(
			String body, Map<String, String> headers, URI uri) {

			bodies.add(body);
			this.headers.add(headers);
			uris.add(uri);
			requests.add("POST " + uri.getPath());

			Object response = responses.poll();

			if (response instanceof RuntimeException) {
				throw (RuntimeException)response;
			}

			if (response == null) {
				return "{}";
			}

			return (String)response;
		}

	}

}