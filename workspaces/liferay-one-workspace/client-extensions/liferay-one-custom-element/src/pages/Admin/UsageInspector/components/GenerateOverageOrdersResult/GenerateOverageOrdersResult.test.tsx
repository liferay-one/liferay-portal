/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import i18n from '~/i18n';

import GenerateOverageOrdersResult from './GenerateOverageOrdersResult';

describe('GenerateOverageOrdersResult', () => {
	it('shows nothing before a generation', () => {
		const {container} = render(
			<GenerateOverageOrdersResult onClose={vi.fn()} outcome={null} />
		);

		expect(container).toBeEmptyDOMElement();
	});

	it('shows the month of the generation', () => {
		render(
			<GenerateOverageOrdersResult
				onClose={vi.fn()}
				outcome={{
					failed: false,
					inProgress: false,
					yearMonth: '2026-11',
				}}
			/>
		);

		expect(
			screen.getByText(
				'The sidecar generated the overage orders that are due for 2026-11 and earlier.'
			)
		).toBeInTheDocument();
	});

	it('says that another generation is in progress, with the error detail', () => {
		render(
			<GenerateOverageOrdersResult
				onClose={vi.fn()}
				outcome={{
					errorDetail: 'Another generation is in progress',
					failed: true,
					inProgress: true,
				}}
			/>
		);

		expect(
			screen.getByText(
				i18n.translate(
					'another-generation-of-overage-orders-is-in-progress'
				)
			)
		).toBeInTheDocument();
		expect(
			screen.getByText('Another generation is in progress')
		).toBeInTheDocument();
	});

	it('shows a general error when the answer has no detail', () => {
		render(
			<GenerateOverageOrdersResult
				onClose={vi.fn()}
				outcome={{failed: true, inProgress: false}}
			/>
		);

		expect(
			screen.getByText(
				i18n.translate('unable-to-generate-the-overage-orders')
			)
		).toBeInTheDocument();
		expect(
			screen.getByText(i18n.translate('an-unexpected-error-occurred'))
		).toBeInTheDocument();
	});

	it('shows a general error when a reload fails with no detail', () => {
		render(
			<GenerateOverageOrdersResult
				onClose={vi.fn()}
				outcome={{
					failed: false,
					inProgress: false,
					reloadFailed: true,
					yearMonth: '2026-11',
				}}
			/>
		);

		expect(
			screen.getByText(i18n.translate('unable-to-load-the-new-data'))
		).toBeInTheDocument();
		expect(
			screen.getByText(i18n.translate('an-unexpected-error-occurred'))
		).toBeInTheDocument();
	});
});
