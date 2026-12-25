/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-TRIAGEPARSER] TriageParser")
public class TriageParserTest {

	@Test
	public void testGetComponentIsEmptyForAnOfferingWithoutComponents() {
		Assertions.assertEquals(
			"",
			TriageParser.getComponent(null, _toTriage("component", "Builds")));
		Assertions.assertEquals(
			"",
			TriageParser.getComponent(
				Collections.emptyList(), _toTriage("component", "Builds")));
	}

	@Test
	public void testGetComponentIsEmptyForAnUnknownComponent() {
		Assertions.assertEquals(
			"",
			TriageParser.getComponent(
				_componentOptions, _toTriage("component", "Not a component")));
	}

	@Test
	public void testGetComponentIsEmptyForNoComponentInTheTriage() {
		Assertions.assertEquals(
			"",
			TriageParser.getComponent(
				_componentOptions, _toTriage("component", "none")));
		Assertions.assertEquals(
			"", TriageParser.getComponent(_componentOptions, new HashMap<>()));
		Assertions.assertEquals(
			"", TriageParser.getComponent(_componentOptions, null));
		Assertions.assertEquals(
			"",
			TriageParser.getComponent(
				_componentOptions, _toTriage("component", "  ")));
	}

	@Test
	public void testGetComponentReturnsTheOptionExactlyAsWritten() {
		Assertions.assertEquals(
			"Builds",
			TriageParser.getComponent(
				_componentOptions, _toTriage("component", "builds")));
		Assertions.assertEquals(
			"Web Content",
			TriageParser.getComponent(
				_componentOptions, _toTriage("component", " WEB content ")));
	}

	@Test
	public void testGetExitReasonFollowsTheRouteRequestOrder() {
		Assertions.assertEquals(
			"human_requested",
			TriageParser.getExitReason(
				_toTriage(
					"critical", "yes", "needsLiferayAction", "yes",
					"wantsPerson", "yes")));
		Assertions.assertEquals(
			"critical",
			TriageParser.getExitReason(
				_toTriage("critical", "yes", "needsLiferayAction", "yes")));
		Assertions.assertEquals(
			"liferay_action",
			TriageParser.getExitReason(_toTriage("needsLiferayAction", "yes")));
	}

	@Test
	public void testGetExitReasonGoesOnToTheTicketFormOtherwise() {
		Assertions.assertEquals(
			"", TriageParser.getExitReason(_toTriage("type", "issue")));
		Assertions.assertEquals(
			"", TriageParser.getExitReason(new HashMap<>()));
		Assertions.assertEquals(
			"",
			TriageParser.getExitReason(
				_toTriage(
					"critical", "no", "needsLiferayAction", "no", "wantsPerson",
					"no")));
	}

	@Test
	public void testGetExitReasonIgnoresTheCaseOfYes() {
		Assertions.assertEquals(
			"critical",
			TriageParser.getExitReason(_toTriage("critical", "YES")));
	}

	@Test
	public void testIsHowToQuestion() {
		Assertions.assertTrue(
			TriageParser.isHowToQuestion(_toTriage("type", "How_To_Question")));
		Assertions.assertTrue(
			TriageParser.isHowToQuestion(_toTriage("type", "how_to_question")));
		Assertions.assertFalse(
			TriageParser.isHowToQuestion(_toTriage("type", "issue")));
		Assertions.assertFalse(TriageParser.isHowToQuestion(new HashMap<>()));
	}

	@Test
	public void testParseReadsTheTriageLines() {
		Map<String, String> triage = TriageParser.parse(
			String.join(
				"\n", "type: issue", "wantsPerson: no", "deployment: saas",
				"needsLiferayAction: no", "critical: yes", "clarity: clear",
				"customerAsk: The customer reports that production is down.",
				"dxpVersion: unknown", "keys: none", "securityReferences: none",
				"missing: none"));

		Assertions.assertEquals("yes", triage.get("critical"));
		Assertions.assertEquals(
			"The customer reports that production is down",
			triage.get("customerAsk"));
		Assertions.assertEquals("issue", triage.get("type"));
		Assertions.assertEquals(11, triage.size());
	}

	@Test
	public void testParseReturnsAnEmptyMapForNoTriage() {
		Map<String, String> triage = TriageParser.parse("");

		Assertions.assertTrue(triage.isEmpty());

		triage = TriageParser.parse(null);

		Assertions.assertTrue(triage.isEmpty());
	}

	@Test
	public void testParseSkipsLinesWithoutAKeyAndAColon() {
		Map<String, String> triage = TriageParser.parse(
			"Some text\n\n  type : issue \n1abc: no\ncritical: no\r\n");

		Assertions.assertEquals("no", triage.get("critical"));
		Assertions.assertEquals("issue", triage.get("type"));
		Assertions.assertEquals(2, triage.size());
	}

	@Test
	public void testParseStripsMarkdownAroundValues() {
		Map<String, String> triage = TriageParser.parse(
			"**critical:** **yes**");

		Assertions.assertNull(triage.get("critical"));

		triage = TriageParser.parse("critical: **yes**");

		Assertions.assertEquals("yes", triage.get("critical"));

		triage = TriageParser.parse("critical: `yes`.");

		Assertions.assertEquals("yes", triage.get("critical"));
	}

	private Map<String, String> _toTriage(String... keysAndValues) {
		Map<String, String> triage = new HashMap<>();

		for (int i = 0; i < keysAndValues.length; i += 2) {
			triage.put(keysAndValues[i], keysAndValues[i + 1]);
		}

		return triage;
	}

	private static final List<String> _componentOptions = Arrays.asList(
		"Builds", "Search", "Web Content");

}