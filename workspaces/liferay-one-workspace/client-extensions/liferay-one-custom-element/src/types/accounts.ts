/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {BillingAddress} from './orders';
import type {CustomField} from './product';

export type Account = {
	customFields?: CustomField[];
	dateCreated: string;
	defaultBillingAddressId?: number;
	defaultShippingAddressId?: number;
	description: string;
	emailAddress: string;
	externalReferenceCode: string;
	id: number;
	logoURL?: string;
	name: string;
	numberOfUsers: number;
	organizationIds?: number[];
	status: number;
	taxId: string;
	type: string;
};

export type AccountAddress = BillingAddress & {
	defaultBilling?: boolean;
	defaultShipping?: boolean;
	type?: number;
};

export type AccountBrief = {
	customFields?: CustomField[];
	externalReferenceCode: string;
	id: number;
	logoURL?: string;
	name: string;
	roleBriefs: RoleBrief[];
};

export type AccountGroup = {
	customFields: {};
	externalReferenceCode: string;
	id: number;
	name: string;
};

export type AccountPostalAddresses = {
	addressCountry: string;
	addressLocality: string;
	addressRegion: string;
	addressType: string;
	id: number;
	name: string;
	phoneNumber: string;
	postalCode: number;
	primary: boolean;
	streetAddressLine1: string;
	streetAddressLine2: string;
	streetAddressLine3: string;
};

export type AccountRole = {
	accountId: number;
	description: string;
	displayName: string;
	externalReferenceCode: string;
	id: number;
	name: string;
	roleId: number;
};

export type AccountRoleType =
	| 'Account Administrator'
	| 'Account App Publisher'
	| 'Account Member'
	| 'SSA Administrator'
	| 'SSA User'
	| 'Account Solution Publisher';

export type OrganizationBrief = {
	id: number;
	name: string;
};

export type RegularRoleType =
	| 'Administrator'
	| 'Finance Administrator'
	| 'Liferay Staff'
	| 'Provisioning Administrator'
	| 'Provisioning Contact Worker'
	| 'Provisioning Worker';

export type RoleBrief = {
	id: number;
	name: string;
};

export type UserAccount = {
	accountBriefs: AccountBrief[];
	alternateName: string;
	customFields: CustomField[];
	description: string;
	emailAddress: string;
	externalReferenceCode: string;
	familyName: string;
	givenName: string;
	id: number;
	image: string;
	isCustomerAccount: boolean;
	isPublisherAccount: boolean;
	lastLoginDate: string;
	logoURL: string;
	name: string;
	newsSubscription: boolean;
	organizationBriefs?: OrganizationBrief[];
	password: string;
	roleBriefs: RoleBrief[];
	status?: number;
	type: string;
	userAccountContactInformation: {
		telephones: {
			extension: string;
			phoneNumber: string;
		}[];
	};
};
