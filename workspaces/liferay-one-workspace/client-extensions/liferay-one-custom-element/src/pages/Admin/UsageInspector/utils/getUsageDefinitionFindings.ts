/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import getAllotmentFindings from './getAllotmentFindings';
import getEntitlementPricingFindings from './getEntitlementPricingFindings';
import getOveragePricingFindings from './getOveragePricingFindings';
import getOverageSKUFindings from './getOverageSKUFindings';
import getUsageSourceFindings from './getUsageSourceFindings';
import {generatesUsageReports} from './usageInspectorUtils';

import type {UsageFinding, UsageKind} from '~/types/usageInspection';

import type {UsageInspectionContext} from './usageInspectorUtils';

function getUsageDefinitionFindings(
	usageKind: UsageKind,
	context: UsageInspectionContext
): UsageFinding[] {
	if (!generatesUsageReports(usageKind.usageDefinition)) {
		return getUsageSourceFindings(usageKind, context);
	}

	return [
		...getUsageSourceFindings(usageKind, context),
		...getAllotmentFindings(usageKind, context),
		...getOveragePricingFindings(usageKind, context),
		...getEntitlementPricingFindings(usageKind, context),
		...getOverageSKUFindings(usageKind, context),
	];
}

export default getUsageDefinitionFindings;
