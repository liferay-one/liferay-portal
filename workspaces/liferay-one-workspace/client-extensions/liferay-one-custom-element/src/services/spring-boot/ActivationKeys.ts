/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {downloadFile} from '~/utils/downloadFileUtils';

import {OneSpringBootOAuth2} from './OAuth2Client';

export type GenerateFormBundleProduct = {
	app: boolean;
	availableCount: number;
	entitlementId: number;
	externalReferenceCode: string;
	licensable: boolean;
	licenseKeyFamily: string;
	licensedVersions: string[];
	name: string;
};

export type GenerateFormKeyType = {
	entitlementId: number;
	key: string;
	licenseEntryType: string;
	productKey: string;
	subscriptions: GenerateFormSubscription[];
	unlimited?: boolean;
	virtualCluster: boolean;
};

export type GenerateFormSubscription = {
	availableCount: number;
	endDate?: string;
	entitlementId: number;
	instanceSize: number;
	licenseKeyDurationDays: number;
	licenseKeyExpirationDate?: string;
	startDate?: string;
	temporary?: boolean;
	totalCount: number;
};

export type GenerateFormProduct = {
	app?: boolean;
	appLicense?: boolean;
	developerVersions: string[];
	entitlementId: number;
	externalReferenceCode: string;
	keyTypes: GenerateFormKeyType[];
	licenseKeyFamily: string;
	name: string;
	versions: string[];
};

export type GenerateForm = {
	bundleProducts: GenerateFormBundleProduct[];
	products: GenerateFormProduct[];
};

export type ActivationKeyServer = {
	hostName: string;
	ipAddresses: string;
	macAddresses: string;
};

export type ActivationKeyServerField = keyof ActivationKeyServer;

export type ActivationKeyLicenseKeyCounts = Record<
	string,
	{totalCount?: number; usedCount: number}
>;

export type ActivationKeyScope =
	| {accountExternalReferenceCode: string}
	| {projectExternalReferenceCode: string};

export type ActivationKeySummaryKeyType = {
	endDate?: string;
	key: string;
	startDate?: string;
};

export type ActivationKeySummary = {
	cloudNativeKeyTypes: ActivationKeySummaryKeyType[];
	generatable: boolean;
	provisionable: boolean;
	restrictedKeyTypes: string[];
};

export type GenerateActivationKeyRequest = ActivationKeyScope & {
	bundleEntitlementIds: number[];
	description?: string;
	domains?: string;
	environmentName: string;
	keyType: string;
	maxClusterNodes?: number;
	purpose?: string;
	renewedActivationKeyExternalReferenceCode?: string;
	servers: ActivationKeyServer[];
	startDate?: string;
	subscriptionEntitlementId: number;
	version?: string;
	virtualCluster?: boolean;
};

export type GeneratedActivationKey = {
	activationKeyId: number;
	externalReferenceCode: string;
};

class ActivationKeysOAuth2 extends OneSpringBootOAuth2 {
	async deactivateActivationKey(activationKeyId: string): Promise<void> {
		await this.patch(`/${activationKeyId}/active`, {active: false});
	}

	async downloadActivationKey(activationKeyId: string, name: string) {
		const response = await this.get<Response>(
			`/${activationKeyId}/download`,
			{earlyReturn: true}
		);

		await downloadFile(name, response);
	}

	generateActivationKey(
		body: GenerateActivationKeyRequest
	): Promise<GeneratedActivationKey> {
		return this.post('/generate', body);
	}

	getGenerateForm(
		scope: ActivationKeyScope,
		renewedActivationKeyExternalReferenceCode?: string
	): Promise<GenerateForm> {
		const searchParams = new URLSearchParams(scope);

		if (renewedActivationKeyExternalReferenceCode) {
			searchParams.set(
				'renewedActivationKeyExternalReferenceCode',
				renewedActivationKeyExternalReferenceCode
			);
		}

		return this.get<GenerateForm>(`/generate-form?${searchParams}`);
	}

	getLicenseKeyCounts(
		scope: ActivationKeyScope
	): Promise<ActivationKeyLicenseKeyCounts> {
		const searchParams = new URLSearchParams(scope);

		return this.get<ActivationKeyLicenseKeyCounts>(
			`/license-key-counts?${searchParams}`
		);
	}

	getSummary(scope: ActivationKeyScope): Promise<ActivationKeySummary> {
		const searchParams = new URLSearchParams(scope);

		return this.get<ActivationKeySummary>(`/summary?${searchParams}`);
	}

	async getSubscription(activationKeyId: string): Promise<boolean> {
		const {subscribed} = await this.get<{subscribed: boolean}>(
			`/subscriptions?activationKeyId=${activationKeyId}`
		);

		return subscribed ?? false;
	}

	async reactivateActivationKey(activationKeyId: string): Promise<void> {
		await this.patch(`/${activationKeyId}/active`, {active: true});
	}

	async subscribe(activationKeyId: string): Promise<void> {
		await this.put(`/subscriptions?activationKeyIds=${activationKeyId}`);
	}

	async unsubscribe(activationKeyId: string): Promise<void> {
		await this.delete(`/subscriptions?activationKeyIds=${activationKeyId}`);
	}
}

const ActivationKeys = new ActivationKeysOAuth2('/activation-keys');

export default ActivationKeys;
