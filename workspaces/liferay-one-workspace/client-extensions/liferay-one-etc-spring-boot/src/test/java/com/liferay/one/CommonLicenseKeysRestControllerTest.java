/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.exception.CommonLicenseKeyEntitlementException;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.CommonLicenseKeyPermission;
import com.liferay.one.service.CommonLicenseKeyService;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.nio.charset.StandardCharsets;

import java.time.Instant;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Allen Ziegenfus
 */
public class CommonLicenseKeysRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		_commonLicenseKeyPermission = Mockito.mock(
			CommonLicenseKeyPermission.class);
		_commonLicenseKeyService = Mockito.mock(CommonLicenseKeyService.class);

		_commonLicenseKeysRestController =
			new CommonLicenseKeysRestController();

		ReflectionTestUtils.setField(
			_commonLicenseKeysRestController, "_adminPermission",
			Mockito.mock(AdminPermission.class));
		ReflectionTestUtils.setField(
			_commonLicenseKeysRestController, "_commonLicenseKeyPermission",
			_commonLicenseKeyPermission);
		ReflectionTestUtils.setField(
			_commonLicenseKeysRestController, "_commonLicenseKeyService",
			_commonLicenseKeyService);
	}

	@Test
	public void testDeleteCommonLicenseKey() throws Exception {
		_commonLicenseKeysRestController.deleteCommonLicenseKey(null, 5L);

		Mockito.verify(
			_commonLicenseKeyService
		).deleteCommonLicenseKey(
			5L
		);
	}

	@Test
	public void testGetCommonLicenseKeys() throws Exception {
		JSONObject pageJSONObject = new JSONObject(
		).put(
			"totalCount", 1
		);

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKeysPage(
				null, null, 1, 20, "COMMERCE", null)
		).thenReturn(
			pageJSONObject
		);

		ResponseEntity<String> responseEntity =
			_commonLicenseKeysRestController.getCommonLicenseKeys(
				null, null, 1, 20, "COMMERCE", null);

		Assertions.assertEquals(
			pageJSONObject.toString(), responseEntity.getBody());

		HttpHeaders httpHeaders = responseEntity.getHeaders();

		Assertions.assertEquals(
			MediaType.APPLICATION_JSON, httpHeaders.getContentType());

		Mockito.verify(
			_commonLicenseKeyPermission
		).check(
			"commerce", null
		);
	}

	@Test
	public void testGetCommonLicenseKeysDownload() throws Exception {
		JSONObject jsonObject = new JSONObject(
		).put(
			"fileContent", "<license/>"
		).put(
			"fileName", "commerce-prod.xml"
		).put(
			"productFamily",
			new JSONObject(
			).put(
				"key", "commerce"
			)
		);

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKey(5L)
		).thenReturn(
			jsonObject
		);

		ResponseEntity<String> responseEntity =
			_commonLicenseKeysRestController.getCommonLicenseKeysDownload(
				null, 5L);

		Assertions.assertEquals("<license/>", responseEntity.getBody());

		HttpHeaders httpHeaders = responseEntity.getHeaders();

		Assertions.assertEquals(
			"attachment; filename=\"commerce-prod.xml\"",
			httpHeaders.getFirst(HttpHeaders.CONTENT_DISPOSITION));
		Assertions.assertEquals(
			MediaType.APPLICATION_XML, httpHeaders.getContentType());

		Mockito.verify(
			_commonLicenseKeyPermission
		).check(
			"commerce", null
		);
	}

	@Test
	public void testGetCommonLicenseKeysDownloadEscapesQuotesInTheFileName()
		throws Exception {

		JSONObject jsonObject = new JSONObject(
		).put(
			"fileContent", "<license/>"
		).put(
			"fileName", "commerce \"prod\".xml"
		).put(
			"productFamily",
			new JSONObject(
			).put(
				"key", "commerce"
			)
		);

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKey(5L)
		).thenReturn(
			jsonObject
		);

		ResponseEntity<String> responseEntity =
			_commonLicenseKeysRestController.getCommonLicenseKeysDownload(
				null, 5L);

		Assertions.assertEquals("<license/>", responseEntity.getBody());

		HttpHeaders httpHeaders = responseEntity.getHeaders();

		Assertions.assertEquals(
			"attachment; filename=\"commerce \\\"prod\\\".xml\"",
			httpHeaders.getFirst(HttpHeaders.CONTENT_DISPOSITION));
		Assertions.assertEquals(
			MediaType.APPLICATION_XML, httpHeaders.getContentType());

		Mockito.verify(
			_commonLicenseKeyPermission
		).check(
			"commerce", null
		);
	}

	@Test
	public void testGetCommonLicenseKeysDownloadRejectsProductionWhenNonproductionOnly()
		throws Exception {

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKey(5L)
		).thenReturn(
			_createEnterpriseSearchJSONObject("production")
		);

		Mockito.when(
			_commonLicenseKeyPermission.check("enterpriseSearch", null)
		).thenReturn(
			"nonProduction"
		);

		Assertions.assertThrows(
			CommonLicenseKeyEntitlementException.class,
			() -> _commonLicenseKeysRestController.getCommonLicenseKeysDownload(
				null, 5L));
	}

	@Test
	public void testGetCommonLicenseKeysDownloadRejectsWithoutEntitlement()
		throws Exception {

		JSONObject jsonObject = new JSONObject(
		).put(
			"fileContent", "<license/>"
		).put(
			"fileName", "commerce-prod.xml"
		).put(
			"productFamily",
			new JSONObject(
			).put(
				"key", "commerce"
			)
		);

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKey(5L)
		).thenReturn(
			jsonObject
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_commonLicenseKeyPermission
		).check(
			"commerce", null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _commonLicenseKeysRestController.getCommonLicenseKeysDownload(
				null, 5L));
	}

	@Test
	public void testGetCommonLicenseKeysDownloadWhenNonproductionOnly()
		throws Exception {

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKey(5L)
		).thenReturn(
			_createEnterpriseSearchJSONObject("nonProduction")
		);

		Mockito.when(
			_commonLicenseKeyPermission.check("enterpriseSearch", null)
		).thenReturn(
			"nonProduction"
		);

		ResponseEntity<String> responseEntity =
			_commonLicenseKeysRestController.getCommonLicenseKeysDownload(
				null, 5L);

		Assertions.assertEquals("{}", responseEntity.getBody());
	}

	@Test
	public void testGetCommonLicenseKeysRejectsLargePageSize()
		throws Exception {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _commonLicenseKeysRestController.getCommonLicenseKeys(
					null, null, 1, 101, "COMMERCE", null));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verify(
			_commonLicenseKeyService, Mockito.never()
		).getCommonLicenseKeysPage(
			Mockito.any(), Mockito.any(), Mockito.anyInt(), Mockito.anyInt(),
			Mockito.anyString(), Mockito.any()
		);
	}

	@Test
	public void testGetCommonLicenseKeysRejectsUnparsableDate()
		throws Exception {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _commonLicenseKeysRestController.getCommonLicenseKeys(
					null, "2027-08-22' or 1 eq 1", 1, 20, "ENTERPRISE_SEARCH",
					"2026-08-23T00:00:00.000Z"));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verify(
			_commonLicenseKeyService, Mockito.never()
		).getCommonLicenseKeysPage(
			Mockito.any(), Mockito.any(), Mockito.anyInt(), Mockito.anyInt(),
			Mockito.anyString(), Mockito.any()
		);
	}

	@Test
	public void testGetCommonLicenseKeysWhenNonproductionOnly()
		throws Exception {

		JSONObject pageJSONObject = new JSONObject(
		).put(
			"totalCount", 1
		);

		Mockito.when(
			_commonLicenseKeyPermission.check("enterpriseSearch", null)
		).thenReturn(
			"nonProduction"
		);

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKeysPage(
				null, "nonProduction", 1, 20, "ENTERPRISE_SEARCH", null)
		).thenReturn(
			pageJSONObject
		);

		ResponseEntity<String> responseEntity =
			_commonLicenseKeysRestController.getCommonLicenseKeys(
				null, null, 1, 20, "ENTERPRISE_SEARCH", null);

		Assertions.assertEquals(
			pageJSONObject.toString(), responseEntity.getBody());
	}

	@Test
	public void testGetCommonLicenseKeysWhenTermHasOffset() throws Exception {
		JSONObject pageJSONObject = new JSONObject(
		).put(
			"totalCount", 2
		);

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKeysPage(
				Instant.parse("2027-08-21T22:00:00Z"), null, 1, 20,
				"ENTERPRISE_SEARCH", null)
		).thenReturn(
			pageJSONObject
		);

		ResponseEntity<String> responseEntity =
			_commonLicenseKeysRestController.getCommonLicenseKeys(
				null, "2027-08-22T00:00:00+02:00", 1, 20, "ENTERPRISE_SEARCH",
				null);

		Assertions.assertEquals(
			pageJSONObject.toString(), responseEntity.getBody());
	}

	@Test
	public void testGetCommonLicenseKeysWhenTermIsSet() throws Exception {
		JSONObject pageJSONObject = new JSONObject(
		).put(
			"totalCount", 3
		);

		Mockito.when(
			_commonLicenseKeyService.getCommonLicenseKeysPage(
				Instant.parse("2027-08-22T00:00:00Z"), null, 1, 20,
				"ENTERPRISE_SEARCH", Instant.parse("2026-08-23T00:00:00Z"))
		).thenReturn(
			pageJSONObject
		);

		ResponseEntity<String> responseEntity =
			_commonLicenseKeysRestController.getCommonLicenseKeys(
				null, "2027-08-22T00:00:00.000Z", 1, 20, "ENTERPRISE_SEARCH",
				"2026-08-23T00:00:00.000Z");

		Assertions.assertEquals(
			pageJSONObject.toString(), responseEntity.getBody());
	}

	@Test
	public void testPostCommonLicenseKeys() throws Exception {
		MultipartFile multipartFile = new MockMultipartFile(
			"files", "commerce.xml", "text/xml",
			"<license/>".getBytes(StandardCharsets.UTF_8));

		_commonLicenseKeysRestController.postCommonLicenseKeys(
			null, "COMMERCE", new MultipartFile[] {multipartFile});

		Mockito.verify(
			_commonLicenseKeyService
		).addCommonLicenseKey(
			"<license/>", "commerce.xml", 10L, "COMMERCE"
		);
	}

	@Test
	public void testPostCommonLicenseKeysRejectsDuplicate() throws Exception {
		Mockito.when(
			_commonLicenseKeyService.hasCommonLicenseKey("commerce.xml")
		).thenReturn(
			true
		);

		MultipartFile multipartFile = new MockMultipartFile(
			"files", "commerce.xml", "text/xml",
			"<license/>".getBytes(StandardCharsets.UTF_8));

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _commonLicenseKeysRestController.postCommonLicenseKeys(
					null, "COMMERCE", new MultipartFile[] {multipartFile}));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verify(
			_commonLicenseKeyService, Mockito.never()
		).addCommonLicenseKey(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyLong(),
			Mockito.anyString()
		);
	}

	@Test
	public void testPostCommonLicenseKeysRejectsUnparsableFile()
		throws Exception {

		Mockito.doThrow(
			new IllegalArgumentException()
		).when(
			_commonLicenseKeyService
		).addCommonLicenseKey(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyLong(),
			Mockito.anyString()
		);

		MultipartFile multipartFile = new MockMultipartFile(
			"files", "commerce.xml", "text/xml",
			"garbage".getBytes(StandardCharsets.UTF_8));

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _commonLicenseKeysRestController.postCommonLicenseKeys(
					null, "COMMERCE", new MultipartFile[] {multipartFile}));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());
	}

	private JSONObject _createEnterpriseSearchJSONObject(
		String environmentType) {

		return new JSONObject(
		).put(
			"environmentType",
			new JSONObject(
			).put(
				"key", environmentType
			)
		).put(
			"fileContent", "{}"
		).put(
			"fileName", "es.json"
		).put(
			"productFamily",
			new JSONObject(
			).put(
				"key", "enterpriseSearch"
			)
		);
	}

	private CommonLicenseKeyPermission _commonLicenseKeyPermission;
	private CommonLicenseKeyService _commonLicenseKeyService;
	private CommonLicenseKeysRestController _commonLicenseKeysRestController;

}