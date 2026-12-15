/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import i18n, {Word} from '~/i18n';
import {useProjectUsageDashboard} from '~/pages/MyAccount/Projects/hooks/useProjectUsageDashboard';
import {
	EXPERIENCE_RESOURCE_METRICS,
	LEGACY_SAAS_SUPPORT_COVERAGE_URL,
	SAAS_RESOURCE_METRICS,
	SAAS_SITE_AND_USER_METRICS,
} from '~/pages/MyAccount/Projects/utils/usageDashboardMetricsConstants';

import LegacyDashboardPreview from './LegacyDashboardPreview';
import UsageDashboard from './UsageDashboard';

import type {UtilizationProfile} from '~/pages/MyAccount/Projects/utils/resolveUtilizationProfile';

vi.mock('recharts', async (importOriginal) => ({
	...(await importOriginal<typeof import('recharts')>()),
	ResponsiveContainer: ({children}: {children: ReactNode}) => (
		<div>{children}</div>
	),
}));

vi.mock('~/pages/MyAccount/Projects/hooks/useProjectUsageDashboard', () => ({
	useProjectUsageDashboard: vi.fn(),
}));

const EXPERIENCE_TOOLTIPS: Word[] = [
	'additional-ram-in-gb-allocated-to-customers-extension-environments-with-the-liferay-cloud-infrastructure-to-run-client-extensions',
	'additional-vcpus-allocated-to-customers-extension-environments-within-the-liferay-cloud-infrastructure-to-run-client-extensions-a-vcpu-means-a-virtual-machines-virtual-processor-to-which-a-physical-cpu-is-assigned-in-whole-or-in-part-for-the-avoidance-of-doubt-in-the-event-of-simultaneous-multithreading-in-the-same-physical-cpu-each-thread-will-be-considered-a-vcpu',
	'the-amount-of-data-in-gbs-stored-in-the-backup-service-document-library-service-provided-through-liferay-cloud-infrastructure-and-the-customization-artifacts-built-from-the-customers-git-repository-client-extensions-and-osgi-modules',
	'the-amount-of-data-in-gibs-used-by-the-sql-database-instance-provisioned-as-part-of-liferay-cloud-infrastructure-including-the-database-data-itself-and-any-other-database-storage-needed-in-a-high-availability-scenario',
	'amount-of-data-transferred-in-and-out-of-the-customer-applications-environment-by-load-balancer-response-to-end-users-external-integrations-and-services-in-different-zones-of-the-same-region',
	'volume-of-logs-in-gib-pertaining-to-the-customer-application-ingested-by-liferays-cloud-infrastructure-this-can-include-logs-from-the-default-services-custom-services-or-liferays-cloud-platform-itself',
];

const SAAS_METRIC_TOOLTIPS: Word[] = [
	'total-number-of-unique-liferay-dxp-sites-each-comprising-a-set-of-pages-and-their-related-content',
	'total-unique-authenticated-users-who-visited-sites-on-this-account-at-least-once-per-month',
	'total-count-of-anonymous-page-views-on-all-customer-sites',
	'amount-of-ram-allocated-across-all-extension-environments',
	'amount-of-virtual-cpus-allocated-across-all-extension-environments',
	'amount-of-storage-space-available-for-your-projects',
];

function getTooltipTitles(container: HTMLElement) {
	return Array.from(
		container.querySelectorAll('[data-title-set-as-html]'),
		(element) => element.getAttribute('title')
	);
}

function renderUsageDashboard(profile: UtilizationProfile) {
	return render(
		<UsageDashboard
			productExternalReferenceCode="PRODUCT"
			profile={profile}
			projectExternalReferenceCode="PRJCT-001"
		/>
	);
}

beforeEach(() => {
	const metrics = Object.fromEntries(
		[
			...EXPERIENCE_RESOURCE_METRICS,
			...SAAS_RESOURCE_METRICS,
			...SAAS_SITE_AND_USER_METRICS,
		].map(({metric}) => [metric, {maxCount: 10, percentage: '0'}])
	);

	vi.mocked(useProjectUsageDashboard).mockReturnValue({
		isLoading: false,
		usageDashboard: {metrics, usageDataAvailable: false},
	});
});

describe('[ROUTE-MY-ACCOUNT-PRODUCTERC] UsageDashboard', () => {
	it('shows a tooltip for each metric of the experience dashboard and none for its section', () => {
		const {container} = renderUsageDashboard('experience-dashboard');

		expect(getTooltipTitles(container)).toEqual(
			EXPERIENCE_TOOLTIPS.map((word) => i18n.translate(word))
		);
	});

	it('shows a tooltip for each metric and each section of the SaaS dashboard', () => {
		const {container} = renderUsageDashboard('saas-plan-dashboard');

		const titles = getTooltipTitles(container);

		expect(titles).toHaveLength(8);

		expect(titles).toEqual(
			expect.arrayContaining(
				SAAS_METRIC_TOOLTIPS.map((word) => i18n.translate(word))
			)
		);

		const sectionTitles = titles.filter((title) =>
			title?.includes(LEGACY_SAAS_SUPPORT_COVERAGE_URL)
		);

		expect(sectionTitles).toHaveLength(2);

		sectionTitles.forEach((sectionTitle) => {
			expect(sectionTitle).toContain(
				`<a href="${LEGACY_SAAS_SUPPORT_COVERAGE_URL}" rel="noopener noreferrer" target="_blank">here</a>`
			);
			expect(sectionTitle).not.toMatch(/\{\d\}/);
		});
	});
});

describe('[ROUTE-MY-ACCOUNT-PRODUCTERC] LegacyDashboardPreview', () => {
	it('shows no tooltips', () => {
		const {container} = render(<LegacyDashboardPreview />);

		expect(getTooltipTitles(container)).toHaveLength(0);
	});
});
