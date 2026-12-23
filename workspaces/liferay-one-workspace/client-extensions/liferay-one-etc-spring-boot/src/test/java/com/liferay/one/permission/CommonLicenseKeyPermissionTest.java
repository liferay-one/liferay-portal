/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.permission;

import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.CommonLicenseKeyConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.CommonLicenseKeyEntitlementException;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.UserAccountService;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Allen Ziegenfus
 */
@DisplayName("[PERM-COMMONLICENSEKEYPERMISSION] CommonLicenseKeyPermission")
public class CommonLicenseKeyPermissionTest {

	@Test
	public void testCheckGrantsAccountWithLiferayCommerceEntitlement()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"liferay-commerce");

		commonLicenseKeyPermission.check(
			CommonLicenseKeyConstants.PRODUCT_FAMILY_COMMERCE, null);
	}

	@Test
	public void testCheckGrantsAccountWithLiferayEnterpriseSearchAndNonprodEntitlements()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"liferay-enterprise-search-non-prod",
				"liferay-enterprise-search");

		Assertions.assertNull(
			commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckGrantsAccountWithLiferayEnterpriseSearchEntitlement()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"liferay-enterprise-search");

		Assertions.assertNull(
			commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckGrantsAccountWithLiferayEnterpriseSearchNonprodEntitlementNonproductionOnly()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"liferay-enterprise-search-non-prod");

		Assertions.assertEquals(
			CommonLicenseKeyConstants.ENVIRONMENT_TYPE_NONPRODUCTION,
			commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckGrantsAccountWithLiferayEnterpriseSearchProductionEntitlement()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"C_ENT_DEF_ENTERPRISE_SEARCH_CLOUD");

		Assertions.assertNull(
			commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckGrantsAccountWithMatchingEntitlement()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"C_ENT_DEF_ENTERPRISE_SEARCH");

		commonLicenseKeyPermission.check(
			CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH, null);
	}

	@Test
	public void testCheckGrantsAdministrator() throws Exception {
		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(
					new String[] {RoleConstants.NAME_ADMINISTRATOR}));

		commonLicenseKeyPermission.check(
			CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH, null);

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getActiveEntitlementDefinitions(
			Mockito.<Collection<Long>>any()
		);
	}

	@Test
	public void testCheckGrantsProvisioningAdministrator() throws Exception {
		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(
					new String[] {
						RoleConstants.NAME_PROVISIONING_ADMINISTRATOR
					}));

		commonLicenseKeyPermission.check(
			CommonLicenseKeyConstants.PRODUCT_FAMILY_COMMERCE, null);
	}

	@Test
	public void testCheckGrantsProvisioningWorker() throws Exception {
		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(
					new String[] {RoleConstants.NAME_PROVISIONING_WORKER}));

		commonLicenseKeyPermission.check(
			CommonLicenseKeyConstants.PRODUCT_FAMILY_COMMERCE, null);
	}

	@Test
	public void testCheckThrowsForLiferayCommerceEntitlementOnEnterpriseSearch()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"liferay-commerce");

		Assertions.assertThrows(
			CommonLicenseKeyEntitlementException.class,
			() -> commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckThrowsForLiferayEnterpriseSearchNonprodEntitlementOnCommerce()
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"liferay-enterprise-search-non-prod");

		Assertions.assertThrows(
			CommonLicenseKeyEntitlementException.class,
			() -> commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_COMMERCE, null));
	}

	@Test
	public void testCheckThrowsForLiferayPaaSEntitlement() throws Exception {
		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID), "liferay-paas");

		Assertions.assertThrows(
			CommonLicenseKeyEntitlementException.class,
			() -> commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckThrowsForLiferayStaff() throws Exception {
		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(
					new String[] {RoleConstants.NAME_LIFERAY_STAFF},
					_ACCOUNT_ID));

		Assertions.assertThrows(
			CommonLicenseKeyEntitlementException.class,
			() -> commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckThrowsForMismatchedProductFamily() throws Exception {
		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"C_ENT_DEF_COMMERCE");

		Assertions.assertThrows(
			CommonLicenseKeyEntitlementException.class,
			() -> commonLicenseKeyPermission.check(
				CommonLicenseKeyConstants.PRODUCT_FAMILY_ENTERPRISE_SEARCH,
				null));
	}

	@Test
	public void testCheckThrowsForUnknownProductFamily() throws Exception {
		CommonLicenseKeyPermission commonLicenseKeyPermission =
			_createPermission(
				_createUserAccount(new String[0], _ACCOUNT_ID),
				"C_ENT_DEF_ENTERPRISE_SEARCH");

		Assertions.assertThrows(
			CommonLicenseKeyEntitlementException.class,
			() -> commonLicenseKeyPermission.check("bogus", null));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getActiveEntitlementDefinitions(
			Mockito.<Collection<Long>>any()
		);
	}

	private CommonLicenseKeyPermission _createPermission(
			UserAccount userAccount,
			String... activeEntitlementDefinitionExternalReferenceCodes)
		throws Exception {

		CommonLicenseKeyPermission commonLicenseKeyPermission =
			new CommonLicenseKeyPermission();

		List<EntitlementDefinition> entitlementDefinitions = new ArrayList<>();

		for (String externalReferenceCode :
				activeEntitlementDefinitionExternalReferenceCodes) {

			EntitlementDefinition entitlementDefinition = Mockito.mock(
				EntitlementDefinition.class);

			Mockito.when(
				entitlementDefinition.getExternalReferenceCode()
			).thenReturn(
				externalReferenceCode
			);

			Mockito.when(
				entitlementDefinition.getLicenseKeyType()
			).thenReturn(
				_licenseKeyTypes.get(externalReferenceCode)
			);

			entitlementDefinitions.add(entitlementDefinition);
		}

		Mockito.when(
			_entitlementService.getActiveEntitlementDefinitions(
				Mockito.<Collection<Long>>any())
		).thenReturn(
			entitlementDefinitions
		);

		UserAccountService userAccountService = Mockito.mock(
			UserAccountService.class);

		Mockito.when(
			userAccountService.getMyUserAccount(Mockito.any())
		).thenReturn(
			userAccount
		);

		ReflectionTestUtils.setField(
			commonLicenseKeyPermission, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			commonLicenseKeyPermission, "_userAccountService",
			userAccountService);

		return commonLicenseKeyPermission;
	}

	private UserAccount _createUserAccount(
		String[] roleNames, long... accountIds) {

		UserAccount userAccount = Mockito.mock(UserAccount.class);

		AccountBrief[] accountBriefs = new AccountBrief[accountIds.length];

		for (int i = 0; i < accountIds.length; i++) {
			AccountBrief accountBrief = Mockito.mock(AccountBrief.class);

			Mockito.when(
				accountBrief.getId()
			).thenReturn(
				accountIds[i]
			);

			accountBriefs[i] = accountBrief;
		}

		Mockito.when(
			userAccount.getAccountBriefs()
		).thenReturn(
			accountBriefs
		);

		RoleBrief[] roleBriefs = new RoleBrief[roleNames.length];

		for (int i = 0; i < roleNames.length; i++) {
			RoleBrief roleBrief = Mockito.mock(RoleBrief.class);

			Mockito.when(
				roleBrief.getName()
			).thenReturn(
				roleNames[i]
			);

			roleBriefs[i] = roleBrief;
		}

		Mockito.when(
			userAccount.getRoleBriefs()
		).thenReturn(
			roleBriefs
		);

		return userAccount;
	}

	private static final long _ACCOUNT_ID = 555L;

	private static final Map<String, String> _licenseKeyTypes =
		HashMapBuilder.put(
			"C_ENT_DEF_ENTERPRISE_SEARCH_CLOUD", "production"
		).put(
			"liferay-enterprise-search-non-prod", "non-production"
		).build();

	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);

}