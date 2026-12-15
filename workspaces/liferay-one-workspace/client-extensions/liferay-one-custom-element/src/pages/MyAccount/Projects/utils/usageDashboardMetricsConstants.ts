/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {Word} from '~/i18n';

export type UsageMetricConfig = {
	label: Word;
	metric: string;
	tooltip?: Word;
	totalLabel: Word;
};

export type UsageSummaryMetricConfig = {
	label: Word;
	metric: string;
	tooltip: Word;
};

export const EXPERIENCE_RESOURCE_METRICS: UsageMetricConfig[] = [
	{
		label: 'extensions-ram',
		metric: 'clientExtensionsRAM',
		tooltip:
			'additional-ram-in-gb-allocated-to-customers-extension-environments-with-the-liferay-cloud-infrastructure-to-run-client-extensions',
		totalLabel: 'total-ram',
	},
	{
		label: 'extensions-vcpu',
		metric: 'clientExtensionsCPU',
		tooltip:
			'additional-vcpus-allocated-to-customers-extension-environments-within-the-liferay-cloud-infrastructure-to-run-client-extensions-a-vcpu-means-a-virtual-machines-virtual-processor-to-which-a-physical-cpu-is-assigned-in-whole-or-in-part-for-the-avoidance-of-doubt-in-the-event-of-simultaneous-multithreading-in-the-same-physical-cpu-each-thread-will-be-considered-a-vcpu',
		totalLabel: 'total-vcpu',
	},
	{
		label: 'storage',
		metric: 'documentLibraryAndBackupStorage',
		tooltip:
			'the-amount-of-data-in-gbs-stored-in-the-backup-service-document-library-service-provided-through-liferay-cloud-infrastructure-and-the-customization-artifacts-built-from-the-customers-git-repository-client-extensions-and-osgi-modules',
		totalLabel: 'total-storage',
	},
	{
		label: 'database',
		metric: 'databaseStorage',
		tooltip:
			'the-amount-of-data-in-gibs-used-by-the-sql-database-instance-provisioned-as-part-of-liferay-cloud-infrastructure-including-the-database-data-itself-and-any-other-database-storage-needed-in-a-high-availability-scenario',
		totalLabel: 'total-storage',
	},
	{
		label: 'traffic-networking',
		metric: 'networkTraffic',
		tooltip:
			'amount-of-data-transferred-in-and-out-of-the-customer-applications-environment-by-load-balancer-response-to-end-users-external-integrations-and-services-in-different-zones-of-the-same-region',
		totalLabel: 'monthly-inbound-and-outbound',
	},
	{
		label: 'logs',
		metric: 'logStorage',
		tooltip:
			'volume-of-logs-in-gib-pertaining-to-the-customer-application-ingested-by-liferays-cloud-infrastructure-this-can-include-logs-from-the-default-services-custom-services-or-liferays-cloud-platform-itself',
		totalLabel: 'total-volume',
	},
];

export const LDP_SUMMARY_METRICS: UsageSummaryMetricConfig[] = [
	{
		label: 'api-requests',
		metric: 'apiRequests',
		tooltip:
			'report-and-export-api-calls-to-ldp-this-month-including-calls-you-initiate-on-top-of-product-functions-excludes-data-ingestion-and-liferays-own-built-in-calls-resets-monthly',
	},
	{
		label: 'connectors',
		metric: 'connectors',
		tooltip:
			'external-data-sources-connected-to-ldp-native-liferay-sources-dont-count',
	},
	{
		label: 'active-batch-segments',
		metric: 'activeBatchSegments',
		tooltip: 'named-saved-active-segments-that-evaluate-on-a-schedule',
	},
	{
		label: 'active-real-time-segments',
		metric: 'activeRealTimeSegments',
		tooltip:
			'named-saved-active-segments-that-evaluate-in-real-time-as-events-arrive',
	},
];

export const LEGACY_SAAS_SUPPORT_COVERAGE_URL =
	'https://one.liferay.com/w/legacy-saas-support-coverage';

export const SAAS_RESOURCE_METRICS: UsageMetricConfig[] = [
	{
		label: 'extensions-ram',
		metric: 'clientExtensionsCapacityRAM',
		tooltip: 'amount-of-ram-allocated-across-all-extension-environments',
		totalLabel: 'total-ram',
	},
	{
		label: 'extensions-vcpu',
		metric: 'clientExtensionsCapacityCPU',
		tooltip:
			'amount-of-virtual-cpus-allocated-across-all-extension-environments',
		totalLabel: 'total-vcpu',
	},
	{
		label: 'storage',
		metric: 'storageCapacityDocumentLibrary',
		tooltip: 'amount-of-storage-space-available-for-your-projects',
		totalLabel: 'total-storage',
	},
];

export const SAAS_SITE_AND_USER_METRICS: UsageMetricConfig[] = [
	{
		label: 'number-of-sites',
		metric: 'sites',
		tooltip:
			'total-number-of-unique-liferay-dxp-sites-each-comprising-a-set-of-pages-and-their-related-content',
		totalLabel: 'number-of-sites',
	},
	{
		label: 'authenticated-logins-malus',
		metric: 'monthlyActiveLoggedInUsers',
		tooltip:
			'total-unique-authenticated-users-who-visited-sites-on-this-account-at-least-once-per-month',
		totalLabel: 'authenticated-logins-malus',
	},
	{
		label: 'anonymous-page-views-apv',
		metric: 'anonymousPageViews',
		tooltip: 'total-count-of-anonymous-page-views-on-all-customer-sites',
		totalLabel: 'anonymous-page-views-apv',
	},
];
