/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {expect} from '@playwright/test';
import {randomUUID} from 'crypto';

import {apiTest as test} from '../fixtures/apiTest';
import {APIHelpers, HeadlessPage} from '../helpers/APIHelpers';

const CHANNEL_ERC = 'LIFERAY_ONE_CHANNEL';

const LDP_SKU_ERC = 'KOR-17691682';

const ORDER_STATUS_CANCELLED = 8;

const ORDER_STATUS_COMPLETED = 0;

const ORDER_STATUS_PENDING = 1;

interface ICustomField {
	customValue: {data: unknown};
	name: string;
}

interface IOrder {
	customFields: Record<string, unknown>;
	id: number;
	orderItems: {
		customFields: ICustomField[];
		externalReferenceCode: string;
	}[];
	orderStatus: number;
	orderTypeExternalReferenceCode: string;
}

interface IUsageReport {
	reviewStatus: {key: string};
}

function getCustomFieldData(customFields: ICustomField[], name: string) {
	return customFields.find((customField) => customField.name === name)
		?.customValue.data;
}

function getSalesforceId(keyPrefix: string) {
	return keyPrefix + randomUUID().replace(/-/g, '').slice(0, 15);
}

async function addOverageOrder(
	api: APIHelpers,
	accountERC: string,
	opportunityId: string,
	orderItems: unknown[] = []
): Promise<IOrder> {
	const [account, channel] = await Promise.all([
		api.post<{id: number}>('/o/headless-admin-user/v1.0/accounts', {
			externalReferenceCode: accountERC,
			name: `Overage Order ${accountERC}`,
			type: 'business',
		}),
		api.get<{id: number}>(
			`/o/headless-commerce-admin-channel/v1.0/channels/by-externalReferenceCode/${CHANNEL_ERC}`
		),
	]);

	return api.post<IOrder>('/o/headless-commerce-admin-order/v1.0/orders', {
		accountId: account.id,
		channelId: channel.id,
		currencyCode: 'USD',
		customFields: {marketplaceOrderType: 'overage'},
		externalReferenceCode: opportunityId,
		orderItems,
		orderStatus: ORDER_STATUS_PENDING,
		orderTypeExternalReferenceCode: 'SALESFORCE',
	});
}

function getOrder(api: APIHelpers, orderId: number): Promise<IOrder> {
	return api.get<IOrder>(
		`/o/headless-commerce-admin-order/v1.0/orders/${orderId}?nestedFields=customFields,orderItems,orderItems.customFields`
	);
}

async function getOpportunityTopic(api: APIHelpers): Promise<string> {
	const subscribers = await api.get<{name: string; topic: string}[]>(
		api.springBoot('/admin/pubsub/subscribers')
	);

	return subscribers.find(
		({name}) => name === 'SalesforceOpportunityPubsubSubscriber'
	)!.topic;
}

test.describe('[REST-POST-OBJECT-ACTION-COMMERCE-ORDER-UPDATE] overage order', () => {
	test('[REST-POST-OBJECT-ACTION-COMMERCE-ORDER-UPDATE] completes the usage reports of a cancelled overage order', async ({
		api,
	}) => {
		const order = await addOverageOrder(
			api,
			getSalesforceId('001'),
			getSalesforceId('006')
		);

		await Promise.all(
			[1, 2].map(() =>
				api.post('/o/c/usagereports', {
					commerceOrderId: order.id,
					externalReferenceCode: `C_USAGE_REPORT_${randomUUID()}`,
					reviewStatus: 'readyForReview',
				})
			)
		);

		await api.send(
			'patch',
			`/o/headless-commerce-admin-order/v1.0/orders/${order.id}`,
			{orderStatus: ORDER_STATUS_CANCELLED}
		);

		const response = await api.send(
			'post',
			api.springBoot('/object/action/commerce/order/update'),
			{classPK: order.id}
		);

		expect(response.status(), await response.text()).toBe(200);

		const {items} = await api.get<HeadlessPage<IUsageReport>>(
			`/o/c/usagereports?filter=${encodeURIComponent(
				`commerceOrderId eq ${order.id}`
			)}`
		);

		expect(items.map(({reviewStatus}) => reviewStatus.key)).toEqual([
			'completed',
			'completed',
		]);
	});

	test('[REST-POST-ADMIN-PUBSUB-DISPATCH] keeps an overage order when Salesforce returns its opportunity', async ({
		api,
	}) => {
		const accountERC = getSalesforceId('001');
		const opportunityId = getSalesforceId('006');
		const opportunityLineItemId = getSalesforceId('00k');
		const projectId = getSalesforceId('a0X');

		const {id: orderId} = await addOverageOrder(
			api,
			accountERC,
			opportunityId,
			[
				{
					customFields: [
						{customValue: {data: 7}, name: 'overageQuantity'},
					],
					externalReferenceCode: opportunityLineItemId,
					quantity: 1,
					skuExternalReferenceCode: LDP_SKU_ERC,
					unitPrice: 0,
				},
			]
		);

		const response = await api.send(
			'post',
			api.springBoot('/admin/pubsub/dispatch'),
			{
				payload: JSON.stringify({
					records: [
						{
							account: {
								BillingCountry: 'United States',
								CurrencyIsoCode: 'USD',
								Id: accountERC,
								Name: `Overage Order ${accountERC}`,
							},
							contracts: [],
							opportunity: {
								AccountId: accountERC,
								Id: opportunityId,
								Name: `Overage Order ${opportunityId}`,
								Product_Family__c: 'E',
								Project__c: projectId,
								StageName: 'Closed Won',
								Type: 'New Business',
							},
							opportunityLineItems: [
								{
									'CurrencyIsoCode': 'USD',
									'End_Date__c': '2026-09-30',
									'Id': opportunityLineItemId,
									'Product2.Name': 'Liferay Data Platform',
									'Product2Id': LDP_SKU_ERC,
									'Quantity': 1,
									'ServiceDate': '2026-09-01',
									'TotalPrice': 0,
									'UnitPrice': 0,
								},
							],
							project: {
								Account__c: accountERC,
								Id: projectId,
								Name: `Overage Order ${projectId}`,
							},
						},
					],
				}),
				topic: await getOpportunityTopic(api),
			}
		);

		expect(response.status(), await response.text()).toBe(200);

		const order = await getOrder(api, orderId);

		expect(order.orderStatus).toBe(ORDER_STATUS_COMPLETED);
		expect(order.orderTypeExternalReferenceCode).toBe('SALESFORCE');
		expect(order.customFields.marketplaceOrderType).toBe('overage');
		expect(order.orderItems).toHaveLength(1);
		expect(order.orderItems[0].externalReferenceCode).toBe(
			opportunityLineItemId
		);
		expect(
			getCustomFieldData(
				order.orderItems[0].customFields,
				'overageQuantity'
			)
		).toBe(7);
	});
});
