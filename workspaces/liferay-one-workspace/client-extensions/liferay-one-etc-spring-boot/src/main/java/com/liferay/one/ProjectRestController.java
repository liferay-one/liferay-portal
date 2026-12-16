/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.constants.ProductVersionConstants;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.exception.DataOpsUnavailableException;
import com.liferay.one.exception.InvalidUsageParameterException;
import com.liferay.one.exception.InvalidUsageProductException;
import com.liferay.one.exception.ProjectNotFoundException;
import com.liferay.one.jira.service.AccountAssetService;
import com.liferay.one.jira.synchronizer.AccountSynchronizer;
import com.liferay.one.model.BaseUsageStrategy;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.ExperienceUsageStrategy;
import com.liferay.one.model.LDPEventUsageStrategy;
import com.liferay.one.model.LDPUsageStrategy;
import com.liferay.one.model.ProductVersion;
import com.liferay.one.model.Project;
import com.liferay.one.model.ProjectMembership;
import com.liferay.one.model.SaaSUsageStrategy;
import com.liferay.one.model.SubscriptionUpgrade;
import com.liferay.one.model.SubscriptionUpgradePrice;
import com.liferay.one.model.UsageDefinition;
import com.liferay.one.permission.AccountPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.DataOpsUsageService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.ProductVersionService;
import com.liferay.one.service.ProjectContactRoleService;
import com.liferay.one.service.ProjectMembershipService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.SubscriptionUpgradeService;
import com.liferay.one.service.UsageDefinitionService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.service.UserAssignmentService;
import com.liferay.one.util.CommerceProductUtil;
import com.liferay.one.util.EntitlementUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.util.Validator;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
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
@RequestMapping("/projects")
@RestController
public class ProjectRestController extends OneBaseRestController {

	@DeleteMapping(
		"/{projectId}/user-accounts/{userId}/account-roles" +
			"/{accountRoleExternalReferenceCode}"
	)
	public void deleteProjectMemberships(
			@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
			@PathVariable long userId,
			@PathVariable String accountRoleExternalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.ASSIGN_MEMBERS, jwt, projectId);

		Project project = _getProject(projectId);

		_userAssignmentService.unassignProjectRole(
			project, accountRoleExternalReferenceCode, userId);

		List<ProjectMembership> projectMemberships =
			_projectMembershipService.getProjectMemberships(projectId, userId);

		if (_hasProjectRole(projectMemberships)) {
			return;
		}

		for (ProjectMembership projectMembership : projectMemberships) {
			_userAssignmentService.unassignProjectRole(
				project, projectMembership.getRoleExternalReferenceCode(),
				userId);
		}
	}

	@DeleteMapping(
		"/{projectId}/user-accounts/{userId}/contact-roles" +
			"/{contactRoleExternalReferenceCode}"
	)
	public void deleteUserAccountsContactRoles(
			@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
			@PathVariable long userId,
			@PathVariable String contactRoleExternalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.ASSIGN_MEMBERS, jwt, projectId);

		if (RoleConstants.ercsSupportProject.contains(
				contactRoleExternalReferenceCode)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				StringBundler.concat(
					"Unable to unassign project role ",
					contactRoleExternalReferenceCode, " as a contact role"));
		}

		_userAssignmentService.unassignProjectRole(
			_getProject(projectId), contactRoleExternalReferenceCode, userId);
	}

	@GetMapping("/{externalReferenceCode}/jira/object-key")
	public ResponseEntity<String> getJiraObjectKey(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.VIEW, jwt, externalReferenceCode);

		return new ResponseEntity<>(
			_accountAssetService.getAccountObjectKey(externalReferenceCode),
			HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/subscription-upgrades")
	public ResponseEntity<String> getSubscriptionUpgrades(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.VIEW, jwt, externalReferenceCode);

		JSONArray jsonArray = new JSONArray();

		for (SubscriptionUpgrade subscriptionUpgrade :
				_subscriptionUpgradeService.getSubscriptionUpgrades(
					externalReferenceCode,
					_userAccountService.getMyUserAccount(jwt))) {

			jsonArray.put(subscriptionUpgrade.toJSONObject());
		}

		return new ResponseEntity<>(jsonArray.toString(), HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/subscription-upgrades/{key}/price")
	public ResponseEntity<String> getSubscriptionUpgradesPrice(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@PathVariable("key") String key)
		throws Exception {

		_projectPermission.check(ActionKeys.VIEW, jwt, externalReferenceCode);

		SubscriptionUpgradePrice subscriptionUpgradePrice =
			_subscriptionUpgradeService.getSubscriptionUpgradePrice(
				key, externalReferenceCode,
				_userAccountService.getMyUserAccount(jwt));

		return new ResponseEntity<>(
			String.valueOf(subscriptionUpgradePrice.toJSONObject()),
			HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/usage")
	public ResponseEntity<String> getUsage(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestParam(
				name = "productExternalReferenceCode", required = false
			)
			String productExternalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.VIEW, jwt, externalReferenceCode);

		BaseUsageStrategy usageStrategy = _getUsageStrategy(
			productExternalReferenceCode, externalReferenceCode);

		if (!usageStrategy.hasUsage() && _log.isInfoEnabled()) {
			_log.info(
				"Unable to find DataOps usage data for project " +
					externalReferenceCode);
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"metrics", usageStrategy.toJSONObject()
		).put(
			"usageDataAvailable", usageStrategy.hasUsage()
		);

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	@GetMapping("/{externalReferenceCode}/usage/event-history")
	public ResponseEntity<String> getUsageEventHistory(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestParam("endDate") String endDate,
			@RequestParam("granularity") String granularity,
			@RequestParam("startDate") String startDate)
		throws Exception {

		_projectPermission.check(ActionKeys.VIEW, jwt, externalReferenceCode);

		LocalDate endLocalDate = _toLocalDate("endDate", endDate);
		LocalDate startLocalDate = _toLocalDate("startDate", startDate);

		_validateDateRange(endLocalDate, granularity, startLocalDate);

		_getProject(externalReferenceCode);

		return _getEventUsageResponseEntity(
			externalReferenceCode,
			_fetchLDPProjectEventHistory(
				endLocalDate.toString(), granularity, externalReferenceCode,
				startLocalDate.toString()));
	}

	@GetMapping("/{externalReferenceCode}/usage/event-summary")
	public ResponseEntity<String> getUsageEventSummary(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestParam("endDate") String endDate,
			@RequestParam("startDate") String startDate)
		throws Exception {

		_projectPermission.check(ActionKeys.VIEW, jwt, externalReferenceCode);

		LocalDate endLocalDate = _toLocalDate("endDate", endDate);
		LocalDate startLocalDate = _toLocalDate("startDate", startDate);

		_validateDateRange(endLocalDate, startLocalDate);

		_getProject(externalReferenceCode);

		return _getEventUsageResponseEntity(
			externalReferenceCode,
			_fetchLDPProjectEventSummary(
				endLocalDate.toString(), externalReferenceCode,
				startLocalDate.toString()));
	}

	@ExceptionHandler(InvalidUsageParameterException.class)
	public ResponseEntity<ProblemDetail> handleException(
		InvalidUsageParameterException invalidUsageParameterException) {

		if (_log.isWarnEnabled()) {
			_log.warn(
				"Unable to read usage with the given parameters",
				invalidUsageParameterException);
		}

		return new ResponseEntity<>(
			ProblemDetail.forStatusAndDetail(
				HttpStatus.BAD_REQUEST,
				invalidUsageParameterException.getMessage()),
			HttpStatus.BAD_REQUEST);
	}

	@ExceptionHandler(InvalidUsageProductException.class)
	public ResponseEntity<ProblemDetail> handleException(
		InvalidUsageProductException invalidUsageProductException) {

		if (_log.isWarnEnabled()) {
			_log.warn(
				"Unable to resolve a usage dashboard for the product",
				invalidUsageProductException);
		}

		return new ResponseEntity<>(
			ProblemDetail.forStatusAndDetail(
				HttpStatus.BAD_REQUEST,
				invalidUsageProductException.getMessage()),
			HttpStatus.BAD_REQUEST);
	}

	@PatchMapping("/{externalReferenceCode}/licensing-settings")
	public ResponseEntity<String> patchLicensingSettings(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody String json)
		throws Exception {

		_environmentActivationPermission.checkLicensingSettings(jwt);

		JSONObject jsonObject = new JSONObject(json);

		JSONObject licensingSettingsJSONObject = new JSONObject();

		for (String name : _LICENSING_SETTING_NAMES) {
			if (!jsonObject.has(name)) {
				continue;
			}

			licensingSettingsJSONObject.put(
				name, getRequiredBoolean(jsonObject, name));
		}

		if (licensingSettingsJSONObject.isEmpty()) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST, "No licensing setting was given");
		}

		_getProject(externalReferenceCode);

		Project project = _projectService.updateLicensingSettings(
			externalReferenceCode, licensingSettingsJSONObject);

		return ResponseEntity.ok(
		).contentType(
			MediaType.APPLICATION_JSON
		).body(
			new JSONObject(
			).put(
				"allowComplimentary", project.isAllowComplimentary()
			).put(
				"allowPermanentLicenses", project.isAllowPermanentLicenses()
			).put(
				"allowSelfProvisioning", project.isAllowSelfProvisioning()
			).put(
				"externalReferenceCode", externalReferenceCode
			).toString()
		);
	}

	@PatchMapping("/{externalReferenceCode}/security-announcements")
	public ResponseEntity<String> patchSecurityAnnouncements(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode,
			@RequestBody String json)
		throws Exception {

		Project project = _projectService.fetchProject(externalReferenceCode);

		_accountPermission.checkAccountRole(
			(project == null) ? null :
				project.getAccountExternalReferenceCode(),
			jwt, RoleConstants.NAME_ACCOUNT_ADMINISTRATOR);

		if (project == null) {
			throw new ProjectNotFoundException(
				"Unable to find project " + externalReferenceCode);
		}

		JSONObject jsonObject = new JSONObject(json);

		JSONObject securityAnnouncementsJSONObject = new JSONObject();

		String productVersionExternalReferenceCode =
			project.getProductVersionExternalReferenceCode();

		if (jsonObject.has("productVersionExternalReferenceCode")) {
			productVersionExternalReferenceCode = jsonObject.optString(
				"productVersionExternalReferenceCode");

			long productVersionId = 0;

			if (Validator.isNotNull(productVersionExternalReferenceCode)) {
				productVersionId = _getMajorProductVersionId(
					productVersionExternalReferenceCode);
			}

			securityAnnouncementsJSONObject.put(
				"r_productVersionToProject_c_productVersionId",
				productVersionId);
		}

		boolean subscribeToSecurityAnnouncements =
			project.isSubscribeToSecurityAnnouncements();

		if (jsonObject.has("subscribeToSecurityAnnouncements")) {
			subscribeToSecurityAnnouncements = getRequiredBoolean(
				jsonObject, "subscribeToSecurityAnnouncements");

			securityAnnouncementsJSONObject.put(
				"subscribeToSecurityAnnouncements",
				subscribeToSecurityAnnouncements);
		}

		if (securityAnnouncementsJSONObject.isEmpty()) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"No security announcement setting was given");
		}

		if (subscribeToSecurityAnnouncements &&
			Validator.isNull(productVersionExternalReferenceCode)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"A product version is required to subscribe to security " +
					"announcements");
		}

		project = _projectService.updateProject(
			externalReferenceCode, securityAnnouncementsJSONObject);

		return ResponseEntity.ok(
		).contentType(
			MediaType.APPLICATION_JSON
		).body(
			new JSONObject(
			).put(
				"externalReferenceCode", externalReferenceCode
			).put(
				"productVersionExternalReferenceCode",
				project.getProductVersionExternalReferenceCode()
			).put(
				"subscribeToSecurityAnnouncements",
				project.isSubscribeToSecurityAnnouncements()
			).toString()
		);
	}

	@PostMapping(
		"/{projectId}/user-accounts/{userId}/account-roles" +
			"/{accountRoleExternalReferenceCode}"
	)
	public void postProjectMemberships(
			@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
			@PathVariable long userId,
			@PathVariable String accountRoleExternalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.ASSIGN_MEMBERS, jwt, projectId);

		_validateProjectRole(accountRoleExternalReferenceCode);

		_userAssignmentService.assignProjectRole(
			_getProject(projectId), accountRoleExternalReferenceCode, userId);
	}

	@PostMapping("/{externalReferenceCode}/sync-to-jsm")
	public ResponseEntity<Void> postSyncToJSM(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("externalReferenceCode") String externalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.UPDATE, jwt, externalReferenceCode);

		if (!_accountSynchronizer.syncProject(
				_projectService.getProject(externalReferenceCode))) {

			return new ResponseEntity<>(HttpStatus.CONFLICT);
		}

		return new ResponseEntity<>(HttpStatus.OK);
	}

	@PostMapping(
		"/{projectId}/user-accounts/{userId}/contact-roles" +
			"/{contactRoleExternalReferenceCode}"
	)
	public void postUserAccountsContactRoles(
			@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
			@PathVariable long userId,
			@PathVariable String contactRoleExternalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.ASSIGN_MEMBERS, jwt, projectId);

		_validateProjectContactRole(
			contactRoleExternalReferenceCode, projectId);

		Project project = _getProject(projectId);

		if (!_hasProjectRole(
				_projectMembershipService.getProjectMemberships(
					projectId, userId))) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				StringBundler.concat(
					"User ", userId, " does not have a role in project ",
					projectId));
		}

		_userAssignmentService.assignProjectRole(
			project, contactRoleExternalReferenceCode, userId);
	}

	@PutMapping(
		"/{projectId}/user-accounts/{userId}/account-roles" +
			"/{accountRoleExternalReferenceCode}"
	)
	public void putProjectMemberships(
			@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
			@PathVariable long userId,
			@PathVariable String accountRoleExternalReferenceCode)
		throws Exception {

		_projectPermission.check(ActionKeys.ASSIGN_MEMBERS, jwt, projectId);

		_validateProjectRole(accountRoleExternalReferenceCode);

		Project project = _getProject(projectId);

		_userAssignmentService.assignProjectRole(
			project, accountRoleExternalReferenceCode, userId);

		for (ProjectMembership projectMembership :
				_projectMembershipService.getProjectMemberships(
					projectId, userId)) {

			String roleExternalReferenceCode =
				projectMembership.getRoleExternalReferenceCode();

			if (!RoleConstants.ercsSupportProject.contains(
					roleExternalReferenceCode) ||
				roleExternalReferenceCode.equals(
					accountRoleExternalReferenceCode)) {

				continue;
			}

			_userAssignmentService.unassignProjectRole(
				project, roleExternalReferenceCode, userId);
		}
	}

	private BaseUsageStrategy _createUsageStrategy(
		List<Entitlement> entitlements, String response,
		String utilizationProfile) {

		if (utilizationProfile.equals(
				ProductSpecificationConstants.
					UTILIZATION_PROFILE_EXPERIENCE_DASHBOARD)) {

			return new ExperienceUsageStrategy(response, entitlements);
		}

		if (utilizationProfile.equals(
				ProductSpecificationConstants.
					UTILIZATION_PROFILE_USAGE_METRICS)) {

			return new LDPUsageStrategy(response, entitlements);
		}

		return new SaaSUsageStrategy(response, entitlements);
	}

	private String _fetchLDPProjectEventHistory(
			String endDate, String granularity,
			String projectExternalReferenceCode, String startDate)
		throws Exception {

		try {
			return _dataOpsUsageService.fetchLDPProjectEventHistory(
				endDate, granularity, projectExternalReferenceCode, startDate);
		}
		catch (DataOpsUnavailableException dataOpsUnavailableException) {
			_logUnavailableUsage(
				dataOpsUnavailableException, projectExternalReferenceCode);

			return null;
		}
	}

	private String _fetchLDPProjectEventSummary(
			String endDate, String projectExternalReferenceCode,
			String startDate)
		throws Exception {

		try {
			return _dataOpsUsageService.fetchLDPProjectEventSummary(
				endDate, projectExternalReferenceCode, startDate);
		}
		catch (DataOpsUnavailableException dataOpsUnavailableException) {
			_logUnavailableUsage(
				dataOpsUnavailableException, projectExternalReferenceCode);

			return null;
		}
	}

	private String _fetchUsageResponse(
			Project project, String utilizationProfile)
		throws Exception {

		String projectExternalReferenceCode =
			project.getExternalReferenceCode();

		try {
			if (utilizationProfile.equals(
					ProductSpecificationConstants.
						UTILIZATION_PROFILE_EXPERIENCE_DASHBOARD)) {

				LocalDate localDate = LocalDate.now(ZoneOffset.UTC);

				return _dataOpsUsageService.fetchComposableProjectUsage(
					localDate.format(_BILLING_PERIOD_DATE_TIME_FORMATTER),
					projectExternalReferenceCode);
			}

			if (utilizationProfile.equals(
					ProductSpecificationConstants.
						UTILIZATION_PROFILE_USAGE_METRICS)) {

				return _dataOpsUsageService.fetchLDPProjectUsage(
					projectExternalReferenceCode);
			}

			return _dataOpsUsageService.fetchCustomerProjectUsage(
				projectExternalReferenceCode);
		}
		catch (DataOpsUnavailableException dataOpsUnavailableException) {
			_logUnavailableUsage(
				dataOpsUnavailableException, projectExternalReferenceCode);

			return null;
		}
	}

	private List<Entitlement> _getActiveEntitlements(
			String projectExternalReferenceCode)
		throws Exception {

		List<Entitlement> entitlements =
			_entitlementService.getActiveEntitlements(
				projectExternalReferenceCode);

		if (entitlements.isEmpty() && _log.isWarnEnabled()) {
			_log.warn(
				"Unable to find active entitlements for project " +
					projectExternalReferenceCode);
		}

		return entitlements;
	}

	private ResponseEntity<String> _getEventUsageResponseEntity(
			String projectExternalReferenceCode, String response)
		throws Exception {

		List<Entitlement> entitlements = _getUsageDashboardEntitlements(
			projectExternalReferenceCode,
			ProductSpecificationConstants.UTILIZATION_PROFILE_USAGE_METRICS);

		LDPEventUsageStrategy ldpEventUsageStrategy = new LDPEventUsageStrategy(
			entitlements, _getLDPEventOverageBucketSize(entitlements),
			response);

		if (!ldpEventUsageStrategy.hasUsage() && _log.isInfoEnabled()) {
			_log.info(
				"Unable to find LDP event usage data for project " +
					projectExternalReferenceCode);
		}

		JSONObject jsonObject = ldpEventUsageStrategy.toJSONObject();

		jsonObject.put("usageDataAvailable", ldpEventUsageStrategy.hasUsage());

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	private long _getLDPEventOverageBucketSize(List<Entitlement> entitlements)
		throws Exception {

		String usageDefinitionExternalReferenceCode =
			EntitlementUtil.getUsageDefinitionExternalReferenceCode(
				EntitlementConstants.NAME_EVENTS, entitlements);

		if (usageDefinitionExternalReferenceCode != null) {
			UsageDefinition usageDefinition =
				_usageDefinitionService.fetchUsageDefinition(
					usageDefinitionExternalReferenceCode);

			if ((usageDefinition != null) &&
				usageDefinition.hasOverageBucketSize()) {

				Double overageBucketSize =
					usageDefinition.getOverageBucketSize();

				return overageBucketSize.longValue();
			}
		}

		if (_log.isWarnEnabled()) {
			_log.warn(
				"Unable to find an overage bucket size for the LDP event " +
					"entitlements");
		}

		return 0;
	}

	private long _getMajorProductVersionId(
			String productVersionExternalReferenceCode)
		throws Exception {

		ProductVersion productVersion =
			_productVersionService.fetchProductVersion(
				productVersionExternalReferenceCode);

		if ((productVersion == null) ||
			!Objects.equals(
				productVersion.getVersionLevel(),
				ProductVersionConstants.LEVEL_MAJOR)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"No major product version " +
					productVersionExternalReferenceCode + " exists");
		}

		return productVersion.getProductVersionId();
	}

	private Project _getProject(String projectExternalReferenceCode)
		throws Exception {

		Project project = _projectService.fetchProject(
			projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException(
				"Unable to find project " + projectExternalReferenceCode);
		}

		return project;
	}

	private List<Entitlement> _getUsageDashboardEntitlements(
			String projectExternalReferenceCode, String utilizationProfile)
		throws Exception {

		List<Entitlement> usageDashboardEntitlements = new ArrayList<>();

		for (Entitlement entitlement :
				_getActiveEntitlements(projectExternalReferenceCode)) {

			if (!_isUsageDashboardEntitlement(
					entitlement, utilizationProfile)) {

				continue;
			}

			usageDashboardEntitlements.add(entitlement);
		}

		return usageDashboardEntitlements;
	}

	private BaseUsageStrategy _getUsageStrategy(
			String productExternalReferenceCode,
			String projectExternalReferenceCode)
		throws Exception {

		if (Validator.isNull(productExternalReferenceCode)) {
			throw new InvalidUsageProductException(
				"Product external reference code is required");
		}

		Product product = _commerceProductService.fetchProduct(
			productExternalReferenceCode);

		if (product == null) {
			throw new InvalidUsageProductException(
				"Unable to find product " + productExternalReferenceCode);
		}

		String utilizationProfile = CommerceProductUtil.getSpecificationValue(
			product,
			ProductSpecificationConstants.KEY_PROJECT_UTILIZATION_PROFILE);

		if (Validator.isNull(utilizationProfile)) {
			throw new InvalidUsageProductException(
				StringBundler.concat(
					"Product ", productExternalReferenceCode,
					" has no utilization profile"));
		}

		if (!ProductSpecificationConstants.utilizationProfilesUsageDashboard.
				contains(utilizationProfile)) {

			throw new InvalidUsageProductException(
				StringBundler.concat(
					"Product ", productExternalReferenceCode,
					" has utilization profile \"", utilizationProfile,
					"\", which has no usage dashboard"));
		}

		Project project = _getProject(projectExternalReferenceCode);

		return _createUsageStrategy(
			_getUsageDashboardEntitlements(
				projectExternalReferenceCode, utilizationProfile),
			_fetchUsageResponse(project, utilizationProfile),
			utilizationProfile);
	}

	private boolean _hasProjectRole(
		List<ProjectMembership> projectMemberships) {

		for (ProjectMembership projectMembership : projectMemberships) {
			if (RoleConstants.ercsSupportProject.contains(
					projectMembership.getRoleExternalReferenceCode())) {

				return true;
			}
		}

		return false;
	}

	private boolean _isUsageDashboardEntitlement(
			Entitlement entitlement, String utilizationProfile)
		throws Exception {

		Long productId = _commerceSkuService.fetchProductId(
			entitlement.getSkuExternalReferenceCode());

		if (productId == null) {
			return true;
		}

		Product product = _commerceProductService.fetchProduct(productId);

		if (product == null) {
			return true;
		}

		String productUtilizationProfile =
			CommerceProductUtil.getSpecificationValue(
				product,
				ProductSpecificationConstants.KEY_PROJECT_UTILIZATION_PROFILE);

		if (Validator.isNull(productUtilizationProfile) ||
			!ProductSpecificationConstants.utilizationProfilesUsageDashboard.
				contains(productUtilizationProfile)) {

			return true;
		}

		return utilizationProfile.equals(productUtilizationProfile);
	}

	private void _logUnavailableUsage(
		DataOpsUnavailableException dataOpsUnavailableException,
		String projectExternalReferenceCode) {

		_log.error(
			"Unable to reach the DataOps usage API for project " +
				projectExternalReferenceCode,
			dataOpsUnavailableException);
	}

	private LocalDate _toLocalDate(String name, String value) throws Exception {
		try {
			return LocalDate.parse(value);
		}
		catch (DateTimeParseException dateTimeParseException) {
			throw new InvalidUsageParameterException(
				StringBundler.concat(
					"The ", name, " must use the format yyyy-MM-dd"),
				dateTimeParseException);
		}
	}

	private void _validateDateRange(
			LocalDate endLocalDate, LocalDate startLocalDate)
		throws Exception {

		if (startLocalDate.isAfter(endLocalDate)) {
			throw new InvalidUsageParameterException(
				"The start date must not be after the end date");
		}

		LocalDate maxEndLocalDate = startLocalDate.plusYears(_MAX_YEARS);

		if (maxEndLocalDate.isBefore(endLocalDate)) {
			throw new InvalidUsageParameterException(
				StringBundler.concat(
					"The date range must not exceed ", _MAX_YEARS, " years"));
		}
	}

	private void _validateDateRange(
			LocalDate endLocalDate, String granularity,
			LocalDate startLocalDate)
		throws Exception {

		if (!granularity.equals(_GRANULARITY_DAY) &&
			!granularity.equals(_GRANULARITY_MONTH)) {

			throw new InvalidUsageParameterException(
				StringBundler.concat(
					"The granularity must be ", _GRANULARITY_DAY, " or ",
					_GRANULARITY_MONTH));
		}

		_validateDateRange(endLocalDate, startLocalDate);

		if (!granularity.equals(_GRANULARITY_DAY)) {
			return;
		}

		LocalDate maxEndLocalDate = startLocalDate.plusYears(
			_MAX_YEARS_DAY_GRANULARITY);

		if (maxEndLocalDate.isBefore(endLocalDate)) {
			throw new InvalidUsageParameterException(
				StringBundler.concat(
					"The date range must not exceed ",
					_MAX_YEARS_DAY_GRANULARITY, " year for the ",
					_GRANULARITY_DAY, " granularity"));
		}
	}

	private void _validateProjectContactRole(
			String contactRoleExternalReferenceCode, String projectId)
		throws Exception {

		List<String> contactRoleExternalReferenceCodes =
			_projectContactRoleService.getContactRoleExternalReferenceCodes(
				projectId);

		if (!contactRoleExternalReferenceCodes.contains(
				contactRoleExternalReferenceCode)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				StringBundler.concat(
					"Unable to find contact role ",
					contactRoleExternalReferenceCode, " for project ",
					projectId));
		}
	}

	private void _validateProjectRole(String accountRoleExternalReferenceCode) {
		if (!RoleConstants.ercsSupportProject.contains(
				accountRoleExternalReferenceCode)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"Unable to find project role " +
					accountRoleExternalReferenceCode);
		}
	}

	private static final DateTimeFormatter _BILLING_PERIOD_DATE_TIME_FORMATTER =
		DateTimeFormatter.ofPattern("yyyy-MM");

	private static final String _GRANULARITY_DAY = "day";

	private static final String _GRANULARITY_MONTH = "month";

	private static final String[] _LICENSING_SETTING_NAMES = {
		"allowComplimentary", "allowPermanentLicenses", "allowSelfProvisioning"
	};

	private static final long _MAX_YEARS = 10;

	private static final long _MAX_YEARS_DAY_GRANULARITY = 1;

	private static final Log _log = LogFactory.getLog(
		ProjectRestController.class);

	@Autowired
	private AccountAssetService _accountAssetService;

	@Autowired
	private AccountPermission _accountPermission;

	@Autowired
	private AccountSynchronizer _accountSynchronizer;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private DataOpsUsageService _dataOpsUsageService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private EnvironmentActivationPermission _environmentActivationPermission;

	@Autowired
	private ProductVersionService _productVersionService;

	@Autowired
	private ProjectContactRoleService _projectContactRoleService;

	@Autowired
	private ProjectMembershipService _projectMembershipService;

	@Autowired
	private ProjectPermission _projectPermission;

	@Autowired
	private ProjectService _projectService;

	@Autowired
	private SubscriptionUpgradeService _subscriptionUpgradeService;

	@Autowired
	private UsageDefinitionService _usageDefinitionService;

	@Autowired
	private UserAccountService _userAccountService;

	@Autowired
	private UserAssignmentService _userAssignmentService;

}