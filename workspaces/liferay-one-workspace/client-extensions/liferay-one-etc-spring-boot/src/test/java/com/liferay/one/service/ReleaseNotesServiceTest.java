/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.ReleaseNotes;

import java.io.IOException;

import java.net.URI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-RELEASENOTESSERVICE] ReleaseNotesService")
public class ReleaseNotesServiceTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_testService, "_releasesURL", "https://releases.example.com/");
		ReflectionTestUtils.setField(_testService, "_timeoutSeconds", 5L);

		_testService.responses.put(
			"https://releases.example.com/dxp/2026.q1.13-lts/release-notes.txt",
			"LPD-100, lpd-101\nLPS-5 LPD-102, LPE-7");
		_testService.responses.put(
			"https://releases.example.com/dxp/2026.q2.1/release-notes.txt",
			"LPD-200");
		_testService.responses.put(
			"https://releases.example.com/releases.json",
			_createReleasesJSON(
				_createReleaseJSON("dxp", "/dxp/2026.q1.13-lts/", "2026.q1.13"),
				_createReleaseJSON("dxp", "/dxp/2026.q2.1", "2026.q2.1"),
				_createReleaseJSON(
					"portal", "/portal/7.4.3.132-ga132", "7.4.3.132")));
	}

	@Test
	public void testGetReleaseNotesIsNullWhenItIsNotInTime() {
		ReflectionTestUtils.setField(_testService, "_timeoutSeconds", 1L);

		_testService.delay = 3000;

		long start = System.currentTimeMillis();

		Assertions.assertNull(_testService.getReleaseNotes("2026.Q1.13"));
		Assertions.assertTrue((System.currentTimeMillis() - start) < 2500);
	}

	@Test
	public void testGetReleaseNotesIsNullWhenTheIndexFails() {
		_testService.failures.add("https://releases.example.com/releases.json");

		Assertions.assertNull(_testService.getReleaseNotes("2026.Q1.13"));
	}

	@Test
	public void testGetReleaseNotesIsNullWhenTheNotesFail() {
		_testService.failures.add(
			"https://releases.example.com/dxp/2026.q2.1/release-notes.txt");

		Assertions.assertNull(_testService.getReleaseNotes("2026.Q2.1"));
	}

	@Test
	public void testGetReleaseNotesIsNullWhenTheNotesHaveNoIssues() {
		_testService.responses.put(
			"https://releases.example.com/dxp/2026.q2.1/release-notes.txt",
			"LPS-1, LPE-2 and nothing else");

		Assertions.assertNull(_testService.getReleaseNotes("2026.Q2.1"));
	}

	@Test
	public void testGetReleaseNotesIsNullWhenTheReleaseIsUnknown() {
		Assertions.assertNull(_testService.getReleaseNotes("2026.Q3.9"));
		Assertions.assertEquals(
			List.of("https://releases.example.com/releases.json"),
			_testService.requests);
	}

	@Test
	public void testGetReleaseNotesIsNullWhenTheURLIsNotWeb() {
		_testService.responses.put(
			"https://releases.example.com/releases.json",
			_createReleasesJSON(
				_createReleaseJSON("dxp", "file:///etc", "2026.q4.1")));

		Assertions.assertNull(_testService.getReleaseNotes("2026.Q4.1"));
		Assertions.assertEquals(
			List.of("https://releases.example.com/releases.json"),
			_testService.requests);
	}

	@Test
	public void testGetReleaseNotesKeepsTheLatestNotesOnly() {
		Map<String, String> responses = _testService.responses;

		JSONArray releasesJSONArray = new JSONArray();

		for (int i = 1; i <= 31; i++) {
			releasesJSONArray.put(
				new JSONObject(
					_createReleaseJSON(
						"dxp", "/dxp/2026.q1." + i, "2026.q1." + i)));

			responses.put(
				"https://releases.example.com/dxp/2026.q1." + i +
					"/release-notes.txt",
				"LPD-" + i);
		}

		responses.put(
			"https://releases.example.com/releases.json",
			releasesJSONArray.toString());

		for (int i = 1; i <= 31; i++) {
			Assertions.assertNotNull(
				_testService.getReleaseNotes("2026.Q1." + i));
		}

		_testService.requests.clear();

		Assertions.assertNotNull(_testService.getReleaseNotes("2026.Q1.2"));
		Assertions.assertNotNull(_testService.getReleaseNotes("2026.Q1.31"));

		Assertions.assertEquals(List.of(), _testService.requests);

		Assertions.assertNotNull(_testService.getReleaseNotes("2026.Q1.1"));

		Assertions.assertEquals(
			List.of(
				"https://releases.example.com/dxp/2026.q1.1/release-notes.txt"),
			_testService.requests);
	}

	@Test
	public void testGetReleaseNotesReadsTheIssuesOfTheExactVersion() {
		ReleaseNotes releaseNotes = _testService.getReleaseNotes("2026.Q1.13");

		Assertions.assertEquals(
			Set.of("LPD-100", "LPD-101", "LPD-102"),
			releaseNotes.getIssueKeys());
		Assertions.assertEquals(
			"https://releases.example.com/dxp/2026.q1.13-lts/release-notes.txt",
			releaseNotes.getURL());
		Assertions.assertEquals("2026.Q1.13", releaseNotes.getVersion());
		Assertions.assertTrue(releaseNotes.hasIssueKey("LPD-101"));
		Assertions.assertFalse(releaseNotes.hasIssueKey("LPE-7"));

		Assertions.assertEquals(
			List.of(
				"https://releases.example.com/releases.json",
				"https://releases.example.com/dxp/2026.q1.13-lts" +
					"/release-notes.txt"),
			_testService.requests);
	}

	@Test
	public void testGetReleaseNotesRefusesAVersionThatIsNotExact() {
		_assertGetReleaseNotesIsNull("  ");
		_assertGetReleaseNotesIsNull("");
		_assertGetReleaseNotesIsNull("2026");
		_assertGetReleaseNotesIsNull("2026.Q1");
		_assertGetReleaseNotesIsNull("7.4.13-u100");
		_assertGetReleaseNotesIsNull("DXP");
		_assertGetReleaseNotesIsNull("latest");
		_assertGetReleaseNotesIsNull(null);

		Assertions.assertEquals(List.of(), _testService.requests);
	}

	@Test
	public void testGetReleaseNotesTakesTheIndexVersionInOtherSpellings() {
		_testService.responses.put(
			"https://releases.example.com/dxp/lts-13/release-notes.txt",
			"LPD-1");
		_testService.responses.put(
			"https://releases.example.com/releases.json",
			_createReleasesJSON(
				_createReleaseJSON("dxp", "/dxp/lts-13", "2026.Q1.13-LTS")));

		ReleaseNotes releaseNotes = _testService.getReleaseNotes("2026.q1.13");

		Assertions.assertEquals("2026.Q1.13", releaseNotes.getVersion());
	}

	@Test
	public void testGetReleaseNotesUsesTheCachesOfTheIndexAndTheNotes() {
		Assertions.assertNotNull(_testService.getReleaseNotes("2026.Q1.13"));
		Assertions.assertNotNull(_testService.getReleaseNotes("2026.Q1.13"));
		Assertions.assertNotNull(_testService.getReleaseNotes("2026.Q2.1"));

		Assertions.assertEquals(
			List.of(
				"https://releases.example.com/releases.json",
				"https://releases.example.com/dxp/2026.q1.13-lts" +
					"/release-notes.txt",
				"https://releases.example.com/dxp/2026.q2.1/release-notes.txt"),
			_testService.requests);
	}

	private void _assertGetReleaseNotesIsNull(String version) {
		Assertions.assertNull(_testService.getReleaseNotes(version));
	}

	private String _createReleaseJSON(
		String product, String url, String version) {

		return new JSONObject(
		).put(
			"product", product
		).put(
			"targetPlatformVersion", version
		).put(
			"url",
			url.startsWith("/") ? "https://releases.example.com" + url : url
		).toString();
	}

	private String _createReleasesJSON(String... releases) {
		JSONArray jsonArray = new JSONArray();

		for (String release : releases) {
			jsonArray.put(new JSONObject(release));
		}

		return jsonArray.toString();
	}

	private final TestService _testService = new TestService();

	private static class TestService extends ReleaseNotesService {

		public long delay;
		public final List<String> failures = new ArrayList<>();
		public final List<String> requests = new ArrayList<>();
		public final Map<String, String> responses = new HashMap<>();

		@Override
		protected String fetchText(URI uri) throws Exception {
			String url = uri.toString();

			if (delay > 0) {
				Thread.sleep(delay);
			}

			requests.add(url);

			if (failures.contains(url) || !responses.containsKey(url)) {
				throw new IOException(String.valueOf(UUID.randomUUID()));
			}

			return responses.get(url);
		}

	}

}