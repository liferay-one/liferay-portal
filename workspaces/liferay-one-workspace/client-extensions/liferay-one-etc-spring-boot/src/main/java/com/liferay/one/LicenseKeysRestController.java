/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.ClassNameConstants;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.exception.LicenseKeyEntitlementException;
import com.liferay.one.exception.NoSuchLicenseKeyException;
import com.liferay.one.exception.ProjectNotFoundException;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.model.ActivationKey;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.LicenseKey;
import com.liferay.one.model.Project;
import com.liferay.one.model.SubscriptionEntry;
import com.liferay.one.permission.CommerceOrderPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.permission.LicenseKeyPermission;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.LicenseKeyGenerateFormService;
import com.liferay.one.service.LicenseKeyGenerationService;
import com.liferay.one.service.LicenseKeyService;
import com.liferay.one.service.ProductVersionService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.SubscriptionEntryService;
import com.liferay.one.util.KeyedLock;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Amos Fong
 */
@RequestMapping("/license-keys")
@RestController
public class LicenseKeysRestController extends OneBaseRestController {

	@DeleteMapping("/subscriptions")
	public void deleteSubscriptions(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam("licenseKeyIds") long[] licenseKeyIds)
		throws Exception {

		UserAccount userAccount = getMyUserAccount(jwt);

		for (long licenseKeyId : licenseKeyIds) {
			_subscriptionEntryService.deleteSubscriptionEntry(
				ClassNameConstants.LICENSE_KEY, licenseKeyId,
				userAccount.getId());
		}
	}

	@GetMapping("/developer-download")
	public ResponseEntity<String> getLicenseKeysDeveloperDownload(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(name = "bundleEntitlementIds", required = false) List
				<Long> bundleEntitlementIds,
			@RequestParam(defaultValue = "developer", name = "keyType") String
				keyType,
			@RequestParam("productName") String productName,
			@RequestParam("projectExternalReferenceCode") String
				projectExternalReferenceCode,
			@RequestParam(name = "version", required = false) String version)
		throws Exception {

		_projectPermission.check(
			ActionKeys.VIEW, jwt, projectExternalReferenceCode);

		Project project = _projectService.fetchProject(
			projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException(projectExternalReferenceCode);
		}

		String licenseXML =
			_licenseKeyGenerationService.generateDeveloperLicenseXML(
				(bundleEntitlementIds == null) ? Collections.emptyList() :
					bundleEntitlementIds,
				keyType, productName, project, version);

		String fileName = _licenseKeyExporter.getFileName(
			productName, version, keyType);

		return ResponseEntity.ok(
		).contentType(
			MediaType.TEXT_XML
		).header(
			HttpHeaders.CONTENT_DISPOSITION,
			"attachment; filename=\"" + fileName + "\""
		).body(
			licenseXML
		);
	}

	@GetMapping("/{licenseKeyId}/download")
	public ResponseEntity<String> getLicenseKeysDownload(
			@AuthenticationPrincipal Jwt jwt, @PathVariable long licenseKeyId)
		throws Exception {

		LicenseKey licenseKey = _licenseKeyService.getLicenseKey(
			jwt, licenseKeyId);

		_licenseKeyPermission.check(
			licenseKey.getAccountEntryId(), ActionKeys.VIEW, jwt);

		if (licenseKey.getLicenseVersion() < 2) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		String fileName = _licenseKeyExporter.getFileName(licenseKey);

		return ResponseEntity.ok(
		).contentType(
			MediaType.TEXT_XML
		).header(
			HttpHeaders.CONTENT_DISPOSITION,
			"attachment; filename=\"" + fileName + "\""
		).body(
			_licenseKeyExporter.toXML(licenseKey)
		);
	}

	@GetMapping("/download")
	public ResponseEntity<String> getLicenseKeysDownload(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam("licenseKeyIds") long[] licenseKeyIds)
		throws Exception {

		_checkLicenseKeyIds(licenseKeyIds);

		List<LicenseKey> licenseKeys = _getActiveLicenseKeys(
			jwt, licenseKeyIds);

		if (licenseKeys.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		String fileName = _licenseKeyExporter.getFileName(licenseKeys);

		return ResponseEntity.ok(
		).contentType(
			MediaType.TEXT_XML
		).header(
			HttpHeaders.CONTENT_DISPOSITION,
			"attachment; filename=\"" + fileName + "\""
		).body(
			_licenseKeyExporter.toXML(licenseKeys)
		);
	}

	@GetMapping("/subscriptions")
	public boolean getSubscriptions(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam("licenseKeyId") long licenseKeyId)
		throws Exception {

		LicenseKey licenseKey = _licenseKeyService.getLicenseKey(
			jwt, licenseKeyId);

		_licenseKeyPermission.check(
			licenseKey.getAccountEntryId(), ActionKeys.VIEW, jwt);

		UserAccount userAccount = getMyUserAccount(jwt);

		SubscriptionEntry subscriptionEntry =
			_subscriptionEntryService.fetchSubscriptionEntry(
				ClassNameConstants.LICENSE_KEY, licenseKeyId,
				userAccount.getId());

		if (subscriptionEntry != null) {
			return true;
		}

		return false;
	}

	@PatchMapping("/{licenseKeyId}/active")
	public void patchLicenseKeysActive(
			@AuthenticationPrincipal Jwt jwt, @PathVariable long licenseKeyId,
			@RequestBody String json)
		throws Exception {

		LicenseKey licenseKey = _licenseKeyService.getLicenseKey(
			jwt, licenseKeyId);

		// An activation key activates and deactivates its license keys as one
		// unit, so flipping one of them on its own would be undone the next
		// time its parent is flipped. Those go through the activation key.

		if (licenseKey.getActivationKeyId() > 0) {
			throw new LicenseKeyEntitlementException(
				"A license key under an activation key is activated or " +
					"deactivated through that activation key");
		}

		String projectExternalReferenceCode =
			licenseKey.getProjectExternalReferenceCode();

		if (Validator.isNull(projectExternalReferenceCode)) {
			_licenseKeyPermission.check(
				licenseKey.getAccountEntryId(), ActionKeys.UPDATE, jwt);
		}
		else {
			_environmentActivationPermission.checkSelfProvisioning(
				jwt,
				_environmentActivationPermission.checkLicenseKeyActivation(
					jwt, projectExternalReferenceCode));
		}

		JSONObject jsonObject = new JSONObject(json);

		_licenseKeyService.updateLicenseKeyActive(
			getRequiredBoolean(jsonObject, "active"), licenseKeyId);
	}

	@PostMapping("/type-free")
	public LicenseKey postLicenseKeysTypeFree(
			@AuthenticationPrincipal Jwt jwt, @RequestBody String json)
		throws Exception {

		JSONObject jsonObject = new JSONObject(json);

		long orderId = jsonObject.optLong("orderId");

		_commerceOrderPermission.check(orderId, jwt);

		Order order = _commerceOrderService.getCommerceOrder(orderId);

		if (ArrayUtil.isEmpty(order.getOrderItems())) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"Order " + orderId + " has no order items");
		}

		String domains = jsonObject.optString("domains");
		String owner = StringUtil.trim(jsonObject.optString("owner"));

		LicenseKey licenseKey = _licenseKeyService.fetchLicenseKeyTypeFree(
			domains, owner);

		if (licenseKey != null) {
			if (!Objects.equals(
					String.valueOf(orderId), licenseKey.getOrderId())) {

				throw _toLicenseKeyTypeFreeConflictException();
			}

			return licenseKey;
		}

		return _keyedLock.withLock(
			LicenseKeyGenerationService.getFreeLicenseKeyLockKey(
				order.getAccountId()),
			() -> _addLicenseKeyTypeFree(domains, order, owner));
	}

	@PostMapping("/type-free-domains-check")
	public void postLicenseKeysTypeFreeDomainsCheck(
			@AuthenticationPrincipal Jwt jwt, @RequestBody String json)
		throws Exception {

		JSONObject jsonObject = new JSONObject(json);

		String domains = jsonObject.optString("domains");

		LicenseKey licenseKey = _licenseKeyService.fetchLicenseKeyTypeFree(
			domains, StringUtil.trim(jsonObject.optString("owner")));

		if (licenseKey != null) {
			throw _toLicenseKeyTypeFreeConflictException();
		}

		String accountExternalReferenceCode = jsonObject.optString(
			"accountExternalReferenceCode");

		if (Validator.isNull(accountExternalReferenceCode)) {
			return;
		}

		Account account = _accountService.getAccount(
			accountExternalReferenceCode, jwt);

		LicenseKey activeLicenseKey =
			_licenseKeyService.fetchActiveLicenseKeyTypeFree(
				account.getId(), domains, 0);

		if (activeLicenseKey != null) {
			throw _toLicenseKeyTypeFreeConflictException();
		}
	}

	@PutMapping("/subscriptions")
	public void putSubscriptions(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam("licenseKeyIds") long[] licenseKeyIds)
		throws Exception {

		UserAccount userAccount = getMyUserAccount(jwt);

		for (long licenseKeyId : licenseKeyIds) {
			LicenseKey licenseKey = _licenseKeyService.getLicenseKey(
				jwt, licenseKeyId);

			_licenseKeyPermission.check(
				userAccount, licenseKey.getAccountEntryId(), ActionKeys.VIEW);
		}

		for (long licenseKeyId : licenseKeyIds) {
			_subscriptionEntryService.addSubscriptionEntry(
				ClassNameConstants.LICENSE_KEY, licenseKeyId,
				userAccount.getId());
		}
	}

	private LicenseKey _addLicenseKeyTypeFree(
			String domains, Order order, String owner)
		throws Exception {

		LicenseKey activeLicenseKey =
			_licenseKeyService.fetchActiveLicenseKeyTypeFree(
				order.getAccountId(), domains, 0);

		if (activeLicenseKey != null) {
			if (Objects.equals(
					String.valueOf(order.getId()),
					activeLicenseKey.getOrderId())) {

				return activeLicenseKey;
			}

			throw new LicenseKeyEntitlementException(
				"A free key is already active for this domain");
		}

		_completeOrder(order);

		_entitlementService.generateOrderEntitlements(order.getId());

		Entitlement entitlement = _fetchFreeEntitlement(order);

		if (entitlement == null) {
			throw new LicenseKeyEntitlementException(
				"Order " + order.getId() + " grants no free key");
		}

		ActivationKey activationKey =
			_licenseKeyGenerationService.generateActivationKey(
				_accountService.getAccount(order.getAccountId()),
				new LicenseKeyGenerationService.GenerateRequest(
					Collections.singletonList(entitlement.getEntitlementId()),
					null, domains, LicenseKeyGenerationConstants.FREE_TIER_NAME,
					LicenseConstants.TYPE_FREE, 0,
					String.valueOf(order.getId()), owner, null, null, null,
					Collections.emptyList(), null,
					entitlement.getEntitlementId(),
					_productVersionService.getFreeTierProductVersion(), false));

		List<LicenseKey> licenseKeys =
			_licenseKeyService.getLicenseKeysByActivationKeyId(
				activationKey.getActivationKeyId());

		return licenseKeys.get(0);
	}

	private void _checkAllFound(
			List<LicenseKey> licenseKeys, long[] licenseKeyIds)
		throws Exception {

		if (licenseKeys.size() < licenseKeyIds.length) {
			throw new NoSuchLicenseKeyException(
				"Unable to find every license key in " +
					Arrays.toString(licenseKeyIds));
		}
	}

	private void _checkLicenseKeyIds(long[] licenseKeyIds) {
		if (licenseKeyIds.length == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		if (licenseKeyIds.length > _MAX_LICENSE_KEY_IDS) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"No more than " + _MAX_LICENSE_KEY_IDS +
					" license keys may be requested at once");
		}
	}

	private void _completeOrder(Order order) throws Exception {
		Integer orderStatus = order.getOrderStatus();

		if ((orderStatus == null) ||
			(orderStatus != CommerceOrderConstants.ORDER_STATUS_COMPLETED)) {

			_commerceOrderService.completeOrder(
				order.getId(),
				CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED);
		}
	}

	private Entitlement _fetchFreeEntitlement(Order order) throws Exception {
		for (OrderItem orderItem : order.getOrderItems()) {
			for (Entitlement entitlement :
					_entitlementService.getEntitlements(orderItem.getId())) {

				if (Objects.equals(
						LicenseConstants.TYPE_FREE,
						LicenseKeyGenerateFormService.getLicenseKeyType(
							entitlement))) {

					return entitlement;
				}
			}
		}

		return null;
	}

	private List<LicenseKey> _getActiveLicenseKeys(
			Jwt jwt, long[] licenseKeyIds)
		throws Exception {

		List<LicenseKey> licenseKeys = new ArrayList<>();

		UserAccount userAccount = getMyUserAccount(jwt);

		for (LicenseKey licenseKey : _getLicenseKeys(jwt, licenseKeyIds)) {
			_licenseKeyPermission.check(
				userAccount, licenseKey.getAccountEntryId(), ActionKeys.VIEW);

			if (!licenseKey.isActive()) {
				continue;
			}

			licenseKeys.add(licenseKey);
		}

		return licenseKeys;
	}

	private List<LicenseKey> _getLicenseKeys(Jwt jwt, long[] licenseKeyIds)
		throws Exception {

		long[] distinctLicenseKeyIds = _toDistinctLicenseKeyIds(licenseKeyIds);

		List<LicenseKey> licenseKeys = _licenseKeyService.getLicenseKeysByIds(
			jwt, distinctLicenseKeyIds);

		_checkAllFound(licenseKeys, distinctLicenseKeyIds);

		return licenseKeys;
	}

	private long[] _toDistinctLicenseKeyIds(long[] licenseKeyIds) {
		Set<Long> distinctLicenseKeyIds = new LinkedHashSet<>();

		for (long licenseKeyId : licenseKeyIds) {
			distinctLicenseKeyIds.add(licenseKeyId);
		}

		long[] longs = new long[distinctLicenseKeyIds.size()];

		int i = 0;

		for (long licenseKeyId : distinctLicenseKeyIds) {
			longs[i++] = licenseKeyId;
		}

		return longs;
	}

	private ResponseStatusException _toLicenseKeyTypeFreeConflictException() {
		return new ResponseStatusException(
			HttpStatus.CONFLICT,
			"A license key was already provisioned for the owner with this " +
				"domain");
	}

	private static final int _MAX_LICENSE_KEY_IDS = 100;

	@Autowired
	private AccountService _accountService;

	@Autowired
	private CommerceOrderPermission _commerceOrderPermission;

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private EnvironmentActivationPermission _environmentActivationPermission;

	@Autowired
	private KeyedLock _keyedLock;

	@Autowired
	private LicenseKeyExporter _licenseKeyExporter;

	@Autowired
	private LicenseKeyGenerationService _licenseKeyGenerationService;

	@Autowired
	private LicenseKeyPermission _licenseKeyPermission;

	@Autowired
	private LicenseKeyService _licenseKeyService;

	@Autowired
	private ProductVersionService _productVersionService;

	@Autowired
	private ProjectPermission _projectPermission;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private SubscriptionEntryService _subscriptionEntryService;

}