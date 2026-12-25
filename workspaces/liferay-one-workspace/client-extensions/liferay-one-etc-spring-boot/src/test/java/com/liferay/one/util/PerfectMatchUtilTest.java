/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-PERFECTMATCHUTIL] PerfectMatchUtil")
public class PerfectMatchUtilTest {

	@Test
	public void testGetKeysFromLastLine() {
		Assertions.assertEquals(
			List.of("LPD-12345"),
			PerfectMatchUtil.getKeys(
				"I found a known issue.\n\nPerfect match: LPD-12345"));
	}

	@Test
	public void testGetKeysFromLastPerfectMatchLine() {
		Assertions.assertEquals(
			List.of("LPD-2"),
			PerfectMatchUtil.getKeys(
				"Perfect match: LPD-1\nMore text\nPerfect match: LPD-2\nBye"));
		Assertions.assertEquals(
			List.of(),
			PerfectMatchUtil.getKeys(
				"Perfect match: LPD-1\nPerfect match: none"));
	}

	@Test
	public void testGetKeysFromLineWithCarriageReturn() {
		Assertions.assertEquals(
			List.of("LPD-5"),
			PerfectMatchUtil.getKeys("Text\r\nPerfect match: LPD-5\r\n"));
	}

	@Test
	public void testGetKeysFromMarkdownLine() {
		Assertions.assertEquals(
			List.of("LPD-123"),
			PerfectMatchUtil.getKeys("**Perfect match**: LPD-123"));
		Assertions.assertEquals(
			List.of("LPD-123"),
			PerfectMatchUtil.getKeys(
				"Text\n**Perfect match:** [LPD-123](https://example.com/x)"));
	}

	@Test
	public void testGetKeysInUpperCase() {
		Assertions.assertEquals(
			List.of("LPD-7", "LPE-8"),
			PerfectMatchUtil.getKeys("perfect match: lpd-7 and lpe-8"));
	}

	@Test
	public void testGetKeysKeepsOrderWithoutDuplicates() {
		Assertions.assertEquals(
			List.of("LPD-3", "LPD-1", "LPE-2"),
			PerfectMatchUtil.getKeys(
				"Perfect match: LPD-3, LPD-1, lpd-3, LPE-2"));
	}

	@Test
	public void testGetKeysSkipsLineWithoutKeyAndNone() {
		Assertions.assertEquals(
			List.of("LPD-1"),
			PerfectMatchUtil.getKeys(
				"Perfect match: LPD-1\nPerfect match: see below"));
	}

	@Test
	public void testGetKeysSkipsTextThatLooksLikeKey() {
		Assertions.assertEquals(
			List.of(),
			PerfectMatchUtil.getKeys("Perfect match: ABC-12 and XLPD-1"));
	}

	@Test
	public void testGetKeysWhenLineIsNoPerfectMatch() {
		Assertions.assertEquals(
			List.of(),
			PerfectMatchUtil.getKeys("No perfect match: LPD-1, LPD-2"));
	}

	@Test
	public void testGetKeysWhenLineIsNone() {
		Assertions.assertEquals(
			List.of(), PerfectMatchUtil.getKeys("Perfect match: None"));
		Assertions.assertEquals(
			List.of(), PerfectMatchUtil.getKeys("Perfect match: none"));
		Assertions.assertEquals(
			List.of(),
			PerfectMatchUtil.getKeys("Perfect match: none (closest: LPD-123)"));
	}

	@Test
	public void testGetKeysWhenPerfectMatchHasNoColon() {
		Assertions.assertEquals(
			List.of(),
			PerfectMatchUtil.getKeys(
				"There is a perfect match in LPD-1 and in LPD-2"));
	}

	@Test
	public void testGetKeysWhenPerfectMatchLineIsMissing() {
		Assertions.assertEquals(List.of(), PerfectMatchUtil.getKeys(""));
		Assertions.assertEquals(List.of(), PerfectMatchUtil.getKeys(" \n "));
		Assertions.assertEquals(
			List.of(), PerfectMatchUtil.getKeys("A text with LPD-1 in it"));
		Assertions.assertEquals(List.of(), PerfectMatchUtil.getKeys(null));
	}

}