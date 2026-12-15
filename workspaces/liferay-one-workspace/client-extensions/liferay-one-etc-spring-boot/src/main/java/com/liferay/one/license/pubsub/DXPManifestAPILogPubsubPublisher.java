/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.license.pubsub;

import com.google.api.gax.retrying.RetrySettings;

import com.liferay.one.pubsub.Message;
import com.liferay.one.pubsub.publisher.BasePubsubPublisher;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.Validator;

import java.time.Duration;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * @author Amos Fong
 */
@Component
public class DXPManifestAPILogPubsubPublisher extends BasePubsubPublisher {

	public static final String TOPIC = "one-license-dxp-manifest-api-log";

	public void publish(JSONObject jsonObject) {
		if (Validator.isNull(_projectId)) {
			return;
		}

		try {
			publish(new Message(null, jsonObject.toString(), TOPIC));
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to publish " + jsonObject + " to topic " + TOPIC,
					exception);
			}
		}
	}

	@Override
	protected RetrySettings buildRetrySettings() {
		return RetrySettings.newBuilder(
		).setInitialRetryDelayDuration(
			Duration.ofMillis(100)
		).setInitialRpcTimeoutDuration(
			Duration.ofSeconds(5)
		).setMaxRetryDelayDuration(
			Duration.ofMinutes(5)
		).setMaxRpcTimeoutDuration(
			Duration.ofSeconds(60)
		).setRetryDelayMultiplier(
			4.0
		).setRpcTimeoutMultiplier(
			4.0
		).setTotalTimeoutDuration(
			Duration.ofHours(1)
		).build();
	}

	@Override
	protected String getOrderingKey(Message message) {
		return StringPool.BLANK;
	}

	@Override
	protected String getProjectId() {
		return _projectId;
	}

	@Override
	protected void handleAsyncError(Throwable throwable, Message message) {
		if (_log.isWarnEnabled()) {
			_log.warn(
				"Unable to publish " + message.getPayload() + " to topic " +
					TOPIC,
				throwable);
		}
	}

	@Override
	protected void handleError(Exception exception, Message message) {
		if (_log.isWarnEnabled()) {
			_log.warn(
				"Unable to publish " + message.getPayload() + " to topic " +
					TOPIC,
				exception);
		}
	}

	@Override
	protected boolean isWaitForPublish() {
		return false;
	}

	private static final Log _log = LogFactory.getLog(
		DXPManifestAPILogPubsubPublisher.class);

	@Value("${liferay.one.license.pubsub.project.id:}")
	private String _projectId;

}