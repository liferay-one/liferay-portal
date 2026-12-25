/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

const LIFERAY_HOST_NAMES = ['liferay.atlassian.net', 'liferay.com'];

export default function isLiferayURL(url: string): boolean {
	if (!URL.canParse(url)) {
		return false;
	}

	const {hostname, protocol} = new URL(url);

	return (
		protocol === 'https:' &&
		LIFERAY_HOST_NAMES.some(
			(hostName) =>
				hostname === hostName || hostname.endsWith(`.${hostName}`)
		)
	);
}
