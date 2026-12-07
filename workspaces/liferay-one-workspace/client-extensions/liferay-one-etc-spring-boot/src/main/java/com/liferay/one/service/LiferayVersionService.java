/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.util.LiferayVersionUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONObject;

import org.springframework.stereotype.Component;

/**
 * @author Beatriz Costa
 */
@Component
public class LiferayVersionService extends OneBaseService {

	public Map<String, String> getVersionKeys() throws Exception {
		Map<String, String> versionKeys = new HashMap<>();

		for (JSONObject jsonObject :
				getAllItems(
					_LIFERAY_VERSIONS_PATH, null, jsonObject -> jsonObject)) {

			versionKeys.put(
				jsonObject.optString("name"), jsonObject.optString("key"));
		}

		return versionKeys;
	}

	public String getVersionList(
		Map<String, String> versionKeys, String versionNames) {

		List<String> keys = new ArrayList<>();

		for (String versionName : StringUtil.split(versionNames)) {
			String key = versionKeys.get(versionName.trim());

			if (Validator.isNull(key)) {
				throw new IllegalArgumentException(
					"No Liferay version exists with the name " + versionName);
			}

			keys.add(key);
		}

		if (keys.isEmpty()) {
			throw new IllegalArgumentException(
				"The package has no Liferay version");
		}

		return LiferayVersionUtil.compact(keys);
	}

	private static final String _LIFERAY_VERSIONS_PATH =
		"/o/headless-admin-list-type/v1.0/list-type-definitions" +
			"/by-external-reference-code/LIFERAY-VERSIONS/list-type-entries";

}