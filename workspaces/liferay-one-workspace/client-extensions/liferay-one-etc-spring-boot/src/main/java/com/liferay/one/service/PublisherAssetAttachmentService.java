/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.PublisherAssetAttachment;
import com.liferay.portal.kernel.util.Validator;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Amos Fong
 */
@Component
public class PublisherAssetAttachmentService extends OneBaseService {

	public PublisherAssetAttachment fetchPublisherAssetAttachment(
			long virtualEntryId)
		throws Exception {

		String response = get(
			getAuthorization(),
			UriComponentsBuilder.fromPath(
				"/o/c/publisherassetattachments"
			).queryParam(
				"filter", "{filter}"
			).queryParam(
				"page", 1
			).queryParam(
				"pageSize", 1
			).encode(
			).buildAndExpand(
				"virtualEntryId eq " + virtualEntryId
			).toUri());

		if (Validator.isNull(response)) {
			return null;
		}

		JSONObject jsonObject = new JSONObject(response);

		JSONArray jsonArray = jsonObject.getJSONArray("items");

		if (jsonArray.isEmpty()) {
			return null;
		}

		return new PublisherAssetAttachment(jsonArray.getJSONObject(0));
	}

	public void updatePublisherAssetAttachment(
			JSONObject jsonObject, long publisherAssetAttachmentId)
		throws Exception {

		patch(
			getAuthorization(), jsonObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/publisherassetattachments/" + publisherAssetAttachmentId
			).build(
			).toUri());
	}

}