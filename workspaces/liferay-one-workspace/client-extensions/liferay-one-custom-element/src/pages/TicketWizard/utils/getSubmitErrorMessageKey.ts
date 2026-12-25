/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

const MESSAGE_KEYS = {
	JIRA_ORGANIZATION_ERROR:
		'the-ticket-was-not-created-this-project-is-not-set-up-for-support-yet',
	JIRA_REPORTER_ERROR:
		'the-ticket-was-not-created-your-user-has-no-support-account',
	JIRA_UNAVAILABLE:
		'the-ticket-was-not-created-the-ticket-service-is-not-available',
	TOO_MANY_REQUESTS:
		'you-created-many-tickets-in-the-last-hour-try-again-later',
} as const;

export default function getSubmitErrorMessageKey(code?: string) {
	return (
		MESSAGE_KEYS[code as keyof typeof MESSAGE_KEYS] ??
		'the-ticket-was-not-created-try-again'
	);
}
