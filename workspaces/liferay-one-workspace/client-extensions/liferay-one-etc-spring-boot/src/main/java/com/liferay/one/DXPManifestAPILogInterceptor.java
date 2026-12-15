/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.license.pubsub.DXPManifestAPILogPubsubPublisher;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * @author Amos Fong
 */
@Component
public class DXPManifestAPILogInterceptor implements HandlerInterceptor {

	public static final String LOG_JSON_OBJECT =
		DXPManifestAPILogInterceptor.class.getName() + "#LOG_JSON_OBJECT";

	@Override
	public void afterCompletion(
		HttpServletRequest httpServletRequest,
		HttpServletResponse httpServletResponse, Object handler,
		Exception exception) {

		JSONObject logJSONObject = (JSONObject)httpServletRequest.getAttribute(
			LOG_JSON_OBJECT);

		if (logJSONObject == null) {
			return;
		}

		_dxpManifestAPILogPubsubPublisher.publish(
			logJSONObject.put("httpStatus", httpServletResponse.getStatus()));
	}

	@Autowired
	private DXPManifestAPILogPubsubPublisher _dxpManifestAPILogPubsubPublisher;

}