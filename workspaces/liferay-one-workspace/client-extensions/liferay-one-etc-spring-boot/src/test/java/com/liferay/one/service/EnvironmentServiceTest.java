/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.exception.EnvironmentActivationAlreadyRequestedException;
import com.liferay.one.model.Environment;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;

import java.net.URI;

import java.time.Instant;

import java.util.List;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Amos Fong
 */
@DisplayName("[SVC-ENVIRONMENTSERVICE] EnvironmentService")
public class EnvironmentServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		_environmentService = Mockito.spy(new EnvironmentService());

		ReflectionTestUtils.setField(
			_environmentService, "_keyedLock", new KeyedLock());
	}

	@Test
	public void testAddActivationEnvironmentThrowsForDuplicate()
		throws Exception {

		Environment environment = Mockito.mock(Environment.class);

		Mockito.when(
			environment.getExternalReferenceCode()
		).thenReturn(
			"ENV-1"
		);

		Mockito.doReturn(
			environment
		).when(
			_environmentService
		).fetchActivationEnvironment(
			_ACCOUNT_ENTRY_ID, EnvironmentConstants.OFFERING_PAAS, _PROJECT_ERC
		);

		Assertions.assertEquals(
			"Environment ENV-1 already exists",
			Assertions.assertThrows(
				EnvironmentActivationAlreadyRequestedException.class,
				() -> _environmentService.addActivationEnvironment(
					_ACCOUNT_ENTRY_ID, _CONTRACT_ID, new JSONObject(),
					EnvironmentConstants.OFFERING_PAAS, _PROJECT_ERC)
			).getMessage());
	}

	@Test
	public void testAddActiveEnvironment() throws Exception {
		TestEnvironmentService testEnvironmentService =
			new TestEnvironmentService();

		testEnvironmentService.addActiveEnvironment(
			_ACCOUNT_ENTRY_ID, "CODE-1",
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE, null,
			"INSTALLATION-1", EnvironmentConstants.OFFERING_DXP, _PROJECT_ERC,
			_PEM_PUBLIC_KEY, EnvironmentConstants.TYPE_DEVELOPER, _USER_ID);

		JSONObject bodyJSONObject = new JSONObject(
			testEnvironmentService._body);

		Assertions.assertEquals(
			"CODE-1", bodyJSONObject.getString("activationCode"));
		Assertions.assertEquals(
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
			bodyJSONObject.getString("activationMode"));
		Assertions.assertEquals(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
			bodyJSONObject.getString("activationStatus"));
		Assertions.assertEquals(
			"INSTALLATION-1",
			bodyJSONObject.getString("externalEnvironmentId"));
		Assertions.assertEquals(
			EnvironmentConstants.OFFERING_DXP,
			bodyJSONObject.getString("offering"));
		Assertions.assertEquals(
			"publickey", bodyJSONObject.getString("publicKey"));
		Assertions.assertEquals(
			_ACCOUNT_ENTRY_ID,
			bodyJSONObject.getLong(
				"r_accountEntryToEnvironment_accountEntryId"));
		Assertions.assertEquals(
			_PROJECT_ERC,
			bodyJSONObject.getString("r_projectToEnvironment_c_projectERC"));
		Assertions.assertEquals(
			_USER_ID, bodyJSONObject.getLong("r_userToEnvironment_userId"));
		Assertions.assertEquals(
			EnvironmentConstants.TYPE_DEVELOPER,
			bodyJSONObject.getString("type"));
	}

	@Test
	public void testAddPendingEnvironment() throws Exception {
		TestEnvironmentService testEnvironmentService =
			new TestEnvironmentService();

		testEnvironmentService.addPendingEnvironment(
			_ACCOUNT_ENTRY_ID, "CODE-1", null,
			EnvironmentConstants.OFFERING_DXP, _PROJECT_ERC,
			EnvironmentConstants.TYPE_DEVELOPER, _USER_ID);

		JSONObject bodyJSONObject = new JSONObject(
			testEnvironmentService._body);

		Assertions.assertEquals(
			"CODE-1", bodyJSONObject.getString("activationCode"));
		Assertions.assertEquals(
			EnvironmentConstants.ACTIVATION_STATUS_PENDING,
			bodyJSONObject.getString("activationStatus"));
		Assertions.assertFalse(bodyJSONObject.has("externalEnvironmentId"));
		Assertions.assertEquals(
			_USER_ID, bodyJSONObject.getLong("r_userToEnvironment_userId"));
		Assertions.assertEquals(
			EnvironmentConstants.TYPE_DEVELOPER,
			bodyJSONObject.getString("type"));

		Assertions.assertEquals(
			"/o/c/environments", testEnvironmentService._uri.getPath());
	}

	@Test
	public void testFetchCloudNativeEnvironmentByActivationCodeEscapesQuotes()
		throws Exception {

		Mockito.doReturn(
			null
		).when(
			_environmentService
		).fetchEnvironment(
			Mockito.anyString()
		);

		_environmentService.fetchCloudNativeEnvironmentByActivationCode(
			"x') or (activationCode ne 'x");

		Mockito.verify(
			_environmentService
		).fetchEnvironment(
			StringBundler.concat(
				"(activationCode eq 'x'') or (activationCode ne ''x') and ",
				"(offering eq '", EnvironmentConstants.OFFERING_CLOUD_NATIVE,
				"')")
		);
	}

	@Test
	public void testFetchCloudNativeEnvironmentByEnvironmentId()
		throws Exception {

		Environment environment = Mockito.mock(Environment.class);

		Mockito.doReturn(
			environment
		).when(
			_environmentService
		).fetchEnvironment(
			Mockito.anyString()
		);

		Assertions.assertSame(
			environment,
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				"x'y"));

		Mockito.verify(
			_environmentService
		).fetchEnvironment(
			StringBundler.concat(
				"(activationStatus eq '",
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
				"') and (externalEnvironmentId eq 'x''y') and (offering eq '",
				EnvironmentConstants.OFFERING_CLOUD_NATIVE, "')")
		);

		Mockito.verify(
			_environmentService, Mockito.never()
		).fetchEnvironmentByExternalReferenceCode(
			Mockito.anyString()
		);
	}

	@Test
	public void testFetchCloudNativeEnvironmentByEnvironmentIdFallsBackToExternalReferenceCode()
		throws Exception {

		Environment environment = _mockEnvironmentByExternalReferenceCode(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, "",
			EnvironmentConstants.OFFERING_CLOUD_NATIVE);

		Assertions.assertSame(
			environment,
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				"CNE-1"));
	}

	@Test
	public void testFetchCloudNativeEnvironmentByEnvironmentIdIgnoresBackfilledEnvironment()
		throws Exception {

		_mockEnvironmentByExternalReferenceCode(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, "CNE-2",
			EnvironmentConstants.OFFERING_CLOUD_NATIVE);

		Assertions.assertNull(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				"CNE-1"));
	}

	@Test
	public void testFetchCloudNativeEnvironmentByEnvironmentIdIgnoresOtherOffering()
		throws Exception {

		_mockEnvironmentByExternalReferenceCode(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, "",
			EnvironmentConstants.OFFERING_DXP);

		Assertions.assertNull(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				"CNE-1"));
	}

	@Test
	public void testFetchCloudNativeEnvironmentByEnvironmentIdIgnoresUnlinkedEnvironment()
		throws Exception {

		_mockEnvironmentByExternalReferenceCode(
			EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, "",
			EnvironmentConstants.OFFERING_CLOUD_NATIVE);

		Assertions.assertNull(
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				"CNE-1"));
	}

	@Test
	public void testFetchDXPDeveloperEnvironment() throws Exception {
		Mockito.doReturn(
			null
		).when(
			_environmentService
		).fetchEnvironment(
			Mockito.anyString()
		);

		_environmentService.fetchDXPDeveloperEnvironment("x'y", _USER_ID);

		Mockito.verify(
			_environmentService
		).fetchEnvironment(
			StringBundler.concat(
				"(offering eq '", EnvironmentConstants.OFFERING_DXP,
				"') and (r_projectToEnvironment_c_projectERC eq 'x''y') and ",
				"(r_userToEnvironment_userId eq '", _USER_ID,
				"') and (type eq '", EnvironmentConstants.TYPE_DEVELOPER, "')")
		);
	}

	@Test
	public void testGetDXPDeveloperEnvironments() throws Exception {
		Mockito.doReturn(
			List.of()
		).when(
			_environmentService
		).getEnvironments(
			Mockito.anyString()
		);

		_environmentService.getDXPDeveloperEnvironments("x'y");

		Mockito.verify(
			_environmentService
		).getEnvironments(
			StringBundler.concat(
				"(activationCode eq 'x''y') and (offering eq '",
				EnvironmentConstants.OFFERING_DXP, "') and (type eq '",
				EnvironmentConstants.TYPE_DEVELOPER, "')")
		);
	}

	@Test
	public void testGetDXPEnvironmentsByActivationCode() throws Exception {
		Mockito.doReturn(
			List.of()
		).when(
			_environmentService
		).getEnvironments(
			Mockito.anyString()
		);

		_environmentService.getDXPEnvironmentsByActivationCode("x'y");

		Mockito.verify(
			_environmentService
		).getEnvironments(
			StringBundler.concat(
				"(activationCode eq 'x''y') and (offering eq '",
				EnvironmentConstants.OFFERING_DXP, "')")
		);
	}

	@Test
	public void testGetDXPEnvironmentsByInstallationId() throws Exception {
		Mockito.doReturn(
			List.of()
		).when(
			_environmentService
		).getEnvironments(
			Mockito.anyString()
		);

		_environmentService.getDXPEnvironmentsByInstallationId(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE,
			EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, "x'y");

		Mockito.verify(
			_environmentService
		).getEnvironments(
			StringBundler.concat(
				"(activationMode eq '",
				EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				"') and (activationStatus eq '",
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE,
				"') and (externalEnvironmentId eq 'x''y') and (offering eq '",
				EnvironmentConstants.OFFERING_DXP, "')")
		);
	}

	@Test
	public void testPutEnvironmentPutsByExternalReferenceCode()
		throws Exception {

		TestEnvironmentService testEnvironmentService =
			new TestEnvironmentService();

		Environment environment = testEnvironmentService.putEnvironment(
			"DSR-PRJCT-001",
			new JSONObject(
			).put(
				"offering", EnvironmentConstants.OFFERING_DSR
			));

		Assertions.assertEquals(
			"DSR-PRJCT-001", environment.getExternalReferenceCode());

		JSONObject bodyJSONObject = new JSONObject(
			testEnvironmentService._body);

		Assertions.assertEquals("DSR", bodyJSONObject.getString("offering"));

		Assertions.assertEquals(
			"/o/c/environments/by-external-reference-code/DSR-PRJCT-001",
			testEnvironmentService._uri.getPath());
	}

	@Test
	public void testUpdateDXPEnvironmentCheckInDropsFractionalSeconds()
		throws Exception {

		TestEnvironmentService testEnvironmentService =
			new TestEnvironmentService();

		testEnvironmentService.updateDXPEnvironmentCheckIn(
			7, Instant.parse("2027-01-02T03:04:05.123456789Z"), "2027.q1.0");

		JSONObject bodyJSONObject = new JSONObject(
			testEnvironmentService._body);

		Assertions.assertEquals(
			"2027-01-02T03:04:05Z",
			bodyJSONObject.getString("lastCheckInDate"));
		Assertions.assertEquals(
			"2027.q1.0", bodyJSONObject.getString("productVersion"));

		Assertions.assertEquals(
			"/o/c/environments/7", testEnvironmentService._uri.getPath());
	}

	@Test
	public void testUpdateEnvironmentActivationStoresExternalEnvironmentId()
		throws Exception {

		TestEnvironmentService testEnvironmentService =
			new TestEnvironmentService();

		testEnvironmentService.updateEnvironmentActivation(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE, "ENV-1", 7, "UAT",
			_PEM_PUBLIC_KEY);

		JSONObject bodyJSONObject = new JSONObject(
			testEnvironmentService._body);

		Assertions.assertEquals(
			"ENV-1", bodyJSONObject.getString("externalEnvironmentId"));
		Assertions.assertFalse(bodyJSONObject.has("externalReferenceCode"));
		Assertions.assertEquals(
			"publickey", bodyJSONObject.getString("publicKey"));

		Assertions.assertEquals(
			"/o/c/environments/7", testEnvironmentService._uri.getPath());
	}

	private Environment _mockEnvironmentByExternalReferenceCode(
			String activationStatus, String externalEnvironmentId,
			String offering)
		throws Exception {

		Environment environment = new Environment(
			new JSONObject(
			).put(
				"activationStatus", activationStatus
			).put(
				"externalEnvironmentId", externalEnvironmentId
			).put(
				"externalReferenceCode", "CNE-1"
			).put(
				"id", 7
			).put(
				"offering", offering
			));

		Mockito.doReturn(
			null
		).when(
			_environmentService
		).fetchEnvironment(
			Mockito.anyString()
		);

		Mockito.doReturn(
			environment
		).when(
			_environmentService
		).fetchEnvironmentByExternalReferenceCode(
			"CNE-1"
		);

		return environment;
	}

	private static final long _ACCOUNT_ENTRY_ID = 40001;

	private static final long _CONTRACT_ID = 50001;

	private static final String _PEM_PUBLIC_KEY =
		"-----BEGIN PUBLIC KEY-----\npublic\nkey\n-----END PUBLIC KEY-----\n";

	private static final String _PROJECT_ERC = "PRJCT-001";

	private static final long _USER_ID = 60001;

	private EnvironmentService _environmentService;

	private static class TestEnvironmentService extends EnvironmentService {

		@Override
		protected String getAuthorization() {
			return "Bearer token";
		}

		@Override
		protected String patch(String authorization, String body, URI uri) {
			_body = body;
			_uri = uri;

			return "{}";
		}

		@Override
		protected String post(String authorization, String body, URI uri) {
			_body = body;
			_uri = uri;

			return "{\"id\": 7}";
		}

		@Override
		protected String put(String authorization, String body, URI uri) {
			_body = body;
			_uri = uri;

			return "{\"externalReferenceCode\": \"DSR-PRJCT-001\", \"id\": 7}";
		}

		private String _body;
		private URI _uri;

	}

}