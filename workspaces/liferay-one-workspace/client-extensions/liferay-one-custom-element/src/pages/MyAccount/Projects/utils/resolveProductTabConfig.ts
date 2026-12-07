/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {getProductSpecificationValue} from '~/utils/productUtils';

import {PROJECT_TAB_ORDER, SUPPORT_SPECIFICATION_KEYS} from './constants';
import {resolveActivationProfile} from './resolveActivationProfile';
import {resolveDetailsProfile} from './resolveDetailsProfile';
import {resolveDownloadProfile} from './resolveDownloadProfile';
import {resolveEnvironmentProfile} from './resolveEnvironmentProfile';
import {resolveUtilizationProfile} from './resolveUtilizationProfile';

import type {DeliveryProduct} from '~/types/product';

import type {ProjectItemType, ProjectTabKey} from '../types';
import type {ActivationProfile} from './resolveActivationProfile';
import type {DetailsProfile} from './resolveDetailsProfile';
import type {DownloadProfile} from './resolveDownloadProfile';
import type {EnvironmentProfile} from './resolveEnvironmentProfile';
import type {UtilizationProfile} from './resolveUtilizationProfile';

const LICENSE_KEY_ACTIVATION_PROFILES: ActivationProfile[] = [
	'app-licenses',
	'dxp-portal',
	'keys-list',
	'licenses',
];

export type ProductTabConfig = {
	activationProfile?: ActivationProfile;
	detailsProfile: DetailsProfile;
	downloadProfile?: DownloadProfile;
	environmentProfile?: EnvironmentProfile;
	learnUrl?: string;
	tabKeys: ProjectTabKey[];
	utilizationProfile?: UtilizationProfile;
};

export function resolveProductTabConfig({
	activeSkuExternalReferenceCodes,
	hasActiveExperienceOffering,
	itemType,
	ordersEnabled,
	product,
}: {
	activeSkuExternalReferenceCodes: string[];
	hasActiveExperienceOffering: boolean;
	itemType: ProjectItemType;
	ordersEnabled: boolean;
	product: DeliveryProduct;
}): ProductTabConfig {
	const activationProfile = resolveActivationProfile({itemType, product});
	const detailsProfile = resolveDetailsProfile({itemType, product});
	const downloadProfile = resolveDownloadProfile({itemType, product});
	const environmentProfile = resolveEnvironmentProfile(product);
	const utilizationProfile = resolveUtilizationProfile(
		product,
		activeSkuExternalReferenceCodes
	);
	const learnUrl = getProductSpecificationValue('project-learn-url', product);

	const hasSupportInfo =
		Boolean(learnUrl) ||
		(itemType === 'application' &&
			SUPPORT_SPECIFICATION_KEYS.some((specificationKey) =>
				getProductSpecificationValue(specificationKey, product)
			));

	const tabPresent: Record<ProjectTabKey, boolean> = {
		'activation':
			activationProfile !== 'none' &&
			!LICENSE_KEY_ACTIVATION_PROFILES.includes(activationProfile) &&
			!(
				activationProfile === 'cloud-native' &&
				hasActiveExperienceOffering
			),
		'details': true,
		'download': downloadProfile !== 'none',
		'environment': environmentProfile !== 'none',
		'help-and-support': hasSupportInfo,
		'orders': ordersEnabled,
		'utilization': utilizationProfile !== 'none',
	};

	return {
		...(tabPresent.activation && {activationProfile}),
		detailsProfile,
		...(downloadProfile !== 'none' && {downloadProfile}),
		...(environmentProfile !== 'none' && {environmentProfile}),
		...(learnUrl && {learnUrl}),
		tabKeys: PROJECT_TAB_ORDER.filter((tabKey) => tabPresent[tabKey]),
		...(utilizationProfile !== 'none' && {utilizationProfile}),
	};
}

export default resolveProductTabConfig;
