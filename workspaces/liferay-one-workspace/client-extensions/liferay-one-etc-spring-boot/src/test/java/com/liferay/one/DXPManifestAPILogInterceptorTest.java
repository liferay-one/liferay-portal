/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.license.pubsub.DXPManifestAPILogPubsubPublisher;

import jakarta.servlet.http.HttpServletResponse;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Amos Fong
 */
@DisplayName("[CLS-DXPMANIFESTAPILOGINTERCEPTOR] DXPManifestAPILogInterceptor")
public class DXPManifestAPILogInterceptorTest {

	@BeforeEach
	public void setUp() {
		ReflectionTestUtils.setField(
			_dxpManifestAPILogInterceptor, "_dxpManifestAPILogPubsubPublisher",
			_dxpManifestAPILogPubsubPublisher);
	}

	@Test
	public void testAfterCompletionPublishesTheLogEntry() {
		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		mockHttpServletRequest.setAttribute(
			DXPManifestAPILogInterceptor.LOG_JSON_OBJECT,
			new JSONObject(
			).put(
				"installationId", "INSTALLATION-ID"
			));

		MockHttpServletResponse mockHttpServletResponse =
			new MockHttpServletResponse();

		mockHttpServletResponse.setStatus(HttpServletResponse.SC_NOT_FOUND);

		_dxpManifestAPILogInterceptor.afterCompletion(
			mockHttpServletRequest, mockHttpServletResponse, null, null);

		JSONObject jsonObject = _getPublishedJSONObject();

		Assertions.assertEquals(
			HttpServletResponse.SC_NOT_FOUND, jsonObject.getInt("httpStatus"));
		Assertions.assertEquals(
			"INSTALLATION-ID", jsonObject.getString("installationId"));
		Assertions.assertFalse(jsonObject.has("ipAddress"));
	}

	@Test
	public void testAfterCompletionSkipsOtherRequests() {
		_dxpManifestAPILogInterceptor.afterCompletion(
			new MockHttpServletRequest(), new MockHttpServletResponse(), null,
			null);

		Mockito.verify(
			_dxpManifestAPILogPubsubPublisher, Mockito.never()
		).publish(
			ArgumentMatchers.any(JSONObject.class)
		);
	}

	private JSONObject _getPublishedJSONObject() {
		ArgumentCaptor<JSONObject> argumentCaptor = ArgumentCaptor.forClass(
			JSONObject.class);

		Mockito.verify(
			_dxpManifestAPILogPubsubPublisher
		).publish(
			argumentCaptor.capture()
		);

		return argumentCaptor.getValue();
	}

	private final DXPManifestAPILogInterceptor _dxpManifestAPILogInterceptor =
		new DXPManifestAPILogInterceptor();
	private final DXPManifestAPILogPubsubPublisher
		_dxpManifestAPILogPubsubPublisher = Mockito.mock(
			DXPManifestAPILogPubsubPublisher.class);

}