/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import i18n from '~/i18n';

import UsageSetupStatus from './UsageSetupStatus';

import type {
	IncompleteUsageCollection,
	UsageEntitlementInspection,
} from '~/types/usageInspection';

const NO_PROBLEM_TEXT = i18n.translate(
	'no-usage-definition-has-a-setup-problem'
);

const USAGE_DEFINITIONS = [
	{externalReferenceCode: 'database-monthly', id: 700},
	{externalReferenceCode: 'storage-monthly', id: 701},
];

function renderStatus(
	entitlementsByUsageDefinitionId: UsageEntitlementInspection['entitlementsByUsageDefinitionId'],
	hasSetupProblems = false,
	incompleteCollections: IncompleteUsageCollection[] = []
) {
	return render(
		<UsageSetupStatus
			entitlementsByUsageDefinitionId={entitlementsByUsageDefinitionId}
			hasSetupProblems={hasSetupProblems}
			incompleteCollections={incompleteCollections}
			usageDefinitions={USAGE_DEFINITIONS}
		/>
	);
}

describe('UsageSetupStatus', () => {
	it('says that no usage definition has a setup problem when all the entitlements loaded', () => {
		renderStatus({700: {items: [{id: 1}], totalCount: 1}});

		expect(screen.getByText(NO_PROBLEM_TEXT)).toBeInTheDocument();
	});

	it('shows nothing when the entitlements loaded and a usage definition has a setup problem', () => {
		const {container} = renderStatus({}, true);

		expect(container).toBeEmptyDOMElement();
	});

	it('shows the error, and not the success message, when the entitlements of a usage definition did not load', () => {
		renderStatus({
			700: {error: '403 Forbidden', items: [], totalCount: 0},
			701: {items: [], totalCount: 0},
		});

		expect(
			screen.getByText(
				'Unable to Load the Allotment Entitlements of database-monthly'
			)
		).toBeInTheDocument();
		expect(screen.getByText('403 Forbidden')).toBeInTheDocument();
		expect(screen.queryByText(NO_PROBLEM_TEXT)).not.toBeInTheDocument();
		expect(screen.queryByText(/storage-monthly/)).not.toBeInTheDocument();
	});

	it('says that the list is not complete when the query stopped at its limit', () => {
		renderStatus({
			701: {items: [{id: 1}, {id: 2}], totalCount: 5, truncated: true},
		});

		expect(
			screen.getByText(
				/^Only 2 of 5 allotment entitlements of storage-monthly could be loaded\./
			)
		).toBeInTheDocument();
		expect(screen.queryByText(NO_PROBLEM_TEXT)).not.toBeInTheDocument();
	});

	it('names the collection that did not load, says that the checks did not run, and shows no success message', () => {
		renderStatus({}, false, [
			{
				error: '500 Internal Server Error',
				label: 'products',
				loadedCount: 0,
				totalCount: 0,
			},
		]);

		expect(screen.getByText('Unable to Load Products')).toBeInTheDocument();
		expect(
			screen.getByText('500 Internal Server Error')
		).toBeInTheDocument();
		expect(
			screen.getByText(
				i18n.translate('the-checks-that-use-these-records-did-not-run')
			)
		).toBeInTheDocument();
		expect(screen.queryByText(NO_PROBLEM_TEXT)).not.toBeInTheDocument();
	});

	it('names the collection that is not complete, and shows no success message', () => {
		renderStatus({}, false, [
			{label: 'specifications', loadedCount: 500, totalCount: 620},
		]);

		expect(screen.getByText('Specifications')).toBeInTheDocument();
		expect(
			screen.getByText(/^Only 500 of 620 records could be loaded\./)
		).toBeInTheDocument();
		expect(screen.queryByText(NO_PROBLEM_TEXT)).not.toBeInTheDocument();
	});
});
