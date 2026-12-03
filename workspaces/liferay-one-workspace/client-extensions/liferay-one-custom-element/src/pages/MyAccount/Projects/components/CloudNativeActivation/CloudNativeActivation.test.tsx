/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {Liferay} from '~/services/liferay/liferay';

import CloudNativeActivation from './CloudNativeActivation';

const mocks = vi.hoisted(() => ({
	mutate: vi.fn(),
	openModal: vi.fn(),
	openToast: vi.fn(),
	patchProjectsEnvironmentsActive: vi.fn(),
	useHasActivationPermission: vi.fn(),
	useHasLicenseKeyPermission: vi.fn(),
	useProjectEnvironments: vi.fn(),
}));

vi.mock('~/context/ProjectContext', () => ({
	useProject: () => ({projectId: 'PRJCT-001'}),
}));

vi.mock('~/hooks/useConfirmationModal', () => ({
	useConfirmationModal: () => ({openModal: mocks.openModal}),
}));

vi.mock('~/hooks/useProjectEnvironments', () => ({
	useProjectEnvironments: () => mocks.useProjectEnvironments(),
}));

vi.mock('~/services/spring-boot/Cloud', () => ({
	default: {
		patchProjectsEnvironmentsActive: mocks.patchProjectsEnvironmentsActive,
	},
}));

vi.mock('../../hooks/useHasActivationPermission', () => ({
	useHasActivationPermission: () => mocks.useHasActivationPermission(),
	useHasLicenseKeyPermission: () => mocks.useHasLicenseKeyPermission(),
}));

function mockEnvironments(
	environments: {
		activationCode?: string;
		activationMode?: string;
		externalEnvironmentId?: string;
		externalReferenceCode: string;
		status: string;
	}[]
) {
	mocks.useProjectEnvironments.mockReturnValue({
		environments: environments.map((environment) => ({
			activationCode: '',
			activationMode: '',
			name: `${environment.externalReferenceCode} Name`,
			offering: 'Cloud Native',
			projectExternalReferenceCode: 'PRJCT-001',
			type: 'production',
			...environment,
		})),
		loading: false,
		mutate: mocks.mutate,
	});
}

describe('[ROUTE-MY-ACCOUNT-PRODUCTERC] CloudNativeActivation', () => {
	beforeEach(() => {
		vi.clearAllMocks();

		vi.spyOn(Liferay.Util, 'openToast').mockImplementation(mocks.openToast);

		mocks.useHasActivationPermission.mockReturnValue({
			hasActivationPermission: true,
			loading: false,
		});
		mocks.useHasLicenseKeyPermission.mockReturnValue({
			hasActivationPermission: true,
			loading: false,
		});
	});

	it('unlinks a Cloud Native environment that was activated online', async () => {
		const user = userEvent.setup();

		mockEnvironments([
			{
				activationMode: 'online',
				externalEnvironmentId: 'ENV-INSTANCE-1',
				externalReferenceCode: 'CNE-ONLINE',
				status: 'active',
			},
		]);

		render(<CloudNativeActivation />);

		expect(screen.getByText('ENV-INSTANCE-1')).toBeInTheDocument();
		expect(screen.queryByText('CNE-ONLINE')).not.toBeInTheDocument();

		await user.click(screen.getByRole('button', {name: 'Unlink'}));

		expect(mocks.openModal).toHaveBeenCalledWith(
			expect.objectContaining({
				header: 'Unlink Cloud Native Environment',
			})
		);

		await mocks.openModal.mock.calls[0][0].onConfirm();

		expect(mocks.patchProjectsEnvironmentsActive).toHaveBeenCalledWith(
			false,
			'CNE-ONLINE',
			'PRJCT-001'
		);
		expect(mocks.mutate).toHaveBeenCalledTimes(1);
	});

	it('reports a failed refresh after a Cloud Native environment is unlinked', async () => {
		const user = userEvent.setup();

		mocks.mutate.mockRejectedValue(new Error('refresh failed'));

		mockEnvironments([
			{
				activationMode: 'online',
				externalReferenceCode: 'CNE-ONLINE',
				status: 'active',
			},
		]);

		render(<CloudNativeActivation />);

		await user.click(screen.getByRole('button', {name: 'Unlink'}));

		await mocks.openModal.mock.calls[0][0].onConfirm();

		expect(mocks.openToast).toHaveBeenCalledWith(
			expect.objectContaining({type: 'success'})
		);
		expect(mocks.openToast).toHaveBeenCalledWith(
			expect.objectContaining({type: 'danger'})
		);
	});

	it('does not offer to unlink a Cloud Native environment that was activated offline', () => {
		mockEnvironments([
			{
				activationMode: 'offline',
				externalReferenceCode: 'CNE-OFFLINE',
				status: 'active',
			},
		]);

		render(<CloudNativeActivation />);

		expect(screen.getByText('CNE-OFFLINE')).toBeInTheDocument();
		expect(
			screen.queryByRole('button', {name: 'Unlink'})
		).not.toBeInTheDocument();
	});

	it('does not offer the offline activation bundle without activation permission', () => {
		mocks.useHasActivationPermission.mockReturnValue({
			hasActivationPermission: false,
			loading: false,
		});

		mockEnvironments([
			{
				activationMode: 'offline',
				externalReferenceCode: 'CNE-OFFLINE',
				status: 'active',
			},
		]);

		render(<CloudNativeActivation />);

		expect(screen.getByText('CNE-OFFLINE')).toBeInTheDocument();
		expect(
			screen.queryByRole('button', {
				name: 'Download Offline Activation Bundle',
			})
		).not.toBeInTheDocument();
	});

	it('does not offer to unlink without activation permission', () => {
		mocks.useHasLicenseKeyPermission.mockReturnValue({
			hasActivationPermission: false,
			loading: false,
		});

		mockEnvironments([
			{
				activationMode: 'online',
				externalReferenceCode: 'CNE-ONLINE',
				status: 'active',
			},
		]);

		render(<CloudNativeActivation />);

		expect(screen.getByText('CNE-ONLINE')).toBeInTheDocument();
		expect(
			screen.queryByRole('button', {name: 'Unlink'})
		).not.toBeInTheDocument();
	});

	it('does not list the activation code of an unlinked environment', () => {
		mockEnvironments([
			{
				activationCode: 'CODE-PENDING',
				externalReferenceCode: 'CNE-PENDING',
				status: 'pending',
			},
			{
				activationCode: 'CODE-UNLINKED',
				activationMode: 'online',
				externalReferenceCode: 'CNE-UNLINKED',
				status: 'inactive',
			},
		]);

		render(<CloudNativeActivation />);

		expect(screen.getByText('CODE-PENDING')).toBeInTheDocument();
		expect(screen.queryByText('CODE-UNLINKED')).not.toBeInTheDocument();
		expect(screen.queryByText('CNE-UNLINKED')).not.toBeInTheDocument();
	});
});
