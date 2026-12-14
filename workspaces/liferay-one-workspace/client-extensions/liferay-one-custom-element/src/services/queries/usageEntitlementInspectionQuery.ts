/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import SearchBuilder from '~/services/fetcher/SearchBuilder';
import fetchInspectedCollection from '~/services/fetcher/fetchInspectedCollection';

import type {DataQuery} from '~/types/api';
import type {
	InspectedEntitlement,
	UsageEntitlementInspection,
} from '~/types/usageInspection';

export type UsageEntitlementScope = {
	entitlementDefinitionExternalReferenceCodes: string[];
	usageDefinitionId: number;
};

const FIELDS = [
	'endDate',
	'externalReferenceCode',
	'id',
	'name',
	'overageRate',
	'overageSkuExternalReferenceCode',
	'r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId',
	'r_projectToEntitlement_c_projectERC',
	'skuExternalReferenceCode',
	'startDate',
].join(',');

function getMonthStart(now: Date, monthOffset: number) {
	return new Date(
		Date.UTC(now.getUTCFullYear(), now.getUTCMonth() + monthOffset, 1)
	).toISOString();
}

function toFilter(
	entitlementDefinitionExternalReferenceCodes: string[],
	now: Date
) {
	const searchBuilder = new SearchBuilder()
		.group('OPEN')
		.eq('endDate', null, {unquote: true})
		.or()
		.ge('endDate', getMonthStart(now, -1))
		.group('CLOSE')
		.and()
		.group('OPEN');

	entitlementDefinitionExternalReferenceCodes.forEach(
		(externalReferenceCode, position) => {
			if (position) {
				searchBuilder.or();
			}

			searchBuilder.eq(
				'r_entitlementDefinitionToEntitlement_c_entitlementDefinitionERC',
				externalReferenceCode.replaceAll("'", "''")
			);
		}
	);

	return searchBuilder
		.group('CLOSE')
		.and()
		.group('OPEN')
		.eq('startDate', null, {unquote: true})
		.or()
		.lt('startDate', getMonthStart(now, 0))
		.group('CLOSE')
		.build();
}

async function fetchEntitlements(filter: string) {
	const fetchCollection = () =>
		fetchInspectedCollection<InspectedEntitlement>('/o/c/entitlements', {
			fields: FIELDS,
			filter,
		});

	const collection = await fetchCollection();

	return collection.error ? fetchCollection() : collection;
}

async function getUsageEntitlementInspection(
	scopes: UsageEntitlementScope[]
): Promise<UsageEntitlementInspection> {
	const now = new Date();

	const usedScopes = scopes.filter(
		({entitlementDefinitionExternalReferenceCodes}) =>
			entitlementDefinitionExternalReferenceCodes.length
	);

	const collections = await Promise.all(
		usedScopes.map(({entitlementDefinitionExternalReferenceCodes}) =>
			fetchEntitlements(
				toFilter(entitlementDefinitionExternalReferenceCodes, now)
			)
		)
	);

	return {
		entitlementsByUsageDefinitionId: Object.fromEntries(
			usedScopes.map(({usageDefinitionId}, position) => [
				usageDefinitionId,
				collections[position],
			])
		),
		loadedAt: Date.now(),
	};
}

export function usageEntitlementInspectionQuery(
	scopes: UsageEntitlementScope[] | null,
	version: number | string = ''
): DataQuery<UsageEntitlementInspection> {
	return {
		fetcher: () => getUsageEntitlementInspection(scopes ?? []),
		key: scopes ? `/usage-entitlement-inspection/${version}` : null,
	};
}
