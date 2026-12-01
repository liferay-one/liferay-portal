/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.petra.string.StringBundler;

import java.io.File;
import java.io.InputStream;

import java.net.http.HttpResponse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import java.util.List;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Beatriz Costa
 */
@Component
public class PublisherAssetService extends OneBaseService {

	public File downloadPublisherAssetAttachment(
			Path directoryPath, JSONObject publisherAssetAttachmentJSONObject)
		throws Exception {

		JSONObject sourceCodeJSONObject =
			publisherAssetAttachmentJSONObject.getJSONObject("sourceCode");

		JSONObject linkJSONObject = sourceCodeJSONObject.getJSONObject("link");

		HttpResponse<InputStream> httpResponse =
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				linkJSONObject.getString("href"));

		Path path = Files.createTempFile(directoryPath, "attachment-", ".tmp");

		try (InputStream inputStream = httpResponse.body()) {
			Files.copy(inputStream, path, StandardCopyOption.REPLACE_EXISTING);
		}

		return path.toFile();
	}

	public JSONObject fetchPublisherAsset(long publisherAssetId)
		throws Exception {

		String response = fetch(
			getAuthorization(),
			UriComponentsBuilder.fromPath(
				"/o/c/publisherassets/{publisherAssetId}"
			).queryParam(
				"nestedFields", "publisherAssetToAttachment"
			).buildAndExpand(
				publisherAssetId
			).toUri());

		if (response == null) {
			return null;
		}

		return new JSONObject(response);
	}

	public List<JSONObject> getPublisherAssetJSONObjects(
			long cpDefinitionId, long cProductId)
		throws Exception {

		try {
			return _getPublisherAssetJSONObjects(
				"r_productEntryToPublisherAsset_CProductId", cProductId);
		}
		catch (WebClientResponseException webClientResponseException) {
			HttpStatusCode httpStatusCode =
				webClientResponseException.getStatusCode();

			if (!httpStatusCode.isSameCodeAs(HttpStatus.BAD_REQUEST)) {
				throw webClientResponseException;
			}

			return _getPublisherAssetJSONObjects(
				"r_productEntryToPublisherAsset_CPDefinitionId",
				cpDefinitionId);
		}
	}

	public void patchPublisherAssetAttachmentProcessed(
			long publisherAssetAttachmentId)
		throws Exception {

		patch(
			getAuthorization(),
			new JSONObject(
			).put(
				"processed", true
			).toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/publisherassetattachments/{publisherAssetAttachmentId}"
			).buildAndExpand(
				publisherAssetAttachmentId
			).toUri());
	}

	private List<JSONObject> _getPublisherAssetJSONObjects(
			String fieldName, long id)
		throws Exception {

		return getAllItems(
			"/o/c/publisherassets",
			StringBundler.concat(fieldName, " eq '", id, "'"),
			jsonObject -> jsonObject, "publisherAssetToAttachment");
	}

	@Autowired
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;

}