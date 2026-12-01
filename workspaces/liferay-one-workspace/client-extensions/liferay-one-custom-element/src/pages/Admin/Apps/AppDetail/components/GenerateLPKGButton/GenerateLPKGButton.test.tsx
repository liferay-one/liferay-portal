/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {Liferay} from '~/services/liferay/liferay';

import GenerateLPKGButton from './GenerateLPKGButton';

import type {Product} from '~/types/product';

const {postLPKG} = vi.hoisted(() => ({postLPKG: vi.fn()}));

vi.mock('~/services/spring-boot/Products', () => ({
	default: {postLPKG},
}));

function createProduct(code: number, type: string) {
	return {
		productId: 11,
		productSpecifications: [
			{specificationKey: 'type', value: {en_US: type}},
		],
		workflowStatusInfo: {code},
	} as unknown as Product;
}

describe('GenerateLPKGButton [ROUTE-ADMIN-MP-APPS-PRODUCTID]', () => {
	beforeEach(() => {
		vi.clearAllMocks();
		vi.restoreAllMocks();
	});

	it('does not render for an app that is not approved', () => {
		const {container} = render(
			<GenerateLPKGButton product={createProduct(1, 'dxp')} />
		);

		expect(container).toBeEmptyDOMElement();
	});

	it('does not render for an approved app that is not a DXP app', () => {
		const {container} = render(
			<GenerateLPKGButton product={createProduct(0, 'cloud')} />
		);

		expect(container).toBeEmptyDOMElement();
	});

	it('generates the LPKG files and shows the count', async () => {
		const openToast = vi.spyOn(Liferay.Util, 'openToast');

		postLPKG.mockResolvedValue({count: 2});

		render(<GenerateLPKGButton product={createProduct(0, 'dxp')} />);

		fireEvent.click(screen.getByRole('button', {name: /Generate LPKG/}));

		await waitFor(() =>
			expect(openToast).toHaveBeenCalledWith({
				message: 'The number of generated LPKG files is 2.',
				type: 'success',
			})
		);

		expect(postLPKG).toHaveBeenCalledWith(11);
	});

	it('shows an information message when no package is pending', async () => {
		const openToast = vi.spyOn(Liferay.Util, 'openToast');

		postLPKG.mockResolvedValue({count: 0});

		render(<GenerateLPKGButton product={createProduct(0, 'dxp')} />);

		fireEvent.click(screen.getByRole('button', {name: /Generate LPKG/}));

		await waitFor(() =>
			expect(openToast).toHaveBeenCalledWith({
				message: 'Every package of the app already has an LPKG file.',
				type: 'info',
			})
		);
	});

	it('shows the error detail from the server', async () => {
		const openToast = vi.spyOn(Liferay.Util, 'openToast');

		postLPKG.mockRejectedValue({
			info: {detail: 'The app is not approved'},
		});

		render(<GenerateLPKGButton product={createProduct(0, 'dxp')} />);

		fireEvent.click(screen.getByRole('button', {name: /Generate LPKG/}));

		await waitFor(() =>
			expect(openToast).toHaveBeenCalledWith({
				message: 'The app is not approved',
				type: 'danger',
			})
		);
	});
});
