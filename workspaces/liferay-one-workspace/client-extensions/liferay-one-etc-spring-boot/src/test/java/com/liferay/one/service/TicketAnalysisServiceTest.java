/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.jira.service.KnownIssueService;
import com.liferay.one.model.AgentCallResult;
import com.liferay.one.model.AnalysisRun;
import com.liferay.one.model.TicketAnalysisInput;
import com.liferay.one.model.TicketAnalysisResult;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.util.KnownIssueUtil;
import com.liferay.one.util.StubAgentUtil;
import com.liferay.petra.string.StringBundler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-TICKETANALYSISSERVICE] TicketAnalysisService")
public class TicketAnalysisServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketAnalysisService, "_aiHubCellService", _aiHubCellService);
		ReflectionTestUtils.setField(
			_ticketAnalysisService, "_analysisRunStore", _analysisRunStore);
		ReflectionTestUtils.setField(
			_ticketAnalysisService, "_knownIssueService", _knownIssueService);
		ReflectionTestUtils.setField(
			_ticketAnalysisService, "_ticketWizardOptionsService",
			_ticketWizardOptionsService);

		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenReturn(
			new TicketOptions(
				List.of(
					new TicketOfferingOption(
						List.of(
							new TicketOption("search", "Search"),
							new TicketOption(
								"documents", "Documents and Media")),
						"dxp-self-managed", "DXP Self-Managed", true),
					new TicketOfferingOption(
						List.of(
							new TicketOption("provisioning", "Provisioning")),
						"dxp-cloud", "DXP Cloud", false)),
				List.of(
					new TicketOption("down", "Production Down"),
					new TicketOption("degraded", "Production Degraded"),
					new TicketOption("working", "Working")))
		);
	}

	@AfterEach
	public void tearDown() {
		_ticketAnalysisService.destroy();
	}

	@Test
	public void testAnalyze() {
		_stubAgent(null, "", _getTriage("type: issue"));

		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		_ticketAnalysisService.analyze(analysisRun, _jwt, _ticketAnalysisInput);

		ArgumentCaptor<Map<String, String>> argumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_aiHubCellService
		).runAgent(
			argumentCaptor.capture(), Mockito.same(_jwt)
		);

		Map<String, String> context = argumentCaptor.getValue();

		Assertions.assertEquals(2, context.size());
		Assertions.assertEquals(
			analysisRun.getRunId(),
			context.get("aiHubChatInstanceExternalReferenceCode"));
		Assertions.assertEquals(
			StringBundler.concat(
				_DESCRIPTION,
				"\n\n(From the support form: Offering: DXP Self-Managed; ",
				"Deployment: self-hosted; Liferay version: 7.4.13; ",
				"Environment: Production; Language: en.)"),
			context.get("request"));
		Assertions.assertEquals(
			_DESCRIPTION, StubAgentUtil.getCustomerText(context));
	}

	@Test
	public void testAnalyzeWhenAgentCallFails() {
		Mockito.when(
			_aiHubCellService.runAgent(Mockito.anyMap(), Mockito.any())
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertEquals(
			AgentCallResult.ERROR_CODE_SERVER,
			ticketAnalysisResult.getErrorCode());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_UNAVAILABLE,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenAgentIsUnavailable() {
		Mockito.when(
			_aiHubCellService.runAgent(Mockito.anyMap(), Mockito.any())
		).thenReturn(
			AgentCallResult.createUnavailableAgentCallResult(
				AgentCallResult.ERROR_CODE_TIMEOUT)
		);

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertEquals(
			AgentCallResult.ERROR_CODE_TIMEOUT,
			ticketAnalysisResult.getErrorCode());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_UNAVAILABLE,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenCallbacksArriveDuringTheCall() {
		Mockito.when(
			_aiHubCellService.runAgent(Mockito.anyMap(), Mockito.any())
		).thenAnswer(
			invocation -> {
				_ticketAnalysisService.onKnownIssueSearch(_USER_KEY);
				_ticketAnalysisService.onMatches(List.of("LPD-100"), _USER_KEY);
				_ticketAnalysisService.onTriage(
					_getTriage("type: issue"), _USER_KEY);

				return AgentCallResult.createCompletedAgentCallResult("");
			}
		);

		_stubKnownIssueEvents(_getEventJSONObject("", 0, "LPD-100"));

		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		_ticketAnalysisService.analyze(analysisRun, _jwt, _ticketAnalysisInput);

		TicketAnalysisResult ticketAnalysisResult = analysisRun.getResult();

		TicketAnalysisResult.KnownIssue knownIssue =
			ticketAnalysisResult.getKnownIssue();

		Assertions.assertEquals("LPD-100", knownIssue.getKey());

		Assertions.assertEquals(
			AnalysisRun.STAGE_PREPARING_TICKET, analysisRun.getStage());
	}

	@Test
	public void testAnalyzeWhenComponentAndSystemStatusAreNotListed() {
		_stubAgent(
			null, "",
			_getTriage(
				"type: issue", "component: Provisioning",
				"systemStatus: On fire"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		TicketAnalysisResult.Suggestion suggestion =
			ticketAnalysisResult.getSuggestion();

		Assertions.assertEquals("", suggestion.getComponentKey());
		Assertions.assertEquals("", suggestion.getSystemStatusKey());
	}

	@Test
	public void testAnalyzeWhenDescriptionHasPlaceholders() {
		_stubAgent(null, "", _getTriage("type: issue"));

		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		_ticketAnalysisService.analyze(
			analysisRun, _jwt,
			new TicketAnalysisInput(
				"", "The page shows {{name}} and ${{{total}}}.", "", "", "",
				""));

		ArgumentCaptor<Map<String, String>> argumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_aiHubCellService
		).runAgent(
			argumentCaptor.capture(), Mockito.same(_jwt)
		);

		Map<String, String> context = argumentCaptor.getValue();

		Assertions.assertEquals(
			"The page shows { {name} } and ${ { {total} } }.",
			context.get("request"));
	}

	@Test
	public void testAnalyzeWhenExitReasonsCompete() {
		_stubAgent(
			null, "",
			_getTriage(
				"critical: yes", "needsLiferayAction: yes",
				"wantsPerson: yes"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertEquals(
			TicketAnalysisResult.REASON_HUMAN_REQUESTED,
			ticketAnalysisResult.getReason());

		_stubAgent(
			null, "", _getTriage("critical: yes", "needsLiferayAction: yes"));

		ticketAnalysisResult = _analyze(_ticketAnalysisInput);

		Assertions.assertEquals(
			TicketAnalysisResult.REASON_CRITICAL,
			ticketAnalysisResult.getReason());

		_stubAgent(null, "", _getTriage("needsLiferayAction: yes"));

		ticketAnalysisResult = _analyze(_ticketAnalysisInput);

		Assertions.assertEquals(
			TicketAnalysisResult.REASON_LIFERAY_ACTION,
			ticketAnalysisResult.getReason());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_NEEDS_ENGINEER,
			ticketAnalysisResult.getStatus());
		Assertions.assertNull(ticketAnalysisResult.getSuggestion());
	}

	@Test
	public void testAnalyzeWhenHowToReplyIsEmpty() {
		_stubAgent(null, "", _getTriage("type: how_to_question"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertNull(ticketAnalysisResult.getAnswer());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenKnownIssueIsFound() {
		_stubAgent(
			List.of("LPD-100"), "How do I fix this?",
			_getTriage("critical: yes", "type: how_to_question"));

		_stubKnownIssueEvents(_getEventJSONObject("", 0, "LPD-100"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertNull(ticketAnalysisResult.getAnswer());

		TicketAnalysisResult.KnownIssue knownIssue =
			ticketAnalysisResult.getKnownIssue();

		Assertions.assertEquals("LPD-100", knownIssue.getKey());

		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenKnownIssueIsNotTheFirstKey() {
		_stubAgent(
			List.of("LPE-5", "LPD-200", "LPD-201"), "",
			_getTriage("type: issue"));

		_stubKnownIssueEvents(
			_getEventJSONObject("", 0, "LPE-5"),
			_getEventJSONObject("7.4.13-u130", 1, "LPD-200"),
			_getEventJSONObject("", 2, "LPD-201"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		TicketAnalysisResult.KnownIssue knownIssue =
			ticketAnalysisResult.getKnownIssue();

		Assertions.assertEquals("available", knownIssue.getFixStatus());
		Assertions.assertEquals("7.4.13-u120", knownIssue.getFixVersion());
		Assertions.assertEquals(
			"7.4.13-u130", knownIssue.getIncludedInVersion());
		Assertions.assertEquals("LPD-200", knownIssue.getKey());

		String summary = knownIssue.getSummary();

		Assertions.assertFalse(summary.isEmpty());

		Assertions.assertEquals(
			"Search returns no results after the upgrade",
			knownIssue.getTitle());
		Assertions.assertEquals(
			"https://liferay.atlassian.net/browse/LPD-200",
			knownIssue.getURL());
	}

	@Test
	public void testAnalyzeWhenKnownIssueKeyIsPrivate() {
		_stubAgent(List.of("LPE-5"), "", _getTriage("critical: yes"));

		_stubKnownIssueEvents(_getEventJSONObject("", 0, "LPE-5"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertEquals(
			TicketAnalysisResult.REASON_CRITICAL,
			ticketAnalysisResult.getReason());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_NEEDS_ENGINEER,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenKnownIssueReadFails() {
		_stubAgent(List.of("LPD-100"), "", _getTriage("type: issue"));

		Mockito.when(
			_knownIssueService.getKnownIssueEvents(
				Mockito.anyList(), Mockito.anyString())
		).thenThrow(
			new ResponseStatusException(HttpStatus.BAD_GATEWAY)
		);

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertNull(ticketAnalysisResult.getKnownIssue());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenKnownIssueVersionIsGiven() {
		_stubAgent(List.of("LPD-200"), "", _getTriage("type: issue"));

		_stubKnownIssueEvents(_getEventJSONObject("", 0, "LPD-200"));

		_analyze(_ticketAnalysisInput);

		Mockito.verify(
			_knownIssueService
		).getKnownIssueEvents(
			List.of("LPD-200"), "7.4.13"
		);
	}

	@Test
	public void testAnalyzeWhenOfferingKeyIsUnknown() {
		_stubAgent(null, "", _getTriage("type: issue", "component: Search"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			new TicketAnalysisInput(
				"self-hosted", _DESCRIPTION, "Production", "en", "unknown",
				"7.4.13"));

		TicketAnalysisResult.Suggestion suggestion =
			ticketAnalysisResult.getSuggestion();

		Assertions.assertEquals("", suggestion.getComponentKey());

		ArgumentCaptor<Map<String, String>> argumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_aiHubCellService
		).runAgent(
			argumentCaptor.capture(), Mockito.any()
		);

		Map<String, String> context = argumentCaptor.getValue();

		String request = context.get("request");

		Assertions.assertFalse(request.contains("Offering:"));
	}

	@Test
	public void testAnalyzeWhenRunIsStopped() {
		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		analysisRun.stop();

		_ticketAnalysisService.analyze(analysisRun, _jwt, _ticketAnalysisInput);

		Mockito.verifyNoInteractions(_aiHubCellService);

		Assertions.assertNull(analysisRun.getResult());
	}

	@Test
	public void testAnalyzeWhenTicketOptionsReadFails() throws Exception {
		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		_stubAgent(
			null, "",
			_getTriage(
				"type: issue", "component: Search",
				"systemStatus: Production Down"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());

		TicketAnalysisResult.Suggestion suggestion =
			ticketAnalysisResult.getSuggestion();

		Assertions.assertEquals("", suggestion.getComponentKey());

		String summary = suggestion.getSummary();

		Assertions.assertFalse(summary.isEmpty());

		Assertions.assertEquals("", suggestion.getSystemStatusKey());
	}

	@Test
	public void testAnalyzeWhenTriageAndReplyAreBlank() {
		_stubAgent(null, "  ", null);

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertEquals(
			AgentCallResult.ERROR_CODE_SERVER,
			ticketAnalysisResult.getErrorCode());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_UNAVAILABLE,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenTriageIsBlank() {
		_stubAgent(
			null,
			StringBundler.concat(
				"I need a few details:\n", "1. What error do you see?\n",
				"2. Since when does it happen?\n", "3. Which node is it on?\n",
				"4. Did you change the settings?"),
			null);

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertEquals(
			List.of(
				"What error do you see?", "Since when does it happen?",
				"Which node is it on?"),
			ticketAnalysisResult.getQuestions());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_NEEDS_DETAILS,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testAnalyzeWhenTriageIsHowToQuestion() {
		String reply =
			"Open the **Control Panel** and go to Search. See [the " +
				"guide](https://learn.liferay.com/w/dxp/search) and [a " +
					"blog](https://evil.example.com/liferay.com).";

		_stubAgent(null, reply, _getTriage("type: how_to_question"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertNull(ticketAnalysisResult.getKnownIssue());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());

		TicketAnalysisResult.Answer answer = ticketAnalysisResult.getAnswer();

		Assertions.assertEquals(reply, answer.getText());

		List<TicketAnalysisResult.Source> sources = answer.getSources();

		Assertions.assertEquals(1, sources.size());

		TicketAnalysisResult.Source source = sources.get(0);

		Assertions.assertEquals("the guide", source.getTitle());
		Assertions.assertEquals(
			"https://learn.liferay.com/w/dxp/search", source.getURL());
	}

	@Test
	public void testAnalyzeWhenTriageIsIssue() {
		_stubAgent(
			null, "Which organization?",
			_getTriage(
				"type: issue", "component: search",
				"systemStatus: Production Degraded"));

		TicketAnalysisResult ticketAnalysisResult = _analyze(
			_ticketAnalysisInput);

		Assertions.assertNull(ticketAnalysisResult.getAnswer());
		Assertions.assertNull(ticketAnalysisResult.getKnownIssue());
		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());

		TicketAnalysisResult.Suggestion suggestion =
			ticketAnalysisResult.getSuggestion();

		Assertions.assertEquals("search", suggestion.getComponentKey());
		Assertions.assertEquals(
			"Search stops returning results after the upgrade.",
			suggestion.getSummary());
		Assertions.assertEquals("degraded", suggestion.getSystemStatusKey());
	}

	@Test
	public void testGetRequestText() {
		Assertions.assertEquals(
			"The page is empty",
			TicketAnalysisService.getRequestText(
				"",
				new TicketAnalysisInput(
					"", "  The page is empty \n", "", "", "", "")));
		Assertions.assertEquals(
			"The page is empty\n\n(From the support form: Offering: DXP " +
				"Cloud; Deployment: cloud.)",
			TicketAnalysisService.getRequestText(
				"DXP Cloud",
				new TicketAnalysisInput(
					"cloud", "The page is empty", "", "", "", "")));
		Assertions.assertEquals(
			"The page is empty\n\n(From the support form: Liferay version: " +
				"2026.Q1.2.)",
			TicketAnalysisService.getRequestText(
				"",
				new TicketAnalysisInput(
					"UNKNOWN", "The page is empty", "", "", "", "2026.Q1.2")));
	}

	@Test
	public void testGetSources() {
		List<TicketAnalysisResult.Source> sources =
			TicketAnalysisService.getSources(
				StringBundler.concat(
					"[one](https://liferay.com/a) ",
					"[two](https://learn.liferay.com/b) ",
					"[again](https://liferay.com/a) ",
					"[plain](http://learn.liferay.com/c) ",
					"[evil](https://liferay.com.evil.example/d) ",
					"[user](https://liferay.com@evil.example/e) ",
					"[query](https://evil.example/?u=liferay.com) ",
					"[](https://web.liferay.com/f) ",
					"[g](https://a.liferay.com/g) ",
					"[h](https://b.liferay.com/h) ",
					"[i](https://c.liferay.com/i) ",
					"[j](https://d.liferay.com/j)"));

		Assertions.assertEquals(5, sources.size());

		TicketAnalysisResult.Source firstSource = sources.get(0);

		Assertions.assertEquals("one", firstSource.getTitle());
		Assertions.assertEquals("https://liferay.com/a", firstSource.getURL());

		TicketAnalysisResult.Source secondSource = sources.get(1);

		Assertions.assertEquals("two", secondSource.getTitle());

		TicketAnalysisResult.Source thirdSource = sources.get(2);

		Assertions.assertEquals(
			"https://web.liferay.com/f", thirdSource.getTitle());
		Assertions.assertEquals(
			"https://web.liferay.com/f", thirdSource.getURL());

		TicketAnalysisResult.Source fourthSource = sources.get(3);

		Assertions.assertEquals("g", fourthSource.getTitle());

		TicketAnalysisResult.Source fifthSource = sources.get(4);

		Assertions.assertEquals("h", fifthSource.getTitle());

		sources = TicketAnalysisService.getSources("");

		Assertions.assertTrue(sources.isEmpty());

		sources = TicketAnalysisService.getSources("No links here");

		Assertions.assertTrue(sources.isEmpty());

		sources = TicketAnalysisService.getSources(null);

		Assertions.assertTrue(sources.isEmpty());
	}

	@Test
	public void testOnKnownIssueSearch() {
		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		Assertions.assertEquals(
			AnalysisRun.STAGE_CHECKING_DOCUMENTATION, analysisRun.getStage());

		Assertions.assertTrue(
			_ticketAnalysisService.onKnownIssueSearch("USER@example.com "));

		Assertions.assertEquals(
			AnalysisRun.STAGE_LOOKING_FOR_KNOWN_ISSUES, analysisRun.getStage());

		Assertions.assertTrue(
			_ticketAnalysisService.onMatches(List.of("LPD-1"), _USER_KEY));

		Assertions.assertEquals(
			AnalysisRun.STAGE_PREPARING_TICKET, analysisRun.getStage());

		Assertions.assertTrue(
			_ticketAnalysisService.onKnownIssueSearch(_USER_KEY));

		Assertions.assertEquals(
			AnalysisRun.STAGE_PREPARING_TICKET, analysisRun.getStage());
	}

	@Test
	public void testOnMatches() {
		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		List<String> keys = new ArrayList<>();

		keys.add(" LPD-1 ");
		keys.add("");
		keys.add(null);

		for (int i = 2; i < 40; i++) {
			keys.add("LPD-" + i);
		}

		_ticketAnalysisService.onMatches(keys, _USER_KEY);

		List<String> matchKeys = analysisRun.getMatchKeys();

		Assertions.assertEquals(20, matchKeys.size());
		Assertions.assertEquals("LPD-1", matchKeys.get(0));
		Assertions.assertEquals("LPD-2", matchKeys.get(1));

		_ticketAnalysisService.onMatches(null, _USER_KEY);

		matchKeys = analysisRun.getMatchKeys();

		Assertions.assertTrue(matchKeys.isEmpty());
	}

	@Test
	public void testOnTriage() {
		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		Assertions.assertTrue(
			_ticketAnalysisService.onTriage(
				"type: how_to_question", _USER_KEY));

		Assertions.assertEquals(
			AnalysisRun.STAGE_PREPARING_TICKET, analysisRun.getStage());
		Assertions.assertEquals(
			"type: how_to_question", analysisRun.getTriage());

		Assertions.assertTrue(_ticketAnalysisService.onTriage(null, _USER_KEY));

		Assertions.assertEquals("", analysisRun.getTriage());
	}

	@Test
	public void testOnTriageWhenUserHasNoRun() {
		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		Assertions.assertFalse(
			_ticketAnalysisService.onKnownIssueSearch("other@example.com"));
		Assertions.assertFalse(
			_ticketAnalysisService.onMatches(
				List.of("LPD-1"), "other@example.com"));
		Assertions.assertFalse(
			_ticketAnalysisService.onTriage(
				"type: issue", "other@example.com"));
		Assertions.assertFalse(
			_ticketAnalysisService.onTriage(
				String.valueOf(UUID.randomUUID()), null));

		List<String> matchKeys = analysisRun.getMatchKeys();

		Assertions.assertTrue(matchKeys.isEmpty());

		Assertions.assertEquals(
			AnalysisRun.STAGE_CHECKING_DOCUMENTATION, analysisRun.getStage());
		Assertions.assertEquals("", analysisRun.getTriage());
	}

	@Test
	public void testSplitQuestions() {
		Assertions.assertEquals(
			List.of("What error do you see?", "Since when?"),
			TicketAnalysisService.splitQuestions(
				"Thanks. What error do you see? Since when? Please answer."));
		Assertions.assertEquals(
			List.of("What error do you see?", "Since when?"),
			TicketAnalysisService.splitQuestions(
				"To help I need:\n- **What error do you see?**\n" +
					"* Since when?\n\u2022 \n"));
		Assertions.assertEquals(
			List.of("Describe the error", "Say when it started"),
			TicketAnalysisService.splitQuestions(
				"1) Describe the error\r\n2. Say when it started\r\n"));
		Assertions.assertEquals(
			List.of("Tell me more about the problem"),
			TicketAnalysisService.splitQuestions(
				"  Tell me more\n  about the problem  "));
		Assertions.assertEquals(
			List.of("a?", "b?", "c?"),
			TicketAnalysisService.splitQuestions("a? b? c? d?"));

		List<String> questions = TicketAnalysisService.splitQuestions(" \n ");

		Assertions.assertTrue(questions.isEmpty());

		questions = TicketAnalysisService.splitQuestions(null);

		Assertions.assertTrue(questions.isEmpty());

		questions = TicketAnalysisService.splitQuestions("x".repeat(900));

		Assertions.assertEquals(1, questions.size());

		String question = questions.get(0);

		Assertions.assertEquals(500, question.length());
		Assertions.assertTrue(question.endsWith("\u2026"));
	}

	@Test
	public void testStartGivesTheUnavailableResultWhenNoThreadIsLeft()
		throws Exception {

		ThreadPoolExecutor threadPoolExecutor = new ThreadPoolExecutor(
			0, 1, 1, TimeUnit.SECONDS, new SynchronousQueue<>());

		threadPoolExecutor.shutdown();

		ReflectionTestUtils.setField(
			_ticketAnalysisService, "_executorService", threadPoolExecutor);

		AnalysisRun analysisRun = _ticketAnalysisService.start(
			_jwt, _ticketAnalysisInput, _USER_KEY);

		Assertions.assertTrue(analysisRun.isCompleted());

		TicketAnalysisResult ticketAnalysisResult = analysisRun.getResult();

		Assertions.assertEquals(
			AgentCallResult.ERROR_CODE_RATE_LIMITED,
			ticketAnalysisResult.getErrorCode());

		Mockito.verifyNoInteractions(_aiHubCellService);
	}

	@Test
	public void testStartRunsTheAnalysisInTheBackground() throws Exception {
		_stubAgent(null, "", _getTriage("type: issue", "component: Search"));

		AnalysisRun analysisRun = _ticketAnalysisService.start(
			_jwt, _ticketAnalysisInput, "User@Example.com");

		_waitFor(analysisRun);

		TicketAnalysisResult ticketAnalysisResult = analysisRun.getResult();

		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_SUGGESTED,
			ticketAnalysisResult.getStatus());

		Assertions.assertSame(
			analysisRun,
			_ticketAnalysisService.getAnalysisRun(
				analysisRun.getRunId(), " user@example.com"));
		Assertions.assertNull(
			_ticketAnalysisService.getAnalysisRun(
				analysisRun.getRunId(), "other@example.com"));
	}

	@Test
	public void testStartWhenUserRunIsActive() throws Exception {
		CountDownLatch enteredCountDownLatch = new CountDownLatch(1);
		CountDownLatch releaseCountDownLatch = new CountDownLatch(1);

		Mockito.when(
			_aiHubCellService.runAgent(Mockito.anyMap(), Mockito.any())
		).thenAnswer(
			invocation -> {
				enteredCountDownLatch.countDown();

				releaseCountDownLatch.await(5, TimeUnit.SECONDS);

				return AgentCallResult.createCompletedAgentCallResult(
					"What error do you see?");
			}
		);

		AnalysisRun firstAnalysisRun = _ticketAnalysisService.start(
			_jwt, _ticketAnalysisInput, _USER_KEY);

		Assertions.assertTrue(enteredCountDownLatch.await(5, TimeUnit.SECONDS));

		AnalysisRun secondAnalysisRun = _ticketAnalysisService.start(
			_jwt, _ticketAnalysisInput, _USER_KEY);

		releaseCountDownLatch.countDown();

		_waitFor(secondAnalysisRun);

		_waitForIdle();

		Assertions.assertNotEquals(
			firstAnalysisRun.getRunId(), secondAnalysisRun.getRunId());
		Assertions.assertNull(firstAnalysisRun.getResult());

		TicketAnalysisResult ticketAnalysisResult =
			secondAnalysisRun.getResult();

		Assertions.assertEquals(
			TicketAnalysisResult.STATUS_NEEDS_DETAILS,
			ticketAnalysisResult.getStatus());
	}

	@Test
	public void testStop() throws Exception {
		CountDownLatch enteredCountDownLatch = new CountDownLatch(1);
		CountDownLatch releaseCountDownLatch = new CountDownLatch(1);

		Mockito.when(
			_aiHubCellService.runAgent(Mockito.anyMap(), Mockito.any())
		).thenAnswer(
			invocation -> {
				enteredCountDownLatch.countDown();

				releaseCountDownLatch.await(5, TimeUnit.SECONDS);

				return AgentCallResult.createCompletedAgentCallResult(
					"What error do you see?");
			}
		);

		AnalysisRun analysisRun = _ticketAnalysisService.start(
			_jwt, _ticketAnalysisInput, _USER_KEY);

		Assertions.assertTrue(enteredCountDownLatch.await(5, TimeUnit.SECONDS));

		Assertions.assertTrue(
			_ticketAnalysisService.stop(analysisRun.getRunId(), _USER_KEY));

		Assertions.assertNull(
			_ticketAnalysisService.getAnalysisRun(
				analysisRun.getRunId(), _USER_KEY));

		releaseCountDownLatch.countDown();

		_waitForIdle();

		Assertions.assertFalse(analysisRun.isCompleted());
		Assertions.assertNull(analysisRun.getResult());
		Assertions.assertFalse(
			_ticketAnalysisService.stop(analysisRun.getRunId(), _USER_KEY));
	}

	private TicketAnalysisResult _analyze(
		TicketAnalysisInput ticketAnalysisInput) {

		AnalysisRun analysisRun = _analysisRunStore.start(_USER_KEY);

		_ticketAnalysisService.analyze(analysisRun, _jwt, ticketAnalysisInput);

		return analysisRun.getResult();
	}

	private JSONObject _getEventJSONObject(
		String alreadyIn, int index, String key) {

		return KnownIssueUtil.getKnownIssueEvent(
			alreadyIn, index,
			new JSONObject(
			).put(
				"description", "The search index is empty after the upgrade."
			).put(
				"fixVersions",
				new JSONArray(
				).put(
					"7.4.13-u120"
				)
			).put(
				"key", key
			).put(
				"resolution", "Fixed"
			).put(
				"status", "Closed"
			).put(
				"summary", "Search returns no results after the upgrade"
			));
	}

	private String _getTriage(String... lines) {
		return String.join("\n", lines);
	}

	private void _stubAgent(
		List<String> matchKeys, String reply, String triage) {

		Mockito.reset(_aiHubCellService);

		Mockito.when(
			_aiHubCellService.runAgent(Mockito.anyMap(), Mockito.any())
		).thenAnswer(
			invocation -> {
				if (matchKeys != null) {
					_ticketAnalysisService.onKnownIssueSearch(_USER_KEY);
					_ticketAnalysisService.onMatches(matchKeys, _USER_KEY);
				}

				if (triage != null) {
					_ticketAnalysisService.onTriage(triage, _USER_KEY);
				}

				return AgentCallResult.createCompletedAgentCallResult(reply);
			}
		);
	}

	private void _stubKnownIssueEvents(JSONObject... eventJSONObjects) {
		Mockito.when(
			_knownIssueService.getKnownIssueEvents(
				Mockito.anyList(), Mockito.anyString())
		).thenReturn(
			List.of(eventJSONObjects)
		);
	}

	private void _waitFor(AnalysisRun analysisRun) throws Exception {
		long deadline = System.currentTimeMillis() + 5000;

		while (!analysisRun.isCompleted() &&
			   (System.currentTimeMillis() < deadline)) {

			Thread.sleep(10);
		}

		Assertions.assertTrue(analysisRun.isCompleted());
	}

	private void _waitForIdle() throws Exception {
		ThreadPoolExecutor threadPoolExecutor =
			(ThreadPoolExecutor)ReflectionTestUtils.getField(
				_ticketAnalysisService, "_executorService");

		long deadline = System.currentTimeMillis() + 5000;

		while ((threadPoolExecutor.getActiveCount() > 0) &&
			   (System.currentTimeMillis() < deadline)) {

			Thread.sleep(10);
		}

		Assertions.assertEquals(0, threadPoolExecutor.getActiveCount());
	}

	private static final String _DESCRIPTION =
		"Search stops returning results after the upgrade. Users see an " +
			"empty page.";

	private static final String _USER_KEY = "user@example.com";

	private final AIHubCellService _aiHubCellService = Mockito.mock(
		AIHubCellService.class);
	private final AnalysisRunStore _analysisRunStore = new AnalysisRunStore();
	private final Jwt _jwt = Jwt.withTokenValue(
		String.valueOf(UUID.randomUUID())
	).claim(
		"sub", String.valueOf(UUID.randomUUID())
	).header(
		"alg", "none"
	).build();
	private final KnownIssueService _knownIssueService = Mockito.mock(
		KnownIssueService.class);
	private final TicketAnalysisInput _ticketAnalysisInput =
		new TicketAnalysisInput(
			"self-hosted", _DESCRIPTION, "Production", "en", "dxp-self-managed",
			"7.4.13");
	private final TicketAnalysisService _ticketAnalysisService =
		new TicketAnalysisService();
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		Mockito.mock(TicketWizardOptionsService.class);

}