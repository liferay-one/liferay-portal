/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import classNames from 'classnames';
import Section from '~/components/Section/Section';
import i18n from '~/i18n';
import {Liferay} from '~/services/liferay/liferay';
import {formatDate} from '~/utils/dateUtils';
import {formatCurrency} from '~/utils/formatCurrency';

import type {AIHubSubscriptionUpgradePricing} from '~/types/subscriptionUpgrade';

type AIHubCostBreakdownProps = {
	pricing: AIHubSubscriptionUpgradePricing;
};

const getRemainingPeriod = ({
	remainingDays,
	remainingMonths,
}: AIHubSubscriptionUpgradePricing) => {
	const days = String(remainingDays);
	const months = String(remainingMonths);

	if (remainingMonths === 0) {
		return remainingDays === 1
			? i18n.translate('1-day')
			: i18n.sub('x-days', days);
	}

	if (remainingDays === 0) {
		return remainingMonths === 1
			? i18n.translate('1-month')
			: i18n.sub('x-months', months);
	}

	if (remainingMonths === 1) {
		return remainingDays === 1
			? i18n.translate('1-month-and-1-day')
			: i18n.sub('1-month-and-x-days', days);
	}

	return remainingDays === 1
		? i18n.sub('x-months-and-1-day', months)
		: i18n.sub('x-months-and-x-days', [months, days]);
};

const AIHubCostBreakdown = ({pricing}: AIHubCostBreakdownProps) => {
	const format = (amount: number) =>
		formatCurrency(
			amount,
			pricing.currencyCode,
			Liferay.ThemeDisplay.getBCP47LanguageId()
		);

	const remainingPeriod = getRemainingPeriod(pricing);

	const rows = [
		{
			label: i18n.translate('current-subscription'),
			value: i18n.sub('x-per-month', format(pricing.currentMonthlyPrice)),
		},
		{
			credit: true,
			label: i18n.sub('credit-x-remaining', remainingPeriod),
			value: format(pricing.credit),
		},
		{
			label: i18n.sub('new-subscription-x', 'studio'),
			value: i18n.sub('x-per-month', format(pricing.targetMonthlyPrice)),
		},
		{
			label: i18n.sub('new-subscription-cost-x', remainingPeriod),
			value: format(pricing.targetCost),
		},
	];

	return (
		<>
			<Section
				className="subscription-upgrade-summary-item"
				label={i18n.translate('cost-breakdown')}
			>
				{rows.map(({credit, label, value}) => (
					<div
						className="d-flex justify-content-between mb-2"
						key={label}
					>
						<span>{label}</span>

						<span
							className={classNames('font-weight-semi-bold', {
								'text-success': credit,
							})}
						>
							{value}
						</span>
					</div>
				))}
			</Section>

			<Section
				className="subscription-upgrade-summary-item"
				label={i18n.translate('total-excluding-taxes')}
			>
				<div className="align-items-center d-flex justify-content-between">
					<small className="text-muted">
						{i18n.sub(
							'current-contract-ends-x-the-contract-end-date-remains-unchanged',
							formatDate(pricing.contractEndDate)
						)}
					</small>

					<strong className="h4 mb-0">{format(pricing.total)}</strong>
				</div>
			</Section>
		</>
	);
};

export default AIHubCostBreakdown;
