/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.TicketOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[SVC-TICKETWIZARDOPTIONSSERVICE] TicketWizardOptionsService")
public class TicketWizardOptionsServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_ticketWizardOptionsService, "_ticketOptionsProvider",
			_ticketOptionsProvider);

		Mockito.when(
			_ticketOptionsProvider.getTicketOptions()
		).thenReturn(
			_firstTicketOptions
		);
	}

	@Test
	public void testGetTicketOptionsKeepsTheOptionsForOneHour()
		throws Exception {

		Assertions.assertSame(
			_firstTicketOptions,
			_ticketWizardOptionsService.getTicketOptions());
		Assertions.assertSame(
			_firstTicketOptions,
			_ticketWizardOptionsService.getTicketOptions());

		Mockito.verify(
			_ticketOptionsProvider
		).getTicketOptions();

		long expirationTime = (Long)ReflectionTestUtils.getField(
			_ticketWizardOptionsService, "_expirationTime");
		long now = System.currentTimeMillis();

		Assertions.assertTrue(expirationTime > (now + (59 * 60 * 1000)));
		Assertions.assertTrue(expirationTime <= (now + (60 * 60 * 1000)));
	}

	@Test
	public void testGetTicketOptionsLoadsTheOptionsAgainAfterTheyExpire()
		throws Exception {

		_ticketWizardOptionsService.getTicketOptions();

		ReflectionTestUtils.setField(
			_ticketWizardOptionsService, "_expirationTime", 0L);

		Mockito.when(
			_ticketOptionsProvider.getTicketOptions()
		).thenReturn(
			_secondTicketOptions
		);

		Assertions.assertSame(
			_secondTicketOptions,
			_ticketWizardOptionsService.getTicketOptions());

		Mockito.verify(
			_ticketOptionsProvider, Mockito.times(2)
		).getTicketOptions();
	}

	@Test
	public void testGetTicketOptionsLoadsTheOptionsOnceForConcurrentCalls()
		throws Exception {

		Mockito.when(
			_ticketOptionsProvider.getTicketOptions()
		).thenAnswer(
			invocationOnMock -> {
				Thread.sleep(100);

				return _firstTicketOptions;
			}
		);

		ExecutorService executorService = Executors.newFixedThreadPool(8);

		try {
			CountDownLatch countDownLatch = new CountDownLatch(1);
			List<Future<TicketOptions>> futures = new ArrayList<>();

			for (int i = 0; i < 8; i++) {
				futures.add(
					executorService.submit(
						() -> {
							countDownLatch.await();

							return _ticketWizardOptionsService.
								getTicketOptions();
						}));
			}

			countDownLatch.countDown();

			for (Future<TicketOptions> future : futures) {
				Assertions.assertSame(_firstTicketOptions, future.get());
			}
		}
		finally {
			executorService.shutdown();
		}

		Mockito.verify(
			_ticketOptionsProvider
		).getTicketOptions();
	}

	@Test
	public void testGetTicketOptionsThrowsWhenTheFirstLoadFails()
		throws Exception {

		Mockito.when(
			_ticketOptionsProvider.getTicketOptions()
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			_ticketWizardOptionsService::getTicketOptions);
		Assertions.assertThrows(
			IllegalStateException.class,
			_ticketWizardOptionsService::getTicketOptions);

		Mockito.verify(
			_ticketOptionsProvider, Mockito.times(2)
		).getTicketOptions();
	}

	@Test
	public void testGetTicketOptionsUsesTheLastGoodOptionsWhenALaterLoadFails()
		throws Exception {

		_ticketWizardOptionsService.getTicketOptions();

		ReflectionTestUtils.setField(
			_ticketWizardOptionsService, "_expirationTime", 0L);

		Mockito.when(
			_ticketOptionsProvider.getTicketOptions()
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		Assertions.assertSame(
			_firstTicketOptions,
			_ticketWizardOptionsService.getTicketOptions());
		Assertions.assertSame(
			_firstTicketOptions,
			_ticketWizardOptionsService.getTicketOptions());

		Mockito.verify(
			_ticketOptionsProvider, Mockito.times(2)
		).getTicketOptions();
	}

	@Test
	public void testGetTicketOptionsWaitsBeforeItTriesAgainAfterAFailure()
		throws Exception {

		_ticketWizardOptionsService.getTicketOptions();

		ReflectionTestUtils.setField(
			_ticketWizardOptionsService, "_expirationTime", 0L);

		Mockito.when(
			_ticketOptionsProvider.getTicketOptions()
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		_ticketWizardOptionsService.getTicketOptions();

		long expirationTime = (Long)ReflectionTestUtils.getField(
			_ticketWizardOptionsService, "_expirationTime");
		long now = System.currentTimeMillis();

		Assertions.assertTrue(expirationTime > now);
		Assertions.assertTrue(expirationTime <= (now + (60 * 1000)));
	}

	private final TicketOptions _firstTicketOptions = new TicketOptions(
		List.of(), List.of());
	private final TicketOptions _secondTicketOptions = new TicketOptions(
		List.of(), List.of());
	private final TicketOptionsProvider _ticketOptionsProvider = Mockito.mock(
		TicketOptionsProvider.class);
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		new TicketWizardOptionsService();

}