/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.AccountRole;
import com.liferay.headless.admin.user.client.dto.v1_0.PostalAddress;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.jira.service.AccountAssetService;
import com.liferay.one.jira.synchronizer.AccountSynchronizer;
import com.liferay.one.license.LicenseKeyCSVExporter;
import com.liferay.one.model.AccountInvitation;
import com.liferay.one.model.AccountSupportInfo;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.EntitlementDefinition;
import com.liferay.one.model.LicenseKey;
import com.liferay.one.model.Project;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.LicenseKeyPermission;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.one.salesforce.model.SalesforceRecordComparison;
import com.liferay.one.service.CloudNativeOktaService;
import com.liferay.one.service.AccountInvitationEmailService;
import com.liferay.one.service.AccountInvitationService;
import com.liferay.one.service.AccountRoleService;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.AccountSupportInfoService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.ContractService;
import com.liferay.one.service.EntitlementDefinitionService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.LicenseKeyService;
import com.liferay.one.service.ProjectMembershipService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.ProvisioningEmailService;
import com.liferay.one.service.SalesforceSyncService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.service.UserAssignmentService;
import com.liferay.one.util.DeliveryProductUtil;
import com.liferay.one.util.FindUtil;
import com.liferay.one.util.TermCountUtil;
import com.liferay.one.util.UserAccountUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Validator;

import java.time.Instant;
import java.time.format.DateTimeFormatter;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Jenny Chen
 */
@RequestMapping("/accounts")
@RestController
public class AccountsRestController extends OneBaseRestController {

	@DeleteMapping("/{externalReferenceCode}/invitations/{accountInvitationId}")
	public void deleteInvitations(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("accountInvitationId") long accountInvitationId)
		throws Exception {

		AccountInvitation accountInvitation = _getPendingAccountInvitation(
			accountInvitationId, externalReferenceCode, jwt);

		_accountInvitationService.deleteAccountInvitation(
			accountInvitation.getAccountInvitationId());
	}

	@DeleteMapping("/{externalReferenceCode}/user-accounts/{userId}")
	public void deleteUserAccounts(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("userId") long userId)
		throws Exception {

		_accountPermission.check(
			externalReferenceCode, ActionKeys.ASSIGN_MEMBERS, jwt);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		UserAccount userAccount = _getAccountUserAccount(account, userId);

		_validateAccountManagerRemains(
			account, Collections.emptySet(), userAccount);

		_userAssignmentService.unassignAccount(account, userId);
	}

	@GetMapping("/{externalReferenceCode}/cloud-native/applications")
	public ResponseEntity<String> getCloudNativeApplications(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_accountPermission.check(externalReferenceCode, ActionKeys.VIEW, jwt);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		JSONArray jsonArray = new JSONArray();

		for (String applicationKey :
				_cloudNativeOktaService.getApplicationKeys(account)) {

			jsonArray.put(
				new JSONObject(
				).put(
					"accountRoleName",
					CloudNativeApplicationConstants.accountRoleNames.get(
						applicationKey)
				).put(
					"key", applicationKey
				));
		}

		return new ResponseEntity<>(jsonArray.toString(), HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/commerce-orders/order-dates")
	public Map<Long, String> getCommerceOrdersOrderDates(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_accountPermission.check(externalReferenceCode, ActionKeys.VIEW, jwt);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		return _commerceOrderService.getAccountOrderDates(account.getId());
	}

	@GetMapping("/{externalReferenceCode}/invitations")
	public ResponseEntity<String> getInvitations(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_accountPermission.check(externalReferenceCode, ActionKeys.VIEW, jwt);

		JSONArray jsonArray = new JSONArray();

		List<AccountInvitation> accountInvitations =
			_accountInvitationService.getPendingAccountInvitations(
				externalReferenceCode);

		for (AccountInvitation accountInvitation : accountInvitations) {
			jsonArray.put(_toJSONObject(accountInvitation));
		}

		return new ResponseEntity<>(jsonArray.toString(), HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/jira/assets")
	public ResponseEntity<String> getJiraAssets(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_adminPermission.check(jwt);

		JSONObject jsonObject = _accountAssetService.getJiraAssetsJSONObject(
			_accountService.getAccount(externalReferenceCode));

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/jira/object-key")
	public ResponseEntity<String> getJiraObjectKey(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_accountPermission.check(externalReferenceCode, ActionKeys.VIEW, jwt);

		return new ResponseEntity<>(
			_accountAssetService.getAccountObjectKey(externalReferenceCode),
			HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/license-keys")
	public List<LicenseKey> getLicenseKeys(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		_licenseKeyPermission.check(account.getId(), ActionKeys.VIEW, jwt);

		return _licenseKeyService.getLicenseKeysByAccountEntryId(
			account.getId());
	}

	@GetMapping("/{externalReferenceCode}/license-keys/export")
	public ResponseEntity<String> getLicenseKeysExport(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		_licenseKeyPermission.check(account.getId(), ActionKeys.VIEW, jwt);

		return getDownloadResponseEntity(
			_licenseKeyCSVExporter.toCSV(
				_licenseKeyService.getLicenseKeysByAccountEntryId(
					account.getId())),
			_licenseKeyCSVExporter.getFileName(), _CONTENT_TYPE_CSV);
	}

	@GetMapping("/{externalReferenceCode}/placed-orders")
	public ResponseEntity<String> getPlacedOrders(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestParam("channelId") long channelId,
			@RequestParam(
				required = false, value = "orderTypeExternalReferenceCode"
			)
			String orderTypeExternalReferenceCode,
			@RequestParam(defaultValue = "1", value = "page") int page,
			@RequestParam(defaultValue = "20", value = "pageSize") int pageSize,
			@RequestParam(required = false, value = "restrictFields") String
				restrictFields)
		throws Exception {

		if ((orderTypeExternalReferenceCode != null) &&
			!_orderTypeExternalReferenceCodePattern.matcher(
				orderTypeExternalReferenceCode
			).matches()) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"Invalid order type external reference code");
		}

		if (Validator.isNotNull(restrictFields) &&
			!_restrictFieldsPattern.matcher(
				restrictFields
			).matches()) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST, "Invalid restricted fields");
		}

		_accountPermission.checkViewOrders(externalReferenceCode, jwt);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		return new ResponseEntity<>(
			_commerceOrderService.getAccountPlacedOrders(
				account.getId(), channelId, orderTypeExternalReferenceCode,
				Math.max(page, 1),
				Math.min(Math.max(pageSize, 1), _PLACED_ORDERS_PAGE_SIZE_MAX),
				restrictFields),
			HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/placed-orders/{placedOrderId}")
	public ResponseEntity<String> getPlacedOrdersByPlacedOrderId(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("placedOrderId") long placedOrderId)
		throws Exception {

		_accountPermission.checkViewOrders(externalReferenceCode, jwt);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		String placedOrder = _commerceOrderService.fetchAccountPlacedOrder(
			account.getId(), placedOrderId);

		if (placedOrder == null) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND,
				"Unable to find placed order " + placedOrderId);
		}

		return new ResponseEntity<>(placedOrder, HttpStatus.OK);
	}

	@GetMapping("/{accountKey}/products/{productExternalReferenceCode}/usage")
	public ResponseEntity<String> getProductUsage(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("accountKey") String accountKey,
			@PathVariable("productExternalReferenceCode") String
				productExternalReferenceCode)
		throws Exception {

		Account account = _accountService.getAccount(accountKey, jwt);

		_licenseKeyPermission.check(account.getId(), ActionKeys.VIEW, jwt);

		if (!EntitlementConstants.externalReferenceCodesSelfHosted.contains(
				productExternalReferenceCode)) {

			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		EntitlementDefinition entitlementDefinition =
			_entitlementDefinitionService.fetchEntitlementDefinition(
				productExternalReferenceCode);

		if (entitlementDefinition == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		List<Entitlement> entitlements = _entitlementService.getEntitlements(
			account.getId(),
			entitlementDefinition.getEntitlementDefinitionId());

		if (entitlements.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}

		return ResponseEntity.ok(
		).contentType(
			MediaType.APPLICATION_JSON
		).body(
			_getProductUsageJSON(account, entitlements)
		);
	}

	@GetMapping("/{externalReferenceCode}/products")
	public ResponseEntity<String> getProducts(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			Locale locale)
		throws Exception {

		_accountPermission.check(externalReferenceCode, ActionKeys.VIEW, jwt);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		Set<Long> productIds = new TreeSet<>();
		Set<String> orderedSkuExternalReferenceCodes = new TreeSet<>();

		for (OrderItem orderItem :
				_commerceOrderService.getAccountOrderItems(account.getId())) {

			if (orderItem.getProductId() == null) {
				continue;
			}

			productIds.add(orderItem.getProductId());

			if (Validator.isNull(orderItem.getSkuExternalReferenceCode())) {
				continue;
			}

			orderedSkuExternalReferenceCodes.add(
				orderItem.getSkuExternalReferenceCode());
		}

		for (String skuExternalReferenceCode :
				_entitlementService.getSkuExternalReferenceCodes(
					account.getId(),
					_contractService.getAccountContractIds(account.getId()))) {

			if (orderedSkuExternalReferenceCodes.contains(
					skuExternalReferenceCode)) {

				continue;
			}

			Sku sku = _commerceSkuService.fetchSku(skuExternalReferenceCode);

			if ((sku == null) || (sku.getProductId() == null)) {
				continue;
			}

			productIds.add(sku.getProductId());
		}

		JSONArray jsonArray = new JSONArray();

		for (Product product :
				_commerceProductService.getProducts(productIds)) {

			jsonArray.put(DeliveryProductUtil.toJSONObject(locale, product));
		}

		return ResponseEntity.ok(
		).contentType(
			MediaType.APPLICATION_JSON
		).body(
			new JSONObject(
			).put(
				"items", jsonArray
			).put(
				"lastPage", 1
			).put(
				"page", 1
			).put(
				"pageSize", jsonArray.length()
			).put(
				"totalCount", jsonArray.length()
			).toString()
		);
	}

	@GetMapping("/{externalReferenceCode}/salesforce/records")
	public ResponseEntity<String> getSalesforceRecords(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestParam(defaultValue = StringPool.BLANK, required = false)
				String[] queryJobIds)
		throws Exception {

		_adminPermission.check(jwt);

		List<SalesforceRecordComparison> salesforceRecordComparisons =
			_salesforceSyncService.getSalesforceRecordComparisons(
				externalReferenceCode, List.of(queryJobIds));

		if (salesforceRecordComparisons == null) {
			return new ResponseEntity<>(
				new JSONObject(
				).put(
					"complete", false
				).toString(),
				HttpStatus.OK);
		}

		JSONArray jsonArray = new JSONArray();

		for (SalesforceRecordComparison salesforceRecordComparison :
				salesforceRecordComparisons) {

			jsonArray.put(salesforceRecordComparison.toJSONObject());
		}

		return new ResponseEntity<>(
			new JSONObject(
			).put(
				"complete", true
			).put(
				"records", jsonArray
			).toString(),
			HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/support-info")
	public AccountSupportInfo getSupportInfo(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		if (!_ticketWizardEnabled) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, "TICKET_WIZARD_DISABLED");
		}

		_accountPermission.check(externalReferenceCode, ActionKeys.VIEW, jwt);

		return _accountSupportInfoService.getAccountSupportInfo(
			externalReferenceCode);
	}

	@PostMapping
	public Account postAccounts(
			@AuthenticationPrincipal Jwt jwt,
			@RequestPart("account") String accountJSON,
			@RequestPart(name = "file", required = false) MultipartFile
				multipartFile)
		throws Exception {

		Account requestAccount = Account.toDTO(accountJSON);

		if (requestAccount == null) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST, "Unable to read the account");
		}

		Account.Type type = requestAccount.getType();

		if ((type != null) && (type != Account.Type.BUSINESS) &&
			(type != Account.Type.PERSON)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"Unable to create an account of type " + type);
		}

		Account account = new Account();

		account.setCustomFields(
			() -> ArrayUtil.filter(
				requestAccount.getCustomFields(),
				customField -> Objects.equals(
					customField.getName(), "contactEmail")));
		account.setName(requestAccount::getName);
		account.setPostalAddresses(requestAccount::getPostalAddresses);
		account.setTaxId(requestAccount::getTaxId);
		account.setType(() -> type);

		if (multipartFile != null) {
			Base64.Encoder encoder = Base64.getEncoder();

			account.setLogoBase64(
				() -> encoder.encodeToString(multipartFile.getBytes()));
		}

		Account newAccount = _accountService.addAccount(account);

		PostalAddress[] postalAddresses = newAccount.getPostalAddresses();

		if (ArrayUtil.isNotEmpty(postalAddresses)) {
			PostalAddress postalAddress = postalAddresses[0];

			Account patchAccount = new Account();

			patchAccount.setDefaultBillingAddressId(postalAddress::getId);

			_accountService.patchAccount(newAccount.getId(), patchAccount);
		}

		UserAccount userAccount = _userAccountService.getMyUserAccount(jwt);

		_accountService.addAccountUserAccountByEmailAddress(
			newAccount.getId(), userAccount.getEmailAddress());

		AccountRole accountRole = _accountRoleService.fetchAccountRoleByName(
			RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		if (accountRole != null) {
			_accountService.addAccountUserAccountRole(
				newAccount.getId(), accountRole.getId(), userAccount.getId());
		}

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"User ", userAccount.getEmailAddress(),
					" was associated with account ", newAccount.getName()));
		}

		return newAccount;
	}

	@PostMapping("/{externalReferenceCode}/invitations")
	public void postInvitations(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody String json)
		throws Exception {

		JSONObject jsonObject = new JSONObject(json);

		String emailAddress = jsonObject.optString("emailAddress");
		String familyName = jsonObject.optString("familyName");
		String givenName = jsonObject.optString("givenName");
		String projectExternalReferenceCode = jsonObject.optString(
			"projectExternalReferenceCode");
		String projectRoleExternalReferenceCode = jsonObject.optString(
			"projectRoleExternalReferenceCode");

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		_validateInvitation(emailAddress, familyName, givenName);

		UserAccount userAccount =
			_userAccountService.fetchUserAccountByEmailAddress(emailAddress);

		Project project = null;

		if (Validator.isNotNull(projectExternalReferenceCode)) {
			_projectPermission.check(
				ActionKeys.ASSIGN_MEMBERS, jwt, projectExternalReferenceCode);

			project = _projectService.fetchProject(
				projectExternalReferenceCode);

			_validateProjectInvitation(
				externalReferenceCode, project, projectExternalReferenceCode,
				projectRoleExternalReferenceCode, userAccount);
		}
		else {
			_accountPermission.check(
				externalReferenceCode, ActionKeys.ASSIGN_MEMBERS, jwt);

			_validateAccountInvitation(account, userAccount);
		}

		List<String> roleExternalReferenceCodes =
			_getRoleExternalReferenceCodes(
				externalReferenceCode, jwt,
				jsonObject.optJSONArray("roleExternalReferenceCodes"));

		UserAccount inviterUserAccount = getMyUserAccount(jwt);

		AccountInvitation pendingAccountInvitation =
			_accountInvitationService.fetchPendingAccountInvitation(
				externalReferenceCode, emailAddress,
				projectExternalReferenceCode);

		AccountInvitation accountInvitation = null;

		if (pendingAccountInvitation == null) {
			accountInvitation = _accountInvitationService.addAccountInvitation(
				externalReferenceCode, emailAddress, familyName, givenName,
				projectExternalReferenceCode, projectRoleExternalReferenceCode,
				roleExternalReferenceCodes);
		}
		else {
			accountInvitation =
				_accountInvitationService.updateAccountInvitation(
					pendingAccountInvitation.getAccountInvitationId(),
					familyName, givenName, projectRoleExternalReferenceCode,
					roleExternalReferenceCodes);
		}

		if (project == null) {
			_accountInvitationEmailService.sendInvitationEmail(
				account, accountInvitation, inviterUserAccount.getName());
		}
		else {
			_accountInvitationEmailService.sendInvitationEmail(
				account, accountInvitation, inviterUserAccount.getName(),
				project);
		}
	}

	@PostMapping(
		"/{externalReferenceCode}/invitations/{accountInvitationId}/resend"
	)
	public void postInvitationsResend(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("accountInvitationId") long accountInvitationId)
		throws Exception {

		AccountInvitation accountInvitation = _getPendingAccountInvitation(
			accountInvitationId, externalReferenceCode, jwt);

		AccountInvitation renewedAccountInvitation =
			_accountInvitationService.renewAccountInvitation(
				accountInvitation.getAccountInvitationId());

		UserAccount inviterUserAccount = getMyUserAccount(jwt);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		String projectExternalReferenceCode =
			accountInvitation.getProjectExternalReferenceCode();

		if (Validator.isNull(projectExternalReferenceCode)) {
			_accountInvitationEmailService.sendInvitationEmail(
				account, renewedAccountInvitation,
				inviterUserAccount.getName());
		}
		else {
			_accountInvitationEmailService.sendInvitationEmail(
				account, renewedAccountInvitation, inviterUserAccount.getName(),
				_projectService.fetchProject(projectExternalReferenceCode));
		}
	}

	@PostMapping("/{externalReferenceCode}/salesforce/query-jobs")
	public ResponseEntity<String> postSalesforceQueryJobs(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_adminPermission.check(jwt);

		return new ResponseEntity<>(
			new JSONObject(
			).put(
				"queryJobIds",
				_salesforceSyncService.postSalesforceQueryJobs(
					_accountService.getAccount(externalReferenceCode))
			).toString(),
			HttpStatus.OK);
	}

	@PostMapping("/{externalReferenceCode}/sync-from-salesforce")
	public ResponseEntity<String> postSyncFromSalesforce(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody(required = false) String json)
		throws Exception {

		_adminPermission.check(jwt);

		List<String> queryJobIds = new ArrayList<>();

		if (Validator.isNotNull(json)) {
			JSONArray jsonArray = new JSONObject(
				json
			).optJSONArray(
				"queryJobIds", new JSONArray()
			);

			for (int i = 0; i < jsonArray.length(); i++) {
				queryJobIds.add(jsonArray.optString(i));
			}
		}

		List<SalesforceRecordComparison> salesforceRecordComparisons =
			_salesforceSyncService.getSalesforceRecordComparisons(
				externalReferenceCode, queryJobIds);

		if (salesforceRecordComparisons == null) {
			throw new ResponseStatusException(
				HttpStatus.CONFLICT,
				"The Salesforce query jobs are not complete");
		}

		return new ResponseEntity<>(
			new JSONObject(
			).put(
				"count",
				_salesforceSyncService.syncSalesforceRecordComparisons(
					salesforceRecordComparisons)
			).toString(),
			HttpStatus.OK);
	}

	@PostMapping("/{externalReferenceCode}/sync-to-jsm")
	public ResponseEntity<Void> postSyncToJSM(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_accountPermission.checkSyncToJSM(jwt);

		_accountSynchronizer.syncAccount(
			_accountService.getAccount(externalReferenceCode));

		return new ResponseEntity<>(HttpStatus.OK);
	}

	@PostMapping(
		"/{externalReferenceCode}/user-accounts/by-email-address" +
			"/{emailAddress}/account-roles"
	)
	public void postUserAccountsByEmailAddressAccountRoles(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("emailAddress") String emailAddress,
			@RequestBody String json)
		throws Exception {

		_adminPermission.check(jwt);

		JSONObject jsonObject = new JSONObject(json);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		List<AccountRole> accountRoles = _getAccountRoles(
			jsonObject.optJSONArray("accountRoleIds"));

		UserAccount userAccount =
			_userAccountService.fetchUserAccountByEmailAddress(emailAddress);

		if (userAccount != null) {
			Set<String> currentAccountRoleNames =
				UserAccountUtil.getAccountRoleNames(
					userAccount, account.getId());

			for (AccountRole accountRole : accountRoles) {
				if (currentAccountRoleNames.contains(accountRole.getName())) {
					throw new ResponseStatusException(
						HttpStatus.CONFLICT,
						"Account role " + accountRole.getName() +
							" is already assigned");
				}
			}
		}

		String firstName = jsonObject.optString("firstName");
		String lastName = jsonObject.optString("lastName");

		if ((userAccount == null) &&
			(Validator.isNull(firstName) || Validator.isNull(lastName))) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"\"firstName\" and \"lastName\" are required to add a new " +
					"user");
		}

		if (userAccount == null) {
			userAccount = _userAccountService.addUserAccount(
				emailAddress, lastName, firstName);
		}

		long userId = userAccount.getId();

		boolean assigned = _userAssignmentService.assignAccount(
			account, userId);

		for (AccountRole accountRole : accountRoles) {
			_userAssignmentService.assignAccountRole(
				account, accountRole, userId);
		}

		if (assigned) {
			_provisioningEmailService.sendAssignedWelcomeEmail(account, userId);
		}
	}

	@PutMapping("/{externalReferenceCode}/user-accounts/{userId}/account-roles")
	public void putUserAccountsAccountRoles(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("userId") long userId, @RequestBody String json)
		throws Exception {

		_accountPermission.check(
			externalReferenceCode, ActionKeys.ASSIGN_MEMBERS, jwt);

		JSONObject jsonObject = new JSONObject(json);

		Account account = _accountService.getAccount(
			externalReferenceCode, jwt);

		UserAccount userAccount = _getAccountUserAccount(account, userId);

		List<AccountRole> accountRoles = _getAccountRoles(
			jsonObject.optJSONArray("accountRoleIds"));

		Set<Long> accountRoleIds = new HashSet<>();
		Set<String> accountRoleNames = new HashSet<>();

		for (AccountRole accountRole : accountRoles) {
			accountRoleIds.add(accountRole.getId());
			accountRoleNames.add(accountRole.getName());
		}

		_validateAccountManagerRemains(account, accountRoleNames, userAccount);

		for (AccountRole accountRole : accountRoles) {
			_userAssignmentService.assignAccountRole(
				account, accountRole, userId);
		}

		AccountBrief accountBrief = FindUtil.findFirst(
			userAccount.getAccountBriefs(),
			accountBrief1 -> Objects.equals(
				account.getId(), accountBrief1.getId()));

		RoleBrief[] roleBriefs = accountBrief.getRoleBriefs();

		if (roleBriefs == null) {
			return;
		}

		for (RoleBrief roleBrief : roleBriefs) {
			if (accountRoleIds.contains(roleBrief.getId())) {
				continue;
			}

			AccountRole accountRole = _accountRoleService.fetchAccountRole(
				roleBrief.getId());

			if (accountRole == null) {
				continue;
			}

			_userAssignmentService.unassignAccountRole(
				account, accountRole, userId);
		}
	}

	private List<AccountRole> _getAccountRoles(
			JSONArray accountRoleIdsJSONArray)
		throws Exception {

		List<AccountRole> accountRoles = new ArrayList<>();

		if (accountRoleIdsJSONArray == null) {
			return accountRoles;
		}

		for (int i = 0; i < accountRoleIdsJSONArray.length(); i++) {
			long accountRoleId = accountRoleIdsJSONArray.getLong(i);

			AccountRole accountRole = _accountRoleService.fetchAccountRole(
				accountRoleId);

			if (accountRole == null) {
				throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST,
					"Unable to find account role " + accountRoleId);
			}

			accountRoles.add(accountRole);
		}

		return accountRoles;
	}

	private UserAccount _getAccountUserAccount(Account account, long userId)
		throws Exception {

		UserAccount userAccount = _userAccountService.getUserAccount(userId);

		if (!UserAccountUtil.hasAccountMembership(
				userAccount, account.getId())) {

			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND,
				"No account member exists with the user ID " + userId);
		}

		return userAccount;
	}

	private AccountInvitation _getPendingAccountInvitation(
			long accountInvitationId, String externalReferenceCode, Jwt jwt)
		throws Exception {

		AccountInvitation accountInvitation =
			_accountInvitationService.fetchAccountInvitation(
				accountInvitationId);

		if ((accountInvitation == null) || accountInvitation.isAccepted() ||
			!Objects.equals(
				accountInvitation.getAccountExternalReferenceCode(),
				externalReferenceCode)) {

			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND,
				"Unable to find a pending invitation " + accountInvitationId +
					" for this account");
		}

		String projectExternalReferenceCode =
			accountInvitation.getProjectExternalReferenceCode();

		if (Validator.isNull(projectExternalReferenceCode)) {
			_accountPermission.check(
				externalReferenceCode, ActionKeys.ASSIGN_MEMBERS, jwt);
		}
		else {
			_projectPermission.check(
				ActionKeys.ASSIGN_MEMBERS, jwt, projectExternalReferenceCode);
		}

		return accountInvitation;
	}

	private String _getProductUsageJSON(
			Account account, List<Entitlement> entitlements)
		throws Exception {

		int currentYear = TermCountUtil.getYear(Instant.now());

		TreeMap<Instant, Integer> consumptionCounts = new TreeMap<>();
		TreeMap<Instant, Integer> subscriptionCounts = new TreeMap<>();

		Set<Long> entitlementIds = new HashSet<>();

		for (Entitlement entitlement : entitlements) {
			entitlementIds.add(entitlement.getEntitlementId());

			Double quantity = entitlement.getQuantity();

			int count = 0;

			if (quantity != null) {
				count = quantity.intValue();
			}

			TermCountUtil.consolidate(
				subscriptionCounts, currentYear,
				entitlement.getStartDateInstant(),
				entitlement.getEndDateInstant(), count);
		}

		for (LicenseKey licenseKey :
				_licenseKeyService.getLicenseKeysByAccountEntryId(
					account.getId())) {

			if (!entitlementIds.contains(licenseKey.getEntitlementId())) {
				continue;
			}

			TermCountUtil.consolidate(
				consumptionCounts, currentYear,
				licenseKey.getStartDateInstant(),
				licenseKey.getCustomExpirationDateInstant(), 1);
		}

		Map<Integer, Integer> maxConcurrentConsumptions =
			TermCountUtil.getMaxConcurrentCounts(
				consumptionCounts, currentYear);
		Map<Integer, Integer> maxConcurrentQuantities =
			TermCountUtil.getMaxConcurrentCounts(
				subscriptionCounts, currentYear);

		JSONArray jsonArray = new JSONArray();

		for (int year = currentYear - 1; year <= (currentYear + 1); year++) {
			jsonArray.put(
				new JSONObject(
				).put(
					"maxConcurrentConsumption",
					GetterUtil.getInteger(maxConcurrentConsumptions.get(year))
				).put(
					"maxConcurrentQuantity",
					GetterUtil.getInteger(maxConcurrentQuantities.get(year))
				).put(
					"year", year
				));
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"annualSubscriptions", jsonArray
		).put(
			"currentConsumption",
			TermCountUtil.getCurrentCount(consumptionCounts)
		);

		return jsonObject.toString();
	}

	private List<String> _getRoleExternalReferenceCodes(
			String accountExternalReferenceCode, Jwt jwt,
			JSONArray roleExternalReferenceCodesJSONArray)
		throws Exception {

		List<String> roleExternalReferenceCodes = new ArrayList<>();

		if ((roleExternalReferenceCodesJSONArray == null) ||
			(roleExternalReferenceCodesJSONArray.length() == 0)) {

			return roleExternalReferenceCodes;
		}

		for (int i = 0; i < roleExternalReferenceCodesJSONArray.length(); i++) {
			String roleExternalReferenceCode =
				roleExternalReferenceCodesJSONArray.getString(i);

			AccountRole accountRole =
				_accountRoleService.fetchAccountRoleByExternalReferenceCode(
					roleExternalReferenceCode);

			if (accountRole == null) {
				throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST,
					"Unable to find account role " + roleExternalReferenceCode);
			}

			if (Objects.equals(
					accountRole.getName(),
					RoleConstants.NAME_ACCOUNT_ADMINISTRATOR)) {

				_accountPermission.checkAccountRole(
					accountExternalReferenceCode, jwt,
					RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);
			}

			roleExternalReferenceCodes.add(roleExternalReferenceCode);
		}

		return roleExternalReferenceCodes;
	}

	private boolean _hasAccountManagerRole(
		List<String> accountManagerRoleNames, Set<String> accountRoleNames) {

		for (String accountRoleName : accountManagerRoleNames) {
			if (accountRoleNames.contains(accountRoleName)) {
				return true;
			}
		}

		return false;
	}

	private JSONObject _toJSONObject(AccountInvitation accountInvitation)
		throws Exception {

		JSONArray roleNamesJSONArray = new JSONArray();

		for (String roleExternalReferenceCode :
				accountInvitation.getRoleExternalReferenceCodes()) {

			AccountRole accountRole =
				_accountRoleService.fetchAccountRoleByExternalReferenceCode(
					roleExternalReferenceCode);

			if (accountRole == null) {
				continue;
			}

			roleNamesJSONArray.put(accountRole.getName());
		}

		Instant customExpirationDateInstant =
			accountInvitation.getCustomExpirationDateInstant();

		String expirationDate = null;

		if (customExpirationDateInstant != null) {
			expirationDate = DateTimeFormatter.ISO_INSTANT.format(
				customExpirationDateInstant);
		}

		return new JSONObject(
		).put(
			"emailAddress", accountInvitation.getEmailAddress()
		).put(
			"expirationDate", expirationDate
		).put(
			"familyName", accountInvitation.getFamilyName()
		).put(
			"givenName", accountInvitation.getGivenName()
		).put(
			"id", accountInvitation.getAccountInvitationId()
		).put(
			"projectExternalReferenceCode",
			accountInvitation.getProjectExternalReferenceCode()
		).put(
			"projectRoleExternalReferenceCode",
			accountInvitation.getProjectRoleExternalReferenceCode()
		).put(
			"roleNames", roleNamesJSONArray
		);
	}

	private void _validateAccountInvitation(
		Account account, UserAccount userAccount) {

		if ((userAccount != null) &&
			UserAccountUtil.hasAccountMembership(
				userAccount, account.getId())) {

			throw new ResponseStatusException(
				HttpStatus.CONFLICT,
				"The user is already a member of this account");
		}
	}

	private void _validateAccountManagerRemains(
			Account account, Set<String> accountRoleNames,
			UserAccount userAccount)
		throws Exception {

		List<String> accountManagerRoleNames = new ArrayList<>(
			RoleConstants.namesAccountManager);

		if (_entitlementService.hasEntitlement(
				account.getId(), EntitlementConstants.NAME_PARTNER)) {

			accountManagerRoleNames.addAll(
				RoleConstants.namesPartnerAccountManager);
		}

		if (!_hasAccountManagerRole(
				accountManagerRoleNames,
				UserAccountUtil.getAccountRoleNames(
					userAccount, account.getId())) ||
			_hasAccountManagerRole(accountManagerRoleNames, accountRoleNames)) {

			return;
		}

		for (UserAccount accountUserAccount :
				_userAccountService.getAccountUserAccounts(account.getId())) {

			if (!Objects.equals(
					accountUserAccount.getId(), userAccount.getId()) &&
				_hasAccountManagerRole(
					accountManagerRoleNames,
					UserAccountUtil.getAccountRoleNames(
						accountUserAccount, account.getId()))) {

				return;
			}
		}

		throw new ResponseStatusException(
			HttpStatus.CONFLICT, "At least one account manager is required");
	}

	private void _validateInvitation(
		String emailAddress, String familyName, String givenName) {

		if (Validator.isNull(emailAddress) || Validator.isNull(familyName) ||
			Validator.isNull(givenName)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"\"emailAddress\", \"familyName\", and \"givenName\" are " +
					"required");
		}

		if (!Validator.isEmailAddress(emailAddress)) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST, "Email address is not valid");
		}
	}

	private void _validateProjectInvitation(
			String externalReferenceCode, Project project,
			String projectExternalReferenceCode,
			String projectRoleExternalReferenceCode, UserAccount userAccount)
		throws Exception {

		if ((project == null) ||
			!Objects.equals(
				project.getAccountExternalReferenceCode(),
				externalReferenceCode)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"Unable to find project " + projectExternalReferenceCode +
					" for this account");
		}

		if (!RoleConstants.ercsSupportProject.contains(
				projectRoleExternalReferenceCode)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"Unable to find project role " +
					projectRoleExternalReferenceCode);
		}

		if (userAccount == null) {
			return;
		}

		ProjectMembership projectMembership =
			_projectMembershipService.fetchProjectMembership(
				projectExternalReferenceCode, projectRoleExternalReferenceCode,
				userAccount.getId());

		if (projectMembership != null) {
			throw new ResponseStatusException(
				HttpStatus.CONFLICT,
				"The user already has this role in this project");
		}
	}

	private static final MediaType _CONTENT_TYPE_CSV = MediaType.parseMediaType(
		"text/csv");

	private static final int _PLACED_ORDERS_PAGE_SIZE_MAX = 200;

	private static final Log _log = LogFactory.getLog(
		AccountsRestController.class);

	private static final Pattern _orderTypeExternalReferenceCodePattern =
		Pattern.compile("[A-Za-z0-9_-]+");
	private static final Pattern _restrictFieldsPattern = Pattern.compile(
		"[A-Za-z0-9_.,]+");

	@Autowired
	private AccountAssetService _accountAssetService;

	@Autowired
	private AccountInvitationEmailService _accountInvitationEmailService;

	@Autowired
	private AccountInvitationService _accountInvitationService;

	@Autowired
	private AccountPermission _accountPermission;

	@Autowired
	private AccountRoleService _accountRoleService;

	@Autowired
	private AccountService _accountService;

	@Autowired
	private AccountSupportInfoService _accountSupportInfoService;

	@Autowired
	private AccountSynchronizer _accountSynchronizer;

	@Autowired
	private AdminPermission _adminPermission;

	@Autowired
	private CloudNativeOktaService _cloudNativeOktaService;

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private ContractService _contractService;

	@Autowired
	private EntitlementDefinitionService _entitlementDefinitionService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private LicenseKeyCSVExporter _licenseKeyCSVExporter;

	@Autowired
	private LicenseKeyPermission _licenseKeyPermission;

	@Autowired
	private LicenseKeyService _licenseKeyService;

	@Autowired
	private ProjectMembershipService _projectMembershipService;

	@Autowired
	private ProjectPermission _projectPermission;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private ProvisioningEmailService _provisioningEmailService;

	@Autowired
	private SalesforceSyncService _salesforceSyncService;

	@Value("${liferay.one.ticket.wizard.enabled:false}")
	private boolean _ticketWizardEnabled;

	@Autowired
	private UserAccountService _userAccountService;

	@Autowired
	private UserAssignmentService _userAssignmentService;

}