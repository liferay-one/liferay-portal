/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import org.json.JSONObject;

/**
 * @author Amos Fong
 */
public final class PublisherAssetAttachment {

	public PublisherAssetAttachment(JSONObject jsonObject) {
		_id = jsonObject.getLong("id");
		_sha256Checksum = jsonObject.optString("sha256Checksum");
		_virtualEntryId = jsonObject.optLong("virtualEntryId");
	}

	public long getId() {
		return _id;
	}

	public String getSHA256Checksum() {
		return _sha256Checksum;
	}

	public long getVirtualEntryId() {
		return _virtualEntryId;
	}

	private final long _id;
	private final String _sha256Checksum;
	private final long _virtualEntryId;

}