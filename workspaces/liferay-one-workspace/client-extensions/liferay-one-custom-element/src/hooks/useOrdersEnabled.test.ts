/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {renderHook} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import {useOneContext} from '~/context/OneContextProvider';

import {useOrdersEnabled} from './useOrdersEnabled';

vi.mock('~/context/OneContextProvider', () => ({useOneContext: vi.fn()}));

function renderWithFeatureFlags(featureFlags: string[]) {
	vi.mocked(useOneContext).mockReturnValue({
		properties: {featureFlags},
	} as unknown as ReturnType<typeof useOneContext>);

	return renderHook(() => useOrdersEnabled()).result.current;
}

describe('[HOOK-USEORDERSENABLED] useOrdersEnabled', () => {
	it('enables the orders when the feature flags include LPD-119669', () => {
		expect(renderWithFeatureFlags(['LPD-24546', 'LPD-119669'])).toBe(true);
	});

	it('disables the orders when the feature flags do not include LPD-119669', () => {
		expect(renderWithFeatureFlags([])).toBe(false);
		expect(renderWithFeatureFlags(['LPD-24546'])).toBe(false);
	});
});
