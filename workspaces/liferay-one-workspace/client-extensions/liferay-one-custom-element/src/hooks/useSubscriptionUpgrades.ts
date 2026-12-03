/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useSWR from 'swr';
import Projects from '~/services/spring-boot/Projects';

export function useSubscriptionUpgrades(projectExternalReferenceCode?: string) {
	return useSWR(
		projectExternalReferenceCode
			? `/projects/${projectExternalReferenceCode}/subscription-upgrades`
			: null,
		() => Projects.getSubscriptionUpgrades(projectExternalReferenceCode!),
		{shouldRetryOnError: false}
	);
}

export default useSubscriptionUpgrades;
