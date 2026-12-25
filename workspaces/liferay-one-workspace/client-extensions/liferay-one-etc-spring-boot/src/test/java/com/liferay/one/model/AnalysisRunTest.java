/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-ANALYSISRUN] AnalysisRun")
public class AnalysisRunTest {

	@Test
	public void testAdvanceStage() {
		AnalysisRun analysisRun = _createAnalysisRun();

		Assertions.assertFalse(
			analysisRun.advanceStage(AnalysisRun.STAGE_CHECKING_DOCUMENTATION));
		Assertions.assertTrue(
			analysisRun.advanceStage(
				AnalysisRun.STAGE_LOOKING_FOR_KNOWN_ISSUES));
		Assertions.assertEquals(
			AnalysisRun.STAGE_LOOKING_FOR_KNOWN_ISSUES, analysisRun.getStage());

		Assertions.assertTrue(
			analysisRun.advanceStage(AnalysisRun.STAGE_PREPARING_TICKET));

		Assertions.assertFalse(
			analysisRun.advanceStage(
				AnalysisRun.STAGE_LOOKING_FOR_KNOWN_ISSUES));
		Assertions.assertFalse(analysisRun.advanceStage("not-a-stage"));
		Assertions.assertFalse(analysisRun.advanceStage(null));
		Assertions.assertEquals(
			AnalysisRun.STAGE_PREPARING_TICKET, analysisRun.getStage());
	}

	@Test
	public void testAnalysisRun() {
		AnalysisRun analysisRun = new AnalysisRun("run-1", 42, "a@example.com");

		Assertions.assertFalse(analysisRun.isCompleted());

		List<String> matchKeys = analysisRun.getMatchKeys();

		Assertions.assertTrue(matchKeys.isEmpty());

		Assertions.assertNull(analysisRun.getResult());
		Assertions.assertEquals("run-1", analysisRun.getRunId());
		Assertions.assertEquals(
			AnalysisRun.STAGE_CHECKING_DOCUMENTATION, analysisRun.getStage());
		Assertions.assertEquals(42, analysisRun.getStartTime());
		Assertions.assertFalse(analysisRun.isStopped());
		Assertions.assertEquals("", analysisRun.getTriage());
		Assertions.assertEquals("a@example.com", analysisRun.getUserKey());
	}

	@Test
	public void testCompleteKeepsTheFirstResult() {
		AnalysisRun analysisRun = _createAnalysisRun();

		TicketAnalysisResult firstTicketAnalysisResult =
			TicketAnalysisResult.unavailable(String.valueOf(UUID.randomUUID()));

		Assertions.assertTrue(analysisRun.complete(firstTicketAnalysisResult));

		Assertions.assertTrue(analysisRun.isCompleted());

		Assertions.assertFalse(
			analysisRun.complete(
				TicketAnalysisResult.unavailable(
					String.valueOf(UUID.randomUUID()))));

		Assertions.assertSame(
			firstTicketAnalysisResult, analysisRun.getResult());
	}

	@Test
	public void testSetMatchKeys() {
		AnalysisRun analysisRun = _createAnalysisRun();

		List<String> matchKeys = new ArrayList<>(List.of("LPD-1", "LPD-2"));

		analysisRun.setMatchKeys(matchKeys);

		matchKeys.add("LPD-3");

		Assertions.assertEquals(
			List.of("LPD-1", "LPD-2"), analysisRun.getMatchKeys());

		analysisRun.setMatchKeys(List.of("LPD-9"));

		Assertions.assertEquals(List.of("LPD-9"), analysisRun.getMatchKeys());

		List<String> copiedMatchKeys = analysisRun.getMatchKeys();

		Assertions.assertThrows(
			UnsupportedOperationException.class,
			() -> copiedMatchKeys.add("LPD-4"));
	}

	@Test
	public void testSetTriage() {
		AnalysisRun analysisRun = _createAnalysisRun();

		analysisRun.setTriage("type: issue");

		Assertions.assertEquals("type: issue", analysisRun.getTriage());
	}

	@Test
	public void testStopDropsTheResultAndRefusesAnother() {
		AnalysisRun analysisRun = _createAnalysisRun();

		analysisRun.complete(
			TicketAnalysisResult.unavailable(
				String.valueOf(UUID.randomUUID())));

		analysisRun.stop();

		Assertions.assertFalse(analysisRun.isCompleted());
		Assertions.assertNull(analysisRun.getResult());
		Assertions.assertTrue(analysisRun.isStopped());

		Assertions.assertFalse(
			analysisRun.complete(
				TicketAnalysisResult.unavailable(
					String.valueOf(UUID.randomUUID()))));
	}

	private AnalysisRun _createAnalysisRun() {
		ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();

		return new AnalysisRun(
			String.valueOf(UUID.randomUUID()), threadLocalRandom.nextLong(),
			String.valueOf(UUID.randomUUID()));
	}

}