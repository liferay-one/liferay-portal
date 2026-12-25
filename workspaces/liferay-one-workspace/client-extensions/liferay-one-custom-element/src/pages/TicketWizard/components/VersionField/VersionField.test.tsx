/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import VersionField from './VersionField';

const {useGetLiferayVersions} = vi.hoisted(() => ({
	useGetLiferayVersions: vi.fn(),
}));

vi.mock('~/pages/BusinessEvents/hooks/useGetLiferayVersions', () => ({
	default: useGetLiferayVersions,
}));

describe('VersionField', () => {
	it('lists the versions', () => {
		useGetLiferayVersions.mockReturnValue({
			loading: false,
			productVersions: [{label: '2025.Q1.5', value: '1'}],
		});

		const onChange = vi.fn();

		render(<VersionField id="version" onChange={onChange} value="" />);

		fireEvent.change(screen.getByLabelText('Liferay Version'), {
			target: {value: '2025.Q1.5'},
		});

		expect(onChange).toHaveBeenCalledWith('2025.Q1.5');
	});

	it('accepts text when there are no versions to list', () => {
		useGetLiferayVersions.mockReturnValue({
			loading: false,
			productVersions: [],
		});

		const onChange = vi.fn();

		render(<VersionField id="version" onChange={onChange} value="" />);

		fireEvent.change(
			screen.getByRole('textbox', {name: 'Liferay Version'}),
			{target: {value: '7.4'}}
		);

		expect(onChange).toHaveBeenCalledWith('7.4');
	});

	it('keeps a version that the list does not have', () => {
		useGetLiferayVersions.mockReturnValue({
			loading: false,
			productVersions: [{label: '2025.Q1.5', value: '1'}],
		});

		render(<VersionField id="version" onChange={vi.fn()} value="7.4" />);

		expect(screen.getByLabelText('Liferay Version')).toHaveValue('7.4');
	});
});
