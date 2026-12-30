/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.Environment;

import java.net.URI;

import java.nio.charset.StandardCharsets;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * @author Amos Fong
 */
public class EnvironmentClusterServiceTest {

	@BeforeEach
	public void setUp() {
		_environmentClusterService = new TestEnvironmentClusterService();
	}

	@Test
	public void testDeleteStoppedEnvironmentClusters() throws Exception {
		_environmentClusterService.items.addAll(
			List.of(
				new JSONObject(
				).put(
					"id", 1L
				),
				new JSONObject(
				).put(
					"id", 2L
				)));
		_environmentClusterService.notFoundURI = _getEnvironmentClusterURI(1L);

		Instant startInstant = Instant.now();

		_environmentClusterService.deleteStoppedEnvironmentClusters();

		Instant endInstant = Instant.now();

		Assertions.assertEquals(
			List.of(
				_getEnvironmentClusterURI(1L), _getEnvironmentClusterURI(2L)),
			_environmentClusterService.deleteURIs);

		String filterString = _environmentClusterService.filterString;

		Assertions.assertTrue(filterString.startsWith("lastCheckInDate lt "));

		Instant lastCheckInDateInstant = Instant.parse(
			filterString.substring("lastCheckInDate lt ".length()));

		Assertions.assertEquals(0, lastCheckInDateInstant.getNano());
		Assertions.assertFalse(
			lastCheckInDateInstant.isBefore(
				startInstant.minus(
					Duration.ofDays(30)
				).truncatedTo(
					ChronoUnit.SECONDS
				)));
		Assertions.assertFalse(
			lastCheckInDateInstant.isAfter(
				endInstant.minus(Duration.ofDays(30))));
	}

	@Test
	public void testGetRunningBootIds() throws Exception {
		_environmentClusterService.items.addAll(
			List.of(
				new JSONObject(
				).put(
					"bootId", "BOOT-1"
				),
				new JSONObject(
				).put(
					"bootId", "BOOT-2"
				)));

		Instant startInstant = Instant.now();

		Assertions.assertEquals(
			Set.of("BOOT-1", "BOOT-2"),
			_environmentClusterService.getRunningBootIds(
				List.of(
					_createEnvironment(),
					_createEnvironment("DXPE-2", 2001L))));

		Instant endInstant = Instant.now();

		String filterString = _environmentClusterService.filterString;

		Assertions.assertTrue(
			filterString.endsWith(
				") and (r_environmentToEnvironmentCluster_c_environmentId eq " +
					"'2000' or r_environmentToEnvironmentCluster_c_" +
						"environmentId eq '2001')"));

		Instant lastCheckInDateInstant = Instant.parse(
			filterString.substring(
				"(lastCheckInDate ge ".length(), filterString.indexOf(")")));

		Assertions.assertEquals(0, lastCheckInDateInstant.getNano());
		Assertions.assertFalse(
			lastCheckInDateInstant.isBefore(
				startInstant.minus(
					Duration.ofHours(7)
				).truncatedTo(
					ChronoUnit.SECONDS
				)));
		Assertions.assertFalse(
			lastCheckInDateInstant.isAfter(
				endInstant.minus(Duration.ofHours(7))));
	}

	@Test
	public void testGetRunningBootIdsWithoutEnvironments() throws Exception {
		Assertions.assertEquals(
			Set.of(), _environmentClusterService.getRunningBootIds(List.of()));

		Assertions.assertNull(_environmentClusterService.filterString);
	}

	@Test
	public void testUpdateCheckIn() throws Exception {
		_environmentClusterService.updateCheckIn(
			"BOOT-1", 2, _createEnvironment(), "dxp-prod-01.example.com",
			"INSTALLATION-1", Instant.parse("2027-01-02T03:04:05.123456789Z"),
			"2027.q1.0", Instant.parse("2027-01-01T00:00:00.5Z"));

		Assertions.assertEquals(
			URI.create(
				"/o/c/environmentclusters/by-external-reference-code" +
					"/DXPE-1_BOOT-1"),
			_environmentClusterService.putURI);

		JSONObject jsonObject = new JSONObject(
			_environmentClusterService.putBody);

		Assertions.assertEquals("BOOT-1", jsonObject.getString("bootId"));
		Assertions.assertEquals(2, jsonObject.getInt("clusterNodeCount"));
		Assertions.assertEquals(
			"dxp-prod-01.example.com", jsonObject.getString("hostName"));
		Assertions.assertEquals(
			"INSTALLATION-1", jsonObject.getString("installationId"));
		Assertions.assertEquals(
			"2027-01-02T03:04:05Z", jsonObject.getString("lastCheckInDate"));
		Assertions.assertEquals(
			"2027.q1.0", jsonObject.getString("productVersion"));
		Assertions.assertEquals(
			2000L,
			jsonObject.getLong(
				"r_environmentToEnvironmentCluster_c_environmentId"));
		Assertions.assertEquals(
			"2027-01-01T00:00:00Z", jsonObject.getString("startDate"));
	}

	@Test
	public void testUpdateCheckInWithoutOptionalValues() throws Exception {
		_environmentClusterService.updateCheckIn(
			"BOOT-1", null, _createEnvironment(), null, "INSTALLATION-1",
			Instant.parse("2027-01-02T03:04:05Z"), null, null);

		JSONObject jsonObject = new JSONObject(
			_environmentClusterService.putBody);

		Assertions.assertEquals("BOOT-1", jsonObject.getString("bootId"));
		Assertions.assertFalse(jsonObject.has("clusterNodeCount"));
		Assertions.assertFalse(jsonObject.has("hostName"));
		Assertions.assertFalse(jsonObject.has("productVersion"));
		Assertions.assertFalse(jsonObject.has("startDate"));
	}

	private Environment _createEnvironment() {
		return _createEnvironment("DXPE-1", 2000L);
	}

	private Environment _createEnvironment(
		String externalReferenceCode, long id) {

		return new Environment(
			new JSONObject(
			).put(
				"externalReferenceCode", externalReferenceCode
			).put(
				"id", id
			));
	}

	private URI _getEnvironmentClusterURI(long environmentClusterId) {
		return URI.create("/o/c/environmentclusters/" + environmentClusterId);
	}

	private TestEnvironmentClusterService _environmentClusterService;

	private static class TestEnvironmentClusterService
		extends EnvironmentClusterService {

		public final List<URI> deleteURIs = new ArrayList<>();
		public String filterString;
		public final List<JSONObject> items = new ArrayList<>();
		public URI notFoundURI;
		public String putBody;
		public URI putURI;

		@Override
		protected String delete(String authorization, String body, URI uri) {
			deleteURIs.add(uri);

			if (uri.equals(notFoundURI)) {
				throw WebClientResponseException.create(
					HttpStatus.NOT_FOUND.value(), "Not Found",
					new HttpHeaders(), new byte[0], StandardCharsets.UTF_8);
			}

			return "{}";
		}

		@Override
		protected <T> List<T> getAllProjectedItems(
			String path, String fields, String filterString,
			Function<JSONObject, T> function) {

			this.filterString = filterString;

			List<T> list = new ArrayList<>();

			for (JSONObject jsonObject : items) {
				list.add(function.apply(jsonObject));
			}

			return list;
		}

		@Override
		protected String getAuthorization() {
			return "Bearer test";
		}

		@Override
		protected String put(String authorization, String body, URI uri) {
			putBody = body;
			putURI = uri;

			return "{}";
		}

	}

}