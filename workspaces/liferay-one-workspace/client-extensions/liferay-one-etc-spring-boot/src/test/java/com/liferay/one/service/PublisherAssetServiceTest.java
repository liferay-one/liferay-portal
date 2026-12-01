/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.petra.string.StringBundler;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;

import java.net.URI;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * @author Beatriz Costa
 */
@DisplayName("[SVC-PUBLISHERASSETSERVICE] PublisherAssetService")
public class PublisherAssetServiceTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_publisherAssetService, "_commerceProductVirtualSettingsService",
			_commerceProductVirtualSettingsService);
	}

	@Test
	public void testDownloadPublisherAssetAttachmentWritesTheFile()
		throws Exception {

		HttpResponse<InputStream> httpResponse = Mockito.mock(
			HttpResponse.class);

		Mockito.when(
			httpResponse.body()
		).thenReturn(
			new ByteArrayInputStream("content".getBytes(StandardCharsets.UTF_8))
		);

		Mockito.when(
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				"/documents/7")
		).thenReturn(
			httpResponse
		);

		File file = _publisherAssetService.downloadPublisherAssetAttachment(
			_tempDirectoryPath,
			new JSONObject(
			).put(
				"sourceCode",
				new JSONObject(
				).put(
					"link",
					new JSONObject(
					).put(
						"href", "/documents/7"
					)
				).put(
					"name", "module.jar"
				)
			));

		Assertions.assertEquals(
			_tempDirectoryPath,
			file.toPath(
			).getParent());
		Assertions.assertEquals("content", Files.readString(file.toPath()));
	}

	@Test
	public void testFetchPublisherAssetReadsTheAttachments() throws Exception {
		_publisherAssetService.response = new JSONObject(
		).put(
			"id", 42
		).toString();

		JSONObject jsonObject = _publisherAssetService.fetchPublisherAsset(42);

		Assertions.assertEquals(42, jsonObject.getLong("id"));

		Assertions.assertEquals(
			List.of(
				"/o/c/publisherassets/42?nestedFields=" +
					"publisherAssetToAttachment"),
			_publisherAssetService.uris);
	}

	@Test
	public void testFetchPublisherAssetReturnsNullWhenNotFound()
		throws Exception {

		Assertions.assertNull(_publisherAssetService.fetchPublisherAsset(42));
	}

	@Test
	public void testGetPublisherAssetJSONObjectsFiltersByTheProductID()
		throws Exception {

		_publisherAssetService.response = _createItemsResponse(42);

		List<JSONObject> jsonObjects =
			_publisherAssetService.getPublisherAssetJSONObjects(10, 11);

		Assertions.assertEquals(1, jsonObjects.size());

		JSONObject jsonObject = jsonObjects.get(0);

		Assertions.assertEquals(42, jsonObject.getLong("id"));

		Assertions.assertEquals(
			List.of(_getPublisherAssetsURI("CProductId", 11)),
			_publisherAssetService.uris);
	}

	@Test
	public void testGetPublisherAssetJSONObjectsWithoutProductIDField()
		throws Exception {

		_publisherAssetService.badRequestFieldName =
			"r_productEntryToPublisherAsset_CProductId";
		_publisherAssetService.response = _createItemsResponse(42);

		List<JSONObject> jsonObjects =
			_publisherAssetService.getPublisherAssetJSONObjects(10, 11);

		Assertions.assertEquals(1, jsonObjects.size());

		Assertions.assertEquals(
			List.of(
				_getPublisherAssetsURI("CProductId", 11),
				_getPublisherAssetsURI("CPDefinitionId", 10)),
			_publisherAssetService.uris);
	}

	@Test
	public void testPatchPublisherAssetAttachmentProcessed() throws Exception {
		_publisherAssetService.patchPublisherAssetAttachmentProcessed(7);

		Assertions.assertEquals(
			List.of("/o/c/publisherassetattachments/7"),
			_publisherAssetService.uris);

		Assertions.assertTrue(
			new JSONObject(
				_publisherAssetService.body
			).getBoolean(
				"processed"
			));
	}

	private String _createItemsResponse(long id) {
		return new JSONObject(
		).put(
			"items",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"id", id
				)
			)
		).toString();
	}

	private String _getPublisherAssetsURI(String fieldSuffix, long id) {
		return StringBundler.concat(
			"/o/c/publisherassets?page=1&pageSize=500&filter=",
			"r_productEntryToPublisherAsset_", fieldSuffix, " eq '", id,
			"'&nestedFields=publisherAssetToAttachment");
	}

	private final CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService = Mockito.mock(
			CommerceProductVirtualSettingsService.class);
	private final TestPublisherAssetService _publisherAssetService =
		new TestPublisherAssetService();

	@TempDir
	private Path _tempDirectoryPath;

	private static class TestPublisherAssetService
		extends PublisherAssetService {

		@Override
		protected String fetch(String authorization, URI uri) {
			uris.add(_toString(uri));

			return response;
		}

		@Override
		protected String get(String authorization, URI uri) {
			String uriString = _toString(uri);

			uris.add(uriString);

			if ((badRequestFieldName != null) &&
				uriString.contains(badRequestFieldName)) {

				throw WebClientResponseException.create(
					HttpStatus.BAD_REQUEST.value(), "Bad Request", null, null,
					null);
			}

			return response;
		}

		@Override
		protected String getAuthorization() {
			return "Bearer test";
		}

		@Override
		protected String getAuthorization(Jwt jwt) {
			return "Bearer test";
		}

		@Override
		protected String patch(String authorization, String body, URI uri) {
			this.body = body;

			uris.add(_toString(uri));

			return "{}";
		}

		protected String badRequestFieldName;
		protected String body;
		protected String response;
		protected final List<String> uris = new ArrayList<>();

		private String _toString(URI uri) {
			if (uri.getQuery() == null) {
				return uri.getPath();
			}

			return uri.getPath() + "?" + uri.getQuery();
		}

	}

}