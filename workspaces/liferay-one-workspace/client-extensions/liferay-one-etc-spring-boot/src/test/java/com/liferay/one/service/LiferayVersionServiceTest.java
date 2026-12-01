/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import java.net.URI;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Beatriz Costa
 */
@DisplayName("[SVC-LIFERAYVERSIONSERVICE] LiferayVersionService")
public class LiferayVersionServiceTest {

	@Test
	public void testGetVersionListCompactsTheVersionKeys() throws Exception {
		Assertions.assertEquals(
			"74,2025Q1-2025Q3",
			_liferayVersionService.getVersionList(
				_liferayVersionService.getVersionKeys(),
				"2025 Q1,2025 Q2, 2025 Q3,7.4"));

		Assertions.assertEquals(
			List.of(
				"/o/headless-admin-list-type/v1.0/list-type-definitions" +
					"/by-external-reference-code/LIFERAY-VERSIONS" +
						"/list-type-entries"),
			_liferayVersionService.paths);
	}

	@Test
	public void testGetVersionListThrowsForUnknownName() throws Exception {
		Map<String, String> versionKeys =
			_liferayVersionService.getVersionKeys();

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _liferayVersionService.getVersionList(
				versionKeys, "2025 Q1,2099 Q1"));
	}

	@Test
	public void testGetVersionListThrowsWithoutVersions() throws Exception {
		Map<String, String> versionKeys =
			_liferayVersionService.getVersionKeys();

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _liferayVersionService.getVersionList(versionKeys, ""));
	}

	private final TestLiferayVersionService _liferayVersionService =
		new TestLiferayVersionService();

	private static class TestLiferayVersionService
		extends LiferayVersionService {

		@Override
		protected String get(String authorization, URI uri) {
			paths.add(uri.getPath());

			JSONArray jsonArray = new JSONArray();

			for (String[] entry : _ENTRIES) {
				jsonArray.put(
					new JSONObject(
					).put(
						"key", entry[0]
					).put(
						"name", entry[1]
					));
			}

			return new JSONObject(
			).put(
				"items", jsonArray
			).toString();
		}

		@Override
		protected String getAuthorization() {
			return "Bearer test";
		}

		protected final List<String> paths = new ArrayList<>();

		private static final String[][] _ENTRIES = {
			{"74", "7.4"}, {"2025Q1", "2025 Q1"}, {"2025Q2", "2025 Q2"},
			{"2025Q3", "2025 Q3"}
		};

	}

}