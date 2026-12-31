/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.exception.ExpiredActivationTokenException;
import com.liferay.one.exception.InvalidDXPRequestException;
import com.liferay.one.exception.InvalidSignatureException;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.license.LicenseKeyGenerator;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Project;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.DXPActivationService;
import com.liferay.one.service.DXPManifestService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentClusterService;
import com.liferay.one.service.EnvironmentQuotaService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.util.JWTSignatureValidator;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.StringUtil;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import java.lang.reflect.Method;

import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;

import java.security.KeyPair;
import java.security.KeyPairGenerator;

import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

/**
 * @author Amos Fong
 */
public class DXPEnvironmentsRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		_dxpEnvironmentsRestController = new DXPEnvironmentsRestController();

		_adminPermission = Mockito.mock(AdminPermission.class);
		_commerceProductService = Mockito.mock(CommerceProductService.class);
		_commerceProductVirtualSettingsService = Mockito.mock(
			CommerceProductVirtualSettingsService.class);
		_commerceSkuService = Mockito.mock(CommerceSkuService.class);
		_entitlementService = Mockito.mock(EntitlementService.class);
		_environmentActivationPermission = Mockito.mock(
			EnvironmentActivationPermission.class);
		_environmentClusterService = Mockito.mock(
			EnvironmentClusterService.class);
		_environmentService = Mockito.mock(EnvironmentService.class);
		_projectService = Mockito.mock(ProjectService.class);
		_userAccountService = Mockito.mock(UserAccountService.class);

		UserAccount userAccount = new UserAccount();

		userAccount.setId(_USER_ID);

		Mockito.when(
			_userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);

		EnvironmentQuotaService environmentQuotaService =
			new EnvironmentQuotaService();

		ReflectionTestUtils.setField(
			environmentQuotaService, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			environmentQuotaService, "_environmentService",
			_environmentService);

		_licenseKeyExporter = new LicenseKeyExporter();

		ReflectionTestUtils.setField(
			_licenseKeyExporter, "_licenseKeyGenerator",
			new LicenseKeyGenerator());

		Project project = new Project(
			new JSONObject(
			).put(
				"externalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"name", _PROJECT_NAME
			).put(
				"r_accountEntryToProject_accountEntryId", _ACCOUNT_ID
			));

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			project
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			project
		);

		Mockito.when(
			_environmentService.getDXPEnvironmentsByInstallationId(
				ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
				ArgumentMatchers.anyString())
		).thenReturn(
			Collections.emptyList()
		);

		DXPActivationService dxpActivationService = new DXPActivationService();

		ReflectionTestUtils.setField(
			dxpActivationService, "_environmentService", _environmentService);
		ReflectionTestUtils.setField(
			dxpActivationService, "_jwtSignatureValidator",
			new JWTSignatureValidator());

		DXPManifestService dxpManifestService = new DXPManifestService();

		ReflectionTestUtils.setField(
			dxpManifestService, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			dxpManifestService, "_commerceProductVirtualSettingsService",
			_commerceProductVirtualSettingsService);
		ReflectionTestUtils.setField(
			dxpManifestService, "_commerceSkuService", _commerceSkuService);
		ReflectionTestUtils.setField(
			dxpManifestService, "_entitlementService", _entitlementService);
		ReflectionTestUtils.setField(
			dxpManifestService, "_licenseKeyExporter", _licenseKeyExporter);
		ReflectionTestUtils.setField(
			dxpManifestService, "_projectService", _projectService);

		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_adminPermission",
			_adminPermission);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController,
			"_commerceProductVirtualSettingsService",
			_commerceProductVirtualSettingsService);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_dxpActivationService",
			dxpActivationService);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_dxpManifestService",
			dxpManifestService);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_environmentActivationPermission",
			_environmentActivationPermission);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_environmentQuotaService",
			environmentQuotaService);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_environmentService",
			_environmentService);
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_jwtSignatureValidator",
			new JWTSignatureValidator());
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_keyedLock", new KeyedLock());
		ReflectionTestUtils.setField(
			_dxpEnvironmentsRestController, "_userAccountService",
			_userAccountService);

		_keyPair = _generateKeyPair();

		_installationId = _getInstallationId(_keyPair);

		RequestContextHolder.setRequestAttributes(
			new ServletRequestAttributes(new MockHttpServletRequest()));
	}

	@AfterEach
	public void tearDown() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	public void testGetProjectsDXPActivationCodes() throws Exception {
		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_PRODUCTION);

		Mockito.when(
			_environmentService.getDXPEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createPendingEnvironment())
		);

		ResponseEntity<String> responseEntity =
			_dxpEnvironmentsRestController.getProjectsDXPActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray environmentTypesJSONArray = jsonObject.getJSONArray(
			"environmentTypes");

		Assertions.assertEquals(3, environmentTypesJSONArray.length());

		for (int i = 0; i < environmentTypesJSONArray.length(); i++) {
			JSONObject environmentTypeJSONObject =
				environmentTypesJSONArray.getJSONObject(i);

			Assertions.assertEquals(
				1, environmentTypeJSONObject.getInt("maxClusterNodes"));

			JSONArray activationCodesJSONArray =
				environmentTypeJSONObject.getJSONArray("activationCodes");

			if (Objects.equals(
					EnvironmentConstants.TYPE_PRODUCTION,
					environmentTypeJSONObject.getString("type"))) {

				Assertions.assertEquals(1, activationCodesJSONArray.length());

				JSONObject activationCodeJSONObject =
					activationCodesJSONArray.getJSONObject(0);

				Assertions.assertEquals(
					_ACTIVATION_CODE,
					activationCodeJSONObject.getString("activationCode"));
				Assertions.assertFalse(
					activationCodeJSONObject.has("lastCheckInDate"));
				Assertions.assertEquals(
					EnvironmentConstants.TYPE_PRODUCTION,
					activationCodeJSONObject.getString("type"));
				Assertions.assertFalse(
					activationCodeJSONObject.has("productVersion"));

				Assertions.assertEquals(
					0, environmentTypeJSONObject.getInt("availableCount"));
				Assertions.assertEquals(
					"2030-01-01T00:00:00Z",
					environmentTypeJSONObject.getString("endDate"));
				Assertions.assertEquals(
					"2026-01-01T00:00:00Z",
					environmentTypeJSONObject.getString("startDate"));
			}
			else {
				Assertions.assertEquals(0, activationCodesJSONArray.length());
				Assertions.assertFalse(
					environmentTypeJSONObject.has("endDate"));
				Assertions.assertFalse(
					environmentTypeJSONObject.has("startDate"));
				Assertions.assertEquals(
					0, environmentTypeJSONObject.getInt("totalCount"));
			}
		}
	}

	@Test
	public void testGetProjectsDXPActivationCodesAsAdmin() throws Exception {
		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_PRODUCTION);

		Mockito.when(
			_adminPermission.contains((Jwt)null)
		).thenReturn(
			true
		);

		Mockito.when(
			_environmentService.getDXPEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				new Environment(
					_createEnvironmentJSONObject(
					).put(
						"activationStatus",
						EnvironmentConstants.ACTIVATION_STATUS_ACTIVE
					).put(
						"lastCheckInDate", "2026-11-19T20:00:00Z"
					).put(
						"productVersion", "2027.Q1.0"
					)))
		);

		ResponseEntity<String> responseEntity =
			_dxpEnvironmentsRestController.getProjectsDXPActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray environmentTypesJSONArray = jsonObject.getJSONArray(
			"environmentTypes");

		for (int i = 0; i < environmentTypesJSONArray.length(); i++) {
			JSONObject environmentTypeJSONObject =
				environmentTypesJSONArray.getJSONObject(i);

			if (!Objects.equals(
					EnvironmentConstants.TYPE_PRODUCTION,
					environmentTypeJSONObject.getString("type"))) {

				continue;
			}

			JSONObject activationCodeJSONObject =
				environmentTypeJSONObject.getJSONArray(
					"activationCodes"
				).getJSONObject(
					0
				);

			Assertions.assertEquals(
				"2026-11-19T20:00:00Z",
				activationCodeJSONObject.getString("lastCheckInDate"));
			Assertions.assertEquals(
				"2027.Q1.0",
				activationCodeJSONObject.getString("productVersion"));
		}
	}

	@Test
	public void testHandleException() throws Exception {
		ExceptionHandlerMethodResolver exceptionHandlerMethodResolver =
			new ExceptionHandlerMethodResolver(
				DXPEnvironmentsRestController.class);

		for (PrincipalException principalException :
				List.of(
					new ExpiredActivationTokenException(),
					new InvalidSignatureException())) {

			Method method =
				exceptionHandlerMethodResolver.resolveMethodByThrowable(
					principalException);

			Assertions.assertEquals(
				DXPEnvironmentsRestController.class,
				method.getDeclaringClass());

			ResponseEntity<?> responseEntity =
				_dxpEnvironmentsRestController.handleException(
					principalException);

			Assertions.assertEquals(
				HttpStatus.UNAUTHORIZED, responseEntity.getStatusCode());

			ProblemDetail problemDetail =
				(ProblemDetail)responseEntity.getBody();

			Assertions.assertEquals(
				principalException.getMessage(), problemDetail.getDetail());
		}

		InvalidDXPRequestException invalidDXPRequestException =
			new InvalidDXPRequestException("Invalid DXP request");

		Method method = exceptionHandlerMethodResolver.resolveMethodByThrowable(
			invalidDXPRequestException);

		Assertions.assertEquals(
			DXPEnvironmentsRestController.class, method.getDeclaringClass());

		ResponseEntity<?> responseEntity =
			_dxpEnvironmentsRestController.handleException(
				invalidDXPRequestException);

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());

		ProblemDetail problemDetail = (ProblemDetail)responseEntity.getBody();

		Assertions.assertEquals(
			invalidDXPRequestException.getMessage(), problemDetail.getDetail());

		method = exceptionHandlerMethodResolver.resolveMethodByThrowable(
			new PrincipalException());

		Assertions.assertEquals(
			OneBaseRestController.class, method.getDeclaringClass());
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActive() throws Exception {
		_mockEnvironmentByExternalReferenceCode(
			_createActiveEnvironment(
				EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				_getPublicKey(_keyPair)));

		ResponseEntity<?> responseEntity =
			_dxpEnvironmentsRestController.patchProjectsDXPEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": false}");

		Assertions.assertEquals(
			HttpStatus.NO_CONTENT, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivationStatus(
			EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, null,
			_ENVIRONMENT_ID
		);
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithActiveTrue()
		throws Exception {

		Environment environment = _createDeactivatedEnvironment(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE,
			_getPublicKey(_keyPair));

		_mockReactivation(environment);

		Assertions.assertEquals(
			HttpStatus.NO_CONTENT, _reactivate().getStatusCode());

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivationStatus(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, null, _ENVIRONMENT_ID
		);
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithActiveTrueAndADeveloperEnvironment()
		throws Exception {

		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_DEVELOPER);
		_mockEnvironmentByExternalReferenceCode(
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE,
				_ENVIRONMENT_ID, _keyPair));

		Assertions.assertEquals(
			HttpStatus.NO_CONTENT, _reactivate().getStatusCode());

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivationStatus(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, null, _ENVIRONMENT_ID
		);
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithActiveTrueAndADeveloperEnvironmentAfterTheEntitlementEnds()
		throws Exception {

		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_NONPRODUCTION);
		_mockEnvironmentByExternalReferenceCode(
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE,
				_ENVIRONMENT_ID, _keyPair));

		Assertions.assertEquals(
			HttpStatus.UNPROCESSABLE_ENTITY, _reactivate().getStatusCode());

		_verifyNotDeactivated();
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithActiveTrueAndAPendingEnvironment()
		throws Exception {

		_mockReactivation(
			new Environment(
				_createEnvironmentJSONObject().put(
					"activationStatus",
					EnvironmentConstants.ACTIVATION_STATUS_INACTIVE)));

		Assertions.assertEquals(
			HttpStatus.NO_CONTENT, _reactivate().getStatusCode());

		Mockito.verify(
			_environmentService
		).updateEnvironmentActivationStatus(
			EnvironmentConstants.ACTIVATION_STATUS_PENDING, null,
			_ENVIRONMENT_ID
		);
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithActiveTrueAndAnActiveEnvironment()
		throws Exception {

		_mockReactivation(
			_createActiveEnvironment(
				EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				_getPublicKey(_keyPair)));

		Assertions.assertEquals(
			HttpStatus.NO_CONTENT, _reactivate().getStatusCode());

		_verifyNotDeactivated();
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithActiveTrueAndInstallationActivated()
		throws Exception {

		_mockReactivation(
			_createDeactivatedEnvironment(
				EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				_getPublicKey(_keyPair)));

		Mockito.when(
			_environmentService.getDXPEnvironmentsByInstallationId(
				EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, _installationId)
		).thenReturn(
			List.of(
				_createActiveEnvironment(
					EnvironmentConstants.ACTIVATION_MODE_OFFLINE, _keyPair))
		);

		ResponseEntity<?> responseEntity = _reactivate();

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseEntity.getStatusCode());

		ProblemDetail problemDetail = (ProblemDetail)responseEntity.getBody();

		Assertions.assertEquals(
			"The installation is already activated with another activation " +
				"code",
			problemDetail.getDetail());

		_verifyNotDeactivated();
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithActiveTrueAndNoQuotaLeft()
		throws Exception {

		Environment environment = _createDeactivatedEnvironment(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE,
			_getPublicKey(_keyPair));

		_mockReactivation(environment);

		Mockito.when(
			_environmentService.getDXPEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(environment, _createPendingEnvironment())
		);

		ResponseEntity<?> responseEntity = _reactivate();

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseEntity.getStatusCode());

		ProblemDetail problemDetail = (ProblemDetail)responseEntity.getBody();

		Assertions.assertEquals(
			"There are no production DXP installations left to activate",
			problemDetail.getDetail());

		_verifyNotDeactivated();
	}

	@Test
	public void testPatchProjectsDXPEnvironmentsActiveWithAnotherProject()
		throws Exception {

		_mockEnvironmentByExternalReferenceCode(
			new Environment(
				_createEnvironmentJSONObject(
				).put(
					"activationStatus",
					EnvironmentConstants.ACTIVATION_STATUS_ACTIVE
				).put(
					"r_projectToEnvironment_c_projectERC", "ANOTHER-PROJECT"
				)));

		ResponseEntity<?> responseEntity =
			_dxpEnvironmentsRestController.patchProjectsDXPEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": false}");

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseEntity.getStatusCode());

		_verifyNotDeactivated();
	}

	@Test
	public void testPostProjectsDXPActivationCodes() throws Exception {
		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_PRODUCTION);

		Mockito.when(
			_environmentService.addPendingEnvironment(
				ArgumentMatchers.eq(_ACCOUNT_ID), ArgumentMatchers.anyString(),
				ArgumentMatchers.isNull(),
				ArgumentMatchers.eq(EnvironmentConstants.OFFERING_DXP),
				ArgumentMatchers.eq(_PROJECT_EXTERNAL_REFERENCE_CODE),
				ArgumentMatchers.eq(EnvironmentConstants.TYPE_PRODUCTION),
				ArgumentMatchers.eq(0L))
		).thenReturn(
			_createPendingEnvironment()
		);

		ResponseEntity<?> responseEntity =
			_dxpEnvironmentsRestController.postProjectsDXPActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createTypeJSON(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(
			(String)responseEntity.getBody());

		Assertions.assertEquals(
			EnvironmentConstants.TYPE_PRODUCTION, jsonObject.getString("type"));

		Mockito.when(
			_environmentService.getDXPEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createPendingEnvironment())
		);

		responseEntity =
			_dxpEnvironmentsRestController.postProjectsDXPActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createTypeJSON(EnvironmentConstants.TYPE_PRODUCTION));

		Assertions.assertEquals(
			HttpStatus.UNPROCESSABLE_ENTITY, responseEntity.getStatusCode());

		responseEntity =
			_dxpEnvironmentsRestController.postProjectsDXPActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createTypeJSON(EnvironmentConstants.TYPE_NONPRODUCTION));

		Assertions.assertEquals(
			HttpStatus.UNPROCESSABLE_ENTITY, responseEntity.getStatusCode());

		responseEntity =
			_dxpEnvironmentsRestController.postProjectsDXPActivationCodes(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				_createTypeJSON(EnvironmentConstants.TYPE_UAT));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService
		).addPendingEnvironment(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testPostProjectsDXPDeveloperActivationCode() throws Exception {
		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_DEVELOPER);

		Environment environment = _createDeveloperEnvironment(
			EnvironmentConstants.ACTIVATION_STATUS_PENDING, _ENVIRONMENT_ID,
			null);

		Mockito.when(
			_environmentService.addPendingEnvironment(
				ArgumentMatchers.eq(_ACCOUNT_ID), ArgumentMatchers.anyString(),
				ArgumentMatchers.isNull(),
				ArgumentMatchers.eq(EnvironmentConstants.OFFERING_DXP),
				ArgumentMatchers.eq(_PROJECT_EXTERNAL_REFERENCE_CODE),
				ArgumentMatchers.eq(EnvironmentConstants.TYPE_DEVELOPER),
				ArgumentMatchers.eq(_USER_ID))
		).thenReturn(
			environment
		);

		ResponseEntity<?> responseEntity =
			_dxpEnvironmentsRestController.
				postProjectsDXPDeveloperActivationCode(
					null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(
			(String)responseEntity.getBody());

		Assertions.assertEquals(
			_ACTIVATION_CODE, jsonObject.getString("activationCode"));
		Assertions.assertEquals(
			EnvironmentConstants.TYPE_DEVELOPER, jsonObject.getString("type"));
	}

	@Test
	public void testPostProjectsDXPDeveloperActivationCodeReturnsTheExistingCode()
		throws Exception {

		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_DEVELOPER);

		Mockito.when(
			_environmentService.fetchDXPDeveloperEnvironment(
				_PROJECT_EXTERNAL_REFERENCE_CODE, _USER_ID)
		).thenReturn(
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE,
				_ENVIRONMENT_ID, _keyPair)
		);

		ResponseEntity<?> responseEntity =
			_dxpEnvironmentsRestController.
				postProjectsDXPDeveloperActivationCode(
					null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(
			(String)responseEntity.getBody());

		Assertions.assertEquals(
			_ACTIVATION_CODE, jsonObject.getString("activationCode"));

		Mockito.verify(
			_environmentService, Mockito.never()
		).addPendingEnvironment(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testPostProjectsDXPDeveloperActivationCodeWithoutDeveloperEntitlement()
		throws Exception {

		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_NONPRODUCTION);

		ResponseEntity<?> responseEntity =
			_dxpEnvironmentsRestController.
				postProjectsDXPDeveloperActivationCode(
					null, _PROJECT_EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(
			HttpStatus.UNPROCESSABLE_ENTITY, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService, Mockito.never()
		).addPendingEnvironment(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString(),
			ArgumentMatchers.any(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundle() throws Exception {
		_mockEnvironmentByActivationCode(_createPendingEnvironment());
		_mockApp();

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		String installationId = _getInstallationId(_keyPair);

		Mockito.verify(
			_environmentService
		).updateDXPEnvironmentActivation(
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE, _ENVIRONMENT_ID,
			installationId, _getPublicKey(_keyPair)
		);

		Map<String, String> zipEntries = _readZipEntries(responseEntity);

		Assertions.assertEquals(
			"lpkg", zipEntries.get("apps/" + _APP_ENTRY_UUID + ".lpkg"));

		JSONObject manifestJSONObject = new JSONObject(
			zipEntries.get("manifest.json"));

		String licenseXML = new String(
			Base64.getDecoder(
			).decode(
				manifestJSONObject.getString("licenseXML")
			),
			StandardCharsets.UTF_8);

		Assertions.assertTrue(
			licenseXML.contains(
				"<installation-id>" + installationId + "</installation-id>"));
		Assertions.assertTrue(licenseXML.contains("<status>active</status>"));
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithAnotherInstallationID()
		throws Exception {

		_mockEnvironmentByActivationCode(_createPendingEnvironment());

		Assertions.assertThrows(
			InvalidSignatureException.class,
			() -> _postProjectsDXPOfflineActivationBundle(
				_createSignedJWT(
					_keyPair,
					new JWTClaimsSet.Builder(
					).claim(
						"installationId", _getInstallationId(_generateKeyPair())
					).claim(
						"publicKey", _getPublicKey(_keyPair)
					).build())));

		_verifyNotActivated();
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithAnotherKeyPair()
		throws Exception {

		_mockEnvironmentByActivationCode(_createPendingEnvironment());

		Assertions.assertThrows(
			InvalidSignatureException.class,
			() -> _postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _generateKeyPair())));

		_verifyNotActivated();
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithDeactivatedActivationCode()
		throws Exception {

		_mockEnvironmentByActivationCode(
			_createDeactivatedEnvironment(
				EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
				_getPublicKey(_keyPair)));

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseEntity.getStatusCode());

		_verifyNotActivated();
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithDeveloperActivationCode()
		throws Exception {

		_mockApp();
		_mockDeveloperEnvironment();

		Mockito.when(
			_entitlementService.getProjectEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createDXPEntitlement(EnvironmentConstants.TYPE_DEVELOPER),
				_createAppEntitlement(
					EntitlementConstants.TERMINATION_STATUS_ACTIVE))
		);

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService
		).updateDXPEnvironmentActivation(
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE, _ENVIRONMENT_ID,
			_installationId, _getPublicKey(_keyPair)
		);

		_verifyNoDeveloperEnvironmentAdded();

		Map<String, String> zipEntries = _readZipEntries(responseEntity);

		Assertions.assertEquals(
			"lpkg", zipEntries.get("apps/" + _APP_ENTRY_UUID + ".lpkg"));

		JSONObject manifestJSONObject = new JSONObject(
			zipEntries.get("manifest.json"));

		String licenseXML = _getPortalLicenseXML(
			new String(
				Base64.getDecoder(
				).decode(
					manifestJSONObject.getString("licenseXML")
				),
				StandardCharsets.UTF_8));

		Assertions.assertTrue(
			licenseXML.contains(
				"<product-name>DXP Development</product-name>"));

		Assertions.assertFalse(licenseXML.contains("2030"));
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithDeveloperActivationCodeAfterTheEntitlementEnds()
		throws Exception {

		_mockDeveloperEnvironment();
		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_NONPRODUCTION);

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(
			HttpStatus.UNPROCESSABLE_ENTITY, responseEntity.getStatusCode());
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithDeveloperActivationCodeOfADeactivatedInstallation()
		throws Exception {

		_mockDeveloperEnvironments(
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, 2001L,
				_generateKeyPair()),
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE,
				_ENVIRONMENT_ID, _keyPair));

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseEntity.getStatusCode());

		_verifyNoDeveloperEnvironmentAdded();
		_verifyNotActivated();
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithDeveloperActivationCodeOfAnotherInstallation()
		throws Exception {

		_mockApp();
		_mockDeveloperEnvironments(
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, _ENVIRONMENT_ID,
				_generateKeyPair()));
		_mockDeveloperEnvironmentAdded(
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE);

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_environmentService
		).addActiveEnvironment(
			_ACCOUNT_ID, _ACTIVATION_CODE,
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE, null, _installationId,
			EnvironmentConstants.OFFERING_DXP, _PROJECT_EXTERNAL_REFERENCE_CODE,
			_getPublicKey(_keyPair), EnvironmentConstants.TYPE_DEVELOPER,
			_USER_ID
		);

		_verifyNotActivated();
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithInstallationActivated()
		throws Exception {

		_mockEnvironmentByActivationCode(_createPendingEnvironment());

		Mockito.when(
			_environmentService.getDXPEnvironmentsByInstallationId(
				EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
				_getInstallationId(_keyPair))
		).thenReturn(
			List.of(
				_createActiveEnvironment(
					EnvironmentConstants.ACTIVATION_MODE_ONLINE, _keyPair))
		);

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseEntity.getStatusCode());

		_verifyNotActivated();
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithInvalidToken()
		throws Exception {

		_mockEnvironmentByActivationCode(_createPendingEnvironment());

		Assertions.assertThrows(
			InvalidSignatureException.class,
			() -> _postProjectsDXPOfflineActivationBundle("not.a.token"));

		InvalidDXPRequestException invalidDXPRequestException =
			Assertions.assertThrows(
				InvalidDXPRequestException.class,
				() -> _postProjectsDXPOfflineActivationBundle(
					StringPool.BLANK));

		Assertions.assertEquals(
			"The request is missing a required value",
			invalidDXPRequestException.getMessage());

		_verifyNotActivated();
	}

	@Test
	public void testPostProjectsDXPOfflineActivationBundleWithUsedActivationCode()
		throws Exception {

		_mockEnvironmentByActivationCode(
			_createActiveEnvironment(
				EnvironmentConstants.ACTIVATION_MODE_OFFLINE, _keyPair));
		_mockApp();

		ResponseEntity<?> responseEntity =
			_postProjectsDXPOfflineActivationBundle(
				_createActivationToken(_keyPair, _keyPair));

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Map<String, String> zipEntries = _readZipEntries(responseEntity);

		Assertions.assertTrue(zipEntries.containsKey("manifest.json"));

		KeyPair keyPair = _generateKeyPair();

		responseEntity = _postProjectsDXPOfflineActivationBundle(
			_createActivationToken(keyPair, keyPair));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseEntity.getStatusCode());

		_verifyNotActivated();
	}

	private String _createActivationToken(
			KeyPair publicKeyPair, KeyPair signingKeyPair)
		throws Exception {

		return _createSignedJWT(
			signingKeyPair,
			new JWTClaimsSet.Builder(
			).claim(
				"installationId", _getInstallationId(publicKeyPair)
			).claim(
				"publicKey", _getPublicKey(publicKeyPair)
			).build());
	}

	private Environment _createActiveEnvironment(
		String activationMode, KeyPair keyPair) {

		return new Environment(
			_createEnvironmentJSONObject(
			).put(
				"activationMode", activationMode
			).put(
				"activationStatus",
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE
			).put(
				"externalEnvironmentId", _getInstallationId(keyPair)
			).put(
				"publicKey", _getPublicKey(keyPair)
			));
	}

	private Environment _createActiveEnvironment(
		String activationMode, String publicKey) {

		return new Environment(
			_createEnvironmentJSONObject(
			).put(
				"activationMode", activationMode
			).put(
				"activationStatus",
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE
			).put(
				"externalEnvironmentId", _installationId
			).put(
				"publicKey", publicKey
			));
	}

	private Entitlement _createAppEntitlement(String terminationStatus) {
		return new Entitlement(
			new JSONObject(
			).put(
				"id", 2L
			).put(
				"skuExternalReferenceCode", _SKU_EXTERNAL_REFERENCE_CODE
			).put(
				"terminationStatus", terminationStatus
			));
	}

	private Entitlement _createDXPEntitlement(String type) {
		return _createDXPEntitlement(
			"2030-01-01T00:00:00Z", "DXP Self-Hosted Production Sizing 3",
			type);
	}

	private Entitlement _createDXPEntitlement(
		String effectiveEndDate, String name, String type) {

		return _createDXPEntitlement(
			effectiveEndDate, name, "2026-01-01T00:00:00Z",
			EntitlementConstants.TERMINATION_STATUS_ACTIVE, type);
	}

	private Entitlement _createDXPEntitlement(
		String effectiveEndDate, String name, String startDate,
		String terminationStatus, String type) {

		return new Entitlement(
			new JSONObject(
			).put(
				"effectiveEndDate", effectiveEndDate
			).put(
				"id", 1L
			).put(
				"licenseKeyFamily",
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP
			).put(
				"licenseKeyType", type
			).put(
				"maxQuantity", 1
			).put(
				"name", name
			).put(
				"startDate", startDate
			).put(
				"terminationStatus", terminationStatus
			));
	}

	private Environment _createDeactivatedEnvironment(
		String activationMode, String publicKey) {

		return new Environment(
			_createEnvironmentJSONObject(
			).put(
				"activationMode", activationMode
			).put(
				"activationStatus",
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE
			).put(
				"externalEnvironmentId", _installationId
			).put(
				"publicKey", publicKey
			));
	}

	private Environment _createDeveloperEnvironment(
		String activationStatus, long id, KeyPair keyPair) {

		JSONObject jsonObject = _createEnvironmentJSONObject(
		).put(
			"activationStatus", activationStatus
		).put(
			"externalReferenceCode", "DXPE-" + id
		).put(
			"id", id
		).put(
			"r_userToEnvironment_userId", _USER_ID
		).put(
			"type", EnvironmentConstants.TYPE_DEVELOPER
		);

		if (keyPair != null) {
			jsonObject.put(
				"activationMode", EnvironmentConstants.ACTIVATION_MODE_ONLINE
			).put(
				"externalEnvironmentId", _getInstallationId(keyPair)
			).put(
				"publicKey", _getPublicKey(keyPair)
			);
		}

		return new Environment(jsonObject);
	}

	private JSONObject _createEnvironmentJSONObject() {
		return new JSONObject(
		).put(
			"activationCode", _ACTIVATION_CODE
		).put(
			"externalReferenceCode", _ENVIRONMENT_EXTERNAL_REFERENCE_CODE
		).put(
			"id", _ENVIRONMENT_ID
		).put(
			"offering", EnvironmentConstants.OFFERING_DXP
		).put(
			"r_accountEntryToEnvironment_accountEntryId", _ACCOUNT_ID
		).put(
			"r_projectToEnvironment_c_projectERC",
			_PROJECT_EXTERNAL_REFERENCE_CODE
		).put(
			"type", EnvironmentConstants.TYPE_PRODUCTION
		);
	}

	private Environment _createPendingEnvironment() {
		return new Environment(
			_createEnvironmentJSONObject().put(
				"activationStatus",
				EnvironmentConstants.ACTIVATION_STATUS_PENDING));
	}

	private String _createSignedJWT(KeyPair keyPair, JWTClaimsSet jwtClaimsSet)
		throws Exception {

		SignedJWT signedJWT = new SignedJWT(
			new JWSHeader(JWSAlgorithm.RS256), jwtClaimsSet);

		signedJWT.sign(new RSASSASigner(keyPair.getPrivate()));

		return signedJWT.serialize();
	}

	private String _createTypeJSON(String type) {
		return new JSONObject(
		).put(
			"type", type
		).toString();
	}

	private KeyPair _generateKeyPair() throws Exception {
		KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

		keyPairGenerator.initialize(2048);

		return keyPairGenerator.generateKeyPair();
	}

	private String _getInstallationId(KeyPair keyPair) {
		UUID uuid = UUID.nameUUIDFromBytes(
			keyPair.getPublic(
			).getEncoded());

		return StringUtil.toUpperCase(uuid.toString());
	}

	private String _getPortalLicenseXML(String licenseXML) {
		int index = licenseXML.indexOf("<apps>");

		if (index < 0) {
			index = licenseXML.indexOf("</license>");
		}

		return licenseXML.substring(licenseXML.indexOf("<license>"), index);
	}

	private String _getPublicKey(KeyPair keyPair) {
		Base64.Encoder encoder = Base64.getEncoder();

		return encoder.encodeToString(
			keyPair.getPublic(
			).getEncoded());
	}

	private void _mockActiveDXPEntitlement(String type) throws Exception {
		Mockito.when(
			_entitlementService.getActiveEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createDXPEntitlement(type))
		);

		Mockito.when(
			_entitlementService.hasActiveDXPEntitlement(
				Mockito.eq(_PROJECT_EXTERNAL_REFERENCE_CODE),
				Mockito.anyString())
		).thenReturn(
			false
		);

		Mockito.when(
			_entitlementService.hasActiveDXPEntitlement(
				_PROJECT_EXTERNAL_REFERENCE_CODE, type)
		).thenReturn(
			true
		);
	}

	@SuppressWarnings("unchecked")
	private void _mockApp() throws Exception {
		Mockito.when(
			_entitlementService.getProjectEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createDXPEntitlement(EnvironmentConstants.TYPE_PRODUCTION),
				_createAppEntitlement(
					EntitlementConstants.TERMINATION_STATUS_ACTIVE))
		);

		Mockito.when(
			_commerceSkuService.fetchProductId(_SKU_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_C_PRODUCT_ID
		);

		Product product = new Product();

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(
			() -> ProductSpecificationConstants.KEY_APP_ENTRY_UUID);
		productSpecification.setValue(() -> Map.of("en_US", _APP_ENTRY_UUID));

		product.setExternalReferenceCode(_PRODUCT_EXTERNAL_REFERENCE_CODE);
		product.setName(() -> Map.of("en_US", "Add On"));
		product.setProductId(_C_PRODUCT_ID);
		product.setProductSpecifications(
			() -> new ProductSpecification[] {productSpecification});

		Mockito.when(
			_commerceProductService.fetchProduct(_C_PRODUCT_ID)
		).thenReturn(
			product
		);

		Mockito.when(
			_commerceProductService.fetchProduct(
				_PRODUCT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			product
		);

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			new ProductVirtualSettingsFileEntry();

		productVirtualSettingsFileEntry.setId(_VIRTUAL_ENTRY_ID);
		productVirtualSettingsFileEntry.setSrc(_VIRTUAL_ENTRY_SRC);
		productVirtualSettingsFileEntry.setVersion("1.0.0");

		Mockito.when(
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(_C_PRODUCT_ID, "2027.Q1.0")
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
			_commerceProductVirtualSettingsService.getSHA256Checksum(
				productVirtualSettingsFileEntry)
		).thenReturn(
			"checksum"
		);

		HttpResponse<InputStream> httpResponse = Mockito.mock(
			HttpResponse.class);

		Mockito.when(
			httpResponse.body()
		).thenAnswer(
			invocation -> new ByteArrayInputStream(
				"lpkg".getBytes(StandardCharsets.UTF_8))
		);

		Mockito.when(
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				_VIRTUAL_ENTRY_SRC)
		).thenReturn(
			httpResponse
		);
	}

	private void _mockDXPEntitlement(String type) throws Exception {
		Mockito.when(
			_entitlementService.getProjectEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(_createDXPEntitlement(type))
		);
	}

	private void _mockDeveloperEnvironment() throws Exception {
		_mockDeveloperEnvironments(
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_PENDING, _ENVIRONMENT_ID,
				null));
	}

	private void _mockDeveloperEnvironmentAdded(String activationMode)
		throws Exception {

		Mockito.when(
			_environmentService.addActiveEnvironment(
				_ACCOUNT_ID, _ACTIVATION_CODE, activationMode, null,
				_installationId, EnvironmentConstants.OFFERING_DXP,
				_PROJECT_EXTERNAL_REFERENCE_CODE, _getPublicKey(_keyPair),
				EnvironmentConstants.TYPE_DEVELOPER, _USER_ID)
		).thenReturn(
			_createDeveloperEnvironment(
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
				_ADDED_ENVIRONMENT_ID, _keyPair)
		);
	}

	private void _mockDeveloperEnvironments(Environment... environments)
		throws Exception {

		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_DEVELOPER);
		_mockDXPEntitlement(EnvironmentConstants.TYPE_DEVELOPER);
		Mockito.when(
			_environmentService.getDXPDeveloperEnvironments(_ACTIVATION_CODE)
		).thenReturn(
			List.of(environments)
		);

		Mockito.when(
			_environmentService.getDXPEnvironmentsByActivationCode(
				_ACTIVATION_CODE)
		).thenReturn(
			List.of(environments)
		);
	}

	private void _mockEnvironmentByActivationCode(Environment environment)
		throws Exception {

		Mockito.when(
			_environmentService.getDXPEnvironmentsByActivationCode(
				_ACTIVATION_CODE)
		).thenReturn(
			List.of(environment)
		);
	}

	private void _mockEnvironmentByExternalReferenceCode(
			Environment environment)
		throws Exception {

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				_ENVIRONMENT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			environment
		);
	}

	private void _mockReactivation(Environment environment) throws Exception {
		_mockActiveDXPEntitlement(EnvironmentConstants.TYPE_PRODUCTION);
		_mockEnvironmentByExternalReferenceCode(environment);

		Mockito.when(
			_environmentService.getDXPEnvironments(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(environment)
		);
	}

	private ResponseEntity<?> _postProjectsDXPOfflineActivationBundle(
			String activationToken)
		throws Exception {

		return _dxpEnvironmentsRestController.
			postProjectsDXPOfflineActivationBundle(
				null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				new JSONObject(
				).put(
					"activationCode", _ACTIVATION_CODE
				).put(
					"activationToken", activationToken
				).put(
					"dxpVersion", "2027.Q1.0"
				).toString());
	}

	private ResponseEntity<?> _reactivate() throws Exception {
		return _dxpEnvironmentsRestController.
			patchProjectsDXPEnvironmentsActive(
				null, _ENVIRONMENT_EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE, "{\"active\": true}");
	}

	private Map<String, String> _readZipEntries(
			ResponseEntity<?> responseEntity)
		throws Exception {

		ByteArrayOutputStream byteArrayOutputStream =
			new ByteArrayOutputStream();

		InputStreamResource inputStreamResource =
			(InputStreamResource)responseEntity.getBody();

		try (InputStream inputStream = inputStreamResource.getInputStream()) {
			inputStream.transferTo(byteArrayOutputStream);
		}

		Map<String, String> zipEntries = new HashMap<>();

		try (ZipInputStream zipInputStream = new ZipInputStream(
				new ByteArrayInputStream(
					byteArrayOutputStream.toByteArray()))) {

			ZipEntry zipEntry = null;

			while ((zipEntry = zipInputStream.getNextEntry()) != null) {
				zipEntries.put(
					zipEntry.getName(),
					new String(
						zipInputStream.readAllBytes(), StandardCharsets.UTF_8));
			}
		}

		return zipEntries;
	}

	private void _verifyNoDeveloperEnvironmentAdded() throws Exception {
		Mockito.verify(
			_environmentService, Mockito.never()
		).addActiveEnvironment(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.any(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyLong()
		);
	}

	private void _verifyNotActivated() throws Exception {
		Mockito.verify(
			_environmentService, Mockito.never()
		).updateDXPEnvironmentActivation(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyString(), ArgumentMatchers.any()
		);
	}

	private void _verifyNotDeactivated() throws Exception {
		Mockito.verify(
			_environmentService, Mockito.never()
		).updateEnvironmentActivationStatus(
			ArgumentMatchers.anyString(), ArgumentMatchers.any(),
			ArgumentMatchers.anyLong()
		);
	}

	private static final long _ACCOUNT_ID = 1000L;

	private static final String _ACTIVATION_CODE = "e9e3f0ef8e4d4a2e";

	private static final long _ADDED_ENVIRONMENT_ID = 2002L;

	private static final String _APP_ENTRY_UUID = "app-entry-uuid-1";

	private static final long _C_PRODUCT_ID = 3000L;

	private static final String _ENVIRONMENT_EXTERNAL_REFERENCE_CODE = "DXPE-1";

	private static final long _ENVIRONMENT_ID = 2000L;

	private static final String _PRODUCT_EXTERNAL_REFERENCE_CODE =
		"PRDCT-ADDON";

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PRJCT-005";

	private static final String _PROJECT_NAME = "Acme Project";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE = "SKU-3000";

	private static final long _USER_ID = 7000L;

	private static final long _VIRTUAL_ENTRY_ID = 6000L;

	private static final String _VIRTUAL_ENTRY_SRC =
		"https://cdn.example.com/add-ons/addon-1.0.lpkg?signature=1";

	private AdminPermission _adminPermission;
	private CommerceProductService _commerceProductService;
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;
	private CommerceSkuService _commerceSkuService;
	private DXPEnvironmentsRestController _dxpEnvironmentsRestController;
	private EntitlementService _entitlementService;
	private EnvironmentActivationPermission _environmentActivationPermission;
	private EnvironmentClusterService _environmentClusterService;
	private EnvironmentService _environmentService;
	private String _installationId;
	private KeyPair _keyPair;
	private LicenseKeyExporter _licenseKeyExporter;
	private ProjectService _projectService;
	private UserAccountService _userAccountService;

}