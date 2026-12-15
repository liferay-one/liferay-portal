/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {DetailedCard} from '~/components/DetailedCard/DetailedCard';
import Loading from '~/components/Loading/Loading';
import i18n, {Word} from '~/i18n';
import {useProjectUsageDashboard} from '~/pages/MyAccount/Projects/hooks/useProjectUsageDashboard';
import {
	EXPERIENCE_RESOURCE_METRICS,
	LEGACY_SAAS_SUPPORT_COVERAGE_URL,
	SAAS_RESOURCE_METRICS,
	SAAS_SITE_AND_USER_METRICS,
} from '~/pages/MyAccount/Projects/utils/usageDashboardMetricsConstants';
import {hasOverageUsage} from '~/pages/MyAccount/Projects/utils/usageMetricDisplayUtils';
import {Liferay} from '~/services/liferay/liferay';

import UtilizationCard from '../UtilizationCard/UtilizationCard';
import OverageBanner from './OverageBanner';
import UsageDonut from './UsageDonut';
import UsageMetricCard from './UsageMetricCard';
import UsageProgressBar from './UsageProgressBar';
import UsageSection from './UsageSection';
import UsageUnavailableBanner from './UsageUnavailableBanner';
import UsageUnavailableCard from './UsageUnavailableCard';

import './UsageDashboard.css';

import type {UsageDashboard as UsageDashboardType} from '~/pages/MyAccount/Projects/hooks/useProjectUsageDashboard';
import type {UtilizationProfile} from '~/pages/MyAccount/Projects/utils/resolveUtilizationProfile';
import type {UsageMetricConfig} from '~/pages/MyAccount/Projects/utils/usageDashboardMetricsConstants';

type UsageDashboardProps = {
	productExternalReferenceCode: string;
	profile: UtilizationProfile;
	projectExternalReferenceCode: string;
};

function formatBillingPeriod(): string {
	const dateTimeFormat = new Intl.DateTimeFormat(
		Liferay.ThemeDisplay.getBCP47LanguageId(),
		{month: 'long', timeZone: 'UTC', year: 'numeric'}
	);

	return dateTimeFormat.format(new Date());
}

function getLegacySaaSSupportCoverageTooltip(word: Word): string {
	return i18n.sub(word, [
		`<a href="${LEGACY_SAAS_SUPPORT_COVERAGE_URL}" rel="noopener noreferrer" target="_blank">`,
		'</a>',
	]);
}

function renderDonuts(
	metricConfigs: UsageMetricConfig[],
	usageDashboard: UsageDashboardType
) {
	return metricConfigs.map((metricConfig) => (
		<UsageMetricCard key={metricConfig.metric}>
			<UsageDonut
				label={metricConfig.label}
				metric={usageDashboard.metrics[metricConfig.metric]}
				tooltip={metricConfig.tooltip}
				totalLabel={metricConfig.totalLabel}
			/>
		</UsageMetricCard>
	));
}

export default function UsageDashboard({
	productExternalReferenceCode,
	profile,
	projectExternalReferenceCode,
}: UsageDashboardProps) {
	const {error, isLoading, usageDashboard} = useProjectUsageDashboard(
		productExternalReferenceCode,
		projectExternalReferenceCode
	);

	if (isLoading) {
		return <Loading.Page />;
	}

	if (error) {
		return <UsageUnavailableCard />;
	}

	if (
		!usageDashboard?.metrics ||
		!Object.keys(usageDashboard.metrics).length
	) {
		return <UtilizationCard />;
	}

	const isExperience = profile === 'experience-dashboard';

	const usageDataAvailable = usageDashboard.usageDataAvailable !== false;

	return (
		<DetailedCard
			cardIconAltText={i18n.translate('utilization')}
			cardTitle={i18n.translate('project-usage-metrics')}
			className="mt-3"
			clayIcon="analytics"
		>
			{!usageDataAvailable && <UsageUnavailableBanner />}

			{usageDataAvailable && hasOverageUsage(usageDashboard.metrics) && (
				<OverageBanner />
			)}

			<p className="text-neutral-7 text-small">
				{`${i18n.translate('billing-period')}: ${formatBillingPeriod()}`}
			</p>

			{!isExperience && (
				<UsageSection
					title="sites-and-users"
					tooltip={getLegacySaaSSupportCoverageTooltip(
						'consumption-metrics-and-limits-included-in-your-subscription-click-x-here-x-to-learn-more-about-quotas-and-limitations'
					)}
				>
					{SAAS_SITE_AND_USER_METRICS.map((metricConfig) => (
						<UsageMetricCard key={metricConfig.metric}>
							<UsageProgressBar
								label={metricConfig.label}
								metric={
									usageDashboard.metrics[metricConfig.metric]
								}
								tooltip={metricConfig.tooltip}
							/>
						</UsageMetricCard>
					))}
				</UsageSection>
			)}

			<UsageSection
				title="resource-usage"
				tooltip={
					isExperience
						? undefined
						: getLegacySaaSSupportCoverageTooltip(
								'current-allocation-and-usage-of-computing-resources-click-x-here-x-to-learn-more-about-the-resources-allocated-to-each-saas-plan'
							)
				}
			>
				{renderDonuts(
					isExperience
						? EXPERIENCE_RESOURCE_METRICS
						: SAAS_RESOURCE_METRICS,
					usageDashboard
				)}
			</UsageSection>
		</DetailedCard>
	);
}
