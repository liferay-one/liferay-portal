/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.Environment;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;

import java.time.Instant;

import java.util.HashSet;
import java.util.Set;

import org.json.JSONObject;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Amos Fong
 */
@Component
public class EnvironmentClusterService extends OneBaseService {

	public Set<String> getBootIds(
			Environment environment, Instant lastHeartbeatAtInstant)
		throws Exception {

		return new HashSet<>(
			getAllProjectedItems(
				"/o/c/environmentclusters", "bootId",
				StringBundler.concat(
					"(lastHeartbeatAt ge ", lastHeartbeatAtInstant,
					") and (r_environmentToEnvironmentCluster_c_environmentId ",
					"eq '", environment.getId(), "')"),
				jsonObject -> jsonObject.getString("bootId")));
	}

	public void updateCheckIn(
			String bootId, Environment environment, String installationId,
			Instant lastHeartbeatAtInstant, String productVersion)
		throws Exception {

		put(
			getAuthorization(),
			new JSONObject(
			).put(
				"bootId", bootId
			).put(
				"installationId", installationId
			).put(
				"lastHeartbeatAt", lastHeartbeatAtInstant.toString()
			).put(
				"productVersion", productVersion
			).put(
				"r_environmentToEnvironmentCluster_c_environmentId",
				environment.getId()
			).toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/environmentclusters/by-external-reference-code" +
					"/{externalReferenceCode}"
			).buildAndExpand(
				StringBundler.concat(
					environment.getExternalReferenceCode(),
					StringPool.UNDERLINE, bootId)
			).toUri());
	}

}