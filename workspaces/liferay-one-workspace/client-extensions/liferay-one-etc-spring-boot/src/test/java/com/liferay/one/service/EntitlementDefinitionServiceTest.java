/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Category;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.SkuOption;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.constants.TaxonomyCategoryConstants;
import com.liferay.one.exception.NoSuchProductException;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.portal.kernel.util.Validator;

import java.net.URI;
import java.net.URLDecoder;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Felipe Veloso
 */
@DisplayName("[SVC-ENTITLEMENTDEFINITIONSERVICE] EntitlementDefinitionService")
public class EntitlementDefinitionServiceTest {

	@BeforeEach
	public void setUp() {
		_entitlementDefinitionService = new TestEntitlementDefinitionService();

		ReflectionTestUtils.setField(
			_entitlementDefinitionService, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			_entitlementDefinitionService, "_commerceSkuService",
			_commerceSkuService);
	}

	@Test
	public void testGenerateEntitlementDefinitionAddsSkuForExistingDefinition()
		throws Exception {

		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "SKU-LARGE", "Test App - Large", "SKU-LARGE"));

		_setUpProduct(_createSku("SKU-LARGE", true, "Large"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertEquals(
			List.of("SKU-LARGE_SKU-LARGE"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.skuPutURIs));
	}

	@Test
	public void testGenerateEntitlementDefinitionAddsSkuForNewDefinition()
		throws Exception {

		_setUpProduct(_createSku("SKU-LARGE", true, "Large"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertEquals(
			List.of("SKU-LARGE_SKU-LARGE"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.skuPutURIs));

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.skuPutBodies.get(0));

		Assertions.assertEquals(
			"SKU-LARGE",
			jsonObject.getString(
				"r_entitlementDefinitionToSku_c_entitlementDefinitionERC"));
		Assertions.assertEquals(
			"SKU-LARGE", jsonObject.getString("skuExternalReferenceCode"));
	}

	@Test
	public void testGenerateEntitlementDefinitionCreatesDefinitionForBaseLicenseUsageType()
		throws Exception {

		_setUpProduct(
			_createSku("SKU-BASE", true, "Base", "base-license-usage-type"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertEquals(
			List.of("SKU-BASE"),
			_getExternalReferenceCodes(_entitlementDefinitionService.putURIs));
	}

	@Test
	public void testGenerateEntitlementDefinitionCreatesDefinitionPerSku()
		throws Exception {

		_setUpProduct(
			_createSku("SKU-LARGE", true, "Large"),
			_createSku("SKU-SMALL", true, "Small"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertEquals(
			Arrays.asList("SKU-LARGE", "SKU-SMALL"),
			_getExternalReferenceCodes(_entitlementDefinitionService.putURIs));

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.putBodies.get(0));

		Assertions.assertTrue(jsonObject.getBoolean("active"));
		Assertions.assertEquals(1, jsonObject.getInt("defaultQuantity"));
		Assertions.assertEquals(1, jsonObject.getInt("maxQuantity"));
		Assertions.assertEquals(
			"Test App - Large", jsonObject.getString("name"));
		Assertions.assertFalse(jsonObject.has("licenseKeyDurationDays"));
		Assertions.assertFalse(jsonObject.has("productOptions"));
		Assertions.assertFalse(jsonObject.has("skuExternalReferenceCode"));
	}

	@Test
	public void testGenerateEntitlementDefinitionCreatesTrialDefinitionWithLicenseKeyDuration()
		throws Exception {

		_setUpProduct(
			_createSku(
				"SKU-TRIAL", true, "Trial", "dxp-license-usage-type", "trial"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.putBodies.get(0));

		Assertions.assertEquals(
			30, jsonObject.getInt("licenseKeyDurationDays"));
	}

	@Test
	public void testGenerateEntitlementDefinitionDeactivatesDefinitionDespiteManualDefinition()
		throws Exception {

		_setUpProduct(_createSku("SKU-LARGE", false, "Large"));
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "MANUAL", "Manual", "SKU-LARGE"),
			_createEntitlementDefinitionJSONObject(
				true, "SKU-LARGE", "Test App Large", "SKU-LARGE"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertEquals(
			List.of("SKU-LARGE"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.patchURIs));

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.patchBodies.get(0));

		Assertions.assertFalse(jsonObject.getBoolean("active"));
	}

	@Test
	public void testGenerateEntitlementDefinitionDeactivatesDefinitionForUnpublishedSku()
		throws Exception {

		_setUpProduct(
			_createSku("SKU-LARGE", false, "Large"),
			_createSku("SKU-SMALL", true, "Small"));
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "SKU-LARGE", "Test App Large", "SKU-LARGE"),
			_createEntitlementDefinitionJSONObject(
				true, "SKU-SMALL", "Test App Small", "SKU-SMALL"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertEquals(
			List.of("SKU-LARGE"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.patchURIs));

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.patchBodies.get(0));

		Assertions.assertFalse(jsonObject.getBoolean("active"));
	}

	@Test
	public void testGenerateEntitlementDefinitionEscapesSkuExternalReferenceCode()
		throws Exception {

		_setUpProduct(_createSku("SKU-O'BRIEN", true, "OBrien"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		boolean escaped = false;

		for (String uri : _entitlementDefinitionService.getURIs) {
			String decodedURI = URLDecoder.decode(uri, StandardCharsets.UTF_8);

			if (!decodedURI.contains("SKU-O''BRIEN")) {
				continue;
			}

			escaped = true;
		}

		Assertions.assertTrue(escaped);
		Assertions.assertEquals(
			1, _entitlementDefinitionService.putURIs.size());
	}

	@Test
	public void testGenerateEntitlementDefinitionKeepsLicenseKeyDurationOfTrialDefinition()
		throws Exception {

		_setUpProduct(
			_createSku(
				"SKU-TRIAL", true, "Trial", "dxp-license-usage-type", "trial"));
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "SKU-TRIAL", 45, "Test App - Trial", "SKU-TRIAL"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionPropagatesMissingProduct()
		throws Exception {

		Mockito.when(
			_commerceProductService.getProduct(_C_PRODUCT_ID)
		).thenThrow(
			new NoSuchProductException(
				"No product exists for commerce product ID " + _C_PRODUCT_ID)
		);

		Assertions.assertThrows(
			NoSuchProductException.class,
			() -> _entitlementDefinitionService.generateEntitlementDefinition(
				_C_PRODUCT_ID));

		Mockito.verifyNoInteractions(_commerceSkuService);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionReactivatesDefinitionForRepublishedSku()
		throws Exception {

		_setUpProduct(_createSku("SKU-SMALL", true, "Small"));
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				false, "SKU-SMALL", "Old Name", "SKU-SMALL"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertEquals(
			List.of("SKU-SMALL"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.patchURIs));

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.patchBodies.get(0));

		Assertions.assertTrue(jsonObject.getBoolean("active"));
		Assertions.assertEquals(
			"Test App - Small", jsonObject.getString("name"));
	}

	@Test
	public void testGenerateEntitlementDefinitionSetsAMaxQuantityOfOne()
		throws Exception {

		_setUpProduct(_createSku("SKU-SMALL", true, "Small"));
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "SKU-SMALL", "Test App - Small", "SKU-SMALL"
			).put(
				"maxQuantity", 0
			));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertEquals(
			List.of("SKU-SMALL"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.patchURIs));

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.patchBodies.get(0));

		Assertions.assertEquals(1, jsonObject.getInt("maxQuantity"));
	}

	@Test
	public void testGenerateEntitlementDefinitionSetsLicenseKeyDurationOfTrialDefinition()
		throws Exception {

		_setUpProduct(
			_createSku(
				"SKU-TRIAL", true, "Trial", "dxp-license-usage-type", "trial"));
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "SKU-TRIAL", "Test App - Trial", "SKU-TRIAL"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertEquals(
			List.of("SKU-TRIAL"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.patchURIs));
		Assertions.assertEquals(
			1, _entitlementDefinitionService.patchBodies.size());
		Assertions.assertEquals(
			"{\"licenseKeyDurationDays\":30}",
			_entitlementDefinitionService.patchBodies.get(0));
	}

	@Test
	public void testGenerateEntitlementDefinitionSkipsProductWithoutAppCategory()
		throws Exception {

		Mockito.when(
			_commerceProductService.getProduct(_C_PRODUCT_ID)
		).thenReturn(
			_createProduct(
				"MARKETPLACE_PRODUCT_TYPE_SOLUTION", "Test App",
				ProductSpecificationConstants.PRICE_MODEL_PAID)
		);

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Mockito.verifyNoInteractions(_commerceSkuService);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionSkipsProductWithoutPaidPriceModel()
		throws Exception {

		Mockito.when(
			_commerceProductService.getProduct(_C_PRODUCT_ID)
		).thenReturn(
			_createProduct("Test App", "Free")
		);

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Mockito.verifyNoInteractions(_commerceSkuService);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionSkipsProductWithoutSkus()
		throws Exception {

		_setUpProduct();

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionSkipsSkuWithManualDefinition()
		throws Exception {

		_setUpProduct(
			_createSku("SKU-LARGE", true, "Large"),
			_createSku("SKU-SMALL", true, "Small"));
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "MANUAL", "Manual", "SKU-LARGE"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertEquals(
			List.of("SKU-SMALL"),
			_getExternalReferenceCodes(_entitlementDefinitionService.putURIs));
		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionSkipsSkuWithManualDefinitionLinkedBySku()
		throws Exception {

		_setUpProduct(
			_createSku("SKU-LARGE", true, "Large"),
			_createSku("SKU-SMALL", true, "Small"));

		JSONObject manualJSONObject = _createEntitlementDefinitionJSONObject(
			true, "MANUAL", "Manual", "");

		_setUpExistingEntitlementDefinitions(manualJSONObject);

		_entitlementDefinitionService.skuItemsJSONArray.put(
			_createEntitlementDefinitionSkuJSONObject(
				manualJSONObject, "SKU-LARGE"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertEquals(
			List.of("SKU-SMALL"),
			_getExternalReferenceCodes(_entitlementDefinitionService.putURIs));
		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionSkipsSkuWithoutLicenseUsageType()
		throws Exception {

		_setUpProduct(_createSku("SKU-SMALL", true, "Small", null));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testGenerateEntitlementDefinitionSkipsUnpublishedSkuWithoutDefinition()
		throws Exception {

		_setUpProduct(_createSku("SKU-SMALL", false, "Small"));

		_entitlementDefinitionService.generateEntitlementDefinition(
			_C_PRODUCT_ID);

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testGetEntitlementDefinitionsFiltersByProductOptions()
		throws Exception {

		JSONObject largeJSONObject = _createEntitlementDefinitionJSONObject(
			true, "DEF-LARGE", "Test App Large", "SKU-1");

		largeJSONObject.put(
			"productOptions",
			String.valueOf(
				new JSONObject(
				).put(
					"machinetype", "large"
				)));

		JSONObject smallJSONObject = _createEntitlementDefinitionJSONObject(
			true, "DEF-SMALL", "Test App Small", "SKU-1");

		smallJSONObject.put(
			"productOptions",
			String.valueOf(
				new JSONObject(
				).put(
					"machinetype", "small"
				)));

		_setUpExistingEntitlementDefinitions(largeJSONObject, smallJSONObject);

		List<EntitlementDefinition> entitlementDefinitions =
			_entitlementDefinitionService.getEntitlementDefinitions(
				Map.of("machinetype", "small"), "SKU-1");

		Assertions.assertEquals(1, entitlementDefinitions.size());

		EntitlementDefinition entitlementDefinition =
			entitlementDefinitions.get(0);

		Assertions.assertEquals(
			"DEF-SMALL", entitlementDefinition.getExternalReferenceCode());
	}

	@Test
	public void testGetEntitlementDefinitionsIncludesDefinitionWithoutProductOptions()
		throws Exception {

		JSONObject largeJSONObject = _createEntitlementDefinitionJSONObject(
			true, "DEF-LARGE", "Test App Large", "SKU-1");

		largeJSONObject.put(
			"productOptions",
			String.valueOf(
				new JSONObject(
				).put(
					"machinetype", "large"
				)));

		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "DEF-ANY", "Test App Any", "SKU-1"),
			largeJSONObject);

		for (Map<String, String> productOptions :
				List.of(
					Map.<String, String>of(), Map.of("machinetype", "small"))) {

			List<String> externalReferenceCodes = new ArrayList<>();

			for (EntitlementDefinition entitlementDefinition :
					_entitlementDefinitionService.getEntitlementDefinitions(
						productOptions, "SKU-1")) {

				externalReferenceCodes.add(
					entitlementDefinition.getExternalReferenceCode());
			}

			Assertions.assertEquals(List.of("DEF-ANY"), externalReferenceCodes);
		}
	}

	@Test
	public void testGetEntitlementDefinitionsReadsEveryLinkedSku()
		throws Exception {

		JSONObject sharedJSONObject = _createEntitlementDefinitionJSONObject(
			true, "DEF-SHARED", "Shared", "SKU-OLD");

		_setUpExistingEntitlementDefinitions(
			sharedJSONObject,
			_createEntitlementDefinitionJSONObject(
				true, "DEF-OTHER", "Other", "SKU-OTHER"),
			_createEntitlementDefinitionJSONObject(
				false, "DEF-INACTIVE", "Inactive", "SKU-NEW"));

		_entitlementDefinitionService.skuItemsJSONArray.put(
			_createEntitlementDefinitionSkuJSONObject(
				sharedJSONObject, "SKU-NEW"));

		List<String> externalReferenceCodes = new ArrayList<>();

		for (EntitlementDefinition entitlementDefinition :
				_entitlementDefinitionService.getEntitlementDefinitions(
					Map.of(), "SKU-NEW")) {

			externalReferenceCodes.add(
				entitlementDefinition.getExternalReferenceCode());
		}

		Assertions.assertEquals(List.of("DEF-SHARED"), externalReferenceCodes);
	}

	@Test
	public void testGetSkuEntitlementDefinitionsIncludesSharedAndInactiveDefinitions()
		throws Exception {

		JSONObject sharedJSONObject = _createEntitlementDefinitionJSONObject(
			true, "DEF-SHARED", "Shared", "SKU-A");

		_setUpExistingEntitlementDefinitions(
			sharedJSONObject,
			_createEntitlementDefinitionJSONObject(
				false, "DEF-INACTIVE", "Inactive", "SKU-A"));

		_entitlementDefinitionService.skuItemsJSONArray.put(
			_createEntitlementDefinitionSkuJSONObject(
				sharedJSONObject, "SKU-B"));

		Assertions.assertEquals(
			List.of("DEF-SHARED", "DEF-INACTIVE"),
			_getEntitlementDefinitionExternalReferenceCodes("SKU-A"));
		Assertions.assertEquals(
			List.of("DEF-SHARED"),
			_getEntitlementDefinitionExternalReferenceCodes("SKU-B"));
		Assertions.assertEquals(
			List.of(),
			_getEntitlementDefinitionExternalReferenceCodes("SKU-C"));
	}

	@Test
	public void testReconcileDeactivatesDefinitionWithDeletedSku()
		throws Exception {

		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "SKU-GONE", "Test App - SKU-GONE", "SKU-GONE"));

		Mockito.when(
			_commerceSkuService.fetchSku("SKU-GONE")
		).thenReturn(
			null
		);

		_entitlementDefinitionService.reconcileEntitlementDefinitions();

		Assertions.assertEquals(
			List.of("SKU-GONE"),
			_getExternalReferenceCodes(
				_entitlementDefinitionService.patchURIs));

		JSONObject jsonObject = new JSONObject(
			_entitlementDefinitionService.patchBodies.get(0));

		Assertions.assertFalse(jsonObject.getBoolean("active"));
	}

	@Test
	public void testReconcileGeneratesForApprovedProducts() throws Exception {
		_setUpProduct(_createSku("SKU-SMALL", true, "Small"));

		_entitlementDefinitionService.productsJSONArray = new JSONArray(
		).put(
			new JSONObject(
			).put(
				"productId", _C_PRODUCT_ID
			).put(
				"productStatus", 0
			)
		);

		_entitlementDefinitionService.reconcileEntitlementDefinitions();

		Assertions.assertEquals(
			List.of("SKU-SMALL"),
			_getExternalReferenceCodes(_entitlementDefinitionService.putURIs));
	}

	@Test
	public void testReconcileSkipsDefinitionWithExistingSku() throws Exception {
		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "SKU-LIVE", "Test App - SKU-LIVE", "SKU-LIVE"));

		Mockito.when(
			_commerceSkuService.fetchSku("SKU-LIVE")
		).thenReturn(
			_createSku("SKU-LIVE", true, "Live")
		);

		_entitlementDefinitionService.reconcileEntitlementDefinitions();

		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());
	}

	@Test
	public void testReconcileSkipsManualDefinitionWithDeletedSku()
		throws Exception {

		_setUpExistingEntitlementDefinitions(
			_createEntitlementDefinitionJSONObject(
				true, "MANUAL", "Manual", "SKU-GONE"));

		_entitlementDefinitionService.reconcileEntitlementDefinitions();

		Assertions.assertTrue(
			_entitlementDefinitionService.patchBodies.isEmpty());

		Mockito.verifyNoInteractions(_commerceSkuService);
	}

	@Test
	public void testReconcileSkipsUnapprovedProduct() throws Exception {
		_setUpProduct(_createSku("SKU-SMALL", true, "Small"));

		_entitlementDefinitionService.productsJSONArray = new JSONArray(
		).put(
			new JSONObject(
			).put(
				"productId", _C_PRODUCT_ID
			).put(
				"productStatus", 2
			)
		);

		_entitlementDefinitionService.reconcileEntitlementDefinitions();

		Assertions.assertTrue(
			_entitlementDefinitionService.putBodies.isEmpty());
	}

	private JSONObject _createEntitlementDefinitionJSONObject(
		boolean active, String externalReferenceCode,
		int licenseKeyDurationDays, String name,
		String skuExternalReferenceCode) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"active", active
		).put(
			"externalReferenceCode", externalReferenceCode
		).put(
			"id", ++_entitlementDefinitionId
		).put(
			"licenseKeyDurationDays", licenseKeyDurationDays
		).put(
			"maxQuantity", 1
		).put(
			"name", name
		);

		if (Validator.isNotNull(skuExternalReferenceCode)) {
			_entitlementDefinitionService.skuItemsJSONArray.put(
				_createEntitlementDefinitionSkuJSONObject(
					jsonObject, skuExternalReferenceCode));
		}

		return jsonObject;
	}

	private JSONObject _createEntitlementDefinitionJSONObject(
		boolean active, String externalReferenceCode, String name,
		String skuExternalReferenceCode) {

		return _createEntitlementDefinitionJSONObject(
			active, externalReferenceCode, 0, name, skuExternalReferenceCode);
	}

	private JSONObject _createEntitlementDefinitionSkuJSONObject(
		JSONObject entitlementDefinitionJSONObject,
		String skuExternalReferenceCode) {

		return new JSONObject(
		).put(
			"r_entitlementDefinitionToSku_c_entitlementDefinitionERC",
			entitlementDefinitionJSONObject.getString("externalReferenceCode")
		).put(
			"r_entitlementDefinitionToSku_c_entitlementDefinitionId",
			entitlementDefinitionJSONObject.getLong("id")
		).put(
			"skuExternalReferenceCode", skuExternalReferenceCode
		);
	}

	private Product _createProduct(String name, String priceModel) {
		return _createProduct(
			TaxonomyCategoryConstants.EXTERNAL_REFERENCE_CODE_APP, name,
			priceModel);
	}

	private Product _createProduct(
		String categoryExternalReferenceCode, String name, String priceModel) {

		Product product = new Product();

		Category category = new Category();

		category.setExternalReferenceCode(categoryExternalReferenceCode);

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(
			ProductSpecificationConstants.KEY_PRICE_MODEL);
		productSpecification.setValue(Map.of("en_US", priceModel));

		product.setCategories(new Category[] {category});
		product.setName(Map.of("en_US", name));
		product.setProductSpecifications(
			new ProductSpecification[] {productSpecification});

		return product;
	}

	private Sku _createSku(
		String externalReferenceCode, boolean published, String sku) {

		return _createSku(
			externalReferenceCode, published, sku, "dxp-license-usage-type");
	}

	private Sku _createSku(
		String externalReferenceCode, boolean published, String sku,
		String skuOptionKey) {

		return _createSku(
			externalReferenceCode, published, sku, skuOptionKey, "standard");
	}

	private Sku _createSku(
		String externalReferenceCode, boolean published, String sku,
		String skuOptionKey, String skuOptionValue) {

		Sku skuDTO = new Sku();

		skuDTO.setExternalReferenceCode(externalReferenceCode);
		skuDTO.setPublished(published);
		skuDTO.setSku(sku);

		if (skuOptionKey == null) {
			skuDTO.setSkuOptions(new SkuOption[0]);
		}
		else {
			SkuOption skuOption = new SkuOption();

			skuOption.setKey(skuOptionKey);
			skuOption.setValue(skuOptionValue);

			skuDTO.setSkuOptions(new SkuOption[] {skuOption});
		}

		return skuDTO;
	}

	private List<String> _getEntitlementDefinitionExternalReferenceCodes(
			String skuExternalReferenceCode)
		throws Exception {

		List<String> externalReferenceCodes = new ArrayList<>();

		for (EntitlementDefinition entitlementDefinition :
				_entitlementDefinitionService.getSkuEntitlementDefinitions(
					skuExternalReferenceCode)) {

			externalReferenceCodes.add(
				entitlementDefinition.getExternalReferenceCode());
		}

		return externalReferenceCodes;
	}

	private List<String> _getExternalReferenceCodes(List<String> uris) {
		List<String> externalReferenceCodes = new ArrayList<>();

		for (String uri : uris) {
			externalReferenceCodes.add(uri.substring(uri.lastIndexOf('/') + 1));
		}

		return externalReferenceCodes;
	}

	private void _setUpExistingEntitlementDefinitions(
		JSONObject... entitlementDefinitionJSONObjects) {

		JSONArray itemsJSONArray = new JSONArray();

		for (JSONObject entitlementDefinitionJSONObject :
				entitlementDefinitionJSONObjects) {

			itemsJSONArray.put(entitlementDefinitionJSONObject);
		}

		_entitlementDefinitionService.itemsJSONArray = itemsJSONArray;
	}

	private void _setUpProduct(Sku... skus) throws Exception {
		Mockito.when(
			_commerceProductService.getProduct(_C_PRODUCT_ID)
		).thenReturn(
			_createProduct(
				"Test App", ProductSpecificationConstants.PRICE_MODEL_PAID)
		);

		Mockito.when(
			_commerceSkuService.getSkus(_C_PRODUCT_ID)
		).thenReturn(
			Arrays.asList(skus)
		);
	}

	private static final long _C_PRODUCT_ID = 3000L;

	private final CommerceProductService _commerceProductService = Mockito.mock(
		CommerceProductService.class);
	private final CommerceSkuService _commerceSkuService = Mockito.mock(
		CommerceSkuService.class);
	private long _entitlementDefinitionId;
	private TestEntitlementDefinitionService _entitlementDefinitionService;

	private static class TestEntitlementDefinitionService
		extends EntitlementDefinitionService {

		public final List<String> getURIs = new ArrayList<>();
		public JSONArray itemsJSONArray = new JSONArray();
		public final List<String> patchBodies = new ArrayList<>();
		public final List<String> patchURIs = new ArrayList<>();
		public JSONArray productsJSONArray = new JSONArray();
		public final List<String> putBodies = new ArrayList<>();
		public final List<String> putURIs = new ArrayList<>();
		public JSONArray skuItemsJSONArray = new JSONArray();
		public final List<String> skuPutBodies = new ArrayList<>();
		public final List<String> skuPutURIs = new ArrayList<>();

		@Override
		protected String get(String authorization, URI uri) {
			getURIs.add(uri.toString());

			JSONArray responseJSONArray = productsJSONArray;

			String path = uri.getPath();

			if (path.contains("/entitlementdefinitionskus")) {
				responseJSONArray = _filterItemsJSONArray(
					skuItemsJSONArray, uri.getQuery());
			}
			else if (!path.contains("/products")) {
				responseJSONArray = _filterItemsJSONArray(
					itemsJSONArray, uri.getQuery());
			}

			return new JSONObject(
			).put(
				"items", responseJSONArray
			).toString();
		}

		@Override
		protected String getAuthorization() {
			return "";
		}

		@Override
		protected String getAuthorization(Jwt jwt) {
			return "";
		}

		@Override
		protected String patch(String authorization, String body, URI uri) {
			patchBodies.add(body);
			patchURIs.add(uri.toString());

			return null;
		}

		@Override
		protected String put(String authorization, String body, URI uri) {
			if (uri.getPath(
				).contains(
					"/entitlementdefinitionskus/"
				)) {

				skuPutBodies.add(body);
				skuPutURIs.add(uri.toString());

				return "{}";
			}

			putBodies.add(body);
			putURIs.add(uri.toString());

			return null;
		}

		private JSONArray _filterItemsJSONArray(
			JSONArray jsonArray, String query) {

			String skuExternalReferenceCode = _getSkuFilterValue(query);

			if (skuExternalReferenceCode != null) {
				Set<Long> entitlementDefinitionIds = new HashSet<>();

				for (int i = 0; i < skuItemsJSONArray.length(); i++) {
					JSONObject jsonObject = skuItemsJSONArray.getJSONObject(i);

					if (!skuExternalReferenceCode.equals(
							jsonObject.getString("skuExternalReferenceCode"))) {

						continue;
					}

					entitlementDefinitionIds.add(
						jsonObject.getLong(
							"r_entitlementDefinitionToSku_c_" +
								"entitlementDefinitionId"));
				}

				JSONArray filteredJSONArray = new JSONArray();

				for (int i = 0; i < jsonArray.length(); i++) {
					JSONObject jsonObject = jsonArray.getJSONObject(i);

					if (!entitlementDefinitionIds.contains(
							jsonObject.getLong("id"))) {

						continue;
					}

					filteredJSONArray.put(jsonObject);
				}

				return filteredJSONArray;
			}

			for (String fieldName :
					new String[] {
						"externalReferenceCode", "id",
						"skuExternalReferenceCode"
					}) {

				List<String> values = _getFilterValues(fieldName, query);

				if (values == null) {
					continue;
				}

				JSONArray filteredJSONArray = new JSONArray();

				for (int i = 0; i < jsonArray.length(); i++) {
					JSONObject jsonObject = jsonArray.getJSONObject(i);

					if (!values.contains(jsonObject.optString(fieldName))) {
						continue;
					}

					filteredJSONArray.put(jsonObject);
				}

				return filteredJSONArray;
			}

			return jsonArray;
		}

		private List<String> _getFilterValues(String fieldName, String query) {
			if (query == null) {
				return null;
			}

			String equalsPrefix = "filter=" + fieldName + " eq '";

			int index = query.indexOf(equalsPrefix);

			if (index >= 0) {
				int startIndex = index + equalsPrefix.length();

				return List.of(
					query.substring(
						startIndex, query.indexOf('\'', startIndex)));
			}

			String inPrefix = "filter=" + fieldName + " in (";

			index = query.indexOf(inPrefix);

			if (index < 0) {
				return null;
			}

			int startIndex = index + inPrefix.length();

			List<String> values = new ArrayList<>();

			for (String value :
					query.substring(
						startIndex, query.indexOf(')', startIndex)
					).split(
						","
					)) {

				value = value.trim();

				if (!value.startsWith("'") || !value.endsWith("'")) {
					throw new IllegalArgumentException(
						"Liferay rejects the unquoted filter value " + value);
				}

				values.add(value.substring(1, value.length() - 1));
			}

			return values;
		}

		private String _getSkuFilterValue(String query) {
			String prefix =
				"filter=entitlementDefinitionToSku/skuExternalReferenceCode " +
					"eq '";

			if ((query == null) || !query.contains(prefix)) {
				return null;
			}

			int startIndex = query.indexOf(prefix) + prefix.length();

			return query.substring(startIndex, query.indexOf('\'', startIndex));
		}

	}

}