/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import i18n from '~/i18n';

export const AI_HUB_REGIONS = ['EU', 'US'] as const;

export type AIHubRegion = (typeof AI_HUB_REGIONS)[number];

export function getAIHubEnvironmentExternalReferenceCode(
	ownerExternalReferenceCode: string
) {
	return `AI-HUB-${ownerExternalReferenceCode}`;
}

export function getAIHubRegionLabel(region?: string) {
	if (region === 'EU') {
		return i18n.translate('europe-eu');
	}

	if (region === 'US') {
		return i18n.translate('united-states-us');
	}

	return '';
}

export function isProvisionedAIHubEnvironment(environment?: {
	externalEnvironmentId?: string;
}) {
	return Number(environment?.externalEnvironmentId) > 0;
}
