/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.PublisherAssetAttachment;

import java.net.URI;
import java.net.URLDecoder;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * @author Amos Fong
 */
public class PublisherAssetAttachmentServiceTest {

	@Test
	public void testFetchPublisherAssetAttachment() throws Exception {
		_testPublisherAssetAttachmentService.response = _createItemsJSON(
			new JSONObject(
			).put(
				"id", 1L
			).put(
				"sha256Checksum", "checksum"
			).put(
				"virtualEntryId", 300L
			));

		PublisherAssetAttachment publisherAssetAttachment =
			_testPublisherAssetAttachmentService.fetchPublisherAssetAttachment(
				300L);

		Assertions.assertEquals(1L, publisherAssetAttachment.getId());
		Assertions.assertEquals(
			"checksum", publisherAssetAttachment.getSHA256Checksum());
		Assertions.assertEquals(
			300L, publisherAssetAttachment.getVirtualEntryId());

		URI uri = _testPublisherAssetAttachmentService.uris.get(0);

		Assertions.assertEquals(
			"/o/c/publisherassetattachments", uri.getPath());

		String query = URLDecoder.decode(
			uri.getRawQuery(), StandardCharsets.UTF_8);

		Assertions.assertTrue(
			query.contains("filter=virtualEntryId eq 300"), query);
		Assertions.assertTrue(query.contains("pageSize=1"), query);
	}

	@Test
	public void testFetchPublisherAssetAttachmentWithoutMatchReturnsNull()
		throws Exception {

		_testPublisherAssetAttachmentService.response = _createItemsJSON();

		Assertions.assertNull(
			_testPublisherAssetAttachmentService.fetchPublisherAssetAttachment(
				300L));
	}

	@Test
	public void testUpdatePublisherAssetAttachment() throws Exception {
		_testPublisherAssetAttachmentService.updatePublisherAssetAttachment(
			new JSONObject(
			).put(
				"sha256Checksum", "checksum"
			),
			1L);

		Assertions.assertEquals(
			List.of("{\"sha256Checksum\":\"checksum\"}"),
			_testPublisherAssetAttachmentService.bodies);
		Assertions.assertEquals(
			List.of(URI.create("/o/c/publisherassetattachments/1")),
			_testPublisherAssetAttachmentService.uris);
	}

	private String _createItemsJSON(JSONObject... jsonObjects) {
		JSONArray jsonArray = new JSONArray();

		for (JSONObject jsonObject : jsonObjects) {
			jsonArray.put(jsonObject);
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"items", jsonArray
		).put(
			"totalCount", jsonObjects.length
		);

		return jsonObject.toString();
	}

	private final TestPublisherAssetAttachmentService
		_testPublisherAssetAttachmentService =
			new TestPublisherAssetAttachmentService();

	private static class TestPublisherAssetAttachmentService
		extends PublisherAssetAttachmentService {

		public final List<String> bodies = new ArrayList<>();
		public String response;
		public final List<URI> uris = new ArrayList<>();

		@Override
		protected String get(String authorization, URI uri) {
			uris.add(uri);

			return response;
		}

		@Override
		protected String getAuthorization() {
			return "Bearer test";
		}

		@Override
		protected String patch(String authorization, String body, URI uri) {
			bodies.add(body);
			uris.add(uri);

			return "{}";
		}

	}

}