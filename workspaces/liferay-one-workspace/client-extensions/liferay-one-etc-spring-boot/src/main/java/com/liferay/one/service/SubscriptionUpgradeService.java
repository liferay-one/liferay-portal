/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.SubscriptionUpgradeException;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Project;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.subscription.upgrade.SubscriptionUpgradeChecker;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.security.auth.PrincipalException;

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

	/**
	 * Returns the upgrade with the given key that the project can buy. The
	 * purchase calls this before it creates an order, so a user without the
	 * role is refused and not answered as if the upgrade did not exist.
	 */
	public SubscriptionUpgrade getSubscriptionUpgrade(
			String key, Project project, UserAccount userAccount)
		throws Exception {

		String projectExternalReferenceCode =
			project.getExternalReferenceCode();

		if (!_hasSubscriptionUpgradeRole(project, userAccount)) {
			throw new PrincipalException(
				StringBundler.concat(
					"User ", userAccount.getId(),
					" does not have a role to upgrade project ",
					projectExternalReferenceCode));
		}

		SubscriptionUpgrade subscriptionUpgrade = null;
		SubscriptionUpgradeChecker subscriptionUpgradeChecker =
			_fetchSubscriptionUpgradeChecker(key);

		if (subscriptionUpgradeChecker != null) {
			subscriptionUpgrade = subscriptionUpgradeChecker.check(
				_entitlementService.getUnexpiredEntitlements(
					projectExternalReferenceCode));
		}

		if (subscriptionUpgrade == null) {
			throw new SubscriptionUpgradeException(
				StringBundler.concat(
					"Project ", projectExternalReferenceCode,
					" cannot buy the upgrade ", key));
		}

		return subscriptionUpgrade;
	}

	/**
	 * Returns the price of an upgrade that was already checked for the
	 * project, for the term that starts on the given date. The order of an
	 * upgrade calls this after it checked the role and found the upgrade, so
	 * neither is read again.
	 */
	public SubscriptionUpgradePrice getSubscriptionUpgradePrice(
			LocalDate localDate, Project project,
			SubscriptionUpgrade subscriptionUpgrade)
		throws Exception {

		SubscriptionUpgradeChecker subscriptionUpgradeChecker =
			_fetchSubscriptionUpgradeChecker(subscriptionUpgrade.getKey());

		if (subscriptionUpgradeChecker == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		return _getSubscriptionUpgradePrice(
			localDate, project, subscriptionUpgrade,
			subscriptionUpgradeChecker);
	}

	public SubscriptionUpgradePrice getSubscriptionUpgradePrice(
			String key, String projectExternalReferenceCode,
			UserAccount userAccount)
		throws Exception {

		Project project = _projectService.getProject(
			projectExternalReferenceCode);

		if (!_hasSubscriptionUpgradeRole(project, userAccount)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		SubscriptionUpgradeChecker subscriptionUpgradeChecker =
			_fetchSubscriptionUpgradeChecker(key);

		if (subscriptionUpgradeChecker == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		SubscriptionUpgrade subscriptionUpgrade =
			subscriptionUpgradeChecker.check(
				_entitlementService.getUnexpiredEntitlements(
					projectExternalReferenceCode));

		if (subscriptionUpgrade == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		return _getSubscriptionUpgradePrice(
			LocalDate.now(ZoneOffset.UTC), project, subscriptionUpgrade,
			subscriptionUpgradeChecker);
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

	private SubscriptionUpgradeChecker _fetchSubscriptionUpgradeChecker(
		String key) {

		for (SubscriptionUpgradeChecker subscriptionUpgradeChecker :
				_subscriptionUpgradeCheckers) {

			if (Objects.equals(subscriptionUpgradeChecker.getKey(), key)) {
				return subscriptionUpgradeChecker;
			}
		}

		return null;
	}

	private SubscriptionUpgradePrice _getSubscriptionUpgradePrice(
			LocalDate localDate, Project project,
			SubscriptionUpgrade subscriptionUpgrade,
			SubscriptionUpgradeChecker subscriptionUpgradeChecker)
		throws Exception {

		Order baseOrder = subscriptionUpgrade.getBaseOrder();

		BigDecimal targetPrice = _commerceSkuService.fetchPrice(
			project.getAccountId(), baseOrder.getCurrencyCode(),
			subscriptionUpgrade.getTargetProductId(),
			subscriptionUpgrade.getTargetSkuExternalReferenceCode());

		if ((targetPrice == null) || (targetPrice.signum() <= 0)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to get the price of SKU ",
						subscriptionUpgrade.getTargetSkuExternalReferenceCode(),
						" in currency ", baseOrder.getCurrencyCode(),
						" for project ", project.getExternalReferenceCode()));
			}

			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		SubscriptionUpgradePrice subscriptionUpgradePrice =
			subscriptionUpgradeChecker.getSubscriptionUpgradePrice(
				localDate, subscriptionUpgrade, targetPrice);

		if (subscriptionUpgradePrice == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		return subscriptionUpgradePrice;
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
	private List<SubscriptionUpgradeChecker> _subscriptionUpgradeCheckers;

}