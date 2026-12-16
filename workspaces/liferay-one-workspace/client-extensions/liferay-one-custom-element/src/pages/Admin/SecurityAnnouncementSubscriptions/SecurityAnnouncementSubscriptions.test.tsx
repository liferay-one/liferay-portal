/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {exportToCSV} from '~/utils/exportToCSV';

import SecurityAnnouncementSubscriptions from './SecurityAnnouncementSubscriptions';

const mocks = vi.hoisted(() => ({
	useSecurityAnnouncementSubscriptions: vi.fn(),
}));

vi.mock('./hooks/useSecurityAnnouncementSubscriptions', () => ({
	default: mocks.useSecurityAnnouncementSubscriptions,
}));

vi.mock('~/utils/exportToCSV', () => ({exportToCSV: vi.fn()}));

const SUBSCRIPTION = {
	accountExternalReferenceCode: 'ACCNT-1',
	accountName: 'Omni',
	contactEmailAddresses: [
		'admin@omni.com',
		'owner@omni.com',
		'root@omni.com',
	],
	externalReferenceCode: 'PRJCT-1',
	majorVersion: 'DXP 2026.Q2',
	name: 'Alpha',
};

function mockSubscriptions(subscriptions = [SUBSCRIPTION], error?: Error) {
	mocks.useSecurityAnnouncementSubscriptions.mockReturnValue({
		error,
		loading: false,
		subscriptions,
	});
}

function getExportButton() {
	return screen.getByRole('button', {name: /export-csv|Export CSV/});
}

describe('[ROUTE-ADMIN-SECURITY-ANNOUNCEMENT-SUBSCRIPTIONS] SecurityAnnouncementSubscriptions', () => {
	beforeEach(() => {
		vi.clearAllMocks();

		mockSubscriptions();
	});

	it('lists each subscribed project', () => {
		render(<SecurityAnnouncementSubscriptions />);

		expect(screen.getByText('Omni')).toBeInTheDocument();
		expect(screen.getByText('Alpha')).toBeInTheDocument();
		expect(screen.getByText('DXP 2026.Q2')).toBeInTheDocument();
		expect(screen.getByText('admin@omni.com')).toBeInTheDocument();
		expect(screen.getByText('owner@omni.com')).toBeInTheDocument();
		expect(screen.getByText('root@omni.com')).toBeInTheDocument();
	});

	it('exports the subscribed projects with their contacts', () => {
		render(<SecurityAnnouncementSubscriptions />);

		fireEvent.click(getExportButton());

		expect(exportToCSV).toHaveBeenCalledWith(
			expect.stringMatching(
				/^security-announcement-subscriptions\.\d{4}-\d{2}-\d{2}\.csv$/
			),
			expect.any(Array),
			[
				[
					'Omni',
					'ACCNT-1',
					'Alpha',
					'PRJCT-1',
					'DXP 2026.Q2',
					'admin@omni.com; owner@omni.com; root@omni.com',
				],
			]
		);
	});

	it('turns off the export when no project is subscribed', () => {
		mockSubscriptions([]);

		render(<SecurityAnnouncementSubscriptions />);

		expect(getExportButton()).toBeDisabled();
	});

	it('shows an error and turns off the export when the load fails', () => {
		mockSubscriptions([], new Error('failed'));

		render(<SecurityAnnouncementSubscriptions />);

		expect(screen.getByRole('alert')).toBeInTheDocument();
		expect(getExportButton()).toBeDisabled();
	});
});
