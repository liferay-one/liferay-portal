/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import useRecalculateOverage from './useRecalculateOverage';

const mocks = vi.hoisted(() => ({recalculateOverage: vi.fn()}));

vi.mock('~/services/spring-boot/UsageReports', () => ({
	default: {recalculateOverage: mocks.recalculateOverage},
}));

const RECALCULATION = {
	externalReferenceCode: 'REPORT-1',
	overageAmount: 20,
	overageQuantity: 9.5,
	overageSkuQuantity: 10,
	skuExternalReferenceCode: 'SKU-OVERAGE',
};

const USAGE_REPORT = {
	commerceOrderId: 0,
	externalReferenceCode: 'REPORT-1',
	id: 1,
};

function toError(status: number, detail?: string) {
	const error = new FetcherError('error');

	error.info = detail ? {detail} : undefined;
	error.status = status;

	return error;
}

describe('[HOOK-ADMIN-USAGEINSPECTOR-USERECALCULATEOVERAGE] useRecalculateOverage', () => {
	const reload = vi.fn();

	beforeEach(() => {
		mocks.recalculateOverage.mockReset();
		reload.mockReset();

		reload.mockResolvedValue(undefined);
	});

	it('gives the action only for a usage report with no order', () => {
		const {result} = renderHook(() => useRecalculateOverage(reload));

		expect(
			result.current.getRowActions(USAGE_REPORT).map(({label}) => label)
		).toEqual(['recalculate-overage']);
		expect(
			result.current.getRowActions({
				...USAGE_REPORT,
				commerceOrderId: 302,
			})
		).toEqual([]);
		expect(result.current.getRowActions({id: 2})).toEqual([]);
	});

	it('recalculates, keeps the result, and reloads the data', async () => {
		mocks.recalculateOverage.mockResolvedValue(RECALCULATION);

		const {result} = renderHook(() => useRecalculateOverage(reload));

		await act(async () => {
			await result.current.getRowActions(USAGE_REPORT)[0].onClick?.();
		});

		expect(mocks.recalculateOverage).toHaveBeenCalledWith('REPORT-1');
		expect(reload).toHaveBeenCalledTimes(1);
		expect(result.current.outcome).toEqual({
			externalReferenceCode: 'REPORT-1',
			failed: false,
			recalculation: RECALCULATION,
		});
		expect(result.current.saving).toBe(false);
	});

	it.each([
		[400, 'The usage report has no dates'],
		[404, 'Unable to find usage report REPORT-1'],
		[409, 'It has overage order 302'],
	])(
		'keeps the error detail of a %i answer and reloads the data',
		async (status, detail) => {
			mocks.recalculateOverage.mockRejectedValue(toError(status, detail));

			const {result} = renderHook(() => useRecalculateOverage(reload));

			await act(async () => {
				await result.current.getRowActions(USAGE_REPORT)[0].onClick?.();
			});

			expect(result.current.outcome).toEqual({
				errorDetail: detail,
				externalReferenceCode: 'REPORT-1',
				failed: true,
			});
			expect(reload).toHaveBeenCalledTimes(1);
		}
	);

	it('keeps the result and the error detail when the reload fails', async () => {
		mocks.recalculateOverage.mockResolvedValue(RECALCULATION);
		reload.mockRejectedValue(toError(500, 'The catalog did not load'));

		const {result} = renderHook(() => useRecalculateOverage(reload));

		await act(async () => {
			await result.current.getRowActions(USAGE_REPORT)[0].onClick?.();
		});

		expect(result.current.outcome).toEqual({
			externalReferenceCode: 'REPORT-1',
			failed: false,
			recalculation: RECALCULATION,
			reloadErrorDetail: 'The catalog did not load',
			reloadFailed: true,
		});
		expect(result.current.saving).toBe(false);
	});

	it('has no error detail when the answer has none, and clears the result', async () => {
		mocks.recalculateOverage.mockRejectedValue(toError(500));

		const {result} = renderHook(() => useRecalculateOverage(reload));

		await act(async () => {
			await result.current.getRowActions(USAGE_REPORT)[0].onClick?.();
		});

		expect(result.current.outcome?.errorDetail).toBeUndefined();

		act(() => {
			result.current.clearOutcome();
		});

		expect(result.current.outcome).toBeNull();
	});
});
