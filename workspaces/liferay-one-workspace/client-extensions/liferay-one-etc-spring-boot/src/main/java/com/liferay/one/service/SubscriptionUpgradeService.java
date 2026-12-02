/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Project;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.subscription.upgrade.AIHubStudioSubscriptionUpgradeChecker;
import com.liferay.one.subscription.upgrade.CMPSubscriptionUpgradeChecker;
import com.liferay.one.subscription.upgrade.SubscriptionUpgradeChecker;
import com.liferay.one.subscription.upgrade.SubscriptionUpgradeCheckerHelper;
import com.liferay.one.util.SubscriptionUpgradePriceUtil;
import com.liferay.petra.string.StringBundler;

import java.math.BigDecimal;

import java.time.LocalDate;
import java.time.ZoneOffset;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Felipe Veloso
 */
@Component
public class SubscriptionUpgradeService {

	public SubscriptionUpgradePrice getSubscriptionUpgradePrice(
			String key, String projectExternalReferenceCode,
			UserAccount userAccount)
		throws Exception {

		Project project = _projectService.getProject(
			projectExternalReferenceCode);

		SubscriptionUpgrade subscriptionUpgrade = _fetchSubscriptionUpgrade(
			key, project, userAccount);

		if (subscriptionUpgrade == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		OrderItem orderItem = _subscriptionUpgradeCheckerHelper.fetchOrderItem(
			subscriptionUpgrade.getBaseEntitlement());

		Order order = _subscriptionUpgradeCheckerHelper.fetchOrder(orderItem);

		if (order == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		BigDecimal targetPrice = _commerceSkuService.fetchPrice(
			project.getAccountId(), order.getCurrencyCode(),
			subscriptionUpgrade.getTargetProductId(),
			subscriptionUpgrade.getTargetSkuExternalReferenceCode());

		if ((targetPrice == null) || (targetPrice.signum() <= 0)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to get the price of SKU ",
						subscriptionUpgrade.getTargetSkuExternalReferenceCode(),
						" in currency ", order.getCurrencyCode(),
						" for project ", projectExternalReferenceCode));
			}

			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		LocalDate startLocalDate = LocalDate.now(ZoneOffset.UTC);

		if (Objects.equals(key, AIHubStudioSubscriptionUpgradeChecker.KEY)) {
			if (orderItem.getUnitPrice() == null) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to get the unit price of order item ",
							orderItem.getId(), " for project ",
							projectExternalReferenceCode));
				}

				throw new ResponseStatusException(HttpStatus.NOT_FOUND);
			}

			return SubscriptionUpgradePriceUtil.
				getAIHubSubscriptionUpgradePrice(
					subscriptionUpgrade.getContractEndDateInstant(),
					order.getCurrencyCode(), orderItem.getUnitPrice(), key,
					startLocalDate, targetPrice);
		}

		if (Objects.equals(key, CMPSubscriptionUpgradeChecker.KEY)) {
			return SubscriptionUpgradePriceUtil.getCMPSubscriptionUpgradePrice(
				subscriptionUpgrade.getContractEndDateInstant(),
				order.getCurrencyCode(), key, startLocalDate, targetPrice);
		}

		if (_log.isWarnEnabled()) {
			_log.warn("Unable to price subscription upgrade " + key);
		}

		throw new ResponseStatusException(HttpStatus.NOT_FOUND);
	}

	public List<SubscriptionUpgrade> getSubscriptionUpgrades(
			String projectExternalReferenceCode, UserAccount userAccount)
		throws Exception {

		if (!_hasSubscriptionUpgradeRole(
				_projectService.getProject(projectExternalReferenceCode),
				userAccount)) {

			return Collections.emptyList();
		}

		List<Entitlement> unexpiredEntitlements =
			_entitlementService.getUnexpiredEntitlements(
				projectExternalReferenceCode);

		List<SubscriptionUpgrade> subscriptionUpgrades = new ArrayList<>();

		for (SubscriptionUpgradeChecker subscriptionUpgradeChecker :
				_subscriptionUpgradeCheckers) {

			try {
				SubscriptionUpgrade subscriptionUpgrade =
					subscriptionUpgradeChecker.check(unexpiredEntitlements);

				if (subscriptionUpgrade != null) {
					subscriptionUpgrades.add(subscriptionUpgrade);
				}
			}
			catch (Exception exception) {
				_log.error(
					StringBundler.concat(
						"Unable to check upgrade ",
						subscriptionUpgradeChecker.getKey(), " for project ",
						projectExternalReferenceCode),
					exception);
			}
		}

		return subscriptionUpgrades;
	}

	private SubscriptionUpgrade _fetchSubscriptionUpgrade(
			String key, Project project, UserAccount userAccount)
		throws Exception {

		if (!_hasSubscriptionUpgradeRole(project, userAccount)) {
			return null;
		}

		for (SubscriptionUpgradeChecker subscriptionUpgradeChecker :
				_subscriptionUpgradeCheckers) {

			if (Objects.equals(subscriptionUpgradeChecker.getKey(), key)) {
				return subscriptionUpgradeChecker.check(
					_entitlementService.getUnexpiredEntitlements(
						project.getExternalReferenceCode()));
			}
		}

		return null;
	}

	private boolean _hasSubscriptionUpgradeRole(
			Project project, UserAccount userAccount)
		throws Exception {

		for (String roleName : _roleNames) {
			if (_accountPermission.containsAccountRole(
					project.getAccountExternalReferenceCode(), roleName,
					userAccount)) {

				return true;
			}
		}

		ProjectMembership projectMembership =
			_projectMembershipService.fetchProjectMembership(
				project.getExternalReferenceCode(),
				RoleConstants.ERC_PROJECT_ADMIN, userAccount.getId());

		if (projectMembership != null) {
			return true;
		}

		return false;
	}

	private static final Log _log = LogFactory.getLog(
		SubscriptionUpgradeService.class);

	private static final List<String> _roleNames = List.of(
		RoleConstants.NAME_ACCOUNT_ADMINISTRATOR,
		RoleConstants.NAME_ACCOUNT_BUYER);

	@Autowired
	private AccountPermission _accountPermission;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private ProjectMembershipService _projectMembershipService;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private SubscriptionUpgradeCheckerHelper _subscriptionUpgradeCheckerHelper;

	@Autowired
	private List<SubscriptionUpgradeChecker> _subscriptionUpgradeCheckers;

}