/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.SkuOption;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Page;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.catalog.client.problem.Problem;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.SkuResource;
import com.liferay.headless.commerce.admin.channel.client.dto.v1_0.Channel;
import com.liferay.one.constants.SkuOptionConstants;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.one.util.UserAgentUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.Validator;

import java.math.BigDecimal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Kyle Bischof
 */
@Component
public class CommerceSkuService extends OneBaseService {

	public Sku addSku(String productExternalReferenceCode, Sku sku)
		throws Exception {

		SkuResource skuResource = _buildSkuResource();

		return skuResource.postProductByExternalReferenceCodeSku(
			productExternalReferenceCode, sku);
	}

	/**
	 * Returns the AI Hub tier that the SKU sells, which is its license usage
	 * type option value without the <code>plan-</code> prefix. Returns
	 * <code>null</code> when the SKU does not exist or does not sell a tier
	 * that AI Hub provisions, such as a token block or a trial.
	 */
	@Cacheable(unless = "#result == null", value = "skuAIHubTier")
	public String fetchAIHubTier(String skuExternalReferenceCode)
		throws Exception {

		Sku sku = _commerceSkuService.fetchSku(skuExternalReferenceCode);

		if ((sku == null) || (sku.getSkuOptions() == null)) {
			return null;
		}

		String skuOptionValue = CommerceOrderUtil.getSkuOptionValue(
			SkuOptionConstants.KEY_SUFFIX_LICENSE_USAGE_TYPE,
			sku.getSkuOptions());

		if ((skuOptionValue == null) ||
			!skuOptionValue.startsWith(
				SkuOptionConstants.VALUE_PREFIX_LICENSE_USAGE_TYPE_PLAN)) {

			return null;
		}

		String tier = skuOptionValue.substring(
			SkuOptionConstants.VALUE_PREFIX_LICENSE_USAGE_TYPE_PLAN.length());

		if (!_aiHubTiers.contains(tier)) {
			return null;
		}

		return tier;
	}

	/**
	 * Returns the <code>consumption-role</code> option value of the SKU, which
	 * tells a consumable product's SKUs apart. Returns <code>null</code> when
	 * the SKU does not exist or carries no such option, which callers read as
	 * the base allotment.
	 */
	@Cacheable("skuConsumptionRole")
	public String fetchConsumptionRole(String skuExternalReferenceCode)
		throws Exception {

		Sku sku = fetchSku(skuExternalReferenceCode);

		if (sku == null) {
			return null;
		}

		SkuOption[] skuOptions = sku.getSkuOptions();

		if (skuOptions == null) {
			return null;
		}

		return CommerceOrderUtil.getSkuOptionValue(
			SkuOptionConstants.KEY_CONSUMPTION_ROLE, skuOptions);
	}

	public Long fetchProductId(String skuExternalReferenceCode)
		throws Exception {

		Sku sku = _commerceSkuService.fetchSku(skuExternalReferenceCode);

		if (sku == null) {
			return null;
		}

		return sku.getProductId();
	}

	@Cacheable(unless = "#result == null", value = "sku")
	public Sku fetchSku(String externalReferenceCode) throws Exception {
		SkuResource skuResource = _buildSkuResource();

		try {
			return skuResource.getSkuByExternalReferenceCode(
				externalReferenceCode);
		}
		catch (Problem.ProblemException problemException) {
			Problem problem = problemException.getProblem();

			if ((problem != null) && isNotFound(problem.getStatus())) {
				return null;
			}

			throw problemException;
		}
	}

	public Map<String, BigDecimal> getPrices(
			long accountId, String currencyCode, long productId)
		throws Exception {

		Channel channel = _commerceChannelService.fetchChannel(
			_commerceChannelExternalReferenceCode);

		if (channel == null) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to get the commerce channel " +
						_commerceChannelExternalReferenceCode);
			}

			return Collections.emptyMap();
		}

		String response = null;

		try {
			response = fetch(
				getAuthorization(),
				UriComponentsBuilder.fromPath(
					"/o/headless-commerce-delivery-catalog/v1.0/channels" +
						"/{channelId}/products/{productId}/skus"
				).queryParam(
					"accountId", accountId
				).queryParam(
					"currencyCode", currencyCode
				).queryParam(
					"pageSize", _PAGE_SIZE
				).buildAndExpand(
					channel.getId(), productId
				).toUri());
		}
		catch (WebClientResponseException webClientResponseException) {
			HttpStatusCode httpStatusCode =
				webClientResponseException.getStatusCode();

			if (!httpStatusCode.is4xxClientError() ||
				(httpStatusCode.value() == HttpStatus.FORBIDDEN.value()) ||
				(httpStatusCode.value() == HttpStatus.UNAUTHORIZED.value())) {

				throw webClientResponseException;
			}

			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to get the SKUs of product ", productId,
						" for account ", accountId),
					webClientResponseException);
			}

			return Collections.emptyMap();
		}

		if (Validator.isNull(response)) {
			return Collections.emptyMap();
		}

		JSONObject responseJSONObject = new JSONObject(response);

		JSONArray itemsJSONArray = responseJSONObject.optJSONArray("items");

		if (itemsJSONArray == null) {
			return Collections.emptyMap();
		}

		Map<String, BigDecimal> prices = new HashMap<>();

		for (int i = 0; i < itemsJSONArray.length(); i++) {
			JSONObject itemJSONObject = itemsJSONArray.getJSONObject(i);

			JSONObject priceJSONObject = itemJSONObject.optJSONObject("price");

			if ((priceJSONObject == null) || !priceJSONObject.has("price")) {
				continue;
			}

			prices.put(
				itemJSONObject.optString("externalReferenceCode"),
				priceJSONObject.getBigDecimal("price"));
		}

		return prices;
	}

	public List<Sku> getSkus(long productId) throws Exception {
		SkuResource skuResource = _buildSkuResource();

		Page<Sku> skusPage = skuResource.getProductIdSkusPage(
			productId, Pagination.of(1, _PAGE_SIZE));

		return new ArrayList<>(skusPage.getItems());
	}

	@CacheEvict(allEntries = true, cacheNames = {"sku", "skuAIHubTier"})
	public Sku patchSku(String externalReferenceCode, Sku sku)
		throws Exception {

		SkuResource skuResource = _buildSkuResource();

		try {
			return skuResource.patchSkuByExternalReferenceCode(
				externalReferenceCode, sku);
		}
		catch (Problem.ProblemException problemException) {
			Problem problem = problemException.getProblem();

			if ((problem != null) && isNotFound(problem.getStatus())) {
				return null;
			}

			throw problemException;
		}
	}

	private SkuResource _buildSkuResource() {
		return SkuResource.builder(
		).endpoint(
			getDXPEndpointAddress(), lxcDXPServerProtocol
		).header(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).header(
			HttpHeaders.USER_AGENT,
			UserAgentUtil.getUserAgent(SkuResource.class)
		).build();
	}

	private static final int _PAGE_SIZE = 500;

	private static final Log _log = LogFactory.getLog(CommerceSkuService.class);

	private static final Set<String> _aiHubTiers = Set.of(
		SkuOptionConstants.AI_HUB_TIER_ACTIVATE,
		SkuOptionConstants.AI_HUB_TIER_STUDIO);

	@Value("${liferay.one.commerce.channel.external.reference.code}")
	private String _commerceChannelExternalReferenceCode;

	@Autowired
	private CommerceChannelService _commerceChannelService;

	@Autowired
	@Lazy
	private CommerceSkuService _commerceSkuService;

}