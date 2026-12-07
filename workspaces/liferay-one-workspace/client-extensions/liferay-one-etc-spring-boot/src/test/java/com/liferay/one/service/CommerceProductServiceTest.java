/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Attachment;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Catalog;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Option;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductOption;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductOptionValue;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.SkuOption;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Page;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.AttachmentResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.OptionResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductOptionResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductOptionValueResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductResource;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.exception.NoSuchProductException;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Felipe Veloso
 */
@DisplayName("[SVC-COMMERCEPRODUCTSERVICE] CommerceProductService")
public class CommerceProductServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		_commerceProductService = Mockito.spy(new CommerceProductService());

		ReflectionTestUtils.setField(
			_commerceProductService, "_commerceCatalogService",
			_commerceCatalogService);
		ReflectionTestUtils.setField(
			_commerceProductService, "_commerceSkuService",
			_commerceSkuService);
		ReflectionTestUtils.setField(
			_commerceProductService, "_notificationQueueEntryService",
			_notificationQueueEntryService);
		ReflectionTestUtils.setField(
			_commerceProductService, "_notificationTemplateService",
			_notificationTemplateService);
		ReflectionTestUtils.setField(
			_commerceProductService, "_userAccountService",
			_userAccountService);

		Mockito.doReturn(
			_attachmentResource
		).when(
			_commerceProductService
		).buildAttachmentResource();

		Mockito.doReturn(
			_optionResource
		).when(
			_commerceProductService
		).buildOptionResource();

		Mockito.doReturn(
			_productResource
		).when(
			_commerceProductService
		).buildProductResource();

		Mockito.doReturn(
			_productResource
		).when(
			_commerceProductService
		).buildProductSkusResource();

		Mockito.doReturn(
			_productOptionResource
		).when(
			_commerceProductService
		).buildProductOptionResource();

		Mockito.doReturn(
			_productOptionValueResource
		).when(
			_commerceProductService
		).buildProductOptionValueResource();

		_setUpSalesforceProductOption();
		_setUpProductOptionValues();
	}

	@Test
	public void testDeactivateProductDeactivatesProductWhenNoOtherSkuIsPublished()
		throws Exception {

		_setUpSku(_SALESFORCE_PRODUCT_ID, false);

		_setUpSkus(
			_createSku(_SALESFORCE_PRODUCT_ID, false),
			_createSku("PROD-2", false));

		_commerceProductService.deactivateProduct(_SALESFORCE_PRODUCT_ID);

		Assertions.assertFalse(_capturePatchedSku().getPublished());

		Product product = _capturePatchedProduct();

		Assertions.assertFalse(product.getActive());
	}

	@Test
	public void testDeactivateProductIgnoresAbsentSku() throws Exception {
		_commerceProductService.deactivateProduct(_SALESFORCE_PRODUCT_ID);

		Mockito.verify(
			_commerceSkuService, Mockito.never()
		).getSkus(
			Mockito.anyLong()
		);

		Mockito.verifyNoInteractions(_productResource);
	}

	@Test
	public void testDeactivateProductUnpublishesSkuWhenOtherSkuIsPublished()
		throws Exception {

		_setUpSku(_SALESFORCE_PRODUCT_ID, false);

		_setUpSkus(
			_createSku(_SALESFORCE_PRODUCT_ID, false),
			_createSku("PROD-2", true));

		_commerceProductService.deactivateProduct(_SALESFORCE_PRODUCT_ID);

		Assertions.assertFalse(_capturePatchedSku().getPublished());

		Mockito.verifyNoInteractions(_productResource);
	}

	@Test
	public void testGetIconURLIsAbsoluteForTheGuestAccount() throws Exception {
		Assertions.assertEquals(
			"https://one.liferay.com/o/commerce-media/accounts/-1/images/1" +
				"?download=false",
			_getIconURL(_createAttachment(1, 0)));
	}

	@Test
	public void testGetIconURLIsNullWithoutImages() throws Exception {
		Assertions.assertNull(_getIconURL());
	}

	@Test
	public void testGetIconURLUsesTheAppIconImage() throws Exception {
		Assertions.assertEquals(
			"https://one.liferay.com/o/commerce-media/accounts/-1/images/2" +
				"?download=false",
			_getIconURL(
				_createAttachment(1, 0),
				_createAttachment(2, 1, "screenshot", "app-icon")));
	}

	@Test
	public void testGetIconURLUsesTheFirstImageWithoutAppIcon()
		throws Exception {

		Assertions.assertEquals(
			"https://one.liferay.com/o/commerce-media/accounts/-1/images/2" +
				"?download=false",
			_getIconURL(_createAttachment(1, 2), _createAttachment(2, 1)));
	}

	@Test
	public void testGetProductReturnsProduct() throws Exception {
		Product product = new Product();

		Mockito.when(
			_productResource.getProduct(_PRODUCT_ID)
		).thenReturn(
			product
		);

		Assertions.assertSame(
			product, _commerceProductService.getProduct(_PRODUCT_ID));
	}

	@Test
	public void testGetProductThrowsWhenProductIsAbsent() {
		Assertions.assertThrows(
			NoSuchProductException.class,
			() -> _commerceProductService.getProduct(_PRODUCT_ID));
	}

	@Test
	public void testGetProductsFiltersByProductIdsInBatches() throws Exception {
		List<Long> productIds = new ArrayList<>();

		for (long i = 1; i <= 21; i++) {
			productIds.add(i);
		}

		Product product = new Product();

		Mockito.when(
			_productResource.getProductsPage(
				Mockito.isNull(), Mockito.anyString(), Mockito.any(),
				Mockito.isNull())
		).thenReturn(
			_toPage(product)
		);

		Assertions.assertEquals(
			List.of(product, product),
			_commerceProductService.getProducts(productIds));

		ArgumentCaptor<String> filterArgumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_productResource, Mockito.times(2)
		).getProductsPage(
			Mockito.isNull(), filterArgumentCaptor.capture(), Mockito.any(),
			Mockito.isNull()
		);

		List<String> filters = filterArgumentCaptor.getAllValues();

		Assertions.assertTrue(
			filters.get(
				0
			).startsWith(
				"productId eq 1 or productId eq 2 or "
			));
		Assertions.assertEquals("productId eq 21", filters.get(1));
	}

	@Test
	public void testGetProductsReturnsNothingWithoutProductIds()
		throws Exception {

		Assertions.assertTrue(
			_commerceProductService.getProducts(
				Collections.emptyList()
			).isEmpty());

		Mockito.verifyNoInteractions(_productResource);
	}

	@Test
	public void testSendNewAppApprovedNotification() throws Exception {
		Product product = new Product();

		Catalog catalog = new Catalog();

		catalog.setAccountId(() -> _ACCOUNT_ID);
		catalog.setName(() -> "Test Catalog");

		product.setCatalog(() -> catalog);

		product.setId(() -> _PRODUCT_ID);
		product.setName(() -> Map.of("en_US", "Test App"));
		product.setProductId(() -> _PRODUCT_ID);
		product.setThumbnail(() -> "/documents/thumb.png");

		Mockito.doReturn(
			product
		).when(
			_commerceProductService
		).fetchProduct(
			_PRODUCT_ID
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(() -> "publisher@example.com");

		Mockito.doReturn(
			List.of(userAccount)
		).when(
			_userAccountService
		).getAccountUserAccounts(
			_ACCOUNT_ID
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"body", "Test Approved Body"
		).put(
			"from", "do-not-reply@liferay.com"
		).put(
			"fromName", "One Liferay"
		).put(
			"subject", "One Liferay - New App Approved and Published"
		);

		Mockito.doReturn(
			jsonObject
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-APPROVED-AND-PUBLISHED"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		_commerceProductService.sendNewAppApprovedNotification(_PRODUCT_ID);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			"do-not-reply@liferay.com", "One Liferay", "publisher@example.com",
			"One Liferay - New App Approved and Published", "Test Approved Body"
		);
	}

	@Test
	public void testSendNewAppApprovedNotificationProductNotFound()
		throws Exception {

		Mockito.doReturn(
			null
		).when(
			_commerceProductService
		).fetchProduct(
			999L
		);

		_commerceProductService.sendNewAppApprovedNotification(999L);

		Mockito.verifyNoInteractions(_notificationQueueEntryService);
	}

	@Test
	public void testSendNewAppSubmittedNotification() throws Exception {
		Product product = new Product();

		Catalog catalog = new Catalog();

		catalog.setAccountId(() -> _ACCOUNT_ID);
		catalog.setName(() -> "Test Catalog");

		product.setCatalog(() -> catalog);

		product.setId(() -> _PRODUCT_ID);
		product.setName(() -> Map.of("en_US", "Test App"));
		product.setProductId(() -> _PRODUCT_ID);
		product.setProductStatus(() -> WorkflowConstants.STATUS_PENDING);

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(() -> "type");
		productSpecification.setValue(() -> Map.of("en_US", "dxp"));

		product.setProductSpecifications(
			() -> new ProductSpecification[] {productSpecification});

		product.setThumbnail(() -> "/documents/thumb.png");

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(() -> "publisher@example.com");

		Mockito.doReturn(
			List.of(userAccount)
		).when(
			_userAccountService
		).getAccountUserAccounts(
			_ACCOUNT_ID
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"body", "Test Body"
		).put(
			"from", "do-not-reply@liferay.com"
		).put(
			"fromName", "One Liferay"
		).put(
			"subject", "One Liferay - New App Pending Approval"
		).put(
			"to", "marketplace-admin@liferay.com"
		);

		Mockito.doReturn(
			jsonObject
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-SUBMITTED-ADMIN"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		JSONObject publisherJSONObject = new JSONObject(
		).put(
			"body", "Test Publisher Body"
		).put(
			"from", "do-not-reply@liferay.com"
		).put(
			"fromName", "One Liferay"
		).put(
			"subject", "One Liferay - New App Submitted Publisher"
		);

		Mockito.doReturn(
			publisherJSONObject
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-SUBMITTED-PUBLISHER"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		ReflectionTestUtils.setField(
			_commerceProductService, "lxcDXPMainDomain", "one.liferay.com");
		ReflectionTestUtils.setField(
			_commerceProductService, "lxcDXPServerProtocol", "https");

		_commerceProductService.sendNewAppSubmittedNotification(product, false);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			"do-not-reply@liferay.com", "One Liferay",
			"marketplace-admin@liferay.com",
			"One Liferay - New App Pending Approval", "Test Body"
		);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			"do-not-reply@liferay.com", "One Liferay", "publisher@example.com",
			"One Liferay - New App Submitted Publisher", "Test Publisher Body"
		);

		ArgumentCaptor<Map<String, String>> valuesArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-SUBMITTED-ADMIN"),
			Mockito.eq("en_US"), valuesArgumentCaptor.capture()
		);

		Map<String, String> values = valuesArgumentCaptor.getValue();

		Assertions.assertEquals("dxp", values.get("APP_TYPE"));
		Assertions.assertEquals("table-cell", values.get("APP_TYPE_DISPLAY"));
		Assertions.assertEquals(
			"Test Catalog", values.get("CPDEFINITION_DEVELOPER_NAME"));
		Assertions.assertEquals("Test App", values.get("CPDEFINITION_NAME"));
		Assertions.assertEquals(
			String.valueOf(_PRODUCT_ID), values.get("CPDEFINITION_PRODUCTID"));
		Assertions.assertEquals(
			"mp-apps/" + _PRODUCT_ID, values.get("ADMIN_DASHBOARD_PATH"));
		Assertions.assertEquals(
			"https://one.liferay.com/documents/thumb.png",
			values.get("CPDEFINITION_THUMBNAIL"));
	}

	@Test
	public void testSendNewAppSubmittedNotificationAdminFailure()
		throws Exception {

		_setUpNewAppSubmittedNotificationTemplate();

		Mockito.doThrow(
			new IllegalStateException()
		).doReturn(
			new JSONObject(
			).put(
				"body", "Test Body"
			).put(
				"subject", "One Liferay - New App Pending Approval"
			)
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-SUBMITTED-ADMIN"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		Product product = _createPendingProduct(new Date(1000L));

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _commerceProductService.sendNewAppSubmittedNotification(
				product, false));

		_commerceProductService.sendNewAppSubmittedNotification(product, false);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testSendNewAppSubmittedNotificationDraftProduct()
		throws Exception {

		Product product = new Product();

		product.setProductStatus(() -> WorkflowConstants.STATUS_DRAFT);

		_commerceProductService.sendNewAppSubmittedNotification(product, false);

		Mockito.verifyNoInteractions(
			_notificationQueueEntryService, _notificationTemplateService);
	}

	@Test
	public void testSendNewAppSubmittedNotificationLiferayIncProduct()
		throws Exception {

		Catalog catalog = new Catalog();

		catalog.setId(() -> 10L);

		Mockito.doReturn(
			catalog
		).when(
			_commerceCatalogService
		).fetchCatalog(
			"LIFERAY_INC_CATALOG"
		);

		Product product = new Product();

		product.setCatalogId(() -> 10L);
		product.setProductStatus(() -> WorkflowConstants.STATUS_PENDING);

		_commerceProductService.sendNewAppSubmittedNotification(product, false);

		Mockito.verifyNoInteractions(
			_notificationQueueEntryService, _notificationTemplateService);
	}

	@Test
	public void testSendNewAppSubmittedNotificationPublisherFailure()
		throws Exception {

		_setUpNewAppSubmittedNotificationTemplate();

		Mockito.doThrow(
			new IllegalStateException()
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-SUBMITTED-PUBLISHER"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(() -> "publisher@example.com");

		Mockito.doReturn(
			List.of(userAccount)
		).when(
			_userAccountService
		).getAccountUserAccounts(
			_ACCOUNT_ID
		);

		Product product = _createPendingProduct(new Date(1000L));

		Catalog catalog = new Catalog();

		catalog.setAccountId(() -> _ACCOUNT_ID);

		product.setCatalog(() -> catalog);

		_commerceProductService.sendNewAppSubmittedNotification(product, false);
		_commerceProductService.sendNewAppSubmittedNotification(product, false);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testSendNewAppSubmittedNotificationRepeatedSubmission()
		throws Exception {

		_setUpNewAppSubmittedNotificationTemplate();

		Product product = _createPendingProduct(new Date(1000L));

		_commerceProductService.sendNewAppSubmittedNotification(product, false);
		_commerceProductService.sendNewAppSubmittedNotification(product, false);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testSendNewAppSubmittedNotificationResubmittedProduct()
		throws Exception {

		_setUpNewAppSubmittedNotificationTemplate();

		_commerceProductService.sendNewAppSubmittedNotification(
			_createPendingProduct(new Date(1000L)), false);
		_commerceProductService.sendNewAppSubmittedNotification(
			_createPendingProduct(new Date(2000L)), false);

		Mockito.verify(
			_notificationQueueEntryService, Mockito.times(2)
		).addNotificationQueueEntry(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testSendNewAppSubmittedNotificationSolution() throws Exception {
		_setUpNewAppSubmittedNotificationTemplate();

		_commerceProductService.sendNewAppSubmittedNotification(
			_createPendingProduct(new Date(1000L)), true);

		ArgumentCaptor<Map<String, String>> valuesArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-SUBMITTED-ADMIN"),
			Mockito.eq("en_US"), valuesArgumentCaptor.capture()
		);

		Map<String, String> values = valuesArgumentCaptor.getValue();

		Assertions.assertEquals(
			"mp-solutions/" + _PRODUCT_ID, values.get("ADMIN_DASHBOARD_PATH"));
	}

	@Test
	public void testUpdateProductAddsProductAndSkuForUnknownProductGroup()
		throws Exception {

		Product product = new Product();

		product.setProductId(_PRODUCT_ID);

		_setUpCatalog();

		Mockito.when(
			_productResource.postProduct(Mockito.any())
		).thenReturn(
			product
		);

		Mockito.when(
			_productOptionResource.getProductIdProductOptionsPage(
				Mockito.eq(_PRODUCT_ID), Mockito.isNull(), Mockito.any(),
				Mockito.isNull())
		).thenReturn(
			_toPage(), _toPage(_createSalesforceProductOption())
		);

		_setUpProductOptionValues();

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Product addedProduct = _captureAddedProduct();

		Assertions.assertTrue(addedProduct.getActive());
		Assertions.assertEquals(_CATALOG_ID, addedProduct.getCatalogId());
		Assertions.assertEquals(
			_PRODUCT_GROUP, addedProduct.getExternalReferenceCode());

		Map<String, String> name = addedProduct.getName();

		Assertions.assertEquals("Widget", name.get("en_US"));

		Sku addedSku = _captureAddedSku();

		Assertions.assertEquals(
			_SALESFORCE_PRODUCT_ID, addedSku.getExternalReferenceCode());
		Assertions.assertTrue(addedSku.getPublished());
		Assertions.assertTrue(addedSku.getPurchasable());

		_assertSkuOption(addedSku);

		ProductOption addedProductOption = _captureAddedProductOption();

		Assertions.assertEquals(
			CommerceProductConstants.OPTION_KEY_SALESFORCE_PRODUCT,
			addedProductOption.getKey());
		Assertions.assertEquals(
			CommerceProductConstants.
				OPTION_EXTERNAL_REFERENCE_CODE_SALESFORCE_PRODUCT,
			addedProductOption.getOptionExternalReferenceCode());
		Assertions.assertTrue(addedProductOption.getSkuContributor());

		ProductOptionValue addedProductOptionValue =
			_captureAddedProductOptionValue();

		Assertions.assertEquals(
			_SKU_OPTION_VALUE_KEY, addedProductOptionValue.getKey());

		Map<String, String> productOptionValueName =
			addedProductOptionValue.getName();

		Assertions.assertEquals("Widget", productOptionValueName.get("en_US"));
	}

	@Test
	public void testUpdateProductAddsSalesforceOptionWhenAbsent()
		throws Exception {

		_setUpKnownProduct();

		Mockito.when(
			_productOptionResource.getProductIdProductOptionsPage(
				Mockito.eq(_PRODUCT_ID), Mockito.isNull(), Mockito.any(),
				Mockito.isNull())
		).thenReturn(
			_toPage(), _toPage(_createSalesforceProductOption())
		);

		_setUpProductOptionValues();

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		ArgumentCaptor<Option> optionArgumentCaptor = ArgumentCaptor.forClass(
			Option.class);

		Mockito.verify(
			_optionResource
		).postOption(
			optionArgumentCaptor.capture()
		);

		Option option = optionArgumentCaptor.getValue();

		Assertions.assertEquals(
			CommerceProductConstants.
				OPTION_EXTERNAL_REFERENCE_CODE_SALESFORCE_PRODUCT,
			option.getExternalReferenceCode());
		Assertions.assertEquals(
			CommerceProductConstants.OPTION_KEY_SALESFORCE_PRODUCT,
			option.getKey());
		Assertions.assertTrue(option.getSkuContributor());
	}

	@Test
	public void testUpdateProductAddsSalesforceProductOptionToExistingSku()
		throws Exception {

		Sku sku = _setUpSku(_SALESFORCE_PRODUCT_ID, false);

		SkuOption skuOption = new SkuOption();

		skuOption.setKey("ai-hub-license-usage-type");
		skuOption.setValue("activate");

		sku.setSkuOptions(new SkuOption[] {skuOption});

		_setUpSkus(sku);

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Sku patchedSku = _capturePatchedSku();

		Assertions.assertTrue(patchedSku.getPublished());
		Assertions.assertTrue(patchedSku.getPurchasable());

		SkuOption[] skuOptions = patchedSku.getSkuOptions();

		Assertions.assertEquals(2, skuOptions.length);
		Assertions.assertEquals(
			"ai-hub-license-usage-type", skuOptions[0].getKey());
		Assertions.assertEquals("activate", skuOptions[0].getValue());
		Assertions.assertEquals(
			CommerceProductConstants.OPTION_KEY_SALESFORCE_PRODUCT,
			skuOptions[1].getKey());
		Assertions.assertEquals(
			_SKU_OPTION_VALUE_KEY, skuOptions[1].getValue());

		Assertions.assertEquals(
			_SKU_OPTION_VALUE_KEY, _captureAddedProductOptionValue().getKey());

		Mockito.verify(
			_commerceSkuService, Mockito.never()
		).addSku(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testUpdateProductAddsSkuToKnownProductGroup() throws Exception {
		Product product = new Product();

		product.setProductId(_PRODUCT_ID);

		Mockito.when(
			_productResource.getProductByExternalReferenceCode(_PRODUCT_GROUP)
		).thenReturn(
			product
		);

		_setUpSalesforceProductOption();
		_setUpProductOptionValues(_createProductOptionValue("prod-2"));
		_setUpSkus(
			_createSku(_SALESFORCE_PRODUCT_ID, true),
			_createSku("PROD-2", true));

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Mockito.verify(
			_productResource, Mockito.never()
		).postProduct(
			Mockito.any()
		);

		Mockito.verify(
			_productOptionResource, Mockito.never()
		).postProductIdProductOptionsPage(
			Mockito.anyLong(), Mockito.any()
		);

		Assertions.assertEquals(
			_SKU_OPTION_VALUE_KEY, _captureAddedProductOptionValue().getKey());

		Sku addedSku = _captureAddedSku();

		Assertions.assertEquals(
			_SALESFORCE_PRODUCT_ID, addedSku.getExternalReferenceCode());

		_assertSkuOption(addedSku);

		Product patchedProduct = _capturePatchedProduct();

		Assertions.assertTrue(patchedProduct.getActive());
		Assertions.assertNull(patchedProduct.getName());
	}

	@Test
	public void testUpdateProductDoesNotAddSalesforceOptionWhenPresent()
		throws Exception {

		_setUpKnownProduct();

		Mockito.when(
			_optionResource.getOptionByExternalReferenceCode(
				CommerceProductConstants.
					OPTION_EXTERNAL_REFERENCE_CODE_SALESFORCE_PRODUCT)
		).thenReturn(
			new Option()
		);

		Mockito.when(
			_productOptionResource.getProductIdProductOptionsPage(
				Mockito.eq(_PRODUCT_ID), Mockito.isNull(), Mockito.any(),
				Mockito.isNull())
		).thenReturn(
			_toPage(), _toPage(_createSalesforceProductOption())
		);

		_setUpProductOptionValues();

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Mockito.verify(
			_optionResource, Mockito.never()
		).postOption(
			Mockito.any()
		);

		_assertSkuOption(_captureAddedSku());
	}

	@Test
	public void testUpdateProductDoesNotAddSkuThatAnotherSyncAdded()
		throws Exception {

		Mockito.when(
			_commerceSkuService.fetchSku(_SALESFORCE_PRODUCT_ID)
		).thenReturn(
			null, _createSku(_SALESFORCE_PRODUCT_ID, true)
		);

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Mockito.verify(
			_commerceSkuService, Mockito.never()
		).addSku(
			Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_productResource, Mockito.never()
		).postProduct(
			Mockito.any()
		);
	}

	@Test
	public void testUpdateProductDoesNotDuplicateExistingOptionValue()
		throws Exception {

		Product product = new Product();

		product.setProductId(_PRODUCT_ID);

		Mockito.when(
			_productResource.getProductByExternalReferenceCode(_PRODUCT_GROUP)
		).thenReturn(
			product
		);

		_setUpSalesforceProductOption();
		_setUpProductOptionValues(
			_createProductOptionValue(_SKU_OPTION_VALUE_KEY));
		_setUpSkus(
			_createSku(_SALESFORCE_PRODUCT_ID, true),
			_createSku("PROD-2", true));

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Mockito.verify(
			_productOptionValueResource, Mockito.never()
		).postProductOptionIdProductOptionValue(
			Mockito.anyLong(), Mockito.any()
		);

		_assertSkuOption(_captureAddedSku());
	}

	@Test
	public void testUpdateProductIgnoresAbsentSkuWithoutCatalog()
		throws Exception {

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Mockito.verify(
			_productResource, Mockito.never()
		).postProduct(
			Mockito.any()
		);

		Mockito.verify(
			_commerceSkuService, Mockito.never()
		).addSku(
			Mockito.anyString(), Mockito.any()
		);
	}

	@Test
	public void testUpdateProductIgnoresAbsentSkuWithoutProductGroup()
		throws Exception {

		_commerceProductService.updateProduct(
			"A description", "Widget", null, _SALESFORCE_PRODUCT_ID);

		Mockito.verify(
			_commerceSkuService, Mockito.never()
		).getSkus(
			Mockito.anyLong()
		);

		Mockito.verifyNoInteractions(_productResource);
	}

	@Test
	public void testUpdateProductReactivatesProductWithSeveralSkusWithoutRenaming()
		throws Exception {

		Sku sku = _setUpSku(_SALESFORCE_PRODUCT_ID, true);

		_setUpSkus(sku, _createSku("PROD-2", true));

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Assertions.assertTrue(_capturePatchedSku().getPublished());

		Product product = _capturePatchedProduct();

		Assertions.assertTrue(product.getActive());
		Assertions.assertNull(product.getDescription());
		Assertions.assertNull(product.getName());
	}

	@Test
	public void testUpdateProductUpdatesProductWithSingleSku()
		throws Exception {

		Sku sku = _setUpSku(_SALESFORCE_PRODUCT_ID, true);

		_setUpSkus(sku);

		_commerceProductService.updateProduct(
			"A description", "Widget", _PRODUCT_GROUP, _SALESFORCE_PRODUCT_ID);

		Assertions.assertTrue(_capturePatchedSku().getPublished());

		Product product = _capturePatchedProduct();

		Assertions.assertTrue(product.getActive());

		Map<String, String> description = product.getDescription();

		Assertions.assertEquals("A description", description.get("en_US"));

		Map<String, String> name = product.getName();

		Assertions.assertEquals("Widget", name.get("en_US"));
	}

	private void _assertSkuOption(Sku sku) {
		SkuOption[] skuOptions = sku.getSkuOptions();

		Assertions.assertEquals(1, skuOptions.length);
		Assertions.assertEquals(
			CommerceProductConstants.OPTION_KEY_SALESFORCE_PRODUCT,
			skuOptions[0].getKey());
		Assertions.assertEquals(
			_SKU_OPTION_VALUE_KEY, skuOptions[0].getValue());
	}

	private Product _captureAddedProduct() throws Exception {
		ArgumentCaptor<Product> productArgumentCaptor = ArgumentCaptor.forClass(
			Product.class);

		Mockito.verify(
			_productResource
		).postProduct(
			productArgumentCaptor.capture()
		);

		return productArgumentCaptor.getValue();
	}

	private ProductOption _captureAddedProductOption() throws Exception {
		ArgumentCaptor<ProductOption[]> productOptionsArgumentCaptor =
			ArgumentCaptor.forClass(ProductOption[].class);

		Mockito.verify(
			_productOptionResource
		).postProductIdProductOptionsPage(
			Mockito.eq(_PRODUCT_ID), productOptionsArgumentCaptor.capture()
		);

		ProductOption[] productOptions =
			productOptionsArgumentCaptor.getValue();

		return productOptions[0];
	}

	private ProductOptionValue _captureAddedProductOptionValue()
		throws Exception {

		ArgumentCaptor<ProductOptionValue> productOptionValueArgumentCaptor =
			ArgumentCaptor.forClass(ProductOptionValue.class);

		Mockito.verify(
			_productOptionValueResource
		).postProductOptionIdProductOptionValue(
			Mockito.eq(_PRODUCT_OPTION_ID),
			productOptionValueArgumentCaptor.capture()
		);

		return productOptionValueArgumentCaptor.getValue();
	}

	private Sku _captureAddedSku() throws Exception {
		ArgumentCaptor<Sku> skuArgumentCaptor = ArgumentCaptor.forClass(
			Sku.class);

		Mockito.verify(
			_commerceSkuService
		).addSku(
			Mockito.eq(_PRODUCT_GROUP), skuArgumentCaptor.capture()
		);

		return skuArgumentCaptor.getValue();
	}

	private Product _capturePatchedProduct() throws Exception {
		ArgumentCaptor<Product> productArgumentCaptor = ArgumentCaptor.forClass(
			Product.class);

		Mockito.verify(
			_productResource
		).patchProduct(
			Mockito.eq(_PRODUCT_ID), productArgumentCaptor.capture()
		);

		return productArgumentCaptor.getValue();
	}

	private Sku _capturePatchedSku() throws Exception {
		ArgumentCaptor<Sku> skuArgumentCaptor = ArgumentCaptor.forClass(
			Sku.class);

		Mockito.verify(
			_commerceSkuService
		).patchSku(
			Mockito.eq(_SALESFORCE_PRODUCT_ID), skuArgumentCaptor.capture()
		);

		return skuArgumentCaptor.getValue();
	}

	private Attachment _createAttachment(
		long id, double priority, String... tags) {

		Attachment attachment = new Attachment();

		attachment.setId(id);
		attachment.setPriority(priority);
		attachment.setTags(tags);

		return attachment;
	}

	private Product _createPendingProduct(Date modifiedDate) {
		Product product = new Product();

		product.setModifiedDate(() -> modifiedDate);
		product.setProductId(() -> _PRODUCT_ID);
		product.setProductStatus(() -> WorkflowConstants.STATUS_PENDING);
		product.setThumbnail(() -> "/documents/thumb.png");

		return product;
	}

	private ProductOptionValue _createProductOptionValue(String key) {
		ProductOptionValue productOptionValue = new ProductOptionValue();

		productOptionValue.setKey(key);

		return productOptionValue;
	}

	private ProductOption _createSalesforceProductOption() {
		ProductOption productOption = new ProductOption();

		productOption.setId(_PRODUCT_OPTION_ID);
		productOption.setKey(
			CommerceProductConstants.OPTION_KEY_SALESFORCE_PRODUCT);

		return productOption;
	}

	private Sku _createSku(String externalReferenceCode, boolean published) {
		Sku sku = new Sku();

		sku.setExternalReferenceCode(externalReferenceCode);
		sku.setProductId(_PRODUCT_ID);
		sku.setPublished(published);

		return sku;
	}

	private String _getIconURL(Attachment... attachments) throws Exception {
		Mockito.when(
			_attachmentResource.getProductIdImagesPage(
				Mockito.eq(_PRODUCT_ID), Mockito.any(Pagination.class))
		).thenReturn(
			_toPage(attachments)
		);

		ReflectionTestUtils.setField(
			_commerceProductService, "lxcDXPMainDomain", "one.liferay.com");
		ReflectionTestUtils.setField(
			_commerceProductService, "lxcDXPServerProtocol", "https");

		Product product = new Product();

		product.setProductId(_PRODUCT_ID);

		return _commerceProductService.getIconURL(product);
	}

	private void _setUpCatalog() throws Exception {
		Catalog catalog = new Catalog();

		catalog.setId(_CATALOG_ID);

		Mockito.when(
			_commerceCatalogService.fetchCatalog("LIFERAY_INC_CATALOG")
		).thenReturn(
			catalog
		);
	}

	private Product _setUpKnownProduct() throws Exception {
		Product product = new Product();

		product.setProductId(_PRODUCT_ID);

		Mockito.when(
			_productResource.getProductByExternalReferenceCode(_PRODUCT_GROUP)
		).thenReturn(
			product
		);

		return product;
	}

	private void _setUpNewAppSubmittedNotificationTemplate() throws Exception {
		JSONObject jsonObject = new JSONObject(
		).put(
			"body", "Test Body"
		).put(
			"subject", "One Liferay - New App Pending Approval"
		);

		Mockito.doReturn(
			jsonObject
		).when(
			_notificationTemplateService
		).getAndProcessTemplateJSONObject(
			Mockito.eq("MARKETPLACE-NEW-APP-SUBMITTED-ADMIN"),
			Mockito.eq("en_US"), Mockito.anyMap()
		);

		ReflectionTestUtils.setField(
			_commerceProductService, "lxcDXPMainDomain", "one.liferay.com");
		ReflectionTestUtils.setField(
			_commerceProductService, "lxcDXPServerProtocol", "https");
	}

	private void _setUpProductOptionValues(
			ProductOptionValue... productOptionValues)
		throws Exception {

		Mockito.when(
			_productOptionValueResource.
				getProductOptionIdProductOptionValuesPage(
					Mockito.eq(_PRODUCT_OPTION_ID), Mockito.isNull(),
					Mockito.any(), Mockito.isNull())
		).thenReturn(
			_toPage(productOptionValues)
		);
	}

	private void _setUpSalesforceProductOption() throws Exception {
		Mockito.when(
			_productOptionResource.getProductIdProductOptionsPage(
				Mockito.eq(_PRODUCT_ID), Mockito.isNull(), Mockito.any(),
				Mockito.isNull())
		).thenReturn(
			_toPage(_createSalesforceProductOption())
		);
	}

	private Sku _setUpSku(String externalReferenceCode, boolean published)
		throws Exception {

		Sku sku = _createSku(externalReferenceCode, published);

		Mockito.when(
			_commerceSkuService.fetchSku(externalReferenceCode)
		).thenReturn(
			sku
		);

		Mockito.when(
			_commerceSkuService.patchSku(
				Mockito.eq(externalReferenceCode), Mockito.any())
		).thenReturn(
			sku
		);

		return sku;
	}

	private void _setUpSkus(Sku... skus) throws Exception {
		Mockito.when(
			_commerceSkuService.getSkus(_PRODUCT_ID)
		).thenReturn(
			List.of(skus)
		);
	}

	@SafeVarargs
	private final <T> Page<T> _toPage(T... items) {
		Page<T> page = new Page<>();

		page.setItems(List.of(items));
		page.setPage(1);
		page.setPageSize(100);
		page.setTotalCount(items.length);

		return page;
	}

	private static final long _ACCOUNT_ID = 123L;

	private static final long _CATALOG_ID = 55;

	private static final String _PRODUCT_GROUP = "PRDCT-AI-HUB";

	private static final long _PRODUCT_ID = 77;

	private static final long _PRODUCT_OPTION_ID = 88;

	private static final String _SALESFORCE_PRODUCT_ID = "PROD-1";

	private static final String _SKU_OPTION_VALUE_KEY = "prod-1";

	private final AttachmentResource _attachmentResource = Mockito.mock(
		AttachmentResource.class);
	private final CommerceCatalogService _commerceCatalogService = Mockito.mock(
		CommerceCatalogService.class);
	private CommerceProductService _commerceProductService;
	private final CommerceSkuService _commerceSkuService = Mockito.mock(
		CommerceSkuService.class);
	private final NotificationQueueEntryService _notificationQueueEntryService =
		Mockito.mock(NotificationQueueEntryService.class);
	private final NotificationTemplateService _notificationTemplateService =
		Mockito.mock(NotificationTemplateService.class);
	private final OptionResource _optionResource = Mockito.mock(
		OptionResource.class);
	private final ProductOptionResource _productOptionResource = Mockito.mock(
		ProductOptionResource.class);
	private final ProductOptionValueResource _productOptionValueResource =
		Mockito.mock(ProductOptionValueResource.class);
	private final ProductResource _productResource = Mockito.mock(
		ProductResource.class);
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}