/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import i18n from '~/i18n';

import GenerateOverageOrdersModal from './GenerateOverageOrdersModal';

const LABEL = i18n.translate('generate-overage-orders');

describe('GenerateOverageOrdersModal', () => {
	it('shows nothing when it is not visible', () => {
		render(
			<GenerateOverageOrdersModal
				onCancel={vi.fn()}
				onConfirm={vi.fn()}
				saving={false}
				visible={false}
			/>
		);

		expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
	});

	it('says that the orders are for all the eligible usage reports, and confirms', async () => {
		const onConfirm = vi.fn();

		render(
			<GenerateOverageOrdersModal
				onCancel={vi.fn()}
				onConfirm={onConfirm}
				saving={false}
				visible
			/>
		);

		expect(
			await screen.findByText(
				'This action creates the overage orders for all the eligible usage reports, not only the ones on this page.'
			)
		).toBeInTheDocument();

		fireEvent.click(screen.getByRole('button', {name: LABEL}));

		expect(onConfirm).toHaveBeenCalledTimes(1);
	});

	it('disables the buttons while the request runs', async () => {
		render(
			<GenerateOverageOrdersModal
				onCancel={vi.fn()}
				onConfirm={vi.fn()}
				saving
				visible
			/>
		);

		expect(await screen.findByRole('button', {name: LABEL})).toBeDisabled();
		expect(
			screen.getByRole('button', {name: i18n.translate('cancel')})
		).toBeDisabled();
	});
});
