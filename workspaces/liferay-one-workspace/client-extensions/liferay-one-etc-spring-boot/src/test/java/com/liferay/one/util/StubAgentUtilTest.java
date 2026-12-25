/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-STUBAGENTUTIL] StubAgentUtil")
public class StubAgentUtilTest {

	@Test
	public void testGetCustomerTextCutsTheTrailerOfTheForm() {
		Assertions.assertEquals(
			"No trailer here",
			StubAgentUtil.getCustomerText(_createContext("No trailer here")));
		Assertions.assertEquals(
			"The page is slow",
			StubAgentUtil.getCustomerText(
				_createContext(
					"The page is slow\n\n(From the support form: Offering: " +
						"DXP, Environment: Production)")));
	}

	@Test
	public void testGetCustomerTextIsBlankWithoutARequest() {
		Assertions.assertEquals(
			"", StubAgentUtil.getCustomerText(new HashMap<>()));
		Assertions.assertEquals("", StubAgentUtil.getCustomerText(null));
	}

	@Test
	public void testGetOutputAsksForDetailsWhenTheRequestIsVague() {
		Assertions.assertEquals(
			"Could you tell me what happens exactly, the error message you " +
				"see, and since when?",
			StubAgentUtil.getOutput(_createContext("It broke")));
		Assertions.assertEquals(
			StubAgentUtil.getOutput(_createContext("It broke")),
			StubAgentUtil.getOutput(null));
	}

	@Test
	public void testGetOutputIgnoresTheTrailerOfTheForm() {
		Assertions.assertEquals(
			StubAgentUtil.getOutput(_createContext("It broke")),
			StubAgentUtil.getOutput(
				_createContext(
					"It broke\n\n(From the support form: Offering: DXP, " +
						"Deployment: Self-Hosted, Liferay version: " +
							"2026.Q1.7, Environment: Production)")));
	}

	@Test
	public void testGetOutputIsAStubAnswerForAHowToQuestion() {
		String output = StubAgentUtil.getOutput(
			_createContext("How do I add a language to my site"));

		Assertions.assertTrue(output.contains("**stub answer**"));
		Assertions.assertTrue(output.contains("1. Open the Control Panel."));
		Assertions.assertTrue(output.contains("https://learn.liferay.com"));
	}

	@Test
	public void testGetOutputIsTheQuestionForTheOrganizationForAnIssue() {
		Assertions.assertEquals(
			"Stub reply: which organization should the ticket be opened for?",
			StubAgentUtil.getOutput(
				_createContext("A NullPointerException on login")));
		Assertions.assertEquals(
			"Stub reply: which organization should the ticket be opened for?",
			StubAgentUtil.getOutput(
				_createContext(
					"The search page shows no results after the last update " +
						"of the portal")));
	}

	@Test
	public void testGetScenarioChecksThePersonBeforeTheOthers() {
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_PERSON,
			StubAgentUtil.getScenario("An ENGINEER please"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_PERSON,
			StubAgentUtil.getScenario("Can someone read my exception"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_PERSON,
			StubAgentUtil.getScenario("The site is down, I want a person"));
	}

	@Test
	public void testGetScenarioFindsTheCriticalRequests() {
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_CRITICAL,
			StubAgentUtil.getScenario("Nodes crash with OutOfMemory errors"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_CRITICAL,
			StubAgentUtil.getScenario("Outage on the search nodes"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_CRITICAL,
			StubAgentUtil.getScenario("The portal is down since the morning"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_CRITICAL,
			StubAgentUtil.getScenario("The portal is unavailable"));
	}

	@Test
	public void testGetScenarioFindsTheHowToQuestions() {
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_HOW_TO,
			StubAgentUtil.getScenario("  what is a collection"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_HOW_TO,
			StubAgentUtil.getScenario("Can I use two themes"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_HOW_TO,
			StubAgentUtil.getScenario("How do I add a language"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_HOW_TO,
			StubAgentUtil.getScenario("Is there a way to export a page"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_ISSUE,
			StubAgentUtil.getScenario(
				"The howto page of the site shows nothing at all today"));
	}

	@Test
	public void testGetScenarioFindsTheKnownBugs() {
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_KNOWN_BUG,
			StubAgentUtil.getScenario("A NullPointerException on login"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_KNOWN_BUG,
			StubAgentUtil.getScenario("I see a stack trace"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_KNOWN_BUG,
			StubAgentUtil.getScenario("Is it lpd-12345"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_KNOWN_BUG,
			StubAgentUtil.getScenario("Maybe a regression"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_ISSUE,
			StubAgentUtil.getScenario(
				"The debugging console shows messages about the cache"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_KNOWN_BUG,
			StubAgentUtil.getScenario("This looks like a bug"));
	}

	@Test
	public void testGetScenarioFindsTheLiferayActions() {
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_LIFERAY_ACTION,
			StubAgentUtil.getScenario("A property of the search"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_LIFERAY_ACTION,
			StubAgentUtil.getScenario("Change portal-ext for me"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_LIFERAY_ACTION,
			StubAgentUtil.getScenario("My Activation Key expired"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_LIFERAY_ACTION,
			StubAgentUtil.getScenario("Please reindex the content"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_LIFERAY_ACTION,
			StubAgentUtil.getScenario("The certificate is old"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_LIFERAY_ACTION,
			StubAgentUtil.getScenario("Two properties are missing"));
	}

	@Test
	public void testGetScenarioIsVagueForFewWordsAndAnIssueForMore() {
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_ISSUE,
			StubAgentUtil.getScenario(
				"  one  two three\tfour\nfive six seven eight  "));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_VAGUE,
			StubAgentUtil.getScenario("It broke"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_VAGUE,
			StubAgentUtil.getScenario("one two three four five six seven"));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_ISSUE,
			StubAgentUtil.getScenario(
				"one two three four five six seven eight"));
	}

	@Test
	public void testGetScenarioIsVagueWithoutText() {
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_VAGUE, StubAgentUtil.getScenario(""));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_VAGUE, StubAgentUtil.getScenario("   "));
		Assertions.assertEquals(
			StubAgentUtil.SCENARIO_VAGUE, StubAgentUtil.getScenario(null));
	}

	private Map<String, String> _createContext(String request) {
		Map<String, String> context = new HashMap<>();

		context.put("request", request);

		return context;
	}

}