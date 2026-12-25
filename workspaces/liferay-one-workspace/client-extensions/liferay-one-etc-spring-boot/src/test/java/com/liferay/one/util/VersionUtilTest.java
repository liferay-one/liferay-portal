/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-VERSIONUTIL] VersionUtil")
public class VersionUtilTest {

	@Test
	public void testIsVersionGivenAcceptsAnyTextWithANumber() {
		Assertions.assertTrue(VersionUtil.isVersionGiven("2025.Q3.5"));
		Assertions.assertTrue(VersionUtil.isVersionGiven("6.2 SP20"));
		Assertions.assertTrue(
			VersionUtil.isVersionGiven("DXP 7.0 fix pack 102"));
		Assertions.assertTrue(VersionUtil.isVersionGiven("U112"));
	}

	@Test
	public void testIsVersionGivenRejectsEmptyTextAndPlaceholders() {
		Assertions.assertFalse(VersionUtil.isVersionGiven(""));
		Assertions.assertFalse(VersionUtil.isVersionGiven("  "));
		Assertions.assertFalse(VersionUtil.isVersionGiven("-"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("?"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("TBD"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("Unspecified"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("n/a"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("na"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("none"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("not confirmed"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("not given"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("not provided"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("not specified"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("same"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("unknown"));
		Assertions.assertFalse(VersionUtil.isVersionGiven("yes"));
		Assertions.assertFalse(VersionUtil.isVersionGiven(null));
	}

	@Test
	public void testNormalizeVersionAddsTheDefaultMicroOf74ForAnUpdate() {
		Assertions.assertEquals(
			"7.4.13.u112", VersionUtil.normalizeVersion("7.4 Update 112"));
		Assertions.assertEquals(
			"7.4.13.u7", VersionUtil.normalizeVersion("7.4-u7"));
		Assertions.assertEquals(
			"7.4.13.u9", VersionUtil.normalizeVersion("Version 7.4 U 9"));
	}

	@Test
	public void testNormalizeVersionDropsTheLTSSuffixAndTheMarkdown() {
		Assertions.assertEquals(
			"2025.Q3.5", VersionUtil.normalizeVersion("**2025.Q3.5**"));
		Assertions.assertEquals(
			"2025.Q3.5", VersionUtil.normalizeVersion("DXP 2025.Q3.5 LTS"));
	}

	@Test
	public void testNormalizeVersionIgnoresTheCaseOfTheQuarter() {
		Assertions.assertEquals(
			"2025.Q1.7", VersionUtil.normalizeVersion("2025.q1.7"));
	}

	@Test
	public void testNormalizeVersionIsEmptyForTextWithoutAKnownFormat() {
		Assertions.assertEquals("", VersionUtil.normalizeVersion(""));
		Assertions.assertEquals("", VersionUtil.normalizeVersion("17.4"));
		Assertions.assertEquals("", VersionUtil.normalizeVersion("6.2 SP20"));
		Assertions.assertEquals("", VersionUtil.normalizeVersion("unknown"));
		Assertions.assertEquals("", VersionUtil.normalizeVersion(null));
	}

	@Test
	public void testNormalizeVersionKeepsTheMicroOfAnUpdate() {
		Assertions.assertEquals(
			"7.4.13.u100", VersionUtil.normalizeVersion("7.4.13 update 100"));
		Assertions.assertEquals(
			"7.4.13.u112", VersionUtil.normalizeVersion("7.4.13.u112"));
	}

	@Test
	public void testNormalizeVersionLeavesTheMicroOutForAnUpdateOfAnother7X() {
		Assertions.assertEquals(
			"7.3.u5", VersionUtil.normalizeVersion("7.3 Update 5"));
	}

	@Test
	public void testNormalizeVersionReadsAQuarterlyReleaseWithoutAPatch() {
		Assertions.assertEquals(
			"2024.Q4.12", VersionUtil.normalizeVersion("2024.Q4.12"));
		Assertions.assertEquals(
			"2025.Q3", VersionUtil.normalizeVersion("2025 Q3"));
		Assertions.assertEquals(
			"2025.Q3", VersionUtil.normalizeVersion("2025-Q3"));
	}

	@Test
	public void testNormalizeVersionReadsASevenXVersion() {
		Assertions.assertEquals(
			"7.3.10", VersionUtil.normalizeVersion("7.3.10"));
		Assertions.assertEquals("7.4", VersionUtil.normalizeVersion("7.4"));
		Assertions.assertEquals(
			"7.4.13", VersionUtil.normalizeVersion("7.4.13"));
		Assertions.assertEquals(
			"7.0", VersionUtil.normalizeVersion("DXP 7.0 fix pack 102"));
	}

}