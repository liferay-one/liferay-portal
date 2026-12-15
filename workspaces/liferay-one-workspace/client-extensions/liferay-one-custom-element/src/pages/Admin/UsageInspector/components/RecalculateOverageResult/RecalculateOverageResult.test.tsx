/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import i18n from '~/i18n';

import RecalculateOverageResult from './RecalculateOverageResult';

const NO_PRICING_TEXT = i18n.translate('the-setup-gives-no-overage-pricing');

const RECALCULATION = {
	externalReferenceCode: 'REPORT-1',
	overageAmount: 20,
	overageQuantity: 9.5,
	overageSkuQuantity: 10,
	skuExternalReferenceCode: 'SKU-OVERAGE',
};

function renderResult(outcome: object | null) {
	return render(
		<RecalculateOverageResult
			onClose={vi.fn()}
			outcome={
				outcome && {
					externalReferenceCode: 'REPORT-1',
					failed: false,
					...outcome,
				}
			}
		/>
	);
}

describe('RecalculateOverageResult', () => {
	it('shows nothing before a recalculation', () => {
		const {container} = renderResult(null);

		expect(container).toBeEmptyDOMElement();
	});

	it('shows the new SKU, the SKU quantity, and the amount', () => {
		renderResult({recalculation: RECALCULATION});

		expect(
			screen.getByText(
				'The sidecar recalculated the overage of usage report REPORT-1.'
			)
		).toBeInTheDocument();
		expect(screen.getByText(': SKU-OVERAGE')).toBeInTheDocument();
		expect(screen.getByText(': 10')).toBeInTheDocument();
		expect(screen.getByText(': 20')).toBeInTheDocument();
		expect(screen.queryByText(NO_PRICING_TEXT)).not.toBeInTheDocument();
	});

	it('says that the setup gives no overage pricing when the SKU is empty', () => {
		renderResult({
			recalculation: {
				...RECALCULATION,
				overageAmount: null,
				overageSkuQuantity: 0,
				skuExternalReferenceCode: '',
			},
		});

		expect(screen.getByText(NO_PRICING_TEXT)).toBeInTheDocument();
		expect(screen.getAllByText(`: ${i18n.translate('none')}`)).toHaveLength(
			2
		);
	});

	it('shows the error detail of a refused recalculation', () => {
		renderResult({
			errorDetail: 'It has overage order 302793',
			failed: true,
		});

		expect(
			screen.getByText(
				'Unable to Recalculate the Overage of Usage Report REPORT-1'
			)
		).toBeInTheDocument();
		expect(
			screen.getByText('It has overage order 302793')
		).toBeInTheDocument();
	});

	it('shows a general error when the answer has no detail', () => {
		renderResult({failed: true});

		expect(
			screen.getByText(i18n.translate('an-unexpected-error-occurred'))
		).toBeInTheDocument();
	});

	it('shows the amount with no floating point error', () => {
		renderResult({
			recalculation: {...RECALCULATION, overageAmount: 0.1 * 3},
		});

		expect(screen.getByText(': 0.3')).toBeInTheDocument();
	});

	it('shows the error of a reload that failed after the recalculation', () => {
		renderResult({
			recalculation: RECALCULATION,
			reloadErrorDetail: 'The catalog did not load',
			reloadFailed: true,
		});

		expect(
			screen.getByText(i18n.translate('unable-to-load-the-new-data'))
		).toBeInTheDocument();
		expect(
			screen.getByText('The catalog did not load')
		).toBeInTheDocument();
	});
});
