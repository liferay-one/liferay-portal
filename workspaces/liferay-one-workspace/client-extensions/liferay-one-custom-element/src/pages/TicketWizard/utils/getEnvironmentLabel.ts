/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {translateLabel} from '~/i18n';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';

export function getEnvironmentName({
	externalReferenceCode,
	hostName,
	name,
}: ProjectEnvironment): string {
	return name || hostName || externalReferenceCode;
}

export default function getEnvironmentLabel(
	environment: ProjectEnvironment
): string {
	const {offering, type} = environment;

	const details = [offering, translateLabel(type)].filter(Boolean).join(', ');

	const name = getEnvironmentName(environment);

	return details ? `${name} (${details})` : name;
}
