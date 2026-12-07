/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettings;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Status;
import com.liferay.one.exception.NoSuchProductException;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.ProductPermission;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.LiferayVersionService;
import com.liferay.one.service.PublisherAssetService;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import java.io.File;

import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Beatriz Costa
 */
@DisplayName("[REST-POST-PRODUCTS-PRODUCTID-LPKG] ProductsRestController")
public class ProductsRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_productsRestController, "_adminPermission", _adminPermission);
		ReflectionTestUtils.setField(
			_productsRestController, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			_productsRestController, "_commerceProductVirtualSettingsService",
			_commerceProductVirtualSettingsService);
		ReflectionTestUtils.setField(
			_productsRestController, "_liferayVersionService",
			_liferayVersionService);
		ReflectionTestUtils.setField(
			_productsRestController, "_productPermission", _productPermission);
		ReflectionTestUtils.setField(
			_productsRestController, "_publisherAssetService",
			_publisherAssetService);

		Mockito.when(
			_commerceProductService.getProduct(11L)
		).thenReturn(
			_createProduct(WorkflowConstants.STATUS_APPROVED, "dxp")
		);

		Mockito.when(
			_commerceProductService.getProduct(_PRODUCT_ID)
		).thenReturn(
			_product
		);

		Mockito.when(
			_commerceProductService.getIconURL(
				ArgumentMatchers.any(Product.class))
		).thenReturn(
			"http://one.localhost/thumbnail.png"
		);

		Mockito.when(
			_liferayVersionService.getVersionList(
				ArgumentMatchers.any(), ArgumentMatchers.eq("2025 Q1,2025 Q2"))
		).thenReturn(
			"2025Q1-2025Q2"
		);

		ProductVirtualSettings productVirtualSettings =
			new ProductVirtualSettings();

		productVirtualSettings.setId(20L);

		Mockito.when(
			_commerceProductVirtualSettingsService.fetchProductVirtualSettings(
				11L)
		).thenReturn(
			productVirtualSettings
		);

		_whenPublisherAssets(
			_createPublisherAssetJSONObject(
				42L, _createAttachmentJSONObject(1L, "module.jar", false),
				_createAttachmentJSONObject(2L, "old.jar", true)));

		Mockito.when(
			_publisherAssetService.downloadPublisherAssetAttachment(
				ArgumentMatchers.any(Path.class),
				ArgumentMatchers.any(JSONObject.class))
		).thenAnswer(
			invocation -> {
				Path directoryPath = invocation.getArgument(0);

				_directoryPaths.add(directoryPath);

				return _createJARFile(directoryPath.resolve("attachment.tmp"));
			}
		);
	}

	@Test
	public void testPostProductsLPKGAddsTheVirtualSettingsFileEntry()
		throws Exception {

		List<String> entryNames = new ArrayList<>();
		Properties properties = new Properties();

		Mockito.when(
			_commerceProductVirtualSettingsService.
				addProductVirtualSettingsFileEntry(
					ArgumentMatchers.any(File.class), ArgumentMatchers.eq(20L),
					ArgumentMatchers.eq("2025Q1-2025Q2"))
		).thenAnswer(
			invocation -> {
				File file = invocation.getArgument(0);

				Assertions.assertEquals(
					"PRODUCT_ERC - 2025Q1-2025Q2 - 42.lpkg", file.getName());

				try (ZipFile zipFile = new ZipFile(file)) {
					zipFile.stream(
					).forEach(
						zipEntry -> entryNames.add(zipEntry.getName())
					);

					properties.load(
						zipFile.getInputStream(
							zipFile.getEntry(
								"liferay-marketplace.properties")));
				}

				return null;
			}
		);

		ResponseEntity<String> responseEntity =
			_productsRestController.postProductsLPKG(null, 11L);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(1, jsonObject.getInt("count"));

		Assertions.assertEquals(
			List.of("module.jar", "old.jar", "liferay-marketplace.properties"),
			entryNames);
		Assertions.assertEquals(
			"com.acme.module#1.2.3##,com.acme.module#1.2.3##",
			properties.getProperty("bundles"));
		Assertions.assertEquals(
			"http://one.localhost/thumbnail.png",
			properties.getProperty("icon-url"));
		Assertions.assertEquals(
			"2.1.0.000000000042", properties.getProperty("version"));

		Mockito.verify(
			_adminPermission
		).check(
			null
		);

		Mockito.verify(
			_publisherAssetService
		).patchPublisherAssetAttachmentProcessed(
			1L
		);

		Mockito.verify(
			_publisherAssetService, Mockito.never()
		).patchPublisherAssetAttachmentProcessed(
			2L
		);

		_assertDirectoriesDeleted();
	}

	@Test
	public void testPostProductsLPKGDeletesTheDirectoryWhenThePostFails()
		throws Exception {

		Mockito.when(
			_commerceProductVirtualSettingsService.
				addProductVirtualSettingsFileEntry(
					ArgumentMatchers.any(File.class),
					ArgumentMatchers.anyLong(), ArgumentMatchers.anyString())
		).thenThrow(
			new IllegalStateException("No virtual settings exist")
		);

		Assertions.assertThrows(
			IllegalStateException.class,
			() -> _productsRestController.postProductsLPKG(null, 11L));

		Mockito.verify(
			_publisherAssetService, Mockito.never()
		).patchPublisherAssetAttachmentProcessed(
			ArgumentMatchers.anyLong()
		);

		_assertDirectoriesDeleted();
	}

	@Test
	public void testPostProductsLPKGGeneratesEveryPendingPackageInOrder()
		throws Exception {

		_whenPublisherAssets(
			_createPublisherAssetJSONObject(
				43L, _createAttachmentJSONObject(3L, "web.jar", false)),
			_createPublisherAssetJSONObject(
				41L, _createAttachmentJSONObject(2L, "old.jar", true)),
			_createPublisherAssetJSONObject(
				42L, _createAttachmentJSONObject(1L, "module.jar", false)));

		ResponseEntity<String> responseEntity =
			_productsRestController.postProductsLPKG(null, 11L);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(2, jsonObject.getInt("count"));

		InOrder inOrder = Mockito.inOrder(_publisherAssetService);

		inOrder.verify(
			_publisherAssetService
		).patchPublisherAssetAttachmentProcessed(
			1L
		);

		inOrder.verify(
			_publisherAssetService
		).patchPublisherAssetAttachmentProcessed(
			3L
		);

		Mockito.verify(
			_publisherAssetService, Mockito.never()
		).fetchPublisherAsset(
			41L
		);
	}

	@Test
	public void testPostProductsLPKGIgnoresAttachmentsThatAreNotPackages()
		throws Exception {

		_whenPublisherAssets(
			_createPublisherAssetJSONObject(
				42L, _createAttachmentJSONObject(1L, "module.jar", false),
				_createAttachmentJSONObject(
					3L, "source.zip", false
				).put(
					"publisherAssetAttachmentType",
					new JSONObject(
					).put(
						"key", "sourceCode"
					)
				),
				_createAttachmentJSONObject(
					4L, "plugin.lpkg", false
				).put(
					"publisherAssetAttachmentType", "lpkg"
				)));

		List<String> entryNames = new ArrayList<>();

		Mockito.when(
			_commerceProductVirtualSettingsService.
				addProductVirtualSettingsFileEntry(
					ArgumentMatchers.any(File.class), ArgumentMatchers.eq(20L),
					ArgumentMatchers.eq("2025Q1-2025Q2"))
		).thenAnswer(
			invocation -> {
				File file = invocation.getArgument(0);

				try (ZipFile zipFile = new ZipFile(file)) {
					zipFile.stream(
					).forEach(
						zipEntry -> entryNames.add(zipEntry.getName())
					);
				}

				return null;
			}
		);

		_productsRestController.postProductsLPKG(null, 11L);

		Assertions.assertEquals(
			List.of("module.jar", "liferay-marketplace.properties"),
			entryNames);

		Mockito.verify(
			_publisherAssetService, Mockito.times(1)
		).downloadPublisherAssetAttachment(
			ArgumentMatchers.any(Path.class),
			ArgumentMatchers.any(JSONObject.class)
		);

		Mockito.verify(
			_publisherAssetService
		).patchPublisherAssetAttachmentProcessed(
			1L
		);

		Mockito.verify(
			_publisherAssetService, Mockito.never()
		).patchPublisherAssetAttachmentProcessed(
			3L
		);

		Mockito.verify(
			_publisherAssetService, Mockito.never()
		).patchPublisherAssetAttachmentProcessed(
			4L
		);
	}

	@Test
	public void testPostProductsLPKGReplacesAFileWithTheNewestAttachment()
		throws Exception {

		_whenPublisherAssets(
			_createPublisherAssetJSONObject(
				42L, _createAttachmentJSONObject(3L, "old.jar", false),
				_createAttachmentJSONObject(2L, "old.jar", true)));

		List<String> entryNames = new ArrayList<>();

		Mockito.when(
			_commerceProductVirtualSettingsService.
				addProductVirtualSettingsFileEntry(
					ArgumentMatchers.any(File.class), ArgumentMatchers.eq(20L),
					ArgumentMatchers.eq("2025Q1-2025Q2"))
		).thenAnswer(
			invocation -> {
				File file = invocation.getArgument(0);

				try (ZipFile zipFile = new ZipFile(file)) {
					zipFile.stream(
					).forEach(
						zipEntry -> entryNames.add(zipEntry.getName())
					);
				}

				return null;
			}
		);

		_productsRestController.postProductsLPKG(null, 11L);

		Assertions.assertEquals(
			List.of("old.jar", "liferay-marketplace.properties"), entryNames);

		Mockito.verify(
			_publisherAssetService
		).patchPublisherAssetAttachmentProcessed(
			3L
		);
	}

	@Test
	public void testPostProductsLPKGWithAttachmentWithoutFile()
		throws Exception {

		_whenPublisherAssets(
			_createPublisherAssetJSONObject(
				42L,
				new JSONObject(
				).put(
					"id", 5L
				).put(
					"processed", false
				)));

		_assertStatus(HttpStatus.BAD_REQUEST);

		Mockito.verify(
			_publisherAssetService, Mockito.never()
		).downloadPublisherAssetAttachment(
			ArgumentMatchers.any(Path.class),
			ArgumentMatchers.any(JSONObject.class)
		);

		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithCloudApp() throws Exception {
		Mockito.when(
			_commerceProductService.getProduct(11L)
		).thenReturn(
			_createProduct(WorkflowConstants.STATUS_APPROVED, "cloud")
		);

		_assertStatus(HttpStatus.BAD_REQUEST);

		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithCommaInVersionList() throws Exception {
		Assertions.assertEquals(
			"Acme Search - 74_2025Q2 - 42.lpkg",
			_getLPKGFileName("PRODUCT_ERC", "Acme Search", "74,2025Q2"));
	}

	@Test
	public void testPostProductsLPKGWithFreeApp() throws Exception {
		Assertions.assertNull(
			_getAppLicenseProperties(
				_createProductSpecification("price-model", "Free")));
	}

	@Test
	public void testPostProductsLPKGWithInvalidArchive() throws Exception {
		Mockito.when(
			_publisherAssetService.downloadPublisherAssetAttachment(
				ArgumentMatchers.any(Path.class),
				ArgumentMatchers.any(JSONObject.class))
		).thenAnswer(
			invocation -> {
				Path directoryPath = invocation.getArgument(0);

				_directoryPaths.add(directoryPath);

				return Files.writeString(
					directoryPath.resolve("attachment.tmp"), "jar"
				).toFile();
			}
		);

		_assertStatus(HttpStatus.BAD_REQUEST);

		_assertDirectoriesDeleted();
		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithInvalidCharactersInName()
		throws Exception {

		Assertions.assertEquals(
			"Acme Search (Beta) 2.0 - 2025Q1-2025Q2 - 42.lpkg",
			_getLPKGFileName(
				"PRODUCT_ERC", " Acme, Search; (Beta) \"2.0\"=  ",
				"2025Q1-2025Q2"));
		Assertions.assertEquals(
			"PRODUCT_ERC - 2025Q1-2025Q2 - 42.lpkg",
			_getLPKGFileName("PRODUCT_ERC", ",;=", "2025Q1-2025Q2"));
		Assertions.assertEquals(
			".. etc passwd - 2025Q1-2025Q2 - 42.lpkg",
			_getLPKGFileName("../etc/passwd", ",;=", "2025Q1-2025Q2"));
		Assertions.assertEquals(
			"11 - 2025Q1-2025Q2 - 42.lpkg",
			_getLPKGFileName(null, ",;=", "2025Q1-2025Q2"));
	}

	@Test
	public void testPostProductsLPKGWithLongName() throws Exception {
		Assertions.assertEquals(
			"a".repeat(100) + " - 2025Q1-2025Q2 - 42.lpkg",
			_getLPKGFileName("PRODUCT_ERC", "a".repeat(120), "2025Q1-2025Q2"));
	}

	@Test
	public void testPostProductsLPKGWithLongVersionList() throws Exception {
		Mockito.when(
			_liferayVersionService.getVersionList(
				ArgumentMatchers.any(), ArgumentMatchers.eq("2025 Q1,2025 Q2"))
		).thenReturn(
			"71,73,2023Q3,2024Q1,2024Q3,2025Q1,2025Q3,2026Q1,2026Q3,2027Q1," +
				"2027Q3,2028Q1,2028Q3"
		);

		_assertStatus(HttpStatus.BAD_REQUEST);

		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithOnlyProcessedAttachments()
		throws Exception {

		_whenPublisherAssets(
			_createPublisherAssetJSONObject(
				42L, _createAttachmentJSONObject(2L, "old.jar", true)));

		ResponseEntity<String> responseEntity =
			_productsRestController.postProductsLPKG(null, 11L);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(0, jsonObject.getInt("count"));

		_assertNoVirtualSettingsFileEntry();

		Mockito.verify(
			_liferayVersionService, Mockito.never()
		).getVersionKeys();
	}

	@Test
	public void testPostProductsLPKGWithPaidApp() throws Exception {
		Properties properties = _getAppLicenseProperties(
			_createProductSpecification("price-model", "Paid"));

		Assertions.assertEquals(
			"1.0.0", properties.getProperty("license-version"));
		Assertions.assertEquals(
			"PRODUCT_ERC", properties.getProperty("product-id"));
		Assertions.assertEquals(
			"1", properties.getProperty("product-version-id"));

		properties = _getAppLicenseProperties(
			_createProductSpecification("app-entry-uuid", "APP_ENTRY_UUID"),
			_createProductSpecification("price-model", "Paid"));

		Assertions.assertEquals(
			"APP_ENTRY_UUID", properties.getProperty("product-id"));
	}

	@Test
	public void testPostProductsLPKGWithPendingApp() throws Exception {
		Mockito.when(
			_commerceProductService.getProduct(11L)
		).thenReturn(
			_createProduct(WorkflowConstants.STATUS_PENDING, "dxp")
		);

		_assertStatus(HttpStatus.CONFLICT);

		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithUnknownProduct() throws Exception {
		Mockito.when(
			_commerceProductService.getProduct(11L)
		).thenThrow(
			new NoSuchProductException(
				"No product exists for commerce product ID 11")
		);

		_assertStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	public void testPostProductsLPKGWithUnknownVersion() throws Exception {
		Mockito.when(
			_liferayVersionService.getVersionList(
				ArgumentMatchers.any(), ArgumentMatchers.eq("2025 Q1,2025 Q2"))
		).thenThrow(
			new IllegalArgumentException(
				"No Liferay version exists with the name 2025 Q2")
		);

		_assertStatus(HttpStatus.BAD_REQUEST);

		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithoutDeployableFile() throws Exception {
		_whenPublisherAssets(
			_createPublisherAssetJSONObject(
				42L, _createAttachmentJSONObject(1L, "readme.txt", false)));

		_assertStatus(HttpStatus.BAD_REQUEST);

		_assertDirectoriesDeleted();
		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithoutPermission() throws Exception {
		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productsRestController.postProductsLPKG(null, 11L));

		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsLPKGWithoutVirtualSettings() throws Exception {
		Mockito.when(
			_commerceProductVirtualSettingsService.fetchProductVirtualSettings(
				11L)
		).thenReturn(
			null
		);

		_assertStatus(HttpStatus.CONFLICT);

		Mockito.verify(
			_publisherAssetService, Mockito.never()
		).getPublisherAssetJSONObjects(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyLong()
		);

		_assertNoVirtualSettingsFileEntry();
	}

	@Test
	public void testPostProductsSubmit() throws Exception {
		_productsRestController.postProductsSubmit(_jwt, _PRODUCT_ID, true);

		Mockito.verify(
			_commerceProductService
		).sendNewAppSubmittedNotification(
			_product, true
		);
	}

	@Test
	public void testPostProductsSubmitChecksProductPermission()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_productPermission
		).check(
			_jwt, _product
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productsRestController.postProductsSubmit(
				_jwt, _PRODUCT_ID, false));

		Mockito.verify(
			_commerceProductService, Mockito.never()
		).sendNewAppSubmittedNotification(
			ArgumentMatchers.any(), ArgumentMatchers.anyBoolean()
		);
	}

	@Test
	public void testPostProductsSubmitMissingProduct() throws Exception {
		Mockito.when(
			_commerceProductService.getProduct(_PRODUCT_ID)
		).thenThrow(
			new NoSuchProductException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productsRestController.postProductsSubmit(
				_jwt, _PRODUCT_ID, false));

		Mockito.verify(
			_commerceProductService, Mockito.never()
		).sendNewAppSubmittedNotification(
			ArgumentMatchers.any(), ArgumentMatchers.anyBoolean()
		);
	}

	private void _assertDirectoriesDeleted() {
		Assertions.assertFalse(_directoryPaths.isEmpty());

		for (Path directoryPath : _directoryPaths) {
			Assertions.assertFalse(Files.exists(directoryPath));
		}
	}

	private void _assertNoVirtualSettingsFileEntry() throws Exception {
		Mockito.verify(
			_commerceProductVirtualSettingsService, Mockito.never()
		).addProductVirtualSettingsFileEntry(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.any()
		);
	}

	private void _assertStatus(HttpStatus httpStatus) {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _productsRestController.postProductsLPKG(null, 11L));

		Assertions.assertEquals(
			httpStatus, responseStatusException.getStatusCode());
	}

	private JSONObject _createAttachmentJSONObject(
		long id, String name, boolean processed) {

		return new JSONObject(
		).put(
			"id", id
		).put(
			"processed", processed
		).put(
			"sourceCode",
			new JSONObject(
			).put(
				"link",
				new JSONObject(
				).put(
					"href", "/documents/" + id
				)
			).put(
				"name", name
			)
		);
	}

	private File _createJARFile(Path path) throws Exception {
		Manifest manifest = new Manifest();

		Attributes attributes = manifest.getMainAttributes();

		attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
		attributes.putValue("Bundle-SymbolicName", "com.acme.module");
		attributes.putValue("Bundle-Version", "1.2.3");

		JarOutputStream jarOutputStream = new JarOutputStream(
			Files.newOutputStream(path), manifest);

		jarOutputStream.close();

		return path.toFile();
	}

	private Product _createProduct(int code, String type) {
		Product product = new Product();

		product.setExternalReferenceCode("PRODUCT_ERC");
		product.setId(10L);
		product.setProductId(11L);
		product.setProductSpecifications(
			new ProductSpecification[] {
				_createProductSpecification("latest-version", "2.1"),
				_createProductSpecification("type", type)
			});

		Status status = new Status();

		status.setCode(code);

		product.setWorkflowStatusInfo(status);

		return product;
	}

	private ProductSpecification _createProductSpecification(
		String specificationKey, String value) {

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(specificationKey);
		productSpecification.setValue(Map.of("en_US", value));

		return productSpecification;
	}

	private JSONObject _createPublisherAssetJSONObject(
		long id, JSONObject... attachmentJSONObjects) {

		return new JSONObject(
		).put(
			"id", id
		).put(
			"publisherAssetToAttachment", new JSONArray(attachmentJSONObjects)
		).put(
			"r_productEntryToPublisherAsset_CPDefinitionId", 10L
		).put(
			"version", "2025 Q1,2025 Q2"
		);
	}

	private Properties _getAppLicenseProperties(
			ProductSpecification... productSpecifications)
		throws Exception {

		Product product = _createProduct(
			WorkflowConstants.STATUS_APPROVED, "dxp");

		product.setProductSpecifications(
			ArrayUtil.append(
				product.getProductSpecifications(), productSpecifications));

		Mockito.when(
			_commerceProductService.getProduct(11L)
		).thenReturn(
			product
		);

		List<Properties> propertiesList = new ArrayList<>();

		Mockito.when(
			_commerceProductVirtualSettingsService.
				addProductVirtualSettingsFileEntry(
					ArgumentMatchers.any(File.class), ArgumentMatchers.eq(20L),
					ArgumentMatchers.eq("2025Q1-2025Q2"))
		).thenAnswer(
			invocation -> {
				File file = invocation.getArgument(0);

				try (ZipFile zipFile = new ZipFile(file)) {
					ZipInputStream zipInputStream = new ZipInputStream(
						zipFile.getInputStream(zipFile.getEntry("module.jar")));

					ZipEntry zipEntry = null;

					while ((zipEntry = zipInputStream.getNextEntry()) != null) {
						if (!Objects.equals(
								zipEntry.getName(),
								"META-INF/marketplace.properties")) {

							continue;
						}

						Properties properties = new Properties();

						properties.load(zipInputStream);

						propertiesList.add(properties);
					}
				}

				return null;
			}
		);

		_productsRestController.postProductsLPKG(null, 11L);

		if (propertiesList.isEmpty()) {
			return null;
		}

		Assertions.assertEquals(1, propertiesList.size());

		return propertiesList.get(0);
	}

	private String _getLPKGFileName(
			String externalReferenceCode, String name, String versionList)
		throws Exception {

		Product product = _createProduct(
			WorkflowConstants.STATUS_APPROVED, "dxp");

		product.setExternalReferenceCode(externalReferenceCode);
		product.setName(Map.of("en_US", name));

		Mockito.when(
			_commerceProductService.getProduct(11L)
		).thenReturn(
			product
		);

		Mockito.when(
			_liferayVersionService.getVersionList(
				ArgumentMatchers.any(), ArgumentMatchers.eq("2025 Q1,2025 Q2"))
		).thenReturn(
			versionList
		);

		List<String> fileNames = new ArrayList<>();

		Mockito.when(
			_commerceProductVirtualSettingsService.
				addProductVirtualSettingsFileEntry(
					ArgumentMatchers.any(File.class), ArgumentMatchers.eq(20L),
					ArgumentMatchers.eq(versionList))
		).thenAnswer(
			invocation -> {
				File file = invocation.getArgument(0);

				fileNames.add(file.getName());

				return null;
			}
		);

		_productsRestController.postProductsLPKG(null, 11L);

		Assertions.assertEquals(1, fileNames.size());

		return fileNames.get(0);
	}

	private void _whenPublisherAssets(JSONObject... publisherAssetJSONObjects)
		throws Exception {

		Mockito.when(
			_publisherAssetService.getPublisherAssetJSONObjects(10L, 11L)
		).thenReturn(
			List.of(publisherAssetJSONObjects)
		);

		for (JSONObject publisherAssetJSONObject : publisherAssetJSONObjects) {
			Mockito.when(
				_publisherAssetService.fetchPublisherAsset(
					publisherAssetJSONObject.getLong("id"))
			).thenReturn(
				publisherAssetJSONObject
			);
		}
	}

	private static final long _PRODUCT_ID = 3000L;

	private final AdminPermission _adminPermission = Mockito.mock(
		AdminPermission.class);
	private final CommerceProductService _commerceProductService = Mockito.mock(
		CommerceProductService.class);
	private final CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService = Mockito.mock(
			CommerceProductVirtualSettingsService.class);
	private final List<Path> _directoryPaths = new ArrayList<>();
	private final Jwt _jwt = Mockito.mock(Jwt.class);
	private final LiferayVersionService _liferayVersionService = Mockito.mock(
		LiferayVersionService.class);
	private final Product _product = new Product();
	private final ProductPermission _productPermission = Mockito.mock(
		ProductPermission.class);
	private final ProductsRestController _productsRestController =
		new ProductsRestController();
	private final PublisherAssetService _publisherAssetService = Mockito.mock(
		PublisherAssetService.class);

}