/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-RELEASENOTES] ReleaseNotes")
public class ReleaseNotesTest {

	@Test
	public void testGetIssueKeysAnswersACopyOfTheKeys() {
		Set<String> issueKeys = new HashSet<>(Set.of("LPD-1"));

		ReleaseNotes releaseNotes = new ReleaseNotes(
			issueKeys, "https://releases.example.com/notes", "2026.Q1.1");

		issueKeys.add("LPD-2");

		Assertions.assertEquals(Set.of("LPD-1"), releaseNotes.getIssueKeys());
		Assertions.assertEquals(
			"https://releases.example.com/notes", releaseNotes.getURL());
		Assertions.assertEquals("2026.Q1.1", releaseNotes.getVersion());
	}

	@Test
	public void testHasIssueKeyIgnoresCaseAndSpaces() {
		ReleaseNotes releaseNotes = new ReleaseNotes(
			Set.of("LPD-1", "LPD-22"), String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));

		Assertions.assertFalse(releaseNotes.hasIssueKey(""));
		Assertions.assertTrue(releaseNotes.hasIssueKey(" lpd-22 "));
		Assertions.assertTrue(releaseNotes.hasIssueKey("LPD-1"));
		Assertions.assertFalse(releaseNotes.hasIssueKey("LPD-2"));
		Assertions.assertFalse(releaseNotes.hasIssueKey(null));
	}

}