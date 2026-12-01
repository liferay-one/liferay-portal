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
 * @author Beatriz Costa
 */
@DisplayName("[CLS-LIFERAYVERSIONUTIL] LiferayVersionUtil")
public class LiferayVersionUtilTest {

	@Test
	public void testCompactAllVersions() {
		Assertions.assertEquals(
			"71-74,2023Q3-2026Q3",
			LiferayVersionUtil.compact(
				List.of(
					"71", "72", "73", "74", "2023Q3", "2023Q4", "2024Q1",
					"2024Q2", "2024Q3", "2024Q4", "2025Q1", "2025Q2", "2025Q3",
					"2025Q4", "2026Q1", "2026Q2", "2026Q3")));
	}

	@Test
	public void testCompactEverySecondVersion() {
		Assertions.assertEquals(
			"71,73,2023Q3,2024Q1,2024Q3,2025Q1,2025Q3,2026Q1,2026Q3",
			LiferayVersionUtil.compact(
				List.of(
					"71", "73", "2023Q3", "2024Q1", "2024Q3", "2025Q1",
					"2025Q3", "2026Q1", "2026Q3")));
	}

	@Test
	public void testCompactIgnoresDuplicatesAndOrder() {
		Assertions.assertEquals(
			"2025Q1-2025Q3",
			LiferayVersionUtil.compact(
				List.of("2025Q3", "2025Q1", "2025q2", "2025Q1")));
	}

	@Test
	public void testCompactRunAcrossYears() {
		Assertions.assertEquals(
			"2024Q3-2025Q2",
			LiferayVersionUtil.compact(
				List.of("2024Q3", "2024Q4", "2025Q1", "2025Q2")));
	}

	@Test
	public void testCompactRunInOneYear() {
		Assertions.assertEquals(
			"2025Q1-2025Q4",
			LiferayVersionUtil.compact(
				List.of("2025Q1", "2025Q2", "2025Q3", "2025Q4")));
	}

	@Test
	public void testCompactSingleVersionAndRun() {
		Assertions.assertEquals(
			"2024Q1,2025Q1-2025Q3",
			LiferayVersionUtil.compact(
				List.of("2024Q1", "2025Q1", "2025Q2", "2025Q3")));
	}

	@Test
	public void testCompactThrowsForUnknownKey() {
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> LiferayVersionUtil.compact(List.of("2025Q1", "2025.Q2")));
	}

	@Test
	public void testCompactUsesNoRunAcrossFamilies() {
		Assertions.assertEquals(
			"73-74,2023Q3",
			LiferayVersionUtil.compact(List.of("73", "74", "2023Q3")));
	}

	@Test
	public void testContainsKeyInRange() {
		Assertions.assertTrue(
			LiferayVersionUtil.contains("2024Q3-2025Q2", "2024Q3"));
		Assertions.assertTrue(
			LiferayVersionUtil.contains("2024Q3-2025Q2", "2025Q1"));
		Assertions.assertTrue(
			LiferayVersionUtil.contains("2024Q3-2025Q2", "2025Q2"));
		Assertions.assertTrue(
			LiferayVersionUtil.contains("71-74,2023Q3-2026Q3", "73"));
	}

	@Test
	public void testContainsKeyOutsideRange() {
		Assertions.assertFalse(
			LiferayVersionUtil.contains("2024Q3-2025Q2", "2024Q2"));
		Assertions.assertFalse(
			LiferayVersionUtil.contains("2024Q3-2025Q2", "2025Q3"));
		Assertions.assertFalse(LiferayVersionUtil.contains("71-74", "2023Q3"));
	}

	@Test
	public void testContainsSingleKey() {
		Assertions.assertTrue(
			LiferayVersionUtil.contains("2024Q1,2025Q1-2025Q3", "2024Q1"));
		Assertions.assertFalse(
			LiferayVersionUtil.contains("2024Q1,2025Q1-2025Q3", "2024Q2"));
	}

	@Test
	public void testContainsWithInvalidValues() {
		Assertions.assertFalse(LiferayVersionUtil.contains(null, "2025Q1"));
		Assertions.assertFalse(LiferayVersionUtil.contains("2025Q1", ""));
		Assertions.assertFalse(LiferayVersionUtil.contains("7.4", "74"));
		Assertions.assertFalse(
			LiferayVersionUtil.contains("2025.Q1.5", "2025Q1"));
	}

	@Test
	public void testGetLatestOrdinal() {
		long latestOrdinal = LiferayVersionUtil.getLatestOrdinal(
			"71-74,2023Q3-2025Q4", "2026Q4");

		Assertions.assertEquals(
			LiferayVersionUtil.getLatestOrdinal("2023Q3-2025Q4", "2026Q4"),
			latestOrdinal);
		Assertions.assertTrue(
			latestOrdinal > LiferayVersionUtil.getLatestOrdinal(
				"2023Q3-2025Q3", "2026Q4"));

		Assertions.assertEquals(
			LiferayVersionUtil.getLatestOrdinal("74", "74"),
			LiferayVersionUtil.getLatestOrdinal("71-74,2023Q3-2025Q4", "72"));
		Assertions.assertEquals(
			LiferayVersionUtil.getLatestOrdinal("2025Q4", ""),
			LiferayVersionUtil.getLatestOrdinal("71-74,2023Q3-2025Q4", ""));
		Assertions.assertEquals(
			-1, LiferayVersionUtil.getLatestOrdinal("71-74", "2026Q4"));
		Assertions.assertEquals(
			-1, LiferayVersionUtil.getLatestOrdinal("2025Q1", "6.2"));
		Assertions.assertEquals(
			-1, LiferayVersionUtil.getLatestOrdinal(null, "2025Q1"));
	}

	@Test
	public void testGetOrdinal() {
		long ordinal = LiferayVersionUtil.getOrdinal("2023Q4");

		Assertions.assertEquals(
			ordinal + 1, LiferayVersionUtil.getOrdinal("2024q1"));
		Assertions.assertTrue(ordinal > LiferayVersionUtil.getOrdinal("74"));

		Assertions.assertEquals(-1, LiferayVersionUtil.getOrdinal("7.4"));
		Assertions.assertEquals(-1, LiferayVersionUtil.getOrdinal(""));
	}

	@Test
	public void testIsVersionList() {
		Assertions.assertTrue(
			LiferayVersionUtil.isVersionList("71-74,2023Q3-2026Q3"));
		Assertions.assertTrue(LiferayVersionUtil.isVersionList("2025Q2"));
		Assertions.assertFalse(LiferayVersionUtil.isVersionList("7.4"));
		Assertions.assertFalse(LiferayVersionUtil.isVersionList("2025.Q2.3"));
		Assertions.assertFalse(LiferayVersionUtil.isVersionList("74-2023Q3"));
		Assertions.assertFalse(
			LiferayVersionUtil.isVersionList("2023Q3-2024Q1-2024Q2"));
		Assertions.assertFalse(LiferayVersionUtil.isVersionList(""));
		Assertions.assertFalse(LiferayVersionUtil.isVersionList(null));
	}

	@Test
	public void testToVersionKey() {
		Assertions.assertEquals(
			"2025Q2", LiferayVersionUtil.toVersionKey("2025.Q2.3"));
		Assertions.assertEquals(
			"2025Q2", LiferayVersionUtil.toVersionKey("2025.q2"));
		Assertions.assertEquals(
			"74", LiferayVersionUtil.toVersionKey("7.4.13-u102"));
		Assertions.assertEquals("73", LiferayVersionUtil.toVersionKey("7.3"));
		Assertions.assertEquals("", LiferayVersionUtil.toVersionKey("6.2"));
		Assertions.assertEquals("", LiferayVersionUtil.toVersionKey("7.10"));
		Assertions.assertEquals("", LiferayVersionUtil.toVersionKey(""));
		Assertions.assertEquals("", LiferayVersionUtil.toVersionKey(null));
	}

}