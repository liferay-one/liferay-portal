/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import FetcherError from '~/services/fetcher/FetcherError';

import {usageEntitlementInspectionQuery} from './usageEntitlementInspectionQuery';

const mocks = vi.hoisted(() => ({fetcher: vi.fn()}));

vi.mock('~/services/fetcher/fetcher', () => ({default: mocks.fetcher}));

function getRequestedURLs() {
	return mocks.fetcher.mock.calls.map(([url]) => new URL(url, 'http://x'));
}

describe('[CLIENT-QUERIES-USAGEENTITLEMENTINSPECTIONQUERY] usageEntitlementInspectionQuery', () => {
	beforeEach(() => {
		vi.useFakeTimers();
		vi.setSystemTime(new Date('2026-01-14T10:00:00Z'));

		mocks.fetcher.mockReset();
	});

	afterEach(() => {
		vi.useRealTimers();
	});

	it('has no key before the catalog loads, and a key with the version after', () => {
		expect(usageEntitlementInspectionQuery(null).key).toBeNull();
		expect(usageEntitlementInspectionQuery([], 5).key).toBe(
			'/usage-entitlement-inspection/5'
		);
	});

	it('reads the entitlements in one query for each usage definition that has entitlement definitions', async () => {
		mocks.fetcher.mockResolvedValue({items: [{id: 1}], totalCount: 1});

		const {entitlementsByUsageDefinitionId} =
			await usageEntitlementInspectionQuery([
				{
					entitlementDefinitionExternalReferenceCodes: ['A', "B'C"],
					usageDefinitionId: 700,
				},
				{
					entitlementDefinitionExternalReferenceCodes: [],
					usageDefinitionId: 701,
				},
				{
					entitlementDefinitionExternalReferenceCodes: ['D'],
					usageDefinitionId: 702,
				},
			]).fetcher();

		const urls = getRequestedURLs();

		expect(urls).toHaveLength(2);
		expect(urls[0].pathname).toBe('/o/c/entitlements');
		expect(urls[0].searchParams.get('filter')).toBe(
			"( endDate eq null or endDate ge 2025-12-01T00:00:00.000Z ) and ( r_entitlementDefinitionToEntitlement_c_entitlementDefinitionERC eq 'A' or r_entitlementDefinitionToEntitlement_c_entitlementDefinitionERC eq 'B''C' ) and ( startDate eq null or startDate lt 2026-01-01T00:00:00.000Z )"
		);
		expect(urls[0].searchParams.get('fields')).toContain(
			'overageSkuExternalReferenceCode'
		);
		expect(Object.keys(entitlementsByUsageDefinitionId)).toEqual([
			'700',
			'702',
		]);
		expect(entitlementsByUsageDefinitionId[700].items).toEqual([{id: 1}]);
	});

	it('reads each page by the total count', async () => {
		mocks.fetcher.mockImplementation(async (url: string) => {
			const page = Number(
				new URL(url, 'http://x').searchParams.get('page')
			);

			return {
				items: Array.from({length: page === 1 ? 500 : 1}, () => ({})),
				totalCount: 501,
			};
		});

		const {entitlementsByUsageDefinitionId} =
			await usageEntitlementInspectionQuery([
				{
					entitlementDefinitionExternalReferenceCodes: ['A'],
					usageDefinitionId: 700,
				},
			]).fetcher();

		expect(
			getRequestedURLs().map(({searchParams}) => searchParams.get('page'))
		).toEqual(['1', '2']);
		expect(entitlementsByUsageDefinitionId[700].items).toHaveLength(501);
		expect(entitlementsByUsageDefinitionId[700].truncated).toBe(false);
	});

	it('reads the entitlements of a usage definition one more time after an error', async () => {
		const error = new FetcherError('error');

		error.info = {title: 'The service parameter was not provided'};
		error.status = 400;

		mocks.fetcher
			.mockRejectedValueOnce(error)
			.mockResolvedValue({items: [{id: 3}], totalCount: 1});

		const {entitlementsByUsageDefinitionId} =
			await usageEntitlementInspectionQuery([
				{
					entitlementDefinitionExternalReferenceCodes: ['A'],
					usageDefinitionId: 700,
				},
			]).fetcher();

		expect(mocks.fetcher).toHaveBeenCalledTimes(2);
		expect(entitlementsByUsageDefinitionId[700]).toEqual({
			items: [{id: 3}],
			totalCount: 1,
			truncated: false,
		});
	});

	it('keeps the error of one usage definition and the entitlements of the others', async () => {
		mocks.fetcher.mockImplementation(async (url: string) => {
			if (url.includes('FAILS')) {
				const error = new FetcherError('error');

				error.info = {title: 'Forbidden'};
				error.status = 403;

				throw error;
			}

			return {items: [{id: 2}], totalCount: 1};
		});

		const {entitlementsByUsageDefinitionId} =
			await usageEntitlementInspectionQuery([
				{
					entitlementDefinitionExternalReferenceCodes: ['FAILS'],
					usageDefinitionId: 700,
				},
				{
					entitlementDefinitionExternalReferenceCodes: ['OK'],
					usageDefinitionId: 701,
				},
			]).fetcher();

		expect(entitlementsByUsageDefinitionId[700]).toEqual({
			error: '403 Forbidden',
			items: [],
			totalCount: 0,
		});
		expect(entitlementsByUsageDefinitionId[701].items).toEqual([{id: 2}]);
	});
});
