/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.util;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-JQLUTIL] JQLUtil")
public class JQLUtilTest {

	@Test
	public void testGetKeysClauseQuotesEachKey() {
		Assertions.assertEquals(
			"key IN (\"LPD-1\", \"LPE-22\")",
			JQLUtil.getKeysClause(List.of("LPD-1", "LPE-22")));
		Assertions.assertEquals(
			"key IN (\"LPD-1\")", JQLUtil.getKeysClause(List.of("LPD-1")));
	}

	@Test
	public void testGetKeysClauseRefusesAKeyThatIsNotValid() {
		_assertGetKeysClauseRefusesKey("");
		_assertGetKeysClauseRefusesKey("LPD 1");
		_assertGetKeysClauseRefusesKey("LPD-");
		_assertGetKeysClauseRefusesKey("LPD-1\") OR (project = \"X");
		_assertGetKeysClauseRefusesKey("lpd-1");
		_assertGetKeysClauseRefusesKey(null);
	}

	@Test
	public void testGetKeysClauseRefusesNoKeys() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> JQLUtil.getKeysClause(List.of()));
		Assertions.assertThrows(
			IllegalArgumentException.class, () -> JQLUtil.getKeysClause(null));
	}

	@Test
	public void testIsIssueKeyAcceptsOnlyTheGivenProjects() {
		List<String> projectKeys = List.of("LPD", "LPE");

		Assertions.assertTrue(JQLUtil.isIssueKey("LPD-1", projectKeys));
		Assertions.assertTrue(JQLUtil.isIssueKey("LPE-1234", projectKeys));

		Assertions.assertFalse(JQLUtil.isIssueKey("", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey(" LPD-1", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey("LPD-", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey("LPD-1\nLPE-2", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey("LPD-1 ", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey("LPD-1-2", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey("LPS-1", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey("XLPD-1", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey("lpd-1", projectKeys));
		Assertions.assertFalse(JQLUtil.isIssueKey(null, projectKeys));

		Assertions.assertFalse(JQLUtil.isIssueKey("LPD-1", List.of()));
		Assertions.assertFalse(JQLUtil.isIssueKey("LPD-1", null));
	}

	@Test
	public void testIsIssueKeyRefusesAProjectThatIsNotValid() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> JQLUtil.isIssueKey("LPD-1", List.of("LPD|.*")));
	}

	@Test
	public void testQuoteEscapesBackslashesAndQuotes() {
		Assertions.assertEquals("\"\"", JQLUtil.quote(""));
		Assertions.assertEquals("\"\\\\\\\"\"", JQLUtil.quote("\\\""));
		Assertions.assertEquals("\"a\\\\b\"", JQLUtil.quote("a\\b"));
		Assertions.assertEquals("\"plain text\"", JQLUtil.quote("plain text"));
		Assertions.assertEquals(
			"\"say \\\"hi\\\"\"", JQLUtil.quote("say \"hi\""));
		Assertions.assertEquals(
			"\"say 'ok' (now)\"", JQLUtil.quote("say 'ok' (now)"));
	}

	@Test
	public void testQuoteRefusesControlCharactersAndNewLines() {
		_assertQuoteRefuses("delete\u007f");
		_assertQuoteRefuses("escape\u001b");
		_assertQuoteRefuses("line\nbreak");
		_assertQuoteRefuses("line\rbreak");
		_assertQuoteRefuses("next\u0085line");
		_assertQuoteRefuses("nul\u0000");
		_assertQuoteRefuses("tab\there");
		_assertQuoteRefuses(null);
	}

	@Test
	public void testRestrictToProjectsKeepsTheOrderBy() {
		List<String> projectKeys = List.of("LPD", "LPE");

		Assertions.assertEquals(
			"(text ~ \"search\") AND project IN (LPD, LPE) order by key ASC",
			JQLUtil.restrictToProjects(
				"text ~ \"search\" order by key ASC", projectKeys));
		Assertions.assertEquals(
			"(text ~ \"search\") AND project IN (LPD, LPE) ORDER BY created " +
				"DESC",
			JQLUtil.restrictToProjects("text ~ \"search\"", projectKeys));

		Assertions.assertEquals(
			"(a = 1) AND project IN (LPD) ORDER BY updated DESC, key ASC",
			JQLUtil.restrictToProjects(
				"  a = 1  ORDER BY updated DESC, key ASC", List.of("LPD")));
	}

	@Test
	public void testRestrictToProjectsRefusesAConditionThatCouldEscapeTheFilter() {
		_assertRestrictToProjectsRefusesUnbalancedCondition("((a = 1)");
		_assertRestrictToProjectsRefusesUnbalancedCondition("(a = 1");
		_assertRestrictToProjectsRefusesUnbalancedCondition("a = 'unclosed");
		_assertRestrictToProjectsRefusesUnbalancedCondition(
			"a = 1) OR (project = LPS");
		_assertRestrictToProjectsRefusesUnbalancedCondition("a = 1)");
		_assertRestrictToProjectsRefusesUnbalancedCondition(
			"a = 1)) OR ((b = 2");
		_assertRestrictToProjectsRefusesUnbalancedCondition("a = \"unclosed");
		_assertRestrictToProjectsRefusesUnbalancedCondition("a = \"x\\\"");
	}

	@Test
	public void testRestrictToProjectsRefusesNoCondition() {
		_assertRestrictToProjectsRefusesNoCondition("   ");
		_assertRestrictToProjectsRefusesNoCondition("  ORDER BY key");
		_assertRestrictToProjectsRefusesNoCondition("");
		_assertRestrictToProjectsRefusesNoCondition("ORDER BY key ASC");
		_assertRestrictToProjectsRefusesNoCondition(null);
	}

	@Test
	public void testRestrictToProjectsRefusesProjectsThatAreNotValid() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> JQLUtil.restrictToProjects("a = 1", List.of()));
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> JQLUtil.restrictToProjects("a = 1", null));
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> JQLUtil.restrictToProjects("a = 1", List.of("LPD) OR (1")));
	}

	@Test
	public void testRestrictToProjectsTakesParenthesesInsideQuotes() {
		Assertions.assertEquals(
			"(summary ~ \"a (b\" AND text ~ 'c) d') AND project IN (LPD) " +
				"ORDER BY created DESC",
			JQLUtil.restrictToProjects(
				"summary ~ \"a (b\" AND text ~ 'c) d'", List.of("LPD")));
		Assertions.assertEquals(
			"(summary ~ \"say \\\"(\\\"\") AND project IN (LPD) ORDER BY " +
				"created DESC",
			JQLUtil.restrictToProjects(
				"summary ~ \"say \\\"(\\\"\"", List.of("LPD")));
	}

	private void _assertGetKeysClauseRefusesKey(String key) {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> JQLUtil.getKeysClause(Arrays.asList("LPD-1", key)));
	}

	private void _assertQuoteRefuses(String text) {
		Assertions.assertThrows(
			IllegalArgumentException.class, () -> JQLUtil.quote(text));
	}

	private void _assertRestrictToProjectsRefusesNoCondition(String jql) {
		IllegalArgumentException illegalArgumentException =
			Assertions.assertThrows(
				IllegalArgumentException.class,
				() -> JQLUtil.restrictToProjects(jql, List.of("LPD", "LPE")));

		Assertions.assertEquals(
			"The JQL has no search condition",
			illegalArgumentException.getMessage());
	}

	private void _assertRestrictToProjectsRefusesUnbalancedCondition(
		String jql) {

		IllegalArgumentException illegalArgumentException =
			Assertions.assertThrows(
				IllegalArgumentException.class,
				() -> JQLUtil.restrictToProjects(jql, List.of("LPD", "LPE")));

		Assertions.assertEquals(
			"The JQL has unbalanced parentheses or quotes",
			illegalArgumentException.getMessage());
	}

}