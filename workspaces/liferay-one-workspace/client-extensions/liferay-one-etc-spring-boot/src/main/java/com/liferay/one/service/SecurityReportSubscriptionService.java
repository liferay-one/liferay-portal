/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.petra.string.StringPool;

import java.time.Duration;
import java.time.Instant;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Ryan Schuhler
 */
@Component
public class SecurityReportSubscriptionService extends OneBaseService {

	public static final String REQUEST_STATUS_COMPLETED = "completed";

	public static final String REQUEST_STATUS_FAILED = "failed";

	public static final String REQUEST_STATUS_PENDING = "pending";

	public void deleteEarlierSecurityReportSubscriptions(
			long securityReportSubscriptionId, long userId)
		throws Exception {

		_deleteSecurityReportSubscriptions(
			jsonObject ->
				jsonObject.getLong("id") < securityReportSubscriptionId,
			userId);
	}

	public void deleteSecurityReportSubscriptions(
			long securityReportUnsubscriptionId, long userId)
		throws Exception {

		JSONObject jsonObject = new JSONObject(
			get(
				getAuthorization(),
				UriComponentsBuilder.fromPath(
					"/o/c/securityreportunsubscriptions/{id}"
				).queryParam(
					"fields", "dateCreated"
				).buildAndExpand(
					securityReportUnsubscriptionId
				).toUri()));

		_deleteSecurityReportSubscriptionsCreatedBefore(
			Instant.parse(jsonObject.getString("dateCreated")), userId);
	}

	public void updateSecurityReportUnsubscriptionRequestStatus(
			String requestStatus, long securityReportUnsubscriptionId)
		throws Exception {

		JSONObject jsonObject = new JSONObject();

		jsonObject.put("requestStatus", requestStatus);

		patch(
			getAuthorization(), jsonObject.toString(),
			UriComponentsBuilder.fromPath(
				"/o/c/securityreportunsubscriptions/{id}"
			).buildAndExpand(
				securityReportUnsubscriptionId
			).toUri());
	}

	@Scheduled(cron = "0 */15 * * * *")
	protected void scheduledProcessSecurityReportSubscriptions() {
		try {
			_deleteEarlierSecurityReportSubscriptions();
		}
		catch (Exception exception) {
			_log.error(
				"Unable to delete earlier security report subscriptions",
				exception);
		}

		try {
			_processSecurityReportUnsubscriptions();
		}
		catch (Exception exception) {
			_log.error(
				"Unable to process security report unsubscriptions", exception);
		}
	}

	private void _deleteEarlierSecurityReportSubscriptions() throws Exception {
		Map<Long, Long> securityReportSubscriptionIds = new HashMap<>();

		for (JSONObject jsonObject :
				getAllProjectedItems(
					"/o/c/securityreportsubscriptions", "creator,id", null,
					Function.identity())) {

			JSONObject creatorJSONObject = jsonObject.optJSONObject("creator");

			if (creatorJSONObject == null) {
				continue;
			}

			securityReportSubscriptionIds.merge(
				creatorJSONObject.getLong("id"), jsonObject.getLong("id"),
				Math::max);
		}

		for (Map.Entry<Long, Long> entry :
				securityReportSubscriptionIds.entrySet()) {

			deleteEarlierSecurityReportSubscriptions(
				entry.getValue(), entry.getKey());
		}
	}

	private void _deleteSecurityReportSubscription(
		long securityReportSubscriptionId) {

		try {
			delete(
				getAuthorization(), StringPool.BLANK,
				UriComponentsBuilder.fromPath(
					"/o/c/securityreportsubscriptions/{id}"
				).buildAndExpand(
					securityReportSubscriptionId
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

	private void _deleteSecurityReportSubscriptions(
			Predicate<JSONObject> predicate, long userId)
		throws Exception {

		List<JSONObject> jsonObjects = getAllProjectedItems(
			"/o/c/securityreportsubscriptions", "dateCreated,id",
			"creatorId eq " + userId, Function.identity());

		for (JSONObject jsonObject : jsonObjects) {
			if (!predicate.test(jsonObject)) {
				continue;
			}

			_deleteSecurityReportSubscription(jsonObject.getLong("id"));
		}
	}

	private void _deleteSecurityReportSubscriptionsCreatedBefore(
			Instant instant, long userId)
		throws Exception {

		_deleteSecurityReportSubscriptions(
			jsonObject -> {
				Instant dateCreatedInstant = Instant.parse(
					jsonObject.getString("dateCreated"));

				return dateCreatedInstant.isBefore(instant);
			},
			userId);
	}

	private void _processSecurityReportUnsubscriptions() throws Exception {
		Instant pendingInstant = Instant.now(
		).minus(
			Duration.ofMinutes(10)
		);

		for (JSONObject jsonObject :
				getAllProjectedItems(
					"/o/c/securityreportunsubscriptions",
					"creator,dateCreated,id,requestStatus",
					"requestStatus ne '" + REQUEST_STATUS_COMPLETED + "'",
					Function.identity())) {

			long securityReportUnsubscriptionId = jsonObject.getLong("id");

			try {
				JSONObject creatorJSONObject = jsonObject.optJSONObject(
					"creator");

				if (creatorJSONObject == null) {
					continue;
				}

				Instant dateCreatedInstant = Instant.parse(
					jsonObject.getString("dateCreated"));
				JSONObject requestStatusJSONObject = jsonObject.optJSONObject(
					"requestStatus");

				if ((requestStatusJSONObject != null) &&
					Objects.equals(
						requestStatusJSONObject.getString("key"),
						REQUEST_STATUS_PENDING) &&
					dateCreatedInstant.isAfter(pendingInstant)) {

					continue;
				}

				_deleteSecurityReportSubscriptionsCreatedBefore(
					dateCreatedInstant, creatorJSONObject.getLong("id"));

				updateSecurityReportUnsubscriptionRequestStatus(
					REQUEST_STATUS_COMPLETED, securityReportUnsubscriptionId);
			}
			catch (Exception exception) {
				_log.error(
					"Unable to process security report unsubscription " +
						securityReportUnsubscriptionId,
					exception);
			}
		}
	}

	private static final Log _log = LogFactory.getLog(
		SecurityReportSubscriptionService.class);

}