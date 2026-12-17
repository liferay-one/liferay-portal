/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.service.SecurityReportSubscriptionService;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Ryan Schuhler
 */
@RequestMapping("/object/action/security/report/unsubscription/create")
@RestController
public class ObjectActionSecurityReportUnsubscriptionCreateRestController
	extends OneBaseRestController {

	@PostMapping
	public void post(@RequestBody String json) throws Exception {
		JSONObject jsonObject = new JSONObject(json);

		long securityReportUnsubscriptionId = jsonObject.getLong("classPK");

		JSONObject objectEntryJSONObject = jsonObject.getJSONObject(
			"objectEntry");

		long userId = objectEntryJSONObject.getLong("userId");

		if (_log.isInfoEnabled()) {
			_log.info(
				"Deleting the security report subscriptions of user " + userId);
		}

		try {
			_securityReportSubscriptionService.
				deleteSecurityReportSubscriptions(
					securityReportUnsubscriptionId, userId);
		}
		catch (Exception exception1) {
			try {
				_securityReportSubscriptionService.
					updateSecurityReportUnsubscriptionRequestStatus(
						SecurityReportSubscriptionService.REQUEST_STATUS_FAILED,
						securityReportUnsubscriptionId);
			}
			catch (Exception exception2) {
				exception1.addSuppressed(exception2);
			}

			throw exception1;
		}

		_securityReportSubscriptionService.
			updateSecurityReportUnsubscriptionRequestStatus(
				SecurityReportSubscriptionService.REQUEST_STATUS_COMPLETED,
				securityReportUnsubscriptionId);
	}

	private static final Log _log = LogFactory.getLog(
		ObjectActionSecurityReportUnsubscriptionCreateRestController.class);

	@Autowired
	private SecurityReportSubscriptionService
		_securityReportSubscriptionService;

}