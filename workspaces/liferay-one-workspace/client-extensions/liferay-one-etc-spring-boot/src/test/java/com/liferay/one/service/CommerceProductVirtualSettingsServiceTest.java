/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettings;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Page;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductVirtualSettingsFileEntryResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductVirtualSettingsResource;
import com.liferay.one.model.PublisherAssetAttachment;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;

import java.net.InetSocketAddress;

import java.nio.charset.StandardCharsets;

import java.security.MessageDigest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import org.json.JSONObject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ryan Schuhler
 */
@DisplayName(
	"[SVC-COMMERCEPRODUCTVIRTUALSETTINGSSERVICE] " +
		"CommerceProductVirtualSettingsService"
)
public class CommerceProductVirtualSettingsServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ProductVirtualSettingsResource.Builder
			productVirtualSettingsResourceBuilder = Mockito.mock(
				ProductVirtualSettingsResource.Builder.class,
				Mockito.RETURNS_SELF);

		Mockito.when(
			productVirtualSettingsResourceBuilder.build()
		).thenReturn(
			_productVirtualSettingsResource
		);

		_productVirtualSettingsResourceMockedStatic = Mockito.mockStatic(
			ProductVirtualSettingsResource.class);

		_productVirtualSettingsResourceMockedStatic.when(
			ProductVirtualSettingsResource::builder
		).thenReturn(
			productVirtualSettingsResourceBuilder
		);

		ProductVirtualSettingsFileEntryResource.Builder
			productVirtualSettingsFileEntryResourceBuilder = Mockito.mock(
				ProductVirtualSettingsFileEntryResource.Builder.class,
				Mockito.RETURNS_SELF);

		Mockito.when(
			productVirtualSettingsFileEntryResourceBuilder.build()
		).thenReturn(
			_productVirtualSettingsFileEntryResource
		);

		_productVirtualSettingsFileEntryResourceMockedStatic =
			Mockito.mockStatic(ProductVirtualSettingsFileEntryResource.class);

		_productVirtualSettingsFileEntryResourceMockedStatic.when(
			ProductVirtualSettingsFileEntryResource::builder
		).thenReturn(
			productVirtualSettingsFileEntryResourceBuilder
		);

		_httpServer = HttpServer.create(new InetSocketAddress(0), 0);

		_httpServer.createContext(
			"/documents",
			httpExchange -> {
				_authorizations.add(
					httpExchange.getRequestHeaders(
					).getFirst(
						HttpHeaders.AUTHORIZATION
					));

				byte[] bytes = _assetBytes;

				httpExchange.sendResponseHeaders(
					_assetStatusCode, bytes.length);

				try (OutputStream outputStream =
						httpExchange.getResponseBody()) {

					outputStream.write(bytes);
				}
			});

		_httpServer.start();

		InetSocketAddress inetSocketAddress = _httpServer.getAddress();

		ReflectionTestUtils.setField(
			_commerceProductVirtualSettingsService, "lxcDXPMainDomain",
			"localhost:" + inetSocketAddress.getPort());

		ReflectionTestUtils.setField(
			_commerceProductVirtualSettingsService,
			"_publisherAssetAttachmentService",
			_publisherAssetAttachmentService);
	}

	@AfterEach
	public void tearDown() {
		_httpServer.stop(0);

		_productVirtualSettingsFileEntryResourceMockedStatic.close();
		_productVirtualSettingsResourceMockedStatic.close();
	}

	@Test
	public void testFetchByIdReturnsMatchingEntry() throws Exception {
		_whenFileEntries(
			_createProductVirtualSettingsFileEntry(1L, "7.3"),
			_createProductVirtualSettingsFileEntry(2L, "7.4"));

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(10L, 2L);

		Assertions.assertEquals(2L, productVirtualSettingsFileEntry.getId());

		Assertions.assertNull(
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(10L, 3L));
	}

	@Test
	public void testFetchByVersionMatchesTheQuarterlyRelease()
		throws Exception {

		_whenFileEntries(
			_createProductVirtualSettingsFileEntry(1L, "2024.Q4,2025.Q1"),
			_createProductVirtualSettingsFileEntry(2L, "2025.q2, 2025.q3"));

		_assertFetchByVersion(1L, "2025.Q1.3");
		_assertFetchByVersion(1L, "2025.Q1.12 LTS");
		_assertFetchByVersion(1L, "2025.q1.12-lts");
		_assertFetchByVersion(2L, "2025.Q3.10");
	}

	@Test
	public void testFetchByVersionPrefersTheClosestRelease() throws Exception {
		_whenFileEntries(
			_createProductVirtualSettingsFileEntry(1L, "2024.Q1+"),
			_createProductVirtualSettingsFileEntry(2L, "2025.Q1+"),
			_createProductVirtualSettingsFileEntry(3L, "2025.Q3"));

		_assertFetchByVersion(1L, "2024.Q4.0");
		_assertFetchByVersion(2L, "2025.Q4.1");
		_assertFetchByVersion(3L, "2025.Q3.2");
	}

	@Test
	public void testFetchByVersionPrefersTheNewestPackage() throws Exception {
		_whenFileEntries(
			_createProductVirtualSettingsFileEntry(2L, "2025.Q1"),
			_createProductVirtualSettingsFileEntry(5L, "2025.Q1"),
			_createProductVirtualSettingsFileEntry(3L, "2025.Q1+"));

		_assertFetchByVersion(5L, "2025.Q1.4");
	}

	@Test
	public void testFetchByVersionReturnsNullWithoutACompatiblePackage()
		throws Exception {

		_whenFileEntries();

		_assertFetchByVersion(null, "2025.Q1.3");

		_whenFileEntries(
			_createProductVirtualSettingsFileEntry(1L, "7.4"),
			_createProductVirtualSettingsFileEntry(2L, "2025.Q2"),
			_createProductVirtualSettingsFileEntry(3L, "2025.Q3+"),
			_createProductVirtualSettingsFileEntry(4L, null));

		_assertFetchByVersion(null, "2025.Q1.3");
		_assertFetchByVersion(null, "7.4.13");
		_assertFetchByVersion(null, null);
	}

	@Test
	public void testGetAssetHttpResponseThrowsOnErrorStatus() {
		_assetStatusCode = 404;

		IOException ioException = Assertions.assertThrows(
			IOException.class,
			() -> _commerceProductVirtualSettingsService.getAssetHttpResponse(
				"/documents/missing"));

		Assertions.assertEquals(
			"Unable to download /documents/missing 404",
			ioException.getMessage());
	}

	@Test
	public void testGetEntriesWithoutVirtualSettingsReturnsEmptyList()
		throws Exception {

		Mockito.when(
			_productVirtualSettingsResource.getProductIdProductVirtualSettings(
				10L)
		).thenReturn(
			null
		);

		Assertions.assertTrue(
			_commerceProductVirtualSettingsService.
				getProductVirtualSettingsFileEntries(
					10L
				).isEmpty());

		Mockito.verifyNoInteractions(_productVirtualSettingsFileEntryResource);
	}

	@Test
	public void testGetSHA256ChecksumCalculatesWhenTheLookupFails()
		throws Exception {

		Mockito.when(
			_publisherAssetAttachmentService.fetchPublisherAssetAttachment(300L)
		).thenThrow(
			new RuntimeException()
		);

		Assertions.assertEquals(
			_getSHA256Checksum(_assetBytes),
			_commerceProductVirtualSettingsService.getSHA256Checksum(
				_createProductVirtualSettingsFileEntry(
					300L, "/documents/asset", null)));
	}

	@Test
	public void testGetSHA256ChecksumCalculatesWithoutAnAttachment()
		throws Exception {

		_assetBytes = new byte[20000];

		Arrays.fill(_assetBytes, (byte)'a');

		Assertions.assertEquals(
			_getSHA256Checksum(_assetBytes),
			_commerceProductVirtualSettingsService.getSHA256Checksum(
				_createProductVirtualSettingsFileEntry(
					300L, "/documents/asset", null)));

		Assertions.assertEquals(List.of("Bearer test"), _authorizations);

		Mockito.verify(
			_publisherAssetAttachmentService, Mockito.never()
		).updatePublisherAssetAttachment(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testGetSHA256ChecksumReturnsTheStoredChecksum()
		throws Exception {

		Mockito.when(
			_publisherAssetAttachmentService.fetchPublisherAssetAttachment(300L)
		).thenReturn(
			new PublisherAssetAttachment(
				new JSONObject(
				).put(
					"id", 2L
				).put(
					"sha256Checksum", "stored"
				))
		);

		Assertions.assertEquals(
			"stored",
			_commerceProductVirtualSettingsService.getSHA256Checksum(
				_createProductVirtualSettingsFileEntry(
					300L, "/documents/asset", null)));

		Assertions.assertTrue(_authorizations.isEmpty());

		Mockito.verify(
			_publisherAssetAttachmentService, Mockito.never()
		).updatePublisherAssetAttachment(
			ArgumentMatchers.any(), ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testGetSHA256ChecksumStoresTheCalculatedChecksum()
		throws Exception {

		Mockito.when(
			_publisherAssetAttachmentService.fetchPublisherAssetAttachment(300L)
		).thenReturn(
			new PublisherAssetAttachment(
				new JSONObject(
				).put(
					"id", 2L
				))
		);

		String sha256Checksum = _getSHA256Checksum(_assetBytes);

		Assertions.assertEquals(
			sha256Checksum,
			_commerceProductVirtualSettingsService.getSHA256Checksum(
				_createProductVirtualSettingsFileEntry(
					300L, "/documents/asset", null)));

		JSONObject jsonObject = _verifyUpdatePublisherAssetAttachment(2L);

		Assertions.assertEquals(
			sha256Checksum, jsonObject.getString("sha256Checksum"));
	}

	private void _assertFetchByVersion(Long expectedId, String dxpVersion)
		throws Exception {

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(10L, dxpVersion);

		if (expectedId == null) {
			Assertions.assertNull(productVirtualSettingsFileEntry, dxpVersion);

			return;
		}

		Assertions.assertEquals(
			expectedId, productVirtualSettingsFileEntry.getId(), dxpVersion);
	}

	private ProductVirtualSettingsFileEntry
		_createProductVirtualSettingsFileEntry(long id, String version) {

		return _createProductVirtualSettingsFileEntry(id, null, version);
	}

	private ProductVirtualSettingsFileEntry
		_createProductVirtualSettingsFileEntry(
			long id, String src, String version) {

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			new ProductVirtualSettingsFileEntry();

		productVirtualSettingsFileEntry.setId(id);
		productVirtualSettingsFileEntry.setSrc(src);
		productVirtualSettingsFileEntry.setVersion(version);

		return productVirtualSettingsFileEntry;
	}

	private String _getSHA256Checksum(byte[] bytes) throws Exception {
		MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

		HexFormat hexFormat = HexFormat.of();

		return hexFormat.formatHex(messageDigest.digest(bytes));
	}

	private JSONObject _verifyUpdatePublisherAssetAttachment(
			long publisherAssetAttachmentId)
		throws Exception {

		ArgumentCaptor<JSONObject> jsonObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_publisherAssetAttachmentService
		).updatePublisherAssetAttachment(
			jsonObjectArgumentCaptor.capture(),
			ArgumentMatchers.eq(publisherAssetAttachmentId)
		);

		return jsonObjectArgumentCaptor.getValue();
	}

	private void _whenFileEntries(
			ProductVirtualSettingsFileEntry...
				productVirtualSettingsFileEntries)
		throws Exception {

		ProductVirtualSettings productVirtualSettings =
			new ProductVirtualSettings();

		productVirtualSettings.setId(20L);

		Mockito.when(
			_productVirtualSettingsResource.getProductIdProductVirtualSettings(
				10L)
		).thenReturn(
			productVirtualSettings
		);

		Page<ProductVirtualSettingsFileEntry> page = Mockito.mock(Page.class);

		Mockito.when(
			page.getItems()
		).thenReturn(
			Arrays.asList(productVirtualSettingsFileEntries)
		);

		Mockito.when(
			_productVirtualSettingsFileEntryResource.
				getProductVirtualSettingIdProductVirtualSettingsFileEntriesPage(
					ArgumentMatchers.eq(20L),
					ArgumentMatchers.any(Pagination.class))
		).thenReturn(
			page
		);
	}

	private byte[] _assetBytes = "asset".getBytes(StandardCharsets.UTF_8);
	private int _assetStatusCode = 200;
	private final List<String> _authorizations = new ArrayList<>();

	private final CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService =
			new CommerceProductVirtualSettingsService() {
				{
					lxcDXPServerProtocol = "http";
				}

				@Override
				protected String getAuthorization() {
					return "Bearer test";
				}

				@Override
				protected String getDXPEndpointAddress() {
					return "localhost:8080";
				}

			};

	private HttpServer _httpServer;
	private final ProductVirtualSettingsFileEntryResource
		_productVirtualSettingsFileEntryResource = Mockito.mock(
			ProductVirtualSettingsFileEntryResource.class);
	private MockedStatic<ProductVirtualSettingsFileEntryResource>
		_productVirtualSettingsFileEntryResourceMockedStatic;
	private final ProductVirtualSettingsResource
		_productVirtualSettingsResource = Mockito.mock(
			ProductVirtualSettingsResource.class);
	private MockedStatic<ProductVirtualSettingsResource>
		_productVirtualSettingsResourceMockedStatic;
	private final PublisherAssetAttachmentService
		_publisherAssetAttachmentService = Mockito.mock(
			PublisherAssetAttachmentService.class);

}