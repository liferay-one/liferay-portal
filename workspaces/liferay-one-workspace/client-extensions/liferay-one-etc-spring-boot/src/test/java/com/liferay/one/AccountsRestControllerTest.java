/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.custom.field.CustomField;
import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountRole;
import com.liferay.headless.admin.user.client.dto.v1_0.PostalAddress;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.DuplicateAccountException;
import com.liferay.one.exception.SalesforceQueryJobException;
import com.liferay.one.jira.service.AccountAssetService;
import com.liferay.one.jira.synchronizer.AccountSynchronizer;
import com.liferay.one.license.LicenseKeyCSVExporter;
import com.liferay.one.model.AccountInvitation;
import com.liferay.one.model.AccountSupportInfo;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.one.model.LicenseKey;
import com.liferay.one.model.Project;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.LicenseKeyPermission;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.one.salesforce.model.SalesforceRecordComparison;
import com.liferay.one.service.AccountInvitationEmailService;
import com.liferay.one.service.AccountInvitationService;
import com.liferay.one.service.AccountRoleService;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.AccountSupportInfoService;
import com.liferay.one.service.CloudNativeOktaService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.ContractService;
import com.liferay.one.service.EntitlementDefinitionService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.LicenseKeyService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.ProvisioningEmailService;
import com.liferay.one.service.SalesforceSyncService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.service.UserAssignmentService;
import com.liferay.one.util.LocaleUtil;
import com.liferay.one.util.TermCountUtil;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;

import java.lang.reflect.Field;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ricardo Mariz
 */
public class AccountsRestControllerTest {

	@Test
	public void testDeleteInvitationsDeletesPendingInvitation()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountInvitationService.fetchAccountInvitation(
				_ACCOUNT_INVITATION_ID)
		).thenReturn(
			_createAccountInvitation(
				false, _EXTERNAL_REFERENCE_CODE, StringPool.BLANK)
		);

		accountsRestController.deleteInvitations(
			null, _EXTERNAL_REFERENCE_CODE, _ACCOUNT_INVITATION_ID);

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null
		);

		Mockito.verify(
			_accountInvitationService
		).deleteAccountInvitation(
			_ACCOUNT_INVITATION_ID
		);
	}

	@Test
	public void testDeleteInvitationsRejectsInvitationFromAnotherAccount()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountInvitationService.fetchAccountInvitation(
				_ACCOUNT_INVITATION_ID)
		).thenReturn(
			_createAccountInvitation(false, "ACC-OTHER", StringPool.BLANK)
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.deleteInvitations(
					null, _EXTERNAL_REFERENCE_CODE, _ACCOUNT_INVITATION_ID));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_accountPermission);

		Mockito.verify(
			_accountInvitationService, Mockito.never()
		).deleteAccountInvitation(
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testDeleteUserAccountsChecksAssignMembersPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_denyAssignMembersPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.deleteUserAccounts(
				null, _EXTERNAL_REFERENCE_CODE, _USER_ID));

		Mockito.verifyNoInteractions(_accountService, _userAssignmentService);
	}

	@Test
	public void testDeleteUserAccountsIgnoresPartnerAccountAdminOfNonpartnerAccount()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		UserAccount partnerUserAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_PARTNER_ACCOUNT_ADMIN);

		partnerUserAccount.setId(_USER_ID + 1);

		UserAccount userAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			userAccount
		);

		Mockito.when(
			_userAccountService.getAccountUserAccounts(_ACCOUNT_ID)
		).thenReturn(
			List.of(partnerUserAccount, userAccount)
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.deleteUserAccounts(
					null, _EXTERNAL_REFERENCE_CODE, _USER_ID));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testDeleteUserAccountsRejectsLastAccountManager()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		UserAccount userAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			userAccount
		);

		Mockito.when(
			_userAccountService.getAccountUserAccounts(_ACCOUNT_ID)
		).thenReturn(
			List.of(userAccount)
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.deleteUserAccounts(
					null, _EXTERNAL_REFERENCE_CODE, _USER_ID));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testDeleteUserAccountsRejectsNonmember() throws Exception {
		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			_createUserAccount(_ACCOUNT_ID + 1, "Account Member")
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.deleteUserAccounts(
					null, _EXTERNAL_REFERENCE_CODE, _USER_ID));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testDeleteUserAccountsUnassignsAccount() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Account account = _mockAccount();

		UserAccount managerUserAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		managerUserAccount.setId(_USER_ID + 1);

		UserAccount userAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			userAccount
		);

		Mockito.when(
			_userAccountService.getAccountUserAccounts(_ACCOUNT_ID)
		).thenReturn(
			List.of(managerUserAccount, userAccount)
		);

		accountsRestController.deleteUserAccounts(
			null, _EXTERNAL_REFERENCE_CODE, _USER_ID);

		InOrder inOrder = Mockito.inOrder(
			_accountPermission, _userAssignmentService);

		inOrder.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null
		);

		inOrder.verify(
			_userAssignmentService
		).unassignAccount(
			account, _USER_ID
		);
	}

	@Test
	public void testDeleteUserAccountsUnassignsPartnerAccountAdminOfPartnerAccount()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _mockAccount();

		_mockPartnerEntitlement();

		UserAccount partnerUserAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_PARTNER_MANAGER);

		partnerUserAccount.setId(_USER_ID + 1);

		UserAccount userAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_PARTNER_ACCOUNT_ADMIN);

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			userAccount
		);

		Mockito.when(
			_userAccountService.getAccountUserAccounts(_ACCOUNT_ID)
		).thenReturn(
			List.of(partnerUserAccount, userAccount)
		);

		accountsRestController.deleteUserAccounts(
			null, _EXTERNAL_REFERENCE_CODE, _USER_ID);

		Mockito.verify(
			_userAssignmentService
		).unassignAccount(
			account, _USER_ID
		);
	}

	@Test
	public void testGetCloudNativeApplicationsChecksViewPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getCloudNativeApplications(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_cloudNativeOktaService);
	}

	@Test
	public void testGetCloudNativeApplicationsReturnsEmptyArrayWithoutGroups()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);

		Mockito.when(
			_cloudNativeOktaService.getApplicationKeys(account)
		).thenReturn(
			Collections.emptyList()
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getCloudNativeApplications(
				null, _EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
		Assertions.assertEquals(
			0,
			new JSONArray(
				responseEntity.getBody()
			).length());
	}

	@Test
	public void testGetCloudNativeApplicationsReturnsKeysAndRoleNames()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);

		List<String> applicationKeys = new ArrayList<>(
			CloudNativeApplicationConstants.KEYS);

		Collections.shuffle(applicationKeys);

		applicationKeys = applicationKeys.subList(
			0,
			ThreadLocalRandom.current(
			).nextInt(
				1, applicationKeys.size() + 1
			));

		Mockito.when(
			_cloudNativeOktaService.getApplicationKeys(account)
		).thenReturn(
			applicationKeys
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getCloudNativeApplications(
				null, _EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONArray jsonArray = new JSONArray(responseEntity.getBody());

		Assertions.assertEquals(applicationKeys.size(), jsonArray.length());

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject jsonObject = jsonArray.getJSONObject(i);

			Assertions.assertEquals(
				applicationKeys.get(i), jsonObject.getString("key"));
			Assertions.assertEquals(
				CloudNativeApplicationConstants.accountRoleNames.get(
					applicationKeys.get(i)),
				jsonObject.getString("accountRoleName"));
		}

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetCommerceOrdersOrderDatesChecksViewPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getCommerceOrdersOrderDates(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_commerceOrderService);
	}

	@Test
	public void testGetCommerceOrdersOrderDatesReturnsTheAccountOrderDates()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Map<Long, String> orderDates = Map.of(
			1L, "2023-09-30T00:00:00Z", 2L, "2024-01-15T00:00:00Z");

		Mockito.when(
			_commerceOrderService.getAccountOrderDates(_ACCOUNT_ID)
		).thenReturn(
			orderDates
		);

		Assertions.assertSame(
			orderDates,
			accountsRestController.getCommerceOrdersOrderDates(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetInvitationsOmitsTokenAndResolvesRoleNames()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_accountRoleService.fetchAccountRoleByExternalReferenceCode(
				"L_ACCOUNT_ADMINISTRATOR")
		).thenReturn(
			_createAccountRole(_ACCOUNT_ROLE_ID, "Account Administrator")
		);

		Mockito.when(
			_accountInvitationService.getPendingAccountInvitations(
				_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			List.of(
				_createAccountInvitation(
					false, _EXTERNAL_REFERENCE_CODE, StringPool.BLANK,
					"L_ACCOUNT_ADMINISTRATOR", "C_UNKNOWN"))
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getInvitations(
				null, _EXTERNAL_REFERENCE_CODE);

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);

		JSONArray jsonArray = new JSONArray(responseEntity.getBody());

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertFalse(jsonObject.has("token"));
		Assertions.assertEquals(
			_ACCOUNT_INVITATION_ID, jsonObject.getLong("id"));
		Assertions.assertEquals(
			_EMAIL_ADDRESS, jsonObject.getString("emailAddress"));

		JSONArray roleNamesJSONArray = jsonObject.getJSONArray("roleNames");

		Assertions.assertEquals(1, roleNamesJSONArray.length());
		Assertions.assertEquals(
			"Account Administrator", roleNamesJSONArray.getString(0));
	}

	@Test
	public void testGetJiraAssetsRejectsNonadministrator() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			PrincipalException.class
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getJiraAssets(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_accountAssetService);
	}

	@Test
	public void testGetJiraAssetsReturnsTheAccountAssetsForAdministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			account
		);

		Mockito.when(
			_accountAssetService.getJiraAssetsJSONObject(account)
		).thenReturn(
			new JSONObject(
			).put(
				"accounts", new JSONArray()
			).put(
				"contacts", new JSONArray()
			)
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getJiraAssets(
				null, _EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(
			jsonObject.getJSONArray(
				"accounts"
			).isEmpty());
		Assertions.assertTrue(
			jsonObject.getJSONArray(
				"contacts"
			).isEmpty());

		Mockito.verify(
			_adminPermission
		).check(
			Mockito.any()
		);
	}

	@Test
	public void testGetJiraObjectKeyChecksViewPermission() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getJiraObjectKey(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_accountAssetService);
	}

	@Test
	public void testGetJiraObjectKeyReturnsTheObjectKey() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountAssetService.getAccountObjectKey(_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			"CSA-1234"
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getJiraObjectKey(
				null, _EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
		Assertions.assertEquals("CSA-1234", responseEntity.getBody());

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetLicenseKeys() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		List<LicenseKey> licenseKeys = Collections.singletonList(
			Mockito.mock(LicenseKey.class));

		Mockito.when(
			_licenseKeyService.getLicenseKeysByAccountEntryId(_ACCOUNT_ID)
		).thenReturn(
			licenseKeys
		);

		Assertions.assertSame(
			licenseKeys,
			accountsRestController.getLicenseKeys(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verify(
			_licenseKeyPermission
		).check(
			_ACCOUNT_ID, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetLicenseKeysExport() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		List<LicenseKey> licenseKeys = Collections.singletonList(
			Mockito.mock(LicenseKey.class));

		Mockito.when(
			_licenseKeyService.getLicenseKeysByAccountEntryId(_ACCOUNT_ID)
		).thenReturn(
			licenseKeys
		);

		Mockito.when(
			_licenseKeyCSVExporter.getFileName()
		).thenReturn(
			"activation-key-details.csv"
		);

		Mockito.when(
			_licenseKeyCSVExporter.toCSV(licenseKeys)
		).thenReturn(
			"csv"
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getLicenseKeysExport(
				null, _EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals("csv", responseEntity.getBody());

		HttpHeaders httpHeaders = responseEntity.getHeaders();

		Assertions.assertEquals(
			HttpHeaders.CONTENT_DISPOSITION,
			httpHeaders.getFirst(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS));
		Assertions.assertEquals(
			"attachment; filename=\"activation-key-details.csv\"",
			httpHeaders.getFirst(HttpHeaders.CONTENT_DISPOSITION));

		Mockito.verify(
			_licenseKeyPermission
		).check(
			_ACCOUNT_ID, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetPlacedOrdersByPlacedOrderId() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		String placedOrder = "{\"accountId\":" + _ACCOUNT_ID + ",\"id\":5}";

		Mockito.when(
			_commerceOrderService.fetchAccountPlacedOrder(_ACCOUNT_ID, 5L)
		).thenReturn(
			placedOrder
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getPlacedOrdersByPlacedOrderId(
				null, _EXTERNAL_REFERENCE_CODE, 5L);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
		Assertions.assertEquals(placedOrder, responseEntity.getBody());
	}

	@Test
	public void testGetPlacedOrdersByPlacedOrderIdChecksViewOrdersPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).checkViewOrders(
			_EXTERNAL_REFERENCE_CODE, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getPlacedOrdersByPlacedOrderId(
				null, _EXTERNAL_REFERENCE_CODE, 5L));

		Mockito.verifyNoInteractions(_commerceOrderService);
	}

	@Test
	public void testGetPlacedOrdersByPlacedOrderIdWhenTheOrderIsNotOfTheAccount()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.getPlacedOrdersByPlacedOrderId(
					null, _EXTERNAL_REFERENCE_CODE, 5L));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());
	}

	@Test
	public void testGetPlacedOrdersChecksViewOrdersPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).checkViewOrders(
			_EXTERNAL_REFERENCE_CODE, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getPlacedOrders(
				null, _EXTERNAL_REFERENCE_CODE, 3L, null, 1, 20, null));

		Mockito.verifyNoInteractions(_commerceOrderService);
	}

	@Test
	public void testGetPlacedOrdersLimitsThePageSize() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		accountsRestController.getPlacedOrders(
			null, _EXTERNAL_REFERENCE_CODE, 3L, null, 0, 5000, null);

		Mockito.verify(
			_commerceOrderService
		).getAccountPlacedOrders(
			_ACCOUNT_ID, 3L, null, 1, 200, null
		);
	}

	@Test
	public void testGetPlacedOrdersRejectsAnInvalidOrderType()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.getPlacedOrders(
					null, _EXTERNAL_REFERENCE_CODE, 3L, "AI_HUB' or 1 eq 1", 1,
					20, null));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_commerceOrderService);
	}

	@Test
	public void testGetPlacedOrdersRejectsInvalidRestrictedFields()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		for (String restrictFields : List.of("{x}", "id&filter=x")) {
			ResponseStatusException responseStatusException =
				Assertions.assertThrows(
					ResponseStatusException.class,
					() -> accountsRestController.getPlacedOrders(
						null, _EXTERNAL_REFERENCE_CODE, 3L, null, 1, 20,
						restrictFields));

			Assertions.assertEquals(
				HttpStatus.BAD_REQUEST,
				responseStatusException.getStatusCode());
		}

		Mockito.verifyNoInteractions(_commerceOrderService);
	}

	@Test
	public void testGetPlacedOrdersReturnsThePlacedOrdersOfTheAccount()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		String placedOrders = "{\"items\":[{\"id\":1}],\"totalCount\":1}";

		Mockito.when(
			_commerceOrderService.getAccountPlacedOrders(
				_ACCOUNT_ID, 3L, "AI_HUB_TOKEN", 2, 50, "account,name")
		).thenReturn(
			placedOrders
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getPlacedOrders(
				null, _EXTERNAL_REFERENCE_CODE, 3L, "AI_HUB_TOKEN", 2, 50,
				"account,name");

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
		Assertions.assertEquals(placedOrders, responseEntity.getBody());

		Mockito.verify(
			_accountPermission
		).checkViewOrders(
			_EXTERNAL_REFERENCE_CODE, null
		);
	}

	@Test
	public void testGetProductUsage() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		EntitlementDefinition entitlementDefinition = Mockito.mock(
			EntitlementDefinition.class);

		Mockito.when(
			entitlementDefinition.getEntitlementDefinitionId()
		).thenReturn(
			99L
		);

		Mockito.when(
			_entitlementDefinitionService.fetchEntitlementDefinition(
				EntitlementConstants.EXTERNAL_REFERENCE_CODE_DXP)
		).thenReturn(
			entitlementDefinition
		);

		int currentYear = TermCountUtil.getYear(Instant.now());

		Instant endInstant = TermCountUtil.getStartOfYearInstant(
			currentYear + 2);
		Instant startInstant = TermCountUtil.getStartOfYearInstant(currentYear);

		Entitlement entitlement = Mockito.mock(Entitlement.class);

		Mockito.when(
			entitlement.getEndDateInstant()
		).thenReturn(
			endInstant
		);

		Mockito.when(
			entitlement.getEntitlementId()
		).thenReturn(
			7L
		);

		Mockito.when(
			entitlement.getQuantity()
		).thenReturn(
			5.0
		);

		Mockito.when(
			entitlement.getStartDateInstant()
		).thenReturn(
			startInstant
		);

		Mockito.when(
			_entitlementService.getEntitlements(_ACCOUNT_ID, 99L)
		).thenReturn(
			Collections.singletonList(entitlement)
		);

		LicenseKey licenseKey = Mockito.mock(LicenseKey.class);

		Mockito.when(
			licenseKey.getCustomExpirationDateInstant()
		).thenReturn(
			endInstant
		);

		Mockito.when(
			licenseKey.getEntitlementId()
		).thenReturn(
			7L
		);

		Mockito.when(
			licenseKey.getStartDateInstant()
		).thenReturn(
			startInstant
		);

		LicenseKey unrelatedLicenseKey = Mockito.mock(LicenseKey.class);

		Mockito.when(
			unrelatedLicenseKey.getEntitlementId()
		).thenReturn(
			8L
		);

		Mockito.when(
			_licenseKeyService.getLicenseKeysByAccountEntryId(_ACCOUNT_ID)
		).thenReturn(
			List.of(licenseKey, unrelatedLicenseKey)
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getProductUsage(
				null, _EXTERNAL_REFERENCE_CODE,
				EntitlementConstants.EXTERNAL_REFERENCE_CODE_DXP);

		int afterYear = TermCountUtil.getYear(Instant.now());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(1, jsonObject.getInt("currentConsumption"));

		JSONArray jsonArray = jsonObject.getJSONArray("annualSubscriptions");

		Assertions.assertEquals(3, jsonArray.length());

		JSONObject currentYearJSONObject = jsonArray.getJSONObject(1);

		Assertions.assertTrue(
			List.of(
				currentYear, afterYear
			).contains(
				currentYearJSONObject.getInt("year")
			));

		Assertions.assertEquals(
			1, currentYearJSONObject.getInt("maxConcurrentConsumption"));

		Assertions.assertEquals(
			5, currentYearJSONObject.getInt("maxConcurrentQuantity"));

		Mockito.verify(
			_licenseKeyPermission
		).check(
			_ACCOUNT_ID, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testGetProductUsageWhenProductIsNotSelfHosted()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.getProductUsage(
					null, _EXTERNAL_REFERENCE_CODE, "C_ENT_DEF_COMMERCE"));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_entitlementDefinitionService);
	}

	@Test
	public void testGetProductsChecksViewPermission() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getProducts(
				null, _EXTERNAL_REFERENCE_CODE, LocaleUtil.US));

		Mockito.verifyNoInteractions(
			_commerceOrderService, _commerceProductService, _commerceSkuService,
			_contractService);
	}

	@Test
	public void testGetProductsReadsDraftProductsOfOrdersAndEntitlements()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		OrderItem orderItem = new OrderItem();

		orderItem.setProductId(_PRODUCT_ID);
		orderItem.setSkuExternalReferenceCode(
			_ORDERED_SKU_EXTERNAL_REFERENCE_CODE);

		OrderItem productlessOrderItem = new OrderItem();

		productlessOrderItem.setSkuExternalReferenceCode("01tVO00000QYrl5YAD");

		Mockito.when(
			_commerceOrderService.getAccountOrderItems(_ACCOUNT_ID)
		).thenReturn(
			List.of(orderItem, productlessOrderItem)
		);

		Mockito.when(
			_contractService.getAccountContractIds(_ACCOUNT_ID)
		).thenReturn(
			List.of(_CONTRACT_ID)
		);

		Mockito.when(
			_entitlementService.getSkuExternalReferenceCodes(
				_ACCOUNT_ID, List.of(_CONTRACT_ID))
		).thenReturn(
			new TreeSet<>(
				List.of(
					_MISSING_SKU_EXTERNAL_REFERENCE_CODE,
					_ORDERED_SKU_EXTERNAL_REFERENCE_CODE,
					_SKU_EXTERNAL_REFERENCE_CODE))
		);

		Sku sku = new Sku();

		sku.setProductId(_ENTITLED_PRODUCT_ID);

		Mockito.when(
			_commerceSkuService.fetchSku(_SKU_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			sku
		);

		Mockito.when(
			_commerceSkuService.fetchSku(_MISSING_SKU_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			null
		);

		Mockito.when(
			_commerceProductService.getProducts(
				Set.of(_ENTITLED_PRODUCT_ID, _PRODUCT_ID))
		).thenReturn(
			List.of(_createProduct())
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getProducts(
				null, _EXTERNAL_REFERENCE_CODE, Locale.forLanguageTag("es-ES"));

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);

		Mockito.verify(
			_commerceSkuService, Mockito.never()
		).fetchSku(
			_ORDERED_SKU_EXTERNAL_REFERENCE_CODE
		);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(1, jsonObject.getInt("totalCount"));

		JSONObject productJSONObject = jsonObject.getJSONArray(
			"items"
		).getJSONObject(
			0
		);

		Assertions.assertEquals(
			"Liferay Cloud Native (es)", productJSONObject.getString("name"));
		Assertions.assertEquals(
			_PRODUCT_ID, productJSONObject.getLong("productId"));
		Assertions.assertEquals(2, productJSONObject.getInt("productStatus"));
	}

	@Test
	public void testGetProductsReturnsNothingWithoutOrdersOrEntitlements()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		Mockito.when(
			_commerceOrderService.getAccountOrderItems(_ACCOUNT_ID)
		).thenReturn(
			Collections.emptyList()
		);

		Mockito.when(
			_contractService.getAccountContractIds(_ACCOUNT_ID)
		).thenReturn(
			Collections.emptyList()
		);

		Mockito.when(
			_entitlementService.getSkuExternalReferenceCodes(
				_ACCOUNT_ID, Collections.emptyList())
		).thenReturn(
			Collections.emptySet()
		);

		Mockito.when(
			_commerceProductService.getProducts(Collections.emptySet())
		).thenReturn(
			Collections.emptyList()
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getProducts(
				null, _EXTERNAL_REFERENCE_CODE, LocaleUtil.US);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(0, jsonObject.getInt("totalCount"));

		Mockito.verifyNoInteractions(_commerceSkuService);
	}

	@Test
	public void testGetSalesforceRecordsRejectsAnInvalidQueryJob()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		ResponseEntity<?> responseEntity =
			accountsRestController.handleException(
				new SalesforceQueryJobException(
					"Salesforce query job ID ../opportunities is not valid"));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseEntity.getStatusCode());
	}

	@Test
	public void testGetSalesforceRecordsRejectsNonadministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			PrincipalException.class
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getSalesforceRecords(
				null, _EXTERNAL_REFERENCE_CODE, _QUERY_JOB_IDS));

		Mockito.verifyNoInteractions(_salesforceSyncService);
	}

	@Test
	public void testGetSalesforceRecordsReportsQueryJobsThatAreNotComplete()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_salesforceSyncService.getSalesforceRecordComparisons(
				_EXTERNAL_REFERENCE_CODE, List.of(_QUERY_JOB_IDS))
		).thenReturn(
			null
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getSalesforceRecords(
				null, _EXTERNAL_REFERENCE_CODE, _QUERY_JOB_IDS);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertFalse(jsonObject.getBoolean("complete"));
		Assertions.assertFalse(jsonObject.has("records"));
	}

	@Test
	public void testGetSalesforceRecordsReturnsTheComparisonsForAdministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_salesforceSyncService.getSalesforceRecordComparisons(
				_EXTERNAL_REFERENCE_CODE, List.of(_QUERY_JOB_IDS))
		).thenReturn(
			List.of(
				new SalesforceRecordComparison(
					List.of(
						new JSONObject(
						).put(
							"fieldName", "name"
						).put(
							"liferayValue", "Old"
						).put(
							"salesforceValue", "New"
						)),
					_EXTERNAL_REFERENCE_CODE, new JSONObject(), "Old",
					new JSONObject(), SalesforceRecordComparison.STATUS_DIFFERS,
					SalesforceRecordComparison.TYPE_ACCOUNT))
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.getSalesforceRecords(
				null, _EXTERNAL_REFERENCE_CODE, _QUERY_JOB_IDS);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject bodyJSONObject = new JSONObject(responseEntity.getBody());

		Assertions.assertTrue(bodyJSONObject.getBoolean("complete"));

		JSONObject jsonObject = bodyJSONObject.getJSONArray(
			"records"
		).getJSONObject(
			0
		);

		Assertions.assertEquals(
			"New",
			jsonObject.getJSONArray(
				"differences"
			).getJSONObject(
				0
			).getString(
				"salesforceValue"
			));
		Assertions.assertEquals(
			_EXTERNAL_REFERENCE_CODE,
			jsonObject.getString("externalReferenceCode"));
		Assertions.assertEquals(
			SalesforceRecordComparison.STATUS_DIFFERS,
			jsonObject.getString("status"));
		Assertions.assertEquals(
			SalesforceRecordComparison.TYPE_ACCOUNT,
			jsonObject.getString("type"));
	}

	@Test
	public void testGetSupportInfoChecksViewPermission() throws Exception {
		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);

		AccountsRestController accountsRestController = _createController();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.getSupportInfo(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_accountSupportInfoService);
	}

	@Test
	public void testGetSupportInfoReturnsTheSupportInfoOfTheAccount()
		throws Exception {

		AccountSupportInfo accountSupportInfo = new AccountSupportInfo(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()));

		Mockito.when(
			_accountSupportInfoService.getAccountSupportInfo(
				_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			accountSupportInfo
		);

		AccountsRestController accountsRestController = _createController();

		Assertions.assertSame(
			accountSupportInfo,
			accountsRestController.getSupportInfo(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.VIEW, null
		);
	}

	@Test
	public void testPostAccountsAssignsCreatorAsAdministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = new Account();

		account.setId(() -> _ACCOUNT_ID);
		account.setName(() -> "Acme");

		PostalAddress postalAddress = new PostalAddress();

		postalAddress.setId(() -> _POSTAL_ADDRESS_ID);

		account.setPostalAddresses(() -> new PostalAddress[] {postalAddress});

		Mockito.when(
			_accountService.addAccount(ArgumentMatchers.any(Account.class))
		).thenReturn(
			account
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(() -> _EMAIL_ADDRESS);
		userAccount.setId(() -> _USER_ID);

		Jwt jwt = Mockito.mock(Jwt.class);

		Mockito.when(
			_userAccountService.getMyUserAccount(jwt)
		).thenReturn(
			userAccount
		);

		AccountRole accountRole = new AccountRole();

		accountRole.setId(() -> _ACCOUNT_ROLE_ID);

		Mockito.when(
			_accountRoleService.fetchAccountRoleByName(
				RoleConstants.NAME_ACCOUNT_ADMINISTRATOR)
		).thenReturn(
			accountRole
		);

		Account newAccount = accountsRestController.postAccounts(
			jwt, "{\"name\": \"Acme\"}", null);

		Assertions.assertEquals("Acme", newAccount.getName());

		Mockito.verify(
			_accountService
		).patchAccount(
			Mockito.eq(_ACCOUNT_ID),
			ArgumentMatchers.argThat(
				patchAccount -> Objects.equals(
					patchAccount.getDefaultBillingAddressId(),
					_POSTAL_ADDRESS_ID))
		);

		Mockito.verify(
			_accountService
		).addAccountUserAccountByEmailAddress(
			Mockito.eq(_ACCOUNT_ID), ArgumentMatchers.anyString()
		);

		Mockito.verify(
			_accountService
		).addAccountUserAccountRole(
			Mockito.eq(_ACCOUNT_ID), Mockito.eq(_ACCOUNT_ROLE_ID),
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testPostAccountsOnlyForwardsFormFields() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Account account = new Account();

		account.setId(() -> _ACCOUNT_ID);
		account.setName(() -> "Acme");

		Mockito.when(
			_accountService.addAccount(ArgumentMatchers.any(Account.class))
		).thenReturn(
			account
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(() -> _EMAIL_ADDRESS);
		userAccount.setId(() -> _USER_ID);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		JSONObject accountJSONObject = new JSONObject(
		).put(
			"customFields",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"customValue",
					new JSONObject(
					).put(
						"data", _EMAIL_ADDRESS
					)
				).put(
					"name", "contactEmail"
				)
			).put(
				new JSONObject(
				).put(
					"customValue",
					new JSONObject(
					).put(
						"data", "Platinum"
					)
				).put(
					"name", "accountTier"
				)
			)
		).put(
			"name", "Acme"
		).put(
			"organizationIds", new JSONArray(List.of(1))
		).put(
			"parentAccountId", 2
		).put(
			"taxId", "123"
		).put(
			"type", "business"
		);

		accountsRestController.postAccounts(
			null, accountJSONObject.toString(), null);

		ArgumentCaptor<Account> argumentCaptor = ArgumentCaptor.forClass(
			Account.class);

		Mockito.verify(
			_accountService
		).addAccount(
			argumentCaptor.capture()
		);

		Account capturedAccount = argumentCaptor.getValue();

		CustomField[] customFields = capturedAccount.getCustomFields();

		Assertions.assertEquals(1, customFields.length);
		Assertions.assertEquals("contactEmail", customFields[0].getName());

		Assertions.assertEquals("Acme", capturedAccount.getName());
		Assertions.assertNull(capturedAccount.getOrganizationIds());
		Assertions.assertNull(capturedAccount.getParentAccountId());
		Assertions.assertEquals("123", capturedAccount.getTaxId());
		Assertions.assertEquals(
			Account.Type.BUSINESS, capturedAccount.getType());
	}

	@Test
	public void testPostAccountsRejectsDuplicateName() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.addAccount(ArgumentMatchers.any(Account.class))
		).thenThrow(
			new DuplicateAccountException(
				"An account already exists with the name Acme")
		);

		DuplicateAccountException duplicateAccountException =
			Assertions.assertThrows(
				DuplicateAccountException.class,
				() -> accountsRestController.postAccounts(
					null, "{\"name\": \"Acme\"}", null));

		Assertions.assertEquals(
			"An account already exists with the name Acme",
			duplicateAccountException.getMessage());

		Mockito.verify(
			_accountService, Mockito.never()
		).addAccountUserAccountByEmailAddress(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyString()
		);
	}

	@Test
	public void testPostAccountsRejectsSupplierType() throws Exception {
		AccountsRestController accountsRestController = _createController();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.postAccounts(
					null, "{\"name\": \"Acme\", \"type\": \"supplier\"}",
					null));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verify(
			_accountService, Mockito.never()
		).addAccount(
			ArgumentMatchers.any(Account.class)
		);
	}

	@Test
	public void testPostAccountsSetsLogoFromFile() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Account account = new Account();

		account.setId(() -> _ACCOUNT_ID);
		account.setName(() -> "Acme");

		Mockito.when(
			_accountService.addAccount(ArgumentMatchers.any(Account.class))
		).thenReturn(
			account
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(() -> _EMAIL_ADDRESS);
		userAccount.setId(() -> _USER_ID);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		accountsRestController.postAccounts(
			null, "{\"name\": \"Acme\"}",
			new MockMultipartFile(
				"file", "logo.png", "image/png", new byte[] {1, 2, 3}));

		ArgumentCaptor<Account> argumentCaptor = ArgumentCaptor.forClass(
			Account.class);

		Mockito.verify(
			_accountService
		).addAccount(
			argumentCaptor.capture()
		);

		Account capturedAccount = argumentCaptor.getValue();

		Assertions.assertEquals("AQID", capturedAccount.getLogoBase64());

		Mockito.verify(
			_accountService, Mockito.never()
		).patchAccount(
			ArgumentMatchers.anyLong(), ArgumentMatchers.any(Account.class)
		);
	}

	@Test
	public void testPostAccountsWithoutAccountAdministratorRole()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = new Account();

		account.setId(() -> _ACCOUNT_ID);
		account.setName(() -> "Acme");

		Mockito.when(
			_accountService.addAccount(ArgumentMatchers.any(Account.class))
		).thenReturn(
			account
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(() -> _EMAIL_ADDRESS);
		userAccount.setId(() -> _USER_ID);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			userAccount
		);

		Account newAccount = accountsRestController.postAccounts(
			null, "{\"name\": \"Acme\"}", null);

		Assertions.assertEquals("Acme", newAccount.getName());

		Mockito.verify(
			_accountService
		).addAccountUserAccountByEmailAddress(
			Mockito.eq(_ACCOUNT_ID), ArgumentMatchers.anyString()
		);

		Mockito.verify(
			_accountService, Mockito.never()
		).addAccountUserAccountRole(
			ArgumentMatchers.anyLong(), ArgumentMatchers.anyLong(),
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testPostInvitationsAcceptsLiferayDomain() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createInviterUserAccount()
		);

		Mockito.when(
			_accountInvitationService.addAccountInvitation(
				_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS_LIFERAY_DOMAIN, "Doe",
				"Jane", "", "", List.of())
		).thenReturn(
			_createAccountInvitation()
		);

		accountsRestController.postInvitations(
			null, _EXTERNAL_REFERENCE_CODE,
			new JSONObject(
			).put(
				"emailAddress", _EMAIL_ADDRESS_LIFERAY_DOMAIN
			).put(
				"familyName", "Doe"
			).put(
				"givenName", "Jane"
			).toString());

		Mockito.verify(
			_accountInvitationService
		).addAccountInvitation(
			_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS_LIFERAY_DOMAIN, "Doe",
			"Jane", "", "", List.of()
		);
	}

	@Test
	public void testPostInvitationsChecksAssignMembersPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		_denyAssignMembersPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.postInvitations(
				null, _EXTERNAL_REFERENCE_CODE, _createInvitationBodyJSON()));

		Mockito.verifyNoInteractions(
			_accountInvitationEmailService, _accountInvitationService);
	}

	@Test
	public void testPostInvitationsCreatesProjectInvitation() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createInviterUserAccount()
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createProject(_EXTERNAL_REFERENCE_CODE)
		);

		AccountInvitation accountInvitation = _createAccountInvitation();

		Mockito.when(
			_accountInvitationService.addAccountInvitation(
				_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "Doe", "Jane",
				_PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ROLE_ERC, List.of())
		).thenReturn(
			accountInvitation
		);

		accountsRestController.postInvitations(
			null, _EXTERNAL_REFERENCE_CODE, _createProjectInvitationBodyJSON());

		Mockito.verify(
			_projectPermission
		).check(
			ActionKeys.ASSIGN_MEMBERS, null, _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Mockito.verifyNoInteractions(_accountPermission);

		Mockito.verify(
			_accountInvitationService
		).addAccountInvitation(
			_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "Doe", "Jane",
			_PROJECT_EXTERNAL_REFERENCE_CODE, _PROJECT_ROLE_ERC, List.of()
		);

		Mockito.verify(
			_accountInvitationEmailService
		).sendInvitationEmail(
			ArgumentMatchers.eq(account),
			ArgumentMatchers.eq(accountInvitation),
			ArgumentMatchers.eq("Inviter Name"), ArgumentMatchers.any()
		);
	}

	@Test
	public void testPostInvitationsLooksUpInviterBeforeCreatingInvitation()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createInviterUserAccount()
		);

		AccountInvitation accountInvitation = _createAccountInvitation();

		Mockito.when(
			_accountInvitationService.addAccountInvitation(
				_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "Doe", "Jane", "", "",
				List.of())
		).thenReturn(
			accountInvitation
		);

		accountsRestController.postInvitations(
			null, _EXTERNAL_REFERENCE_CODE, _createInvitationBodyJSON());

		InOrder inOrder = Mockito.inOrder(
			_userAccountService, _accountInvitationService,
			_accountInvitationEmailService);

		inOrder.verify(
			_userAccountService
		).getMyUserAccount(
			null
		);

		inOrder.verify(
			_accountInvitationService
		).addAccountInvitation(
			_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "Doe", "Jane", "", "",
			List.of()
		);

		inOrder.verify(
			_accountInvitationEmailService
		).sendInvitationEmail(
			account, accountInvitation, "Inviter Name"
		);
	}

	@Test
	public void testPostInvitationsRejectsAccountAdministratorRoleWithoutAccountAdministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_accountRoleService.fetchAccountRoleByExternalReferenceCode(
				"L_ACCOUNT_ADMINISTRATOR")
		).thenReturn(
			_createAccountRole(_ACCOUNT_ROLE_ID, "Account Administrator")
		);

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).checkAccountRole(
			_EXTERNAL_REFERENCE_CODE, null,
			RoleConstants.NAME_ACCOUNT_ADMINISTRATOR
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.postInvitations(
				null, _EXTERNAL_REFERENCE_CODE,
				_createInvitationBodyJSON("L_ACCOUNT_ADMINISTRATOR")));

		Mockito.verifyNoInteractions(
			_accountInvitationEmailService, _accountInvitationService);
	}

	@Test
	public void testPostInvitationsRejectsExistingMember() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(_EMAIL_ADDRESS)
		).thenReturn(
			_createUserAccount(_ACCOUNT_ID, "Account Member")
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.postInvitations(
					null, _EXTERNAL_REFERENCE_CODE,
					_createInvitationBodyJSON()));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_accountInvitationService);
	}

	@Test
	public void testPostInvitationsRejectsInvalidEmailAddress()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.postInvitations(
					null, _EXTERNAL_REFERENCE_CODE,
					new JSONObject(
					).put(
						"emailAddress", "jane"
					).put(
						"familyName", "Doe"
					).put(
						"givenName", "Jane"
					).toString()));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_accountInvitationService);
	}

	@Test
	public void testPostInvitationsRejectsMalformedBody() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Assertions.assertThrows(
			JSONException.class,
			() -> accountsRestController.postInvitations(
				null, _EXTERNAL_REFERENCE_CODE, "not json"));

		Mockito.verifyNoInteractions(_accountInvitationService);
	}

	@Test
	public void testPostInvitationsRejectsProjectFromAnotherAccount()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createProject("ACC-OTHER")
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.postInvitations(
					null, _EXTERNAL_REFERENCE_CODE,
					_createProjectInvitationBodyJSON()));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_accountInvitationService);
	}

	@Test
	public void testPostInvitationsRejectsUnknownRoleExternalReferenceCode()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_accountRoleService.fetchAccountRoleByExternalReferenceCode(
				"L_ACCOUNT_ADMINISTRATOR")
		).thenReturn(
			_createAccountRole(_ACCOUNT_ROLE_ID, "Account Administrator")
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.postInvitations(
					null, _EXTERNAL_REFERENCE_CODE,
					_createInvitationBodyJSON("C_NOT_A_ROLE")));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_accountInvitationService);
	}

	@Test
	public void testPostInvitationsResendChecksProjectPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountInvitationService.fetchAccountInvitation(
				_ACCOUNT_INVITATION_ID)
		).thenReturn(
			_createAccountInvitation(
				false, _EXTERNAL_REFERENCE_CODE,
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		);

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createInviterUserAccount()
		);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createProject(_EXTERNAL_REFERENCE_CODE)
		);

		Mockito.when(
			_accountInvitationService.renewAccountInvitation(
				_ACCOUNT_INVITATION_ID)
		).thenReturn(
			_createAccountInvitation()
		);

		accountsRestController.postInvitationsResend(
			null, _EXTERNAL_REFERENCE_CODE, _ACCOUNT_INVITATION_ID);

		Mockito.verify(
			_projectPermission
		).check(
			ActionKeys.ASSIGN_MEMBERS, null, _PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Mockito.verifyNoInteractions(_accountPermission);

		Mockito.verify(
			_accountInvitationEmailService
		).sendInvitationEmail(
			ArgumentMatchers.any(), ArgumentMatchers.any(),
			ArgumentMatchers.eq("Inviter Name"), ArgumentMatchers.any()
		);
	}

	@Test
	public void testPostInvitationsResendRejectsAcceptedInvitation()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountInvitationService.fetchAccountInvitation(
				_ACCOUNT_INVITATION_ID)
		).thenReturn(
			_createAccountInvitation(
				true, _EXTERNAL_REFERENCE_CODE, StringPool.BLANK)
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.postInvitationsResend(
					null, _EXTERNAL_REFERENCE_CODE, _ACCOUNT_INVITATION_ID));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verify(
			_accountInvitationService, Mockito.never()
		).renewAccountInvitation(
			ArgumentMatchers.anyLong()
		);

		Mockito.verifyNoInteractions(_accountInvitationEmailService);
	}

	@Test
	public void testPostInvitationsResendRenewsTokenAndSendsEmail()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountInvitationService.fetchAccountInvitation(
				_ACCOUNT_INVITATION_ID)
		).thenReturn(
			_createAccountInvitation(
				false, _EXTERNAL_REFERENCE_CODE, StringPool.BLANK)
		);

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createInviterUserAccount()
		);

		AccountInvitation renewedAccountInvitation = _createAccountInvitation();

		Mockito.when(
			_accountInvitationService.renewAccountInvitation(
				_ACCOUNT_INVITATION_ID)
		).thenReturn(
			renewedAccountInvitation
		);

		accountsRestController.postInvitationsResend(
			null, _EXTERNAL_REFERENCE_CODE, _ACCOUNT_INVITATION_ID);

		Mockito.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null
		);

		InOrder inOrder = Mockito.inOrder(
			_accountInvitationService, _accountInvitationEmailService);

		inOrder.verify(
			_accountInvitationService
		).renewAccountInvitation(
			_ACCOUNT_INVITATION_ID
		);

		inOrder.verify(
			_accountInvitationEmailService
		).sendInvitationEmail(
			account, renewedAccountInvitation, "Inviter Name"
		);
	}

	@Test
	public void testPostInvitationsReusesPendingInvitation() throws Exception {
		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createInviterUserAccount()
		);

		AccountInvitation accountInvitation = _createAccountInvitation();

		Mockito.when(
			_accountInvitationService.fetchPendingAccountInvitation(
				_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "")
		).thenReturn(
			accountInvitation
		);

		Mockito.when(
			_accountInvitationService.updateAccountInvitation(
				_ACCOUNT_INVITATION_ID, "Doe", "Jane", "", List.of())
		).thenReturn(
			accountInvitation
		);

		accountsRestController.postInvitations(
			null, _EXTERNAL_REFERENCE_CODE, _createInvitationBodyJSON());

		Mockito.verify(
			_accountInvitationService
		).updateAccountInvitation(
			_ACCOUNT_INVITATION_ID, "Doe", "Jane", "", List.of()
		);

		Mockito.verify(
			_accountInvitationService, Mockito.never()
		).addAccountInvitation(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyList()
		);

		Mockito.verify(
			_accountInvitationEmailService
		).sendInvitationEmail(
			account, accountInvitation, "Inviter Name"
		);
	}

	@Test
	public void testPostInvitationsStoresRoleExternalReferenceCodes()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			_createAccount()
		);

		Mockito.when(
			_userAccountService.getMyUserAccount(null)
		).thenReturn(
			_createInviterUserAccount()
		);

		Mockito.when(
			_accountRoleService.fetchAccountRoleByExternalReferenceCode(
				"L_ACCOUNT_ADMINISTRATOR")
		).thenReturn(
			_createAccountRole(_ACCOUNT_ROLE_ID, "Account Administrator")
		);

		Mockito.when(
			_accountInvitationService.addAccountInvitation(
				_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "Doe", "Jane", "", "",
				List.of("L_ACCOUNT_ADMINISTRATOR"))
		).thenReturn(
			_createAccountInvitation()
		);

		accountsRestController.postInvitations(
			null, _EXTERNAL_REFERENCE_CODE,
			_createInvitationBodyJSON("L_ACCOUNT_ADMINISTRATOR"));

		Mockito.verify(
			_accountInvitationService
		).addAccountInvitation(
			_EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "Doe", "Jane", "", "",
			List.of("L_ACCOUNT_ADMINISTRATOR")
		);
	}

	@Test
	public void testPostSalesforceQueryJobsRejectsNonadministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			PrincipalException.class
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.postSalesforceQueryJobs(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_salesforceSyncService);
	}

	@Test
	public void testPostSalesforceQueryJobsReturnsTheQueryJobIdsForAdministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			account
		);

		Mockito.when(
			_salesforceSyncService.postSalesforceQueryJobs(account)
		).thenReturn(
			List.of(_QUERY_JOB_IDS)
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.postSalesforceQueryJobs(
				null, _EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Assertions.assertEquals(
			"[\"750A\",\"750B\",\"750C\"]",
			new JSONObject(
				responseEntity.getBody()
			).getJSONArray(
				"queryJobIds"
			).toString());
	}

	@Test
	public void testPostSyncFromSalesforceReadsNoQueryJobsWithoutABody()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_salesforceSyncService.getSalesforceRecordComparisons(
				_EXTERNAL_REFERENCE_CODE, List.of())
		).thenReturn(
			List.of()
		);

		accountsRestController.postSyncFromSalesforce(
			null, _EXTERNAL_REFERENCE_CODE, null);

		Mockito.verify(
			_salesforceSyncService
		).getSalesforceRecordComparisons(
			_EXTERNAL_REFERENCE_CODE, List.of()
		);
	}

	@Test
	public void testPostSyncFromSalesforceRejectsNonadministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			PrincipalException.class
		).when(
			_adminPermission
		).check(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.postSyncFromSalesforce(
				null, _EXTERNAL_REFERENCE_CODE, _QUERY_JOB_IDS_JSON));

		Mockito.verifyNoInteractions(_salesforceSyncService);
	}

	@Test
	public void testPostSyncFromSalesforceRejectsQueryJobsThatAreNotComplete()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.when(
			_salesforceSyncService.getSalesforceRecordComparisons(
				_EXTERNAL_REFERENCE_CODE, List.of(_QUERY_JOB_IDS))
		).thenReturn(
			null
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.postSyncFromSalesforce(
					null, _EXTERNAL_REFERENCE_CODE, _QUERY_JOB_IDS_JSON));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verify(
			_salesforceSyncService, Mockito.never()
		).syncSalesforceRecordComparisons(
			Mockito.any()
		);
	}

	@Test
	public void testPostSyncFromSalesforceReturnsTheCountForAdministrator()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		List<SalesforceRecordComparison> salesforceRecordComparisons =
			List.of();

		Mockito.when(
			_salesforceSyncService.getSalesforceRecordComparisons(
				_EXTERNAL_REFERENCE_CODE, List.of(_QUERY_JOB_IDS))
		).thenReturn(
			salesforceRecordComparisons
		);

		Mockito.when(
			_salesforceSyncService.syncSalesforceRecordComparisons(
				salesforceRecordComparisons)
		).thenReturn(
			2
		);

		ResponseEntity<String> responseEntity =
			accountsRestController.postSyncFromSalesforce(
				null, _EXTERNAL_REFERENCE_CODE, _QUERY_JOB_IDS_JSON);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Assertions.assertEquals(
			2,
			new JSONObject(
				responseEntity.getBody()
			).getInt(
				"count"
			));
	}

	@Test
	public void testPostSyncToJSMRejectsUserWithoutSyncPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			PrincipalException.class
		).when(
			_accountPermission
		).checkSyncToJSM(
			Mockito.any()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.postSyncToJSM(
				null, _EXTERNAL_REFERENCE_CODE));

		Mockito.verify(
			_accountSynchronizer, Mockito.never()
		).syncAccount(
			Mockito.any()
		);
	}

	@Test
	public void testPostSyncToJSMSyncsAccountForUserWithSyncPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			account
		);

		ResponseEntity<Void> responseEntity =
			accountsRestController.postSyncToJSM(
				null, _EXTERNAL_REFERENCE_CODE);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_accountPermission
		).checkSyncToJSM(
			Mockito.any()
		);

		Mockito.verify(
			_accountSynchronizer
		).syncAccount(
			account
		);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesAcceptsLiferayDomain()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		_mockAccountRole(_ACCOUNT_ROLE_ID, "Account Buyer");

		Mockito.when(
			_userAccountService.addUserAccount(
				_EMAIL_ADDRESS_LIFERAY_DOMAIN, "Doe", "Jane")
		).thenReturn(
			_createUserAccount()
		);

		accountsRestController.postUserAccountsByEmailAddressAccountRoles(
			null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS_LIFERAY_DOMAIN,
			_createBodyJSON(_ACCOUNT_ROLE_ID, "Jane", "Doe"));

		Mockito.verify(
			_userAccountService
		).addUserAccount(
			_EMAIL_ADDRESS_LIFERAY_DOMAIN, "Doe", "Jane"
		);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesAddsMemberWithoutRoles()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _mockAccount();

		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(_EMAIL_ADDRESS)
		).thenReturn(
			_createUserAccount()
		);

		Mockito.when(
			_userAssignmentService.assignAccount(account, _USER_ID)
		).thenReturn(
			true
		);

		accountsRestController.postUserAccountsByEmailAddressAccountRoles(
			null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "{}");

		Mockito.verify(
			_userAssignmentService, Mockito.never()
		).assignAccountRole(
			Mockito.any(), Mockito.any(), Mockito.anyLong()
		);

		Mockito.verify(
			_provisioningEmailService
		).sendAssignedWelcomeEmail(
			account, _USER_ID
		);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesAddsNewUser()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _mockAccount();

		AccountRole accountRole = _mockAccountRole(
			_ACCOUNT_ROLE_ID, "Account Buyer");

		Mockito.when(
			_userAccountService.addUserAccount(_EMAIL_ADDRESS, "Doe", "Jane")
		).thenReturn(
			_createUserAccount()
		);

		Mockito.when(
			_userAssignmentService.assignAccount(account, _USER_ID)
		).thenReturn(
			true
		);

		accountsRestController.postUserAccountsByEmailAddressAccountRoles(
			null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS,
			_createBodyJSON(_ACCOUNT_ROLE_ID, "Jane", "Doe"));

		InOrder inOrder = Mockito.inOrder(
			_adminPermission, _provisioningEmailService, _userAccountService,
			_userAssignmentService);

		inOrder.verify(
			_adminPermission
		).check(
			null
		);

		inOrder.verify(
			_userAccountService
		).addUserAccount(
			_EMAIL_ADDRESS, "Doe", "Jane"
		);

		inOrder.verify(
			_userAssignmentService
		).assignAccount(
			account, _USER_ID
		);

		inOrder.verify(
			_userAssignmentService
		).assignAccountRole(
			account, accountRole, _USER_ID
		);

		inOrder.verify(
			_provisioningEmailService
		).sendAssignedWelcomeEmail(
			account, _USER_ID
		);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesChecksAdminPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			null
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() ->
				accountsRestController.
					postUserAccountsByEmailAddressAccountRoles(
						null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS, "{}"));

		Mockito.verifyNoInteractions(_accountService, _userAssignmentService);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesRejectsAssignedRole()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();
		_mockAccountRole(_ACCOUNT_ROLE_ID, "Account Member");

		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(_EMAIL_ADDRESS)
		).thenReturn(
			_createUserAccount(_ACCOUNT_ID, "Account Member")
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() ->
					accountsRestController.
						postUserAccountsByEmailAddressAccountRoles(
							null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS,
							_createBodyJSON(_ACCOUNT_ROLE_ID, null, null)));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesRejectsMalformedBody()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		Assertions.assertThrows(
			JSONException.class,
			() ->
				accountsRestController.
					postUserAccountsByEmailAddressAccountRoles(
						null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS,
						"not json"));

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesRejectsUnknownAccountRole()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() ->
					accountsRestController.
						postUserAccountsByEmailAddressAccountRoles(
							null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS,
							_createBodyJSON(_ACCOUNT_ROLE_ID, "Jane", "Doe")));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verify(
			_userAccountService, Mockito.never()
		).addUserAccount(
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesRequiresNamesForNewUser()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() ->
					accountsRestController.
						postUserAccountsByEmailAddressAccountRoles(
							null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS,
							"{}"));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verify(
			_userAccountService, Mockito.never()
		).addUserAccount(
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testPostUserAccountsByEmailAddressAccountRolesSkipsEmailForMember()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _mockAccount();

		AccountRole accountRole = _mockAccountRole(
			_ACCOUNT_ROLE_ID, "Account Buyer");

		Mockito.when(
			_userAccountService.fetchUserAccountByEmailAddress(_EMAIL_ADDRESS)
		).thenReturn(
			_createUserAccount(_ACCOUNT_ID, "Account Member")
		);

		accountsRestController.postUserAccountsByEmailAddressAccountRoles(
			null, _EXTERNAL_REFERENCE_CODE, _EMAIL_ADDRESS,
			_createBodyJSON(_ACCOUNT_ROLE_ID, null, null));

		Mockito.verify(
			_userAssignmentService
		).assignAccountRole(
			account, accountRole, _USER_ID
		);

		Mockito.verifyNoInteractions(_provisioningEmailService);
	}

	@Test
	public void testPutUserAccountsAccountRolesChecksAssignMembersPermission()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_denyAssignMembersPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> accountsRestController.putUserAccountsAccountRoles(
				null, _EXTERNAL_REFERENCE_CODE, _USER_ID,
				_createBodyJSON(_ACCOUNT_ROLE_ID, null, null)));

		Mockito.verifyNoInteractions(_accountService, _userAssignmentService);
	}

	@Test
	public void testPutUserAccountsAccountRolesRejectsLastAccountManager()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();
		_mockAccountRole(_ACCOUNT_ROLE_ID, "Account Buyer");
		_mockPartnerEntitlement();

		UserAccount userAccount = _createUserAccount(
			_ACCOUNT_ID, RoleConstants.NAME_PARTNER_ACCOUNT_ADMIN);

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			userAccount
		);

		Mockito.when(
			_userAccountService.getAccountUserAccounts(_ACCOUNT_ID)
		).thenReturn(
			List.of(userAccount, _createUserAccount(_ACCOUNT_ID, "Member"))
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.putUserAccountsAccountRoles(
					null, _EXTERNAL_REFERENCE_CODE, _USER_ID,
					_createBodyJSON(_ACCOUNT_ROLE_ID, null, null)));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testPutUserAccountsAccountRolesRejectsNonmember()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		_mockAccount();

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			_createUserAccount()
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> accountsRestController.putUserAccountsAccountRoles(
					null, _EXTERNAL_REFERENCE_CODE, _USER_ID,
					_createBodyJSON(_ACCOUNT_ROLE_ID, null, null)));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_userAssignmentService);
	}

	@Test
	public void testPutUserAccountsAccountRolesReplacesAccountRoles()
		throws Exception {

		AccountsRestController accountsRestController = _createController();

		Account account = _mockAccount();

		AccountRole addedAccountRole = _mockAccountRole(
			_ACCOUNT_ROLE_ID, "Account Buyer");
		AccountRole removedAccountRole = _mockAccountRole(
			_OTHER_ACCOUNT_ROLE_ID, "Support User");

		UserAccount userAccount = _createUserAccount(
			_ACCOUNT_ID, "Account Buyer");

		AccountBrief accountBrief = userAccount.getAccountBriefs()[0];

		RoleBrief keptRoleBrief = accountBrief.getRoleBriefs()[0];

		keptRoleBrief.setId(_ACCOUNT_ROLE_ID);

		RoleBrief removedRoleBrief = new RoleBrief();

		removedRoleBrief.setId(_OTHER_ACCOUNT_ROLE_ID);
		removedRoleBrief.setName("Support User");

		accountBrief.setRoleBriefs(
			new RoleBrief[] {keptRoleBrief, removedRoleBrief});

		Mockito.when(
			_userAccountService.getUserAccount(_USER_ID)
		).thenReturn(
			userAccount
		);

		accountsRestController.putUserAccountsAccountRoles(
			null, _EXTERNAL_REFERENCE_CODE, _USER_ID,
			_createBodyJSON(_ACCOUNT_ROLE_ID, null, null));

		InOrder inOrder = Mockito.inOrder(
			_accountPermission, _userAssignmentService);

		inOrder.verify(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null
		);

		inOrder.verify(
			_userAssignmentService
		).assignAccountRole(
			account, addedAccountRole, _USER_ID
		);

		inOrder.verify(
			_userAssignmentService
		).unassignAccountRole(
			account, removedAccountRole, _USER_ID
		);

		Mockito.verify(
			_userAssignmentService, Mockito.never()
		).unassignAccountRole(
			account, addedAccountRole, _USER_ID
		);
	}

	private Account _createAccount() {
		Account account = new Account();

		account.setExternalReferenceCode(_EXTERNAL_REFERENCE_CODE);
		account.setId(_ACCOUNT_ID);

		return account;
	}

	private AccountInvitation _createAccountInvitation() {
		return new AccountInvitation(
			new JSONObject(
			).put(
				"emailAddress", _EMAIL_ADDRESS
			).put(
				"familyName", "Doe"
			).put(
				"givenName", "Jane"
			).put(
				"id", _ACCOUNT_INVITATION_ID
			));
	}

	private AccountInvitation _createAccountInvitation(
		boolean accepted, String accountExternalReferenceCode,
		String projectExternalReferenceCode,
		String... roleExternalReferenceCodes) {

		return new AccountInvitation(
			new JSONObject(
			).put(
				"accepted", accepted
			).put(
				"accountExternalReferenceCode", accountExternalReferenceCode
			).put(
				"emailAddress", _EMAIL_ADDRESS
			).put(
				"familyName", "Doe"
			).put(
				"givenName", "Jane"
			).put(
				"id", _ACCOUNT_INVITATION_ID
			).put(
				"projectExternalReferenceCode", projectExternalReferenceCode
			).put(
				"roleExternalReferenceCodes",
				new JSONArray(
					List.of(roleExternalReferenceCodes)
				).toString()
			));
	}

	private AccountRole _createAccountRole(long id, String name) {
		AccountRole accountRole = new AccountRole();

		accountRole.setExternalReferenceCode("L_ACCOUNT_ADMINISTRATOR");
		accountRole.setId(id);
		accountRole.setName(name);

		return accountRole;
	}

	private String _createBodyJSON(
		long accountRoleId, String firstName, String lastName) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"accountRoleIds",
			new JSONArray(
			).put(
				accountRoleId
			)
		);

		if (firstName != null) {
			jsonObject.put("firstName", firstName);
		}

		if (lastName != null) {
			jsonObject.put("lastName", lastName);
		}

		return jsonObject.toString();
	}

	private AccountsRestController _createController() throws Exception {
		AccountsRestController accountsRestController =
			new AccountsRestController();

		Field field = OneBaseRestController.class.getDeclaredField(
			"_userAccountService");

		field.setAccessible(true);

		field.set(accountsRestController, _userAccountService);

		ReflectionTestUtils.setField(
			accountsRestController, "_accountAssetService",
			_accountAssetService);
		ReflectionTestUtils.setField(
			accountsRestController, "_accountInvitationEmailService",
			_accountInvitationEmailService);
		ReflectionTestUtils.setField(
			accountsRestController, "_accountInvitationService",
			_accountInvitationService);
		ReflectionTestUtils.setField(
			accountsRestController, "_accountPermission", _accountPermission);
		ReflectionTestUtils.setField(
			accountsRestController, "_accountRoleService", _accountRoleService);
		ReflectionTestUtils.setField(
			accountsRestController, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			accountsRestController, "_accountSupportInfoService",
			_accountSupportInfoService);
		ReflectionTestUtils.setField(
			accountsRestController, "_accountSynchronizer",
			_accountSynchronizer);
		ReflectionTestUtils.setField(
			accountsRestController, "_adminPermission", _adminPermission);
		ReflectionTestUtils.setField(
			accountsRestController, "_cloudNativeOktaService",
			_cloudNativeOktaService);
		ReflectionTestUtils.setField(
			accountsRestController, "_commerceOrderService",
			_commerceOrderService);
		ReflectionTestUtils.setField(
			accountsRestController, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			accountsRestController, "_commerceSkuService", _commerceSkuService);
		ReflectionTestUtils.setField(
			accountsRestController, "_contractService", _contractService);
		ReflectionTestUtils.setField(
			accountsRestController, "_entitlementDefinitionService",
			_entitlementDefinitionService);
		ReflectionTestUtils.setField(
			accountsRestController, "_entitlementService", _entitlementService);
		ReflectionTestUtils.setField(
			accountsRestController, "_licenseKeyCSVExporter",
			_licenseKeyCSVExporter);
		ReflectionTestUtils.setField(
			accountsRestController, "_licenseKeyPermission",
			_licenseKeyPermission);
		ReflectionTestUtils.setField(
			accountsRestController, "_licenseKeyService", _licenseKeyService);
		ReflectionTestUtils.setField(
			accountsRestController, "_projectPermission", _projectPermission);
		ReflectionTestUtils.setField(
			accountsRestController, "_projectService", _projectService);
		ReflectionTestUtils.setField(
			accountsRestController, "_provisioningEmailService",
			_provisioningEmailService);
		ReflectionTestUtils.setField(
			accountsRestController, "_salesforceSyncService",
			_salesforceSyncService);
		ReflectionTestUtils.setField(
			accountsRestController, "_ticketWizardEnabled", true);
		ReflectionTestUtils.setField(
			accountsRestController, "_userAccountService", _userAccountService);
		ReflectionTestUtils.setField(
			accountsRestController, "_userAssignmentService",
			_userAssignmentService);

		return accountsRestController;
	}

	private String _createInvitationBodyJSON(
		String... roleExternalReferenceCodes) {

		return new JSONObject(
		).put(
			"emailAddress", _EMAIL_ADDRESS
		).put(
			"familyName", "Doe"
		).put(
			"givenName", "Jane"
		).put(
			"roleExternalReferenceCodes",
			new JSONArray(List.of(roleExternalReferenceCodes))
		).toString();
	}

	private UserAccount _createInviterUserAccount() {
		UserAccount userAccount = new UserAccount();

		userAccount.setName("Inviter Name");

		return userAccount;
	}

	private Product _createProduct() {
		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey("project-item-type");
		productSpecification.setValue(Map.of("en_US", "product"));

		Sku sku = new Sku();

		sku.setExternalReferenceCode(_SKU_EXTERNAL_REFERENCE_CODE);
		sku.setPublished(false);
		sku.setSku(_SKU_EXTERNAL_REFERENCE_CODE);

		Product product = new Product();

		product.setExternalReferenceCode(
			"salesforce-product-liferay-cloud-native");
		product.setId(_PRODUCT_ID - 1);
		product.setName(
			Map.of(
				"en_US", "Liferay Cloud Native", "es_ES",
				"Liferay Cloud Native (es)"));
		product.setProductId(_PRODUCT_ID);
		product.setProductSpecifications(
			new ProductSpecification[] {productSpecification});
		product.setProductStatus(2);
		product.setSkus(new Sku[] {sku});

		return product;
	}

	private Project _createProject(String accountExternalReferenceCode) {
		return new Project(
			new JSONObject(
			).put(
				"externalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"name", "Project One"
			).put(
				"r_accountEntryToProject_accountEntryERC",
				accountExternalReferenceCode
			));
	}

	private String _createProjectInvitationBodyJSON() {
		return new JSONObject(
		).put(
			"emailAddress", _EMAIL_ADDRESS
		).put(
			"familyName", "Doe"
		).put(
			"givenName", "Jane"
		).put(
			"projectExternalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
		).put(
			"projectRoleExternalReferenceCode", _PROJECT_ROLE_ERC
		).put(
			"roleExternalReferenceCodes", new JSONArray()
		).toString();
	}

	private UserAccount _createUserAccount() {
		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress(_EMAIL_ADDRESS);
		userAccount.setId(_USER_ID);

		return userAccount;
	}

	private UserAccount _createUserAccount(long accountId, String roleName) {
		UserAccount userAccount = _createUserAccount();

		AccountBrief accountBrief = new AccountBrief();

		accountBrief.setId(accountId);

		RoleBrief roleBrief = new RoleBrief();

		roleBrief.setName(roleName);

		accountBrief.setRoleBriefs(new RoleBrief[] {roleBrief});

		userAccount.setAccountBriefs(new AccountBrief[] {accountBrief});

		return userAccount;
	}

	private void _denyAssignMembersPermission() throws Exception {
		Mockito.doThrow(
			new PrincipalException()
		).when(
			_accountPermission
		).check(
			_EXTERNAL_REFERENCE_CODE, ActionKeys.ASSIGN_MEMBERS, null
		);
	}

	private Account _mockAccount() throws Exception {
		Account account = _createAccount();

		Mockito.when(
			_accountService.getAccount(_EXTERNAL_REFERENCE_CODE, null)
		).thenReturn(
			account
		);

		return account;
	}

	private AccountRole _mockAccountRole(long id, String name)
		throws Exception {

		AccountRole accountRole = _createAccountRole(id, name);

		Mockito.when(
			_accountRoleService.fetchAccountRole(id)
		).thenReturn(
			accountRole
		);

		return accountRole;
	}

	private void _mockPartnerEntitlement() throws Exception {
		Mockito.when(
			_entitlementService.hasEntitlement(
				_ACCOUNT_ID, EntitlementConstants.NAME_PARTNER)
		).thenReturn(
			true
		);
	}

	private static final long _ACCOUNT_ID = 11111;

	private static final long _ACCOUNT_INVITATION_ID = 44444;

	private static final long _ACCOUNT_ROLE_ID = 33333;

	private static final long _CONTRACT_ID = 66666;

	private static final String _EMAIL_ADDRESS = "jane@example.com";

	private static final String _EMAIL_ADDRESS_LIFERAY_DOMAIN =
		"jane@liferay.com";

	private static final long _ENTITLED_PRODUCT_ID = 55556;

	private static final String _EXTERNAL_REFERENCE_CODE = "ACC-1";

	private static final String _MISSING_SKU_EXTERNAL_REFERENCE_CODE =
		"01tVO00000QYrl7YAD";

	private static final String _ORDERED_SKU_EXTERNAL_REFERENCE_CODE =
		"01tVO00000QYrl3YAD";

	private static final long _OTHER_ACCOUNT_ROLE_ID = 33334;

	private static final long _POSTAL_ADDRESS_ID = 77L;

	private static final long _PRODUCT_ID = 55555;

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PRJCT-1";

	private static final String _PROJECT_ROLE_ERC = "C_PROJECT_ADMIN";

	private static final String[] _QUERY_JOB_IDS = {"750A", "750B", "750C"};

	private static final String _QUERY_JOB_IDS_JSON =
		"{\"queryJobIds\": [\"750A\", \"750B\", \"750C\"]}";

	private static final String _SKU_EXTERNAL_REFERENCE_CODE =
		"01tVO00000QYrl1YAD";

	private static final long _USER_ID = 22222;

	private final AccountAssetService _accountAssetService = Mockito.mock(
		AccountAssetService.class);
	private final AccountInvitationEmailService _accountInvitationEmailService =
		Mockito.mock(AccountInvitationEmailService.class);
	private final AccountInvitationService _accountInvitationService =
		Mockito.mock(AccountInvitationService.class);
	private final AccountPermission _accountPermission = Mockito.mock(
		AccountPermission.class);
	private final AccountRoleService _accountRoleService = Mockito.mock(
		AccountRoleService.class);
	private final AccountService _accountService = Mockito.mock(
		AccountService.class);
	private final AccountSupportInfoService _accountSupportInfoService =
		Mockito.mock(AccountSupportInfoService.class);
	private final AccountSynchronizer _accountSynchronizer = Mockito.mock(
		AccountSynchronizer.class);
	private final AdminPermission _adminPermission = Mockito.mock(
		AdminPermission.class);
	private final CloudNativeOktaService _cloudNativeOktaService = Mockito.mock(
		CloudNativeOktaService.class);
	private final CommerceOrderService _commerceOrderService = Mockito.mock(
		CommerceOrderService.class);
	private final CommerceProductService _commerceProductService = Mockito.mock(
		CommerceProductService.class);
	private final CommerceSkuService _commerceSkuService = Mockito.mock(
		CommerceSkuService.class);
	private final ContractService _contractService = Mockito.mock(
		ContractService.class);
	private final EntitlementDefinitionService _entitlementDefinitionService =
		Mockito.mock(EntitlementDefinitionService.class);
	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);
	private final LicenseKeyCSVExporter _licenseKeyCSVExporter = Mockito.mock(
		LicenseKeyCSVExporter.class);
	private final LicenseKeyPermission _licenseKeyPermission = Mockito.mock(
		LicenseKeyPermission.class);
	private final LicenseKeyService _licenseKeyService = Mockito.mock(
		LicenseKeyService.class);
	private final ProjectPermission _projectPermission = Mockito.mock(
		ProjectPermission.class);
	private final ProjectService _projectService = Mockito.mock(
		ProjectService.class);
	private final ProvisioningEmailService _provisioningEmailService =
		Mockito.mock(ProvisioningEmailService.class);
	private final SalesforceSyncService _salesforceSyncService = Mockito.mock(
		SalesforceSyncService.class);
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);
	private final UserAssignmentService _userAssignmentService = Mockito.mock(
		UserAssignmentService.class);

}