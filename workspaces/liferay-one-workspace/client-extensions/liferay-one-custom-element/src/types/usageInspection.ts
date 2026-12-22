/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {Word} from '~/i18n';
import type {
	InspectedCollection,
	InspectedEntry,
} from '~/types/accountInspection';
import type {CustomField} from '~/types/product';
import type {
	InspectedEntitlementDefinition,
	InspectedProduct,
	InspectedSKU,
	InspectorFinding,
	InspectorFindingRecord,
} from '~/types/productInspection';

export type InspectedUsageDefinition = InspectedEntry & {
	aggregationType?: string;
	overageBucketSize?: number;
	period?: string;
	unit?: string;
	usageSource?: string;
	usageSourceMetricKey?: string;
	usageSourceUnit?: string;
};

export type InspectedEntitlement = InspectedEntry & {
	endDate?: string;
	name?: string;
	overageRate?: number;
	overageSkuExternalReferenceCode?: string;
	r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId?: number;
	r_projectToEntitlement_c_projectERC?: string;
	skuExternalReferenceCode?: string;
	startDate?: string;
};

export type InspectedUsageReport = InspectedEntry & {
	accountExternalReferenceCode?: string;
	commerceOrderId?: number;
	dateFrom?: string;
	dateTo?: string;
	overageAmount?: number;
	overageQuantity?: number;
	overageSkuQuantity?: number;
	productExternalReferenceCode?: string;
	r_projectToUsageReport_c_projectERC?: string;
	r_projectToUsageReport_c_projectId?: number;
	r_usageDefinitionToUsageReport_c_usageDefinitionId?: number;
	skuExternalReferenceCode?: string;
};

export type WaitingUsageReport = InspectedUsageReport & {
	earliestOrderDate?: Date;
};

export type IncompleteUsageCollection = {
	error?: string;
	label: Word;
	loadedCount: number;
	totalCount: number;
};

export type InspectedOverageOrderItem = {
	customFields?: CustomField[];
	externalReferenceCode?: string;
	skuExternalReferenceCode?: string;
};

export type InspectedOverageOrder = {
	externalReferenceCode: string;
	id: number;
	orderItems?: InspectedOverageOrderItem[];
	orderStatus?: number;
	orderStatusInfo?: {label_i18n?: string};
};

export type UsageOverageOrderInspection = {
	loadedAt: number;
	orderedUsageReports?: InspectedUsageReport[];
	overageOrders: InspectedCollection<InspectedOverageOrder>;
};

export type UsageOverageOrderScope = {
	dateFrom?: string;
	dateTo?: string;
	externalReferenceCodes: string[];
	projectIds: number[];
};

export type UsageSourceSettings = {
	key: string;
	keyedByAccount: boolean;
};

export type UsageReportSettings = {
	byteUnits: string[];
	commerceChannelExternalReferenceCode: string;
	consumptionRoleAddOn: string;
	consumptionRoleAllotment: string;
	consumptionRoleOptionKey: string;
	consumptionRoleOverage: string;
	defaultCurrencyCode: string;
	quarterlyOrderDayOfMonth: number;
	reviewStatusReadyForReview: string;
	usageSources: UsageSourceSettings[];
};

export type UsageOverageOrderGeneration = {
	yearMonth: string;
};

export type UsageReportOverageRecalculation = {
	externalReferenceCode: string;
	overageAmount?: number | null;
	overageQuantity?: number | null;
	overageSkuQuantity?: number | null;
	skuExternalReferenceCode?: string | null;
};

export type AccountCurrencyInspection = {
	accountExternalReferenceCodesWithUncheckedCurrency: string[];
	accountExternalReferenceCodesWithoutCurrency: string[];
};

export type UsageReportInspection = {
	accountCurrencyInspection: AccountCurrencyInspection | null;
	loadedAt: number;
	settings: UsageReportSettings;
	usageReports: InspectedCollection<InspectedUsageReport>;
};

export type UsageEntitlementInspection = {
	entitlementsByUsageDefinitionId: Record<
		number,
		InspectedCollection<InspectedEntitlement>
	>;
	loadedAt: number;
};

export type UsageCollectionKey =
	| 'entitlementDefinitions'
	| 'entitlements'
	| 'skus'
	| 'usageDefinition'
	| 'usageReports';

export type UsageProcessStepKey =
	| 'entitlementDefinitions'
	| 'overageOrder'
	| 'overagePricing'
	| 'skus'
	| 'usageReport'
	| 'usageSource';

export type UsageFinding = InspectorFinding<UsageCollectionKey> & {
	effect: Word;
	fix: Word;
	records: InspectorFindingRecord[];
	step: UsageProcessStepKey;
};

export type UsageProcessFact = {
	label: string;
	required: boolean;
	values: string[];
};

export type UsageProcessStepStatus =
	| 'danger'
	| 'info'
	| 'notReached'
	| 'success'
	| 'warning';

export type UsageProcessStep = {
	description: string;
	facts: UsageProcessFact[];
	findings: UsageFinding[];
	key: UsageProcessStepKey;
	status: UsageProcessStepStatus;
};

export type UsageOveragePricing = {
	overageRate?: number;
	overageSkuExternalReferenceCode: string;
};

export type UsageOveragePricingSource =
	| 'entitlement'
	| 'entitlementDefinition'
	| 'none';

export type UsageEntitlementRow = InspectedEntry & {
	definitionPricing?: UsageOveragePricing;
	effectivePricing?: UsageOveragePricing;
	entitlement: InspectedEntitlement;
	entitlementDefinition?: InspectedEntitlementDefinition;
	ownPricing?: UsageOveragePricing;
	pricingSource: UsageOveragePricingSource;
	projectExternalReferenceCode: string;
};

export type UsageSKURow = InspectedEntry & {
	consumptionRole?: string;
	entitlementDefinition: InspectedEntitlementDefinition;
	product?: InspectedProduct;
	sku?: InspectedSKU;
	skuExternalReferenceCode: string;
};

export type UsageKind = {
	allotmentEntitlementDefinitions: InspectedEntitlementDefinition[];
	entitlementDefinitions: InspectedEntitlementDefinition[];
	skuRows: UsageSKURow[];
	usageDefinition: InspectedUsageDefinition;
};
