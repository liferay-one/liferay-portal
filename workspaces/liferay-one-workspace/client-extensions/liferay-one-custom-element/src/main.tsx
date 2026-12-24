/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {ClayIconSpriteContext} from '@clayui/icon';
import {ClayModalProvider} from '@clayui/modal';
import React, {Suspense} from 'react';
import {Root, createRoot} from 'react-dom/client';
import {SWRConfig} from 'swr';
import ErrorBoundary from '~/components/ErrorBoundary/ErrorBoundary';
import Loading from '~/components/Loading/Loading';
import OneContextProvider from '~/context/OneContextProvider';
import {PropertiesProvider} from '~/context/PropertiesContext';
import preloadAppData from '~/preloadAppData';
import fetcher from '~/services/fetcher/fetcher';
import persistSWRCache from '~/services/fetcher/persistSWRCache';
import {getIconSpriteMap} from '~/services/liferay/liferay';
import {baseAttributes, getAttributes} from '~/utils/attributeUtils';

type RouterComponent = React.ComponentType;

const WIDGET_ROUTES = [
	'account-invitation',
	'account-selector',
	'subscription-upgrade-banner',
];

const routers: Record<string, React.LazyExoticComponent<RouterComponent>> = {
	'account-invitation': React.lazy(() => import('~/pages/AccountInvitation')),
	'account-selector': React.lazy(
		() => import('~/pages/AccountSelector/AccountSelectorRouter')
	),
	'admin': React.lazy(() => import('~/pages/Admin/AdminRouter')),
	'become-a-publisher': React.lazy(
		() => import('~/pages/BecomeAPublisher/BecomeAPublisherRouter')
	),
	'business-events': React.lazy(
		() => import('~/pages/BusinessEvents/BusinessEventsRouter')
	),
	'license-agreement': React.lazy(() => import('~/pages/LicenseAgreement')),
	'my-account': React.lazy(() => import('~/pages/MyAccount/MyAccountRouter')),
	'next-steps': React.lazy(() => import('~/pages/NextSteps')),
	'oauth2-authorize': React.lazy(
		() => import('~/pages/OAuth2Authorize/OAuth2AuthorizeRouter')
	),
	'product-purchase': React.lazy(
		() => import('~/pages/ProductPurchase/ProductPurchaseRouter')
	),
	'publisher-dashboard': React.lazy(
		() => import('~/pages/PublisherDashboard/PublisherDashboardRouter')
	),
	'subscription-upgrade-banner': React.lazy(
		() =>
			import(
				'~/pages/SubscriptionUpgradeBanner/SubscriptionUpgradeBannerRouter'
			)
	),
	'ticket-attachments': React.lazy(
		() => import('~/pages/TicketAttachments/TicketAttachmentsRouter')
	),
	'ticket-wizard': React.lazy(
		() => import('~/pages/TicketWizard/TicketWizardRouter')
	),
};

persistSWRCache();

class WebComponent extends HTMLElement {
	private root: Root | undefined;

	static observedAttributes = [...baseAttributes];

	private renderApp() {
		const route = this.getAttribute('route') ?? '';

		const Router = routers[route];

		if (!Router || !this.root) {
			return;
		}

		const properties = getAttributes(this);

		this.root.render(
			<ErrorBoundary>
				<ClayIconSpriteContext.Provider value={getIconSpriteMap()}>
					<SWRConfig
						value={{
							fetcher,
							revalidateIfStale: true,
							revalidateOnFocus: false,
						}}
					>
						<PropertiesProvider value={properties}>
							<OneContextProvider properties={properties}>
								<ClayModalProvider>
									<Suspense
										fallback={
											WIDGET_ROUTES.includes(
												route
											) ? null : (
												<Loading.Page fill />
											)
										}
									>
										<Router />
									</Suspense>
								</ClayModalProvider>
							</OneContextProvider>
						</PropertiesProvider>
					</SWRConfig>
				</ClayIconSpriteContext.Provider>
			</ErrorBoundary>
		);
	}

	connectedCallback() {
		if (!this.root) {
			const route = this.getAttribute('route') ?? '';
			const Router = routers[route];

			if (!Router) {
				console.error(
					`[liferay-one-custom-element] Unknown or missing "route" attribute: "${route}". Expected one of: ${Object.keys(routers).join(', ')}`
				);

				return;
			}

			this.root = createRoot(this);

			preloadAppData(route);
		}

		this.renderApp();
	}

	attributeChangedCallback() {
		this.renderApp();
	}

	disconnectedCallback() {
		this.root?.unmount();
		this.root = undefined;
	}
}

const ELEMENT_ID = 'liferay-one-custom-element';

if (!customElements.get(ELEMENT_ID)) {
	customElements.define(ELEMENT_ID, WebComponent);
}
