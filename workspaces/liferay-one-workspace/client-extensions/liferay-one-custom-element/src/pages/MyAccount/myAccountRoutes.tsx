/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {lazy} from 'react';
import {Navigate} from 'react-router';
import i18n from '~/i18n';
import {AppRoute} from '~/utils/routeUtils';

import Applications from './Projects/Applications/Applications';
import Products from './Projects/Products/Products';
import ContractRedirect from './Projects/components/ContractRedirect/ContractRedirect';
import ProjectSectionRedirect from './Projects/components/ProjectSectionRedirect/ProjectSectionRedirect';
import AccountTabsLayout from './components/AccountTabsLayout/AccountTabsLayout';
import OrdersGuard from './components/OrdersGuard/OrdersGuard';

const AccountAdmin = lazy(() => import('./AccountAdmin/AccountAdmin'));
const AccountDetails = lazy(() => import('./AccountDetails/AccountDetails'));
const AccountMembers = lazy(() => import('./AccountMembers/AccountMembers'));
const OrderDetails = lazy(() => import('./Orders/OrderDetails/OrderDetails'));
const OrderHistory = lazy(() => import('./Orders/OrderHistory/OrderHistory'));
const Orders = lazy(() => import('./Orders/Orders'));
const CloudAppInstall = lazy(
	() => import('./Projects/CloudAppInstall/CloudAppInstall')
);
const GenerateActivationKey = lazy(
	() =>
		import(
			'./Projects/LicenseKeys/GenerateActivationKey/GenerateActivationKey'
		)
);
const LicenseKeys = lazy(() => import('./Projects/LicenseKeys/LicenseKeys'));
const LicenseKeyDetails = lazy(
	() => import('./Projects/LicenseKeys/LicenseKeyDetails/LicenseKeyDetails')
);
const ProjectItemDetails = lazy(
	() => import('./Projects/ProjectItemDetails/ProjectItemDetails')
);
const ProjectMembers = lazy(() => import('./ProjectMembers/ProjectMembers'));

const productRoutes: AppRoute[] = [
	{element: <Products />, index: true},
	{
		element: <ProjectItemDetails itemType="product" />,
		path: ':productERC',
	},
	{element: <Navigate replace to=".." />, path: '*'},
];

export const projectDetailRoutes: AppRoute[] = [
	{element: <ProjectSectionRedirect />, index: true},
	{
		children: productRoutes,
		element: <ContractRedirect />,
		nav: {icon: 'products', label: i18n.translate('products')},
		path: 'products',
	},
	{
		children: [
			{element: <Navigate replace to="products" />, index: true},
			{children: productRoutes, path: 'products'},
			{element: <Navigate replace to="../products" />, path: '*'},
		],
		element: <ContractRedirect />,
		path: 'contract/:contractERC',
	},
	{
		children: [
			{element: <Applications />, index: true},
			{
				element: <ProjectItemDetails itemType="application" />,
				path: ':applicationERC',
			},
			{
				element: <CloudAppInstall />,
				path: ':applicationERC/install/:orderId',
			},
			{element: <Navigate replace to=".." />, path: '*'},
		],
		nav: {icon: 'applications', label: i18n.translate('applications')},
		path: 'applications',
	},
	{
		children: [
			{element: <LicenseKeys />, index: true},
			{element: <GenerateActivationKey />, path: 'generate'},
			{element: <LicenseKeyDetails />, path: ':licenseKeyERC'},
			{element: <Navigate replace to=".." />, path: '*'},
		],
		nav: {icon: 'key-horizontal', label: i18n.translate('activation')},
		path: 'activation',
	},
	{element: <Navigate replace to="../products" />, path: '*'},
];

const orderRoutes: AppRoute[] = [
	{element: <Orders />, index: true},
	{element: <OrderHistory />, path: 'history'},
	{element: <OrderDetails />, path: ':orderId'},
	{element: <Navigate replace to=".." />, path: '*'},
];

export const accountRoutes: AppRoute[] = [
	{children: orderRoutes, element: <OrdersGuard />, path: 'orders'},
	{
		children: [
			{
				children: [{element: <AccountDetails />, index: true}],
				path: 'account-details',
			},
			{element: <AccountMembers />, path: 'account-members'},
			{element: <ProjectMembers />, path: 'project-members'},
			{element: <AccountAdmin />, path: 'account-admin'},
		],
		element: <AccountTabsLayout />,
	},
];
