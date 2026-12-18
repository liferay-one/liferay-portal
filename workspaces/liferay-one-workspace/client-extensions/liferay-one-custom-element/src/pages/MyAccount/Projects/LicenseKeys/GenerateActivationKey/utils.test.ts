/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';
import {sub} from '~/i18n';

import {
	buildEmptyServer,
	findMatchingVersion,
	getBundleProductUnavailableReason,
	getBundleProducts,
	getCloudNativeEnvironmentId,
	getComplimentaryDescription,
	getComplimentaryDurationDays,
	getComplimentaryExpiration,
	getComplimentaryPurpose,
	getDXPActivationCodeTypeRank,
	getDXPEnvironmentProductName,
	getDefaultBundleEntitlementIds,
	getEnvironmentTypeRank,
	getGenerateBundleEntitlementIds,
	getGenerateButtonLabel,
	getLicenseKeyFamilyLabel,
	getLicenseKeyFamilyRank,
	getLicenseKeyProductName,
	getProjectProducts,
	getSelectableProducts,
	getStepAfterSubscription,
	getStepBeforeEnvironment,
	hasAvailableKeyType,
	hasRemainingKeyType,
	hasServerInfo,
	isCloudNativeProduct,
	isComplimentaryKeyType,
	isDXPActivationCodeKeyType,
	isDXPActivationCodeVersion,
	isDeveloperKeyType,
	isLicensedForVersion,
	isServerlessKeyType,
	toRequestServers,
	toServerField,
} from './utils';

import type {
	GenerateForm,
	GenerateFormBundleProduct,
	GenerateFormKeyType,
	GenerateFormProduct,
	GenerateFormSubscription,
} from '~/services/spring-boot/ActivationKeys';

function toBundleProduct(
	app: boolean,
	externalReferenceCode: string,
	licenseKeyFamily = ''
) {
	return {
		app,
		externalReferenceCode,
		licenseKeyFamily,
	} as GenerateFormBundleProduct;
}

function toKeyType(availableCounts: number[], unlimited = false) {
	return {
		subscriptions: availableCounts.map((availableCount) => ({
			availableCount,
		})),
		unlimited,
	} as GenerateFormKeyType;
}

function toAppLicenseProduct(
	externalReferenceCode: string,
	licenseKeyFamily: string,
	name: string
) {
	return {
		...toProduct(externalReferenceCode, licenseKeyFamily),
		appLicense: true,
		name,
	};
}

function toProduct(externalReferenceCode: string, licenseKeyFamily = '') {
	return {externalReferenceCode, licenseKeyFamily} as GenerateFormProduct;
}

describe('[MOD-MYACCOUNT-PROJECTS-LICENSEKEYS-GENERATEACTIVATIONKEY] utils', () => {
	describe('getBundleProductUnavailableReason', () => {
		const usedBundleProduct = {
			availableCount: 0,
			licensable: true,
			licensedVersions: ['2026.Q3'],
		} as GenerateFormBundleProduct;

		it('blocks an add on with no key activations left', () => {
			expect(
				getBundleProductUnavailableReason(
					usedBundleProduct,
					false,
					false,
					false,
					'2026.Q3'
				)
			).toBe('no-key-activations-are-available-for-this-product');
		});

		it('does not count the activations of the required product', () => {
			expect(
				getBundleProductUnavailableReason(
					usedBundleProduct,
					false,
					false,
					true,
					'2026.Q3'
				)
			).toBeNull();
		});

		it('does not count the activations of a developer key or a renewal', () => {
			expect(
				getBundleProductUnavailableReason(
					usedBundleProduct,
					true,
					false,
					false,
					'2026.Q3'
				)
			).toBeNull();

			expect(
				getBundleProductUnavailableReason(
					usedBundleProduct,
					false,
					true,
					false,
					'2026.Q3'
				)
			).toBeNull();
		});

		it('blocks a product that has no license', () => {
			expect(
				getBundleProductUnavailableReason(
					{...usedBundleProduct, licensable: false},
					false,
					false,
					true,
					'2026.Q3'
				)
			).toBe('no-license-is-available-for-this-product');
		});

		it('blocks an add on that is not licensed for the version', () => {
			expect(
				getBundleProductUnavailableReason(
					{...usedBundleProduct, availableCount: 1},
					false,
					false,
					false,
					'2025.Q4'
				)
			).toBe('this-product-is-not-available-for-the-selected-version');
		});
	});

	describe('getBundleProducts', () => {
		const generateForm = {
			bundleProducts: [
				toBundleProduct(false, 'marketplace-product-1', 'Cloud Native'),
				toBundleProduct(false, 'marketplace-product-2', 'DXP'),
				toBundleProduct(false, 'marketplace-product-3', 'Portal'),
				toBundleProduct(false, 'PRDCT-SEARCH'),
				toBundleProduct(false, 'PRDCT-COMMERCE', 'CMP'),
				toBundleProduct(true, 'PRDCT-TEST-APP'),
			],
			products: [
				toProduct('marketplace-product-2', 'DXP'),
				toProduct('marketplace-product-3', 'Portal'),
				toAppLicenseProduct(
					'PRDCT-COMMERCE',
					'CMP',
					'Content Marketing Platform'
				),
			],
		} as GenerateForm;

		it('returns the chosen product plus the non leading bundle products', () => {
			expect(
				getBundleProducts(
					false,
					generateForm,
					'marketplace-product-2',
					false
				).map(({externalReferenceCode}) => externalReferenceCode)
			).toEqual([
				'marketplace-product-2',
				'PRDCT-SEARCH',
				'PRDCT-COMMERCE',
				'PRDCT-TEST-APP',
			]);
		});

		it('leaves out the Marketplace apps for a developer key', () => {
			expect(
				getBundleProducts(
					true,
					generateForm,
					'marketplace-product-2',
					false
				).map(({externalReferenceCode}) => externalReferenceCode)
			).toEqual([
				'marketplace-product-2',
				'PRDCT-SEARCH',
				'PRDCT-COMMERCE',
			]);
		});

		it('returns only the chosen product for an enterprise or OEM key', () => {
			expect(
				getBundleProducts(
					false,
					generateForm,
					'marketplace-product-2',
					true
				).map(({externalReferenceCode}) => externalReferenceCode)
			).toEqual(['marketplace-product-2']);
		});

		it('returns only the chosen product for an app license', () => {
			expect(
				getBundleProducts(
					false,
					generateForm,
					'PRDCT-COMMERCE',
					false
				).map(({externalReferenceCode}) => externalReferenceCode)
			).toEqual(['PRDCT-COMMERCE']);
		});

		it('returns an empty list when the product is unknown', () => {
			expect(
				getBundleProducts(false, generateForm, 'PRDCT-UNKNOWN', false)
			).toEqual([]);
		});
	});

	describe('getCloudNativeEnvironmentId', () => {
		it('returns the environment ID of the instance', () => {
			expect(
				getCloudNativeEnvironmentId({
					externalEnvironmentId: 'ENV-INSTANCE-1',
					externalReferenceCode: 'CNE-1',
				})
			).toBe('ENV-INSTANCE-1');
		});

		it('returns the external reference code of an environment that was not backfilled', () => {
			expect(
				getCloudNativeEnvironmentId({
					externalEnvironmentId: '',
					externalReferenceCode: 'CNE-1',
				})
			).toBe('CNE-1');
		});
	});

	describe('getComplimentaryDescription', () => {
		it('states the duration of the definition in days', () => {
			expect(
				getComplimentaryDescription({
					licenseKeyDurationDays: 45,
				} as GenerateFormSubscription)
			).toBe(
				sub(
					'you-can-use-this-option-to-generate-complimentary-activation-keys-that-expire-x-days-after-their-start-date-or-when-the-subscription-ends-if-that-is-earlier',
					['45']
				)
			);
		});

		it('states 30 days when the definition has no duration', () => {
			expect(
				getComplimentaryDescription({
					licenseKeyDurationDays: 0,
				} as GenerateFormSubscription)
			).toBe(
				sub(
					'you-can-use-this-option-to-generate-complimentary-activation-keys-that-expire-x-days-after-their-start-date-or-when-the-subscription-ends-if-that-is-earlier',
					['30']
				)
			);
		});
	});

	describe('getComplimentaryDurationDays', () => {
		it('uses the duration of the definition', () => {
			expect(
				getComplimentaryDurationDays({
					licenseKeyDurationDays: 45,
				} as GenerateFormSubscription)
			).toBe(45);
		});

		it('falls back to 30 days when the definition has no duration', () => {
			expect(
				getComplimentaryDurationDays({
					licenseKeyDurationDays: 0,
				} as GenerateFormSubscription)
			).toBe(30);
		});
	});

	describe('getComplimentaryExpiration', () => {
		it('renders the English alert counted from the start date', () => {
			expect(
				getComplimentaryExpiration({
					licenseKeyDurationDays: 30,
				} as GenerateFormSubscription)
			).toBe(
				'This key expires 30 days after its start date, or when the subscription ends if that is earlier.'
			);
		});

		it('states the duration of the definition in days', () => {
			expect(
				getComplimentaryExpiration({
					licenseKeyDurationDays: 45,
				} as GenerateFormSubscription)
			).toBe(
				sub(
					'this-key-expires-x-days-after-its-start-date-or-when-the-subscription-ends-if-that-is-earlier',
					['45']
				)
			);
		});

		it('states 30 days when the definition has no duration', () => {
			expect(
				getComplimentaryExpiration({
					licenseKeyDurationDays: 0,
				} as GenerateFormSubscription)
			).toBe(
				sub(
					'this-key-expires-x-days-after-its-start-date-or-when-the-subscription-ends-if-that-is-earlier',
					['30']
				)
			);
		});
	});

	describe('getComplimentaryPurpose', () => {
		it('uses the trimmed description for the other purpose', () => {
			expect(getComplimentaryPurpose('other', '  Partner demo  ')).toBe(
				'Partner demo'
			);
		});

		it('uses the purpose itself for any other purpose', () => {
			expect(getComplimentaryPurpose('evaluation', 'ignored')).toBe(
				'evaluation'
			);
		});
	});

	describe('getDefaultBundleEntitlementIds', () => {
		const bundleProducts = [
			{
				availableCount: 0,
				entitlementId: 1,
				externalReferenceCode: 'PRDCT-DXP',
				licensable: true,
			},
			{
				availableCount: 0,
				entitlementId: 2,
				externalReferenceCode: 'PRDCT-SEARCH',
				licensable: true,
			},
			{
				availableCount: 1,
				entitlementId: 3,
				externalReferenceCode: 'PRDCT-COMMERCE',
				licensable: true,
			},
			{
				availableCount: 1,
				entitlementId: 4,
				externalReferenceCode: 'PRDCT-SUPPORT',
				licensable: false,
			},
		] as GenerateFormBundleProduct[];

		it('keeps the product of the key when it has no activations left', () => {
			expect(
				getDefaultBundleEntitlementIds(
					bundleProducts,
					false,
					'PRDCT-DXP'
				)
			).toEqual([1, 3]);
		});

		it('leaves out an add on that has no activations left', () => {
			expect(
				getDefaultBundleEntitlementIds(
					bundleProducts,
					false,
					'PRDCT-COMMERCE'
				)
			).toEqual([3]);
		});

		it('keeps every licensable product of a developer key', () => {
			expect(
				getDefaultBundleEntitlementIds(
					bundleProducts,
					true,
					'PRDCT-DXP'
				)
			).toEqual([1, 2, 3]);
		});
	});

	describe('getGenerateBundleEntitlementIds', () => {
		const bundleProducts = [
			{
				availableCount: 0,
				entitlementId: 1,
				externalReferenceCode: 'PRDCT-ANALYTICS',
				licensable: true,
			},
			{
				availableCount: 1,
				entitlementId: 2,
				externalReferenceCode: 'PRDCT-COMMERCE',
				licensable: true,
			},
		] as GenerateFormBundleProduct[];

		it('uses the selected subscription for the product of the key', () => {
			expect(
				getGenerateBundleEntitlementIds(
					[1, 2],
					bundleProducts,
					'PRDCT-ANALYTICS',
					5
				)
			).toEqual([5, 2]);
		});

		it('does not repeat the selected subscription', () => {
			expect(
				getGenerateBundleEntitlementIds(
					[1, 2],
					bundleProducts,
					'PRDCT-COMMERCE',
					2
				)
			).toEqual([1, 2]);
		});

		it('keeps the selection when no subscription is selected', () => {
			expect(
				getGenerateBundleEntitlementIds(
					[1, 2],
					bundleProducts,
					'PRDCT-ANALYTICS',
					0
				)
			).toEqual([1, 2]);
		});
	});

	describe('servers', () => {
		it('picks the first filled server field', () => {
			expect(
				toServerField({
					hostName: ' ',
					ipAddresses: '10.0.0.1',
					macAddresses: '00:1A:2B:3C:4D:5E',
				})
			).toBe('ipAddresses');
			expect(
				toServerField({
					hostName: '',
					ipAddresses: '',
					macAddresses: '00:1A:2B:3C:4D:5E',
				})
			).toBe('macAddresses');
		});

		it('defaults to hostName when no field is filled', () => {
			expect(toServerField(buildEmptyServer())).toBe('hostName');
		});

		it('needs no server for an enterprise or OEM key', () => {
			expect(isServerlessKeyType('enterprise')).toBe(true);
			expect(isServerlessKeyType('oem')).toBe(true);
			expect(isServerlessKeyType('production')).toBe(false);
			expect(isServerlessKeyType('free')).toBe(false);
		});

		it('requires the field on every server for hasServerInfo', () => {
			const server = {...buildEmptyServer(), hostName: 'node-1'};

			expect(hasServerInfo([server], 'hostName')).toBe(true);
			expect(
				hasServerInfo([server, buildEmptyServer()], 'hostName')
			).toBe(false);
		});

		it('sends every server field that was typed', () => {
			const server = {
				hostName: ' node-1 ',
				ipAddresses: '10.0.0.1\n',
				macAddresses: '00:1A:2B:3C:4D:5E',
			};

			expect(toRequestServers([server, buildEmptyServer()])).toEqual([
				{
					hostName: 'node-1',
					ipAddresses: '10.0.0.1',
					macAddresses: '00:1A:2B:3C:4D:5E',
				},
				buildEmptyServer(),
			]);
		});

		it('keeps every server field of a renewed key', () => {
			const servers = [
				{
					hostName: 'node-1',
					ipAddresses: '10.0.0.1',
					macAddresses: '00:1A:2B:3C:4D:5E',
				},
				{
					hostName: 'node-1',
					ipAddresses: '10.0.0.2',
					macAddresses: '00:1A:2B:3C:4D:5E',
				},
			];

			expect(toRequestServers(servers)).toEqual(servers);
		});
	});

	describe('getProjectProducts', () => {
		it('keeps every leading product in rank order', () => {
			const cloudNative = toProduct('PRDCT-CLOUD-NATIVE', 'Cloud Native');
			const dxp = toProduct('PRDCT-DXP', 'DXP');
			const portal = toProduct('PRDCT-PORTAL', 'Portal');

			expect(
				getProjectProducts([
					toProduct('PRDCT-ADDON', 'Add-On'),
					portal,
					dxp,
					cloudNative,
				])
			).toEqual([cloudNative, dxp, portal]);
		});

		it('keeps the app licenses after every leading product', () => {
			const cloudNative = toProduct('PRDCT-CLOUD-NATIVE', 'Cloud Native');
			const cmp = toAppLicenseProduct(
				'PRDCT-CMP',
				'CMP',
				'Content Marketing Platform'
			);
			const dxp = toProduct('PRDCT-DXP', 'DXP');

			expect(getProjectProducts([cmp, dxp, cloudNative])).toEqual([
				cloudNative,
				dxp,
				cmp,
			]);
		});

		it('keeps the app licenses next to the leading product by name', () => {
			const cmp = toAppLicenseProduct(
				'PRDCT-CMP',
				'CMP',
				'Content Marketing Platform'
			);
			const dsr = toAppLicenseProduct(
				'PRDCT-DSR',
				'DSR',
				'Digital Sales Room'
			);
			const dxp = toProduct('PRDCT-DXP', 'DXP');
			const newApp = toAppLicenseProduct(
				'PRDCT-NEW-APP',
				'NEW',
				'Brand New App'
			);

			expect(
				getProjectProducts([
					dsr,
					toProduct('PRDCT-ADDON', 'Add-On'),
					dxp,
					cmp,
					newApp,
				])
			).toEqual([dxp, newApp, cmp, dsr]);
		});

		it('drops a CMP that is not licensed as an app', () => {
			const dxp = toProduct('PRDCT-DXP', 'DXP');

			expect(
				getProjectProducts([toProduct('PRDCT-CMP', 'CMP'), dxp])
			).toEqual([dxp]);
		});

		it('keeps every product when none has a leading family', () => {
			const products = [
				toProduct('PRDCT-TEST-APP'),
				toProduct('PRDCT-COMMERCE', 'CMP'),
			];

			expect(getProjectProducts(products)).toEqual(products);
		});
	});

	describe('getSelectableProducts', () => {
		const addOn = toProduct('PRDCT-ADDON', 'Add-On');
		const app = {...toProduct('PRDCT-APP'), app: true};
		const cmp = toAppLicenseProduct(
			'PRDCT-CMP',
			'CMP',
			'Content Marketing Platform'
		);
		const dxp = toProduct('PRDCT-DXP', 'DXP');
		const trial = toProduct('PRDCT-DXP-TRIAL', 'DXP');

		it('offers only the preselected app', () => {
			expect(
				getSelectableProducts('PRDCT-APP', [trial, app], false)
			).toEqual([app]);
		});

		it('leaves the apps out of a new key without a preselected app', () => {
			expect(getSelectableProducts(null, [app, trial], false)).toEqual([
				trial,
			]);
			expect(
				getSelectableProducts('PRDCT-DXP-TRIAL', [app, trial], false)
			).toEqual([trial]);
		});

		it('keeps the leading products of a project and its CMP', () => {
			expect(
				getSelectableProducts(null, [addOn, cmp, dxp], true)
			).toEqual([dxp, cmp]);
		});

		it('keeps every product of an account', () => {
			expect(getSelectableProducts(null, [cmp, dxp], false)).toEqual([
				cmp,
				dxp,
			]);
		});
	});

	describe('ranks', () => {
		it('ranks leading license key families in order and others last', () => {
			expect(getLicenseKeyFamilyRank('Cloud Native')).toBe(0);
			expect(getLicenseKeyFamilyRank('DXP')).toBe(1);
			expect(getLicenseKeyFamilyRank('Portal')).toBe(2);
			expect(getLicenseKeyFamilyRank('CMP')).toBe(3);
			expect(getLicenseKeyFamilyRank('')).toBe(3);
		});

		it('ranks environment types in order and unknown types last', () => {
			expect(getEnvironmentTypeRank('production')).toBe(0);
			expect(getEnvironmentTypeRank('uat')).toBe(1);
			expect(getEnvironmentTypeRank('non-production')).toBe(2);
			expect(getEnvironmentTypeRank('sandbox')).toBe(3);
		});

		it('labels leading license key families and leaves others empty', () => {
			expect(getLicenseKeyFamilyLabel('Cloud Native')).toBe(
				'Cloud Native'
			);
			expect(getLicenseKeyFamilyLabel('DXP')).toBe('Liferay DXP');
			expect(getLicenseKeyFamilyLabel('Portal')).toBe('Liferay Portal');
			expect(getLicenseKeyFamilyLabel('CMP')).toBe('');
		});
	});

	describe('product names', () => {
		it('names a DXP installation by its environment type', () => {
			expect(getDXPEnvironmentProductName('backup')).toBe('DXP Backup');
			expect(getDXPEnvironmentProductName('non-production')).toBe(
				'DXP Non-Production'
			);
			expect(getDXPEnvironmentProductName('production')).toBe(
				'DXP Production'
			);
			expect(getDXPEnvironmentProductName('uat')).toBe('Liferay DXP');
		});

		it('names a license key by its product before its family', () => {
			expect(getLicenseKeyProductName('DXP', 'DXP Non-Production')).toBe(
				'DXP Non-Production'
			);
			expect(getLicenseKeyProductName('DXP')).toBe('Liferay DXP');
			expect(getLicenseKeyProductName('CMP', 'CMP Production')).toBe(
				'CMP Production'
			);
			expect(getLicenseKeyProductName('CMP')).toBe('');
		});

		it('names a Cloud Native license key by its family', () => {
			expect(
				getLicenseKeyProductName('Cloud Native', 'DXP Development')
			).toBe('Cloud Native');
		});
	});

	describe('isLicensedForVersion', () => {
		const bundleProduct = {
			app: false,
			availableCount: 1,
			entitlementId: 1,
			externalReferenceCode: 'PRDCT-SEARCH',
			licensable: true,
			licenseKeyFamily: 'Search',
			licensedVersions: ['DXP 2026.Q1'],
			name: 'Search',
		};

		it('accepts only the licensed versions when the product lists any', () => {
			expect(isLicensedForVersion(bundleProduct, 'DXP 2026.Q1')).toBe(
				true
			);
			expect(isLicensedForVersion(bundleProduct, 'DXP 7.4')).toBe(false);
		});

		it('accepts every version when the product lists none', () => {
			expect(
				isLicensedForVersion(
					{...bundleProduct, licensedVersions: []},
					'DXP 7.4'
				)
			).toBe(true);
		});
	});

	describe('steps', () => {
		const route = {
			appLicense: false,
			cloudNative: false,
			complimentary: false,
			developer: false,
			free: false,
			unassigned: false,
		};

		it('goes from the subscription to the add ons of a project key', () => {
			expect(getStepAfterSubscription(route)).toBe('add-ons');
			expect(
				getStepAfterSubscription({...route, cloudNative: true})
			).toBe('activation-codes');
			expect(
				getStepAfterSubscription({...route, complimentary: true})
			).toBe('complimentary');
		});

		it('goes from the subscription straight to the environment of an app key', () => {
			expect(getStepAfterSubscription({...route, unassigned: true})).toBe(
				'environment'
			);
			expect(
				getStepBeforeEnvironment({
					appLicense: false,
					complimentary: false,
					free: false,
					unassigned: true,
				})
			).toBe('subscription');
		});

		it('goes from the subscription straight to the environment of an app license key', () => {
			expect(getStepAfterSubscription({...route, appLicense: true})).toBe(
				'environment'
			);
			expect(
				getStepBeforeEnvironment({
					appLicense: true,
					complimentary: false,
					free: false,
					unassigned: false,
				})
			).toBe('subscription');
		});

		it('goes from the subscription straight to the environment of a free key', () => {
			expect(getStepAfterSubscription({...route, free: true})).toBe(
				'environment'
			);
			expect(
				getStepBeforeEnvironment({
					appLicense: false,
					complimentary: false,
					free: true,
					unassigned: false,
				})
			).toBe('subscription');
		});

		it('goes back from the environment to the step before it', () => {
			expect(
				getStepBeforeEnvironment({
					appLicense: false,
					complimentary: false,
					free: false,
					unassigned: false,
				})
			).toBe('add-ons');
			expect(
				getStepBeforeEnvironment({
					appLicense: false,
					complimentary: true,
					free: false,
					unassigned: false,
				})
			).toBe('complimentary');
		});
	});

	describe('hasAvailableKeyType', () => {
		it('is true when a subscription has an available count above zero', () => {
			expect(
				hasAvailableKeyType({
					keyTypes: [toKeyType([0]), toKeyType([0, 2])],
				} as GenerateFormProduct)
			).toBe(true);
		});

		it('is false when every subscription is used up', () => {
			expect(
				hasAvailableKeyType({
					keyTypes: [toKeyType([0]), toKeyType([])],
				} as GenerateFormProduct)
			).toBe(false);
		});

		it('is true for an unlimited key type with every subscription used up', () => {
			expect(
				hasAvailableKeyType({
					keyTypes: [toKeyType([0]), toKeyType([0], true)],
				} as GenerateFormProduct)
			).toBe(true);
		});
	});

	describe('hasRemainingKeyType', () => {
		it('ignores an unlimited key type with every subscription used up', () => {
			expect(
				hasRemainingKeyType({
					keyTypes: [toKeyType([0]), toKeyType([0], true)],
				} as GenerateFormProduct)
			).toBe(false);
		});

		it('is true when a subscription has an available count above zero', () => {
			expect(
				hasRemainingKeyType({
					keyTypes: [toKeyType([0], true), toKeyType([2])],
				} as GenerateFormProduct)
			).toBe(true);
		});
	});

	describe('findMatchingVersion', () => {
		it('returns the matching version', () => {
			expect(findMatchingVersion('2025.q1', ['2024.q4', '2025.q1'])).toBe(
				'2025.q1'
			);
		});

		it('returns undefined for an empty or missing version', () => {
			expect(findMatchingVersion('', ['2025.q1'])).toBeUndefined();
			expect(findMatchingVersion('2026.q1', ['2025.q1'])).toBeUndefined();
		});
	});

	describe('key types', () => {
		it('classifies key types and products', () => {
			expect(
				isCloudNativeProduct(
					toProduct('marketplace-product-1', 'Cloud Native')
				)
			).toBe(true);
			expect(
				isCloudNativeProduct(toProduct('PRDCT-CLOUD-NATIVE', 'DXP'))
			).toBe(false);
			expect(isCloudNativeProduct(undefined)).toBe(false);
			expect(isComplimentaryKeyType('complimentary')).toBe(true);
			expect(isComplimentaryKeyType('production')).toBe(false);
			expect(isDeveloperKeyType('developer-cluster')).toBe(true);
			expect(isDeveloperKeyType('production')).toBe(false);
		});

		it('sends a self-hosted DXP production, non-production, or backup key of 2027 or later to an activation code', () => {
			const dxpProduct = toProduct('PRDCT-DXP', 'DXP');

			expect(isDXPActivationCodeKeyType('production', dxpProduct)).toBe(
				true
			);
			expect(
				isDXPActivationCodeKeyType('non-production', dxpProduct)
			).toBe(true);
			expect(isDXPActivationCodeKeyType('backup', dxpProduct)).toBe(true);
			expect(isDXPActivationCodeKeyType('developer', dxpProduct)).toBe(
				false
			);
			expect(
				isDXPActivationCodeKeyType(
					'production',
					toProduct('PRDCT-PORTAL', 'Portal')
				)
			).toBe(false);
			expect(isDXPActivationCodeKeyType('production', undefined)).toBe(
				false
			);
			expect(isDXPActivationCodeVersion('2027.Q1')).toBe(true);
			expect(isDXPActivationCodeVersion('2028.q3')).toBe(true);
			expect(isDXPActivationCodeVersion('2026.Q4')).toBe(false);
			expect(isDXPActivationCodeVersion('7.4')).toBe(false);
			expect(isDXPActivationCodeVersion('')).toBe(false);
		});

		it('ranks the DXP activation code types and places unknown types last', () => {
			expect(getDXPActivationCodeTypeRank('production')).toBe(0);
			expect(getDXPActivationCodeTypeRank('non-production')).toBe(1);
			expect(getDXPActivationCodeTypeRank('backup')).toBe(2);
			expect(getDXPActivationCodeTypeRank('uat')).toBe(3);
		});

		it('labels the generate button for renewing', () => {
			expect(getGenerateButtonLabel(true)).toBe('renew-key');
			expect(getGenerateButtonLabel(false)).toBe('generate-key');
		});
	});
});
