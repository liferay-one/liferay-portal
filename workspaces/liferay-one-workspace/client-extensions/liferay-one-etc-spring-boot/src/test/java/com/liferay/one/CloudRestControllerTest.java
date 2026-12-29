/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.exception.ActivationCodeAlreadyUsedException;
import com.liferay.one.exception.CloudNativeEntitlementException;
import com.liferay.one.exception.EnvironmentAlreadyActivatedException;
import com.liferay.one.exception.EnvironmentProfileEntitlementException;
import com.liferay.one.exception.EnvironmentTypeEntitlementException;
import com.liferay.one.exception.ExpiredActivationTokenException;
import com.liferay.one.exception.NoSuchActivationCodeException;
import com.liferay.one.exception.ProjectNotFoundException;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.license.LicenseKeyGenerator;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Project;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CloudActivationRequestService;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.ContractService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentQuotaService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.service.ProductVersionService;
import com.liferay.one.util.JWTSignatureValidator;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import java.lang.reflect.UndeclaredThrowableException;

import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;

import java.security.KeyPair;
import java.security.KeyPairGenerator;

import java.text.ParseException;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * @author Amos Fong
 */
public class CloudRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		_cloudRestController = new CloudRestController();

		_accountService = Mockito.mock(AccountService.class);
		_adminPermission = Mockito.mock(AdminPermission.class);
		_cloudActivationRequestService = Mockito.mock(
			CloudActivationRequestService.class);
		_commerceProductService = Mockito.mock(CommerceProductService.class);
		_commerceProductVirtualSettingsService = Mockito.mock(
			CommerceProductVirtualSettingsService.class);
		_commerceSkuService = Mockito.mock(CommerceSkuService.class);
		_contractService = Mockito.mock(ContractService.class);
		_entitlementService = Mockito.mock(EntitlementService.class);
		_environmentActivationPermission = Mockito.mock(
			EnvironmentActivationPermission.class);
		_environmentService = Mockito.mock(EnvironmentService.class);

		_environmentQuotaService = new EnvironmentQuotaService();

		ReflectionTestUtils.setField(
			_environmentQuotaService, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			_environmentQuotaService, "_environmentService",
			_environmentService);

		_licenseKeyExporter = Mockito.mock(LicenseKeyExporter.class);
		_jwtSignatureValidator = Mockito.mock(JWTSignatureValidator.class);
		_licenseKeyGenerator = Mockito.mock(LicenseKeyGenerator.class);

		_productVersionService = Mockito.mock(ProductVersionService.class);

		Mockito.when(
			_productVersionService.isQuarterlyPatchVersion(
				"dxp", "DXP 2025.Q3.1")
		).thenReturn(
			true
		);

		Account account = new Account();

		account.setName("Acme");

		Mockito.when(
			_commerceSkuService.fetchProductId(_SKU_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_C_PRODUCT_ID
		);

		Mockito.when(
			_accountService.fetchAccount(_ACCOUNT_ID)
		).thenReturn(
			account
		);

		Mockito.when(
			_licenseKeyExporter.aggregateXMLs(ArgumentMatchers.any())
		).thenReturn(
			"<licenses />"
		);

		Mockito.when(
			_environmentActivationPermission.check(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createProject()
		);

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createProject()
		);

		ReflectionTestUtils.setField(
			_cloudRestController, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_adminPermission", _adminPermission);
		ReflectionTestUtils.setField(
			_cloudRestController, "_jwtSignatureValidator",
			_jwtSignatureValidator);
		ReflectionTestUtils.setField(
			_cloudRestController, "_cloudActivationRequestService",
			_cloudActivationRequestService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_commerceProductVirtualSettingsService",
			_commerceProductVirtualSettingsService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_commerceSkuService", _commerceSkuService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_contractService", _contractService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_entitlementService", _entitlementService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_environmentActivationPermission",
			_environmentActivationPermission);
		ReflectionTestUtils.setField(
			_cloudRestController, "_environmentQuotaService",
			_environmentQuotaService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_environmentService", _environmentService);
		ReflectionTestUtils.setField(
			_cloudRestController, "_keyedLock", new KeyedLock());
		ReflectionTestUtils.setField(
			_cloudRestController, "_licenseKeyExporter", _licenseKeyExporter);
		ReflectionTestUtils.setField(
			_cloudRestController, "_licenseKeyGenerator", _licenseKeyGenerator);
		ReflectionTestUtils.setField(
			_cloudRestController, "_productVersionService",
			_productVersionService);
	}

	@Test
	public void testGetEnvironmentsEntitlementsDeduplicatesProducts()
		throws Exception {

		_mockCloudEnabledProduct();

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createProductEntitlement(
					_CONTRACT_ID, 1L, _SKU_EXTERNAL_REFERENCE_CODE, null),
				_createProductEntitlement(
					_CONTRACT_ID, 2L, _SKU_EXTERNAL_REFERENCE_CODE, null))
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getEnvironmentsEntitlements(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray jsonArray = jsonObject.getJSONArray("subscriptions");

		Assertions.assertEquals(1, jsonArray.length());
	}

	@Test
	public void testGetEnvironmentsEntitlementsPrefersActiveEntitlement()
		throws Exception {

		_mockCloudEnabledProduct();

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createProductEntitlement(
					_CONTRACT_ID, 1L, _SKU_EXTERNAL_REFERENCE_CODE,
					EntitlementConstants.TERMINATION_STATUS_TERMINATED),
				_createProductEntitlement(
					_CONTRACT_ID, 2L, _SKU_EXTERNAL_REFERENCE_CODE, null))
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getEnvironmentsEntitlements(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray jsonArray = jsonObject.getJSONArray("subscriptions");

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject subscriptionJSONObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			2L, subscriptionJSONObject.getLong("entitlementId"));
	}

	@Test
	public void testGetEnvironmentsEntitlementsRejectsUnauthorizedProject()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_environmentActivationPermission.check(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenThrow(
			new PrincipalException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _cloudRestController.getEnvironmentsEntitlements(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getActiveEntitlements(
			Mockito.anyString()
		);
	}

	@Test
	public void testGetEnvironmentsEntitlementsReturnsNotFound()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			null
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getEnvironmentsEntitlements(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseEntity.getStatusCode());
	}

	@Test
	public void testGetEnvironmentsEntitlementsReturnsSubscriptions()
		throws Exception {

		_mockCloudEnabledProduct();

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createProductEntitlement(
					_CONTRACT_ID, 7L, _SKU_EXTERNAL_REFERENCE_CODE, null))
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getEnvironmentsEntitlements(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray jsonArray = jsonObject.getJSONArray("subscriptions");

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject subscriptionJSONObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			7L, subscriptionJSONObject.getLong("entitlementId"));
		Assertions.assertEquals(
			_PRODUCT_EXTERNAL_REFERENCE_CODE,
			subscriptionJSONObject.getString("productExternalReferenceCode"));
	}

	@Test
	public void testGetManifestJSONObjectAcceptsMigratedEntitlementName()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertTrue(jsonObject.has("licenseXML"));
	}

	@Test
	public void testGetManifestJSONObjectIgnoresNonproductionSizing()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEntitlement(
					EntitlementConstants.NAME_PRODUCTION_PODS, 5))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_NONPRODUCTION));

		Assertions.assertEquals(1, jsonObject.getInt("maxClusterNodes"));
	}

	@Test
	public void testGetManifestJSONObjectIgnoresOtherProjectEntitlements()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(_ACCOUNT_ID)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEntitlement(
					EntitlementConstants.NAME_PRODUCTION_PODS, 9))
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEntitlement(
					EntitlementConstants.NAME_PRODUCTION_PODS, 3))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(3, jsonObject.getInt("maxClusterNodes"));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getActiveEntitlements(
			Mockito.anyLong()
		);
	}

	@Test
	public void testGetManifestJSONObjectNamesProductByEnvironmentType()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1))
		);

		_getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_NONPRODUCTION));

		_verifyDXPLicenseXML(
			"DXP Development", "DXP Development",
			LicenseConstants.TYPE_DEVELOPER, 5, "DXP Development",
			StringPool.BLANK);

		Mockito.clearInvocations(_licenseKeyExporter);

		_getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		_verifyDXPLicenseXML(
			"Cloud Native", "DXP Production (Virtual Cluster)",
			LicenseConstants.TYPE_VIRTUAL_CLUSTER, 0, "DXP Production",
			"Sizing 4");

		Mockito.clearInvocations(_licenseKeyExporter);

		_getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_UAT));

		_verifyDXPLicenseXML(
			"Cloud Native", "DXP UAT (Virtual Cluster)",
			LicenseConstants.TYPE_VIRTUAL_CLUSTER, 0, "DXP UAT", "Sizing 4");
	}

	@Test
	public void testGetManifestJSONObjectReportsAddOnTerminationStatus()
		throws Exception {

		_mockCloudEnabledProduct();

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createProductEntitlement(
					_CONTRACT_ID, 5L, _SKU_EXTERNAL_REFERENCE_CODE,
					EntitlementConstants.TERMINATION_STATUS_TERMINATED))
		);

		Mockito.when(
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(
					Mockito.anyLong(), Mockito.anyString())
		).thenReturn(
			new ProductVirtualSettingsFileEntry()
		);

		RequestContextHolder.setRequestAttributes(
			new ServletRequestAttributes(new MockHttpServletRequest()));

		JSONObject jsonObject = null;

		try {
			jsonObject = _getManifestJSONObject(
				_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));
		}
		finally {
			RequestContextHolder.resetRequestAttributes();
		}

		JSONArray jsonArray = jsonObject.getJSONArray("add-ons");

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject addOnJSONObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_TERMINATED,
			addOnJSONObject.getString("terminationStatus"));

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_ACTIVE,
			jsonObject.getString("dxpTerminationStatus"));
	}

	@Test
	public void testGetManifestJSONObjectReportsDXPTerminationStatus()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(
					EntitlementConstants.NAME_CLOUD_NATIVE, 1,
					EntitlementConstants.TERMINATION_STATUS_TERMINATED))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_TERMINATED,
			jsonObject.getString("dxpTerminationStatus"));
	}

	@Test
	public void testGetManifestJSONObjectReportsDXPTerminationStatusActive()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_ACTIVE,
			jsonObject.getString("dxpTerminationStatus"));
	}

	@Test
	public void testGetManifestJSONObjectSetsProductionSizing()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEntitlement(
					EntitlementConstants.NAME_PRODUCTION_PODS, 3),
				_createEntitlement(
					EntitlementConstants.NAME_PRODUCTION_PODS, 7))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(7, jsonObject.getInt("maxClusterNodes"));
	}

	@Test
	public void testGetManifestJSONObjectTruncatesUndatedLicenseDates()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				new Entitlement(
					new JSONObject(
					).put(
						"id", 1L
					).put(
						"name", EntitlementConstants.NAME_CLOUD_NATIVE
					).put(
						"quantity", 1
					)))
		);

		_getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Mockito.verify(
			_licenseKeyGenerator
		).generateKey(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any(), ArgumentMatchers.anyInt(),
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt(),
			ArgumentMatchers.anyInt(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(),
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.argThat(date -> (date.getTime() % 1000) == 0),
			ArgumentMatchers.argThat(date -> (date.getTime() % 1000) == 0)
		);
	}

	@Test
	public void testGetManifestJSONObjectUsesLatestCloudNativeEntitlement()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createCloudNativeEntitlement(
					"2027-01-01T00:00:00Z",
					EntitlementConstants.TERMINATION_STATUS_TERMINATED),
				_createCloudNativeEntitlement(
					"2030-01-01T00:00:00Z",
					EntitlementConstants.TERMINATION_STATUS_ACTIVE),
				_createCloudNativeEntitlement(
					"2028-01-01T00:00:00Z",
					EntitlementConstants.TERMINATION_STATUS_TERMINATED))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_ACTIVE,
			jsonObject.getString("dxpTerminationStatus"));
	}

	@Test
	public void testGetManifestJSONObjectUsesUnendingCloudNativeEntitlement()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createCloudNativeEntitlement(
					"2030-01-01T00:00:00Z",
					EntitlementConstants.TERMINATION_STATUS_TERMINATED),
				_createCloudNativeEntitlement(
					null, EntitlementConstants.TERMINATION_STATUS_ACTIVE))
		);

		JSONObject jsonObject = _getManifestJSONObject(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_ACTIVE,
			jsonObject.getString("dxpTerminationStatus"));
	}

	@Test
	public void testGetManifestJSONObjectWithoutCloudNativeEntitlement()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		Assertions.assertThrows(
			CloudNativeEntitlementException.class,
			() -> _getManifestJSONObject(
				_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)));
	}

	@Test
	public void testGetManifestJSONObjectWithoutProject() throws Exception {
		Mockito.when(
			_entitlementService.getActiveEntitlements(_ACCOUNT_ID)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1))
		);

		Assertions.assertThrows(
			CloudNativeEntitlementException.class,
			() -> _getManifestJSONObject(
				new Environment(
					new JSONObject(
					).put(
						"externalReferenceCode",
						_ENVIRONMENT_EXTERNAL_REFERENCE_CODE
					).put(
						"id", _ENVIRONMENT_ID
					).put(
						"offering", EnvironmentConstants.OFFERING_CLOUD_NATIVE
					).put(
						"r_accountEntryToEnvironment_accountEntryId",
						_ACCOUNT_ID
					).put(
						"type", EnvironmentConstants.TYPE_PRODUCTION
					))));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getActiveEntitlements(
			Mockito.anyLong()
		);

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getActiveEntitlements(
			Mockito.anyString()
		);
	}

	@Test
	public void testGetProjectsEntitlementsDisasterRecoveryPropagatesPermissionDenied()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_environmentActivationPermission
		).check(
			null, _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _cloudRestController.getProjectsEntitlementsDisasterRecovery(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testGetProjectsEntitlementsDisasterRecoveryRejectsUnknownProject()
		throws Exception {

		Mockito.when(
			_environmentActivationPermission.check(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			null
		);

		Assertions.assertThrows(
			ProjectNotFoundException.class,
			() -> _cloudRestController.getProjectsEntitlementsDisasterRecovery(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testGetProjectsEntitlementsDisasterRecoveryReturnsFalse()
		throws Exception {

		Mockito.when(
			_entitlementService.hasActiveEntitlement(
				_PROJECT_EXTERNAL_REFERENCE_CODE,
				EntitlementConstants.NAME_DISASTER_RECOVERY)
		).thenReturn(
			false
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getProjectsEntitlementsDisasterRecovery(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertFalse(
			jsonObject.getBoolean("hasDisasterRecoveryEntitlement"));
	}

	@Test
	public void testGetProjectsEntitlementsDisasterRecoveryReturnsTrue()
		throws Exception {

		Mockito.when(
			_entitlementService.hasActiveEntitlement(
				_PROJECT_EXTERNAL_REFERENCE_CODE,
				EntitlementConstants.NAME_DISASTER_RECOVERY)
		).thenReturn(
			true
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getProjectsEntitlementsDisasterRecovery(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(
			jsonObject.getBoolean("hasDisasterRecoveryEntitlement"));
	}

	@Test
	public void testGetProjectsEnvironmentsActivationCodesCountsPendingActivationCodes()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEnvironmentEntitlement(
					null, 2.0,
					EntitlementConstants.NAME_CLOUD_NATIVE_PRODUCTION))
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createCloudNativeEnvironment(
					EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, "CNE-1",
					EnvironmentConstants.TYPE_PRODUCTION),
				_createCloudNativeEnvironment(
					EnvironmentConstants.ACTIVATION_STATUS_PENDING, "",
					EnvironmentConstants.TYPE_PRODUCTION))
		);

		JSONObject jsonObject = _getEnvironmentTypeJSONObject(
			EnvironmentConstants.TYPE_PRODUCTION);

		Assertions.assertEquals(0, jsonObject.getInt("availableCount"));
		Assertions.assertEquals(2, jsonObject.getInt("totalCount"));
		Assertions.assertEquals(2, jsonObject.getInt("usedCount"));
		Assertions.assertFalse(jsonObject.getBoolean("unlimited"));

		JSONArray jsonArray = jsonObject.getJSONArray("activationCodes");

		Assertions.assertEquals(2, jsonArray.length());

		JSONObject activationCodeJSONObject = jsonArray.getJSONObject(1);

		Assertions.assertEquals(
			_ACTIVATION_CODE,
			activationCodeJSONObject.getString("activationCode"));
		Assertions.assertEquals(
			EnvironmentConstants.ACTIVATION_STATUS_PENDING,
			activationCodeJSONObject.getString("activationStatus"));
		Assertions.assertEquals(
			"", activationCodeJSONObject.getString("environmentId"));
	}

	@Test
	public void testGetProjectsEnvironmentsActivationCodesReportsMaxClusterNodes()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEntitlement(
					EntitlementConstants.NAME_PRODUCTION_PODS, 3),
				_createEnvironmentEntitlement(
					null, 1.0,
					EntitlementConstants.NAME_CLOUD_NATIVE_PRODUCTION),
				_createEnvironmentEntitlement(
					null, 1.0,
					EntitlementConstants.NAME_CLOUD_NATIVE_NONPRODUCTION))
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		JSONObject productionJSONObject = _getEnvironmentTypeJSONObject(
			EnvironmentConstants.TYPE_PRODUCTION);

		Assertions.assertEquals(
			3, productionJSONObject.getInt("maxClusterNodes"));

		// Only a production sized environment reads the pod entitlement.

		JSONObject nonproductionJSONObject = _getEnvironmentTypeJSONObject(
			EnvironmentConstants.TYPE_NONPRODUCTION);

		Assertions.assertEquals(
			1, nonproductionJSONObject.getInt("maxClusterNodes"));
	}

	@Test
	public void testGetProjectsEnvironmentsActivationCodesReportsUnlimitedNonproduction()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEnvironmentEntitlement(
					EntitlementConstants.GRANT_TYPE_UNLIMITED, null,
					EntitlementConstants.NAME_CLOUD_NATIVE_NONPRODUCTION))
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getProjectsEnvironmentsActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray jsonArray = jsonObject.getJSONArray("environmentTypes");

		Assertions.assertEquals(3, jsonArray.length());

		JSONObject productionJSONObject = _getEnvironmentTypeJSONObject(
			EnvironmentConstants.TYPE_PRODUCTION);

		Assertions.assertFalse(productionJSONObject.getBoolean("unlimited"));

		JSONObject nonproductionJSONObject = _getEnvironmentTypeJSONObject(
			EnvironmentConstants.TYPE_NONPRODUCTION);

		Assertions.assertEquals(
			EnvironmentConstants.TYPE_NONPRODUCTION,
			nonproductionJSONObject.getString("type"));
		Assertions.assertTrue(nonproductionJSONObject.getBoolean("unlimited"));
		Assertions.assertEquals(0, nonproductionJSONObject.getInt("usedCount"));
	}

	@Test
	public void testGetProjectsEnvironmentsOfflineReturnsEmptyList()
		throws Exception {

		Mockito.when(
			_environmentService.getOfflineCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getProjectsEnvironmentsOffline(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray jsonArray = jsonObject.getJSONArray("environments");

		Assertions.assertEquals(0, jsonArray.length());
	}

	@Test
	public void testGetProjectsEnvironmentsOfflineReturnsStoredBundle()
		throws Exception {

		Mockito.when(
			_environmentActivationPermission.check(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createProject()
		);

		Mockito.when(
			_environmentService.getOfflineCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				new Environment(
					new JSONObject(
					).put(
						"bundledEntitlementIds", "[7,9]"
					).put(
						"externalReferenceCode",
						_ENVIRONMENT_EXTERNAL_REFERENCE_CODE
					).put(
						"id", _ENVIRONMENT_ID
					).put(
						"name", "Sandbox"
					).put(
						"requestedVersion", "DXP 2025.Q3.1"
					).put(
						"type", EnvironmentConstants.TYPE_NONPRODUCTION
					)))
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.getProjectsEnvironmentsOffline(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray jsonArray = jsonObject.getJSONArray("environments");

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject environmentJSONObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			"DXP 2025.Q3.1",
			environmentJSONObject.getString("requestedVersion"));
		Assertions.assertEquals(
			"Sandbox", environmentJSONObject.getString("environmentName"));

		JSONArray bundledEntitlementIdsJSONArray =
			environmentJSONObject.getJSONArray("bundledEntitlementIds");

		Assertions.assertEquals(2, bundledEntitlementIdsJSONArray.length());
		Assertions.assertEquals(7L, bundledEntitlementIdsJSONArray.getLong(0));
	}

	@Test
	public void testPatchProjectsEnvironmentsActive() throws Exception {
		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createActivatedEnvironment(
				_ACTIVATION_CODE, EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				"public-key")
		);

		ResponseEntity<?> responseEntity =
			_cloudRestController.patchProjectsEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": false}");

		Assertions.assertEquals(
			HttpStatus.NO_CONTENT, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentActivationPermission
		).checkLicenseKeyActivation(
			null, _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivationStatus(
			EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, null,
			_ENVIRONMENT_ID
		);
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithActiveTrue()
		throws Exception {

		ResponseEntity<?> responseEntity =
			_cloudRestController.patchProjectsEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": true}");

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());

		_assertEnvironmentNotUnlinked();
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithAnotherOffering()
		throws Exception {

		_assertEnvironmentNotFound(
			_createLinkedEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
				EnvironmentConstants.OFFERING_DXP,
				_PROJECT_EXTERNAL_REFERENCE_CODE));
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithAnotherProject()
		throws Exception {

		_assertEnvironmentNotFound(
			_createLinkedEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
				EnvironmentConstants.OFFERING_CLOUD_NATIVE, "PRJCT-006"));
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithOfflineEnvironment()
		throws Exception {

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createActivatedEnvironment(
				_ACTIVATION_CODE, EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
				"public-key")
		);

		ResponseEntity<?> responseEntity =
			_cloudRestController.patchProjectsEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": false}");

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());

		_assertEnvironmentNotUnlinked();
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithPendingEnvironment()
		throws Exception {

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createLinkedEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_PENDING,
				EnvironmentConstants.OFFERING_CLOUD_NATIVE,
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		);

		ResponseEntity<?> responseEntity =
			_cloudRestController.patchProjectsEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": false}");

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());

		_assertEnvironmentNotUnlinked();
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithUnknownEnvironment()
		throws Exception {

		_assertEnvironmentNotFound(null);
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithUnknownProject() {
		Assertions.assertThrows(
			ProjectNotFoundException.class,
			() -> _cloudRestController.patchProjectsEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE, "PRJCT-006",
				"{\"active\": false}"));
	}

	@Test
	public void testPatchProjectsEnvironmentsActiveWithUnlinkedEnvironment()
		throws Exception {

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createActivatedEnvironment(
				_ACTIVATION_CODE, EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				"public-key"),
			_createLinkedEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE,
				EnvironmentConstants.OFFERING_CLOUD_NATIVE,
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		);

		ResponseEntity<?> responseEntity =
			_cloudRestController.patchProjectsEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": false}");

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseEntity.getStatusCode());

		_assertEnvironmentNotUnlinked();
	}

	@Test
	public void testPostEnvironmentsActivation() throws Exception {
		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByActivationCode(
				Mockito.anyString())
		).thenReturn(
			_createCloudNativeEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_PENDING, "CNE-PENDING",
				EnvironmentConstants.TYPE_PRODUCTION)
		);

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE, _createActivationToken());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.any(SignedJWT.class)
		);

		Mockito.verify(
			_environmentService
		).fetchCloudNativeEnvironmentByActivationCode(
			_ACTIVATION_CODE
		);

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivation(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE,
			_ENVIRONMENT_EXTERNAL_REFERENCE_CODE, _ENVIRONMENT_ID, "Production",
			"public-key"
		);
	}

	@Test
	public void testPostEnvironmentsActivationAcceptsRepeatedActivation()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createActivatedEnvironment(
				_ACTIVATION_CODE, EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				"public-key")
		);

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE, _createActivationToken());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService, Mockito.never()
		).fetchCloudNativeEnvironmentByActivationCode(
			Mockito.anyString()
		);

		_assertEnvironmentNotActivated();
	}

	@Test
	public void testPostEnvironmentsActivationAcceptsRepeatedActivationWithPEMPublicKey()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createActivatedEnvironment(
				_ACTIVATION_CODE, EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				_PEM_PUBLIC_KEY)
		);

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE, _createActivationToken());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		_assertEnvironmentNotActivated();
	}

	@Test
	public void testPostEnvironmentsActivationRejectsActivatedEnvironment()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Assertions.assertThrows(
			EnvironmentAlreadyActivatedException.class,
			() -> _cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_createActivationToken()));

		_assertEnvironmentNotActivated();
	}

	@Test
	public void testPostEnvironmentsActivationRejectsActivatedEnvironmentWithDetail() {
		ResponseEntity<?> responseEntity = _cloudRestController.handleException(
			new EnvironmentAlreadyActivatedException(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseEntity.getStatusCode());

		ProblemDetail problemDetail = (ProblemDetail)responseEntity.getBody();

		Assertions.assertEquals(
			"Environment CNE-1 has already been activated",
			problemDetail.getDetail());
	}

	@Test
	public void testPostEnvironmentsActivationRejectsActivatedEnvironmentWithOtherActivationCode()
		throws Exception {

		_assertActivationRejected(
			_createActivatedEnvironment(
				"other-activation-code",
				EnvironmentConstants.ACTIVATION_MODE_ONLINE, "public-key"));
	}

	@Test
	public void testPostEnvironmentsActivationRejectsActivatedEnvironmentWithOtherActivationMode()
		throws Exception {

		_assertActivationRejected(
			_createActivatedEnvironment(
				_ACTIVATION_CODE, EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
				"public-key"));
	}

	@Test
	public void testPostEnvironmentsActivationRejectsActivatedEnvironmentWithOtherPublicKey()
		throws Exception {

		_assertActivationRejected(
			_createActivatedEnvironment(
				_ACTIVATION_CODE, EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				"other-public-key"));
	}

	@Test
	public void testPostEnvironmentsActivationRejectsInvalidSignature()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.any(SignedJWT.class)
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_createActivationToken()));

		Mockito.verifyNoInteractions(_environmentService);
	}

	@Test
	public void testPostEnvironmentsActivationRejectsMalformedToken()
		throws Exception {

		Assertions.assertThrows(
			ParseException.class,
			() -> _cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE, "not-a-token"));

		Mockito.verifyNoInteractions(
			_jwtSignatureValidator, _environmentService);
	}

	@Test
	public void testPostEnvironmentsActivationRejectsUnknownActivationCode()
		throws Exception {

		NoSuchActivationCodeException noSuchActivationCodeException =
			Assertions.assertThrows(
				NoSuchActivationCodeException.class,
				() -> _cloudRestController.postEnvironmentsActivation(
					_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
					_createActivationToken()));

		Assertions.assertEquals(
			"No cloud native environment exists for activation code " +
				"e9e3f0ef8e4d4a2e requested by environment CNE-1",
			noSuchActivationCodeException.getMessage());

		_assertEnvironmentNotActivated();
	}

	@Test
	public void testPostEnvironmentsActivationRejectsUnlinkedActivationCode()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByActivationCode(
				Mockito.anyString())
		).thenReturn(
			_createCloudNativeEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE,
				"CNE-1-unlinked", EnvironmentConstants.TYPE_PRODUCTION)
		);

		Assertions.assertThrows(
			ActivationCodeAlreadyUsedException.class,
			() -> _cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_createActivationToken()));

		_assertEnvironmentNotActivated();
	}

	@Test
	public void testPostEnvironmentsActivationRejectsUsedActivationCode()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByActivationCode(
				Mockito.anyString())
		).thenReturn(
			_createCloudNativeEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, "CNE-ACTIVE",
				EnvironmentConstants.TYPE_PRODUCTION)
		);

		ActivationCodeAlreadyUsedException activationCodeAlreadyUsedException =
			Assertions.assertThrows(
				ActivationCodeAlreadyUsedException.class,
				() -> _cloudRestController.postEnvironmentsActivation(
					_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
					_createActivationToken()));

		Assertions.assertEquals(
			"Environment CNE-1 cannot use activation code e9e3f0ef8e4d4a2e " +
				"because environment CNE-ACTIVE already uses it",
			activationCodeAlreadyUsedException.getMessage());

		_assertEnvironmentNotActivated();
	}

	@Test
	public void testPostEnvironmentsActivationRejectsUsedActivationCodeWithDetail() {
		ResponseEntity<?> responseEntity = _cloudRestController.handleException(
			new ActivationCodeAlreadyUsedException(
				"CNE-ACTIVE", _ACTIVATION_CODE,
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseEntity.getStatusCode());

		ProblemDetail problemDetail = (ProblemDetail)responseEntity.getBody();

		Assertions.assertEquals(
			"The activation code is already used", problemDetail.getDetail());
	}

	@Test
	public void testPostEnvironmentsActivationRequestOmitsAmbiguousContract()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createProductEntitlement(
					_SKU_EXTERNAL_REFERENCE_CODE, _CONTRACT_ID),
				_createProductEntitlement(
					_SKU_EXTERNAL_REFERENCE_CODE, _CONTRACT_ID + 1))
		);

		Mockito.when(
			_commerceProductService.fetchProduct(_C_PRODUCT_ID)
		).thenReturn(
			_createProduct("paas")
		);

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsActivationRequest(
				null, _createActivationRequestJSON("paas"));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_cloudActivationRequestService
		).addActivationRequest(
			Mockito.eq(_ACCOUNT_ID), Mockito.any(), Mockito.eq(0L),
			Mockito.eq("paas"), Mockito.any(),
			Mockito.eq(_PROJECT_EXTERNAL_REFERENCE_CODE)
		);
	}

	@Test
	public void testPostEnvironmentsActivationRequestPropagatesPermissionDenied()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_environmentActivationPermission
		).check(
			null, _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _cloudRestController.postEnvironmentsActivationRequest(
				null, _createActivationRequestJSON("paas")));

		Mockito.verifyNoInteractions(_cloudActivationRequestService);
		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsActivationRequestRejectsBlankEnvironmentProfile()
		throws Exception {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _cloudRestController.postEnvironmentsActivationRequest(
					null, _createActivationRequestJSON("")));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_cloudActivationRequestService);
		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsActivationRequestRejectsUnentitledEnvironmentProfile()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createProductEntitlement(_SKU_EXTERNAL_REFERENCE_CODE))
		);

		Mockito.when(
			_commerceProductService.fetchProduct(_C_PRODUCT_ID)
		).thenReturn(
			_createProduct("paas")
		);

		Assertions.assertThrows(
			EnvironmentProfileEntitlementException.class,
			() -> _cloudRestController.postEnvironmentsActivationRequest(
				null, _createActivationRequestJSON("analytics-cloud")));

		Mockito.verifyNoInteractions(_cloudActivationRequestService);
	}

	@Test
	public void testPostEnvironmentsActivationRequestRejectsUnknownEnvironmentProfile()
		throws Exception {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _cloudRestController.postEnvironmentsActivationRequest(
					null, _createActivationRequestJSON("cloud-native")));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_cloudActivationRequestService);
		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsActivationRequestRejectsUnknownProject()
		throws Exception {

		Mockito.when(
			_environmentActivationPermission.check(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			null
		);

		Assertions.assertThrows(
			ProjectNotFoundException.class,
			() -> _cloudRestController.postEnvironmentsActivationRequest(
				null, _createActivationRequestJSON("paas")));

		Mockito.verifyNoInteractions(_cloudActivationRequestService);
		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsActivationRequestRejectsUnspecifiedEnvironmentProfile()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createProductEntitlement(_SKU_EXTERNAL_REFERENCE_CODE))
		);

		Mockito.when(
			_commerceProductService.fetchProduct(_C_PRODUCT_ID)
		).thenReturn(
			new Product()
		);

		Assertions.assertThrows(
			EnvironmentProfileEntitlementException.class,
			() -> _cloudRestController.postEnvironmentsActivationRequest(
				null, _createActivationRequestJSON("paas")));

		Mockito.verifyNoInteractions(_cloudActivationRequestService);
	}

	@Test
	public void testPostEnvironmentsActivationRequestSubmitsEntitledEnvironmentProfile()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createProductEntitlement(_SKU_EXTERNAL_REFERENCE_CODE))
		);

		Mockito.when(
			_commerceProductService.fetchProduct(_C_PRODUCT_ID)
		).thenReturn(
			_createProduct("paas")
		);

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsActivationRequest(
				null, _createActivationRequestJSON("paas"));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_cloudActivationRequestService
		).addActivationRequest(
			Mockito.eq(_ACCOUNT_ID), Mockito.any(), Mockito.eq(_CONTRACT_ID),
			Mockito.eq("paas"), Mockito.any(),
			Mockito.eq(_PROJECT_EXTERNAL_REFERENCE_CODE)
		);
	}

	@Test
	public void testPostEnvironmentsManifestRejectsInvalidSignature()
		throws Exception {

		_mockManifestEnvironment();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.any(), Mockito.any(SignedJWT.class)
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _cloudRestController.postEnvironmentsManifest(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_createManifestBody("DXP 2025.Q3.1")));

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsManifestRejectsPayloadWithoutDXPVersion()
		throws Exception {

		_mockManifestEnvironment();

		ResponseEntity<String> responseEntity =
			_cloudRestController.postEnvironmentsManifest(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_createManifestBody(null));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsManifestRejectsProjectWithoutCloudNativeEntitlement() {
		ResponseEntity<?> responseEntity = _cloudRestController.handleException(
			new CloudNativeEntitlementException(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE));

		Assertions.assertEquals(
			HttpStatus.FORBIDDEN, responseEntity.getStatusCode());

		ProblemDetail problemDetail = (ProblemDetail)responseEntity.getBody();

		Assertions.assertEquals(
			"Environment CNE-1 does not have an active Cloud Native " +
				"entitlement",
			problemDetail.getDetail());
	}

	@Test
	public void testPostEnvironmentsManifestRejectsUnknownEnvironment()
		throws Exception {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _cloudRestController.postEnvironmentsManifest(
					_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
					_createManifestBody("DXP 2025.Q3.1")));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_jwtSignatureValidator, _entitlementService);
	}

	@Test
	public void testPostEnvironmentsManifestRejectsUnsupportedDXPVersion()
		throws Exception {

		_mockManifestEnvironment();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _cloudRestController.postEnvironmentsManifest(
					_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
					_createManifestBody("7.4.13-u112")));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsManifestReturnsManifest() throws Exception {
		Environment environment = _mockManifestEnvironment();

		ResponseEntity<String> responseEntity =
			_cloudRestController.postEnvironmentsManifest(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_createManifestBody("DXP 2025.Q3.1"));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(jsonObject.has("licenseXML"));
		Assertions.assertEquals(
			EntitlementConstants.TERMINATION_STATUS_ACTIVE,
			jsonObject.getString("dxpTerminationStatus"));

		Mockito.verify(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.eq(environment.getPublicKey()), Mockito.any(SignedJWT.class)
		);
	}

	@Test
	public void testPostEnvironmentsManualActivationActivatesPendingEnvironment()
		throws Exception {

		_mockManualActivationEnvironment(
			EnvironmentConstants.ACTIVATION_STATUS_PENDING,
			EnvironmentConstants.OFFERING_SAAS);

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsManualActivation(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				"{\"hostName\": \"acme.liferay.net\"}");

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivationStatus(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, "acme.liferay.net",
			_ENVIRONMENT_ID
		);
	}

	@Test
	public void testPostEnvironmentsManualActivationPropagatesPermissionDenied()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _cloudRestController.postEnvironmentsManualActivation(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE, "{}"));

		Mockito.verifyNoInteractions(_environmentService);
	}

	@Test
	public void testPostEnvironmentsManualActivationRejectsActiveEnvironment()
		throws Exception {

		_mockManualActivationEnvironment(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
			EnvironmentConstants.OFFERING_PAAS);

		Assertions.assertThrows(
			EnvironmentAlreadyActivatedException.class,
			() -> _cloudRestController.postEnvironmentsManualActivation(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE, "{}"));

		_assertEnvironmentNotManuallyActivated();
	}

	@Test
	public void testPostEnvironmentsManualActivationRejectsCloudNativeEnvironment()
		throws Exception {

		_mockManualActivationEnvironment(
			EnvironmentConstants.ACTIVATION_STATUS_PENDING,
			EnvironmentConstants.OFFERING_CLOUD_NATIVE);

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsManualActivation(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE, "{}");

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());

		_assertEnvironmentNotManuallyActivated();
	}

	@Test
	public void testPostEnvironmentsManualActivationReturnsNotFound()
		throws Exception {

		ResponseEntity<Void> responseEntity =
			_cloudRestController.postEnvironmentsManualActivation(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE, "{}");

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseEntity.getStatusCode());

		_assertEnvironmentNotManuallyActivated();
	}

	@Test
	public void testPostEnvironmentsOfflineActivationBundleRejectsUnauthorizedProject()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_environmentActivationPermission.check(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenThrow(
			new PrincipalException()
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"dxpVersion", "DXP 2025.Q3.1"
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _cloudRestController.postEnvironmentsOfflineActivationBundle(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				jsonObject.toString()));

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsOfflineActivationBundleRejectsUnentitledSubscriptions()
		throws Exception {

		_mockCloudEnabledProduct();

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createProductEntitlement(
					_CONTRACT_ID, 11L, _SKU_EXTERNAL_REFERENCE_CODE, null))
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"dxpVersion", "DXP 2025.Q3.1"
		).put(
			"entitlementIds", new JSONArray(List.of(11L, 99L))
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() ->
					_cloudRestController.
						postEnvironmentsOfflineActivationBundle(
							null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
							jsonObject.toString()));

		Assertions.assertEquals(
			HttpStatus.FORBIDDEN, responseStatusException.getStatusCode());

		Mockito.verify(
			_environmentService, Mockito.never()
		).updateEnvironmentOfflineBundle(
			Mockito.any(), Mockito.anyLong(), Mockito.any()
		);
	}

	@Test
	public void testPostEnvironmentsOfflineActivationBundleRejectsUnsupportedVersion()
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"dxpVersion", "DXP 2025.Q3"
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() ->
					_cloudRestController.
						postEnvironmentsOfflineActivationBundle(
							null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
							jsonObject.toString()));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testPostEnvironmentsOfflineActivationBundleStoresBundle()
		throws Exception {

		_mockCloudEnabledProduct();

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createProductEntitlement(
					_CONTRACT_ID, 11L, _SKU_EXTERNAL_REFERENCE_CODE, null))
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"dxpVersion", "DXP 2025.Q3.1"
		);

		ResponseEntity<StreamingResponseBody> responseEntity =
			_cloudRestController.postEnvironmentsOfflineActivationBundle(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				jsonObject.toString());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		// An empty request means every entitled subscription, so what is stored
		// has to be the resolved set rather than the empty one that arrived.

		Mockito.verify(
			_environmentService
		).updateEnvironmentOfflineBundle(
			Mockito.eq(Set.of(11L)), Mockito.eq(_ENVIRONMENT_ID),
			Mockito.eq("DXP 2025.Q3.1")
		);
	}

	@Test
	public void testPostEnvironmentsOfflineActivationBundleStoresRequestedBundle()
		throws Exception {

		_mockCloudEnabledProduct();

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createProductEntitlement(
					_CONTRACT_ID, 11L, _SKU_EXTERNAL_REFERENCE_CODE, null))
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"dxpVersion", "DXP 2025.Q3.1"
		).put(
			"entitlementIds", new JSONArray(List.of(11L))
		);

		_cloudRestController.postEnvironmentsOfflineActivationBundle(
			null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE, jsonObject.toString());

		Mockito.verify(
			_environmentService
		).updateEnvironmentOfflineBundle(
			Mockito.eq(Set.of(11L)), Mockito.eq(_ENVIRONMENT_ID),
			Mockito.eq("DXP 2025.Q3.1")
		);
	}

	@Test
	public void testPostEnvironmentsOfflineActivationRejectsBlankActivationCode()
		throws Exception {

		JSONObject jsonObject = new JSONObject(
		).put(
			"token", _createOfflineActivationToken("CNE-TOKEN")
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _cloudRestController.postEnvironmentsOfflineActivation(
					jsonObject.toString()));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		_assertEnvironmentNotActivated();
	}

	@Test
	public void testPostEnvironmentsOfflineActivationRejectsExpiredToken()
		throws Exception {

		Mockito.doThrow(
			new ExpiredActivationTokenException()
		).when(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.any(SignedJWT.class)
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"activationCode", _ACTIVATION_CODE
		).put(
			"token", _createOfflineActivationToken("CNE-TOKEN")
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.postEnvironmentsOfflineActivation(
				jsonObject.toString());

		Assertions.assertEquals(
			HttpStatus.GONE, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService, Mockito.never()
		).updateEnvironmentActivation(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyLong(),
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testPostEnvironmentsOfflineActivationReturnsEnvironmentId()
		throws Exception {

		String environmentId = "CNE-TOKEN";

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				environmentId)
		).thenReturn(
			null
		);

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByActivationCode(
				Mockito.anyString())
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);

		JSONObject jsonObject = new JSONObject(
		).put(
			"activationCode", _ACTIVATION_CODE
		).put(
			"token", _createOfflineActivationToken(environmentId)
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.postEnvironmentsOfflineActivation(
				jsonObject.toString());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject responseJSONObject = new JSONObject(
			responseEntity.getBody());

		Assertions.assertEquals(
			environmentId, responseJSONObject.getString("environmentId"));

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivation(
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE, environmentId,
			_ENVIRONMENT_ID, "Production", "public-key"
		);
	}

	@Test
	public void testPostEnvironmentsOfflineActivationTokenValidationAcceptsValidToken()
		throws Exception {

		Assertions.assertEquals(
			HttpStatus.OK,
			_postEnvironmentsOfflineActivationTokenValidation(
				_createOfflineActivationToken("CNE-TOKEN")));
	}

	@Test
	public void testPostEnvironmentsOfflineActivationTokenValidationRejectsExpiredToken()
		throws Exception {

		Mockito.doThrow(
			new ExpiredActivationTokenException()
		).when(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.any(SignedJWT.class)
		);

		Assertions.assertEquals(
			HttpStatus.GONE,
			_postEnvironmentsOfflineActivationTokenValidation(
				_createOfflineActivationToken("CNE-TOKEN")));
	}

	@Test
	public void testPostEnvironmentsOfflineActivationTokenValidationRejectsInvalidSignature()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.any(SignedJWT.class)
		);

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST,
			_postEnvironmentsOfflineActivationTokenValidation(
				_createOfflineActivationToken("CNE-TOKEN")));
	}

	@Test
	public void testPostEnvironmentsOfflineActivationTokenValidationRejectsMalformedToken() {
		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST,
			_postEnvironmentsOfflineActivationTokenValidation("not-a-token"));
	}

	@Test
	public void testPostProductsVirtualEntryDownload() throws Exception {
		_mockVirtualEntryDownload();

		HttpResponse<InputStream> httpResponse = Mockito.mock(
			HttpResponse.class);

		Mockito.when(
			httpResponse.body()
		).thenReturn(
			new ByteArrayInputStream(new byte[] {1, 2, 3})
		);

		Mockito.when(
			httpResponse.headers()
		).thenReturn(
			HttpHeaders.of(
				Map.of("Content-Type", List.of("application/zip")),
				(name, value) -> true)
		);

		Mockito.when(
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				_VIRTUAL_ENTRY_SRC)
		).thenReturn(
			httpResponse
		);

		ResponseEntity<StreamingResponseBody> responseEntity =
			_postProductsVirtualEntryDownload(_VIRTUAL_ENTRY_ID);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
		Assertions.assertEquals(
			"addon-1.0.lpkg",
			responseEntity.getHeaders(
			).getContentDisposition(
			).getFilename());
		Assertions.assertEquals(
			"application/zip",
			String.valueOf(
				responseEntity.getHeaders(
				).getContentType()));

		ByteArrayOutputStream byteArrayOutputStream =
			new ByteArrayOutputStream();

		StreamingResponseBody streamingResponseBody = responseEntity.getBody();

		streamingResponseBody.writeTo(byteArrayOutputStream);

		Assertions.assertArrayEquals(
			new byte[] {1, 2, 3}, byteArrayOutputStream.toByteArray());
	}

	@Test
	public void testPostProductsVirtualEntryDownloadRejectsInvalidSignature()
		throws Exception {

		_mockVirtualEntryDownload();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_jwtSignatureValidator
		).validateSignature(
			Mockito.any(), Mockito.any(SignedJWT.class)
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _postProductsVirtualEntryDownload(_VIRTUAL_ENTRY_ID));

		_assertVirtualEntryNotServed();
	}

	@Test
	public void testPostProductsVirtualEntryDownloadRejectsUnentitledEnvironment()
		throws Exception {

		_mockVirtualEntryDownload();

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _postProductsVirtualEntryDownload(_VIRTUAL_ENTRY_ID));

		Assertions.assertEquals(
			HttpStatus.FORBIDDEN, responseStatusException.getStatusCode());

		_assertVirtualEntryNotServed();
	}

	@Test
	public void testPostProductsVirtualEntryDownloadRejectsUnknownEnvironment()
		throws Exception {

		_mockVirtualEntryDownload();

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			null
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _postProductsVirtualEntryDownload(_VIRTUAL_ENTRY_ID));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		_assertVirtualEntryNotServed();
	}

	@Test
	public void testPostProductsVirtualEntryDownloadRejectsUnknownProduct()
		throws Exception {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _postProductsVirtualEntryDownload(_VIRTUAL_ENTRY_ID));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(
			_jwtSignatureValidator, _environmentService);

		_assertVirtualEntryNotServed();
	}

	@Test
	public void testPostProductsVirtualEntryDownloadRejectsUnknownVirtualEntry()
		throws Exception {

		_mockVirtualEntryDownload();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _postProductsVirtualEntryDownload(9999L));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		_assertVirtualEntryNotServed();
	}

	@Test
	public void testPostProjectsEnvironmentsActivationCodesCountsPendingActivationCodes()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEnvironmentEntitlement(
					null, 1.0,
					EntitlementConstants.NAME_CLOUD_NATIVE_PRODUCTION))
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createCloudNativeEnvironment(
					EnvironmentConstants.ACTIVATION_STATUS_PENDING, "",
					EnvironmentConstants.TYPE_PRODUCTION))
		);

		Assertions.assertThrows(
			EnvironmentTypeEntitlementException.class,
			() -> _cloudRestController.postProjectsEnvironmentsActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createActivationCodeJSON(
					EnvironmentConstants.TYPE_PRODUCTION)));

		Mockito.verify(
			_environmentService, Mockito.never()
		).addPendingEnvironment(
			Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.anyString(), Mockito.any(), Mockito.any(), Mockito.anyLong()
		);
	}

	@Test
	public void testPostProjectsEnvironmentsActivationCodesGeneratesActivationCode()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEnvironmentEntitlement(
					null, 1.0, EntitlementConstants.NAME_CLOUD_NATIVE_UAT))
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		Mockito.when(
			_environmentService.addPendingEnvironment(
				Mockito.eq(_ACCOUNT_ID), Mockito.anyString(), Mockito.isNull(),
				Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
				Mockito.eq(_PROJECT_EXTERNAL_REFERENCE_CODE),
				Mockito.eq(EnvironmentConstants.TYPE_UAT), Mockito.eq(0L))
		).thenReturn(
			_createCloudNativeEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_PENDING, "",
				EnvironmentConstants.TYPE_UAT)
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.postProjectsEnvironmentsActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createActivationCodeJSON(EnvironmentConstants.TYPE_UAT));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			_ACTIVATION_CODE, jsonObject.getString("activationCode"));
		Assertions.assertEquals(
			EnvironmentConstants.TYPE_UAT, jsonObject.getString("type"));
	}

	@Test
	public void testPostProjectsEnvironmentsActivationCodesGeneratesActivationCodeBesidesPendingCode()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1),
				_createEnvironmentEntitlement(
					null, 2.0,
					EntitlementConstants.NAME_CLOUD_NATIVE_PRODUCTION))
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createCloudNativeEnvironment(
					EnvironmentConstants.ACTIVATION_STATUS_PENDING, "",
					EnvironmentConstants.TYPE_PRODUCTION))
		);

		Mockito.when(
			_environmentService.addPendingEnvironment(
				Mockito.eq(_ACCOUNT_ID), Mockito.anyString(), Mockito.isNull(),
				Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
				Mockito.eq(_PROJECT_EXTERNAL_REFERENCE_CODE),
				Mockito.eq(EnvironmentConstants.TYPE_PRODUCTION),
				Mockito.eq(0L))
		).thenReturn(
			_createCloudNativeEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_PENDING, "",
				EnvironmentConstants.TYPE_PRODUCTION)
		);

		ResponseEntity<String> responseEntity =
			_cloudRestController.postProjectsEnvironmentsActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createActivationCodeJSON(
					EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService
		).addPendingEnvironment(
			Mockito.eq(_ACCOUNT_ID), Mockito.anyString(), Mockito.isNull(),
			Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
			Mockito.eq(_PROJECT_EXTERNAL_REFERENCE_CODE),
			Mockito.eq(EnvironmentConstants.TYPE_PRODUCTION), Mockito.eq(0L)
		);
	}

	@Test
	public void testPostProjectsEnvironmentsActivationCodesRejectsProjectWithoutCloudNativeEntitlement()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEnvironmentEntitlement(
					null, 1.0,
					EntitlementConstants.NAME_CLOUD_NATIVE_PRODUCTION))
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createCloudNativeEnvironment(
					EnvironmentConstants.ACTIVATION_STATUS_PENDING, "",
					EnvironmentConstants.TYPE_PRODUCTION))
		);

		Assertions.assertThrows(
			EnvironmentTypeEntitlementException.class,
			() -> _cloudRestController.postProjectsEnvironmentsActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createActivationCodeJSON(
					EnvironmentConstants.TYPE_PRODUCTION)));

		Mockito.verify(
			_environmentService, Mockito.never()
		).addPendingEnvironment(
			Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.anyString(), Mockito.any(), Mockito.any(), Mockito.anyLong()
		);
	}

	@Test
	public void testPostProjectsEnvironmentsActivationCodesRejectsUnentitledType()
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		Mockito.when(
			_environmentService.getCloudNativeEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			Collections.emptyList()
		);

		Assertions.assertThrows(
			EnvironmentTypeEntitlementException.class,
			() -> _cloudRestController.postProjectsEnvironmentsActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createActivationCodeJSON(
					EnvironmentConstants.TYPE_PRODUCTION)));

		Mockito.verify(
			_environmentService, Mockito.never()
		).addPendingEnvironment(
			Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.anyString(), Mockito.any(), Mockito.any(), Mockito.anyLong()
		);
	}

	private void _assertActivationRejected(Environment activatedEnvironment)
		throws Exception {

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			activatedEnvironment
		);

		Assertions.assertThrows(
			EnvironmentAlreadyActivatedException.class,
			() -> _cloudRestController.postEnvironmentsActivation(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_createActivationToken()));

		_assertEnvironmentNotActivated();
	}

	private void _assertEnvironmentNotActivated() throws Exception {
		Mockito.verify(
			_environmentService, Mockito.never()
		).updateEnvironmentActivation(
			Mockito.any(), Mockito.any(), Mockito.anyLong(), Mockito.any(),
			Mockito.any()
		);
	}

	private void _assertEnvironmentNotFound(Environment environment)
		throws Exception {

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			environment
		);

		ResponseEntity<?> responseEntity =
			_cloudRestController.patchProjectsEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": false}");

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseEntity.getStatusCode());

		_assertEnvironmentNotUnlinked();
	}

	private void _assertEnvironmentNotManuallyActivated() throws Exception {
		Mockito.verify(
			_environmentService, Mockito.never()
		).updateEnvironmentActivationStatus(
			Mockito.anyString(), Mockito.any(), Mockito.anyLong()
		);
	}

	private void _assertEnvironmentNotUnlinked() throws Exception {
		Mockito.verify(
			_environmentService, Mockito.never()
		).updateEnvironmentActivationStatus(
			Mockito.anyString(), Mockito.any(), Mockito.anyLong()
		);
	}

	private void _assertVirtualEntryNotServed() throws Exception {
		Mockito.verify(
			_commerceProductVirtualSettingsService, Mockito.never()
		).getAssetHttpResponse(
			Mockito.anyString()
		);
	}

	private Environment _createActivatedEnvironment(
		String activationCode, String activationMode, String publicKey) {

		return new Environment(
			new JSONObject(
			).put(
				"activationCode", activationCode
			).put(
				"activationMode", activationMode
			).put(
				"activationStatus",
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE
			).put(
				"externalReferenceCode", _ENVIRONMENT_EXTERNAL_REFERENCE_CODE
			).put(
				"id", _ENVIRONMENT_ID
			).put(
				"offering", EnvironmentConstants.OFFERING_CLOUD_NATIVE
			).put(
				"publicKey", publicKey
			).put(
				"r_projectToEnvironment_c_projectERC",
				_PROJECT_EXTERNAL_REFERENCE_CODE
			));
	}

	private String _createActivationCodeJSON(String type) {
		JSONObject jsonObject = new JSONObject(
		).put(
			"type", type
		);

		return jsonObject.toString();
	}

	private String _createActivationRequestJSON(String environmentProfile) {
		JSONObject jsonObject = new JSONObject(
		).put(
			"environmentProfile", environmentProfile
		).put(
			"projectExternalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		return jsonObject.toString();
	}

	private String _createActivationToken() throws Exception {
		return _createSignedJWT(
			new JWTClaimsSet.Builder(
			).claim(
				"activationCode", _ACTIVATION_CODE
			).claim(
				"environmentName", "Production"
			).claim(
				"publicKey", "public-key"
			).build());
	}

	private Product _createCloudEnabledProduct(String externalReferenceCode) {
		Product product = new Product();

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(
			() -> CommerceProductConstants.SPECIFICATION_KEY_CLOUD_ENABLED);
		productSpecification.setValue(() -> Map.of("en_US", "true"));

		product.setExternalReferenceCode(externalReferenceCode);
		product.setName(() -> Map.of("en_US", "Add On"));
		product.setProductId(_C_PRODUCT_ID);
		product.setProductSpecifications(
			() -> new ProductSpecification[] {productSpecification});

		return product;
	}

	private Entitlement _createCloudNativeEntitlement(
		String endDate, String terminationStatus) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"id", 1L
		).put(
			"name", EntitlementConstants.NAME_CLOUD_NATIVE
		).put(
			"quantity", 1
		).put(
			"startDate", "2020-01-01T00:00:00Z"
		).put(
			"terminationStatus", terminationStatus
		);

		if (endDate != null) {
			jsonObject.put("endDate", endDate);
		}

		return new Entitlement(jsonObject);
	}

	private Environment _createCloudNativeEnvironment(
		String activationStatus, String externalReferenceCode, String type) {

		return new Environment(
			new JSONObject(
			).put(
				"activationCode", _ACTIVATION_CODE
			).put(
				"activationStatus", activationStatus
			).put(
				"externalReferenceCode", externalReferenceCode
			).put(
				"id", _ENVIRONMENT_ID
			).put(
				"name", "Acme Environment"
			).put(
				"offering", EnvironmentConstants.OFFERING_CLOUD_NATIVE
			).put(
				"r_accountEntryToEnvironment_accountEntryId", _ACCOUNT_ID
			).put(
				"r_projectToEnvironment_c_projectERC",
				_PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"type", type
			));
	}

	private Entitlement _createEntitlement(String name, double quantity) {
		return _createEntitlement(name, quantity, null);
	}

	private Entitlement _createEntitlement(
		String name, double quantity, String terminationStatus) {

		return new Entitlement(
			new JSONObject(
			).put(
				"endDate", "2030-01-01T00:00:00Z"
			).put(
				"id", 1L
			).put(
				"name", name
			).put(
				"quantity", quantity
			).put(
				"startDate", "2020-01-01T00:00:00Z"
			).put(
				"terminationStatus", terminationStatus
			));
	}

	private Environment _createEnvironment(String type) {
		return new Environment(
			new JSONObject(
			).put(
				"externalReferenceCode", _ENVIRONMENT_EXTERNAL_REFERENCE_CODE
			).put(
				"id", _ENVIRONMENT_ID
			).put(
				"offering", EnvironmentConstants.OFFERING_CLOUD_NATIVE
			).put(
				"r_accountEntryToEnvironment_accountEntryId", _ACCOUNT_ID
			).put(
				"r_projectToEnvironment_c_projectERC",
				_PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"type", type
			));
	}

	private Entitlement _createEnvironmentEntitlement(
		String grantType, Double maxQuantity, String name) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"grantType", grantType
		).put(
			"id", 1L
		).put(
			"name", name
		);

		if (maxQuantity != null) {
			jsonObject.put("maxQuantity", maxQuantity);
		}

		return new Entitlement(jsonObject);
	}

	private Environment _createLinkedEnvironment(
		String activationStatus, String offering,
		String projectExternalReferenceCode) {

		return new Environment(
			new JSONObject(
			).put(
				"activationMode", EnvironmentConstants.ACTIVATION_MODE_ONLINE
			).put(
				"activationStatus", activationStatus
			).put(
				"externalReferenceCode", _ENVIRONMENT_EXTERNAL_REFERENCE_CODE
			).put(
				"id", _ENVIRONMENT_ID
			).put(
				"offering", offering
			).put(
				"r_projectToEnvironment_c_projectERC",
				projectExternalReferenceCode
			));
	}

	private String _createManifestBody(String dxpVersion) throws Exception {
		JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder();

		if (dxpVersion != null) {
			builder.claim("dxpVersion", dxpVersion);
		}

		return _createSignedJWT(builder.build());
	}

	private String _createOfflineActivationToken(String environmentId)
		throws Exception {

		return _createSignedJWT(
			new JWTClaimsSet.Builder(
			).claim(
				"environmentID", environmentId
			).claim(
				"environmentName", "Production"
			).claim(
				"publicKey", "public-key"
			).build());
	}

	private Product _createProduct(String environmentProfile) {
		Product product = new Product();

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(
			() ->
				CommerceProductConstants.
					SPECIFICATION_KEY_PROJECT_ENVIRONMENT_PROFILE);
		productSpecification.setValue(
			() -> Map.of("en_US", environmentProfile));

		product.setProductSpecifications(
			() -> new ProductSpecification[] {productSpecification});

		return product;
	}

	private Entitlement _createProductEntitlement(
		long contractId, long entitlementId, String skuExternalReferenceCode,
		String terminationStatus) {

		return new Entitlement(
			new JSONObject(
			).put(
				"entitlementDefinitionToEntitlement",
				new JSONObject(
				).put(
					"id", entitlementId
				)
			).put(
				"id", entitlementId
			).put(
				"r_contractToEntitlement_c_contractId", contractId
			).put(
				"skuExternalReferenceCode", skuExternalReferenceCode
			).put(
				"terminationStatus", terminationStatus
			));
	}

	private Entitlement _createProductEntitlement(
		String skuExternalReferenceCode) {

		return _createProductEntitlement(
			skuExternalReferenceCode, _CONTRACT_ID);
	}

	private Entitlement _createProductEntitlement(
		String skuExternalReferenceCode, long contractId) {

		return _createProductEntitlement(
			contractId, 1L, skuExternalReferenceCode, null);
	}

	private Project _createProject() {
		return new Project(
			new JSONObject(
			).put(
				"externalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"r_accountEntryToProject_accountEntryId", _ACCOUNT_ID
			));
	}

	private String _createSignedJWT(JWTClaimsSet jwtClaimsSet)
		throws Exception {

		KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

		keyPairGenerator.initialize(2048);

		KeyPair keyPair = keyPairGenerator.generateKeyPair();

		SignedJWT signedJWT = new SignedJWT(
			new JWSHeader(JWSAlgorithm.RS256), jwtClaimsSet);

		signedJWT.sign(new RSASSASigner(keyPair.getPrivate()));

		return signedJWT.serialize();
	}

	private JSONObject _getEnvironmentTypeJSONObject(String type)
		throws Exception {

		ResponseEntity<String> responseEntity =
			_cloudRestController.getProjectsEnvironmentsActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray jsonArray = jsonObject.getJSONArray("environmentTypes");

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject environmentTypeJSONObject = jsonArray.getJSONObject(i);

			if (type.equals(environmentTypeJSONObject.getString("type"))) {
				return environmentTypeJSONObject;
			}
		}

		throw new IllegalStateException(
			"No environment type was returned for " + type);
	}

	private JSONObject _getManifestJSONObject(Environment environment)
		throws Exception {

		try {
			return ReflectionTestUtils.invokeMethod(
				_cloudRestController, "_getManifestJSONObject", "DXP 2025.Q3.1",
				Collections.emptySet(), environment);
		}
		catch (UndeclaredThrowableException undeclaredThrowableException) {
			throw (Exception)
				undeclaredThrowableException.getUndeclaredThrowable();
		}
	}

	private void _mockCloudEnabledProduct() throws Exception {
		Mockito.when(
			_commerceProductService.fetchProduct(_C_PRODUCT_ID)
		).thenReturn(
			_createCloudEnabledProduct(_PRODUCT_EXTERNAL_REFERENCE_CODE)
		);
	}

	private Environment _mockManifestEnvironment() throws Exception {
		Environment environment = _createEnvironment(
			EnvironmentConstants.TYPE_PRODUCTION);

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			environment
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createEntitlement(EntitlementConstants.NAME_CLOUD_NATIVE, 1))
		);

		return environment;
	}

	private void _mockManualActivationEnvironment(
			String activationStatus, String offering)
		throws Exception {

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			new Environment(
				new JSONObject(
				).put(
					"activationStatus", activationStatus
				).put(
					"externalReferenceCode",
					_ENVIRONMENT_EXTERNAL_REFERENCE_CODE
				).put(
					"id", _ENVIRONMENT_ID
				).put(
					"offering", offering
				))
		);
	}

	private void _mockVirtualEntryDownload() throws Exception {
		_mockCloudEnabledProduct();

		Mockito.when(
			_commerceProductService.fetchProduct(
				_PRODUCT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createCloudEnabledProduct(_PRODUCT_EXTERNAL_REFERENCE_CODE)
		);

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			new ProductVirtualSettingsFileEntry();

		productVirtualSettingsFileEntry.setId(_VIRTUAL_ENTRY_ID);
		productVirtualSettingsFileEntry.setSrc(_VIRTUAL_ENTRY_SRC);

		Mockito.when(
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(
					Mockito.anyLong(), Mockito.anyString())
		).thenReturn(
			productVirtualSettingsFileEntry
		);

		Mockito.when(
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(
					_C_PRODUCT_ID, _VIRTUAL_ENTRY_ID)
		).thenReturn(
			productVirtualSettingsFileEntry
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createProductEntitlement(_SKU_EXTERNAL_REFERENCE_CODE))
		);

		Mockito.when(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION)
		);
	}

	private HttpStatusCode _postEnvironmentsOfflineActivationTokenValidation(
		String token) {

		ResponseEntity<Void> responseEntity =
			_cloudRestController.
				postEnvironmentsOfflineActivationTokenValidation(
					new JSONObject(
					).put(
						"token", token
					).toString());

		return responseEntity.getStatusCode();
	}

	private ResponseEntity<StreamingResponseBody>
			_postProductsVirtualEntryDownload(long virtualEntryId)
		throws Exception {

		RequestContextHolder.setRequestAttributes(
			new ServletRequestAttributes(new MockHttpServletRequest()));

		try {
			return _cloudRestController.postProductsVirtualEntryDownload(
				_PRODUCT_EXTERNAL_REFERENCE_CODE, virtualEntryId,
				_createOfflineActivationToken(
					_ENVIRONMENT_EXTERNAL_REFERENCE_CODE));
		}
		finally {
			RequestContextHolder.resetRequestAttributes();
		}
	}

	private void _verifyDXPLicenseXML(
			String description, String licenseEntryName,
			String licenseEntryType, int maxHttpSessions, String productName,
			String sizing)
		throws Exception {

		Mockito.verify(
			_licenseKeyExporter
		).toXML(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.eq(licenseEntryName),
			ArgumentMatchers.eq(licenseEntryType), ArgumentMatchers.anyInt(),
			ArgumentMatchers.eq(productName), ArgumentMatchers.any(),
			ArgumentMatchers.any(),
			ArgumentMatchers.eq(_ENVIRONMENT_EXTERNAL_REFERENCE_CODE),
			ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt(),
			ArgumentMatchers.eq(maxHttpSessions), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyLong(), ArgumentMatchers.eq(sizing),
			ArgumentMatchers.eq(description), ArgumentMatchers.any(),
			ArgumentMatchers.<String>any(), ArgumentMatchers.<String>any(),
			ArgumentMatchers.<String>any(), ArgumentMatchers.<String>any(),
			ArgumentMatchers.any(), ArgumentMatchers.any()
		);
	}

	private static final long _ACCOUNT_ID = 1000L;

	private static final String _ACTIVATION_CODE = "e9e3f0ef8e4d4a2e";

	private static final long _C_PRODUCT_ID = 3000L;

	private static final long _CONTRACT_ID = 4000L;

	private static final String _ENVIRONMENT_EXTERNAL_REFERENCE_CODE = "CNE-1";

	private static final long _ENVIRONMENT_ID = 2000L;

	private static final String _PEM_PUBLIC_KEY =
		"-----BEGIN PUBLIC KEY-----\npublic-key\n-----END PUBLIC KEY-----\n";

	private static final String _PRODUCT_EXTERNAL_REFERENCE_CODE =
		"PRDCT-ADDON";

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PRJCT-005";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE = "SKU-3000";

	private static final long _VIRTUAL_ENTRY_ID = 6000L;

	private static final String _VIRTUAL_ENTRY_SRC =
		"https://cdn.example.com/add-ons/addon-1.0.lpkg?signature=1";

	private AccountService _accountService;
	private AdminPermission _adminPermission;
	private CloudActivationRequestService _cloudActivationRequestService;
	private CloudRestController _cloudRestController;
	private CommerceProductService _commerceProductService;
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;
	private CommerceSkuService _commerceSkuService;
	private ContractService _contractService;
	private EntitlementService _entitlementService;
	private EnvironmentActivationPermission _environmentActivationPermission;
	private EnvironmentQuotaService _environmentQuotaService;
	private EnvironmentService _environmentService;
	private JWTSignatureValidator _jwtSignatureValidator;
	private LicenseKeyExporter _licenseKeyExporter;
	private LicenseKeyGenerator _licenseKeyGenerator;
	private ProductVersionService _productVersionService;

}