/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {Liferay} from '~/services/liferay/liferay';

import SecurityAnnouncements from './SecurityAnnouncements';

const mocks = vi.hoisted(() => ({
	canEditSecurityAnnouncements: vi.fn(),
	mutate: vi.fn(),
	openToast: vi.fn(),
	patchSecurityAnnouncements: vi.fn(),
	useMajorProductVersions: vi.fn(),
	useProjectSecurityAnnouncements: vi.fn(),
}));

vi.mock('~/context/OneContextProvider', () => ({
	useOneContext: () => ({userAccountModel: {}}),
}));

vi.mock('~/pages/MyAccount/AccountMembers/accountRoles', () => ({
	canEditSecurityAnnouncements: mocks.canEditSecurityAnnouncements,
}));

vi.mock(
	'~/pages/MyAccount/AccountDetails/hooks/useMajorProductVersions',
	() => ({
		default: mocks.useMajorProductVersions,
	})
);

vi.mock(
	'~/pages/MyAccount/AccountDetails/hooks/useProjectSecurityAnnouncements',
	() => ({default: mocks.useProjectSecurityAnnouncements})
);

vi.mock('~/services/spring-boot/Projects', () => ({
	default: {patchSecurityAnnouncements: mocks.patchSecurityAnnouncements},
}));

function mockProjects(
	projects: {
		productVersionExternalReferenceCode: string;
		subscribeToSecurityAnnouncements: boolean;
	}[]
) {
	mocks.useProjectSecurityAnnouncements.mockReturnValue({
		accountId: 7,
		error: undefined,
		isLoading: false,
		mutate: mocks.mutate,
		projects: projects.map((project, index) => ({
			...project,
			externalReferenceCode: `PRJCT-${index + 1}`,
			id: index + 1,
			name: ['Alpha', 'Beta'][index],
		})),
	});
}

describe('[ROUTE-MY-ACCOUNT-ACCOUNT-DETAILS] SecurityAnnouncements', () => {
	beforeEach(() => {
		mocks.canEditSecurityAnnouncements.mockReturnValue(true);

		mocks.useMajorProductVersions.mockReturnValue({
			error: undefined,
			isLoading: false,
			majorProductVersions: [
				{
					externalReferenceCode: 'DXP 2025.Q1',
					productVersion: 'DXP 2025.Q1',
				},
				{
					externalReferenceCode: 'DXP 7.4',
					productVersion: 'DXP 7.4',
				},
			],
		});

		mockProjects([
			{
				productVersionExternalReferenceCode: 'DXP 2025.Q1',
				subscribeToSecurityAnnouncements: true,
			},
			{
				productVersionExternalReferenceCode: '',
				subscribeToSecurityAnnouncements: false,
			},
		]);

		vi.spyOn(Liferay.Util, 'openToast').mockImplementation(mocks.openToast);
	});

	afterEach(() => {
		vi.clearAllMocks();
	});

	it('shows the major version and the subscription of each project', () => {
		render(<SecurityAnnouncements />);

		expect(
			screen.getByRole('combobox', {name: 'Major Version Alpha'})
		).toHaveValue('DXP 2025.Q1');
		expect(
			screen.getByRole('switch', {name: 'Subscribed Alpha'})
		).toBeChecked();
		expect(
			screen.getByRole('combobox', {name: 'Major Version Beta'})
		).toHaveValue('');
		expect(
			screen.getByRole('switch', {name: 'Subscribed Beta'})
		).not.toBeChecked();
	});

	it('keeps a project without a major version from subscribing', () => {
		render(<SecurityAnnouncements />);

		expect(
			screen.getByRole('switch', {name: 'Subscribed Alpha'})
		).toBeEnabled();
		expect(
			screen.getByRole('switch', {name: 'Subscribed Beta'})
		).toBeDisabled();
	});

	it('lists a stored major version that is no longer supported', () => {
		mockProjects([
			{
				productVersionExternalReferenceCode: 'DXP 7.0',
				subscribeToSecurityAnnouncements: true,
			},
		]);

		render(<SecurityAnnouncements />);

		expect(
			screen.getByRole('combobox', {name: 'Major Version Alpha'})
		).toHaveValue('DXP 7.0');
	});

	it('checks the edit permission on the account of the route', () => {
		render(<SecurityAnnouncements />);

		expect(mocks.canEditSecurityAnnouncements).toHaveBeenCalledWith(7, {});
	});

	it('turns off every control for a user who cannot edit the account', () => {
		mocks.canEditSecurityAnnouncements.mockReturnValue(false);

		render(<SecurityAnnouncements />);

		expect(
			screen.getByRole('combobox', {name: 'Major Version Alpha'})
		).toBeDisabled();
		expect(
			screen.getByRole('switch', {name: 'Subscribed Alpha'})
		).toBeDisabled();
	});

	it('saves a subscription change and updates that project without a reload', async () => {
		mocks.patchSecurityAnnouncements.mockResolvedValue({
			externalReferenceCode: 'PRJCT-1',
			productVersionExternalReferenceCode: 'DXP 2025.Q1',
			subscribeToSecurityAnnouncements: false,
		});

		render(<SecurityAnnouncements />);

		fireEvent.click(screen.getByRole('switch', {name: 'Subscribed Alpha'}));

		await waitFor(() => expect(mocks.mutate).toHaveBeenCalled());

		expect(mocks.patchSecurityAnnouncements).toHaveBeenCalledWith(
			'PRJCT-1',
			{subscribeToSecurityAnnouncements: false}
		);

		const [update, options] = mocks.mutate.mock.calls[0];

		expect(options).toEqual({revalidate: false});
		expect(
			update({
				items: [
					{
						externalReferenceCode: 'PRJCT-1',
						r_productVersionToProject_c_productVersionERC:
							'DXP 2025.Q1',
						subscribeToSecurityAnnouncements: true,
					},
					{
						externalReferenceCode: 'PRJCT-2',
						subscribeToSecurityAnnouncements: true,
					},
				],
				totalCount: 2,
			}).items.map(
				({
					subscribeToSecurityAnnouncements,
				}: {
					subscribeToSecurityAnnouncements: boolean;
				}) => subscribeToSecurityAnnouncements
			)
		).toEqual([false, true]);
		expect(mocks.openToast).toHaveBeenCalledWith(
			expect.objectContaining({type: 'success'})
		);
	});

	it('saves the selected major version', async () => {
		mocks.patchSecurityAnnouncements.mockResolvedValue({
			externalReferenceCode: 'PRJCT-2',
			productVersionExternalReferenceCode: 'DXP 7.4',
			subscribeToSecurityAnnouncements: false,
		});

		render(<SecurityAnnouncements />);

		fireEvent.change(
			screen.getByRole('combobox', {name: 'Major Version Beta'}),
			{target: {value: 'DXP 7.4'}}
		);

		await waitFor(() => expect(mocks.mutate).toHaveBeenCalled());

		expect(mocks.patchSecurityAnnouncements).toHaveBeenCalledWith(
			'PRJCT-2',
			{productVersionExternalReferenceCode: 'DXP 7.4'}
		);
	});

	it('unsubscribes a project when its major version is cleared', async () => {
		mocks.patchSecurityAnnouncements.mockResolvedValue({
			externalReferenceCode: 'PRJCT-1',
			productVersionExternalReferenceCode: '',
			subscribeToSecurityAnnouncements: false,
		});

		render(<SecurityAnnouncements />);

		fireEvent.change(
			screen.getByRole('combobox', {name: 'Major Version Alpha'}),
			{target: {value: ''}}
		);

		await waitFor(() => expect(mocks.mutate).toHaveBeenCalled());

		expect(mocks.patchSecurityAnnouncements).toHaveBeenCalledWith(
			'PRJCT-1',
			{
				productVersionExternalReferenceCode: '',
				subscribeToSecurityAnnouncements: false,
			}
		);
	});

	it('reports a failed save and reloads the stored settings', async () => {
		mocks.patchSecurityAnnouncements.mockRejectedValue({
			info: {title: 'Forbidden'},
		});

		render(<SecurityAnnouncements />);

		fireEvent.click(screen.getByRole('switch', {name: 'Subscribed Alpha'}));

		await waitFor(() =>
			expect(mocks.openToast).toHaveBeenCalledWith({
				message: 'Forbidden',
				type: 'danger',
			})
		);

		await waitFor(() => expect(mocks.mutate).toHaveBeenCalled());

		expect(mocks.openToast).not.toHaveBeenCalledWith(
			expect.objectContaining({type: 'success'})
		);
	});
});
