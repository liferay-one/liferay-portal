/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {renderHook} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {useFetch} from '~/hooks/useFetch';

import useMajorProductVersions from './useMajorProductVersions';

vi.mock('~/hooks/useFetch', () => ({
	useFetch: vi.fn(),
}));

describe('[HOOK-MYACCOUNT-ACCOUNTDETAILS-USEMAJORPRODUCTVERSIONS] useMajorProductVersions', () => {
	afterEach(() => {
		vi.clearAllMocks();
	});

	it('reads only the supported major versions', () => {
		vi.mocked(useFetch).mockReturnValue({
			data: undefined,
			error: undefined,
			isLoading: true,
			isValidating: false,
			mutate: vi.fn(),
			revalidate: vi.fn(),
		});

		renderHook(() => useMajorProductVersions());

		expect(useFetch).toHaveBeenCalledWith(
			'/o/c/productversions',
			expect.objectContaining({
				params: expect.objectContaining({
					filter: "supported eq true and versionLevel eq 'major'",
				}),
			})
		);
	});

	it('sorts the versions by product group, newest version first', () => {
		vi.mocked(useFetch).mockReturnValue({
			data: {
				items: [
					{
						externalReferenceCode: 'Portal 7.4',
						productGroup: 'portal',
						productGroupVersion: '7.4',
					},
					{
						externalReferenceCode: 'DXP 7.4',
						productGroup: 'dxp',
						productGroupVersion: '7.4',
					},
					{
						externalReferenceCode: 'DXP 2025.Q1',
						productGroup: 'dxp',
						productGroupVersion: '2025.Q1',
					},
				],
			},
			error: undefined,
			isLoading: false,
			isValidating: false,
			mutate: vi.fn(),
			revalidate: vi.fn(),
		});

		const {result} = renderHook(() => useMajorProductVersions());

		expect(
			result.current.majorProductVersions.map(
				({externalReferenceCode}) => externalReferenceCode
			)
		).toEqual(['DXP 2025.Q1', 'DXP 7.4', 'Portal 7.4']);
	});
});
