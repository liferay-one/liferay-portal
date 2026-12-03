/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.SkuOption;
import com.liferay.headless.commerce.admin.channel.client.dto.v1_0.Channel;
import com.liferay.one.constants.SkuOptionConstants;

import java.math.BigDecimal;

import java.net.URI;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * @author Drew Brokke
 */
@DisplayName("[SVC-COMMERCESKUSERVICE] CommerceSkuService")
public class CommerceSkuServiceTest {

	@BeforeEach
	public void setUp() {
		_commerceSkuService = Mockito.spy(new CommerceSkuService());

		ReflectionTestUtils.setField(
			_commerceSkuService, "_commerceSkuService", _commerceSkuService);
	}

	@Test
	public void testFetchAIHubTierIsNullForTokenBlock() throws Exception {
		_setUpSku(
			_createSku(
				_createSkuOption("dxp-license-usage-type", "5000-lr-tokens")));

		Assertions.assertNull(
			_commerceSkuService.fetchAIHubTier(_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchAIHubTierIsNullForTrial() throws Exception {
		_setUpSku(
			_createSku(
				_createSkuOption("dxp-license-usage-type", "plan-trial")));

		Assertions.assertNull(
			_commerceSkuService.fetchAIHubTier(_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchAIHubTierIsNullWithoutOptions() throws Exception {
		_setUpSku(_createSku((SkuOption[])null));

		Assertions.assertNull(
			_commerceSkuService.fetchAIHubTier(_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchAIHubTierIsNullWithoutSku() throws Exception {
		_setUpSku(null);

		Assertions.assertNull(
			_commerceSkuService.fetchAIHubTier(_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchAIHubTierReadsActivate() throws Exception {
		_setUpSku(
			_createSku(
				_createSkuOption("dxp-license-usage-type", "plan-activate")));

		Assertions.assertEquals(
			"activate",
			_commerceSkuService.fetchAIHubTier(_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchAIHubTierReadsStudio() throws Exception {
		_setUpSku(
			_createSku(
				_createSkuOption("dxp-license-usage-type", "plan-studio")));

		Assertions.assertEquals(
			"studio",
			_commerceSkuService.fetchAIHubTier(_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchConsumptionRoleIsNullWithoutOption() throws Exception {
		_setUpSku(_createSku(_createSkuOption("machineType", "standard")));

		Assertions.assertNull(
			_commerceSkuService.fetchConsumptionRole(
				_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchConsumptionRoleIsNullWithoutOptions()
		throws Exception {

		_setUpSku(_createSku((SkuOption[])null));

		Assertions.assertNull(
			_commerceSkuService.fetchConsumptionRole(
				_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchConsumptionRoleIsNullWithoutSku() throws Exception {
		_setUpSku(null);

		Assertions.assertNull(
			_commerceSkuService.fetchConsumptionRole(
				_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchConsumptionRoleReadsOption() throws Exception {
		_setUpSku(
			_createSku(
				_createSkuOption("machineType", "standard"),
				_createSkuOption(
					SkuOptionConstants.KEY_CONSUMPTION_ROLE,
					SkuOptionConstants.VALUE_CONSUMPTION_ROLE_ADD_ON)));

		Assertions.assertEquals(
			SkuOptionConstants.VALUE_CONSUMPTION_ROLE_ADD_ON,
			_commerceSkuService.fetchConsumptionRole(
				_SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchPrice() throws Exception {
		_setUpChannel(_createChannel());

		Mockito.doReturn(
			new JSONObject(
			).put(
				"items",
				new JSONArray(
				).put(
					_createSkuJSONObject("OTHER_SKU", 500)
				).put(
					_createSkuJSONObject(_SKU_EXTERNAL_REFERENCE_CODE, 1336.35)
				)
			).toString()
		).when(
			_commerceSkuService
		).fetch(
			ArgumentMatchers.anyString(), ArgumentMatchers.any(URI.class)
		);

		Assertions.assertEquals(
			new BigDecimal("1336.35"),
			_commerceSkuService.fetchPrice(
				200, "EUR", 300, _SKU_EXTERNAL_REFERENCE_CODE));

		ArgumentCaptor<URI> uriArgumentCaptor = ArgumentCaptor.forClass(
			URI.class);

		Mockito.verify(
			_commerceSkuService
		).fetch(
			ArgumentMatchers.anyString(), uriArgumentCaptor.capture()
		);

		URI uri = uriArgumentCaptor.getValue();

		Assertions.assertEquals(
			"/o/headless-commerce-delivery-catalog/v1.0/channels/100/products" +
				"/300/skus",
			uri.getPath());
		Assertions.assertEquals(
			"accountId=200&currencyCode=EUR&pageSize=500", uri.getQuery());
	}

	@Test
	public void testFetchPriceWithClientError() throws Exception {
		_setUpChannel(_createChannel());

		Mockito.doThrow(
			WebClientResponseException.create(
				404, "Not Found", null, null, null)
		).when(
			_commerceSkuService
		).fetch(
			ArgumentMatchers.anyString(), ArgumentMatchers.any(URI.class)
		);

		Assertions.assertNull(
			_commerceSkuService.fetchPrice(
				200, "EUR", 300, _SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchPriceWithForbiddenError() throws Exception {
		_setUpChannel(_createChannel());

		Mockito.doThrow(
			WebClientResponseException.create(
				403, "Forbidden", null, null, null)
		).when(
			_commerceSkuService
		).fetch(
			ArgumentMatchers.anyString(), ArgumentMatchers.any(URI.class)
		);

		Assertions.assertThrows(
			WebClientResponseException.class,
			() -> _commerceSkuService.fetchPrice(
				200, "EUR", 300, _SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchPriceWithServerError() throws Exception {
		_setUpChannel(_createChannel());

		Mockito.doThrow(
			WebClientResponseException.create(
				500, "Internal Server Error", null, null, null)
		).when(
			_commerceSkuService
		).fetch(
			ArgumentMatchers.anyString(), ArgumentMatchers.any(URI.class)
		);

		Assertions.assertThrows(
			WebClientResponseException.class,
			() -> _commerceSkuService.fetchPrice(
				200, "EUR", 300, _SKU_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testFetchPriceWithoutChannel() throws Exception {
		_setUpChannel(null);

		Assertions.assertNull(
			_commerceSkuService.fetchPrice(
				200, "EUR", 300, _SKU_EXTERNAL_REFERENCE_CODE));

		Mockito.verify(
			_commerceSkuService, Mockito.never()
		).fetch(
			ArgumentMatchers.anyString(), ArgumentMatchers.any(URI.class)
		);
	}

	@Test
	public void testFetchPriceWithoutSku() throws Exception {
		_setUpChannel(_createChannel());

		Mockito.doReturn(
			new JSONObject(
			).put(
				"items",
				new JSONArray(
				).put(
					_createSkuJSONObject("OTHER_SKU", 500)
				)
			).toString()
		).when(
			_commerceSkuService
		).fetch(
			ArgumentMatchers.anyString(), ArgumentMatchers.any(URI.class)
		);

		Assertions.assertNull(
			_commerceSkuService.fetchPrice(
				200, "EUR", 300, _SKU_EXTERNAL_REFERENCE_CODE));
	}

	private Channel _createChannel() {
		Channel channel = new Channel();

		channel.setId(100L);

		return channel;
	}

	private Sku _createSku(SkuOption... skuOptions) {
		Sku sku = new Sku();

		sku.setExternalReferenceCode(_SKU_EXTERNAL_REFERENCE_CODE);
		sku.setSkuOptions(skuOptions);

		return sku;
	}

	private JSONObject _createSkuJSONObject(
		String externalReferenceCode, double price) {

		return new JSONObject(
		).put(
			"externalReferenceCode", externalReferenceCode
		).put(
			"price",
			new JSONObject(
			).put(
				"price", price
			)
		);
	}

	private SkuOption _createSkuOption(String key, String value) {
		SkuOption skuOption = new SkuOption();

		skuOption.setKey(key);
		skuOption.setValue(value);

		return skuOption;
	}

	private void _setUpChannel(Channel channel) throws Exception {
		Mockito.doReturn(
			"Bearer test"
		).when(
			_commerceSkuService
		).getAuthorization();

		Mockito.when(
			_commerceChannelService.fetchChannel("LIFERAY_ONE_CHANNEL")
		).thenReturn(
			channel
		);

		ReflectionTestUtils.setField(
			_commerceSkuService, "_commerceChannelExternalReferenceCode",
			"LIFERAY_ONE_CHANNEL");
		ReflectionTestUtils.setField(
			_commerceSkuService, "_commerceChannelService",
			_commerceChannelService);
	}

	private void _setUpSku(Sku sku) throws Exception {
		Mockito.doReturn(
			sku
		).when(
			_commerceSkuService
		).fetchSku(
			_SKU_EXTERNAL_REFERENCE_CODE
		);
	}

	private static final String _SKU_EXTERNAL_REFERENCE_CODE =
		"PRDCT-DATA-PLATFORM-EVENTS-ADD-ON-BUCKET";

	private final CommerceChannelService _commerceChannelService = Mockito.mock(
		CommerceChannelService.class);
	private CommerceSkuService _commerceSkuService;

}