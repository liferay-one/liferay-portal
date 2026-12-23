/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.SkuOption;
import com.liferay.one.constants.CommerceOrderItemConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.license.LicenseEntry;
import com.liferay.one.license.LicenseEntryService;
import com.liferay.one.license.LicenseKeyType;
import com.liferay.one.license.LicenseKeyTypeService;
import com.liferay.one.model.ActivationKey;
import com.liferay.one.model.ActivationKeyScope;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.LicenseKey;
import com.liferay.one.model.ProductVersion;
import com.liferay.one.model.Project;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.lang.reflect.Constructor;

import java.time.Instant;
import java.time.Year;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Pedro Oliveira
 */
@DisplayName(
	"[SVC-LICENSEKEYGENERATEFORMSERVICE] LicenseKeyGenerateFormService"
)
public class LicenseKeyGenerateFormServiceTest {

	@Test
	public void testGetCloudNativeKeyTypesKeepsOnlyCloudNative() {

		// The activation key list stamps a Cloud Native environment row with
		// the dates of the key type matching its environment type, so the
		// summary carries one entry per Cloud Native key type and nothing from
		// any other product.

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			new LicenseKeyGenerateFormService(),
			"_getCloudNativeKeyTypesJSONArray",
			_toGenerateFormJSONObject(
				_toProductJSONObject(
					"Cloud Native",
					_toKeyTypeJSONObject(
						"production", 1, "2026-12-31T00:00:00Z",
						"2026-01-01T00:00:00Z"),
					_toKeyTypeJSONObject(
						"uat", 1, "2026-06-30T00:00:00Z",
						"2026-02-01T00:00:00Z")),
				_toProductJSONObject(
					"DXP",
					_toKeyTypeJSONObject(
						"production", 1, "2027-12-31T00:00:00Z",
						"2027-01-01T00:00:00Z"))));

		Assertions.assertEquals(2, jsonArray.length());

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals("production", jsonObject.getString("key"));
		Assertions.assertEquals(
			"2026-01-01T00:00:00Z", jsonObject.getString("startDate"));
		Assertions.assertEquals(
			"2026-12-31T00:00:00Z", jsonObject.getString("endDate"));

		Assertions.assertEquals(
			"uat",
			jsonArray.getJSONObject(
				1
			).getString(
				"key"
			));
	}

	@Test
	public void testGetEntitledProductsGroupsALeadingLicenseKeyFamily()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				"marketplace-product-1",
				HashMapBuilder.put(
					"DXP-SKU", _toSku(1L, null)
				).put(
					"SELF-HOSTED-SKU", _toSku(2L, null)
				).build());

		CommerceProductService commerceProductService =
			(CommerceProductService)ReflectionTestUtils.getField(
				licenseKeyGenerateFormService, "_commerceProductService");

		Product product = new Product();

		product.setExternalReferenceCode("salesforce-product-2");
		product.setProductId(2L);

		Mockito.when(
			commerceProductService.fetchProduct(2L)
		).thenReturn(
			product
		);

		List<Entitlement> entitlements = Arrays.asList(
			_toActivationKeyEntitlement(
				1L, true, "DXP", "production", "DXP-SKU"),
			_toActivationKeyEntitlement(
				2L, true, "DXP", "production", "SELF-HOSTED-SKU"));

		List<Object> entitledProducts = _getEntitledProducts(
			entitlements, licenseKeyGenerateFormService);

		Assertions.assertEquals(1, entitledProducts.size());

		String name = ReflectionTestUtils.invokeMethod(
			entitledProducts.get(0), "getName");

		Assertions.assertEquals("Liferay DXP", name);
	}

	@Test
	public void testGetEntitledProductsKeepsTheProductNameOfAnAddOn()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				"marketplace-product-1",
				HashMapBuilder.put(
					"CMP-SKU", _toSku(1L, null)
				).build());

		CommerceProductService commerceProductService =
			(CommerceProductService)ReflectionTestUtils.getField(
				licenseKeyGenerateFormService, "_commerceProductService");

		Product product = commerceProductService.fetchProduct(1L);

		product.setName(
			HashMapBuilder.put(
				"en_US", "Content Marketing Platform"
			).build());

		List<Object> entitledProducts = _getEntitledProducts(
			Collections.singletonList(
				_toActivationKeyEntitlement(
					1L, true, "CMP", "production", "CMP-SKU")),
			licenseKeyGenerateFormService);

		String name = ReflectionTestUtils.invokeMethod(
			entitledProducts.get(0), "getName");

		Assertions.assertEquals("Content Marketing Platform", name);
	}

	@Test
	public void testGetEntitledProductsMarksAnApp() throws Exception {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				"PRDCT-TEST-APP",
				HashMapBuilder.put(
					"TEST-APP-SKU", _toSku(1L, null)
				).build());

		CommerceProductService commerceProductService =
			(CommerceProductService)ReflectionTestUtils.getField(
				licenseKeyGenerateFormService, "_commerceProductService");

		Product product = commerceProductService.fetchProduct(1L);

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey("project-item-type");
		productSpecification.setValue(
			HashMapBuilder.put(
				"en_US", "application"
			).build());

		product.setProductSpecifications(
			new ProductSpecification[] {productSpecification});

		List<Object> entitledProducts = _getEntitledProducts(
			Collections.singletonList(
				_toActivationKeyEntitlement(
					1L, true, null, null, "TEST-APP-SKU")),
			licenseKeyGenerateFormService);

		boolean app = ReflectionTestUtils.invokeMethod(
			entitledProducts.get(0), "isApp");

		Assertions.assertTrue(app);

		JSONObject bundleProductJSONObject = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toBundleProductJSONObject",
			entitledProducts.get(0), true, Collections.emptyMap(),
			new JSONArray());

		Assertions.assertTrue(bundleProductJSONObject.getBoolean("app"));
	}

	@Test
	public void testGetEntitledProductsReadsEverySoldSku() throws Exception {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				"PRDCT-CONTENT-MARKETING",
				HashMapBuilder.put(
					"PRDCT-CONTENT-MARKETING", _toSku(1L, null)
				).put(
					"PRDCT-CONTENT-MARKETING-DEVELOPER",
					_toSku(1L, "cmp-license-usage-type")
				).build());

		List<Entitlement> entitlements = Arrays.asList(
			_toActivationKeyEntitlement(
				1L, false, "CMP", null, "PRDCT-CONTENT-MARKETING"),
			_toActivationKeyEntitlement(
				2L, true, "CMP", "developer",
				"PRDCT-CONTENT-MARKETING-DEVELOPER"));

		List<Object> entitledProducts = _getEntitledProducts(
			entitlements, licenseKeyGenerateFormService);

		Assertions.assertEquals(1, entitledProducts.size());

		boolean generatesActivationKey = ReflectionTestUtils.invokeMethod(
			entitledProducts.get(0), "isGeneratesActivationKey");

		Assertions.assertTrue(generatesActivationKey);
	}

	@Test
	public void testGetEntitledProductsReadsTheLicenseKeyFamily()
		throws Exception {

		// The license entry family is what the generate form groups a
		// product's key types under, and it travels with the SKU that was
		// sold rather than with the product the SKU belongs to.

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				"PRDCT-DXP",
				HashMapBuilder.put(
					"PRDCT-DXP", _toSku(1L, null)
				).build());

		List<Entitlement> entitlements = Collections.singletonList(
			_toActivationKeyEntitlement(1L, true, "DXP", null, "PRDCT-DXP"));

		List<Object> entitledProducts = _getEntitledProducts(
			entitlements, licenseKeyGenerateFormService);

		Assertions.assertEquals(1, entitledProducts.size());

		String licenseKeyFamily = ReflectionTestUtils.invokeMethod(
			entitledProducts.get(0), "getLicenseKeyFamily");

		Assertions.assertEquals("DXP", licenseKeyFamily);

		boolean generatesActivationKey = ReflectionTestUtils.invokeMethod(
			entitledProducts.get(0), "isGeneratesActivationKey");

		Assertions.assertTrue(generatesActivationKey);
	}

	@Test
	public void testGetEntitledProductsWithoutAnActivationKey()
		throws Exception {

		// An entitlement grants license keys only where its own
		// generatesActivationKey says so, whatever its name or definition.

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				"PRDCT-CLOUD-NATIVE",
				HashMapBuilder.put(
					"PRDCT-CLOUD-NATIVE", _toSku(1L, null)
				).build());

		List<Entitlement> entitlements = Collections.singletonList(
			_toActivationKeyEntitlement(
				1L, false, "Cloud Native", null, "PRDCT-CLOUD-NATIVE"));

		List<Object> entitledProducts = _getEntitledProducts(
			entitlements, licenseKeyGenerateFormService);

		Assertions.assertTrue(entitledProducts.isEmpty());
	}

	@Test
	public void testGetFreeGenerateFormOffersOnlyTheFreeEntitlements()
		throws Exception {

		Account account = new Account();

		account.setId(1L);

		CommerceProductService commerceProductService = Mockito.mock(
			CommerceProductService.class);

		Mockito.when(
			commerceProductService.fetchProduct(1L)
		).thenReturn(
			_toProduct(1L, "PRDCT-DXP")
		);

		Mockito.when(
			commerceProductService.fetchProduct(2L)
		).thenReturn(
			_toProduct(2L, "PRDCT-DXP-TRIAL")
		);

		CommerceSkuService commerceSkuService = Mockito.mock(
			CommerceSkuService.class);

		Mockito.when(
			commerceSkuService.fetchSku("PRDCT-DXP")
		).thenReturn(
			_toSku(1L, null)
		);

		Mockito.when(
			commerceSkuService.fetchSku("PRDCT-DXP-TRIAL")
		).thenReturn(
			_toSku(2L, null)
		);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getActiveEntitlements(
				Mockito.any(ActivationKeyScope.class))
		).thenCallRealMethod();

		Mockito.when(
			entitlementService.getActiveSelfServiceTrialEntitlements(1L)
		).thenReturn(
			Collections.singletonList(
				_toActivationKeyEntitlement(
					2L, true, "CMP", "non-production", "PRDCT-DXP-TRIAL"))
		);

		Mockito.when(
			entitlementService.getActiveUnassignedEntitlements(1L)
		).thenReturn(
			Collections.singletonList(
				_toActivationKeyEntitlement(
					1L, true, "DXP", "free", "PRDCT-DXP"))
		);

		LicenseKeyService licenseKeyService = Mockito.mock(
			LicenseKeyService.class);

		Mockito.when(
			licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.any(ActivationKeyScope.class), Mockito.anyList(),
				Mockito.anyCollection())
		).thenCallRealMethod();

		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Arrays.asList(LicenseKeyType.FREE, LicenseKeyType.NON_PRODUCTION)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceProductService",
			commerceProductService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceSkuService",
			commerceSkuService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_productVersionService",
			Mockito.mock(ProductVersionService.class));

		Assertions.assertEquals(
			Arrays.asList("PRDCT-DXP-TRIAL", "PRDCT-DXP"),
			_getExternalReferenceCodes(
				licenseKeyGenerateFormService.getGenerateForm(
					false, account, true, null
				).getJSONArray(
					"bundleProducts"
				)));

		JSONObject freeGenerateFormJSONObject =
			licenseKeyGenerateFormService.getFreeGenerateForm(account, null);

		Assertions.assertEquals(
			Collections.singletonList("PRDCT-DXP"),
			_getExternalReferenceCodes(
				freeGenerateFormJSONObject.getJSONArray("bundleProducts")));
		Assertions.assertEquals(
			Collections.singletonList("free"),
			_getKeyTypeKeys(freeGenerateFormJSONObject));
	}

	@Test
	public void testGetGenerateFormForAccountBundlesTheUnstartedTrial()
		throws Exception {

		CommerceProductService commerceProductService = Mockito.mock(
			CommerceProductService.class);
		CommerceSkuService commerceSkuService = Mockito.mock(
			CommerceSkuService.class);

		Map<String, Product> products = HashMapBuilder.put(
			"PRDCT-CONTENT-MARKETING-TRIAL",
			_toProduct(2L, "PRDCT-CONTENT-MARKETING-TRIAL")
		).put(
			"PRDCT-DXP-TRIAL", _toProduct(1L, "PRDCT-DXP-TRIAL")
		).build();

		for (Map.Entry<String, Product> entry : products.entrySet()) {
			Product product = entry.getValue();

			Mockito.when(
				commerceSkuService.fetchSku(entry.getKey())
			).thenReturn(
				_toSku(product.getProductId(), null)
			);

			Mockito.when(
				commerceProductService.fetchProduct(product.getProductId())
			).thenReturn(
				product
			);
		}

		Account account = new Account();

		account.setId(1L);
		account.setName("Account One");

		ActivationKeyService activationKeyService = Mockito.mock(
			ActivationKeyService.class);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getActiveEntitlements(
				Mockito.any(ActivationKeyScope.class))
		).thenCallRealMethod();

		Mockito.when(
			entitlementService.getActiveSelfServiceTrialEntitlements(1L)
		).thenReturn(
			Arrays.asList(
				new Entitlement(
					_toActivationKeyEntitlementJSONObject(
						3L, true, "DXP", "non-production", "PRDCT-DXP-TRIAL"
					).put(
						"endDate", "2099-01-01T00:00:00Z"
					)),
				_toActivationKeyEntitlement(
					1L, true, "DXP", "non-production", "PRDCT-DXP-TRIAL"),
				_toActivationKeyEntitlement(
					2L, true, "CMP", null, "PRDCT-CONTENT-MARKETING-TRIAL"))
		);

		LicenseKeyService licenseKeyService = Mockito.mock(
			LicenseKeyService.class);

		Mockito.when(
			licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.any(ActivationKeyScope.class), Mockito.anyList(),
				Mockito.anyCollection())
		).thenCallRealMethod();

		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Arrays.asList(
				LicenseKeyType.COMPLIMENTARY, LicenseKeyType.NON_PRODUCTION)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_activationKeyService",
			activationKeyService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceProductService",
			commerceProductService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceSkuService",
			commerceSkuService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_productVersionService",
			Mockito.mock(ProductVersionService.class));

		ProjectService projectService = Mockito.mock(ProjectService.class);

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_projectService", projectService);

		JSONObject jsonObject = licenseKeyGenerateFormService.getGenerateForm(
			false, account, true);

		Assertions.assertEquals(
			Arrays.asList("PRDCT-CONTENT-MARKETING-TRIAL", "PRDCT-DXP-TRIAL"),
			_getExternalReferenceCodes(
				jsonObject.getJSONArray("bundleProducts")));

		JSONArray productsJSONArray = jsonObject.getJSONArray("products");

		Assertions.assertEquals(
			Collections.singletonList("PRDCT-DXP-TRIAL"),
			_getExternalReferenceCodes(productsJSONArray));
		Assertions.assertEquals(
			1L,
			productsJSONArray.getJSONObject(
				0
			).getLong(
				"entitlementId"
			));

		JSONArray keyTypesJSONArray = productsJSONArray.getJSONObject(
			0
		).getJSONArray(
			"keyTypes"
		);

		Assertions.assertEquals(1, keyTypesJSONArray.length());
		Assertions.assertEquals(
			"non-production",
			keyTypesJSONArray.getJSONObject(
				0
			).getString(
				"key"
			));

		Mockito.verify(
			licenseKeyService
		).getActiveUnassignedLicenseKeyCounts(
			1L, Collections.emptyList()
		);

		Mockito.verify(
			licenseKeyService, Mockito.never()
		).getActiveLicenseKeyCounts(
			Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString()
		);

		Mockito.verify(
			entitlementService, Mockito.never()
		).getActiveEntitlements(
			Mockito.anyString()
		);

		Mockito.verifyNoInteractions(activationKeyService);
		Mockito.verifyNoInteractions(projectService);
	}

	@Test
	public void testGetGenerateFormForAccountLicensesAnAppFromItsMinimumVersion()
		throws Exception {

		JSONArray bundleProductsJSONArray =
			_getGenerateFormBundleProductsJSONArray(
				"2026.Q3", _toProductVersion("2026.Q3", "DXP 2026.Q3"),
				_toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("7.4", "DXP 7.4"));

		Assertions.assertEquals(
			Arrays.asList("PRDCT-CONTENT-MARKETING-TRIAL", "PRDCT-DXP-TRIAL"),
			_getExternalReferenceCodes(bundleProductsJSONArray));

		JSONObject cmpBundleProductJSONObject =
			bundleProductsJSONArray.getJSONObject(0);

		Assertions.assertTrue(
			cmpBundleProductJSONObject.getBoolean("licensable"));
		Assertions.assertEquals(
			Collections.singletonList("2026.Q3"),
			cmpBundleProductJSONObject.getJSONArray(
				"licensedVersions"
			).toList());

		JSONObject dxpBundleProductJSONObject =
			bundleProductsJSONArray.getJSONObject(1);

		Assertions.assertTrue(
			dxpBundleProductJSONObject.getJSONArray(
				"licensedVersions"
			).isEmpty());
	}

	@Test
	public void testGetGenerateFormForAccountLicensesAnAppWithoutAMinimumVersionOnEveryVersion()
		throws Exception {

		JSONArray bundleProductsJSONArray =
			_getGenerateFormBundleProductsJSONArray(
				null, _toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("7.4", "DXP 7.4"));

		JSONObject cmpBundleProductJSONObject =
			bundleProductsJSONArray.getJSONObject(0);

		Assertions.assertTrue(
			cmpBundleProductJSONObject.getBoolean("licensable"));
		Assertions.assertTrue(
			cmpBundleProductJSONObject.getJSONArray(
				"licensedVersions"
			).isEmpty());
	}

	@Test
	public void testGetGenerateFormForAccountLicensesNoAppBeforeItsMinimumVersion()
		throws Exception {

		JSONArray bundleProductsJSONArray =
			_getGenerateFormBundleProductsJSONArray(
				"2026.Q3", _toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("7.4", "DXP 7.4"));

		JSONObject cmpBundleProductJSONObject =
			bundleProductsJSONArray.getJSONObject(0);

		Assertions.assertFalse(
			cmpBundleProductJSONObject.getBoolean("licensable"));
		Assertions.assertTrue(
			cmpBundleProductJSONObject.getJSONArray(
				"licensedVersions"
			).isEmpty());
	}

	@Test
	public void testGetGenerateFormForAccountOffersTheEntitlementOfTheRenewedKey()
		throws Exception {

		Account account = new Account();

		account.setId(1L);

		ActivationKeyService activationKeyService = Mockito.mock(
			ActivationKeyService.class);

		Mockito.when(
			activationKeyService.fetchActivationKey("ACTVK-2")
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"id", 9L
				))
		);

		CommerceProductService commerceProductService = Mockito.mock(
			CommerceProductService.class);

		Mockito.when(
			commerceProductService.fetchProduct(1L)
		).thenReturn(
			_toProduct(1L, "PRDCT-DXP")
		);

		CommerceSkuService commerceSkuService = Mockito.mock(
			CommerceSkuService.class);

		Mockito.when(
			commerceSkuService.fetchSku("PRDCT-DXP")
		).thenReturn(
			_toSku(1L, null)
		);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getActiveEntitlements(
				Mockito.any(ActivationKeyScope.class))
		).thenCallRealMethod();

		Mockito.when(
			entitlementService.getActiveUnassignedEntitlements(1L)
		).thenReturn(
			Arrays.asList(
				_toActivationKeyEntitlement(
					1L, true, "DXP", "free", "PRDCT-DXP"),
				_toActivationKeyEntitlement(
					2L, true, "DXP", "free", "PRDCT-DXP"))
		);

		LicenseKeyService licenseKeyService = Mockito.mock(
			LicenseKeyService.class);

		Mockito.when(
			licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.any(ActivationKeyScope.class), Mockito.anyList(),
				Mockito.anyCollection())
		).thenCallRealMethod();

		Mockito.when(
			licenseKeyService.getLicenseKeysByActivationKeyId(9L)
		).thenReturn(
			Collections.singletonList(
				new LicenseKey(
					new JSONObject(
					).put(
						"entitlementId", 2L
					).put(
						"id", 5L
					)))
		);

		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Collections.singletonList(LicenseKeyType.FREE)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_activationKeyService",
			activationKeyService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceProductService",
			commerceProductService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceSkuService",
			commerceSkuService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_productVersionService",
			Mockito.mock(ProductVersionService.class));

		JSONObject generateFormJSONObject =
			licenseKeyGenerateFormService.getGenerateForm(
				false, account, true, null);

		JSONObject keyTypeJSONObject = generateFormJSONObject.getJSONArray(
			"products"
		).getJSONObject(
			0
		).getJSONArray(
			"keyTypes"
		).getJSONObject(
			0
		);

		Assertions.assertTrue(keyTypeJSONObject.getBoolean("unlimited"));

		Assertions.assertEquals(
			2L,
			_getKeyTypeEntitlementId(
				licenseKeyGenerateFormService.getGenerateForm(
					false, account, true, "ACTVK-2")));
	}

	@Test
	public void testGetGenerateFormForAccountWithoutTrials() throws Exception {
		Account account = new Account();

		account.setId(1L);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getActiveEntitlements(
				Mockito.any(ActivationKeyScope.class))
		).thenCallRealMethod();

		ProductVersionService productVersionService = Mockito.mock(
			ProductVersionService.class);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_productVersionService",
			productVersionService);

		JSONObject jsonObject = licenseKeyGenerateFormService.getGenerateForm(
			false, account, true);

		Assertions.assertTrue(
			jsonObject.getJSONArray(
				"bundleProducts"
			).isEmpty());
		Assertions.assertTrue(
			jsonObject.getJSONArray(
				"products"
			).isEmpty());

		Mockito.verify(
			entitlementService
		).getActiveSelfServiceTrialEntitlements(
			1L
		);

		Mockito.verifyNoInteractions(productVersionService);
	}

	@Test
	public void testGetInstanceSizeReadsTheEntitlementName() {
		Assertions.assertEquals(
			3,
			LicenseKeyGenerateFormService.getInstanceSize(
				_toEntitlement(1L, "liferay-self-hosted-prod-sizing-3")));
		Assertions.assertEquals(
			7,
			LicenseKeyGenerateFormService.getInstanceSize(
				_toEntitlement(1L, "Liferay Self-Hosted Flex Sizing 7")));
		Assertions.assertEquals(
			1,
			LicenseKeyGenerateFormService.getInstanceSize(
				_toEntitlement(1L, "liferay-self-hosted-developer")));
	}

	@Test
	public void testGetKeyTypesGivesAnAppLicenseTheLicenseTypeOfItsKeyType() {
		LicenseEntryService licenseEntryService = Mockito.mock(
			LicenseEntryService.class);

		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Arrays.asList(
				LicenseKeyType.DEVELOPER, LicenseKeyType.NON_PRODUCTION,
				LicenseKeyType.PRODUCTION, LicenseKeyType.UAT)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseEntryService",
			licenseEntryService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", true, true,
			true, true, false, Collections.emptyMap(), "DSR",
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				"DSR",
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					"developer",
					Collections.singletonList(
						_toEntitlement(1L, "digital-sales-room-developer"))
				).put(
					"non-production",
					Collections.singletonList(
						_toEntitlement(2L, "digital-sales-room-non-production"))
				).put(
					"production",
					Collections.singletonList(
						_toEntitlement(3L, "digital-sales-room-production"))
				).put(
					"uat",
					Collections.singletonList(
						_toEntitlement(4L, "digital-sales-room-uat"))
				).build()
			).build(),
			Collections.singletonList(
				_toProductVersion("2026.Q1", "DXP 2026.Q1")),
			true, false);

		Map<String, String> licenseEntryTypes = new HashMap<>();

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject keyTypeJSONObject = jsonArray.getJSONObject(i);

			licenseEntryTypes.put(
				keyTypeJSONObject.getString("key"),
				keyTypeJSONObject.getString("licenseEntryType"));
		}

		Assertions.assertEquals(
			HashMapBuilder.put(
				"developer", "developer"
			).put(
				"non-production", "production"
			).put(
				"production", "production"
			).build(),
			licenseEntryTypes);

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject keyTypeJSONObject = jsonArray.getJSONObject(i);

			if (!Objects.equals(
					keyTypeJSONObject.getString("licenseEntryType"),
					"production")) {

				continue;
			}

			JSONObject subscriptionJSONObject = keyTypeJSONObject.getJSONArray(
				"subscriptions"
			).getJSONObject(
				0
			);

			Instant licenseKeyExpirationInstant = Instant.parse(
				subscriptionJSONObject.getString("licenseKeyExpirationDate"));

			Assertions.assertTrue(
				licenseKeyExpirationInstant.isAfter(
					Instant.parse("2100-01-01T00:00:00Z")));
		}

		Mockito.verifyNoInteractions(licenseEntryService);
	}

	@Test
	public void testGetKeyTypesGivesComplimentaryTheComplimentaryDuration() {
		Entitlement entitlement = new Entitlement(
			new JSONObject(
			).put(
				"entitlementDefinitionToEntitlement",
				new JSONObject(
				).put(
					"id", 1L
				).put(
					"licenseKeyDurationDays", 365
				)
			).put(
				"id", 1L
			).put(
				"maxQuantity", 1.0
			));

		JSONArray jsonArray = _getComplimentaryKeyTypesJSONArray(
			true, false, entitlement, "DXP", "production");

		Assertions.assertEquals(
			30,
			jsonArray.getJSONObject(
				0
			).getJSONArray(
				"subscriptions"
			).getJSONObject(
				0
			).getInt(
				"licenseKeyDurationDays"
			));
	}

	@Test
	public void testGetKeyTypesKeepsASpentKeyType() {
		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Collections.singletonList(LicenseKeyType.PRODUCTION)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		Entitlement entitlement = _toEntitlement(5.0);

		Map<String, Map<String, List<Entitlement>>> licenseKeyTypeEntitlements =
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				"DXP",
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					"production", Collections.singletonList(entitlement)
				).build()
			).build();

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", false, true,
			false, false, false,
			HashMapBuilder.put(
				entitlement.getEntitlementId(), 5
			).build(),
			"DXP", licenseKeyTypeEntitlements, Collections.emptyList(), true,
			false);

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals("production", jsonObject.getString("key"));

		JSONArray subscriptionsJSONArray = jsonObject.getJSONArray(
			"subscriptions");

		JSONObject subscriptionJSONObject =
			subscriptionsJSONArray.getJSONObject(0);

		Assertions.assertEquals(
			0, subscriptionJSONObject.getInt("availableCount"));
		Assertions.assertEquals(5, subscriptionJSONObject.getInt("totalCount"));
	}

	@Test
	public void testGetKeyTypesListsEachEntitlementOfEveryKeyType() {
		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Arrays.asList(
				LicenseKeyType.PRODUCTION, LicenseKeyType.NON_PRODUCTION,
				LicenseKeyType.BACKUP)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", false, true,
			false, false, false, Collections.emptyMap(), "DXP",
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				"DXP",
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					"backup",
					Arrays.asList(
						_toEntitlement(
							5L, 2.0, "liferay-self-hosted-backup-sizing-1"),
						_toEntitlement(
							6L, 1.0, "liferay-self-hosted-backup-sizing-1"))
				).put(
					"non-production",
					Arrays.asList(
						_toEntitlement(
							3L, 3.0, "liferay-self-hosted-non-prod-sizing-1"),
						_toEntitlement(
							4L, 2.0, "liferay-self-hosted-non-prod-sizing-1"))
				).put(
					"production",
					Arrays.asList(
						_toEntitlement(
							1L, 2.0, "liferay-self-hosted-prod-sizing-1"),
						_toEntitlement(
							2L, 3.0, "liferay-self-hosted-prod-sizing-1"))
				).build()
			).build(),
			Collections.emptyList(), true, false);

		Assertions.assertEquals(3, jsonArray.length());

		Map<String, Integer> expectedTotalCounts = HashMapBuilder.put(
			"backup", 3
		).put(
			"non-production", 5
		).put(
			"production", 5
		).build();

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject keyTypeJSONObject = jsonArray.getJSONObject(i);

			JSONArray subscriptionsJSONArray = keyTypeJSONObject.getJSONArray(
				"subscriptions");

			Assertions.assertEquals(2, subscriptionsJSONArray.length());

			int totalCount = 0;

			for (int j = 0; j < subscriptionsJSONArray.length(); j++) {
				JSONObject subscriptionJSONObject =
					subscriptionsJSONArray.getJSONObject(j);

				Assertions.assertEquals(
					subscriptionJSONObject.getInt("totalCount"),
					subscriptionJSONObject.getInt("availableCount"));

				totalCount += subscriptionJSONObject.getInt("totalCount");
			}

			Assertions.assertEquals(
				expectedTotalCounts.get(keyTypeJSONObject.getString("key")),
				totalCount);
		}
	}

	@Test
	public void testGetKeyTypesListsEachEntitlementOfTheKeyType() {
		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Collections.singletonList(LicenseKeyType.PRODUCTION)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", false, true,
			false, false, false, Collections.emptyMap(), "DXP",
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				"DXP",
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					"production",
					Arrays.asList(
						_toEntitlement(1L, "liferay-self-hosted-prod-sizing-1"),
						_toEntitlement(2L, "liferay-self-hosted-prod-sizing-3"))
				).build()
			).build(),
			Collections.emptyList(), true, false);

		Assertions.assertEquals(1, jsonArray.length());

		JSONArray subscriptionsJSONArray = jsonArray.getJSONObject(
			0
		).getJSONArray(
			"subscriptions"
		);

		Assertions.assertEquals(2, subscriptionsJSONArray.length());

		for (int i = 0; i < subscriptionsJSONArray.length(); i++) {
			JSONObject subscriptionJSONObject =
				subscriptionsJSONArray.getJSONObject(i);

			Assertions.assertEquals(
				i + 1, subscriptionJSONObject.getLong("entitlementId"));
			Assertions.assertEquals(
				(i * 2) + 1, subscriptionJSONObject.getInt("instanceSize"));
		}
	}

	@Test
	public void testGetKeyTypesMarksOnlyATemporarySubscription() {
		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Collections.singletonList(LicenseKeyType.PRODUCTION)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", false, true,
			false, false, false, Collections.emptyMap(), "DXP",
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				"DXP",
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					"production",
					Arrays.asList(
						_toEntitlement(1L, "liferay-self-hosted-prod-sizing-1"),
						new Entitlement(
							new JSONObject(
							).put(
								"id", 2L
							).put(
								"name", "liferay-self-hosted-prod-sizing-1"
							).put(
								"orderType",
								CommerceOrderItemConstants.ORDER_TYPE_TEMPORARY
							)))
				).build()
			).build(),
			Collections.emptyList(), true, false);

		JSONArray subscriptionsJSONArray = jsonArray.getJSONObject(
			0
		).getJSONArray(
			"subscriptions"
		);

		Assertions.assertEquals(2, subscriptionsJSONArray.length());

		JSONObject subscriptionJSONObject =
			subscriptionsJSONArray.getJSONObject(0);

		Assertions.assertFalse(subscriptionJSONObject.has("temporary"));

		JSONObject temporarySubscriptionJSONObject =
			subscriptionsJSONArray.getJSONObject(1);

		Assertions.assertTrue(
			temporarySubscriptionJSONObject.getBoolean("temporary"));
	}

	@Test
	public void testGetKeyTypesOffersComplimentaryForADXPProductionEntitlement() {
		JSONArray jsonArray = _getComplimentaryKeyTypesJSONArray(
			true, false, "DXP", "production");

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject keyTypeJSONObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			"complimentary", keyTypeJSONObject.getString("key"));

		JSONObject subscriptionJSONObject = keyTypeJSONObject.getJSONArray(
			"subscriptions"
		).getJSONObject(
			0
		);

		Assertions.assertEquals(
			1, subscriptionJSONObject.getInt("availableCount"));
		Assertions.assertEquals(
			"2027-01-01T00:00:00Z",
			subscriptionJSONObject.getString("endDate"));
		Assertions.assertEquals(
			30, subscriptionJSONObject.getInt("licenseKeyDurationDays"));
		Assertions.assertFalse(
			subscriptionJSONObject.has("licenseKeyExpirationDate"));
		Assertions.assertEquals(1, subscriptionJSONObject.getInt("totalCount"));
	}

	@Test
	public void testGetKeyTypesOffersComplimentaryForAPortalProductionEntitlement() {
		JSONArray jsonArray = _getComplimentaryKeyTypesJSONArray(
			true, false, "Portal", "production");

		Assertions.assertEquals(1, jsonArray.length());
	}

	@Test
	public void testGetKeyTypesOffersVirtualClusterOnlyToAnAdministrator() {
		JSONArray jsonArray = _getVirtualClusterKeyTypesJSONArray(true);

		Assertions.assertEquals(2, jsonArray.length());

		JSONObject productionJSONObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			"production", productionJSONObject.getString("key"));
		Assertions.assertTrue(
			productionJSONObject.getBoolean("virtualCluster"));

		JSONObject developerJSONObject = jsonArray.getJSONObject(1);

		Assertions.assertEquals(
			"developer", developerJSONObject.getString("key"));
		Assertions.assertFalse(
			developerJSONObject.getBoolean("virtualCluster"));

		jsonArray = _getVirtualClusterKeyTypesJSONArray(false);

		for (int i = 0; i < jsonArray.length(); i++) {
			Assertions.assertFalse(
				jsonArray.getJSONObject(
					i
				).getBoolean(
					"virtualCluster"
				));
		}
	}

	@Test
	public void testGetKeyTypesSkipsComplimentaryForATemporaryEntitlement() {
		JSONArray jsonArray = _getComplimentaryKeyTypesJSONArray(
			true, false,
			new Entitlement(
				new JSONObject(
				).put(
					"endDate", "2027-01-01T00:00:00Z"
				).put(
					"id", 1L
				).put(
					"maxQuantity", 1.0
				).put(
					"orderType", CommerceOrderItemConstants.ORDER_TYPE_TEMPORARY
				).put(
					"startDate", "2026-01-01T00:00:00Z"
				)),
			"DXP", "production");

		Assertions.assertEquals(0, jsonArray.length());
	}

	@Test
	public void testGetKeyTypesSkipsComplimentaryForAnAppLicense() {
		JSONArray jsonArray = _getComplimentaryKeyTypesJSONArray(
			true, true, "DXP", "production");

		Assertions.assertEquals(0, jsonArray.length());
	}

	@Test
	public void testGetKeyTypesSkipsComplimentaryForCloudNative() {
		JSONArray jsonArray = _getComplimentaryKeyTypesJSONArray(
			true, false, "Cloud Native", "production");

		Assertions.assertEquals(0, jsonArray.length());
	}

	@Test
	public void testGetKeyTypesSkipsComplimentaryWhenNotAllowed() {
		JSONArray jsonArray = _getComplimentaryKeyTypesJSONArray(
			false, false, "DXP", "production");

		Assertions.assertEquals(0, jsonArray.length());
	}

	@Test
	public void testGetKeyTypesSkipsComplimentaryWithoutAProductionEntitlement() {
		Assertions.assertEquals(
			0,
			_getComplimentaryKeyTypesJSONArray(
				true, false, "DXP", "complimentary"
			).length());
		Assertions.assertEquals(
			0,
			_getComplimentaryKeyTypesJSONArray(
				true, false, "DXP", "non-production"
			).length());
	}

	@Test
	public void testGetKeyTypesWithoutSelfProvisioning() {
		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Arrays.asList(
				LicenseKeyType.PRODUCTION, LicenseKeyType.DEVELOPER,
				LicenseKeyType.DEVELOPER_CLUSTER)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", false, true,
			false, false, false, Collections.emptyMap(), "DXP",
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				"DXP",
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					"developer", Collections.singletonList(_toEntitlement(5.0))
				).put(
					"developer-cluster",
					Collections.singletonList(_toEntitlement(5.0))
				).put(
					"production", Collections.singletonList(_toEntitlement(5.0))
				).build()
			).build(),
			Collections.emptyList(), false, false);

		Assertions.assertEquals(2, jsonArray.length());
		Assertions.assertEquals(
			"developer",
			jsonArray.getJSONObject(
				0
			).getString(
				"key"
			));
		Assertions.assertEquals(
			"developer-cluster",
			jsonArray.getJSONObject(
				1
			).getString(
				"key"
			));
	}

	@Test
	public void testGetLicenseKeyCountsCountsTheKeysAsTheQuotaCountsThem()
		throws Exception {

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			project.getExternalReferenceCode()
		).thenReturn(
			"PRJCT-1"
		);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getUnexpiredEntitlements("PRJCT-1")
		).thenReturn(
			Arrays.asList(
				new Entitlement(
					new JSONObject(
					).put(
						"endDate", "2099-12-31T00:00:00Z"
					).put(
						"id", 10L
					).put(
						"maxQuantity", 3D
					).put(
						"quantity", 5D
					).put(
						"r_entitlementDefinitionToEntitlement_c_" +
							"entitlementDefinitionId",
						5L
					).put(
						"startDate", "2026-01-01T00:00:00Z"
					)))
		);

		LicenseKeyService licenseKeyService = Mockito.spy(
			new LicenseKeyService());

		Mockito.doReturn(
			Arrays.asList(
				_toLicenseKey(false, 0L, 10L, 1L),
				_toLicenseKey(true, 0L, 10L, 2L),
				_toLicenseKey(false, 5L, 0L, 3L),
				_toLicenseKey(false, 0L, 20L, 4L))
		).when(
			licenseKeyService
		).getAllProjectedItems(
			Mockito.eq("/o/c/licensekeys"), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);

		JSONObject jsonObject =
			licenseKeyGenerateFormService.getLicenseKeyCounts(project);

		JSONObject activeEntitlementJSONObject = jsonObject.getJSONObject("10");

		Assertions.assertEquals(
			3, activeEntitlementJSONObject.getInt("totalCount"));
		Assertions.assertEquals(
			2, activeEntitlementJSONObject.getInt("usedCount"));

		JSONObject endedEntitlementJSONObject = jsonObject.getJSONObject("20");

		Assertions.assertFalse(endedEntitlementJSONObject.has("totalCount"));
		Assertions.assertEquals(
			1, endedEntitlementJSONObject.getInt("usedCount"));

		Assertions.assertEquals(2, jsonObject.length());
	}

	@Test
	public void testGetLicenseKeyCountsCountsThePermanentKeysOfAnEarlierTermAgainstAnUnstartedRenewal()
		throws Exception {

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			project.getExternalReferenceCode()
		).thenReturn(
			"PRJCT-1"
		);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getUnexpiredEntitlements("PRJCT-1")
		).thenReturn(
			Arrays.asList(
				new Entitlement(
					new JSONObject(
					).put(
						"endDate", "2098-12-31T00:00:00Z"
					).put(
						"id", 10L
					).put(
						"maxQuantity", 1D
					).put(
						"r_entitlementDefinitionToEntitlement_c_" +
							"entitlementDefinitionId",
						5L
					).put(
						"startDate", "2026-01-01T00:00:00Z"
					)),
				new Entitlement(
					new JSONObject(
					).put(
						"endDate", "2099-12-31T00:00:00Z"
					).put(
						"id", 20L
					).put(
						"maxQuantity", 1D
					).put(
						"r_entitlementDefinitionToEntitlement_c_" +
							"entitlementDefinitionId",
						5L
					).put(
						"startDate", "2099-01-01T00:00:00Z"
					)))
		);

		LicenseKeyService licenseKeyService = Mockito.spy(
			new LicenseKeyService());

		Mockito.doReturn(
			Arrays.asList(
				new LicenseKey(
					new JSONObject(
					).put(
						"active", true
					).put(
						"customExpirationDate", "2126-01-01T00:00:00Z"
					).put(
						"entitlementDefinitionId", 5L
					).put(
						"entitlementId", 10L
					).put(
						"id", 1L
					).put(
						"r_activationKeyToLicenseKey_c_activationKeyId", 1L
					).put(
						"startDate", "2026-01-01T00:00:00Z"
					)))
		).when(
			licenseKeyService
		).getAllProjectedItems(
			Mockito.eq("/o/c/licensekeys"), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);

		JSONObject jsonObject =
			licenseKeyGenerateFormService.getLicenseKeyCounts(project);

		JSONObject renewalEntitlementJSONObject = jsonObject.getJSONObject(
			"20");

		Assertions.assertEquals(
			1, renewalEntitlementJSONObject.getInt("totalCount"));
		Assertions.assertEquals(
			1, renewalEntitlementJSONObject.getInt("usedCount"));
	}

	@Test
	public void testGetLicenseKeyCountsForAccountCountsTheKeysThatNoProjectHolds()
		throws Exception {

		Account account = Mockito.mock(Account.class);

		Mockito.when(
			account.getId()
		).thenReturn(
			1L
		);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getActiveEntitlements(
				Mockito.any(ActivationKeyScope.class))
		).thenReturn(
			Arrays.asList(
				new Entitlement(
					new JSONObject(
					).put(
						"endDate", "2099-12-31T00:00:00Z"
					).put(
						"id", 10L
					).put(
						"maxQuantity", 3D
					).put(
						"startDate", "2026-01-01T00:00:00Z"
					)))
		);

		LicenseKeyService licenseKeyService = Mockito.mock(
			LicenseKeyService.class);

		Mockito.when(
			licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.any(ActivationKeyScope.class), Mockito.anyList(),
				Mockito.anyCollection())
		).thenCallRealMethod();

		Mockito.when(
			licenseKeyService.getActiveUnassignedLicenseKeyCounts(
				1L, Collections.emptyList())
		).thenReturn(
			HashMapBuilder.put(
				10L, 2
			).build()
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);

		JSONObject jsonObject =
			licenseKeyGenerateFormService.getLicenseKeyCounts(account);

		JSONObject entitlementJSONObject = jsonObject.getJSONObject("10");

		Assertions.assertEquals(3, entitlementJSONObject.getInt("totalCount"));
		Assertions.assertEquals(2, entitlementJSONObject.getInt("usedCount"));

		Mockito.verify(
			licenseKeyService, Mockito.never()
		).getActiveLicenseKeyCounts(
			Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString()
		);
	}

	@Test
	public void testGetLicenseKeyCountsSkipsTerminatedEntitlements()
		throws Exception {

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			project.getExternalReferenceCode()
		).thenReturn(
			"PRJCT-1"
		);

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getUnexpiredEntitlements("PRJCT-1")
		).thenReturn(
			Arrays.asList(
				new Entitlement(
					new JSONObject(
					).put(
						"endDate", "2098-12-31T00:00:00Z"
					).put(
						"id", 10L
					).put(
						"maxQuantity", 1D
					).put(
						"r_entitlementDefinitionToEntitlement_c_" +
							"entitlementDefinitionId",
						5L
					).put(
						"startDate", "2026-01-01T00:00:00Z"
					)),
				new Entitlement(
					new JSONObject(
					).put(
						"endDate", "2099-06-30T00:00:00Z"
					).put(
						"id", 20L
					).put(
						"maxQuantity", 1D
					).put(
						"r_entitlementDefinitionToEntitlement_c_" +
							"entitlementDefinitionId",
						5L
					).put(
						"startDate", "2026-01-01T00:00:00Z"
					).put(
						"terminationStatus",
						EntitlementConstants.TERMINATION_STATUS_TERMINATED
					)))
		);

		LicenseKeyService licenseKeyService = Mockito.spy(
			new LicenseKeyService());

		Mockito.doReturn(
			Arrays.asList(_toLicenseKey(false, 5L, 0L, 1L))
		).when(
			licenseKeyService
		).getAllProjectedItems(
			Mockito.eq("/o/c/licensekeys"), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);

		JSONObject jsonObject =
			licenseKeyGenerateFormService.getLicenseKeyCounts(project);

		JSONObject entitlementJSONObject = jsonObject.getJSONObject("10");

		Assertions.assertEquals(1, entitlementJSONObject.getInt("usedCount"));

		Assertions.assertFalse(jsonObject.has("20"));
	}

	@Test
	public void testGetLicenseKeyDurationDaysFallsBackToTheDefinition() {
		Assertions.assertEquals(
			30,
			LicenseKeyGenerateFormService.getLicenseKeyDurationDays(
				_toLicenseKeyDurationDaysEntitlement(30, 0)));
	}

	@Test
	public void testGetLicenseKeyDurationDaysPrefersTheEntitlementValue() {
		Assertions.assertEquals(
			90,
			LicenseKeyGenerateFormService.getLicenseKeyDurationDays(
				_toLicenseKeyDurationDaysEntitlement(30, 90)));
	}

	@Test
	public void testGetLicenseKeyExpirationInstantEndsCloudNativeKeysWithTheGracePeriod() {
		Assertions.assertEquals(
			Instant.parse("2027-01-31T00:00:00Z"),
			LicenseKeyGenerateFormService.getLicenseKeyExpirationInstant(
				true,
				_toSubscriptionEntitlement(
					LicenseKeyGenerationConstants.
						LICENSE_KEY_FAMILY_CLOUD_NATIVE),
				LicenseConstants.TYPE_PRODUCTION));
	}

	@Test
	public void testGetLicenseKeyExpirationInstantEndsKeysWithTheGracePeriodWithoutPermanentLicenses() {
		Assertions.assertEquals(
			Instant.parse("2027-01-31T00:00:00Z"),
			LicenseKeyGenerateFormService.getLicenseKeyExpirationInstant(
				false,
				_toSubscriptionEntitlement(
					LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP),
				LicenseConstants.TYPE_PRODUCTION));
	}

	@Test
	public void testGetLicenseKeyExpirationInstantEndsTemporaryKeysWithTheEffectiveEndDate() {
		Assertions.assertEquals(
			Instant.parse("2027-01-01T00:00:00Z"),
			LicenseKeyGenerateFormService.getLicenseKeyExpirationInstant(
				true,
				new Entitlement(
					new JSONObject(
					).put(
						"effectiveEndDate", "2027-01-01T00:00:00Z"
					).put(
						"endDate", "2027-01-01T00:00:00Z"
					).put(
						"id", 1L
					).put(
						"licenseKeyFamily",
						LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP
					).put(
						"orderType",
						CommerceOrderItemConstants.ORDER_TYPE_TEMPORARY
					).put(
						"startDate", "2026-01-01T00:00:00Z"
					)),
				LicenseConstants.TYPE_PRODUCTION));
	}

	@Test
	public void testGetLicenseKeyExpirationInstantExtendsOtherKeysBeyondTheSubscription() {
		Assertions.assertEquals(
			Instant.parse("2027-06-30T00:00:00Z"),
			LicenseKeyGenerateFormService.getLicenseKeyExpirationInstant(
				true,
				_toSubscriptionEntitlement(
					LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP),
				LicenseConstants.TYPE_VIRTUAL_CLUSTER));
	}

	@Test
	public void testGetLicenseKeyExpirationInstantMakesProductionKeysPermanent() {
		Instant instant =
			LicenseKeyGenerateFormService.getLicenseKeyExpirationInstant(
				true,
				_toSubscriptionEntitlement(
					LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP),
				LicenseConstants.TYPE_PRODUCTION);

		Assertions.assertEquals(Instant.parse("2125-12-08T00:00:00Z"), instant);

		LicenseKey licenseKey = new LicenseKey(
			new JSONObject(
			).put(
				"customExpirationDate", instant.toString()
			).put(
				"id", 1L
			).put(
				"startDate", "2026-01-01T00:00:00Z"
			));

		Assertions.assertTrue(licenseKey.isPermanent());
	}

	@Test
	public void testGetLicensedVersionsKeepsVersionsWithLicenseEntries() {
		LicenseEntryService licenseEntryService = Mockito.mock(
			LicenseEntryService.class);

		Mockito.when(
			licenseEntryService.getLicenseEntriesByNameVersion(
				Mockito.anyString(), Mockito.anyString())
		).thenReturn(
			Collections.emptyList()
		);

		Mockito.when(
			licenseEntryService.getLicenseEntriesByNameVersion(
				"Search%", "2026.Q1")
		).thenReturn(
			Collections.singletonList(
				new LicenseEntry(
					"search", "Search Production", "production", "2026.Q1",
					"2026.Q1"))
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseEntryService",
			licenseEntryService);

		List<ProductVersion> productVersions = Arrays.asList(
			_toProductVersion("2026.Q1", "DXP 2026.Q1"),
			_toProductVersion("7.4", "DXP 7.4"));

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getLicensedVersionsJSONArray",
			"Search", productVersions);

		Assertions.assertEquals(
			Collections.singletonList("2026.Q1"), jsonArray.toList());

		jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getLicensedVersionsJSONArray",
			"Workspace", productVersions);

		Assertions.assertTrue(jsonArray.isEmpty());
	}

	@Test
	public void testGetPortalProductVersionsIsEmptyWhenTheServiceFails()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService();

		ProductVersionService productVersionService =
			(ProductVersionService)ReflectionTestUtils.getField(
				licenseKeyGenerateFormService, "_productVersionService");

		Mockito.when(
			productVersionService.getPortalProductVersions()
		).thenThrow(
			new RuntimeException()
		);

		List<ProductVersion> productVersions = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getPortalProductVersions",
			Arrays.asList(
				_toEntitledProduct(
					LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP),
				_toEntitledProduct(
					LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_PORTAL)));

		Assertions.assertTrue(productVersions.isEmpty());
	}

	@Test
	public void testGetPortalProductVersionsSkipsTheServiceWithoutPortal()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService();

		ProductVersionService productVersionService =
			(ProductVersionService)ReflectionTestUtils.getField(
				licenseKeyGenerateFormService, "_productVersionService");

		List<ProductVersion> productVersions = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getPortalProductVersions",
			Collections.singletonList(
				_toEntitledProduct(
					LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP)));

		Assertions.assertTrue(productVersions.isEmpty());

		Mockito.verify(
			productVersionService, Mockito.never()
		).getPortalProductVersions();
	}

	@Test
	public void testGetPortalProductVersionsUsesTheService() throws Exception {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService();

		ProductVersionService productVersionService =
			(ProductVersionService)ReflectionTestUtils.getField(
				licenseKeyGenerateFormService, "_productVersionService");

		List<ProductVersion> portalProductVersions = _toPortalProductVersions();

		Mockito.when(
			productVersionService.getPortalProductVersions()
		).thenReturn(
			portalProductVersions
		);

		Assertions.assertSame(
			portalProductVersions,
			ReflectionTestUtils.invokeMethod(
				licenseKeyGenerateFormService, "_getPortalProductVersions",
				Collections.singletonList(
					_toEntitledProduct(
						LicenseKeyGenerationConstants.
							LICENSE_KEY_FAMILY_PORTAL))));
	}

	@Test
	public void testGetProductIdIsAppEntryUuidForAddOn() {
		Assertions.assertEquals(
			"cmp-app-entry-uuid",
			LicenseKeyGenerateFormService.getProductId(
				_toActivationKeyEntitlement(1L, true, "CMP", null, null),
				_toProduct("PRDCT-CONTENT-MARKETING", "cmp-app-entry-uuid")));
	}

	@Test
	public void testGetProductIdIsPortalForAddOnWithoutAppEntryUuid() {
		Assertions.assertEquals(
			LicenseConstants.PRODUCT_ID_PORTAL,
			LicenseKeyGenerateFormService.getProductId(
				_toActivationKeyEntitlement(1L, true, "CMP", null, null),
				_toProduct(1L, "PRDCT-CONTENT-MARKETING")));
	}

	@Test
	public void testGetProductIdIsPortalForLeadingProduct() {
		Assertions.assertEquals(
			LicenseConstants.PRODUCT_ID_PORTAL,
			LicenseKeyGenerateFormService.getProductId(
				_toActivationKeyEntitlement(1L, true, "DXP", null, null),
				_toProduct("PRDCT-DXP", "cmp-app-entry-uuid")));
	}

	@Test
	public void testGetProductVersionsOfDXPKeepsTheDXPVersions() {
		List<ProductVersion> productVersions = Arrays.asList(
			_toProductVersion("2026.Q1", "DXP 2026.Q1"),
			_toProductVersion("7.4", "DXP 7.4"));

		Assertions.assertSame(
			productVersions,
			ReflectionTestUtils.invokeMethod(
				new LicenseKeyGenerateFormService(), "_getProductVersions",
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP,
				_toPortalProductVersions(), productVersions));
	}

	@Test
	public void testGetProductVersionsOfPortalUsesThePortalVersions() {
		List<ProductVersion> portalProductVersions = _toPortalProductVersions();

		Assertions.assertSame(
			portalProductVersions,
			ReflectionTestUtils.invokeMethod(
				new LicenseKeyGenerateFormService(), "_getProductVersions",
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_PORTAL,
				portalProductVersions,
				Arrays.asList(
					_toProductVersion("2026.Q1", "DXP 2026.Q1"),
					_toProductVersion("7.4", "DXP 7.4"))));
	}

	@Test
	public void testGetSummaryCarriesOnlyWhatTheListReads() throws Exception {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toSummaryLicenseKeyGenerateFormService();

		Project project = Mockito.mock(Project.class);

		Mockito.doReturn(
			_toGenerateFormJSONObject(
				_toProductJSONObject(
					"Cloud Native",
					_toKeyTypeJSONObject(
						"production", 3, "2026-12-31T00:00:00Z",
						"2026-01-01T00:00:00Z")),
				_toProductJSONObject(
					"DXP", _toKeyTypeJSONObject("production", 0, null, null)))
		).when(
			licenseKeyGenerateFormService
		).getGenerateForm(
			false, project, true, null
		);

		JSONObject jsonObject = licenseKeyGenerateFormService.getSummary(
			false, project, true);

		Assertions.assertTrue(jsonObject.getBoolean("generatable"));
		Assertions.assertTrue(jsonObject.getBoolean("provisionable"));

		JSONArray jsonArray = jsonObject.getJSONArray("cloudNativeKeyTypes");

		Assertions.assertEquals(1, jsonArray.length());
		Assertions.assertEquals(
			"production",
			jsonArray.getJSONObject(
				0
			).getString(
				"key"
			));

		Assertions.assertFalse(jsonObject.has("products"));
		Assertions.assertFalse(jsonObject.has("bundleProducts"));

		Assertions.assertEquals(
			Arrays.asList("enterprise", "oem"),
			jsonObject.getJSONArray(
				"restrictedKeyTypes"
			).toList());
	}

	@Test
	public void testGetSummaryRestrictsNoKeyTypeForAnAdmin() throws Exception {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toSummaryLicenseKeyGenerateFormService();

		Project project = Mockito.mock(Project.class);

		Mockito.doReturn(
			_toGenerateFormJSONObject(
				_toProductJSONObject(
					"DXP", _toKeyTypeJSONObject("oem", 1, null, null)))
		).when(
			licenseKeyGenerateFormService
		).getGenerateForm(
			true, project, true, null
		);

		JSONObject jsonObject = licenseKeyGenerateFormService.getSummary(
			true, project, true);

		Assertions.assertTrue(
			jsonObject.getJSONArray(
				"restrictedKeyTypes"
			).isEmpty());
	}

	@Test
	public void testGetSummaryWithoutSelfProvisioningCountsOnlyDeveloperKeys()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toSummaryLicenseKeyGenerateFormService();

		Project project = Mockito.mock(Project.class);

		Mockito.doReturn(
			_toGenerateFormJSONObject(
				_toProductJSONObject(
					"Cloud Native",
					_toKeyTypeJSONObject(
						"production", 3, "2026-12-31T00:00:00Z",
						"2026-01-01T00:00:00Z")))
		).when(
			licenseKeyGenerateFormService
		).getGenerateForm(
			false, project, true, null
		);

		JSONObject jsonObject = licenseKeyGenerateFormService.getSummary(
			false, project, false);

		Assertions.assertFalse(jsonObject.getBoolean("generatable"));
		Assertions.assertFalse(jsonObject.getBoolean("provisionable"));

		JSONArray jsonArray = jsonObject.getJSONArray("cloudNativeKeyTypes");

		Assertions.assertEquals(1, jsonArray.length());
	}

	@Test
	public void testGetSummaryWithoutSelfProvisioningSkipsAnUnlimitedFreeKey()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toSummaryLicenseKeyGenerateFormService();

		Project project = Mockito.mock(Project.class);

		Mockito.doReturn(
			_toGenerateFormJSONObject(
				_toProductJSONObject(
					"DXP",
					_toKeyTypeJSONObject(
						"free", 0, "2026-12-31T00:00:00Z",
						"2026-01-01T00:00:00Z"
					).put(
						"unlimited", true
					)))
		).when(
			licenseKeyGenerateFormService
		).getGenerateForm(
			false, project, true, null
		);

		Assertions.assertFalse(
			licenseKeyGenerateFormService.getSummary(
				false, project, false
			).getBoolean(
				"generatable"
			));
		Assertions.assertTrue(
			licenseKeyGenerateFormService.getSummary(
				false, project, true
			).getBoolean(
				"generatable"
			));
	}

	@Test
	public void testGetTotalCountRoundsDown() {
		Assertions.assertEquals(
			3,
			LicenseKeyGenerateFormService.getTotalCount(_toEntitlement(3.7)));
	}

	@Test
	public void testGetTotalCountWithoutMaxQuantity() {
		Assertions.assertEquals(
			0,
			LicenseKeyGenerateFormService.getTotalCount(_toEntitlement(null)));
	}

	@Test
	public void testIsAllowComplimentary() throws Exception {
		ProjectService projectService = Mockito.mock(ProjectService.class);

		Mockito.when(
			projectService.getProject("PRJCT-1")
		).thenReturn(
			new Project(
				new JSONObject(
				).put(
					"allowComplimentary", true
				))
		);

		Mockito.when(
			projectService.getProject("PRJCT-2")
		).thenReturn(
			new Project(new JSONObject())
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_projectService", projectService);

		Assertions.assertTrue(
			licenseKeyGenerateFormService.isAllowComplimentary("PRJCT-1"));
		Assertions.assertFalse(
			licenseKeyGenerateFormService.isAllowComplimentary("PRJCT-2"));
	}

	@Test
	public void testIsAllowPermanentLicenses() throws Exception {
		ProjectService projectService = Mockito.mock(ProjectService.class);

		Mockito.when(
			projectService.getProject("PRJCT-1")
		).thenReturn(
			new Project(
				new JSONObject(
				).put(
					"allowPermanentLicenses", true
				))
		);

		Mockito.when(
			projectService.getProject("PRJCT-2")
		).thenReturn(
			new Project(new JSONObject())
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_projectService", projectService);

		Assertions.assertTrue(
			licenseKeyGenerateFormService.isAllowPermanentLicenses("PRJCT-1"));
		Assertions.assertFalse(
			licenseKeyGenerateFormService.isAllowPermanentLicenses("PRJCT-2"));
	}

	@Test
	public void testIsGeneratableWithAnAvailableSubscription() {
		Assertions.assertTrue(
			_isGeneratable(
				true,
				_toProductJSONObject(
					"DXP", _toKeyTypeJSONObject("production", 0, null, null),
					_toKeyTypeJSONObject("developer", 2, null, null))));
	}

	@Test
	public void testIsGeneratableWithAnUnlimitedKeyType() {
		Assertions.assertTrue(
			_isGeneratable(
				false,
				_toProductJSONObject(
					"DXP",
					_toKeyTypeJSONObject(
						"developer", 0, null, null
					).put(
						"unlimited", true
					))));
		Assertions.assertTrue(
			_isGeneratable(
				true,
				_toProductJSONObject(
					"DXP", _toKeyTypeJSONObject("production", 0, null, null),
					_toKeyTypeJSONObject(
						"developer-cluster", 0, null, null
					).put(
						"unlimited", true
					))));
	}

	@Test
	public void testIsGeneratableWithEveryDeveloperSubscriptionSpent() {
		Assertions.assertFalse(
			_isGeneratable(
				false,
				_toProductJSONObject(
					"DXP",
					_toKeyTypeJSONObject(
						"developer", 0, null, null
					).put(
						"unlimited", false
					))));
	}

	@Test
	public void testIsGeneratableWithEverySubscriptionSpent() {
		Assertions.assertFalse(
			_isGeneratable(
				true,
				_toProductJSONObject(
					"DXP", _toKeyTypeJSONObject("production", 0, null, null))));
	}

	@Test
	public void testIsGeneratableWithoutProducts() {
		Assertions.assertFalse(_isGeneratable(true));
	}

	@Test
	public void testIsGeneratableWithoutSelfProvisioning() {
		Assertions.assertFalse(
			_isGeneratable(
				false,
				_toProductJSONObject(
					"DXP", _toKeyTypeJSONObject("production", 2, null, null))));
		Assertions.assertTrue(
			_isGeneratable(
				false,
				_toProductJSONObject(
					"DXP", _toKeyTypeJSONObject("production", 2, null, null),
					_toKeyTypeJSONObject("developer", 2, null, null))));
	}

	@Test
	public void testIsLeadingLicenseKeyFamily() {
		Assertions.assertFalse(
			LicenseKeyGenerateFormService.isLeadingLicenseKeyFamily(null));
		Assertions.assertTrue(
			LicenseKeyGenerateFormService.isLeadingLicenseKeyFamily(
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP));
	}

	@Test
	public void testIsLicensedForVersionBeforeTheMinimumVersion()
		throws Exception {

		LicenseEntryService licenseEntryService = Mockito.mock(
			LicenseEntryService.class);

		Mockito.when(
			licenseEntryService.getLicenseEntriesByNameVersion(
				Mockito.anyString(), Mockito.anyString())
		).thenReturn(
			Collections.emptyList()
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				_toProductVersion("2026.Q3", "DXP 2026.Q3"),
				_toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("7.4", "DXP 7.4"));

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseEntryService",
			licenseEntryService);

		for (String licenseKeyFamily : Arrays.asList("CMP", "DSR")) {
			Assertions.assertFalse(
				licenseKeyGenerateFormService.isLicensedForVersion(
					licenseKeyFamily, "2026.Q3", null));
			Assertions.assertFalse(
				licenseKeyGenerateFormService.isLicensedForVersion(
					licenseKeyFamily, "2026.Q3", "7.4"));
			Assertions.assertFalse(
				licenseKeyGenerateFormService.isLicensedForVersion(
					licenseKeyFamily, "2026.Q3", "2026.Q2"));
			Assertions.assertTrue(
				licenseKeyGenerateFormService.isLicensedForVersion(
					licenseKeyFamily, "2026.Q3", "2026.Q3"));
			Assertions.assertTrue(
				licenseKeyGenerateFormService.isLicensedForVersion(
					licenseKeyFamily, null, "2026.Q2"));
		}

		Assertions.assertTrue(
			licenseKeyGenerateFormService.isLicensedForVersion(
				"Search", null, "2026.Q2"));
	}

	@Test
	public void testIsLicensedForVersionWithAnUnsupportedVersion()
		throws Exception {

		LicenseEntryService licenseEntryService = Mockito.mock(
			LicenseEntryService.class);

		Mockito.when(
			licenseEntryService.getLicenseEntriesByNameVersion(
				Mockito.anyString(), Mockito.anyString())
		).thenReturn(
			Collections.singletonList(
				new LicenseEntry(
					"portal", "DXP Production", "production", "7.4", "2026.Q3"))
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				_toProductVersion("2025.Q2", false, "DXP 2025.Q2"),
				_toProductVersion("2026.Q3", "DXP 2026.Q3"));

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseEntryService",
			licenseEntryService);

		Assertions.assertTrue(
			licenseKeyGenerateFormService.isLicensedForVersion(
				"DXP", null, "2025.Q2"));
	}

	@Test
	public void testSetUnlimitedOnlyForDeveloperKeysOfAProject() {
		JSONArray jsonArray = new JSONArray(
		).put(
			_toKeyTypeJSONObject("developer", 0, null, null)
		).put(
			_toKeyTypeJSONObject("developer-cluster", 0, null, null)
		).put(
			_toKeyTypeJSONObject("production", 0, null, null)
		);

		ReflectionTestUtils.invokeMethod(
			new LicenseKeyGenerateFormService(), "_setUnlimited", jsonArray,
			true);

		Assertions.assertTrue(
			jsonArray.getJSONObject(
				0
			).getBoolean(
				"unlimited"
			));
		Assertions.assertTrue(
			jsonArray.getJSONObject(
				1
			).getBoolean(
				"unlimited"
			));
		Assertions.assertFalse(
			jsonArray.getJSONObject(
				2
			).getBoolean(
				"unlimited"
			));

		ReflectionTestUtils.invokeMethod(
			new LicenseKeyGenerateFormService(), "_setUnlimited", jsonArray,
			false);

		for (int i = 0; i < jsonArray.length(); i++) {
			Assertions.assertFalse(
				jsonArray.getJSONObject(
					i
				).getBoolean(
					"unlimited"
				));
		}
	}

	@Test
	public void testToCloudNativeDeveloperVersionsKeepsTheCurrentYearAnd74() {
		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			new LicenseKeyGenerateFormService(),
			"_toCloudNativeDeveloperVersionsJSONArray",
			Arrays.asList(
				_toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("2026.Q1", "DXP 2026.Q1"),
				_toProductVersion("2025.Q4", "DXP 2025.Q4"),
				_toProductVersion("7.4", "DXP 7.4"),
				_toProductVersion("7.3", "DXP 7.3")),
			Year.of(2026));

		Assertions.assertEquals(
			Arrays.asList("2026.Q2", "2026.Q1", "7.4"), jsonArray.toList());
	}

	@Test
	public void testToCloudNativeDeveloperVersionsSkipsUnsupportedVersions() {
		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			new LicenseKeyGenerateFormService(),
			"_toCloudNativeDeveloperVersionsJSONArray",
			Arrays.asList(
				_toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("2026.Q1", false, "DXP 2026.Q1"),
				_toProductVersion("7.4", "DXP 7.4")),
			Year.of(2026));

		Assertions.assertEquals(
			Arrays.asList("2026.Q2", "7.4"), jsonArray.toList());
	}

	@Test
	public void testToComparableVersionWithBlankProductVersion() {
		Assertions.assertEquals(
			"", LicenseKeyGenerateFormService.toComparableVersion(null));
		Assertions.assertEquals(
			"", LicenseKeyGenerateFormService.toComparableVersion(""));
	}

	@Test
	public void testToComparableVersionWithLongTermSupport() {
		Assertions.assertEquals(
			"2026.Q1",
			LicenseKeyGenerateFormService.toComparableVersion(
				"DXP 2026.Q1 LTS"));
	}

	@Test
	public void testToComparableVersionWithProductFamily() {
		Assertions.assertEquals(
			"7.4",
			LicenseKeyGenerateFormService.toComparableVersion("DXP 7.4"));
	}

	@Test
	public void testToComparableVersionWithoutFamily() {
		Assertions.assertEquals(
			"7.4", LicenseKeyGenerateFormService.toComparableVersion("7.4"));
	}

	@Test
	public void testToComparableVersionWithoutNumber() {
		Assertions.assertEquals(
			"DXP Latest",
			LicenseKeyGenerateFormService.toComparableVersion("DXP Latest"));
	}

	@Test
	public void testToDeveloperVersionsKeepsTheLatestTwoAnd70To74()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				_toProductVersion("7.0", false, "DXP 7.0"),
				_toProductVersion("7.4", "DXP 7.4"),
				_toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("7.2", false, "DXP 7.2"),
				_toProductVersion("2025.Q1", "DXP 2025.Q1 LTS"),
				_toProductVersion("7.1", false, "DXP 7.1"),
				_toProductVersion("2026.Q3", "DXP 2026.Q3"),
				_toProductVersion("7.3", false, "DXP 7.3"));

		List<ProductVersion> productVersions = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getProductVersions");

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toDeveloperVersionsJSONArray",
			productVersions);

		Assertions.assertEquals(
			Arrays.asList(
				"2026.Q3", "2026.Q2", "7.4", "7.3", "7.2", "7.1", "7.0"),
			jsonArray.toList());
	}

	@Test
	public void testToDeveloperVersionsSkipsUnsupportedQuarterlyReleases()
		throws Exception {

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				_toProductVersion("2025.Q4", "DXP 2025.Q4"),
				_toProductVersion("2026.Q2", false, "DXP 2026.Q2"),
				_toProductVersion("2026.Q3", "DXP 2026.Q3"),
				_toProductVersion("7.4", "DXP 7.4"));

		List<ProductVersion> productVersions = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getProductVersions");

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toDeveloperVersionsJSONArray",
			productVersions);

		Assertions.assertEquals(
			Arrays.asList("2026.Q3", "2025.Q4", "7.4"), jsonArray.toList());
	}

	@Test
	public void testToMinimumVersionsKeepsTheVersionsFromTheMinimumVersion() {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		JSONArray versionsJSONArray = new JSONArray(
			Arrays.asList("2026.Q4", "2026.Q3", "2026.Q2", "7.4"));

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toMinimumVersionsJSONArray",
			versionsJSONArray, "2026.Q3");

		Assertions.assertEquals(
			Arrays.asList("2026.Q4", "2026.Q3"), jsonArray.toList());

		jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toMinimumVersionsJSONArray",
			new JSONArray(Arrays.asList("2026.Q2", "7.4")), "2026.Q3");

		Assertions.assertTrue(jsonArray.isEmpty());

		jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toMinimumVersionsJSONArray",
			versionsJSONArray, "");

		Assertions.assertEquals(versionsJSONArray.toList(), jsonArray.toList());
	}

	@Test
	public void testToSelectableVersionsSkipsQuarterlyVersionsBefore2026Q1() {
		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			new LicenseKeyGenerateFormService(),
			"_toSelectableVersionsJSONArray",
			new JSONArray(
				Arrays.asList(
					"2026.Q3", "2026.Q2", "2026.Q1", "2025.Q4", "2024.Q1",
					"2023.Q3", "7.4", "7.3", "7.2", "7.1", "7.0")));

		Assertions.assertEquals(
			Arrays.asList(
				"2026.Q3", "2026.Q2", "2026.Q1", "7.4", "7.3", "7.2", "7.1",
				"7.0"),
			jsonArray.toList());
	}

	@Test
	public void testToVersionsIncludesUnsupportedVersions() throws Exception {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				_toProductVersion("2024.Q3", false, "DXP 2024.Q3"),
				_toProductVersion("2025.Q2", false, "DXP 2025.Q2"),
				_toProductVersion("2026.Q3", "DXP 2026.Q3"),
				_toProductVersion("7.3", false, "DXP 7.3"),
				_toProductVersion("7.4", "DXP 7.4"));

		List<ProductVersion> productVersions = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getProductVersions");

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toVersionsJSONArray",
			productVersions);

		Assertions.assertEquals(
			Arrays.asList("2026.Q3", "2025.Q2", "2024.Q3", "7.4", "7.3"),
			jsonArray.toList());
	}

	@Test
	public void testToVersionsSortsTheNewestFirst() throws Exception {
		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(
				_toProductVersion("2024.Q1", "DXP 2024.Q1"),
				_toProductVersion("2025.Q1", "DXP 2025.Q1 LTS"),
				_toProductVersion("2026.Q2", "DXP 2026.Q2"),
				_toProductVersion("2025.Q4", "DXP 2025.Q4"),
				_toProductVersion("2026.Q1", "DXP 2026.Q1 LTS"),
				_toProductVersion("7.4", "DXP 7.4"),
				_toProductVersion("2026.Q3", "DXP 2026.Q3"));

		List<ProductVersion> productVersions = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getProductVersions");

		JSONArray jsonArray = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_toVersionsJSONArray",
			productVersions);

		Assertions.assertEquals(
			Arrays.asList(
				"2026.Q3", "2026.Q2", "2026.Q1", "2025.Q4", "2025.Q1",
				"2024.Q1", "7.4"),
			jsonArray.toList());
	}

	private JSONArray _getComplimentaryKeyTypesJSONArray(
		boolean allowComplimentary, boolean appLicense, Entitlement entitlement,
		String licenseKeyFamily, String licenseKeyType) {

		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Collections.singletonList(LicenseKeyType.COMPLIMENTARY)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		// The production entitlement has no activations left, which does not
		// matter, because a complimentary key uses no activation

		return ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", false,
			allowComplimentary, false, appLicense, false,
			HashMapBuilder.put(
				entitlement.getEntitlementId(), 1
			).build(),
			licenseKeyFamily,
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				licenseKeyFamily,
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					licenseKeyType, Collections.singletonList(entitlement)
				).build()
			).build(),
			Collections.emptyList(), true, false);
	}

	private JSONArray _getComplimentaryKeyTypesJSONArray(
		boolean allowComplimentary, boolean appLicense, String licenseKeyFamily,
		String licenseKeyType) {

		return _getComplimentaryKeyTypesJSONArray(
			allowComplimentary, appLicense,
			new Entitlement(
				new JSONObject(
				).put(
					"endDate", "2027-01-01T00:00:00Z"
				).put(
					"id", 1L
				).put(
					"maxQuantity", 1.0
				).put(
					"startDate", "2026-01-01T00:00:00Z"
				)),
			licenseKeyFamily, licenseKeyType);
	}

	private List<Object> _getEntitledProducts(
		List<Entitlement> entitlements,
		LicenseKeyGenerateFormService licenseKeyGenerateFormService) {

		Map<Long, Object> resolvedProducts = ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getResolvedProducts",
			entitlements);

		return ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getEntitledProducts", entitlements,
			resolvedProducts);
	}

	private List<String> _getExternalReferenceCodes(JSONArray jsonArray) {
		List<String> externalReferenceCodes = new ArrayList<>();

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject jsonObject = jsonArray.getJSONObject(i);

			externalReferenceCodes.add(
				jsonObject.getString("externalReferenceCode"));
		}

		return externalReferenceCodes;
	}

	private JSONArray _getGenerateFormBundleProductsJSONArray(
			String minimumVersion, ProductVersion... productVersions)
		throws Exception {

		CommerceProductService commerceProductService = Mockito.mock(
			CommerceProductService.class);
		CommerceSkuService commerceSkuService = Mockito.mock(
			CommerceSkuService.class);

		Product cmpProduct = _toProduct(2L, "PRDCT-CONTENT-MARKETING-TRIAL");

		if (minimumVersion != null) {
			ProductSpecification productSpecification =
				new ProductSpecification();

			productSpecification.setSpecificationKey(
				ProductSpecificationConstants.KEY_MINIMUM_DXP_VERSION);
			productSpecification.setValue(
				HashMapBuilder.put(
					"en_US", minimumVersion
				).build());

			cmpProduct.setProductSpecifications(
				new ProductSpecification[] {productSpecification});
		}

		Map<String, Product> products = HashMapBuilder.put(
			"PRDCT-CONTENT-MARKETING-TRIAL", cmpProduct
		).put(
			"PRDCT-DXP-TRIAL", _toProduct(1L, "PRDCT-DXP-TRIAL")
		).build();

		for (Map.Entry<String, Product> entry : products.entrySet()) {
			Product product = entry.getValue();

			Mockito.when(
				commerceSkuService.fetchSku(entry.getKey())
			).thenReturn(
				_toSku(product.getProductId(), null)
			);

			Mockito.when(
				commerceProductService.fetchProduct(product.getProductId())
			).thenReturn(
				product
			);
		}

		Account account = new Account();

		account.setId(1L);
		account.setName("Account One");

		EntitlementService entitlementService = Mockito.mock(
			EntitlementService.class);

		Mockito.when(
			entitlementService.getActiveEntitlements(
				Mockito.any(ActivationKeyScope.class))
		).thenCallRealMethod();

		Mockito.when(
			entitlementService.getActiveSelfServiceTrialEntitlements(1L)
		).thenReturn(
			Arrays.asList(
				_toActivationKeyEntitlement(
					1L, true, "DXP", "non-production", "PRDCT-DXP-TRIAL"),
				_toActivationKeyEntitlement(
					2L, true, "CMP", null, "PRDCT-CONTENT-MARKETING-TRIAL"))
		);

		LicenseEntryService licenseEntryService = Mockito.mock(
			LicenseEntryService.class);

		Mockito.when(
			licenseEntryService.getLicenseEntriesByNameVersion(
				Mockito.anyString(), Mockito.anyString())
		).thenReturn(
			Collections.emptyList()
		);

		LicenseKeyService licenseKeyService = Mockito.mock(
			LicenseKeyService.class);

		Mockito.when(
			licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.any(ActivationKeyScope.class), Mockito.anyList(),
				Mockito.anyCollection())
		).thenCallRealMethod();

		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Collections.singletonList(LicenseKeyType.NON_PRODUCTION)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			_toLicenseKeyGenerateFormService(productVersions);

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_activationKeyService",
			Mockito.mock(ActivationKeyService.class));
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceProductService",
			commerceProductService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceSkuService",
			commerceSkuService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_entitlementService",
			entitlementService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseEntryService",
			licenseEntryService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyService",
			licenseKeyService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		JSONObject jsonObject = licenseKeyGenerateFormService.getGenerateForm(
			false, account, true);

		return jsonObject.getJSONArray("bundleProducts");
	}

	private long _getKeyTypeEntitlementId(JSONObject jsonObject) {
		return jsonObject.getJSONArray(
			"products"
		).getJSONObject(
			0
		).getJSONArray(
			"keyTypes"
		).getJSONObject(
			0
		).getLong(
			"entitlementId"
		);
	}

	private List<String> _getKeyTypeKeys(JSONObject jsonObject) {
		List<String> keys = new ArrayList<>();

		JSONArray productsJSONArray = jsonObject.getJSONArray("products");

		for (int i = 0; i < productsJSONArray.length(); i++) {
			JSONArray keyTypesJSONArray = productsJSONArray.getJSONObject(
				i
			).getJSONArray(
				"keyTypes"
			);

			for (int j = 0; j < keyTypesJSONArray.length(); j++) {
				keys.add(
					keyTypesJSONArray.getJSONObject(
						j
					).getString(
						"key"
					));
			}
		}

		return keys;
	}

	private JSONArray _getVirtualClusterKeyTypesJSONArray(boolean admin) {
		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.getLicenseKeyTypes()
		).thenReturn(
			Arrays.asList(LicenseKeyType.PRODUCTION, LicenseKeyType.DEVELOPER)
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseEntryService",
			new LicenseEntryService());
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		return ReflectionTestUtils.invokeMethod(
			licenseKeyGenerateFormService, "_getKeyTypesJSONArray", admin,
			false, false, false, true, new HashMap<Long, Integer>(), "DXP",
			HashMapBuilder.<String, Map<String, List<Entitlement>>>put(
				"DXP",
				(Map<String, List<Entitlement>>)HashMapBuilder.put(
					"developer", Collections.singletonList(_toEntitlement(5.0))
				).put(
					"production", Collections.singletonList(_toEntitlement(5.0))
				).build()
			).build(),
			Collections.singletonList(_toProductVersion("7.4", "DXP 7.4")),
			true, admin);
	}

	private boolean _isGeneratable(
		boolean provisionable, JSONObject... productJSONObjects) {

		Boolean generatable = ReflectionTestUtils.invokeMethod(
			new LicenseKeyGenerateFormService(), "_isGeneratable",
			_toGenerateFormJSONObject(productJSONObjects), provisionable);

		return Boolean.TRUE.equals(generatable);
	}

	private Entitlement _toActivationKeyEntitlement(
		long entitlementId, boolean generatesActivationKey,
		String licenseKeyFamily, String licenseKeyType,
		String skuExternalReferenceCode) {

		return new Entitlement(
			_toActivationKeyEntitlementJSONObject(
				entitlementId, generatesActivationKey, licenseKeyFamily,
				licenseKeyType, skuExternalReferenceCode));
	}

	private JSONObject _toActivationKeyEntitlementJSONObject(
		long entitlementId, boolean generatesActivationKey,
		String licenseKeyFamily, String licenseKeyType,
		String skuExternalReferenceCode) {

		return new JSONObject(
		).put(
			"generatesActivationKey", generatesActivationKey
		).put(
			"id", entitlementId
		).put(
			"licenseKeyFamily", licenseKeyFamily
		).put(
			"licenseKeyType", licenseKeyType
		).put(
			"skuExternalReferenceCode", skuExternalReferenceCode
		);
	}

	private Object _toEntitledProduct(String licenseKeyFamily)
		throws Exception {

		Class<?> clazz = Class.forName(
			LicenseKeyGenerateFormService.class.getName() + "$EntitledProduct");

		Constructor<?> constructor = clazz.getDeclaredConstructor(
			boolean.class, boolean.class, Entitlement.class, String.class,
			boolean.class, String.class, String.class, String.class);

		constructor.setAccessible(true);

		return constructor.newInstance(
			false, false, null, "PRDCT-" + licenseKeyFamily, true,
			licenseKeyFamily, null, licenseKeyFamily);
	}

	private Entitlement _toEntitlement(Double maxQuantity) {
		JSONObject jsonObject = new JSONObject(
		).put(
			"id", 1L
		);

		if (maxQuantity != null) {
			jsonObject.put("maxQuantity", maxQuantity);
		}

		return new Entitlement(jsonObject);
	}

	private Entitlement _toEntitlement(
		long entitlementId, Double maxQuantity, String name) {

		return new Entitlement(
			new JSONObject(
			).put(
				"id", entitlementId
			).put(
				"maxQuantity", maxQuantity
			).put(
				"name", name
			));
	}

	private Entitlement _toEntitlement(long entitlementId, String name) {
		return new Entitlement(
			new JSONObject(
			).put(
				"id", entitlementId
			).put(
				"name", name
			));
	}

	private JSONObject _toGenerateFormJSONObject(
		JSONObject... productJSONObjects) {

		JSONArray productsJSONArray = new JSONArray();

		for (JSONObject productJSONObject : productJSONObjects) {
			productsJSONArray.put(productJSONObject);
		}

		return new JSONObject(
		).put(
			"products", productsJSONArray
		);
	}

	private JSONObject _toKeyTypeJSONObject(
		String key, int availableCount, String endDate, String startDate) {

		return new JSONObject(
		).put(
			"key", key
		).put(
			"subscriptions",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"availableCount", availableCount
				).put(
					"endDate", endDate
				).put(
					"startDate", startDate
				)
			)
		);
	}

	private LicenseKey _toLicenseKey(
		boolean complimentary, long entitlementDefinitionId, long entitlementId,
		long licenseKeyId) {

		return new LicenseKey(
			new JSONObject(
			).put(
				"active", true
			).put(
				"complimentary", complimentary
			).put(
				"customExpirationDate", "2099-01-01T00:00:00Z"
			).put(
				"entitlementDefinitionId", entitlementDefinitionId
			).put(
				"entitlementId", entitlementId
			).put(
				"id", licenseKeyId
			).put(
				"r_activationKeyToLicenseKey_c_activationKeyId", licenseKeyId
			).put(
				"startDate", "2026-06-01T00:00:00Z"
			));
	}

	private Entitlement _toLicenseKeyDurationDaysEntitlement(
		int entitlementDefinitionLicenseKeyDurationDays,
		int entitlementLicenseKeyDurationDays) {

		return new Entitlement(
			new JSONObject(
			).put(
				"entitlementDefinitionToEntitlement",
				new JSONObject(
				).put(
					"id", 1L
				).put(
					"licenseKeyDurationDays",
					entitlementDefinitionLicenseKeyDurationDays
				)
			).put(
				"id", 1L
			).put(
				"licenseKeyDurationDays", entitlementLicenseKeyDurationDays
			));
	}

	private LicenseKeyGenerateFormService _toLicenseKeyGenerateFormService(
			ProductVersion... productVersions)
		throws Exception {

		ProductVersionService productVersionService = Mockito.mock(
			ProductVersionService.class);

		List<ProductVersion> supportedProductVersions = new ArrayList<>();
		List<ProductVersion> unsupportedProductVersions = new ArrayList<>();

		for (ProductVersion productVersion : productVersions) {
			if (productVersion.isSupported()) {
				supportedProductVersions.add(productVersion);
			}
			else {
				unsupportedProductVersions.add(productVersion);
			}
		}

		Mockito.when(
			productVersionService.getProductVersions("dxp", true)
		).thenReturn(
			supportedProductVersions
		);

		Mockito.when(
			productVersionService.getProductVersions("dxp", false)
		).thenReturn(
			unsupportedProductVersions
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_productVersionService",
			productVersionService);

		return licenseKeyGenerateFormService;
	}

	private LicenseKeyGenerateFormService _toLicenseKeyGenerateFormService(
			String productExternalReferenceCode, Map<String, Sku> skus)
		throws Exception {

		CommerceProductService commerceProductService = Mockito.mock(
			CommerceProductService.class);
		CommerceSkuService commerceSkuService = Mockito.mock(
			CommerceSkuService.class);

		Product product = new Product();

		product.setExternalReferenceCode(productExternalReferenceCode);
		product.setProductId(1L);

		Mockito.when(
			commerceProductService.fetchProduct(1L)
		).thenReturn(
			product
		);

		for (Map.Entry<String, Sku> entry : skus.entrySet()) {
			Mockito.when(
				commerceSkuService.fetchSku(entry.getKey())
			).thenReturn(
				entry.getValue()
			);
		}

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			new LicenseKeyGenerateFormService();

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceProductService",
			commerceProductService);
		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_commerceSkuService",
			commerceSkuService);

		return licenseKeyGenerateFormService;
	}

	private List<ProductVersion> _toPortalProductVersions() {
		return Arrays.asList(
			_toProductVersion("6.2 EE", "6.2 EE"),
			_toProductVersion("6.1 GA3", "6.1 GA3"),
			_toProductVersion("6.1 GA2", "6.1 GA2"),
			_toProductVersion("6.1 GA1", "6.1 GA1"));
	}

	private Product _toProduct(long productId, String externalReferenceCode) {
		Product product = new Product();

		product.setExternalReferenceCode(externalReferenceCode);
		product.setName(
			HashMapBuilder.put(
				"en_US", externalReferenceCode
			).build());
		product.setProductId(productId);

		return product;
	}

	private Product _toProduct(
		String externalReferenceCode, String appEntryUuid) {

		Product product = _toProduct(1L, externalReferenceCode);

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(
			ProductSpecificationConstants.KEY_APP_ENTRY_UUID);
		productSpecification.setValue(
			HashMapBuilder.put(
				"en_US", appEntryUuid
			).build());

		product.setProductSpecifications(
			new ProductSpecification[] {productSpecification});

		return product;
	}

	private JSONObject _toProductJSONObject(
		String licenseKeyFamily, JSONObject... keyTypeJSONObjects) {

		JSONArray keyTypesJSONArray = new JSONArray();

		for (JSONObject keyTypeJSONObject : keyTypeJSONObjects) {
			keyTypesJSONArray.put(keyTypeJSONObject);
		}

		return new JSONObject(
		).put(
			"keyTypes", keyTypesJSONArray
		).put(
			"licenseKeyFamily", licenseKeyFamily
		);
	}

	private ProductVersion _toProductVersion(
		String productGroupVersion, boolean supported, String version) {

		return new ProductVersion(
			new JSONObject(
			).put(
				"id", 1L
			).put(
				"productGroupVersion", productGroupVersion
			).put(
				"productVersion", version
			).put(
				"supported", supported
			));
	}

	private ProductVersion _toProductVersion(
		String productGroupVersion, String version) {

		return _toProductVersion(productGroupVersion, true, version);
	}

	private Sku _toSku(Long productId, String skuOptionKey) {
		Sku sku = new Sku();

		sku.setProductId(productId);

		if (skuOptionKey != null) {
			SkuOption skuOption = new SkuOption();

			skuOption.setKey(skuOptionKey);
			skuOption.setValue("developer");

			sku.setSkuOptions(new SkuOption[] {skuOption});
		}

		return sku;
	}

	private Entitlement _toSubscriptionEntitlement(String licenseKeyFamily) {
		return new Entitlement(
			new JSONObject(
			).put(
				"effectiveEndDate", "2027-01-31T00:00:00Z"
			).put(
				"endDate", "2027-01-01T00:00:00Z"
			).put(
				"entitlementDefinitionToEntitlement",
				new JSONObject(
				).put(
					"id", 1L
				)
			).put(
				"id", 1L
			).put(
				"licenseKeyFamily", licenseKeyFamily
			).put(
				"startDate", "2026-01-01T00:00:00Z"
			));
	}

	private LicenseKeyGenerateFormService
		_toSummaryLicenseKeyGenerateFormService() {

		LicenseKeyTypeService licenseKeyTypeService = Mockito.mock(
			LicenseKeyTypeService.class);

		Mockito.when(
			licenseKeyTypeService.isAdminType(LicenseKeyType.ENTERPRISE)
		).thenReturn(
			true
		);

		Mockito.when(
			licenseKeyTypeService.isAdminType(LicenseKeyType.OEM)
		).thenReturn(
			true
		);

		LicenseKeyGenerateFormService licenseKeyGenerateFormService =
			Mockito.spy(new LicenseKeyGenerateFormService());

		ReflectionTestUtils.setField(
			licenseKeyGenerateFormService, "_licenseKeyTypeService",
			licenseKeyTypeService);

		return licenseKeyGenerateFormService;
	}

}