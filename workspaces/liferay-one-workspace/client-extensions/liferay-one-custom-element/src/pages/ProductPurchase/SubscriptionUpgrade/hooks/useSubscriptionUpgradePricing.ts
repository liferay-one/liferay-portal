/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useSWR from 'swr';
import Projects from '~/services/spring-boot/Projects';

const useSubscriptionUpgradePricing = (
	projectExternalReferenceCode: string,
	key: string
) =>
	useSWR(
		`/projects/${projectExternalReferenceCode}/subscription-upgrades/${key}/price`,
		() =>
			Projects.getSubscriptionUpgradePrice(
				projectExternalReferenceCode,
				key
			),
		{revalidateOnFocus: false, shouldRetryOnError: false}
	);

export default useSubscriptionUpgradePricing;
