/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {OneSpringBootOAuth2} from './OAuth2Client';

import type {
	UsageOverageOrderGeneration,
	UsageReportOverageRecalculation,
	UsageReportSettings,
} from '~/types/usageInspection';

class UsageReportsOAuth2 extends OneSpringBootOAuth2 {
	async generateOverageOrders(): Promise<UsageOverageOrderGeneration> {
		return this.post('/generate-overage-orders');
	}

	async getSettings(): Promise<UsageReportSettings> {
		return this.get('/settings');
	}

	async recalculateOverage(
		externalReferenceCode: string
	): Promise<UsageReportOverageRecalculation> {
		return this.post(
			`/${encodeURIComponent(externalReferenceCode)}/recalculate-overage`
		);
	}
}

const UsageReports = new UsageReportsOAuth2('/admin/usage-reports');

export default UsageReports;
