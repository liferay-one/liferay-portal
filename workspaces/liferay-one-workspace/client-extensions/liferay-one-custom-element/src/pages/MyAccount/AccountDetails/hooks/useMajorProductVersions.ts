/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useMemo} from 'react';
import {useFetch} from '~/hooks/useFetch';
import SearchBuilder from '~/services/fetcher/SearchBuilder';

import type {APIResponse} from '~/types/api';

type MajorProductVersion = {
	externalReferenceCode: string;
	productGroup?: string;
	productGroupVersion?: string;
	productVersion?: string;
};

const MAJOR_PRODUCT_VERSIONS_PAGE_SIZE = -1;

const FILTER = [
	SearchBuilder.eq('supported', true),
	SearchBuilder.eq('versionLevel', 'major'),
].join(' and ');

function compareMajorProductVersions(
	majorProductVersion1: MajorProductVersion,
	majorProductVersion2: MajorProductVersion
) {
	const productGroupComparison = (
		majorProductVersion1.productGroup ?? ''
	).localeCompare(majorProductVersion2.productGroup ?? '');

	if (productGroupComparison) {
		return productGroupComparison;
	}

	return (majorProductVersion2.productGroupVersion ?? '').localeCompare(
		majorProductVersion1.productGroupVersion ?? '',
		undefined,
		{numeric: true}
	);
}

export default function useMajorProductVersions() {
	const {data, error, isLoading} = useFetch<APIResponse<MajorProductVersion>>(
		'/o/c/productversions',
		{
			params: {
				fields: 'externalReferenceCode,productGroup,productGroupVersion,productVersion',
				filter: FILTER,
				pageSize: MAJOR_PRODUCT_VERSIONS_PAGE_SIZE,
			},
		}
	);

	const majorProductVersions = useMemo(
		() => [...(data?.items ?? [])].sort(compareMajorProductVersions),
		[data]
	);

	return {error, isLoading, majorProductVersions};
}
