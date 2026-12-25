/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.service.TicketAnalysisService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.util.AgentAPIKeyValidator;

import java.util.UUID;

import org.json.JSONObject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mockito;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.test.web.servlet.result.StatusResultMatchers;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName(
	"[CLS-TICKETWIZARDRESPONSESTATUSHANDLER] TicketWizardResponseStatusHandler"
)
@ExtendWith(OutputCaptureExtension.class)
public class TicketWizardResponseStatusHandlerTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_agentAPIKeyValidator, "_apiKey",
			String.valueOf(UUID.randomUUID()));

		ReflectionTestUtils.setField(
			_ticketWizardAgentRestController, "_agentAPIKeyValidator",
			_agentAPIKeyValidator);
		ReflectionTestUtils.setField(
			_ticketWizardAgentRestController, "_ticketAnalysisService",
			_ticketAnalysisService);

		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", true);
		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_userAccountService",
			_userAccountService);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(_emailAddress);

		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);

		SecurityContext securityContext = SecurityContextHolder.getContext();

		securityContext.setAuthentication(
			new TestingAuthenticationToken(
				_jwt, String.valueOf(UUID.randomUUID())));

		_mockMvc = MockMvcBuilders.standaloneSetup(
			_ticketWizardAgentRestController, _ticketWizardRestController
		).setCustomArgumentResolvers(
			new AuthenticationPrincipalArgumentResolver()
		).build();
	}

	@AfterEach
	public void tearDown() {
		SecurityContextHolder.clearContext();
	}

	@Test
	public void testHandle(CapturedOutput capturedOutput) throws Exception {
		_assertHandleWhenTheSwitchIsOff(capturedOutput);
		_assertHandleAnAgentBodyOfMoreThanTwoMegabytes(capturedOutput);
		_assertHandleAnAgentServerError(capturedOutput);
	}

	@Test
	public void testHandleExceptionAnswersAsTheBaseController() {
		_assertHandleException(HttpStatus.BAD_GATEWAY);
		_assertHandleException(HttpStatus.BAD_REQUEST);
		_assertHandleException(HttpStatus.NOT_FOUND);
		_assertHandleException(HttpStatus.TOO_MANY_REQUESTS);
	}

	private void _assertError(CapturedOutput capturedOutput, String reason) {
		String output = capturedOutput.getAll();

		Assertions.assertTrue(output.contains("ERROR"));
		Assertions.assertTrue(output.contains("ResponseStatusException: 502"));
		Assertions.assertTrue(output.contains("\tat "));
		Assertions.assertTrue(output.contains(reason));
	}

	private void _assertHandleAnAgentBodyOfMoreThanTwoMegabytes(
			CapturedOutput capturedOutput)
		throws Exception {

		StatusResultMatchers statusResultMatchers =
			MockMvcResultMatchers.status();

		MvcResult mvcResult = _mockMvc.perform(
			MockMvcRequestBuilders.post(
				"/agent/matches"
			).content(
				new byte[(2 * 1024 * 1024) + 1]
			)
		).andExpect(
			statusResultMatchers.isPayloadTooLarge()
		).andReturn();

		MockHttpServletResponse mockHttpServletResponse =
			mvcResult.getResponse();

		JSONObject jsonObject = new JSONObject(
			mockHttpServletResponse.getContentAsString());

		Assertions.assertEquals(
			"BODY_TOO_LARGE", jsonObject.getString("detail"));
		Assertions.assertEquals(413, jsonObject.getInt("status"));

		_assertWarning(capturedOutput, "413: BODY_TOO_LARGE");
	}

	private void _assertHandleAnAgentServerError(CapturedOutput capturedOutput)
		throws Exception {

		Mockito.when(
			_ticketAnalysisService.onMatches(
				Mockito.anyList(), Mockito.anyString())
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "AGENT_UNAVAILABLE")
		);

		StatusResultMatchers statusResultMatchers =
			MockMvcResultMatchers.status();

		_mockMvc.perform(
			MockMvcRequestBuilders.post(
				"/agent/matches"
			).content(
				new JSONObject(
				).put(
					"apiKey",
					ReflectionTestUtils.getField(
						_agentAPIKeyValidator, "_apiKey")
				).put(
					"chatId", ""
				).put(
					"response", String.valueOf(UUID.randomUUID())
				).put(
					"triage", String.valueOf(UUID.randomUUID())
				).put(
					"user",
					new JSONObject(
					).put(
						"emailAddress", _emailAddress
					)
				).toString()
			)
		).andExpect(
			statusResultMatchers.isBadGateway()
		);

		_assertError(capturedOutput, "AGENT_UNAVAILABLE");
	}

	private void _assertHandleException(HttpStatus httpStatus) {
		OneBaseRestController oneBaseRestController =
			new OneBaseRestController() {
			};

		ResponseStatusException responseStatusException =
			new ResponseStatusException(
				httpStatus, String.valueOf(UUID.randomUUID()));

		ResponseEntity<?> expectedResponseEntity =
			oneBaseRestController.handleException(responseStatusException);

		_assertResponseEntity(
			expectedResponseEntity,
			_ticketWizardAgentRestController.handleException(
				responseStatusException));
		_assertResponseEntity(
			expectedResponseEntity,
			_ticketWizardRestController.handleException(
				responseStatusException));
	}

	private void _assertHandleWhenTheSwitchIsOff(CapturedOutput capturedOutput)
		throws Exception {

		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", false);

		StatusResultMatchers statusResultMatchers =
			MockMvcResultMatchers.status();

		MvcResult mvcResult = _mockMvc.perform(
			MockMvcRequestBuilders.get("/ticket-wizard/options")
		).andExpect(
			statusResultMatchers.isNotFound()
		).andReturn();

		MockHttpServletResponse mockHttpServletResponse =
			mvcResult.getResponse();

		JSONObject jsonObject = new JSONObject(
			mockHttpServletResponse.getContentAsString());

		Assertions.assertEquals(
			"TICKET_WIZARD_DISABLED", jsonObject.getString("detail"));

		_assertWarning(capturedOutput, "404: TICKET_WIZARD_DISABLED");

		ReflectionTestUtils.setField(
			_ticketWizardRestController, "_enabled", true);
	}

	private void _assertResponseEntity(
		ResponseEntity<?> expectedResponseEntity,
		ResponseEntity<?> responseEntity) {

		Assertions.assertSame(
			expectedResponseEntity.getBody(), responseEntity.getBody());
		Assertions.assertEquals(
			expectedResponseEntity.getHeaders(), responseEntity.getHeaders());
		Assertions.assertEquals(
			expectedResponseEntity.getStatusCode(),
			responseEntity.getStatusCode());
	}

	private void _assertWarning(CapturedOutput capturedOutput, String message) {
		String output = capturedOutput.getAll();

		Assertions.assertFalse(output.contains("ERROR"));
		Assertions.assertFalse(output.contains("ResponseStatusException:"));
		Assertions.assertEquals(
			1, _count("Ticket wizard request answered " + message, output),
			output);
		Assertions.assertTrue(output.contains("WARN"));
		Assertions.assertFalse(output.contains("\tat "));
	}

	private int _count(String part, String text) {
		int count = 0;
		int index = text.indexOf(part);

		while (index != -1) {
			count++;

			index = text.indexOf(part, index + part.length());
		}

		return count;
	}

	private final AgentAPIKeyValidator _agentAPIKeyValidator =
		new AgentAPIKeyValidator();
	private final String _emailAddress = String.valueOf(UUID.randomUUID());
	private final Jwt _jwt = Mockito.mock(Jwt.class);
	private MockMvc _mockMvc;
	private final TicketAnalysisService _ticketAnalysisService = Mockito.mock(
		TicketAnalysisService.class);
	private final TicketWizardAgentRestController
		_ticketWizardAgentRestController =
			new TicketWizardAgentRestController();
	private final TicketWizardRestController _ticketWizardRestController =
		new TicketWizardRestController();
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}