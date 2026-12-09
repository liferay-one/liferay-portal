/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.ClassNameConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.LicenseKeyEntitlementException;
import com.liferay.one.exception.NoSuchAccountException;
import com.liferay.one.exception.NoSuchActivationKeyException;
import com.liferay.one.exception.ProjectNotFoundException;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.license.LicenseKeyType;
import com.liferay.one.license.LicenseKeyTypeService;
import com.liferay.one.model.ActivationKey;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.LicenseKey;
import com.liferay.one.model.Project;
import com.liferay.one.model.SubscriptionEntry;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.permission.LicenseKeyPermission;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.ActivationKeyService;
import com.liferay.one.service.AppLicenseKeyGenerationService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.LicenseKeyGenerateFormService;
import com.liferay.one.service.LicenseKeyGenerationService;
import com.liferay.one.service.LicenseKeyService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.SubscriptionEntryService;
import com.liferay.one.service.UserAccountService;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;

import java.time.Instant;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Pedro Oliveira
 */
public class ActivationKeysRestControllerTest {

	@Test
	public void testDeleteSubscriptionsChecksEveryKeyBeforeDeleting()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		ActivationKey activationKey = _stubActivationKey(8L);

		Mockito.when(
			activationKey.getAccountEntryId()
		).thenReturn(
			_OTHER_ACCOUNT_ID
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_licenseKeyPermission
		).check(
			_OTHER_ACCOUNT_ID, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.deleteSubscriptions(
				null, new long[] {7L, 8L}));

		Mockito.verifyNoInteractions(_subscriptionEntryService);
	}

	@Test
	public void testDeleteSubscriptionsDeletesEveryKeyForTheUser()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);
		_stubActivationKey(8L);

		activationKeysRestController.deleteSubscriptions(
			null, new long[] {7L, 8L});

		Mockito.verify(
			_subscriptionEntryService
		).deleteSubscriptionEntry(
			ClassNameConstants.ACTIVATION_KEY, 7L, _USER_ID
		);

		Mockito.verify(
			_subscriptionEntryService
		).deleteSubscriptionEntry(
			ClassNameConstants.ACTIVATION_KEY, 8L, _USER_ID
		);
	}

	@Test
	public void testGetActivationKeyChecksViewPermission() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_licenseKeyPermission
		).check(
			_ACCOUNT_ID, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.getActivationKey(null, 7L));
	}

	@Test
	public void testGetActivationKeyReturnsTheActivationKey() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		ActivationKey activationKey = _stubActivationKey(7L);

		Assertions.assertSame(
			activationKey,
			activationKeysRestController.getActivationKey(null, 7L));

		Mockito.verify(
			_licenseKeyPermission
		).check(
			_ACCOUNT_ID, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetActivationKeyThrowsWhenTheKeyIsUnknown()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_activationKeyService.getActivationKey(null, 9L)
		).thenThrow(
			new NoSuchActivationKeyException()
		);

		Assertions.assertThrows(
			NoSuchActivationKeyException.class,
			() -> activationKeysRestController.getActivationKey(null, 9L));

		Mockito.verifyNoInteractions(_licenseKeyPermission);
	}

	@Test
	public void testGetActivationKeysDownloadAggregatesTheLicenseKeys()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		LicenseKey activeLicenseKey = Mockito.mock(LicenseKey.class);

		Mockito.when(
			activeLicenseKey.isActive()
		).thenReturn(
			true
		);

		LicenseKey inactiveLicenseKey = Mockito.mock(LicenseKey.class);

		Mockito.when(
			_licenseKeyService.getLicenseKeysByActivationKeyId(7L)
		).thenReturn(
			Arrays.asList(activeLicenseKey, inactiveLicenseKey)
		);

		Mockito.when(
			_licenseKeyExporter.toXML(
				Collections.singletonList(activeLicenseKey))
		).thenReturn(
			"<licenses />"
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysDownload(null, 7L);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
		Assertions.assertEquals("<licenses />", responseEntity.getBody());
	}

	@Test
	public void testGetActivationKeysDownloadThrowsNotFoundWhenAllInactive()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		Mockito.when(
			_licenseKeyService.getLicenseKeysByActivationKeyId(7L)
		).thenReturn(
			Collections.singletonList(Mockito.mock(LicenseKey.class))
		);

		Assertions.assertThrows(
			Exception.class,
			() -> activationKeysRestController.getActivationKeysDownload(
				null, 7L));
	}

	@Test
	public void testGetActivationKeysGenerateForm() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.when(
			_environmentActivationPermission.containsProvisioning(null, project)
		).thenReturn(
			false
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getGenerateForm(
				false, project, false, null, false)
		).thenReturn(
			new JSONObject(
			).put(
				"products", new JSONArray()
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysGenerateForm(
				null, null, _PROJECT_ERC, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			0,
			jsonObject.getJSONArray(
				"products"
			).length());
	}

	@Test
	public void testGetActivationKeysGenerateFormChecksPermission()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_projectPermission
		).check(
			ActionKeys.VIEW, null, _PROJECT_ERC
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.getActivationKeysGenerateForm(
				null, null, _PROJECT_ERC, null));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetActivationKeysGenerateFormChecksRenewedActivationKeyOwner()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			project.getExternalReferenceCode()
		).thenReturn(
			_PROJECT_ERC
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		ActivationKey activationKey = Mockito.mock(ActivationKey.class);

		Mockito.when(
			activationKey.getProjectExternalReferenceCode()
		).thenReturn(
			"PRJCT-OTHER"
		);

		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-OTHER")
		).thenReturn(
			activationKey
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.getActivationKeysGenerateForm(
				null, null, _PROJECT_ERC, "ACTVK-OTHER"));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetActivationKeysGenerateFormForAccountChecksPermission()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.
				checkAccountFreeLicenseKeyActivation(_ACCOUNT_ERC, null)
		).thenThrow(
			new PrincipalException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.getActivationKeysGenerateForm(
				_ACCOUNT_ERC, null, null, null));

		Mockito.verifyNoInteractions(_appLicenseKeyGenerationService);
	}

	@Test
	public void testGetActivationKeysGenerateFormForAccountKeepsTheAppsWithoutTheTrials()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		Mockito.when(
			_appLicenseKeyGenerationService.getGenerateForm(_ACCOUNT_ID)
		).thenReturn(
			new JSONObject(
			).put(
				"products",
				new JSONArray(
				).put(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRDCT-APP"
					)
				)
			)
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getGenerateForm(
				false, account, true, null)
		).thenThrow(
			new RuntimeException("Unavailable")
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysGenerateForm(
				_ACCOUNT_ERC, null, null, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			0,
			jsonObject.getJSONArray(
				"bundleProducts"
			).length());

		JSONArray productsJSONArray = jsonObject.getJSONArray("products");

		Assertions.assertEquals(1, productsJSONArray.length());
		Assertions.assertEquals(
			"PRDCT-APP",
			productsJSONArray.getJSONObject(
				0
			).getString(
				"externalReferenceCode"
			));
	}

	@Test
	public void testGetActivationKeysGenerateFormForAccountMergesTheProducts()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		Mockito.when(
			_appLicenseKeyGenerationService.getGenerateForm(_ACCOUNT_ID)
		).thenReturn(
			new JSONObject(
			).put(
				"products",
				new JSONArray(
				).put(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRDCT-APP"
					)
				)
			)
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getGenerateForm(
				false, account, true, null)
		).thenReturn(
			new JSONObject(
			).put(
				"bundleProducts",
				new JSONArray(
				).put(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRDCT-CMP"
					)
				)
			).put(
				"products",
				new JSONArray(
				).put(
					new JSONObject(
					).put(
						"externalReferenceCode", "PRDCT-DXP-TRIAL"
					)
				)
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysGenerateForm(
				_ACCOUNT_ERC, null, null, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONArray bundleProductsJSONArray = jsonObject.getJSONArray(
			"bundleProducts");

		Assertions.assertEquals(1, bundleProductsJSONArray.length());
		Assertions.assertEquals(
			"PRDCT-CMP",
			bundleProductsJSONArray.getJSONObject(
				0
			).getString(
				"externalReferenceCode"
			));

		JSONArray productsJSONArray = jsonObject.getJSONArray("products");

		Assertions.assertEquals(2, productsJSONArray.length());
		Assertions.assertEquals(
			"PRDCT-APP",
			productsJSONArray.getJSONObject(
				0
			).getString(
				"externalReferenceCode"
			));
		Assertions.assertEquals(
			"PRDCT-DXP-TRIAL",
			productsJSONArray.getJSONObject(
				1
			).getString(
				"externalReferenceCode"
			));
	}

	@Test
	public void testGetActivationKeysGenerateFormForAccountOffersOnlyTheFreeKeysToAPartner()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubAccountLicenseKeyActivation(account, true);

		JSONObject freeGenerateFormJSONObject = new JSONObject(
		).put(
			"products", new JSONArray()
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getFreeGenerateForm(account, null)
		).thenReturn(
			freeGenerateFormJSONObject
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysGenerateForm(
				_ACCOUNT_ERC, null, null, null);

		Assertions.assertEquals(
			freeGenerateFormJSONObject.toString(), responseEntity.getBody());

		Mockito.verifyNoInteractions(_appLicenseKeyGenerationService);
	}

	@Test
	public void testGetActivationKeysGenerateFormForAccountRefusesARenewalOfAPaidKey()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubAccount();

		_stubRenewedActivationKey("production");

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.getActivationKeysGenerateForm(
				_ACCOUNT_ERC, null, null, "ACTVK-5"));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetActivationKeysGenerateFormForAccountRenewsAFreeKey()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubRenewedActivationKey("free");

		activationKeysRestController.getActivationKeysGenerateForm(
			_ACCOUNT_ERC, null, null, "ACTVK-5");

		Mockito.verify(
			_licenseKeyGenerateFormService
		).getGenerateForm(
			false, account, true, "ACTVK-5"
		);
	}

	@Test
	public void testGetActivationKeysGenerateFormForMissingAccount()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubAccountLicenseKeyActivation(null, false);

		Assertions.assertThrows(
			NoSuchAccountException.class,
			() -> activationKeysRestController.getActivationKeysGenerateForm(
				_ACCOUNT_ERC, null, null, null));

		Mockito.verifyNoInteractions(_appLicenseKeyGenerationService);
	}

	@Test
	public void testGetActivationKeysGenerateFormLetsALicenseKeyActivatorSkipProjectView()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.when(
			_environmentActivationPermission.containsLicenseKeyActivation(
				null, project)
		).thenReturn(
			true
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_projectPermission
		).check(
			ActionKeys.VIEW, null, _PROJECT_ERC
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getGenerateForm(
				false, project, false, null, false)
		).thenReturn(
			new JSONObject(
			).put(
				"products", new JSONArray()
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysGenerateForm(
				null, null, _PROJECT_ERC, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_projectPermission, Mockito.never()
		).check(
			ActionKeys.VIEW, null, _PROJECT_ERC
		);
	}

	@Test
	public void testGetActivationKeysGenerateFormOffersAProvisioningWorkerAVirtualCluster()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController(RoleConstants.NAME_PROVISIONING_WORKER);

		Project project = _stubVirtualClusterActivationKey();

		Mockito.when(
			_licenseKeyGenerateFormService.getGenerateForm(
				false, project, false, null, true)
		).thenReturn(
			new JSONObject(
			).put(
				"products", new JSONArray()
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysGenerateForm(
				null, null, _PROJECT_ERC, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
	}

	@Test
	public void testGetActivationKeysGenerateFormOffersAProvisioningWorkerAVirtualClusterRenewal()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController(RoleConstants.NAME_PROVISIONING_WORKER);

		Project project = _stubVirtualClusterActivationKey();

		Mockito.when(
			_licenseKeyGenerateFormService.getGenerateForm(
				false, project, false, _VIRTUAL_CLUSTER_ACTIVATION_KEY_ERC,
				true)
		).thenReturn(
			new JSONObject(
			).put(
				"products", new JSONArray()
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysGenerateForm(
				null, null, _PROJECT_ERC, _VIRTUAL_CLUSTER_ACTIVATION_KEY_ERC);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
	}

	@Test
	public void testGetActivationKeysGenerateFormWithoutProject()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Assertions.assertThrows(
			ProjectNotFoundException.class,
			() -> activationKeysRestController.getActivationKeysGenerateForm(
				null, null, _PROJECT_ERC, null));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetActivationKeysLicenseKeyCounts() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getLicenseKeyCounts(project)
		).thenReturn(
			new JSONObject(
			).put(
				"10",
				new JSONObject(
				).put(
					"totalCount", 3
				).put(
					"usedCount", 2
				)
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysLicenseKeyCounts(
				null, null, _PROJECT_ERC);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONObject entitlementJSONObject = jsonObject.getJSONObject("10");

		Assertions.assertEquals(3, entitlementJSONObject.getInt("totalCount"));
		Assertions.assertEquals(2, entitlementJSONObject.getInt("usedCount"));
	}

	@Test
	public void testGetActivationKeysLicenseKeyCountsChecksPermission()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_projectPermission
		).check(
			ActionKeys.VIEW, null, _PROJECT_ERC
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() ->
				activationKeysRestController.getActivationKeysLicenseKeyCounts(
					null, null, _PROJECT_ERC));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetActivationKeysLicenseKeyCountsForAccount()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_accountPermission.contains(
				Mockito.eq(_ACCOUNT_ERC), Mockito.eq(ActionKeys.VIEW),
				Mockito.isNull(), Mockito.any())
		).thenReturn(
			true
		);

		Account account = Mockito.mock(Account.class);

		Mockito.when(
			_accountService.fetchAccountByExternalReferenceCode(_ACCOUNT_ERC)
		).thenReturn(
			account
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getLicenseKeyCounts(account)
		).thenReturn(
			new JSONObject(
			).put(
				"20",
				new JSONObject(
				).put(
					"totalCount", 5
				).put(
					"usedCount", 1
				)
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysLicenseKeyCounts(
				_ACCOUNT_ERC, null, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		JSONObject entitlementJSONObject = jsonObject.getJSONObject("20");

		Assertions.assertEquals(5, entitlementJSONObject.getInt("totalCount"));
		Assertions.assertEquals(1, entitlementJSONObject.getInt("usedCount"));

		Mockito.verifyNoInteractions(_environmentActivationPermission);
	}

	@Test
	public void testGetActivationKeysLicenseKeyCountsForAccountChecksPermission()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkAccountLicenseKeyActivation(
				_ACCOUNT_ERC, null)
		).thenThrow(
			new PrincipalException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() ->
				activationKeysRestController.getActivationKeysLicenseKeyCounts(
					_ACCOUNT_ERC, null, null));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetActivationKeysSummary() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getSummary(false, project, false)
		).thenReturn(
			new JSONObject(
			).put(
				"cloudNativeKeyTypes", new JSONArray()
			).put(
				"generatable", true
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				null, null, _PROJECT_ERC);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(jsonObject.getBoolean("generatable"));
		Assertions.assertEquals(
			0,
			jsonObject.getJSONArray(
				"cloudNativeKeyTypes"
			).length());
	}

	@Test
	public void testGetActivationKeysSummaryChecksPermission()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_projectPermission
		).check(
			ActionKeys.VIEW, null, _PROJECT_ERC
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.getActivationKeysSummary(
				null, null, _PROJECT_ERC));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetActivationKeysSummaryForAccountIsGeneratableByAPartnerWithTheFreeKeys()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubAccountLicenseKeyActivation(account, true);

		Mockito.when(
			_licenseKeyGenerateFormService.getFreeSummary(account)
		).thenReturn(
			new JSONObject(
			).put(
				"cloudNativeKeyTypes", new JSONArray()
			).put(
				"generatable", true
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				_ACCOUNT_ERC, null, null);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(jsonObject.getBoolean("generatable"));

		Mockito.verify(
			_licenseKeyGenerateFormService, Mockito.never()
		).getSummary(
			Mockito.anyBoolean(), Mockito.any(Account.class),
			Mockito.anyBoolean()
		);
	}

	@Test
	public void testGetActivationKeysSummaryForAccountIsGeneratableByTheLicenseKeys()
		throws Exception {

		_assertGetActivationKeysSummaryForAccount(true);
	}

	@Test
	public void testGetActivationKeysSummaryForAccountIsNotGeneratable()
		throws Exception {

		_assertGetActivationKeysSummaryForAccount(false);
	}

	@Test
	public void testGetActivationKeysSummaryForAccountIsNotGeneratableByAPartnerWithoutTheFreeKeys()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubAccountLicenseKeyActivation(account, true);

		Mockito.when(
			_licenseKeyGenerateFormService.getFreeSummary(account)
		).thenThrow(
			new RuntimeException("Unavailable")
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				_ACCOUNT_ERC, null, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertFalse(jsonObject.getBoolean("generatable"));
	}

	@Test
	public void testGetActivationKeysSummaryForAccountIsProvisionable()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		Mockito.when(
			_licenseKeyGenerateFormService.getSummary(false, account, true)
		).thenReturn(
			new JSONObject(
			).put(
				"cloudNativeKeyTypes", new JSONArray()
			).put(
				"generatable", true
			).put(
				"provisionable", true
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				_ACCOUNT_ERC, null, null);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(jsonObject.getBoolean("generatable"));
		Assertions.assertTrue(jsonObject.getBoolean("provisionable"));

		Mockito.verify(
			_environmentActivationPermission, Mockito.never()
		).containsSelfProvisioning(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testGetActivationKeysSummaryForAccountWithoutTheTrialsIsNotGeneratable()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		Mockito.when(
			_licenseKeyGenerateFormService.getSummary(false, account, true)
		).thenThrow(
			new RuntimeException("Unavailable")
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				_ACCOUNT_ERC, null, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			0,
			jsonObject.getJSONArray(
				"cloudNativeKeyTypes"
			).length());
		Assertions.assertFalse(jsonObject.getBoolean("generatable"));
		Assertions.assertTrue(jsonObject.getBoolean("provisionable"));
	}

	@Test
	public void testGetActivationKeysSummaryLetsALicenseKeyActivatorSkipProjectView()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.when(
			_environmentActivationPermission.containsLicenseKeyActivation(
				null, project)
		).thenReturn(
			true
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_projectPermission
		).check(
			ActionKeys.VIEW, null, _PROJECT_ERC
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getSummary(false, project, false)
		).thenReturn(
			new JSONObject()
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				null, null, _PROJECT_ERC);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_projectPermission, Mockito.never()
		).check(
			ActionKeys.VIEW, null, _PROJECT_ERC
		);
	}

	@Test
	public void testGetActivationKeysSummaryReportsSelfProvisioning()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			project.getAccountId()
		).thenReturn(
			_ACCOUNT_ID
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.when(
			_environmentActivationPermission.containsProvisioning(null, project)
		).thenReturn(
			false
		);

		Mockito.when(
			_licenseKeyGenerateFormService.getSummary(false, project, false)
		).thenReturn(
			new JSONObject(
			).put(
				"generatable", true
			).put(
				"provisionable", false
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				null, null, _PROJECT_ERC);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertFalse(jsonObject.getBoolean("provisionable"));
		Assertions.assertTrue(jsonObject.getBoolean("generatable"));
	}

	@Test
	public void testGetActivationKeysSummaryWithoutProject() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		Assertions.assertThrows(
			ProjectNotFoundException.class,
			() -> activationKeysRestController.getActivationKeysSummary(
				null, null, _PROJECT_ERC));

		Mockito.verifyNoInteractions(_licenseKeyGenerateFormService);
	}

	@Test
	public void testGetSubscriptionsChecksViewPermission() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_licenseKeyPermission
		).check(
			_ACCOUNT_ID, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.getSubscriptions(null, 7L));

		Mockito.verifyNoInteractions(_subscriptionEntryService);
	}

	@Test
	public void testGetSubscriptionsReportsNotSubscribed() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getSubscriptions(null, 7L);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertFalse(jsonObject.getBoolean("subscribed"));
	}

	@Test
	public void testGetSubscriptionsReportsSubscribed() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		Mockito.when(
			_subscriptionEntryService.fetchSubscriptionEntry(
				ClassNameConstants.ACTIVATION_KEY, 7L, _USER_ID)
		).thenReturn(
			Mockito.mock(SubscriptionEntry.class)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getSubscriptions(null, 7L);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(jsonObject.getBoolean("subscribed"));
	}

	@Test
	public void testPatchActivationKeysActiveChecksSelfProvisioning()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		ActivationKey activationKey = _stubActivationKey(78L);

		Mockito.when(
			activationKey.getProjectExternalReferenceCode()
		).thenReturn(
			_PROJECT_ERC
		);

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_environmentActivationPermission
		).checkSelfProvisioning(
			null, project
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.patchActivationKeysActive(
				null, 78L, "{\"active\": false}"));

		Mockito.verify(
			_activationKeyService, Mockito.never()
		).updateActivationKeyActive(
			Mockito.anyLong(), Mockito.anyBoolean()
		);
	}

	@Test
	public void testPatchActivationKeysActiveComplimentaryNeedsAnAdmin()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubComplimentaryActivationKey();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.patchActivationKeysActive(
				null, 77L, "{\"active\": false}"));

		Mockito.verify(
			_activationKeyService, Mockito.never()
		).updateActivationKeyActive(
			Mockito.anyLong(), Mockito.anyBoolean()
		);
	}

	@Test
	public void testPatchActivationKeysActiveComplimentaryNotReactivated()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubComplimentaryActivationKey();

		Assertions.assertThrows(
			LicenseKeyEntitlementException.class,
			() -> activationKeysRestController.patchActivationKeysActive(
				null, 77L, "{\"active\": true}"));
	}

	@Test
	public void testPatchActivationKeysActiveComplimentaryRetiredByAnAdmin()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubComplimentaryActivationKey();

		activationKeysRestController.patchActivationKeysActive(
			null, 77L, "{\"active\": false}");

		Mockito.verify(
			_activationKeyService, Mockito.times(1)
		).updateActivationKeyActive(
			77L, false
		);
	}

	@Test
	public void testPatchActivationKeysActiveFreeWithoutProjectChangedByAnAdmin()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubFreeActivationKey();

		activationKeysRestController.patchActivationKeysActive(
			null, 79L, "{\"active\": false}");

		Mockito.verify(
			_adminPermission
		).check(
			null
		);

		Mockito.verify(
			_activationKeyService, Mockito.times(1)
		).updateActivationKeyActive(
			79L, false
		);
	}

	@Test
	public void testPatchActivationKeysActiveFreeWithoutProjectNeedsAnAdmin()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubFreeActivationKey();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.patchActivationKeysActive(
				null, 79L, "{\"active\": false}"));

		Mockito.verify(
			_activationKeyService, Mockito.never()
		).updateActivationKeyActive(
			Mockito.anyLong(), Mockito.anyBoolean()
		);
	}

	@Test
	public void testPatchActivationKeysActiveWithoutProjectChecksTheAccount()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(78L);

		Account account = Mockito.mock(Account.class);

		Mockito.when(
			account.getExternalReferenceCode()
		).thenReturn(
			_ACCOUNT_ERC
		);

		Mockito.when(
			_accountService.fetchAccount(_ACCOUNT_ID)
		).thenReturn(
			account
		);

		Mockito.when(
			_environmentActivationPermission.checkAccountLicenseKeyActivation(
				_ACCOUNT_ERC, null)
		).thenThrow(
			new PrincipalException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.patchActivationKeysActive(
				null, 78L, "{\"active\": false}"));

		Mockito.verify(
			_activationKeyService, Mockito.never()
		).updateActivationKeyActive(
			Mockito.anyLong(), Mockito.anyBoolean()
		);
	}

	@Test
	public void testPostActivationKeysGenerate() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		ActivationKey activationKey = new ActivationKey(
			new JSONObject(
			).put(
				"externalReferenceCode", "ACTVK-1"
			).put(
				"id", 7L
			));

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(Mockito.any())
		).thenReturn(
			activationKey
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.postActivationKeysGenerate(
				null, _toGenerateJSON());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(7L, jsonObject.getLong("activationKeyId"));
		Assertions.assertEquals(
			"ACTVK-1", jsonObject.getString("externalReferenceCode"));
	}

	@Test
	public void testPostActivationKeysGenerateAdminKeyTypeNeedsAnAdmin()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		Mockito.when(
			_licenseKeyTypeService.isAdminType(LicenseKeyType.OEM)
		).thenReturn(
			true
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null, _toGenerateJSON("oem")));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateAdminKeyTypeNeedsAnAdminForAProvisioningWorker()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController(RoleConstants.NAME_PROVISIONING_WORKER);

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		Mockito.when(
			_licenseKeyTypeService.isAdminType(LicenseKeyType.ENTERPRISE)
		).thenReturn(
			true
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null, _toGenerateJSON("enterprise")));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateAdminKeyTypeWithVirtualClusterNeedsAnAdminForAProvisioningWorker()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController(RoleConstants.NAME_PROVISIONING_WORKER);

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		Mockito.when(
			_licenseKeyTypeService.isAdminType(LicenseKeyType.PRODUCTION)
		).thenReturn(
			true
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null,
				new JSONObject(
					_toGenerateJSON("production")
				).put(
					"virtualCluster", true
				).toString()));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateChecksPermission()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenThrow(
			new PrincipalException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null, _toGenerateJSON()));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateChecksSelfProvisioning()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = Mockito.mock(Project.class);

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_environmentActivationPermission
		).checkSelfProvisioning(
			null, project
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null, _toGenerateJSON()));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountGeneratesAFreeKeyWithoutARenewal()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(
				Mockito.eq(account),
				Mockito.any(LicenseKeyGenerationService.GenerateRequest.class))
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-3"
				).put(
					"id", 9L
				))
		);

		activationKeysRestController.postActivationKeysGenerate(
			null,
			_toAccountGenerateJSON(
				"free"
			).put(
				"domains", "example.com"
			).toString());

		Mockito.verify(
			_licenseKeyGenerationService
		).generateActivationKey(
			Mockito.eq(account),
			Mockito.any(LicenseKeyGenerationService.GenerateRequest.class)
		);

		Mockito.verify(
			_environmentActivationPermission, Mockito.never()
		).checkAccountLicenseKeyActivation(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountRefusesAPaidKeyToAPartner()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkAccountLicenseKeyActivation(
				_ACCOUNT_ERC, null)
		).thenThrow(
			new PrincipalException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null,
				_toAccountGenerateJSON(
					"production"
				).toString()));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountRefusesARenewalOfAPaidKey()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubAccount();

		_stubRenewedActivationKey("production");

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null,
				_toAccountGenerateJSON(
					"free"
				).put(
					"renewedActivationKeyExternalReferenceCode", "ACTVK-5"
				).toString()));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountRenewsAFreeKeyWithTheUserAsOwner()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubRenewedActivationKey("free");

		ArgumentCaptor<LicenseKeyGenerationService.GenerateRequest>
			generateRequestCaptor = ArgumentCaptor.forClass(
				LicenseKeyGenerationService.GenerateRequest.class);

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(
				Mockito.eq(account), generateRequestCaptor.capture())
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-3"
				).put(
					"id", 9L
				))
		);

		activationKeysRestController.postActivationKeysGenerate(
			null,
			_toAccountGenerateJSON(
				"free"
			).put(
				"domains", "example.com"
			).put(
				"renewedActivationKeyExternalReferenceCode", "ACTVK-5"
			).toString());

		LicenseKeyGenerationService.GenerateRequest generateRequest =
			generateRequestCaptor.getValue();

		Assertions.assertEquals("example.com", generateRequest.getDomains());
		Assertions.assertEquals("free", generateRequest.getKeyType());
		Assertions.assertEquals(_EMAIL_ADDRESS, generateRequest.getOwner());
		Assertions.assertEquals(
			"ACTVK-5",
			generateRequest.getRenewedActivationKeyExternalReferenceCode());

		Mockito.verifyNoInteractions(_appLicenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountSendsALicenseKeyToTheLicenseKeyGenerator()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubEntitlement(_ACCOUNT_ID, 30);

		ArgumentCaptor<LicenseKeyGenerationService.GenerateRequest>
			generateRequestCaptor = ArgumentCaptor.forClass(
				LicenseKeyGenerationService.GenerateRequest.class);

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(
				Mockito.eq(account), generateRequestCaptor.capture())
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-3"
				).put(
					"id", 9L
				))
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.postActivationKeysGenerate(
				null, _toAccountGenerateJSON());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(9L, jsonObject.getLong("activationKeyId"));

		LicenseKeyGenerationService.GenerateRequest generateRequest =
			generateRequestCaptor.getValue();

		Assertions.assertNull(generateRequest.getProject());
		Assertions.assertEquals(
			101L, generateRequest.getSubscriptionEntitlementId());

		Mockito.verifyNoInteractions(_appLicenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountSendsAMissingEntitlementToTheAppGenerator()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubAccount();

		Mockito.when(
			_entitlementService.fetchEntitlement(101L)
		).thenReturn(
			null
		);

		Mockito.when(
			_appLicenseKeyGenerationService.generateActivationKey(
				Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS))
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-2"
				).put(
					"id", 8L
				))
		);

		activationKeysRestController.postActivationKeysGenerate(
			null, _toAccountGenerateJSON());

		Mockito.verify(
			_appLicenseKeyGenerationService
		).generateActivationKey(
			Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS)
		);

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountSendsAnAppToTheAppGenerator()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubEntitlement(_ACCOUNT_ID, 0);

		ArgumentCaptor<LicenseKeyGenerationService.GenerateRequest>
			generateRequestCaptor = ArgumentCaptor.forClass(
				LicenseKeyGenerationService.GenerateRequest.class);

		Mockito.when(
			_appLicenseKeyGenerationService.generateActivationKey(
				Mockito.eq(account), generateRequestCaptor.capture(),
				Mockito.eq(_EMAIL_ADDRESS))
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-2"
				).put(
					"id", 8L
				))
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.postActivationKeysGenerate(
				null, _toAccountGenerateJSON());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(8L, jsonObject.getLong("activationKeyId"));

		LicenseKeyGenerationService.GenerateRequest generateRequest =
			generateRequestCaptor.getValue();

		Assertions.assertNull(generateRequest.getProject());
		Assertions.assertEquals(
			101L, generateRequest.getSubscriptionEntitlementId());

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountSendsAnUnreadableEntitlementToTheAppGenerator()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubAccount();

		Mockito.when(
			_entitlementService.fetchEntitlement(101L)
		).thenThrow(
			new RuntimeException("Unavailable")
		);

		Mockito.when(
			_appLicenseKeyGenerationService.generateActivationKey(
				Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS))
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-2"
				).put(
					"id", 8L
				))
		);

		activationKeysRestController.postActivationKeysGenerate(
			null, _toAccountGenerateJSON());

		Mockito.verify(
			_appLicenseKeyGenerationService
		).generateActivationKey(
			Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS)
		);

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountSendsAnotherAccountsTrialToTheAppGenerator()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubAccount();

		_stubEntitlement(_OTHER_ACCOUNT_ID, 30);

		Mockito.when(
			_appLicenseKeyGenerationService.generateActivationKey(
				Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS))
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-2"
				).put(
					"id", 8L
				))
		);

		activationKeysRestController.postActivationKeysGenerate(
			null, _toAccountGenerateJSON());

		Mockito.verify(
			_appLicenseKeyGenerationService
		).generateActivationKey(
			Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS)
		);

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountSkipsSelfProvisioning()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubAccount();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_environmentActivationPermission
		).checkSelfProvisioning(
			Mockito.any(), Mockito.any()
		);

		Mockito.when(
			_appLicenseKeyGenerationService.generateActivationKey(
				Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS))
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-2"
				).put(
					"id", 8L
				))
		);

		activationKeysRestController.postActivationKeysGenerate(
			null, _toAccountGenerateJSON());

		Mockito.verify(
			_appLicenseKeyGenerationService
		).generateActivationKey(
			Mockito.any(), Mockito.any(), Mockito.eq(_EMAIL_ADDRESS)
		);

		Mockito.verify(
			_environmentActivationPermission, Mockito.never()
		).checkSelfProvisioning(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testPostActivationKeysGenerateForAccountSkipsSelfProvisioningForATrial()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		_stubEntitlement(_ACCOUNT_ID, 30);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_environmentActivationPermission
		).checkSelfProvisioning(
			Mockito.any(), Mockito.any()
		);

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(
				Mockito.eq(account),
				Mockito.any(LicenseKeyGenerationService.GenerateRequest.class))
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-3"
				).put(
					"id", 9L
				))
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.postActivationKeysGenerate(
				null, _toAccountGenerateJSON());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(9L, jsonObject.getLong("activationKeyId"));

		Mockito.verify(
			_environmentActivationPermission, Mockito.never()
		).checkSelfProvisioning(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testPostActivationKeysGeneratePassesEveryServer()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(Mockito.any())
		).thenReturn(
			Mockito.mock(ActivationKey.class)
		);

		activationKeysRestController.postActivationKeysGenerate(
			null, _toGenerateJSON());

		ArgumentCaptor<LicenseKeyGenerationService.GenerateRequest>
			argumentCaptor = ArgumentCaptor.forClass(
				LicenseKeyGenerationService.GenerateRequest.class);

		Mockito.verify(
			_licenseKeyGenerationService
		).generateActivationKey(
			argumentCaptor.capture()
		);

		LicenseKeyGenerationService.GenerateRequest generateRequest =
			argumentCaptor.getValue();

		Assertions.assertEquals(
			Arrays.asList(101L, 102L),
			generateRequest.getBundleEntitlementIds());
		Assertions.assertEquals(
			"Desjardins Insurance", generateRequest.getEnvironmentName());
		Assertions.assertEquals("DXP Backup", generateRequest.getKeyType());
		Assertions.assertEquals("Load testing", generateRequest.getPurpose());
		Assertions.assertEquals(
			2,
			generateRequest.getServers(
			).size());
		Assertions.assertEquals(
			Date.from(Instant.parse("2026-09-20T15:00:00.000Z")),
			generateRequest.getStartDate());
		Assertions.assertEquals(
			101L, generateRequest.getSubscriptionEntitlementId());
		Assertions.assertEquals("7.4", generateRequest.getVersion());
	}

	@Test
	public void testPostActivationKeysGenerateRejectsAnInvalidStartDate()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		String json = new JSONObject(
			_toGenerateJSON()
		).put(
			"startDate", "not-a-date"
		).toString();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> activationKeysRestController.postActivationKeysGenerate(
					null, json));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());
		Assertions.assertEquals(
			"Invalid \"startDate\"", responseStatusException.getReason());

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateTrimsTheDescriptionAndTheEnvironmentName()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(Mockito.any())
		).thenReturn(
			Mockito.mock(ActivationKey.class)
		);

		activationKeysRestController.postActivationKeysGenerate(
			null,
			new JSONObject(
				_toGenerateJSON()
			).put(
				"description", " Production "
			).put(
				"environmentName", "TABULADOR "
			).toString());

		ArgumentCaptor<LicenseKeyGenerationService.GenerateRequest>
			argumentCaptor = ArgumentCaptor.forClass(
				LicenseKeyGenerationService.GenerateRequest.class);

		Mockito.verify(
			_licenseKeyGenerationService
		).generateActivationKey(
			argumentCaptor.capture()
		);

		LicenseKeyGenerationService.GenerateRequest generateRequest =
			argumentCaptor.getValue();

		Assertions.assertEquals("Production", generateRequest.getDescription());
		Assertions.assertEquals(
			"TABULADOR", generateRequest.getEnvironmentName());
	}

	@Test
	public void testPostActivationKeysGenerateVirtualClusterAllowsAProvisioningWorker()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController(RoleConstants.NAME_PROVISIONING_WORKER);

		Project project = _stubVirtualClusterActivationKey();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(Mockito.any())
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-2"
				).put(
					"id", 8L
				))
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.postActivationKeysGenerate(
				null,
				new JSONObject(
					_toGenerateJSON("production")
				).put(
					"virtualCluster", true
				).toString());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_adminPermission, Mockito.never()
		).check(
			Mockito.any()
		);
	}

	@Test
	public void testPostActivationKeysGenerateVirtualClusterNeedsAnAdmin()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			Mockito.mock(Project.class)
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null,
				new JSONObject(
					_toGenerateJSON("production")
				).put(
					"virtualCluster", true
				).toString()));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPostActivationKeysGenerateVirtualClusterRenewalAllowsAProvisioningWorker()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController(RoleConstants.NAME_PROVISIONING_WORKER);

		Project project = _stubVirtualClusterActivationKey();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Mockito.when(
			_licenseKeyGenerationService.generateActivationKey(Mockito.any())
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"externalReferenceCode", "ACTVK-2"
				).put(
					"id", 8L
				))
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.postActivationKeysGenerate(
				null,
				new JSONObject(
					_toGenerateJSON("production")
				).put(
					"renewedActivationKeyExternalReferenceCode",
					_VIRTUAL_CLUSTER_ACTIVATION_KEY_ERC
				).put(
					"virtualCluster", true
				).toString());

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
	}

	@Test
	public void testPostActivationKeysGenerateVirtualClusterRenewalNeedsAProvisioningWorker()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Project project = _stubVirtualClusterActivationKey();

		Mockito.when(
			_environmentActivationPermission.checkLicenseKeyActivation(
				null, _PROJECT_ERC)
		).thenReturn(
			project
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> activationKeysRestController.postActivationKeysGenerate(
				null,
				new JSONObject(
					_toGenerateJSON("production")
				).put(
					"renewedActivationKeyExternalReferenceCode",
					_VIRTUAL_CLUSTER_ACTIVATION_KEY_ERC
				).put(
					"virtualCluster", true
				).toString()));

		Mockito.verifyNoInteractions(_licenseKeyGenerationService);
	}

	@Test
	public void testPutSubscriptionsAddsEveryKeyForTheUser() throws Exception {
		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);
		_stubActivationKey(8L);

		activationKeysRestController.putSubscriptions(
			null, new long[] {7L, 8L});

		Mockito.verify(
			_subscriptionEntryService
		).addSubscriptionEntry(
			ClassNameConstants.ACTIVATION_KEY, 7L, _USER_ID
		);

		Mockito.verify(
			_subscriptionEntryService
		).addSubscriptionEntry(
			ClassNameConstants.ACTIVATION_KEY, 8L, _USER_ID
		);
	}

	@Test
	public void testPutSubscriptionsChecksEveryKeyBeforeAdding()
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		_stubActivationKey(7L);

		Mockito.when(
			_activationKeyService.getActivationKey(null, 8L)
		).thenThrow(
			new NoSuchActivationKeyException()
		);

		Assertions.assertThrows(
			NoSuchActivationKeyException.class,
			() -> activationKeysRestController.putSubscriptions(
				null, new long[] {7L, 8L}));

		Mockito.verifyNoInteractions(_subscriptionEntryService);
	}

	private void _assertGetActivationKeysSummaryForAccount(
			boolean licenseKeyGeneratable)
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			_createController();

		Account account = _stubAccount();

		Mockito.when(
			_licenseKeyGenerateFormService.getSummary(false, account, true)
		).thenReturn(
			new JSONObject(
			).put(
				"cloudNativeKeyTypes", new JSONArray(Arrays.asList("developer"))
			).put(
				"generatable", licenseKeyGeneratable
			).put(
				"provisionable", true
			)
		);

		ResponseEntity<String> responseEntity =
			activationKeysRestController.getActivationKeysSummary(
				_ACCOUNT_ERC, null, null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			"[\"developer\"]",
			jsonObject.getJSONArray(
				"cloudNativeKeyTypes"
			).toString());
		Assertions.assertEquals(
			licenseKeyGeneratable, jsonObject.getBoolean("generatable"));
		Assertions.assertTrue(jsonObject.getBoolean("provisionable"));
	}

	private ActivationKeysRestController _createController(String... roleNames)
		throws Exception {

		ActivationKeysRestController activationKeysRestController =
			new ActivationKeysRestController();

		RoleBrief[] roleBriefs = new RoleBrief[roleNames.length];

		for (int i = 0; i < roleNames.length; i++) {
			RoleBrief roleBrief = new RoleBrief();

			roleBrief.setName(roleNames[i]);

			roleBriefs[i] = roleBrief;
		}

		UserAccount userAccount = Mockito.mock(UserAccount.class);

		Mockito.when(
			userAccount.getRoleBriefs()
		).thenReturn(
			roleBriefs
		);

		Mockito.when(
			userAccount.getEmailAddress()
		).thenReturn(
			_EMAIL_ADDRESS
		);

		Mockito.when(
			userAccount.getId()
		).thenReturn(
			_USER_ID
		);

		UserAccountService userAccountService = Mockito.mock(
			UserAccountService.class);

		Mockito.when(
			userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_accountPermission",
			_accountPermission);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_accountService", _accountService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_activationKeyService",
			_activationKeyService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_adminPermission", _adminPermission);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_appLicenseKeyGenerationService",
			_appLicenseKeyGenerationService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_licenseKeyTypeService",
			_licenseKeyTypeService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_entitlementService",
			_entitlementService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_projectPermission",
			_projectPermission);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_projectService", _projectService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_environmentActivationPermission",
			_environmentActivationPermission);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_licenseKeyExporter",
			_licenseKeyExporter);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_licenseKeyGenerateFormService",
			_licenseKeyGenerateFormService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_licenseKeyGenerationService",
			_licenseKeyGenerationService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_licenseKeyPermission",
			_licenseKeyPermission);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_licenseKeyService",
			_licenseKeyService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_subscriptionEntryService",
			_subscriptionEntryService);

		ReflectionTestUtils.setField(
			activationKeysRestController, "_userAccountService",
			userAccountService);

		return activationKeysRestController;
	}

	private Account _stubAccount() throws Exception {
		Account account = Mockito.mock(Account.class);

		Mockito.when(
			account.getId()
		).thenReturn(
			_ACCOUNT_ID
		);

		_stubAccountLicenseKeyActivation(account, false);

		Mockito.when(
			_environmentActivationPermission.checkAccountLicenseKeyActivation(
				_ACCOUNT_ERC, null)
		).thenReturn(
			account
		);

		return account;
	}

	private void _stubAccountLicenseKeyActivation(
			Account account, boolean freeOnly)
		throws Exception {

		Mockito.when(
			_environmentActivationPermission.
				checkAccountFreeLicenseKeyActivation(_ACCOUNT_ERC, null)
		).thenReturn(
			new EnvironmentActivationPermission.AccountLicenseKeyActivation(
				account, freeOnly)
		);
	}

	private ActivationKey _stubActivationKey(long activationKeyId)
		throws Exception {

		ActivationKey activationKey = Mockito.mock(ActivationKey.class);

		Mockito.when(
			activationKey.getAccountEntryId()
		).thenReturn(
			_ACCOUNT_ID
		);

		Mockito.when(
			_activationKeyService.getActivationKey(null, activationKeyId)
		).thenReturn(
			activationKey
		);

		return activationKey;
	}

	private void _stubComplimentaryActivationKey() throws Exception {
		ActivationKey activationKey = Mockito.mock(ActivationKey.class);

		Mockito.when(
			activationKey.getProjectExternalReferenceCode()
		).thenReturn(
			_PROJECT_ERC
		);

		Mockito.when(
			activationKey.isComplimentary()
		).thenReturn(
			true
		);

		Mockito.when(
			_activationKeyService.getActivationKey(null, 77L)
		).thenReturn(
			activationKey
		);
	}

	private void _stubEntitlement(
			long accountEntryId, int licenseKeyDurationDays)
		throws Exception {

		Mockito.when(
			_entitlementService.fetchEntitlement(101L)
		).thenReturn(
			new Entitlement(
				new JSONObject(
				).put(
					"id", 101L
				).put(
					"licenseKeyDurationDays", licenseKeyDurationDays
				).put(
					"r_accountEntryToEntitlement_accountEntryId", accountEntryId
				))
		);
	}

	private void _stubFreeActivationKey() throws Exception {
		ActivationKey activationKey = _stubActivationKey(79L);

		Mockito.when(
			activationKey.getType()
		).thenReturn(
			"free"
		);
	}

	private void _stubRenewedActivationKey(String type) throws Exception {
		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-5")
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"id", 5L
				).put(
					"r_accountEntryToActivationKey_accountEntryId", _ACCOUNT_ID
				).put(
					"type", type
				))
		);
	}

	private Project _stubVirtualClusterActivationKey() throws Exception {
		Project project = Mockito.mock(Project.class);

		Mockito.when(
			project.getExternalReferenceCode()
		).thenReturn(
			_PROJECT_ERC
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ERC)
		).thenReturn(
			project
		);

		ActivationKey activationKey = Mockito.mock(ActivationKey.class);

		Mockito.when(
			activationKey.getProjectExternalReferenceCode()
		).thenReturn(
			_PROJECT_ERC
		);

		Mockito.when(
			activationKey.getType()
		).thenReturn(
			LicenseConstants.TYPE_VIRTUAL_CLUSTER
		);

		Mockito.when(
			_activationKeyService.fetchActivationKey(
				_VIRTUAL_CLUSTER_ACTIVATION_KEY_ERC)
		).thenReturn(
			activationKey
		);

		return project;
	}

	private String _toAccountGenerateJSON() {
		JSONObject generateJSONObject = new JSONObject(_toGenerateJSON());

		generateJSONObject.put(
			"accountExternalReferenceCode", _ACCOUNT_ERC
		).remove(
			"projectExternalReferenceCode"
		);

		return generateJSONObject.toString();
	}

	private JSONObject _toAccountGenerateJSON(String keyType) {
		JSONObject generateJSONObject = new JSONObject(
			_toGenerateJSON(keyType));

		generateJSONObject.put(
			"accountExternalReferenceCode", _ACCOUNT_ERC
		).remove(
			"projectExternalReferenceCode"
		);

		return generateJSONObject;
	}

	private String _toGenerateJSON() {
		return _toGenerateJSON("DXP Backup");
	}

	private String _toGenerateJSON(String keyType) {
		return new JSONObject(
		).put(
			"bundleEntitlementIds", new JSONArray(Arrays.asList(101L, 102L))
		).put(
			"environmentName", "Desjardins Insurance"
		).put(
			"keyType", keyType
		).put(
			"projectExternalReferenceCode", _PROJECT_ERC
		).put(
			"purpose", "Load testing"
		).put(
			"servers",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"hostName", "plrlws389.dev.desjardins.com"
				).put(
					"ipAddresses", "10.2.16.123"
				)
			).put(
				new JSONObject(
				).put(
					"hostName", "plrlws390.dev.desjardins.com"
				).put(
					"ipAddresses", "10.2.16.124"
				)
			)
		).put(
			"startDate", "2026-09-20T15:00:00.000Z"
		).put(
			"subscriptionEntitlementId", 101L
		).put(
			"version", "7.4"
		).toString();
	}

	private static final String _ACCOUNT_ERC = "ACCNT-1";

	private static final long _ACCOUNT_ID = 555L;

	private static final String _EMAIL_ADDRESS = "test@liferay.com";

	private static final long _OTHER_ACCOUNT_ID = 556L;

	private static final String _PROJECT_ERC = "PROJ-1";

	private static final long _USER_ID = 123L;

	private static final String _VIRTUAL_CLUSTER_ACTIVATION_KEY_ERC =
		"ACTVK-VC";

	private final AccountPermission _accountPermission = Mockito.mock(
		AccountPermission.class);
	private final AccountService _accountService = Mockito.mock(
		AccountService.class);
	private final ActivationKeyService _activationKeyService = Mockito.mock(
		ActivationKeyService.class);
	private final AdminPermission _adminPermission = Mockito.mock(
		AdminPermission.class);
	private final AppLicenseKeyGenerationService
		_appLicenseKeyGenerationService = Mockito.mock(
			AppLicenseKeyGenerationService.class);
	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);
	private final EnvironmentActivationPermission
		_environmentActivationPermission = Mockito.mock(
			EnvironmentActivationPermission.class);
	private final LicenseKeyExporter _licenseKeyExporter = Mockito.mock(
		LicenseKeyExporter.class);
	private final LicenseKeyGenerateFormService _licenseKeyGenerateFormService =
		Mockito.mock(LicenseKeyGenerateFormService.class);
	private final LicenseKeyGenerationService _licenseKeyGenerationService =
		Mockito.mock(LicenseKeyGenerationService.class);
	private final LicenseKeyPermission _licenseKeyPermission = Mockito.mock(
		LicenseKeyPermission.class);
	private final LicenseKeyService _licenseKeyService = Mockito.mock(
		LicenseKeyService.class);
	private final LicenseKeyTypeService _licenseKeyTypeService = Mockito.mock(
		LicenseKeyTypeService.class);
	private final ProjectPermission _projectPermission = Mockito.mock(
		ProjectPermission.class);
	private final ProjectService _projectService = Mockito.mock(
		ProjectService.class);
	private final SubscriptionEntryService _subscriptionEntryService =
		Mockito.mock(SubscriptionEntryService.class);

}