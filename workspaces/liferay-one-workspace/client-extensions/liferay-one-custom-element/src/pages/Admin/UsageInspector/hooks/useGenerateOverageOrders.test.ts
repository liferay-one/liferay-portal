/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import useGenerateOverageOrders from './useGenerateOverageOrders';

const mocks = vi.hoisted(() => ({generateOverageOrders: vi.fn()}));

vi.mock('~/services/spring-boot/UsageReports', () => ({
	default: {generateOverageOrders: mocks.generateOverageOrders},
}));

function toError(status: number, detail?: string) {
	const error = new FetcherError('error');

	error.info = detail ? {detail} : undefined;
	error.status = status;

	return error;
}

describe('[HOOK-ADMIN-USAGEINSPECTOR-USEGENERATEOVERAGEORDERS] useGenerateOverageOrders', () => {
	const reload = vi.fn();

	beforeEach(() => {
		mocks.generateOverageOrders.mockReset();
		reload.mockReset();

		reload.mockResolvedValue(undefined);
	});

	it('asks for a confirmation before it calls the sidecar', () => {
		const {result} = renderHook(() => useGenerateOverageOrders(reload));

		act(() => {
			result.current.startConfirmation();
		});

		expect(result.current.confirming).toBe(true);
		expect(mocks.generateOverageOrders).not.toHaveBeenCalled();

		act(() => {
			result.current.cancelConfirmation();
		});

		expect(result.current.confirming).toBe(false);
		expect(mocks.generateOverageOrders).not.toHaveBeenCalled();
	});

	it('generates the overage orders, keeps the month, and reloads the data', async () => {
		mocks.generateOverageOrders.mockResolvedValue({yearMonth: '2026-11'});

		const {result} = renderHook(() => useGenerateOverageOrders(reload));

		act(() => {
			result.current.startConfirmation();
		});

		await act(async () => {
			await result.current.confirm();
		});

		expect(mocks.generateOverageOrders).toHaveBeenCalledTimes(1);
		expect(reload).toHaveBeenCalledTimes(1);
		expect(result.current.confirming).toBe(false);
		expect(result.current.outcome).toEqual({
			failed: false,
			inProgress: false,
			yearMonth: '2026-11',
		});
		expect(result.current.saving).toBe(false);
	});

	it('marks a 409 answer as a generation in progress, keeps its detail, and reloads the data', async () => {
		mocks.generateOverageOrders.mockRejectedValue(
			toError(409, 'Another generation is in progress')
		);

		const {result} = renderHook(() => useGenerateOverageOrders(reload));

		await act(async () => {
			await result.current.confirm();
		});

		expect(result.current.outcome).toEqual({
			errorDetail: 'Another generation is in progress',
			failed: true,
			inProgress: true,
		});
		expect(reload).toHaveBeenCalledTimes(1);
	});

	it('keeps the month and the error detail when the reload fails', async () => {
		mocks.generateOverageOrders.mockResolvedValue({yearMonth: '2026-11'});
		reload.mockRejectedValue(toError(500, 'The catalog did not load'));

		const {result} = renderHook(() => useGenerateOverageOrders(reload));

		await act(async () => {
			await result.current.confirm();
		});

		expect(result.current.outcome).toEqual({
			failed: false,
			inProgress: false,
			reloadErrorDetail: 'The catalog did not load',
			reloadFailed: true,
			yearMonth: '2026-11',
		});
		expect(result.current.saving).toBe(false);
	});

	it('keeps a different error as a failure, and clears the result', async () => {
		mocks.generateOverageOrders.mockRejectedValue(toError(500));

		const {result} = renderHook(() => useGenerateOverageOrders(reload));

		await act(async () => {
			await result.current.confirm();
		});

		expect(result.current.outcome).toEqual({
			errorDetail: undefined,
			failed: true,
			inProgress: false,
		});

		act(() => {
			result.current.clearOutcome();
		});

		expect(result.current.outcome).toBeNull();
	});
});
