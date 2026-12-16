/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

export type ProjectLicensingSetting =
	| 'allowComplimentary'
	| 'allowPermanentLicenses'
	| 'allowSelfProvisioning';

export type ProjectLicensingSettings = Record<
	ProjectLicensingSetting,
	boolean | null
> & {
	externalReferenceCode: string;
	id: number;
	name: string;
};

export type ProjectSecurityAnnouncements = {
	externalReferenceCode: string;
	productVersionExternalReferenceCode: string;
	subscribeToSecurityAnnouncements: boolean;
};

export type ProjectSecurityAnnouncementsRow = ProjectSecurityAnnouncements & {
	id: number;
	name: string;
};

export type SecurityAnnouncementSubscription = {
	accountExternalReferenceCode: string;
	accountName: string;
	contactEmailAddresses: string[];
	externalReferenceCode: string;
	majorVersion: string;
	name: string;
};
