/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.SubscriptionUpgradeException;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Project;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.subscription.upgrade.AIHubStudioSubscriptionUpgradeChecker;
import com.liferay.one.subscription.upgrade.CMPSubscriptionUpgradeChecker;
import com.liferay.one.subscription.upgrade.SubscriptionUpgradeChecker;
import com.liferay.one.subscription.upgrade.SubscriptionUpgradeCheckerTestUtil;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Felipe Veloso
 */
@DisplayName("[SVC-SUBSCRIPTIONUPGRADESERVICE] SubscriptionUpgradeService")
public class SubscriptionUpgradeServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		ReflectionTestUtils.setField(
			_subscriptionUpgradeService, "_accountPermission",
			_accountPermission);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeService, "_commerceSkuService",
			_commerceSkuService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeService, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeService, "_projectMembershipService",
			_projectMembershipService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeService, "_projectService", _projectService);
		ReflectionTestUtils.setField(
			_subscriptionUpgradeService, "_subscriptionUpgradeCheckers",
			List.of(
				_subscriptionUpgradeChecker1, _subscriptionUpgradeChecker2));

		_userAccount.setId(_USER_ID);

		Mockito.when(
			_projectService.getProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_project
		);

		Mockito.when(
			_entitlementService.getUnexpiredEntitlements(
				_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_entitlements
		);

		Mockito.when(
			_subscriptionUpgradeChecker1.check(_entitlements)
		).thenReturn(
			_subscriptionUpgrade1
		);

		Mockito.when(
			_subscriptionUpgradeChecker2.check(_entitlements)
		).thenReturn(
			_subscriptionUpgrade2
		);
	}

	@Test
	public void testGetSubscriptionUpgrade() throws Exception {
		_setUpSubscriptionUpgradePrice();

		Assertions.assertSame(
			_subscriptionUpgrade2,
			_subscriptionUpgradeService.getSubscriptionUpgrade(
				_subscriptionUpgradeChecker2.getKey(), _project, _userAccount));
	}

	@Test
	public void testGetSubscriptionUpgradePrice() throws Exception {
		_setUpSubscriptionUpgradePrice();

		Assertions.assertSame(
			_subscriptionUpgradePrice,
			_getSubscriptionUpgradePrice(
				AIHubStudioSubscriptionUpgradeChecker.KEY));

		Mockito.verify(
			_subscriptionUpgradeChecker2, Mockito.never()
		).check(
			_entitlements
		);
	}

	@Test
	public void testGetSubscriptionUpgradePriceOfACheckedUpgrade()
		throws Exception {

		_setUpSubscriptionUpgradePrice();

		LocalDate localDate = LocalDate.of(2026, 12, 3);

		Assertions.assertSame(
			_subscriptionUpgradePrice,
			_subscriptionUpgradeService.getSubscriptionUpgradePrice(
				localDate, _project, _subscriptionUpgrade1));

		Mockito.verify(
			_subscriptionUpgradeChecker1
		).getSubscriptionUpgradePrice(
			ArgumentMatchers.eq(new BigDecimal("500")),
			ArgumentMatchers.eq(localDate),
			ArgumentMatchers.same(_subscriptionUpgrade1),
			ArgumentMatchers.eq(new BigDecimal("1380"))
		);

		Mockito.verifyNoInteractions(
			_accountPermission, _entitlementService, _projectMembershipService,
			_projectService);
	}

	@Test
	public void testGetSubscriptionUpgradePriceWithUnknownKey()
		throws Exception {

		_setUpSubscriptionUpgradePrice();

		_assertNotFound("unknown");

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testGetSubscriptionUpgradePriceWithoutCheckerPrice()
		throws Exception {

		_setUpSubscriptionUpgradePrice();

		Mockito.when(
			_subscriptionUpgradeChecker1.getSubscriptionUpgradePrice(
				ArgumentMatchers.eq(new BigDecimal("500")),
				ArgumentMatchers.any(LocalDate.class),
				ArgumentMatchers.same(_subscriptionUpgrade1),
				ArgumentMatchers.eq(new BigDecimal("1380")))
		).thenReturn(
			null
		);

		_assertNotFound(AIHubStudioSubscriptionUpgradeChecker.KEY);
	}

	@Test
	public void testGetSubscriptionUpgradePriceWithoutRole() throws Exception {
		_setUpAccountRole(RoleConstants.NAME_ACCOUNT_MEMBER);

		_assertNotFound(AIHubStudioSubscriptionUpgradeChecker.KEY);

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testGetSubscriptionUpgradePriceWithoutSubscriptionUpgrade()
		throws Exception {

		_setUpSubscriptionUpgradePrice();

		Mockito.when(
			_subscriptionUpgradeChecker1.check(_entitlements)
		).thenReturn(
			null
		);

		_assertNotFound(AIHubStudioSubscriptionUpgradeChecker.KEY);
	}

	@Test
	public void testGetSubscriptionUpgradePriceWithoutTargetPrice()
		throws Exception {

		_setUpSubscriptionUpgradePrice();

		Mockito.when(
			_commerceSkuService.getPrices(_ACCOUNT_ID, "EUR", 100)
		).thenReturn(
			Map.of("SKU_ACTIVATE", new BigDecimal("500"))
		);

		_assertNotFound(AIHubStudioSubscriptionUpgradeChecker.KEY);
	}

	@Test
	public void testGetSubscriptionUpgradePriceWithoutTargetPriceAmount()
		throws Exception {

		_setUpSubscriptionUpgradePrice();

		Mockito.when(
			_commerceSkuService.getPrices(_ACCOUNT_ID, "EUR", 100)
		).thenReturn(
			Map.of(
				"SKU_ACTIVATE", new BigDecimal("500"), "SKU_STUDIO",
				BigDecimal.ZERO)
		);

		_assertNotFound(AIHubStudioSubscriptionUpgradeChecker.KEY);
	}

	@Test
	public void testGetSubscriptionUpgradeRefusesAUserWithoutRole()
		throws Exception {

		_setUpAccountRole(RoleConstants.NAME_ACCOUNT_MEMBER);

		PrincipalException principalException = Assertions.assertThrows(
			PrincipalException.class,
			() -> _subscriptionUpgradeService.getSubscriptionUpgrade(
				"liferay-platform-cmp", _project, _userAccount));

		String message = principalException.getMessage();

		Assertions.assertTrue(
			message.contains(
				"does not have a role to upgrade project " +
					_PROJECT_EXTERNAL_REFERENCE_CODE));

		Mockito.verifyNoInteractions(_entitlementService);
	}

	@Test
	public void testGetSubscriptionUpgradeRefusesAnUpgradeThatTheProjectCannotBuy()
		throws Exception {

		_setUpSubscriptionUpgradePrice();

		Mockito.when(
			_subscriptionUpgradeChecker2.check(_entitlements)
		).thenReturn(
			null
		);

		String key = _subscriptionUpgradeChecker2.getKey();

		Assertions.assertThrows(
			SubscriptionUpgradeException.class,
			() -> _subscriptionUpgradeService.getSubscriptionUpgrade(
				key, _project, _userAccount));
	}

	@Test
	public void testGetSubscriptionUpgrades() throws Exception {
		_setUpAccountRole(RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		Assertions.assertEquals(
			List.of(_subscriptionUpgrade1, _subscriptionUpgrade2),
			_getSubscriptionUpgrades());
	}

	@Test
	public void testGetSubscriptionUpgradesWithAccountBuyer() throws Exception {
		_setUpAccountRole(RoleConstants.NAME_ACCOUNT_BUYER);

		Assertions.assertEquals(2, _getSubscriptionUpgrades().size());
	}

	@Test
	public void testGetSubscriptionUpgradesWithCheckerException()
		throws Exception {

		_setUpAccountRole(RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		Mockito.when(
			_subscriptionUpgradeChecker1.check(_entitlements)
		).thenThrow(
			new Exception()
		);

		Assertions.assertEquals(
			List.of(_subscriptionUpgrade2), _getSubscriptionUpgrades());
	}

	@Test
	public void testGetSubscriptionUpgradesWithProjectAdmin() throws Exception {
		Mockito.when(
			_projectMembershipService.fetchProjectMembership(
				_PROJECT_EXTERNAL_REFERENCE_CODE,
				RoleConstants.ERC_PROJECT_ADMIN, _USER_ID)
		).thenReturn(
			new ProjectMembership(
				new JSONObject(
				).put(
					"roleExternalReferenceCode", RoleConstants.ERC_PROJECT_ADMIN
				))
		);

		Assertions.assertEquals(2, _getSubscriptionUpgrades().size());
	}

	@Test
	public void testGetSubscriptionUpgradesWithoutRole() throws Exception {
		Mockito.when(
			_accountPermission.containsAccountRole(
				ArgumentMatchers.eq("OTHER_ACCOUNT"),
				ArgumentMatchers.eq(RoleConstants.NAME_ACCOUNT_ADMINISTRATOR),
				ArgumentMatchers.same(_userAccount))
		).thenReturn(
			true
		);

		_setUpAccountRole(RoleConstants.NAME_ACCOUNT_MEMBER);

		Assertions.assertEquals(
			Collections.emptyList(), _getSubscriptionUpgrades());

		Mockito.verifyNoInteractions(_entitlementService);
	}

	private void _assertNotFound(String key) {
		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> _getSubscriptionUpgradePrice(key));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());
	}

	private SubscriptionUpgradePrice _getSubscriptionUpgradePrice(String key)
		throws Exception {

		return _subscriptionUpgradeService.getSubscriptionUpgradePrice(
			key, _PROJECT_EXTERNAL_REFERENCE_CODE, _userAccount);
	}

	private List<SubscriptionUpgrade> _getSubscriptionUpgrades()
		throws Exception {

		return _subscriptionUpgradeService.getSubscriptionUpgrades(
			_PROJECT_EXTERNAL_REFERENCE_CODE, _userAccount);
	}

	private void _setUpAccountRole(String roleName) {
		Mockito.when(
			_accountPermission.containsAccountRole(
				ArgumentMatchers.eq(_ACCOUNT_EXTERNAL_REFERENCE_CODE),
				ArgumentMatchers.eq(roleName),
				ArgumentMatchers.same(_userAccount))
		).thenReturn(
			true
		);
	}

	private void _setUpSubscriptionUpgradePrice() throws Exception {
		_setUpAccountRole(RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		Mockito.when(
			_subscriptionUpgradeChecker1.getKey()
		).thenReturn(
			AIHubStudioSubscriptionUpgradeChecker.KEY
		);

		Mockito.when(
			_subscriptionUpgradeChecker2.getKey()
		).thenReturn(
			CMPSubscriptionUpgradeChecker.KEY
		);

		_order.setCurrencyCode("EUR");

		Mockito.when(
			_commerceSkuService.getPrices(_ACCOUNT_ID, "EUR", 100)
		).thenReturn(
			Map.of(
				"SKU_ACTIVATE", new BigDecimal("500"), "SKU_STUDIO",
				new BigDecimal("1380"))
		);

		Mockito.when(
			_subscriptionUpgradeChecker1.getSubscriptionUpgradePrice(
				ArgumentMatchers.eq(new BigDecimal("500")),
				ArgumentMatchers.any(LocalDate.class),
				ArgumentMatchers.same(_subscriptionUpgrade1),
				ArgumentMatchers.eq(new BigDecimal("1380")))
		).thenReturn(
			_subscriptionUpgradePrice
		);
	}

	private static final String _ACCOUNT_EXTERNAL_REFERENCE_CODE = "ACCOUNT";

	private static final long _ACCOUNT_ID = 400;

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PROJECT";

	private static final long _USER_ID = 300;

	private final AccountPermission _accountPermission = Mockito.mock(
		AccountPermission.class);
	private final CommerceSkuService _commerceSkuService = Mockito.mock(
		CommerceSkuService.class);
	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);
	private final List<Entitlement> _entitlements = List.of();
	private final Order _order = new Order();
	private final OrderItem _orderItem = new OrderItem();
	private final Project _project = new Project(
		new JSONObject(
		).put(
			"externalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
		).put(
			"r_accountEntryToProject_accountEntryERC",
			_ACCOUNT_EXTERNAL_REFERENCE_CODE
		).put(
			"r_accountEntryToProject_accountEntryId", _ACCOUNT_ID
		));
	private final ProjectMembershipService _projectMembershipService =
		Mockito.mock(ProjectMembershipService.class);
	private final ProjectService _projectService = Mockito.mock(
		ProjectService.class);
	private final SubscriptionUpgrade _subscriptionUpgrade1 =
		new SubscriptionUpgrade(
			SubscriptionUpgradeCheckerTestUtil.createEntitlement(
				1, 1, "SKU_ACTIVATE"),
			_order, _orderItem,
			Instant.now(
			).plus(
				300, ChronoUnit.DAYS
			),
			"SKU_ACTIVATE", "ai-hub-studio", "AI Hub Studio", 100, "SKU_STUDIO",
			"ai-hub");
	private final SubscriptionUpgrade _subscriptionUpgrade2 =
		new SubscriptionUpgrade(
			null, null, null, Instant.now(), "SKU_LIFERAY_PLATFORM",
			"liferay-platform-cmp", "CMP", 200, "SKU_CMP", "cmp");
	private final SubscriptionUpgradeChecker _subscriptionUpgradeChecker1 =
		Mockito.mock(SubscriptionUpgradeChecker.class);
	private final SubscriptionUpgradeChecker _subscriptionUpgradeChecker2 =
		Mockito.mock(SubscriptionUpgradeChecker.class);
	private final SubscriptionUpgradePrice _subscriptionUpgradePrice =
		Mockito.mock(SubscriptionUpgradePrice.class);
	private final SubscriptionUpgradeService _subscriptionUpgradeService =
		new SubscriptionUpgradeService();
	private final UserAccount _userAccount = new UserAccount();

}