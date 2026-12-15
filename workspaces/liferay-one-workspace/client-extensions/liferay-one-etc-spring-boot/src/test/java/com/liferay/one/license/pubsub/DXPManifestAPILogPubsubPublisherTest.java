/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.license.pubsub;

import com.google.api.core.ApiFuture;
import com.google.api.core.ApiFutures;
import com.google.api.gax.core.NoCredentialsProvider;
import com.google.api.gax.retrying.RetrySettings;
import com.google.cloud.pubsub.v1.Publisher;
import com.google.pubsub.v1.PubsubMessage;
import com.google.pubsub.v1.TopicName;

import com.liferay.one.pubsub.credentials.ServiceAccountCredentialsProvider;

import java.time.Duration;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONObject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Amos Fong
 */
@DisplayName(
	"[CLS-DXPMANIFESTAPILOGPUBSUBPUBLISHER] DXPManifestAPILogPubsubPublisher"
)
@ExtendWith(OutputCaptureExtension.class)
public class DXPManifestAPILogPubsubPublisherTest {

	@BeforeEach
	public void setUp() throws Exception {
		_apiFuture = Mockito.mock(ApiFuture.class);

		_publisherMockedStatic = Mockito.mockStatic(Publisher.class);

		_publisherMockedStatic.when(
			() -> Publisher.newBuilder(ArgumentMatchers.any(TopicName.class))
		).thenAnswer(
			invocation -> {
				Publisher.Builder builder = Mockito.mock(
					Publisher.Builder.class, Mockito.RETURNS_SELF);

				Publisher publisher = Mockito.mock(Publisher.class);

				Mockito.when(
					publisher.publish(ArgumentMatchers.any(PubsubMessage.class))
				).thenReturn(
					_apiFuture
				);

				Mockito.when(
					builder.build()
				).thenReturn(
					publisher
				);

				_publishers.add(publisher);

				return builder;
			}
		);

		ServiceAccountCredentialsProvider serviceAccountCredentialsProvider =
			Mockito.mock(ServiceAccountCredentialsProvider.class);

		Mockito.when(
			serviceAccountCredentialsProvider.getCredentialsProvider()
		).thenReturn(
			NoCredentialsProvider.create()
		);

		ReflectionTestUtils.setField(
			_dxpManifestAPILogPubsubPublisher,
			"_serviceAccountCredentialsProvider",
			serviceAccountCredentialsProvider);
	}

	@AfterEach
	public void tearDown() {
		_publisherMockedStatic.close();
	}

	@Test
	public void testBuildRetrySettings() {
		RetrySettings retrySettings =
			_dxpManifestAPILogPubsubPublisher.buildRetrySettings();

		Assertions.assertEquals(
			Duration.ofMinutes(5), retrySettings.getMaxRetryDelayDuration());
		Assertions.assertEquals(
			Duration.ofHours(1), retrySettings.getTotalTimeoutDuration());
	}

	@Test
	public void testPublishLogsTheLogEntryWhenPublishingFails(
		CapturedOutput capturedOutput) {

		_setProjectId("is-support-pubsub-uat");

		_dxpManifestAPILogPubsubPublisher.publish(_jsonObject);

		Publisher publisher = _publishers.get(0);

		Mockito.when(
			publisher.publish(ArgumentMatchers.any(PubsubMessage.class))
		).thenReturn(
			ApiFutures.immediateFailedFuture(new IllegalStateException())
		);

		Assertions.assertDoesNotThrow(
			() -> _dxpManifestAPILogPubsubPublisher.publish(
				new JSONObject(
				).put(
					"installationId", "ASYNC-FAILURE"
				)));
		Assertions.assertTrue(
			capturedOutput.getOut(
			).contains(
				"Unable to publish {\"installationId\":\"ASYNC-FAILURE\"} to " +
					"topic one-license-dxp-manifest-api-log"
			));

		Mockito.when(
			publisher.publish(ArgumentMatchers.any(PubsubMessage.class))
		).thenThrow(
			new IllegalStateException()
		);

		Assertions.assertDoesNotThrow(
			() -> _dxpManifestAPILogPubsubPublisher.publish(
				new JSONObject(
				).put(
					"installationId", "SYNC-FAILURE"
				)));
		Assertions.assertTrue(
			capturedOutput.getOut(
			).contains(
				"Unable to publish {\"installationId\":\"SYNC-FAILURE\"} to " +
					"topic one-license-dxp-manifest-api-log"
			));
	}

	@Test
	public void testPublishSendsTheLogEntryWithoutWaiting() throws Exception {
		_setProjectId("is-support-pubsub-uat");

		_dxpManifestAPILogPubsubPublisher.publish(_jsonObject);

		_publisherMockedStatic.verify(
			() -> Publisher.newBuilder(
				TopicName.ofProjectTopicName(
					"is-support-pubsub-uat",
					"one-license-dxp-manifest-api-log")));

		ArgumentCaptor<PubsubMessage> argumentCaptor = ArgumentCaptor.forClass(
			PubsubMessage.class);

		Mockito.verify(
			_publishers.get(0)
		).publish(
			argumentCaptor.capture()
		);

		PubsubMessage pubsubMessage = argumentCaptor.getValue();

		Assertions.assertEquals(
			_jsonObject.toString(),
			pubsubMessage.getData(
			).toStringUtf8());
		Assertions.assertEquals("", pubsubMessage.getOrderingKey());

		Mockito.verify(
			_apiFuture, Mockito.never()
		).get(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any()
		);
	}

	@Test
	public void testPublishSkipsWithoutProjectId() {
		_setProjectId("");

		_dxpManifestAPILogPubsubPublisher.publish(_jsonObject);

		Assertions.assertTrue(_publishers.isEmpty());
	}

	private void _setProjectId(String projectId) {
		ReflectionTestUtils.setField(
			_dxpManifestAPILogPubsubPublisher, "_projectId", projectId);
	}

	private ApiFuture<String> _apiFuture;
	private final DXPManifestAPILogPubsubPublisher
		_dxpManifestAPILogPubsubPublisher =
			new DXPManifestAPILogPubsubPublisher();
	private final JSONObject _jsonObject = new JSONObject(
	).put(
		"installationId", "INSTALLATION-ID"
	);
	private MockedStatic<Publisher> _publisherMockedStatic;
	private final List<Publisher> _publishers = new ArrayList<>();

}