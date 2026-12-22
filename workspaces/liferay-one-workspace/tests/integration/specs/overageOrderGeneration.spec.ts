/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {expect} from '@playwright/test';

import {apiTest as test} from '../fixtures/apiTest';
import {HeadlessPage} from '../helpers/APIHelpers';

const ACCOUNT_ERC = 'ACCNT-004';

const ORDERS_PATH = '/o/headless-commerce-admin-order/v1.0/orders';

const PRODUCT_ERC = 'salesforce-product-liferay-paas-experience';

const SKU_ERC = '01tVO00000QiCQ3YAN';

const USAGE_DEFINITION_ERC = 'experience-traffic-networking-monthly';

interface IOrder {
	externalReferenceCode: string;
	id: number;
	name: string;
	orderItems: {
		externalReferenceCode: string;
		quantity: number;
		skuExternalReferenceCode: string;
	}[];
}

interface IUsageReport {
	commerceOrderId: number;
	id: number;
}

test.describe('[REST-POST-ADMIN-USAGE-REPORTS-GENERATE-OVERAGE-ORDERS] overage order generation', () => {
	test('[REST-POST-ADMIN-USAGE-REPORTS-GENERATE-OVERAGE-ORDERS] generates the quarterly order of a project with an 18 character external reference code', async ({
		api,
	}) => {
		const projectERC = `ERCTS${Date.now()}`;

		expect(projectERC).toHaveLength(18);

		const orderableDate = new Date();

		orderableDate.setUTCDate(orderableDate.getUTCDate() - 4);

		const quarterStartMonth =
			Math.floor(orderableDate.getUTCMonth() / 3) * 3;

		const dateFrom = new Date(
			Date.UTC(orderableDate.getUTCFullYear(), quarterStartMonth - 1, 1)
		).toISOString();
		const dateTo = new Date(
			Date.UTC(orderableDate.getUTCFullYear(), quarterStartMonth, 1) - 1
		).toISOString();

		const quarter = Math.ceil(Number(dateFrom.slice(5, 7)) / 3);
		const year = dateFrom.slice(0, 4);

		const usageReportERC =
			`${projectERC}_${USAGE_DEFINITION_ERC}_${dateFrom.slice(0, 7)}`
				.replaceAll('-', '_')
				.toUpperCase();

		const {id: accountId} = await api.get<{id: number}>(
			`/o/headless-admin-user/v1.0/accounts/by-external-reference-code/${ACCOUNT_ERC}`
		);

		const project = await api.post<{id: number}>('/o/c/projects', {
			externalReferenceCode: projectERC,
			name: `Overage order generation ${projectERC}`,
			r_accountEntryToProject_accountEntryId: accountId,
		});

		let usageReportId: number | undefined;

		try {
			const createdUsageReport = await api.post<IUsageReport>(
				'/o/c/usagereports',
				{
					accountExternalReferenceCode: ACCOUNT_ERC,
					aggregateQuantity: 15,
					commerceOrderId: 0,
					dateFrom,
					dateTo,
					entitledQuantity: 10,
					externalReferenceCode: usageReportERC,
					overageAmount: 0,
					overageQuantity: 5,
					overageSkuQuantity: 5,
					productExternalReferenceCode: PRODUCT_ERC,
					productName: 'Liferay PaaS Experience',
					r_projectToUsageReport_c_projectId: project.id,
					r_usageDefinitionToUsageReport_c_usageDefinitionERC:
						USAGE_DEFINITION_ERC,
					reviewStatus: 'readyForReview',
					skuExternalReferenceCode: SKU_ERC,
				}
			);

			usageReportId = createdUsageReport.id;

			const response = await api.send(
				'post',
				api.springBoot('/admin/usage-reports/generate-overage-orders')
			);

			expect(response.status(), await response.text()).toBe(200);

			const {commerceOrderId} = await api.get<IUsageReport>(
				`/o/c/usagereports/${usageReportId}`
			);

			expect(
				commerceOrderId,
				`Usage report ${usageReportERC} has no overage order`
			).toBeGreaterThan(0);

			const order = await api.get<IOrder>(
				`${ORDERS_PATH}/${commerceOrderId}?nestedFields=orderItems`
			);

			expect(order.externalReferenceCode).toBe(
				`OVERAGE_${projectERC}_${year}_Q${quarter}`
			);

			const searchText = `Usage Overage ${year}-Q${quarter}`;

			expect(order.name).toBe(`${searchText} ${projectERC}`);

			expect(order.orderItems).toHaveLength(1);
			expect(order.orderItems[0]).toMatchObject({
				externalReferenceCode: usageReportERC,
				quantity: 5,
				skuExternalReferenceCode: SKU_ERC,
			});

			await expect
				.poll(async () => {
					const {items} = await api.get<HeadlessPage<IOrder>>(
						`${ORDERS_PATH}?pageSize=200&search=${encodeURIComponent(
							`"${searchText}"`
						)}&sort=createDate:desc`
					);

					return items.map(({id}) => id);
				})
				.toContain(commerceOrderId);
		}
		finally {
			if (usageReportId) {
				const {commerceOrderId} = await api.get<IUsageReport>(
					`/o/c/usagereports/${usageReportId}`
				);

				if (commerceOrderId) {
					await api.delete(`${ORDERS_PATH}/${commerceOrderId}`);
				}

				await api.delete(`/o/c/usagereports/${usageReportId}`);
			}

			await api.delete(`/o/c/projects/${project.id}`);
		}
	});
});
