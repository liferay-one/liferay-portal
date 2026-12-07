/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useSWR from 'swr';
import Projects from '~/services/spring-boot/Projects';
import isAIHubStudioUpgrade from '~/utils/isAIHubStudioUpgrade';

import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

type ProjectAIHubStudioUpgrade = {
	projectExternalReferenceCode: string;
	subscriptionUpgrade: SubscriptionUpgrade;
};

async function getFirstProjectAIHubStudioUpgrade(
	projectExternalReferenceCodes: string[]
): Promise<ProjectAIHubStudioUpgrade | null> {
	const results = await Promise.allSettled(
		projectExternalReferenceCodes.map(
			async (projectExternalReferenceCode) => ({
				projectExternalReferenceCode,
				subscriptionUpgrade: (
					await Projects.getSubscriptionUpgrades(
						projectExternalReferenceCode
					)
				).find(isAIHubStudioUpgrade),
			})
		)
	);

	for (const result of results) {
		if (result.status === 'fulfilled' && result.value.subscriptionUpgrade) {
			return {
				projectExternalReferenceCode:
					result.value.projectExternalReferenceCode,
				subscriptionUpgrade: result.value.subscriptionUpgrade,
			};
		}
	}

	return null;
}

export function useAIHubStudioUpgrade(projectExternalReferenceCodes: string[]) {
	return useSWR(
		projectExternalReferenceCodes.length
			? [
					'/projects/subscription-upgrades/ai-hub-studio',
					...projectExternalReferenceCodes,
				]
			: null,
		() => getFirstProjectAIHubStudioUpgrade(projectExternalReferenceCodes)
	);
}

export default useAIHubStudioUpgrade;
