/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useSWR, {ScopedMutator, useSWRConfig} from 'swr';
import Projects from '~/services/spring-boot/Projects';
import isAIHubStudioUpgrade from '~/utils/isAIHubStudioUpgrade';

import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

const BATCH_SIZE = 5;

type ProjectAIHubStudioUpgrade = {
	projectExternalReferenceCode: string;
	subscriptionUpgrade: SubscriptionUpgrade;
};

async function getFirstProjectAIHubStudioUpgrade(
	mutate: ScopedMutator,
	projectExternalReferenceCodes: string[]
): Promise<ProjectAIHubStudioUpgrade | null> {
	for (
		let index = 0;
		index < projectExternalReferenceCodes.length;
		index += BATCH_SIZE
	) {
		const results = await Promise.allSettled(
			projectExternalReferenceCodes
				.slice(index, index + BATCH_SIZE)
				.map(async (projectExternalReferenceCode) => {
					const subscriptionUpgrades =
						await Projects.getSubscriptionUpgrades(
							projectExternalReferenceCode
						);

					mutate(
						`/projects/${projectExternalReferenceCode}/subscription-upgrades`,
						subscriptionUpgrades,
						{revalidate: false}
					);

					return {
						projectExternalReferenceCode,
						subscriptionUpgrade:
							subscriptionUpgrades.find(isAIHubStudioUpgrade),
					};
				})
		);

		for (const result of results) {
			if (
				result.status === 'fulfilled' &&
				result.value.subscriptionUpgrade
			) {
				return {
					projectExternalReferenceCode:
						result.value.projectExternalReferenceCode,
					subscriptionUpgrade: result.value.subscriptionUpgrade,
				};
			}
		}
	}

	return null;
}

export function useAIHubStudioUpgrade(projectExternalReferenceCodes: string[]) {
	const {mutate} = useSWRConfig();

	return useSWR(
		projectExternalReferenceCodes.length
			? [
					'/projects/subscription-upgrades/ai-hub-studio',
					...projectExternalReferenceCodes,
				]
			: null,
		() =>
			getFirstProjectAIHubStudioUpgrade(
				mutate,
				projectExternalReferenceCodes
			),
		{shouldRetryOnError: false}
	);
}

export default useAIHubStudioUpgrade;
