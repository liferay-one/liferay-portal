/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.model.Property;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.Validator;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Kyle Bischof
 */
@Component
public class ProvisioningSubdomainService {

	public boolean hasPaasExperience(
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems)
		throws Exception {

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			if (_isPaasExperience(salesforceOpportunityLineItem)) {
				return true;
			}
		}

		return false;
	}

	public void provisionSubdomain(
			Account account,
			List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems)
		throws Exception {

		if (!hasPaasExperience(salesforceOpportunityLineItems)) {
			return;
		}

		String subdomain = _propertyService.getPropertyValue(
			account.getId(), PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN);

		if (Validator.isNotNull(subdomain)) {
			String oktaApplicationId = _propertyService.getPropertyValue(
				account.getId(), PropertyConstants.NAME_OKTA_APPLICATION);

			if (Validator.isNotNull(oktaApplicationId)) {
				return;
			}
		}
		else {
			subdomain = _generateUniqueSubdomain();

			if (subdomain == null) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to generate a unique cloud native ",
							"subdomain after ", _SUBDOMAIN_MAX_ATTEMPTS,
							" attempts"));
				}

				return;
			}

			_propertyService.addProperty(
				account.getId(), PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN,
				subdomain);
		}

		try {
			_cloudNativeOktaService.createApplication(account, subdomain);
		}
		catch (Exception exception) {
			_log.error(
				"Unable to publish the Okta application creation message for " +
					"account " + account.getExternalReferenceCode(),
				exception);
		}
	}

	private String _generateSubdomain() {
		char[] characters = new char[_SUBDOMAIN_LENGTH];

		for (int i = 0; i < _SUBDOMAIN_LENGTH; i++) {
			characters[i] = _SUBDOMAIN_CHARACTERS.charAt(
				ThreadLocalRandom.current(
				).nextInt(
					_SUBDOMAIN_CHARACTERS.length()
				));
		}

		return new String(characters);
	}

	private String _generateUniqueSubdomain() throws Exception {
		for (int i = 0; i < _SUBDOMAIN_MAX_ATTEMPTS; i++) {
			String subdomain = _generateSubdomain();

			List<Property> properties = _propertyService.getProperties(
				StringBundler.concat(
					"(name eq '", PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN,
					"') and (value eq '", subdomain, "')"));

			if (properties.isEmpty()) {
				return subdomain;
			}
		}

		return null;
	}

	private boolean _isPaasExperience(
			SalesforceOpportunityLineItem salesforceOpportunityLineItem)
		throws Exception {

		String product2Id = salesforceOpportunityLineItem.getProduct2Id();

		if (Validator.isNull(product2Id)) {
			return false;
		}

		Long productId = _commerceSkuService.fetchProductId(product2Id);

		if (productId == null) {
			return false;
		}

		Product product = _commerceProductService.fetchProduct(productId);

		if ((product != null) &&
			Objects.equals(
				product.getExternalReferenceCode(),
				CommerceProductConstants.
					EXTERNAL_REFERENCE_CODE_PAAS_EXPERIENCE)) {

			return true;
		}

		return false;
	}

	private static final String _SUBDOMAIN_CHARACTERS =
		"abcdefghijklmnopqrstuvwxyz";

	private static final int _SUBDOMAIN_LENGTH = 8;

	private static final int _SUBDOMAIN_MAX_ATTEMPTS = 20;

	private static final Log _log = LogFactory.getLog(
		ProvisioningSubdomainService.class);

	@Autowired
	private CloudNativeOktaService _cloudNativeOktaService;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private PropertyService _propertyService;

}