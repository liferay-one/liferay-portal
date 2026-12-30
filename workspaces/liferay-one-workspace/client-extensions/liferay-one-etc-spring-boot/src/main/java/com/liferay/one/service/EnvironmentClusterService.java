/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.Environment;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.Time;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Amos Fong
 */
@Component
public class EnvironmentClusterService extends OneBaseService {

	public static final long RUNNING_TIME = 7 * Time.HOUR;

	public void deleteStoppedEnvironmentClusters() throws Exception {
		Instant instant = Instant.now(
		).minusMillis(
			_STOPPED_TIME
		);

		for (long environmentClusterId :
				getAllProjectedItems(
					"/o/c/environmentclusters", "id",
					"lastHeartbeatAt lt " + _toString(instant),
					jsonObject -> jsonObject.getLong("id"))) {

			_deleteEnvironmentCluster(environmentClusterId);
		}
	}

	public Set<String> getRunningBootIds(List<Environment> environments)
		throws Exception {

		if (environments.isEmpty()) {
			return new HashSet<>();
		}

		StringBundler sb = new StringBundler((environments.size() * 4) + 3);

		sb.append("(lastHeartbeatAt ge ");
		sb.append(
			_toString(
				Instant.now(
				).minusMillis(
					RUNNING_TIME
				)));
		sb.append(") and (");

		for (int i = 0; i < environments.size(); i++) {
			if (i > 0) {
				sb.append(" or ");
			}

			Environment environment = environments.get(i);

			sb.append("r_environmentToEnvironmentCluster_c_environmentId eq '");
			sb.append(environment.getId());
			sb.append("'");
		}

		sb.append(")");

		return new HashSet<>(
			getAllProjectedItems(
				"/o/c/environmentclusters", "bootId", sb.toString(),
				jsonObject -> jsonObject.getString("bootId")));
	}

	public void updateCheckIn(
			String bootId, Integer clusterNodeCount, Environment environment,
			String hostName, String installationId,
			Instant lastHeartbeatAtInstant, String productVersion,
			Instant startTimeInstant)
		throws Exception {

		put(
			getAuthorization(),
			new JSONObject(
			).put(
				"bootId", bootId
			).put(
				"clusterNodeCount", clusterNodeCount
			).put(
				"hostName", hostName
			).put(
				"installationId", installationId
			).put(
				"lastHeartbeatAt", _toString(lastHeartbeatAtInstant)
			).put(
				"productVersion", productVersion
			).put(
				"r_environmentToEnvironmentCluster_c_environmentId",
				environment.getId()
			).put(
				"startTime", _toString(startTimeInstant)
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

	@Scheduled(cron = "0 0 * * * *")
	protected void scheduledDeleteStoppedEnvironmentClusters() {
		try {
			deleteStoppedEnvironmentClusters();
		}
		catch (Exception exception) {
			_log.error(
				"Unable to delete stopped environment clusters", exception);
		}
	}

	private void _deleteEnvironmentCluster(long environmentClusterId) {
		try {
			delete(
				getAuthorization(), StringPool.BLANK,
				UriComponentsBuilder.fromPath(
					"/o/c/environmentclusters/{environmentClusterId}"
				).buildAndExpand(
					environmentClusterId
				).toUri());
		}
		catch (WebClientResponseException webClientResponseException) {
			if (!webClientResponseException.getStatusCode(
				).isSameCodeAs(
					HttpStatus.NOT_FOUND
				)) {

				throw webClientResponseException;
			}
		}
	}

	private String _toString(Instant instant) {
		if (instant == null) {
			return null;
		}

		return instant.truncatedTo(
			ChronoUnit.SECONDS
		).toString();
	}

	private static final long _STOPPED_TIME = 30 * Time.DAY;

	private static final Log _log = LogFactory.getLog(
		EnvironmentClusterService.class);

}