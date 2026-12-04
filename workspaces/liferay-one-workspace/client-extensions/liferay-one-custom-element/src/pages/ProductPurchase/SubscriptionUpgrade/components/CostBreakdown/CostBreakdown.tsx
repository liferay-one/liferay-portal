/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import Section from '~/components/Section/Section';
import i18n from '~/i18n';
import {Liferay} from '~/services/liferay/liferay';
import {formatDate} from '~/utils/dateUtils';
import {formatCurrency} from '~/utils/formatCurrency';

import './CostBreakdown.css';

import type {
	SubscriptionUpgradeLineItem,
	SubscriptionUpgradePricing,
} from '~/types/subscriptionUpgrade';

type CostBreakdownProps = {
	lineItems: SubscriptionUpgradeLineItem[];
	pricing: SubscriptionUpgradePricing;
};

const getRemainingTerm = ({
	remainingDays,
	remainingMonths,
	remainingTermPercentage,
}: SubscriptionUpgradePricing) => {
	const days = String(remainingDays);
	const months = String(remainingMonths);
	const percent = remainingTermPercentage.toFixed(2);

	if (remainingMonths === 0) {
		return remainingDays === 1
			? i18n.sub('1-day-x-percent', percent)
			: i18n.sub('x-days-x-percent', [days, percent]);
	}

	if (remainingDays === 0) {
		return remainingMonths === 1
			? i18n.sub('1-month-x-percent', percent)
			: i18n.sub('x-months-x-percent', [months, percent]);
	}

	if (remainingMonths === 1) {
		return remainingDays === 1
			? i18n.sub('1-month-and-1-day-x-percent', percent)
			: i18n.sub('1-month-and-x-days-x-percent', [days, percent]);
	}

	return remainingDays === 1
		? i18n.sub('x-months-and-1-day-x-percent', [months, percent])
		: i18n.sub('x-months-and-x-days-x-percent', [months, days, percent]);
};

const CostBreakdown = ({lineItems, pricing}: CostBreakdownProps) => {
	const format = (amount: number) =>
		formatCurrency(
			amount,
			pricing.currencyCode,
			Liferay.ThemeDisplay.getBCP47LanguageId()
		);

	return (
		<Section label={i18n.translate('cost-breakdown')}>
			<table className="table table-autofit">
				<thead>
					<tr className="small text-uppercase">
						<th className="table-cell-expand">
							{i18n.translate('item')}
						</th>

						<th className="text-center">{i18n.translate('qty')}</th>

						<th className="text-center">
							{i18n.translate('unit-price')}
						</th>

						<th className="text-right">
							{i18n.translate('total')}
						</th>
					</tr>
				</thead>

				<tbody>
					{lineItems.map((lineItem) => (
						<tr key={lineItem.name}>
							<td className="table-cell-expand">
								{lineItem.name}
							</td>

							<td className="text-center">{lineItem.quantity}</td>

							<td className="text-center">
								{format(lineItem.unitPrice)}
							</td>

							<td className="text-right">
								<strong className="d-block text-nowrap">
									{format(lineItem.total)}
								</strong>

								{lineItem.annualTotal !== undefined && (
									<small className="text-muted text-nowrap">
										{i18n.sub(
											'x-per-year',
											format(lineItem.annualTotal)
										)}
									</small>
								)}
							</td>
						</tr>
					))}
				</tbody>
			</table>

			<div className="align-items-center cost-breakdown-total d-flex justify-content-between pt-3">
				<strong>{i18n.translate('total-excluding-taxes')}</strong>

				<strong>{format(pricing.total)}</strong>
			</div>

			<div className="d-flex justify-content-between mt-4">
				<div>
					<span className="d-block">
						{i18n.translate('remaining-term')}
					</span>

					<small className="text-muted">
						{i18n.sub(
							'current-contract-ends-x-the-contract-end-date-remains-unchanged',
							formatDate(pricing.contractEndDate)
						)}
					</small>
				</div>

				<strong className="ml-3 text-nowrap">
					{getRemainingTerm(pricing)}
				</strong>
			</div>
		</Section>
	);
};

export default CostBreakdown;
