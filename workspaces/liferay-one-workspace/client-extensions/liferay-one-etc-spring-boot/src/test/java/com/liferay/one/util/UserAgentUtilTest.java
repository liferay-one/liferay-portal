/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.headless.admin.address.client.resource.v1_0.CountryResource;
import com.liferay.headless.admin.user.client.resource.v1_0.UserAccountResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductResource;
import com.liferay.headless.commerce.admin.channel.client.resource.v1_0.ChannelResource;
import com.liferay.headless.commerce.admin.order.client.resource.v1_0.OrderResource;
import com.liferay.headless.commerce.admin.pricing.client.resource.v2_0.PriceListResource;
import com.liferay.headless.portal.instances.client.resource.v1_0.PortalInstanceResource;
import com.liferay.notification.rest.client.resource.v1_0.NotificationTemplateResource;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Allen Ziegenfus
 */
@DisplayName("[CLS-USERAGENTUTIL] UserAgentUtil")
public class UserAgentUtilTest {

	@Test
	public void testGetUserAgent() {
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot (headless-admin-address-client)",
			UserAgentUtil.getUserAgent(CountryResource.class));
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot (headless-admin-user-client)",
			UserAgentUtil.getUserAgent(UserAccountResource.class));
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot " +
				"(headless-commerce-admin-catalog-client)",
			UserAgentUtil.getUserAgent(ProductResource.class));
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot " +
				"(headless-commerce-admin-channel-client)",
			UserAgentUtil.getUserAgent(ChannelResource.class));
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot " +
				"(headless-commerce-admin-order-client)",
			UserAgentUtil.getUserAgent(OrderResource.class));
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot " +
				"(headless-commerce-admin-pricing-client)",
			UserAgentUtil.getUserAgent(PriceListResource.class));
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot (headless-portal-instances-client)",
			UserAgentUtil.getUserAgent(PortalInstanceResource.class));
		Assertions.assertEquals(
			"liferay-one-etc-spring-boot (notification-rest-client)",
			UserAgentUtil.getUserAgent(NotificationTemplateResource.class));
	}

}