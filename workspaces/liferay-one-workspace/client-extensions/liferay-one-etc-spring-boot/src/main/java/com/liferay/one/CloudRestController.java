/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.LicenseVersion;
import com.liferay.one.constants.ProductVersion;
import com.liferay.one.exception.ActivationCodeAlreadyUsedException;
import com.liferay.one.exception.AddOnsUnavailableException;
import com.liferay.one.exception.CloudNativeEntitlementException;
import com.liferay.one.exception.DisasterRecoveryEntitlementException;
import com.liferay.one.exception.EnvironmentActivationAlreadyRequestedException;
import com.liferay.one.exception.EnvironmentAlreadyActivatedException;
import com.liferay.one.exception.EnvironmentProfileEntitlementException;
import com.liferay.one.exception.EnvironmentTypeEntitlementException;
import com.liferay.one.exception.ExpiredActivationTokenException;
import com.liferay.one.exception.InvalidEnvironmentAdminsException;
import com.liferay.one.exception.NoSuchActivationCodeException;
import com.liferay.one.exception.ProjectNotFoundException;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.license.LicenseKeyGenerator;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Environment;
import com.liferay.one.model.EnvironmentQuota;
import com.liferay.one.model.Project;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CloudActivationRequestService;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.ContractService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentQuotaService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.service.ProductVersionService;
import com.liferay.one.util.ActivationCodeUtil;
import com.liferay.one.util.ClusterNodesUtil;
import com.liferay.one.util.CommerceProductUtil;
import com.liferay.one.util.JWTSignatureValidator;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.kernel.util.Validator;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.io.InputStream;

import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.text.ParseException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * @author Kyle Bischof
 * @author Amos Fong
 */
@RequestMapping("/cloud")
@RestController
public class CloudRestController extends OneBaseRestController {

	@GetMapping("/environments/{environmentId}/entitlements")
	public ResponseEntity<String> getEnvironmentsEntitlements(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String environmentId)
		throws Exception {

		Environment environment =
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				environmentId);

		if (environment == null) {
			return new ResponseEntity<>(HttpStatus.NOT_FOUND);
		}

		_checkEnvironmentActivationPermission(environment, jwt);

		JSONArray jsonArray = new JSONArray();

		// The offline activation bundle is built from the same entitled
		// products. A subscription listed here is still dropped from the
		// package when no release of it matches the requested DXP version.

		for (EntitledProduct entitledProduct :
				_getEntitledProducts(_getActiveEntitlements(environment))) {

			Entitlement entitlement = entitledProduct.getEntitlement();
			Product product = entitledProduct.getProduct();

			jsonArray.put(
				new JSONObject(
				).put(
					"entitlementId", entitlement.getEntitlementId()
				).put(
					"name", CommerceProductUtil.getName(product)
				).put(
					"productExternalReferenceCode",
					product.getExternalReferenceCode()
				));
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"subscriptions", jsonArray
		);

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	@GetMapping(
		"/projects/{projectExternalReferenceCode}/entitlements/disaster-recovery"
	)
	public ResponseEntity<String> getProjectsEntitlementsDisasterRecovery(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode)
		throws Exception {

		Project project = _environmentActivationPermission.check(
			jwt, projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException();
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"hasDisasterRecoveryEntitlement",
			_entitlementService.hasActiveEntitlement(
				projectExternalReferenceCode,
				EntitlementConstants.NAME_DISASTER_RECOVERY)
		);

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	@GetMapping(
		"/projects/{projectExternalReferenceCode}/environments/activation-codes"
	)
	public ResponseEntity<String> getProjectsEnvironmentsActivationCodes(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode)
		throws Exception {

		Project project = _environmentActivationPermission.check(
			jwt, projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException();
		}

		JSONArray jsonArray = new JSONArray();

		for (EnvironmentQuota environmentQuota :
				_environmentQuotaService.getEnvironmentQuotas(
					projectExternalReferenceCode)) {

			JSONArray activationCodesJSONArray = new JSONArray();

			for (Environment environment : environmentQuota.getEnvironments()) {
				activationCodesJSONArray.put(
					_toActivationCodeJSONObject(environment));
			}

			jsonArray.put(
				new JSONObject(
				).put(
					"activationCodes", activationCodesJSONArray
				).put(
					"availableCount", environmentQuota.getAvailableCount()
				).put(
					"maxClusterNodes", environmentQuota.getMaxClusterNodes()
				).put(
					"totalCount", environmentQuota.getTotalCount()
				).put(
					"type", environmentQuota.getType()
				).put(
					"unlimited", environmentQuota.isUnlimited()
				).put(
					"usedCount", environmentQuota.getUsedCount()
				));
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"environmentTypes", jsonArray
		);

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	@GetMapping("/projects/{projectExternalReferenceCode}/environments/offline")
	public ResponseEntity<String> getProjectsEnvironmentsOffline(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode)
		throws Exception {

		Project project = _environmentActivationPermission.check(
			jwt, projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException();
		}

		JSONArray jsonArray = new JSONArray();

		for (Environment environment :
				_environmentService.getOfflineCloudNativeEnvironments(
					projectExternalReferenceCode)) {

			jsonArray.put(
				new JSONObject(
				).put(
					"bundledEntitlementIds",
					new JSONArray(environment.getBundledEntitlementIds())
				).put(
					"environmentId", _getEnvironmentId(environment)
				).put(
					"environmentName", environment.getName()
				).put(
					"requestedVersion", environment.getRequestedVersion()
				).put(
					"type", environment.getType()
				));
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"environments", jsonArray
		);

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	@ExceptionHandler(ActivationCodeAlreadyUsedException.class)
	public ResponseEntity<?> handleException(
		ActivationCodeAlreadyUsedException activationCodeAlreadyUsedException) {

		if (_log.isWarnEnabled()) {
			_log.warn(activationCodeAlreadyUsedException);
		}

		return _toResponseEntity(
			HttpStatus.CONFLICT, "The activation code is already used");
	}

	@ExceptionHandler(AddOnsUnavailableException.class)
	public ResponseEntity<?> handleException(
		AddOnsUnavailableException addOnsUnavailableException) {

		if (_log.isDebugEnabled()) {
			_log.debug(addOnsUnavailableException);
		}

		return new ResponseEntity<>(HttpStatus.UNPROCESSABLE_ENTITY);
	}

	@ExceptionHandler(CloudNativeEntitlementException.class)
	public ResponseEntity<?> handleException(
		CloudNativeEntitlementException cloudNativeEntitlementException) {

		if (_log.isWarnEnabled()) {
			_log.warn(cloudNativeEntitlementException);
		}

		return _toResponseEntity(
			HttpStatus.FORBIDDEN, cloudNativeEntitlementException.getMessage());
	}

	@ExceptionHandler(DisasterRecoveryEntitlementException.class)
	public ResponseEntity<?> handleException(
		DisasterRecoveryEntitlementException
			disasterRecoveryEntitlementException) {

		if (_log.isDebugEnabled()) {
			_log.debug(disasterRecoveryEntitlementException);
		}

		return new ResponseEntity<>(HttpStatus.UNPROCESSABLE_ENTITY);
	}

	@ExceptionHandler(EnvironmentActivationAlreadyRequestedException.class)
	public ResponseEntity<?> handleException(
		EnvironmentActivationAlreadyRequestedException
			environmentActivationAlreadyRequestedException) {

		if (_log.isDebugEnabled()) {
			_log.debug(environmentActivationAlreadyRequestedException);
		}

		return new ResponseEntity<>(HttpStatus.CONFLICT);
	}

	@ExceptionHandler(EnvironmentAlreadyActivatedException.class)
	public ResponseEntity<?> handleException(
		EnvironmentAlreadyActivatedException
			environmentAlreadyActivatedException) {

		if (_log.isWarnEnabled()) {
			_log.warn(environmentAlreadyActivatedException);
		}

		return _toResponseEntity(
			HttpStatus.CONFLICT,
			environmentAlreadyActivatedException.getMessage());
	}

	@ExceptionHandler(EnvironmentProfileEntitlementException.class)
	public ResponseEntity<?> handleException(
		EnvironmentProfileEntitlementException
			environmentProfileEntitlementException) {

		if (_log.isDebugEnabled()) {
			_log.debug(environmentProfileEntitlementException);
		}

		return new ResponseEntity<>(HttpStatus.UNPROCESSABLE_ENTITY);
	}

	@ExceptionHandler(EnvironmentTypeEntitlementException.class)
	public ResponseEntity<?> handleException(
		EnvironmentTypeEntitlementException
			environmentTypeEntitlementException) {

		if (_log.isDebugEnabled()) {
			_log.debug(environmentTypeEntitlementException);
		}

		return new ResponseEntity<>(HttpStatus.UNPROCESSABLE_ENTITY);
	}

	@ExceptionHandler(InvalidEnvironmentAdminsException.class)
	public ResponseEntity<?> handleException(
		InvalidEnvironmentAdminsException invalidEnvironmentAdminsException) {

		if (_log.isWarnEnabled()) {
			_log.warn(invalidEnvironmentAdminsException);
		}

		return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
	}

	@ExceptionHandler(NoSuchActivationCodeException.class)
	public ResponseEntity<?> handleException(
		NoSuchActivationCodeException noSuchActivationCodeException) {

		if (_log.isWarnEnabled()) {
			_log.warn(noSuchActivationCodeException);
		}

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, noSuchActivationCodeException.getMessage());
	}

	@ExceptionHandler(ParseException.class)
	public ResponseEntity<?> handleException(ParseException parseException) {
		if (_log.isWarnEnabled()) {
			_log.warn("Unable to parse the signed JWT", parseException);
		}

		return _toResponseEntity(
			HttpStatus.BAD_REQUEST, "Unable to parse the signed JWT");
	}

	@PatchMapping(
		"/projects/{projectExternalReferenceCode}/environments" +
			"/{environmentExternalReferenceCode}/active"
	)
	public ResponseEntity<?> patchProjectsEnvironmentsActive(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String environmentExternalReferenceCode,
			@PathVariable String projectExternalReferenceCode,
			@RequestBody String json)
		throws Exception {

		Project project =
			_environmentActivationPermission.checkLicenseKeyActivation(
				jwt, projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException();
		}

		if (getRequiredBoolean(new JSONObject(json), "active")) {
			return _toResponseEntity(
				HttpStatus.BAD_REQUEST,
				"An unlinked cloud native environment cannot be linked again");
		}

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				environmentExternalReferenceCode);

		if ((environment == null) ||
			!Objects.equals(
				EnvironmentConstants.OFFERING_CLOUD_NATIVE,
				environment.getOffering()) ||
			!Objects.equals(
				projectExternalReferenceCode,
				environment.getProjectExternalReferenceCode())) {

			return _toResponseEntity(
				HttpStatus.NOT_FOUND,
				"The cloud native environment was not found");
		}

		if (!Objects.equals(
				EnvironmentConstants.ACTIVATION_MODE_ONLINE,
				environment.getActivationMode())) {

			return _toResponseEntity(
				HttpStatus.BAD_REQUEST,
				"Only a cloud native environment that was activated online " +
					"can be unlinked");
		}

		if (!Objects.equals(
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
				environment.getActivationStatus())) {

			return _toResponseEntity(
				HttpStatus.BAD_REQUEST,
				"Only an active cloud native environment can be unlinked");
		}

		return _keyedLock.withLock(
			StringBundler.concat(
				projectExternalReferenceCode, StringPool.POUND,
				EnvironmentConstants.OFFERING_CLOUD_NATIVE, StringPool.POUND,
				environment.getType()),
			() -> {
				Environment lockedEnvironment =
					_environmentService.fetchEnvironmentByExternalReferenceCode(
						environmentExternalReferenceCode);

				if ((lockedEnvironment == null) ||
					!Objects.equals(
						lockedEnvironment.getActivationStatus(),
						EnvironmentConstants.ACTIVATION_STATUS_ACTIVE)) {

					return _toResponseEntity(
						HttpStatus.CONFLICT,
						"The cloud native environment was already unlinked");
				}

				_environmentService.updateEnvironmentActivationStatus(
					EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, null,
					lockedEnvironment.getId());

				if (_log.isInfoEnabled()) {
					_log.info(
						StringBundler.concat(
							"Unlinked cloud native environment ",
							_getEnvironmentId(lockedEnvironment),
							" for project ", projectExternalReferenceCode));
				}

				return new ResponseEntity<>(HttpStatus.NO_CONTENT);
			});
	}

	@PostMapping("/environments/{environmentId}/activation")
	public ResponseEntity<Void> postEnvironmentsActivation(
			@PathVariable String environmentId, @RequestBody String body)
		throws Exception {

		SignedJWT signedJWT = SignedJWT.parse(body);

		_jwtSignatureValidator.validateSignature(signedJWT);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		_activateEnvironment(
			jwtClaimsSet.getStringClaim("activationCode"),
			EnvironmentConstants.ACTIVATION_MODE_ONLINE, environmentId,
			jwtClaimsSet.getStringClaim("environmentName"),
			jwtClaimsSet.getStringClaim("publicKey"));

		return new ResponseEntity<>(HttpStatus.OK);
	}

	@PostMapping("/environments/activation-request")
	public ResponseEntity<Void> postEnvironmentsActivationRequest(
			@AuthenticationPrincipal Jwt jwt, @RequestBody String json)
		throws Exception {

		JSONObject jsonObject = new JSONObject(json);

		String environmentProfile = jsonObject.optString("environmentProfile");

		String projectExternalReferenceCode = jsonObject.optString(
			"projectExternalReferenceCode");

		Project project = _environmentActivationPermission.check(
			jwt, projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException();
		}

		long contractId = _checkEnvironmentProfileEntitlement(
			environmentProfile, projectExternalReferenceCode);

		_cloudActivationRequestService.addActivationRequest(
			project.getAccountId(), project.getAccountExternalReferenceCode(),
			contractId, environmentProfile, jsonObject,
			projectExternalReferenceCode);

		return new ResponseEntity<>(HttpStatus.OK);
	}

	@PostMapping("/environments/{environmentId}/manifest")
	public ResponseEntity<String> postEnvironmentsManifest(
			@PathVariable String environmentId, @RequestBody String body)
		throws Exception {

		Environment environment = _getEnvironment(body, environmentId);

		String dxpVersion = _getDXPVersion(body);

		if (Validator.isNull(dxpVersion)) {
			return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
		}

		if (Validator.isNull(
				ProductVersion.extractQuarterlyPatchRelease(dxpVersion))) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"DXP version " + dxpVersion + " is not supported");
		}

		if (_log.isInfoEnabled()) {
			_log.info(
				"Retrieving entitlements for environment " + environmentId);
		}

		JSONObject jsonObject = _getManifestJSONObject(
			dxpVersion, Collections.emptySet(), environment);

		return ResponseEntity.ok(jsonObject.toString());
	}

	@PostMapping("/environments/{environmentId}/manual-activation")
	public ResponseEntity<Void> postEnvironmentsManualActivation(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String environmentId, @RequestBody String json)
		throws Exception {

		_adminPermission.check(jwt);

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				environmentId);

		if (environment == null) {
			return new ResponseEntity<>(HttpStatus.NOT_FOUND);
		}

		if (!_manualActivationOfferings.contains(environment.getOffering())) {
			return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
		}

		if (!Objects.equals(
				environment.getActivationStatus(),
				EnvironmentConstants.ACTIVATION_STATUS_PENDING)) {

			throw new EnvironmentAlreadyActivatedException(environmentId);
		}

		JSONObject jsonObject = new JSONObject(json);

		_environmentService.updateEnvironmentActivationStatus(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
			jsonObject.optString("hostName"), environment.getId());

		if (_log.isInfoEnabled()) {
			_log.info("Manually activating environment " + environmentId);
		}

		return new ResponseEntity<>(HttpStatus.OK);
	}

	@PostMapping("/environments/offline-activation")
	public ResponseEntity<String> postEnvironmentsOfflineActivation(
			@RequestBody String json)
		throws Exception {

		JSONObject jsonObject = new JSONObject(json);

		String activationCode = jsonObject.optString("activationCode");
		String token = jsonObject.optString(
			"token"
		).replaceAll(
			"\\s", ""
		);

		if (Validator.isNull(activationCode) || Validator.isNull(token)) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"The activation code and the offline activation token are " +
					"required");
		}

		HttpStatus httpStatus = _validateOfflineActivationToken(token);

		if (httpStatus != HttpStatus.OK) {
			return new ResponseEntity<>(httpStatus);
		}

		SignedJWT signedJWT = SignedJWT.parse(token);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		String environmentId = jwtClaimsSet.getStringClaim("environmentID");

		_activateEnvironment(
			activationCode, EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
			environmentId, jwtClaimsSet.getStringClaim("environmentName"),
			jwtClaimsSet.getStringClaim("publicKey"));

		JSONObject responseJSONObject = new JSONObject(
		).put(
			"environmentId", environmentId
		);

		return new ResponseEntity<>(
			responseJSONObject.toString(), HttpStatus.OK);
	}

	@PostMapping("/environments/{environmentId}/offline-activation-bundle")
	public ResponseEntity<StreamingResponseBody>
			postEnvironmentsOfflineActivationBundle(
				@AuthenticationPrincipal Jwt jwt,
				@PathVariable String environmentId, @RequestBody String json)
		throws Exception {

		JSONObject jsonObject = new JSONObject(json);

		String dxpVersion = jsonObject.optString("dxpVersion");

		if (Validator.isNull(dxpVersion)) {
			return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
		}

		Environment environment =
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				environmentId);

		if (environment == null) {
			return new ResponseEntity<>(HttpStatus.NOT_FOUND);
		}

		_checkEnvironmentActivationPermission(environment, jwt);

		if (!_productVersionService.isQuarterlyPatchVersion(
				LicenseKeyGenerationConstants.PRODUCT_GROUP_DXP, dxpVersion)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"DXP version " + dxpVersion + " is not supported");
		}

		Set<Long> entitlementIds = _toLongs(
			jsonObject.optJSONArray("entitlementIds"));

		Set<Long> bundledEntitlementIds = _getBundledEntitlementIds(
			entitlementIds, environment);

		if (!bundledEntitlementIds.containsAll(entitlementIds)) {
			Set<Long> unentitledEntitlementIds = new LinkedHashSet<>(
				entitlementIds);

			unentitledEntitlementIds.removeAll(bundledEntitlementIds);

			throw new ResponseStatusException(
				HttpStatus.FORBIDDEN,
				"The environment is not entitled to subscriptions " +
					unentitledEntitlementIds);
		}

		Path path = _createOfflineActivationBundle(
			dxpVersion, entitlementIds, environment);

		try {
			_environmentService.updateEnvironmentOfflineBundle(
				bundledEntitlementIds, environment.getId(), dxpVersion);
		}
		catch (Exception exception) {
			Files.deleteIfExists(path);

			throw exception;
		}

		HttpHeaders httpHeaders = new HttpHeaders();

		httpHeaders.setContentDisposition(
			ContentDisposition.attachment(
			).filename(
				StringBundler.concat(
					environmentId, "-", dxpVersion,
					"-offline-activation-bundle.zip")
			).build());
		httpHeaders.setContentLength(Files.size(path));
		httpHeaders.setContentType(MediaType.APPLICATION_OCTET_STREAM);

		return new ResponseEntity<>(
			outputStream -> {
				try {
					Files.copy(path, outputStream);
				}
				finally {
					Files.deleteIfExists(path);
				}
			},
			httpHeaders, HttpStatus.OK);
	}

	@PostMapping("/environments/offline-activation/token-validation")
	public ResponseEntity<Void>
		postEnvironmentsOfflineActivationTokenValidation(
			@RequestBody String json) {

		JSONObject jsonObject = new JSONObject(json);

		return new ResponseEntity<>(
			_validateOfflineActivationToken(
				jsonObject.optString(
					"token"
				).replaceAll(
					"\\s", ""
				)));
	}

	@PostMapping(
		"/products/{externalReferenceCode}/virtual-entry/{virtualEntryId}/download"
	)
	public ResponseEntity<StreamingResponseBody>
			postProductsVirtualEntryDownload(
				@PathVariable String externalReferenceCode,
				@PathVariable long virtualEntryId, @RequestBody String body)
		throws Exception {

		Product product = _commerceProductService.fetchProduct(
			externalReferenceCode);

		if (product == null) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, "The product was not found");
		}

		if (!_hasAddOn(product, body)) {
			throw new ResponseStatusException(
				HttpStatus.FORBIDDEN,
				"The environment is not entitled to the product");
		}

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(
					product.getProductId(), virtualEntryId);

		if (productVirtualSettingsFileEntry == null) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND,
				"The product virtual settings file entry was not found");
		}

		HttpResponse<InputStream> httpResponse =
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				productVirtualSettingsFileEntry.getSrc());

		HttpHeaders httpHeaders = new HttpHeaders();

		httpHeaders.setAccessControlExposeHeaders(
			Collections.singletonList(HttpHeaders.CONTENT_DISPOSITION));
		httpHeaders.setContentDispositionFormData(
			"attachment",
			_getFileName(
				externalReferenceCode, productVirtualSettingsFileEntry));
		httpHeaders.setContentType(
			_getMediaType(
				httpResponse.headers(
				).allValues(
					HttpHeaders.CONTENT_TYPE
				)));

		return new ResponseEntity<>(
			outputStream -> {
				try (InputStream inputStream = httpResponse.body()) {
					inputStream.transferTo(outputStream);
				}
			},
			httpHeaders, HttpStatus.OK);
	}

	@PostMapping(
		"/projects/{projectExternalReferenceCode}/environments/activation-codes"
	)
	public ResponseEntity<String> postProjectsEnvironmentsActivationCodes(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode,
			@RequestBody String json)
		throws Exception {

		Project project = _environmentActivationPermission.check(
			jwt, projectExternalReferenceCode);

		if (project == null) {
			throw new ProjectNotFoundException();
		}

		JSONObject jsonObject = new JSONObject(json);

		String type = jsonObject.optString("type");

		if (!EnvironmentConstants.types.contains(type)) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"The environment type is not recognized");
		}

		Environment environment = _keyedLock.withLock(
			StringBundler.concat(
				projectExternalReferenceCode, StringPool.POUND,
				EnvironmentConstants.OFFERING_CLOUD_NATIVE, StringPool.POUND,
				type),
			() -> {
				EnvironmentQuota environmentQuota =
					_environmentQuotaService.getEnvironmentQuota(
						projectExternalReferenceCode, type);

				if (!environmentQuota.isAvailable()) {
					throw new EnvironmentTypeEntitlementException(
						projectExternalReferenceCode, type);
				}

				return _environmentService.addPendingEnvironment(
					project.getAccountId(), ActivationCodeUtil.generate(),
					_getContractExternalReferenceCode(
						environmentQuota.getContractId()),
					EnvironmentConstants.OFFERING_CLOUD_NATIVE,
					projectExternalReferenceCode, type, 0);
			});

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Generated a ", type,
					" cloud native activation code for project ",
					projectExternalReferenceCode));
		}

		JSONObject activationCodeJSONObject = _toActivationCodeJSONObject(
			environment);

		activationCodeJSONObject.put("type", environment.getType());

		return new ResponseEntity<>(
			activationCodeJSONObject.toString(), HttpStatus.OK);
	}

	private void _activateEnvironment(
			String activationCode, String activationMode, String environmentId,
			String environmentName, String publicKey)
		throws Exception {

		// The object does not keep the environment ID unique, so the lock
		// stops two activation codes from activating the same environment.
		// The lock is in process, which is enough while LCP.json runs one
		// instance of this client extension.

		_keyedLock.withLock(
			StringBundler.concat(
				EnvironmentConstants.OFFERING_CLOUD_NATIVE, StringPool.POUND,
				environmentId),
			() -> _activateUnlockedEnvironment(
				activationCode, activationMode, environmentId, environmentName,
				publicKey));
	}

	private void _activateUnlockedEnvironment(
			String activationCode, String activationMode, String environmentId,
			String environmentName, String publicKey)
		throws Exception {

		Environment activatedEnvironment =
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				environmentId);

		if (activatedEnvironment != null) {
			if (Objects.equals(
					activationMode,
					EnvironmentConstants.ACTIVATION_MODE_ONLINE) &&
				_isActivatedOnline(
					activationCode, activatedEnvironment, publicKey)) {

				if (_log.isInfoEnabled()) {
					_log.info(
						StringBundler.concat(
							"Environment ", environmentId,
							" is already activated with the same activation ",
							"code and public key"));
				}

				return;
			}

			throw new EnvironmentAlreadyActivatedException(environmentId);
		}

		Environment environment =
			_environmentService.fetchCloudNativeEnvironmentByActivationCode(
				activationCode);

		if (environment == null) {
			throw new NoSuchActivationCodeException(
				activationCode, environmentId);
		}

		// An unlinked environment keeps its activation code with the inactive
		// status, and that code must not activate an environment again

		if (Objects.equals(
				environment.getActivationStatus(),
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE) ||
			Objects.equals(
				environment.getActivationStatus(),
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE)) {

			throw new ActivationCodeAlreadyUsedException(
				environment.getExternalReferenceCode(), activationCode,
				environmentId);
		}

		_environmentService.updateEnvironmentActivation(
			activationMode, environmentId, environment.getId(), environmentName,
			publicKey);

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Activated ", activationMode, " environment ",
					environmentId, " with name ", environmentName,
					" for project ",
					environment.getProjectExternalReferenceCode()));
		}
	}

	private void _checkEnvironmentActivationPermission(
			Environment environment, Jwt jwt)
		throws Exception {

		String projectExternalReferenceCode =
			environment.getProjectExternalReferenceCode();

		if (Validator.isNull(projectExternalReferenceCode)) {
			throw new PrincipalException();
		}

		_environmentActivationPermission.check(
			jwt, projectExternalReferenceCode);
	}

	private long _checkEnvironmentProfileEntitlement(
			String environmentProfile, String projectExternalReferenceCode)
		throws Exception {

		if (!EnvironmentConstants.profiles.contains(environmentProfile)) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				"The environment profile is not recognized");
		}

		boolean entitled = false;
		Set<Long> contractIds = new HashSet<>();

		for (Entitlement entitlement :
				_entitlementService.getActiveEntitlements(
					projectExternalReferenceCode)) {

			Product product = _fetchProduct(entitlement);

			if (product == null) {
				continue;
			}

			String specificationValue =
				CommerceProductUtil.getSpecificationValue(
					product,
					CommerceProductConstants.
						SPECIFICATION_KEY_PROJECT_ENVIRONMENT_PROFILE);

			if (Validator.isNull(specificationValue) ||
				!Objects.equals(environmentProfile, specificationValue)) {

				continue;
			}

			entitled = true;

			long contractId = entitlement.getContractId();

			if (contractId <= 0) {
				continue;
			}

			contractIds.add(contractId);
		}

		if (!entitled) {
			throw new EnvironmentProfileEntitlementException(
				environmentProfile, projectExternalReferenceCode);
		}

		if (contractIds.size() != 1) {
			if (_log.isWarnEnabled() && (contractIds.size() > 1)) {
				_log.warn(
					StringBundler.concat(
						"Unable to resolve a single contract for project ",
						projectExternalReferenceCode,
						" and environment profile ", environmentProfile));
			}

			return 0;
		}

		Iterator<Long> iterator = contractIds.iterator();

		return iterator.next();
	}

	private Path _createOfflineActivationBundle(
			String dxpVersion, Set<Long> entitlementIds,
			Environment environment)
		throws Exception {

		JSONObject manifestJSONObject = _getManifestJSONObject(
			dxpVersion, entitlementIds, environment);

		Path path = Files.createTempFile("offline-activation-bundle-", ".zip");

		try (ZipOutputStream zipOutputStream = new ZipOutputStream(
				Files.newOutputStream(path))) {

			zipOutputStream.putNextEntry(new ZipEntry("manifest.json"));

			zipOutputStream.write(
				manifestJSONObject.toString(
					2
				).getBytes(
					StandardCharsets.UTF_8
				));

			zipOutputStream.closeEntry();

			JSONArray addOnsJSONArray = manifestJSONObject.optJSONArray(
				"add-ons");

			if (addOnsJSONArray != null) {
				for (int i = 0; i < addOnsJSONArray.length(); i++) {
					_writeAddOn(
						addOnsJSONArray.getJSONObject(i), zipOutputStream);
				}
			}
		}
		catch (Exception exception) {
			Files.deleteIfExists(path);

			throw exception;
		}

		return path;
	}

	private boolean _endsAfter(
		Entitlement entitlement1, Entitlement entitlement2) {

		Instant effectiveEndDateInstant2 =
			entitlement2.getEffectiveEndDateInstant();

		if (effectiveEndDateInstant2 == null) {
			return false;
		}

		Instant effectiveEndDateInstant1 =
			entitlement1.getEffectiveEndDateInstant();

		if (effectiveEndDateInstant1 == null) {
			return true;
		}

		return effectiveEndDateInstant1.isAfter(effectiveEndDateInstant2);
	}

	private Product _fetchProduct(Entitlement entitlement) throws Exception {
		String skuExternalReferenceCode =
			entitlement.getSkuExternalReferenceCode();

		Long productId = _commerceSkuService.fetchProductId(
			skuExternalReferenceCode);

		if (productId == null) {
			_log.error(
				StringBundler.concat(
					"No SKU exists with external reference code ",
					skuExternalReferenceCode, " for entitlement ",
					entitlement.getEntitlementId()));

			return null;
		}

		Product product = _commerceProductService.fetchProduct(productId);

		if (product == null) {
			_log.error(
				StringBundler.concat(
					"No product exists for commerce product ID ", productId,
					" of entitlement ", entitlement.getEntitlementId()));
		}

		return product;
	}

	private List<Entitlement> _filterByEntitlementId(
		List<Entitlement> entitlements, Set<Long> entitlementIds) {

		if (entitlementIds.isEmpty()) {
			return entitlements;
		}

		List<Entitlement> filteredEntitlements = new ArrayList<>();

		for (Entitlement entitlement : entitlements) {
			if (!entitlementIds.contains(entitlement.getEntitlementId())) {
				continue;
			}

			filteredEntitlements.add(entitlement);
		}

		return filteredEntitlements;
	}

	private String _generateAppLicenseXML(
			Date expirationDate, String owner, String productId,
			String productName, Date startDate)
		throws Exception {

		String description = productName + " Cloud Native Environment";
		String licenseEntryType = LicenseConstants.TYPE_ENTERPRISE;
		int licenseVersion = LicenseVersion.getAppLicenseVersion();

		String key = _licenseKeyGenerator.generateKey(
			StringPool.BLANK, StringPool.BLANK, licenseEntryType,
			licenseVersion, productName, productId, _APP_PRODUCT_VERSION, owner,
			0, 0, 0, 0, 0, StringPool.BLANK, description, StringPool.BLANK,
			StringPool.BLANK, StringPool.BLANK, StringPool.BLANK,
			StringPool.BLANK, startDate, expirationDate);

		return _licenseKeyExporter.toXML(
			key, StringPool.BLANK, StringPool.BLANK, licenseEntryType,
			licenseVersion, productName, productId, _APP_PRODUCT_VERSION, owner,
			0, 0, 0, 0, 0, StringPool.BLANK, description, StringPool.BLANK,
			StringPool.BLANK, StringPool.BLANK, StringPool.BLANK,
			StringPool.BLANK, startDate, expirationDate);
	}

	private String _generateDXPLicenseXML(
			String accountName, Date expirationDate, String licenseEntryName,
			String licenseEntryType, int maxClusterNodes, String owner,
			String productName, String productVersion, Date startDate)
		throws Exception {

		String description = "Cloud Native";
		int maxHttpSessions = 0;
		String sizing = "Sizing 4";

		if (Objects.equals(licenseEntryType, LicenseConstants.TYPE_DEVELOPER)) {
			description = licenseEntryName;
			maxHttpSessions =
				LicenseKeyGenerationConstants.DEVELOPER_MAX_HTTP_SESSIONS;
			sizing = StringPool.BLANK;
		}

		int licenseVersion = LicenseVersion.getLicenseVersion(
			productName, productVersion);

		String key = _licenseKeyGenerator.generateKey(
			accountName, licenseEntryName, licenseEntryType, licenseVersion,
			productName, LicenseConstants.PRODUCT_ID_PORTAL, productVersion,
			owner, maxClusterNodes, 0, maxHttpSessions, 0, 0, sizing,
			description, StringPool.BLANK, StringPool.BLANK, StringPool.BLANK,
			StringPool.BLANK, StringPool.BLANK, startDate, expirationDate);

		return _licenseKeyExporter.toXML(
			key, accountName, licenseEntryName, licenseEntryType,
			licenseVersion, productName, LicenseConstants.PRODUCT_ID_PORTAL,
			productVersion, owner, maxClusterNodes, 0, maxHttpSessions, 0, 0,
			sizing, description, StringPool.BLANK, StringPool.BLANK,
			StringPool.BLANK, StringPool.BLANK, StringPool.BLANK, startDate,
			expirationDate);
	}

	private String _getAccountName(Environment environment) throws Exception {
		Account account = _accountService.fetchAccount(
			environment.getAccountEntryId());

		if (account == null) {
			return StringPool.BLANK;
		}

		return account.getName();
	}

	private List<Entitlement> _getActiveEntitlements(Environment environment)
		throws Exception {

		String projectExternalReferenceCode =
			environment.getProjectExternalReferenceCode();

		if (Validator.isNull(projectExternalReferenceCode)) {
			return Collections.emptyList();
		}

		return _entitlementService.getActiveEntitlements(
			projectExternalReferenceCode);
	}

	private JSONArray _getAddOnsJSONArray(
			String dxpPatchProductVersion,
			List<EntitledProduct> entitledProducts)
		throws Exception {

		JSONArray jsonArray = new JSONArray();

		for (EntitledProduct entitledProduct : entitledProducts) {
			Product product = entitledProduct.getProduct();

			ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
				_commerceProductVirtualSettingsService.
					fetchProductVirtualSettingsFileEntry(
						product.getProductId(), dxpPatchProductVersion);

			if (productVirtualSettingsFileEntry == null) {
				_log.error(
					"No package is available for product " +
						product.getExternalReferenceCode());

				continue;
			}

			Entitlement entitlement = entitledProduct.getEntitlement();

			jsonArray.put(
				new JSONObject(
				).put(
					"downloadURL",
					ServletUriComponentsBuilder.fromCurrentContextPath(
					).path(
						"/cloud/products/{externalReferenceCode}" +
							"/virtual-entry/{virtualEntryId}/download"
					).buildAndExpand(
						product.getExternalReferenceCode(),
						productVirtualSettingsFileEntry.getId()
					).toUriString()
				).put(
					"productId", product.getExternalReferenceCode()
				).put(
					"productName", CommerceProductUtil.getName(product)
				).put(
					"sha256Checksum",
					_commerceProductVirtualSettingsService.getSHA256Checksum(
						productVirtualSettingsFileEntry)
				).put(
					"terminationStatus", entitlement.getTerminationStatus()
				).put(
					"version", productVirtualSettingsFileEntry.getVersion()
				).put(
					"virtualEntryId", productVirtualSettingsFileEntry.getId()
				));
		}

		return jsonArray;
	}

	private String _getAggregateLicenseXML(
			JSONArray addOnsJSONArray, String accountName,
			String dxpProductName, String dxpProductVersion,
			Date expirationDate, String licenseEntryName,
			String licenseEntryType, int maxClusterNodes, String owner,
			Date startDate)
		throws Exception {

		List<String> licenseXMLs = new ArrayList<>();

		for (int i = 0; i < addOnsJSONArray.length(); i++) {
			JSONObject addOnJSONObject = addOnsJSONArray.getJSONObject(i);

			licenseXMLs.add(
				_generateAppLicenseXML(
					expirationDate, accountName,
					addOnJSONObject.getString("productId"),
					addOnJSONObject.getString("productName"), startDate));
		}

		licenseXMLs.add(
			_generateDXPLicenseXML(
				accountName, expirationDate, licenseEntryName, licenseEntryType,
				maxClusterNodes, owner, dxpProductName, dxpProductVersion,
				startDate));

		String licenseXML = _licenseKeyExporter.aggregateXMLs(
			licenseXMLs.toArray(new String[0]));

		Base64.Encoder encoder = Base64.getEncoder();

		return encoder.encodeToString(
			licenseXML.getBytes(StandardCharsets.UTF_8));
	}

	private Set<Long> _getBundledEntitlementIds(
			Set<Long> entitlementIds, Environment environment)
		throws Exception {

		Set<Long> bundledEntitlementIds = new LinkedHashSet<>();

		for (EntitledProduct entitledProduct :
				_getEntitledProducts(
					_filterByEntitlementId(
						_getActiveEntitlements(environment), entitlementIds))) {

			Entitlement entitlement = entitledProduct.getEntitlement();

			bundledEntitlementIds.add(entitlement.getEntitlementId());
		}

		return bundledEntitlementIds;
	}

	private String _getContractExternalReferenceCode(long contractId)
		throws Exception {

		if (contractId <= 0) {
			return null;
		}

		Contract contract = _contractService.fetchContract(contractId);

		if (contract == null) {
			return null;
		}

		return contract.getExternalReferenceCode();
	}

	private String _getDXPVersion(String body) throws Exception {
		SignedJWT signedJWT = SignedJWT.parse(body);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		return jwtClaimsSet.getStringClaim("dxpVersion");
	}

	private List<EntitledProduct> _getEntitledProducts(
			List<Entitlement> entitlements)
		throws Exception {

		Map<String, EntitledProduct> entitledProducts = new LinkedHashMap<>();

		for (Entitlement entitlement : entitlements) {
			Product product = _fetchProduct(entitlement);

			if ((product == null) || !_isCloudEnabled(product)) {
				continue;
			}

			String externalReferenceCode = product.getExternalReferenceCode();

			EntitledProduct entitledProduct = entitledProducts.get(
				externalReferenceCode);

			// A product entitled more than once reports the entitlement that
			// is furthest from termination, so the manifest never calls a
			// subscription terminated while the customer still holds it.

			if ((entitledProduct != null) &&
				(_getTerminationStatusRank(entitledProduct.getEntitlement()) <=
					_getTerminationStatusRank(entitlement))) {

				continue;
			}

			entitledProducts.put(
				externalReferenceCode,
				new EntitledProduct(entitlement, product));
		}

		return new ArrayList<>(entitledProducts.values());
	}

	private Environment _getEnvironment(String body, String environmentId)
		throws Exception {

		Environment environment =
			_environmentService.fetchCloudNativeEnvironmentByEnvironmentId(
				environmentId);

		if (environment == null) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, "The environment was not found");
		}

		_jwtSignatureValidator.validateSignature(
			environment.getPublicKey(), SignedJWT.parse(body));

		return environment;
	}

	private String _getEnvironmentId(Environment environment) {
		if (Validator.isNotNull(environment.getExternalEnvironmentId())) {
			return environment.getExternalEnvironmentId();
		}

		return environment.getExternalReferenceCode();
	}

	private String _getFileName(
		String externalReferenceCode,
		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry) {

		String src = productVirtualSettingsFileEntry.getSrc();

		if (Validator.isNotNull(src)) {
			String fileName = src.substring(src.lastIndexOf('/') + 1);

			int index = fileName.indexOf('?');

			if (index != -1) {
				fileName = fileName.substring(0, index);
			}

			if (fileName.endsWith(".lpkg")) {
				return fileName;
			}
		}

		return externalReferenceCode + ".lpkg";
	}

	private JSONObject _getManifestJSONObject(
			String dxpVersion, Set<Long> entitlementIds,
			Environment environment)
		throws Exception {

		List<Entitlement> entitlements = _getActiveEntitlements(environment);

		Entitlement cloudNativeEntitlement = null;

		for (Entitlement entitlement : entitlements) {
			if (!Objects.equals(
					EntitlementConstants.NAME_CLOUD_NATIVE,
					entitlement.getName()) ||
				((cloudNativeEntitlement != null) &&
				 !_endsAfter(entitlement, cloudNativeEntitlement))) {

				continue;
			}

			cloudNativeEntitlement = entitlement;
		}

		if (cloudNativeEntitlement == null) {
			throw new CloudNativeEntitlementException(
				_getEnvironmentId(environment));
		}

		Instant nowInstant = Instant.now();

		Date expirationDate = _toDate(
			cloudNativeEntitlement.getEffectiveEndDateInstant(),
			nowInstant.plusMillis(Time.YEAR));
		Date startDate = _toDate(
			cloudNativeEntitlement.getStartDateInstant(), nowInstant);

		int maxClusterNodes = ClusterNodesUtil.getMaxClusterNodes(
			entitlements, environment.getType());

		// The caller chooses which subscriptions the package covers. The rest
		// of the manifest still reads every entitlement, since the term and
		// the cluster size belong to the environment rather than to the
		// add-ons that were picked.

		JSONArray addOnsJSONArray = _getAddOnsJSONArray(
			ProductVersion.extractQuarterlyPatchRelease(dxpVersion),
			_getEntitledProducts(
				_filterByEntitlementId(entitlements, entitlementIds)));

		String licenseEntryName = "DXP Development";
		String licenseEntryType = LicenseConstants.TYPE_DEVELOPER;
		String productName = "DXP Development";

		if (Objects.equals(
				environment.getType(), EnvironmentConstants.TYPE_PRODUCTION)) {

			licenseEntryName = "DXP Production (Virtual Cluster)";
			licenseEntryType = LicenseConstants.TYPE_VIRTUAL_CLUSTER;
			productName = "DXP Production";
		}
		else if (Objects.equals(
					environment.getType(), EnvironmentConstants.TYPE_UAT)) {

			licenseEntryName = "DXP UAT (Virtual Cluster)";
			licenseEntryType = LicenseConstants.TYPE_VIRTUAL_CLUSTER;
			productName = "DXP UAT";
		}

		return new JSONObject(
		).put(
			"add-ons", addOnsJSONArray
		).put(
			"dxpTerminationStatus",
			cloudNativeEntitlement.getTerminationStatus()
		).put(
			"licenseXML",
			_getAggregateLicenseXML(
				addOnsJSONArray, _getAccountName(environment), productName,
				ProductVersion.extractQuarterlyRelease(dxpVersion),
				expirationDate, licenseEntryName, licenseEntryType,
				maxClusterNodes, _getEnvironmentId(environment), startDate)
		).put(
			"maxClusterNodes", maxClusterNodes
		);
	}

	private MediaType _getMediaType(List<String> contentTypes) {
		if (contentTypes.isEmpty()) {
			return MediaType.APPLICATION_OCTET_STREAM;
		}

		return MediaType.parseMediaType(contentTypes.get(0));
	}

	private int _getTerminationStatusRank(Entitlement entitlement) {
		List<String> terminationStatuses =
			EntitlementConstants.terminationStatuses;

		int index = terminationStatuses.indexOf(
			entitlement.getTerminationStatus());

		if (index < 0) {
			return terminationStatuses.size();
		}

		return index;
	}

	private boolean _hasAddOn(Product product, String body) throws Exception {
		SignedJWT signedJWT = SignedJWT.parse(body);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		Environment environment = _getEnvironment(
			body, jwtClaimsSet.getStringClaim("environmentID"));

		JSONArray addOnsJSONArray = _getAddOnsJSONArray(
			StringPool.BLANK,
			_getEntitledProducts(_getActiveEntitlements(environment)));

		for (int i = 0; i < addOnsJSONArray.length(); i++) {
			JSONObject addOnJSONObject = addOnsJSONArray.getJSONObject(i);

			if (Objects.equals(
					addOnJSONObject.getString("productId"),
					product.getExternalReferenceCode())) {

				return true;
			}
		}

		if (_log.isWarnEnabled()) {
			_log.warn(
				StringBundler.concat(
					"Environment ", _getEnvironmentId(environment),
					" is not entitled to product ",
					product.getExternalReferenceCode()));
		}

		return false;
	}

	private boolean _isActivatedOnline(
		String activationCode, Environment environment, String publicKey) {

		if (Validator.isNull(activationCode) || Validator.isNull(publicKey)) {
			return false;
		}

		if (Objects.equals(environment.getActivationCode(), activationCode) &&
			Objects.equals(
				environment.getActivationMode(),
				EnvironmentConstants.ACTIVATION_MODE_ONLINE) &&
			Objects.equals(
				environment.getActivationStatus(),
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE) &&
			JWTSignatureValidator.equalsPublicKey(
				environment.getPublicKey(), publicKey)) {

			return true;
		}

		return false;
	}

	private boolean _isCloudEnabled(Product product) {
		return GetterUtil.getBoolean(
			CommerceProductUtil.getSpecificationValue(
				product,
				CommerceProductConstants.SPECIFICATION_KEY_CLOUD_ENABLED));
	}

	private JSONObject _toActivationCodeJSONObject(Environment environment) {
		return new JSONObject(
		).put(
			"activationCode", environment.getActivationCode()
		).put(
			"activationStatus", environment.getActivationStatus()
		).put(
			"environmentId", _getEnvironmentId(environment)
		).put(
			"environmentName", environment.getName()
		);
	}

	private Date _toDate(Instant instant, Instant defaultInstant) {
		if (instant == null) {
			instant = defaultInstant;
		}

		return Date.from(instant.truncatedTo(ChronoUnit.SECONDS));
	}

	private Set<Long> _toLongs(JSONArray jsonArray) {
		Set<Long> longs = new LinkedHashSet<>();

		if (jsonArray == null) {
			return longs;
		}

		for (int i = 0; i < jsonArray.length(); i++) {
			longs.add(jsonArray.getLong(i));
		}

		return longs;
	}

	private ResponseEntity<ProblemDetail> _toResponseEntity(
		HttpStatus httpStatus, String detail) {

		return new ResponseEntity<>(
			ProblemDetail.forStatusAndDetail(httpStatus, detail), httpStatus);
	}

	private HttpStatus _validateOfflineActivationToken(String token) {
		try {
			SignedJWT signedJWT = SignedJWT.parse(token);

			JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

			if (Validator.isNull(
					jwtClaimsSet.getStringClaim("environmentID"))) {

				if (_log.isWarnEnabled()) {
					_log.warn(
						"The offline activation token is missing the " +
							"environment ID");
				}

				return HttpStatus.BAD_REQUEST;
			}

			_jwtSignatureValidator.validateSignature(signedJWT);
		}
		catch (ExpiredActivationTokenException
					expiredActivationTokenException) {

			if (_log.isWarnEnabled()) {
				_log.warn(
					"The offline activation token has expired",
					expiredActivationTokenException);
			}

			return HttpStatus.GONE;
		}
		catch (ParseException | PrincipalException exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to verify the offline activation token", exception);
			}

			return HttpStatus.BAD_REQUEST;
		}

		return HttpStatus.OK;
	}

	private void _writeAddOn(
			JSONObject addOnJSONObject, ZipOutputStream zipOutputStream)
		throws Exception {

		String externalReferenceCode = addOnJSONObject.optString("productId");

		Product product = _commerceProductService.fetchProduct(
			externalReferenceCode);

		if (product == null) {
			throw new AddOnsUnavailableException(
				"No product exists for external reference code " +
					externalReferenceCode);
		}

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(
					product.getProductId(),
					addOnJSONObject.optLong("virtualEntryId"));

		if (productVirtualSettingsFileEntry == null) {
			throw new AddOnsUnavailableException(
				"No package is available for product " + externalReferenceCode);
		}

		HttpResponse<InputStream> httpResponse =
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				productVirtualSettingsFileEntry.getSrc());

		String fileName = _getFileName(
			externalReferenceCode, productVirtualSettingsFileEntry);

		zipOutputStream.putNextEntry(new ZipEntry("add-ons/" + fileName));

		try (InputStream inputStream = httpResponse.body()) {
			inputStream.transferTo(zipOutputStream);
		}

		zipOutputStream.closeEntry();
	}

	private static final String _APP_PRODUCT_VERSION = "1";

	private static final Log _log = LogFactory.getLog(
		CloudRestController.class);

	private static final Set<String> _manualActivationOfferings = Set.of(
		EnvironmentConstants.OFFERING_ANALYTICS_CLOUD,
		EnvironmentConstants.OFFERING_PAAS, EnvironmentConstants.OFFERING_SAAS);

	@Autowired
	private AccountService _accountService;

	@Autowired
	private AdminPermission _adminPermission;

	@Autowired
	private CloudActivationRequestService _cloudActivationRequestService;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private ContractService _contractService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private EnvironmentActivationPermission _environmentActivationPermission;

	@Autowired
	private EnvironmentQuotaService _environmentQuotaService;

	@Autowired
	private EnvironmentService _environmentService;

	@Autowired
	private JWTSignatureValidator _jwtSignatureValidator;

	@Autowired
	private KeyedLock _keyedLock;

	@Autowired
	private LicenseKeyExporter _licenseKeyExporter;

	@Autowired
	private LicenseKeyGenerator _licenseKeyGenerator;

	@Autowired
	private ProductVersionService _productVersionService;

	private static class EntitledProduct {

		public EntitledProduct(Entitlement entitlement, Product product) {
			_entitlement = entitlement;
			_product = product;
		}

		public Entitlement getEntitlement() {
			return _entitlement;
		}

		public Product getProduct() {
			return _product;
		}

		private final Entitlement _entitlement;
		private final Product _product;

	}

}