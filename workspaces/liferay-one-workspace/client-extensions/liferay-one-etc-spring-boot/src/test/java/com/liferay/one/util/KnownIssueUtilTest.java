/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-KNOWNISSUEUTIL] KnownIssueUtil")
public class KnownIssueUtilTest {

	@Test
	public void testGetFirstSentenceCutsAtTheEndOfTheFirstSentence() {
		Assertions.assertEquals(
			"How do I create web content?",
			KnownIssueUtil.getFirstSentence(
				"  How do I create web content?   More text."));
		Assertions.assertEquals(
			"Done!", KnownIssueUtil.getFirstSentence("Done! Next."));
		Assertions.assertEquals(
			"Search is broken.",
			KnownIssueUtil.getFirstSentence("Search is broken. More text."));
	}

	@Test
	public void testGetFirstSentenceCutsLongSentencesWithAnEllipsis() {
		Assertions.assertEquals(
			"Ends with\u2026",
			KnownIssueUtil.getFirstSentence(10, "Ends with a cut. Second"));
		Assertions.assertEquals(
			"xxxxxxxxx\u2026",
			KnownIssueUtil.getFirstSentence(10, "x".repeat(200)));
	}

	@Test
	public void testGetFirstSentenceIsEmptyForNoText() {
		Assertions.assertEquals("", KnownIssueUtil.getFirstSentence("  "));
		Assertions.assertEquals("", KnownIssueUtil.getFirstSentence(null));
	}

	@Test
	public void testGetFirstSentenceKeepsATextWithoutAnEndMarker() {
		Assertions.assertEquals(
			"No end marker here",
			KnownIssueUtil.getFirstSentence("No end marker here"));
	}

	@Test
	public void testGetFirstSentenceUsesTheDefaultMaximumOf120Characters() {
		String sentence = KnownIssueUtil.getFirstSentence(
			"A".repeat(150) + ". B");

		Assertions.assertEquals(120, sentence.length());
		Assertions.assertTrue(sentence.endsWith("\u2026"));
	}

	@Test
	public void testGetFirstSentenceUsesTheDotOnlyBeforeASpaceOrTheEnd() {
		Assertions.assertEquals(
			"Version 2.5 is broken.",
			KnownIssueUtil.getFirstSentence("Version 2.5 is broken. Really."));
	}

	@Test
	public void testGetFixStatusForAnIssueFixedInMasterOnlyOffersAHotfix() {
		JSONObject fixedJSONObject = KnownIssueUtil.getFixStatus(
			_toIssueJSONObject("LPD-2", "Fixed", "Closed", "Master"));

		Assertions.assertEquals(
			"available", fixedJSONObject.getString("fixStatus"));
		Assertions.assertFalse(fixedJSONObject.has("fixVersion"));

		JSONObject wontFixJSONObject = KnownIssueUtil.getFixStatus(
			_toIssueJSONObject("LPD-1", _WONT_FIX, "Closed", "Master"));

		Assertions.assertEquals(
			"none", wontFixJSONObject.getString("fixStatus"));
	}

	@Test
	public void testGetFixStatusIgnoresTheCaseOfTheResolution() {
		JSONObject jsonObject = KnownIssueUtil.getFixStatus(
			_toIssueJSONObject("LPD-1", "FIXED", "Closed"));

		Assertions.assertEquals("available", jsonObject.getString("fixStatus"));
	}

	@Test
	public void testGetFixStatusIsAvailableWithTheFixVersionsWithoutMaster() {
		JSONObject jsonObject = KnownIssueUtil.getFixStatus(
			_toIssueJSONObject("LPD-1", null, "Closed", "master", "2025.Q1.7"));

		Assertions.assertEquals("available", jsonObject.getString("fixStatus"));
		Assertions.assertEquals(
			"2025.Q1.7", jsonObject.getString("fixVersion"));
		Assertions.assertEquals(2, jsonObject.length());
	}

	@Test
	public void testGetFixStatusIsInProgressForAnIssueInReviewOrInDevelopment() {
		_assertInProgress("In Development");
		_assertInProgress("In Peer Review");
		_assertInProgress("In Progress");
		_assertInProgress("Under REVIEW");
	}

	@Test
	public void testGetFixStatusIsNoneForAnIssueWithoutAFix() {
		Assertions.assertEquals(
			"none",
			KnownIssueUtil.getFixStatus(
				_toIssueJSONObject("LPD-1", null, "Closed")
			).getString(
				"fixStatus"
			));
		Assertions.assertEquals(
			"none",
			KnownIssueUtil.getFixStatus(
				new JSONObject()
			).getString(
				"fixStatus"
			));
	}

	@Test
	public void testGetFixStatusListsAtMostThreeFixVersions() {
		JSONObject jsonObject = KnownIssueUtil.getFixStatus(
			_toIssueJSONObject(
				"LPD-1", null, "Closed", "2025.Q1.1", "2025.Q1.2", "2025.Q1.3",
				"2025.Q1.4"));

		Assertions.assertEquals(
			"2025.Q1.1, 2025.Q1.2, 2025.Q1.3",
			jsonObject.getString("fixVersion"));
	}

	@Test
	public void testGetFixStatusSkipsEmptyFixVersions() {
		JSONObject issueJSONObject = _toIssueJSONObject(
			"LPD-1", null, "Closed", "");

		issueJSONObject.getJSONArray(
			"fixVersions"
		).put(
			JSONObject.NULL
		);

		JSONObject jsonObject = KnownIssueUtil.getFixStatus(issueJSONObject);

		Assertions.assertEquals("none", jsonObject.getString("fixStatus"));
	}

	@Test
	public void testGetKnownIssueEventMarksAFixThatIsAlreadyInTheCustomerVersion() {
		JSONObject issueJSONObject = _toIssueJSONObject(
			"LPD-123", null, "Closed", "2025.Q1.7");

		issueJSONObject.put("summary", String.valueOf(UUID.randomUUID()));

		JSONObject jsonObject = KnownIssueUtil.getKnownIssueEvent(
			"2025.Q1.9", 0, issueJSONObject);

		JSONObject bugJSONObject = jsonObject.getJSONObject("bug");

		Assertions.assertEquals(
			"2025.Q1.9", bugJSONObject.getString("alreadyIn"));

		Assertions.assertFalse(
			KnownIssueUtil.getKnownIssueEvent(
				"", 0, issueJSONObject
			).getJSONObject(
				"bug"
			).has(
				"alreadyIn"
			));
		Assertions.assertFalse(
			KnownIssueUtil.getKnownIssueEvent(
				0, issueJSONObject
			).getJSONObject(
				"bug"
			).has(
				"alreadyIn"
			));
	}

	@Test
	public void testGetKnownIssueEventNeverRepeatsTheTitleAsTheSummary() {
		JSONObject issueJSONObject = _toIssueJSONObject(
			"LPD-123", null, "Closed");

		issueJSONObject.put("summary", "Login fails");

		JSONObject bugJSONObject = KnownIssueUtil.getKnownIssueEvent(
			0, issueJSONObject
		).getJSONObject(
			"bug"
		);

		Assertions.assertEquals("", bugJSONObject.getString("summary"));
		Assertions.assertEquals(
			"Login fails", bugJSONObject.getString("title"));

		issueJSONObject.put("description", "h3. Steps\nSign in *twice*.");

		bugJSONObject = KnownIssueUtil.getKnownIssueEvent(
			0, issueJSONObject
		).getJSONObject(
			"bug"
		);

		Assertions.assertEquals(
			"Steps: Sign in twice.", bugJSONObject.getString("summary"));
	}

	@Test
	public void testGetKnownIssueEventOffersTheFixOfAnIssueFixedInMasterOnly() {
		JSONObject issueJSONObject = _toIssueJSONObject(
			"LPD-2", "Fixed", "Closed", "Master");

		issueJSONObject.put("summary", String.valueOf(UUID.randomUUID()));

		JSONObject bugJSONObject = KnownIssueUtil.getKnownIssueEvent(
			0, issueJSONObject
		).getJSONObject(
			"bug"
		);

		Assertions.assertEquals(
			"available", bugJSONObject.getString("fixStatus"));
		Assertions.assertFalse(bugJSONObject.has("fixVersion"));

		issueJSONObject.put("resolution", _WONT_FIX);

		bugJSONObject = KnownIssueUtil.getKnownIssueEvent(
			0, issueJSONObject
		).getJSONObject(
			"bug"
		);

		Assertions.assertEquals("none", bugJSONObject.getString("fixStatus"));
	}

	@Test
	public void testGetKnownIssueEventShowsTheKeyAndLinkOfLPDIssuesOnly() {
		JSONObject issueJSONObject = _toIssueJSONObject(
			"LPD-123", null, "Closed");

		issueJSONObject.put("summary", String.valueOf(UUID.randomUUID()));

		JSONObject jsonObject = KnownIssueUtil.getKnownIssueEvent(
			0, issueJSONObject);

		Assertions.assertEquals("LPD-123", jsonObject.getString("id"));
		Assertions.assertEquals("known_bug", jsonObject.getString("type"));

		JSONObject bugJSONObject = jsonObject.getJSONObject("bug");

		Assertions.assertEquals("LPD-123", bugJSONObject.getString("key"));
		Assertions.assertEquals(
			"https://liferay.atlassian.net/browse/LPD-123",
			bugJSONObject.getString("url"));

		issueJSONObject = _toIssueJSONObject("LPE-456", null, "Closed");

		issueJSONObject.put("summary", String.valueOf(UUID.randomUUID()));

		jsonObject = KnownIssueUtil.getKnownIssueEvent(1, issueJSONObject);

		Assertions.assertEquals("known-issue-2", jsonObject.getString("id"));

		bugJSONObject = jsonObject.getJSONObject("bug");

		Assertions.assertFalse(bugJSONObject.has("key"));
		Assertions.assertFalse(bugJSONObject.has("url"));

		String json = jsonObject.toString();

		Assertions.assertFalse(json.contains("LPE-456"));
	}

	@Test
	public void testGetKnownIssueEventTreatsAKeyInLowerCaseAsPublic() {
		JSONObject jsonObject = KnownIssueUtil.getKnownIssueEvent(
			4, _toIssueJSONObject("lpd-7", null, "Closed"));

		Assertions.assertEquals("LPD-7", jsonObject.getString("id"));
		Assertions.assertEquals(
			"https://liferay.atlassian.net/browse/LPD-7",
			jsonObject.getJSONObject(
				"bug"
			).getString(
				"url"
			));
	}

	@Test
	public void testGetKnownIssueEventUsesAGenericTitleForABlankSummary() {
		JSONObject issueJSONObject = _toIssueJSONObject(
			"LPD-1", null, "Closed");

		issueJSONObject.put("summary", "   ");

		Assertions.assertEquals(
			"Known issue",
			KnownIssueUtil.getKnownIssueEvent(
				0, issueJSONObject
			).getJSONObject(
				"bug"
			).getString(
				"title"
			));

		Assertions.assertEquals(
			"Known issue",
			KnownIssueUtil.getKnownIssueEvent(
				0, new JSONObject()
			).getJSONObject(
				"bug"
			).getString(
				"title"
			));
	}

	@Test
	public void testGetPlainSummaryCutsAtTheLastSentenceInTheSecondHalf() {
		Assertions.assertEquals(
			"Quite long first sentence.",
			KnownIssueUtil.getPlainSummary(
				"Quite long first sentence. Second one.", 35));
		Assertions.assertEquals(
			"Short text. Another\u2026",
			KnownIssueUtil.getPlainSummary(
				"Short text. Another sentence here.", 20));
	}

	@Test
	public void testGetPlainSummaryCutsLongTextAt280Characters() {
		String summary = KnownIssueUtil.getPlainSummary("a. ".repeat(200));

		Assertions.assertTrue(summary.length() <= 280);
		Assertions.assertTrue(summary.endsWith("a."));

		summary = KnownIssueUtil.getPlainSummary("x".repeat(400));

		Assertions.assertEquals("x".repeat(280) + "\u2026", summary);

		summary = KnownIssueUtil.getPlainSummary(
			"Para one is quite long. ".repeat(20));

		String expectedSummary = "Para one is quite long. ".repeat(11);

		Assertions.assertEquals(expectedSummary.trim(), summary);
	}

	@Test
	public void testGetPlainSummaryDropsCodeAndNoformatBlocks() {
		Assertions.assertEquals(
			"before after end",
			KnownIssueUtil.getPlainSummary(
				"before {code:java}int x = 1;{code} after " +
					"{noformat}raw{noformat} end"));
	}

	@Test
	public void testGetPlainSummaryDropsMacros() {
		Assertions.assertEquals(
			"Text red in panel under bold",
			KnownIssueUtil.getPlainSummary(
				"{noformat}x{noformat} Text {color:red}red{color} " +
					"{panel:title=Hi}in panel{panel} _under_ **bold**"));
	}

	@Test
	public void testGetPlainSummaryIsEmptyForNoDescription() {
		Assertions.assertEquals("", KnownIssueUtil.getPlainSummary(""));
		Assertions.assertEquals("", KnownIssueUtil.getPlainSummary(null));
	}

	@Test
	public void testGetPlainSummaryKeepsTheDollarSignOfAHeading() {
		Assertions.assertEquals(
			"Cost $1: Body",
			KnownIssueUtil.getPlainSummary("h2. Cost $1\nBody"));
	}

	@Test
	public void testGetPlainSummaryKeepsTheEndMarkOfAHeading() {
		Assertions.assertEquals(
			"Overview. Body here Notes: More",
			KnownIssueUtil.getPlainSummary(
				"h1. Overview.\nBody here\nh2. Notes:\nMore"));
		Assertions.assertEquals(
			"Question? Body",
			KnownIssueUtil.getPlainSummary("h3. Question?\nBody"));
	}

	@Test
	public void testGetPlainSummaryLeadsAHeadingIntoItsText() {
		Assertions.assertEquals(
			"Steps Heading: Text",
			KnownIssueUtil.getPlainSummary("Steps\r\nh3. Heading\r\nText"));
		Assertions.assertEquals(
			"Steps to reproduce: Run two nodes",
			KnownIssueUtil.getPlainSummary(
				"h3. Steps to reproduce\nRun two nodes"));
	}

	@Test
	public void testGetPlainSummaryReducesLinksAndFormattingToTheirText() {
		Assertions.assertEquals(
			"See [LPD-1] and docs with $1 cost",
			KnownIssueUtil.getPlainSummary(
				"See [LPD-1] and [docs|https://example.com/a?b=1] with $1 " +
					"cost"));
		Assertions.assertEquals(
			"Steps: Bold and the docs done.",
			KnownIssueUtil.getPlainSummary(
				"h2. Steps\n*Bold* and [the docs|https://example.com]\n" +
					"{code}secret{code} done."));
	}

	@Test
	public void testIsPublicKeyAcceptsOnlyLPDIssueKeys() {
		Assertions.assertFalse(KnownIssueUtil.isPublicKey(""));
		Assertions.assertFalse(KnownIssueUtil.isPublicKey("LPD-"));
		Assertions.assertTrue(KnownIssueUtil.isPublicKey("LPD-1"));
		Assertions.assertFalse(KnownIssueUtil.isPublicKey("LPD-1\n"));
		Assertions.assertTrue(KnownIssueUtil.isPublicKey("LPD-123456"));
		Assertions.assertFalse(KnownIssueUtil.isPublicKey("LPD-12A"));
		Assertions.assertFalse(KnownIssueUtil.isPublicKey("LPE-456"));
		Assertions.assertFalse(KnownIssueUtil.isPublicKey("XLPD-1"));
		Assertions.assertFalse(KnownIssueUtil.isPublicKey("lpd-1"));
		Assertions.assertFalse(KnownIssueUtil.isPublicKey(null));
	}

	private void _assertInProgress(String status) {
		JSONObject jsonObject = KnownIssueUtil.getFixStatus(
			_toIssueJSONObject("LPD-1", null, status, "2025.Q1.7"));

		Assertions.assertEquals(
			"in-progress", jsonObject.getString("fixStatus"));
		Assertions.assertEquals(1, jsonObject.length());
	}

	private JSONObject _toIssueJSONObject(
		String key, String resolution, String status, String... fixVersions) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"fixVersions", new JSONArray(fixVersions)
		).put(
			"key", key
		).put(
			"status", status
		);

		if (resolution != null) {
			jsonObject.put("resolution", resolution);
		}

		return jsonObject;
	}

	private static final String _WONT_FIX = "Won\u0027t Fix";

}