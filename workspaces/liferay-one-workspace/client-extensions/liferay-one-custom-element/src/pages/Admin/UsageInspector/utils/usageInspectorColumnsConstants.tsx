/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {Link} from 'react-router';
import i18n from '~/i18n';
import getAccountPath from '~/pages/Admin/AccountInspector/utils/getAccountPath';
import {getProductName} from '~/pages/Admin/ProductInspector/utils/productCatalogUtils';
import {
	getEntitlementDefinitionName,
	getEntitlementDefinitionPath,
	getProductPath,
} from '~/pages/Admin/ProductInspector/utils/productInspectorColumnsUtils';
import {formatDate} from '~/utils/dateUtils';

import type {Word} from '~/i18n';
import type {InspectorTableColumn} from '~/pages/Admin/components/InspectorTable/InspectorTable';
import type {
	UsageEntitlementRow,
	UsageOveragePricingSource,
	UsageSKURow,
	WaitingUsageReport,
} from '~/types/usageInspection';

const OVERAGE_PRICING_SOURCE_LABELS: Record<UsageOveragePricingSource, Word> = {
	entitlement: 'entitlement',
	entitlementDefinition: 'entitlement-definition',
	none: 'none',
};

export const USAGE_ENTITLEMENT_COLUMNS: InspectorTableColumn<UsageEntitlementRow>[] =
	[
		{
			label: 'entitlement',
			sortable: true,
			value: ({entitlement}) => entitlement.externalReferenceCode,
		},
		{
			label: 'project',
			sortable: true,
			value: ({projectExternalReferenceCode}) =>
				projectExternalReferenceCode,
		},
		{
			label: 'entitlement-definition',
			render: ({entitlementDefinition}) =>
				entitlementDefinition ? (
					<Link
						to={getEntitlementDefinitionPath(
							entitlementDefinition.externalReferenceCode
						)}
					>
						{getEntitlementDefinitionName(entitlementDefinition)}
					</Link>
				) : (
					''
				),
			sortable: true,
			value: ({entitlementDefinition}) =>
				entitlementDefinition
					? getEntitlementDefinitionName(entitlementDefinition)
					: '',
		},
		{
			label: 'overage-sku-of-the-entitlement',
			sortable: true,
			value: ({ownPricing}) =>
				ownPricing?.overageSkuExternalReferenceCode,
		},
		{
			label: 'overage-rate-of-the-entitlement',
			sortable: true,
			value: ({ownPricing}) => ownPricing?.overageRate,
		},
		{
			label: 'overage-pricing-source',
			render: ({pricingSource}) =>
				pricingSource === 'none' ? (
					<span className="text-danger">
						{i18n.translate('none')}
					</span>
				) : (
					i18n.translate(OVERAGE_PRICING_SOURCE_LABELS[pricingSource])
				),
			sortable: true,
			value: ({pricingSource}) =>
				i18n.translate(OVERAGE_PRICING_SOURCE_LABELS[pricingSource]),
		},
		{
			label: 'overage-sku-in-use',
			sortable: true,
			value: ({effectivePricing}) =>
				effectivePricing?.overageSkuExternalReferenceCode,
		},
		{
			label: 'overage-rate-in-use',
			sortable: true,
			value: ({effectivePricing}) => effectivePricing?.overageRate,
		},
		{
			hidden: true,
			label: 'sku',
			sortable: true,
			value: ({entitlement}) => entitlement.skuExternalReferenceCode,
		},
	];

export const USAGE_SKU_COLUMNS: InspectorTableColumn<UsageSKURow>[] = [
	{
		label: 'entitlement-definition',
		render: ({entitlementDefinition}) => (
			<Link
				to={getEntitlementDefinitionPath(
					entitlementDefinition.externalReferenceCode
				)}
			>
				<b>{getEntitlementDefinitionName(entitlementDefinition)}</b>
			</Link>
		),
		sortable: true,
		value: ({entitlementDefinition}) =>
			getEntitlementDefinitionName(entitlementDefinition),
	},
	{
		label: 'sku',
		sortable: true,
		value: ({skuExternalReferenceCode}) => skuExternalReferenceCode,
	},
	{
		label: 'consumption-role',
		sortable: true,
		value: ({consumptionRole}) => consumptionRole,
	},
	{
		label: 'product',
		render: ({product}) =>
			product ? (
				<Link to={getProductPath(product.externalReferenceCode)}>
					{getProductName(product)}
				</Link>
			) : (
				<span className="text-danger">
					{i18n.translate('no-product')}
				</span>
			),
		sortable: true,
		value: ({product}) => (product ? getProductName(product) : ''),
	},
	{
		label: 'unit',
		sortable: true,
		value: ({entitlementDefinition}) => entitlementDefinition.unit,
	},
	{
		label: 'overage-sku',
		sortable: true,
		value: ({entitlementDefinition}) =>
			entitlementDefinition.overageSkuExternalReferenceCode,
	},
	{
		label: 'overage-rate',
		sortable: true,
		value: ({entitlementDefinition}) => entitlementDefinition.overageRate,
	},
	{
		hidden: true,
		label: 'published',
		sortable: true,
		value: ({sku}) => sku?.published,
	},
];

export const USAGE_REPORT_COLUMNS: InspectorTableColumn<WaitingUsageReport>[] =
	[
		{label: 'id', sortable: true, value: ({id}) => id},
		{
			label: 'external-reference-code',
			sortable: true,
			value: ({externalReferenceCode}) => externalReferenceCode,
		},
		{
			label: 'account',
			render: ({accountExternalReferenceCode}) =>
				accountExternalReferenceCode ? (
					<Link to={getAccountPath(accountExternalReferenceCode)}>
						{accountExternalReferenceCode}
					</Link>
				) : (
					''
				),
			sortable: true,
			value: ({accountExternalReferenceCode}) =>
				accountExternalReferenceCode,
		},
		{
			label: 'project',
			sortable: true,
			value: ({r_projectToUsageReport_c_projectERC}) =>
				r_projectToUsageReport_c_projectERC,
		},
		{
			label: 'start-date',
			render: ({dateFrom}) => formatDate(dateFrom, ''),
			sortable: true,
			value: ({dateFrom}) => dateFrom,
		},
		{
			label: 'earliest-order-date',
			render: ({earliestOrderDate}) => formatDate(earliestOrderDate, ''),
			sortable: true,
			value: ({earliestOrderDate}) => earliestOrderDate?.toJSON(),
		},
		{
			label: 'overage-quantity',
			sortable: true,
			value: ({overageQuantity}) => overageQuantity,
		},
		{
			label: 'overage-sku',
			sortable: true,
			value: ({skuExternalReferenceCode}) => skuExternalReferenceCode,
		},
		{
			label: 'overage-sku-quantity',
			sortable: true,
			value: ({overageSkuQuantity}) => overageSkuQuantity,
		},
		{
			hidden: true,
			label: 'product',
			sortable: true,
			value: ({productExternalReferenceCode}) =>
				productExternalReferenceCode,
		},
	];
