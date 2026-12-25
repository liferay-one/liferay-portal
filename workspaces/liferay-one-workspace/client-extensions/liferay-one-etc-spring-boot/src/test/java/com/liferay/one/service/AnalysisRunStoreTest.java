/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.AnalysisRun;
import com.liferay.one.model.TicketAnalysisResult;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-ANALYSISRUNSTORE] AnalysisRunStore")
public class AnalysisRunStoreTest {

	@BeforeEach
	public void setUp() {
		_analysisRunStore = new AnalysisRunStore(_clock);
	}

	@Test
	public void testGetByUserWhenConfigurationIsInvalid() {
		ReflectionTestUtils.setField(_analysisRunStore, "_maxRuns", 0);
		ReflectionTestUtils.setField(_analysisRunStore, "_ttlMinutes", -5L);

		AnalysisRun analysisRun = _analysisRunStore.start("a@example.com");

		_clock.advanceMinutes(9);

		Assertions.assertSame(
			analysisRun, _analysisRunStore.getByUser("a@example.com"));

		_clock.advanceMinutes(1);

		Assertions.assertNull(_analysisRunStore.getByUser("a@example.com"));
	}

	@Test
	public void testGetByUserWhenUserKeyCaseIsDifferent() {
		AnalysisRun analysisRun = _analysisRunStore.start(" A@Example.com ");

		Assertions.assertEquals("a@example.com", analysisRun.getUserKey());
		Assertions.assertSame(
			analysisRun, _analysisRunStore.getByUser("a@EXAMPLE.com"));
		Assertions.assertSame(
			analysisRun,
			_analysisRunStore.get(analysisRun.getRunId(), "A@example.COM "));

		AnalysisRun secondAnalysisRun = _analysisRunStore.start(
			"A@EXAMPLE.COM");

		Assertions.assertNotSame(analysisRun, secondAnalysisRun);

		Assertions.assertTrue(analysisRun.isStopped());
		Assertions.assertEquals(1, _analysisRunStore.size());
	}

	@Test
	public void testGetNeedsTheOwnerAndTheRunID() {
		AnalysisRun analysisRun = _analysisRunStore.start("a@example.com");

		_analysisRunStore.start("b@example.com");

		Assertions.assertSame(
			analysisRun,
			_analysisRunStore.get(analysisRun.getRunId(), "a@example.com"));
		Assertions.assertNull(
			_analysisRunStore.get(analysisRun.getRunId(), "b@example.com"));
		Assertions.assertNull(
			_analysisRunStore.get(
				String.valueOf(UUID.randomUUID()), "a@example.com"));
		Assertions.assertNull(_analysisRunStore.get(null, "a@example.com"));
		Assertions.assertNull(
			_analysisRunStore.get(
				String.valueOf(UUID.randomUUID()), "nobody@example.com"));
	}

	@Test
	public void testGetWhenRunIsExpired() {
		AnalysisRun analysisRun = _analysisRunStore.start("a@example.com");

		_clock.advanceMinutes(9);

		Assertions.assertSame(
			analysisRun,
			_analysisRunStore.get(analysisRun.getRunId(), "a@example.com"));

		_clock.advanceMinutes(1);

		Assertions.assertNull(
			_analysisRunStore.get(analysisRun.getRunId(), "a@example.com"));
		Assertions.assertEquals(0, _analysisRunStore.size());
	}

	@Test
	public void testStartWhenCallsAreConcurrent() throws Exception {
		ReflectionTestUtils.setField(_analysisRunStore, "_maxRuns", 50);

		ExecutorService executorService = Executors.newFixedThreadPool(8);

		try {
			List<Future<?>> futures = new ArrayList<>();

			for (int i = 0; i < 8; i++) {
				int offset = i * 1000;

				futures.add(
					executorService.submit(
						() -> {
							for (int j = 0; j < 200; j++) {
								_analysisRunStore.start(
									"user" + (offset + j) + "@example.com");
							}
						}));
			}

			for (Future<?> future : futures) {
				future.get(30, TimeUnit.SECONDS);
			}
		}
		finally {
			executorService.shutdownNow();
		}

		Assertions.assertEquals(50, _analysisRunStore.size());
	}

	@Test
	public void testStartWhenRunIsExpired() {
		AnalysisRun firstAnalysisRun = _analysisRunStore.start("a@example.com");

		_analysisRunStore.start("b@example.com");

		_clock.advanceMinutes(5);

		_analysisRunStore.start("c@example.com");

		Assertions.assertEquals(3, _analysisRunStore.size());

		_clock.advanceMinutes(6);

		_analysisRunStore.start("d@example.com");

		Assertions.assertEquals(2, _analysisRunStore.size());
		Assertions.assertTrue(firstAnalysisRun.isStopped());
		Assertions.assertNull(_analysisRunStore.getByUser("a@example.com"));
		Assertions.assertNull(_analysisRunStore.getByUser("b@example.com"));
		Assertions.assertNotNull(_analysisRunStore.getByUser("c@example.com"));
	}

	@Test
	public void testStartWhenStoreIsFull() {
		ReflectionTestUtils.setField(_analysisRunStore, "_maxRuns", 3);

		AnalysisRun firstAnalysisRun = _analysisRunStore.start("a@example.com");

		_clock.advanceMinutes(1);

		_analysisRunStore.start("b@example.com");

		_clock.advanceMinutes(1);

		_analysisRunStore.start("c@example.com");
		_analysisRunStore.start("b@example.com");

		Assertions.assertEquals(3, _analysisRunStore.size());
		Assertions.assertFalse(firstAnalysisRun.isStopped());

		_clock.advanceMinutes(1);

		_analysisRunStore.start("d@example.com");

		Assertions.assertEquals(3, _analysisRunStore.size());
		Assertions.assertTrue(firstAnalysisRun.isStopped());
		Assertions.assertNull(_analysisRunStore.getByUser("a@example.com"));
		Assertions.assertNotNull(_analysisRunStore.getByUser("b@example.com"));
		Assertions.assertNotNull(_analysisRunStore.getByUser("c@example.com"));
		Assertions.assertNotNull(_analysisRunStore.getByUser("d@example.com"));
	}

	@Test
	public void testStartWhenUserKeyIsBlank() {
		Assertions.assertThrows(
			IllegalArgumentException.class, () -> _analysisRunStore.start(" "));
		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> _analysisRunStore.start(null));

		Assertions.assertNull(_analysisRunStore.getByUser(" "));
		Assertions.assertNull(_analysisRunStore.getByUser(null));
		Assertions.assertEquals(0, _analysisRunStore.size());
	}

	@Test
	public void testStartWhenUserRunIsActive() {
		AnalysisRun firstAnalysisRun = _analysisRunStore.start("a@example.com");

		AnalysisRun secondAnalysisRun = _analysisRunStore.start(
			"a@example.com");

		Assertions.assertNotEquals(
			firstAnalysisRun.getRunId(), secondAnalysisRun.getRunId());

		Assertions.assertTrue(firstAnalysisRun.isStopped());
		Assertions.assertFalse(secondAnalysisRun.isStopped());
		Assertions.assertEquals(1, _analysisRunStore.size());
		Assertions.assertNull(
			_analysisRunStore.get(
				firstAnalysisRun.getRunId(), "a@example.com"));
		Assertions.assertSame(
			secondAnalysisRun,
			_analysisRunStore.get(
				secondAnalysisRun.getRunId(), "a@example.com"));

		Assertions.assertFalse(
			firstAnalysisRun.complete(
				TicketAnalysisResult.unavailable(
					String.valueOf(UUID.randomUUID()))));
	}

	@Test
	public void testStopDropsTheRun() {
		AnalysisRun analysisRun = _analysisRunStore.start("a@example.com");

		Assertions.assertFalse(
			_analysisRunStore.stop(analysisRun.getRunId(), "b@example.com"));

		Assertions.assertFalse(
			_analysisRunStore.stop("another-run-id", "a@example.com"));
		Assertions.assertFalse(analysisRun.isStopped());

		Assertions.assertTrue(
			_analysisRunStore.stop(analysisRun.getRunId(), "a@example.com"));

		Assertions.assertTrue(analysisRun.isStopped());
		Assertions.assertEquals(0, _analysisRunStore.size());
		Assertions.assertNull(_analysisRunStore.getByUser("a@example.com"));
		Assertions.assertFalse(
			_analysisRunStore.stop(analysisRun.getRunId(), "a@example.com"));
		Assertions.assertFalse(
			analysisRun.complete(
				TicketAnalysisResult.unavailable(
					String.valueOf(UUID.randomUUID()))));
		Assertions.assertNull(analysisRun.getResult());
	}

	private AnalysisRunStore _analysisRunStore;
	private final MutableClock _clock = new MutableClock();

	private static class MutableClock extends Clock {

		public void advanceMinutes(long minutes) {
			_millis += minutes * 60 * 1000;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Instant instant() {
			return Instant.ofEpochMilli(_millis);
		}

		@Override
		public long millis() {
			return _millis;
		}

		@Override
		public Clock withZone(ZoneId zoneId) {
			return this;
		}

		private long _millis = 1_700_000_000_000L;

	}

}