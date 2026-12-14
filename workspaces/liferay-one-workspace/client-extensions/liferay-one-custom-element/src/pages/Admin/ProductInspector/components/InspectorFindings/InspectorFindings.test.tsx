/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';
import i18n from '~/i18n';

import InspectorFindings from './InspectorFindings';

function renderFindings(finding: object) {
	return render(
		<InspectorFindings
			collectionLabels={{usageDefinition: 'usage-definition'}}
			emptyMessage="no-setup-findings-for-this-usage-definition"
			findings={[
				{
					collection: 'usageDefinition',
					ids: [700],
					message: 'the-usage-definition-has-no-overage-bucket-size',
					severity: 'danger',
					...finding,
				},
			]}
			onSelect={vi.fn()}
		/>
	);
}

describe('InspectorFindings', () => {
	it('shows the problem, the fix, and the effect of a finding that has them', () => {
		renderFindings({
			effect: 'the-usage-definition-has-no-overage-bucket-size-effect',
			fix: 'the-usage-definition-has-no-overage-bucket-size-fix',
		});

		expect(
			screen.getByText(
				i18n.translate(
					'the-usage-definition-has-no-overage-bucket-size'
				)
			)
		).toBeInTheDocument();
		expect(screen.getByText(i18n.translate('fix'))).toBeInTheDocument();
		expect(
			screen.getByText(
				i18n.translate(
					'the-usage-definition-has-no-overage-bucket-size-fix'
				)
			)
		).toBeInTheDocument();
		expect(screen.getByText(i18n.translate('effect'))).toBeInTheDocument();
		expect(
			screen.getByText(
				i18n.translate(
					'the-usage-definition-has-no-overage-bucket-size-effect'
				)
			)
		).toBeInTheDocument();
	});

	it('shows each cause, and links each record that has a URL', () => {
		renderFindings({
			causes: [
				{
					key: 'allotment-entitlement-definitions-have-no-overage-sku',
					values: ['allotment', 'Overage SKU'],
				},
			],
			records: [
				{
					detail: 'Set the field.',
					guidance: 'Set Unit to GiB.',
					guidanceKind: 'value',
					href: 'http://localhost/record',
					id: 1,
					label: 'RECORD-1',
				},
				{id: 2, label: 'RECORD-2'},
			],
		});

		expect(screen.getByText(i18n.translate('cause'))).toBeInTheDocument();
		expect(
			screen.getByText(
				'Entitlement definitions of allotment SKUs have no Overage SKU.'
			)
		).toBeInTheDocument();
		expect(screen.getByText('Set Unit to GiB.')).toBeInTheDocument();
		expect(
			screen.getByText(i18n.translate('value-to-set'))
		).toBeInTheDocument();
		expect(screen.getByRole('link', {name: 'RECORD-1'})).toHaveAttribute(
			'href',
			'http://localhost/record'
		);
		expect(screen.getByText('Set the field.')).toBeInTheDocument();
		expect(screen.getByText('RECORD-2')).toBeInTheDocument();
		expect(screen.queryByRole('link', {name: 'RECORD-2'})).toBeNull();
		expect(screen.queryByText(/IDs:/)).toBeNull();
	});

	it('shows only the problem of a finding with no fix and no effect', () => {
		renderFindings({});

		expect(screen.queryByText(i18n.translate('fix'))).toBeNull();
		expect(screen.queryByText(i18n.translate('effect'))).toBeNull();
	});
});
