/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useMemo} from 'react';
import {useDataQuery} from '~/hooks/useDataQuery';
import useProductCatalogInspection from '~/pages/Admin/ProductInspector/hooks/useProductCatalogInspection';
import {usageEntitlementInspectionQuery} from '~/services/queries/usageEntitlementInspectionQuery';
import {usageOverageOrderInspectionQuery} from '~/services/queries/usageOverageOrderInspectionQuery';
import {usageReportInspectionQuery} from '~/services/queries/usageReportInspectionQuery';

import buildUsageAudit from '../utils/buildUsageAudit';
import {
	getOverageOrderExternalReferenceCodes,
	toProductIdsByExternalReferenceCode,
} from '../utils/overageOrderUtils';
import {generatesUsageReports} from '../utils/usageInspectorUtils';

import type FetcherError from '~/services/fetcher/FetcherError';
import type {UsageEntitlementScope} from '~/services/queries/usageEntitlementInspectionQuery';
import type {InspectedUsageDefinition} from '~/types/usageInspection';

export default function useUsageInspection() {
	const catalog = useProductCatalogInspection();

	const usageReports = useDataQuery(usageReportInspectionQuery(), {
		revalidateOnFocus: false,
	});

	const {audit} = catalog;

	const entitlementScopes = useMemo((): UsageEntitlementScope[] | null => {
		if (!audit) {
			return null;
		}

		const {entitlementDefinitions, usageDefinitions} = audit.inspection;

		return (usageDefinitions.items as InspectedUsageDefinition[])
			.filter(generatesUsageReports)
			.map(({id}) => ({
				entitlementDefinitionExternalReferenceCodes:
					entitlementDefinitions.items
						.filter(
							({
								externalReferenceCode,
								r_usageDefinitionToEntitlementDefinition_c_usageDefinitionId:
									usageDefinitionId,
							}) =>
								externalReferenceCode &&
								usageDefinitionId === id
						)
						.map(
							({externalReferenceCode}) =>
								externalReferenceCode ?? ''
						),
				usageDefinitionId: id,
			}));
	}, [audit]);

	const entitlements = useDataQuery(
		usageEntitlementInspectionQuery(
			entitlementScopes,
			audit?.inspection.loadedAt
		),
		{revalidateOnFocus: false}
	);

	const overageOrderExternalReferenceCodes = useMemo(() => {
		if (!audit || !usageReports.data) {
			return null;
		}

		return getOverageOrderExternalReferenceCodes(
			usageReports.data.usageReports.items,
			toProductIdsByExternalReferenceCode(audit.inspection.products.items)
		);
	}, [audit, usageReports.data]);

	const overageOrders = useDataQuery(
		usageOverageOrderInspectionQuery(
			overageOrderExternalReferenceCodes,
			`${audit?.inspection.loadedAt}-${usageReports.data?.loadedAt}`
		),
		{revalidateOnFocus: false}
	);

	const usageAudit = useMemo(() => {
		if (
			!audit ||
			!usageReports.data ||
			!entitlements.data ||
			!overageOrders.data
		) {
			return null;
		}

		return {
			...buildUsageAudit(
				audit.inspection,
				audit.index,
				usageReports.data,
				entitlements.data,
				overageOrders.data
			),
			loadedAt: `${audit.inspection.loadedAt}-${usageReports.data.loadedAt}-${entitlements.data.loadedAt}-${overageOrders.data.loadedAt}`,
		};
	}, [audit, entitlements.data, overageOrders.data, usageReports.data]);

	return {
		error:
			catalog.error ??
			(usageReports.error as FetcherError | undefined) ??
			(entitlements.error as FetcherError | undefined) ??
			(overageOrders.error as FetcherError | undefined),
		isLoading:
			catalog.isLoading ||
			usageReports.isLoading ||
			entitlements.isLoading ||
			overageOrders.isLoading ||
			(Boolean(audit) && !entitlements.data && !entitlements.error) ||
			(Boolean(overageOrderExternalReferenceCodes) &&
				!overageOrders.data &&
				!overageOrders.error),
		reload: () =>
			Promise.all([
				catalog.mutate(),
				usageReports.mutate(),
				entitlements.mutate(),
				overageOrders.mutate(),
			]),
		usageAudit,
	};
}
