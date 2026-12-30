/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.LicenseVersion;
import com.liferay.one.constants.ProductVersion;
import com.liferay.one.exception.ExpiredActivationTokenException;
import com.liferay.one.exception.InvalidDXPRequestException;
import com.liferay.one.exception.InvalidSignatureException;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Environment;
import com.liferay.one.model.EnvironmentQuota;
import com.liferay.one.model.Project;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentClusterService;
import com.liferay.one.service.EnvironmentQuotaService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.service.LicenseKeyGenerateFormService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.util.ActivationCodeUtil;
import com.liferay.one.util.CommerceProductUtil;
import com.liferay.one.util.JWTSignatureValidator;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.kernel.util.Validator;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import jakarta.servlet.http.HttpServletRequest;

import java.io.InputStream;

import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import java.text.ParseException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * @author Amos Fong
 */
@RestController
public class DXPEnvironmentsRestController extends OneBaseRestController {

	@GetMapping("/projects/{projectExternalReferenceCode}/dxp/activation-codes")
	public ResponseEntity<String> getProjectsDXPActivationCodes(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode)
		throws Exception {

		_checkProject(jwt, projectExternalReferenceCode);

		List<Entitlement> entitlements =
			_entitlementService.getActiveEntitlements(
				projectExternalReferenceCode);

		JSONArray jsonArray = new JSONArray();

		for (EnvironmentQuota environmentQuota :
				_environmentQuotaService.getDXPEnvironmentQuotas(
					entitlements, projectExternalReferenceCode)) {

			JSONArray activationCodesJSONArray = new JSONArray();

			for (Environment environment : environmentQuota.getEnvironments()) {
				JSONObject activationCodeJSONObject =
					_toActivationCodeJSONObject(environment);

				if (_adminPermission.contains(jwt)) {
					activationCodeJSONObject.put(
						"lastHeartbeatAt",
						Objects.toString(
							environment.getLastHeartbeatAtInstant(), null)
					).put(
						"productVersion", environment.getProductVersion()
					);
				}

				activationCodesJSONArray.put(activationCodeJSONObject);
			}

			JSONObject environmentTypeJSONObject = new JSONObject(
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
			);

			Entitlement dxpEntitlement = _getDXPEntitlement(
				entitlements, environmentQuota.getType());

			if (dxpEntitlement != null) {
				environmentTypeJSONObject.put(
					"endDate",
					Objects.toString(
						dxpEntitlement.getEffectiveEndDateInstant(), null)
				).put(
					"startDate",
					Objects.toString(dxpEntitlement.getStartDateInstant(), null)
				);
			}

			jsonArray.put(environmentTypeJSONObject);
		}

		JSONObject jsonObject = new JSONObject(
		).put(
			"environmentTypes", jsonArray
		);

		return new ResponseEntity<>(jsonObject.toString(), HttpStatus.OK);
	}

	@ExceptionHandler(InvalidDXPRequestException.class)
	public ResponseEntity<?> handleException(
		InvalidDXPRequestException invalidDXPRequestException) {

		return _toResponseEntity(
			HttpStatus.BAD_REQUEST, invalidDXPRequestException.getMessage(),
			invalidDXPRequestException);
	}

	@ExceptionHandler(ParseException.class)
	public ResponseEntity<?> handleException(ParseException parseException) {
		if (_log.isWarnEnabled()) {
			_log.warn("Unable to parse the signed JWT", parseException);
		}

		return _toResponseEntity(
			HttpStatus.BAD_REQUEST, "Unable to parse the signed JWT");
	}

	@ExceptionHandler(
		{ExpiredActivationTokenException.class, InvalidSignatureException.class}
	)
	public ResponseEntity<?> handleException(
		PrincipalException principalException) {

		return _toResponseEntity(
			HttpStatus.UNAUTHORIZED, principalException.getMessage(),
			principalException);
	}

	@PatchMapping(
		"/projects/{projectExternalReferenceCode}/dxp/environments" +
			"/{environmentExternalReferenceCode}/active"
	)
	public ResponseEntity<?> patchProjectsDXPEnvironmentsActive(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String environmentExternalReferenceCode,
			@PathVariable String projectExternalReferenceCode,
			@RequestBody String json)
		throws Exception {

		_checkProject(jwt, projectExternalReferenceCode);

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				environmentExternalReferenceCode);

		if ((environment == null) ||
			!Objects.equals(
				EnvironmentConstants.OFFERING_DXP, environment.getOffering()) ||
			!Objects.equals(
				projectExternalReferenceCode,
				environment.getProjectExternalReferenceCode())) {

			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The DXP environment was not found");
		}

		if (!getRequiredBoolean(new JSONObject(json), "active")) {
			return _keyedLock.withLock(
				_getActivationCodeLockKey(environment.getActivationCode()),
				() -> _deactivate(environmentExternalReferenceCode));
		}

		if (_isDeveloper(environment)) {
			return _keyedLock.withLock(
				_getActivationCodeLockKey(environment.getActivationCode()),
				() -> _reactivate(environmentExternalReferenceCode));
		}

		return _keyedLock.withLock(
			_getEnvironmentTypeLockKey(
				projectExternalReferenceCode, environment.getType()),
			() -> _reactivate(environmentExternalReferenceCode));
	}

	@PostMapping("/dxp/installations/{installationId}/activation")
	public ResponseEntity<?> postDXPInstallationsActivation(
			@PathVariable String installationId, @RequestBody String body)
		throws Exception {

		SignedJWT signedJWT = SignedJWT.parse(body);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		String activationCode = jwtClaimsSet.getStringClaim("activationCode");
		String publicKey = jwtClaimsSet.getStringClaim("publicKey");

		if (Validator.isNull(activationCode) ||
			Validator.isNull(installationId) || Validator.isNull(publicKey)) {

			throw new InvalidDXPRequestException(
				"The request is missing a required value");
		}

		_jwtSignatureValidator.validateSignature(signedJWT);

		_validateInstallationId(installationId, jwtClaimsSet);
		_validateInstallationPublicKey(installationId, publicKey);

		return _keyedLock.withLock(
			_getActivationCodeLockKey(activationCode),
			() -> _activateOnline(
				activationCode, installationId, jwtClaimsSet, publicKey));
	}

	@PostMapping("/dxp/installations/{installationId}/manifest")
	public ResponseEntity<?> postDXPInstallationsManifest(
			@PathVariable String installationId, @RequestBody String body,
			HttpServletRequest httpServletRequest)
		throws Exception {

		JSONObject logJSONObject = new JSONObject(
		).put(
			"installationId", installationId
		).put(
			"requestDate",
			ChronoUnit.MICROS.between(Instant.EPOCH, Instant.now())
		);

		httpServletRequest.setAttribute(
			DXPManifestAPILogInterceptor.LOG_JSON_OBJECT, logJSONObject);

		SignedJWT signedJWT = SignedJWT.parse(body);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		String bootId = jwtClaimsSet.getStringClaim("bootId");
		String dxpVersion = jwtClaimsSet.getStringClaim("dxpVersion");

		if (Validator.isNull(bootId) || Validator.isNull(dxpVersion) ||
			Validator.isNull(installationId)) {

			throw new InvalidDXPRequestException(
				"The request is missing a required value");
		}

		logJSONObject.put(
			"additionalData", _getAdditionalData(jwtClaimsSet)
		).put(
			"bootId", bootId
		).put(
			"clusterNodeCount", jwtClaimsSet.getIntegerClaim("clusterNodeCount")
		).put(
			"dxpVersion", dxpVersion
		).put(
			"hostName", jwtClaimsSet.getStringClaim("hostName")
		);

		Long startTime = jwtClaimsSet.getLongClaim("startTime");

		if (startTime != null) {
			logJSONObject.put(
				"startTime", TimeUnit.MILLISECONDS.toMicros(startTime));
		}

		_validateInstallationId(installationId, jwtClaimsSet);

		_validateDXPVersion(dxpVersion);

		Environment environment = null;

		List<Environment> developerEnvironments = _getDeveloperEnvironments(
			jwtClaimsSet.getStringClaim("activationCode"));

		if (developerEnvironments.isEmpty()) {
			environment = _getSigningEnvironment(
				false, installationId, signedJWT);
		}
		else {
			environment = _getDeveloperEnvironment(
				developerEnvironments, installationId, signedJWT);
		}

		if (environment == null) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The installation is not registered");
		}

		logJSONObject.put(
			"accountEntryId", environment.getAccountEntryId()
		).put(
			"environmentExternalReferenceCode",
			environment.getExternalReferenceCode()
		).put(
			"environmentType", environment.getType()
		).put(
			"projectExternalReferenceCode",
			environment.getProjectExternalReferenceCode()
		);

		if (_isDeveloper(environment) && !_isDeactivated(environment) &&
			_hasTooManyDeveloperServers(bootId, developerEnvironments)) {

			return _toTooManyDeveloperServersResponseEntity();
		}

		_updateCheckIn(dxpVersion, environment);
		_updateEnvironmentCluster(environment, installationId, jwtClaimsSet);

		JSONObject manifestJSONObject = _getManifestJSONObject(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE, dxpVersion,
			environment, installationId, logJSONObject);

		if (manifestJSONObject == null) {
			return _toResponseEntity(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"The project does not have a DXP entitlement");
		}

		String manifestJSON = manifestJSONObject.toString();

		logJSONObject.put("manifest", manifestJSON);

		return ResponseEntity.ok(manifestJSON);
	}

	@PostMapping(
		"/dxp/products/{externalReferenceCode}/virtual-entry/{virtualEntryId}/download"
	)
	public ResponseEntity<?> postDXPProductsVirtualEntryDownload(
			@PathVariable String externalReferenceCode,
			@PathVariable long virtualEntryId, @RequestBody String body)
		throws Exception {

		SignedJWT signedJWT = SignedJWT.parse(body);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		String installationId = jwtClaimsSet.getStringClaim("installationId");

		if (Validator.isNull(installationId)) {
			throw new InvalidDXPRequestException(
				"The request is missing a required value");
		}

		Environment environment = _getSigningEnvironment(
			true, installationId, signedJWT);

		if (environment == null) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The installation is not registered");
		}

		Product product = _commerceProductService.fetchProduct(
			externalReferenceCode);

		if (product == null) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The product was not found");
		}

		if (!_hasApp(environment, product)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Environment ", environment.getExternalReferenceCode(),
						" is not entitled to product ", externalReferenceCode));
			}

			return _toResponseEntity(
				HttpStatus.FORBIDDEN,
				"The installation is not entitled to the product");
		}

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(
					product.getProductId(), virtualEntryId);

		if (productVirtualSettingsFileEntry == null) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND,
				"The product virtual settings file entry was not found");
		}

		HttpResponse<InputStream> httpResponse =
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				productVirtualSettingsFileEntry.getSrc());

		HttpHeaders httpHeaders = new HttpHeaders();

		httpHeaders.setContentDispositionFormData(
			"attachment", externalReferenceCode + ".lpkg");
		httpHeaders.setContentType(MediaType.APPLICATION_OCTET_STREAM);

		return new ResponseEntity<>(
			new InputStreamResource(httpResponse.body()), httpHeaders,
			HttpStatus.OK);
	}

	@PostMapping(
		"/projects/{projectExternalReferenceCode}/dxp/activation-codes"
	)
	public ResponseEntity<?> postProjectsDXPActivationCodes(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode,
			@RequestBody String json)
		throws Exception {

		JSONObject jsonObject = new JSONObject(json);

		String type = jsonObject.optString("type");

		if (!EnvironmentConstants.dxpTypes.contains(type)) {
			return _toResponseEntity(
				HttpStatus.BAD_REQUEST,
				"The environment type is not recognized");
		}

		Project project = _checkProject(jwt, projectExternalReferenceCode);

		Environment environment = _keyedLock.withLock(
			_getEnvironmentTypeLockKey(projectExternalReferenceCode, type),
			() -> {
				EnvironmentQuota environmentQuota =
					_environmentQuotaService.getDXPEnvironmentQuota(
						projectExternalReferenceCode, type);

				if (!environmentQuota.isAvailable()) {
					return null;
				}

				return _environmentService.addPendingEnvironment(
					project.getAccountId(), ActivationCodeUtil.generate(), null,
					EnvironmentConstants.OFFERING_DXP,
					projectExternalReferenceCode, type, 0);
			});

		if (environment == null) {
			return _toResponseEntity(
				HttpStatus.UNPROCESSABLE_ENTITY,
				StringBundler.concat(
					"Project ", projectExternalReferenceCode, " has no ", type,
					" DXP installation left to activate"));
		}

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Generated a ", type, " DXP activation code for project ",
					projectExternalReferenceCode));
		}

		JSONObject activationCodeJSONObject = _toActivationCodeJSONObject(
			environment);

		activationCodeJSONObject.put("type", environment.getType());

		return new ResponseEntity<>(
			activationCodeJSONObject.toString(), HttpStatus.OK);
	}

	@PostMapping(
		"/projects/{projectExternalReferenceCode}/dxp/developer-activation-code"
	)
	public ResponseEntity<?> postProjectsDXPDeveloperActivationCode(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode)
		throws Exception {

		Project project = _checkProject(jwt, projectExternalReferenceCode);

		if (!_hasActiveDeveloperEntitlement(projectExternalReferenceCode)) {
			return _toResponseEntity(
				HttpStatus.UNPROCESSABLE_ENTITY,
				StringBundler.concat(
					"Project ", projectExternalReferenceCode,
					" has no developer DXP entitlement"));
		}

		UserAccount userAccount = getMyUserAccount(jwt);

		long userId = userAccount.getId();

		Environment environment = _keyedLock.withLock(
			StringBundler.concat(
				projectExternalReferenceCode, StringPool.POUND,
				EnvironmentConstants.OFFERING_DXP, StringPool.POUND,
				EnvironmentConstants.TYPE_DEVELOPER, StringPool.POUND, userId),
			() -> {
				Environment developerEnvironment =
					_environmentService.fetchDXPDeveloperEnvironment(
						projectExternalReferenceCode, userId);

				if (developerEnvironment != null) {
					return developerEnvironment;
				}

				if (_log.isInfoEnabled()) {
					_log.info(
						StringBundler.concat(
							"Generated a developer DXP activation code for ",
							"project ", projectExternalReferenceCode));
				}

				return _environmentService.addPendingEnvironment(
					project.getAccountId(), ActivationCodeUtil.generate(), null,
					EnvironmentConstants.OFFERING_DXP,
					projectExternalReferenceCode,
					EnvironmentConstants.TYPE_DEVELOPER, userId);
			});

		JSONObject activationCodeJSONObject = _toActivationCodeJSONObject(
			environment);

		return new ResponseEntity<>(
			activationCodeJSONObject.toString(), HttpStatus.OK);
	}

	@PostMapping(
		"/projects/{projectExternalReferenceCode}/dxp/offline-activation-bundle"
	)
	public ResponseEntity<?> postProjectsDXPOfflineActivationBundle(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable String projectExternalReferenceCode,
			@RequestBody String json)
		throws Exception {

		_checkProject(jwt, projectExternalReferenceCode);

		JSONObject jsonObject = new JSONObject(json);

		String activationCode = StringUtil.trim(
			jsonObject.optString("activationCode"));
		String activationToken = StringUtil.removeChars(
			jsonObject.optString("activationToken"), CharPool.NEW_LINE,
			CharPool.RETURN, CharPool.SPACE, CharPool.TAB);

		String dxpVersion = jsonObject.optString("dxpVersion");

		if (Validator.isNull(activationCode) ||
			Validator.isNull(activationToken) || Validator.isNull(dxpVersion)) {

			throw new InvalidDXPRequestException(
				"The request is missing a required value");
		}

		_validateDXPVersion(dxpVersion);

		SignedJWT signedJWT = null;

		try {
			signedJWT = SignedJWT.parse(activationToken);
		}
		catch (ParseException parseException) {
			if (_log.isDebugEnabled()) {
				_log.debug(parseException);
			}

			throw new InvalidSignatureException(
				"The activation token is not valid");
		}

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		String installationId = jwtClaimsSet.getStringClaim("installationId");
		String publicKey = jwtClaimsSet.getStringClaim("publicKey");

		if (Validator.isNull(installationId) || Validator.isNull(publicKey)) {
			throw new InvalidDXPRequestException(
				"The request is missing a required value");
		}

		_jwtSignatureValidator.validateOfflineSignature(signedJWT);

		_validateInstallationPublicKey(installationId, publicKey);

		return _keyedLock.withLock(
			_getActivationCodeLockKey(activationCode),
			() -> _activateOffline(
				activationCode, dxpVersion, installationId,
				projectExternalReferenceCode, publicKey));
	}

	private ResponseEntity<?> _activateDeveloper(
			String activationCode, String installationId,
			JWTClaimsSet jwtClaimsSet, String publicKey)
		throws Exception {

		String bootId = jwtClaimsSet.getStringClaim("bootId");

		if (Validator.isNull(bootId)) {
			throw new InvalidDXPRequestException(
				"The request is missing a required value");
		}

		List<Environment> environments =
			_environmentService.getDXPDeveloperEnvironments(activationCode);

		Environment environment = _getDeveloperEnvironment(
			environments, installationId);

		if ((environment != null) && _isDeactivated(environment)) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The installation is deactivated");
		}

		Environment firstEnvironment = environments.get(0);

		if (!_hasActiveDeveloperEntitlement(
				firstEnvironment.getProjectExternalReferenceCode())) {

			return _toResponseEntity(
				HttpStatus.UNPROCESSABLE_ENTITY,
				"The developer entitlement of the activation code has ended");
		}

		if (_hasTooManyDeveloperServers(bootId, environments)) {
			return _toTooManyDeveloperServersResponseEntity();
		}

		environment = _activateDeveloperInstallation(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE, environment,
			environments, installationId, publicKey);

		_updateEnvironmentCluster(environment, installationId, jwtClaimsSet);

		return new ResponseEntity<>(HttpStatus.OK);
	}

	private Environment _activateDeveloperInstallation(
			String activationMode, Environment environment,
			List<Environment> environments, String installationId,
			String publicKey)
		throws Exception {

		if (environment != null) {
			if (!Objects.equals(
					activationMode, environment.getActivationMode())) {

				_environmentService.updateDXPEnvironmentActivation(
					activationMode, environment.getId(), installationId,
					publicKey);
			}

			return environment;
		}

		for (Environment curEnvironment : environments) {
			if (!Objects.equals(
					curEnvironment.getActivationStatus(),
					EnvironmentConstants.ACTIVATION_STATUS_PENDING)) {

				continue;
			}

			_environmentService.updateDXPEnvironmentActivation(
				activationMode, curEnvironment.getId(), installationId,
				publicKey);

			_logDeveloperActivation(
				activationMode, curEnvironment, installationId);

			return curEnvironment;
		}

		Environment firstEnvironment = environments.get(0);

		environment = _environmentService.addActiveEnvironment(
			firstEnvironment.getAccountEntryId(),
			firstEnvironment.getActivationCode(), activationMode, null,
			installationId, EnvironmentConstants.OFFERING_DXP,
			firstEnvironment.getProjectExternalReferenceCode(), publicKey,
			EnvironmentConstants.TYPE_DEVELOPER, firstEnvironment.getUserId());

		_logDeveloperActivation(activationMode, environment, installationId);

		return environment;
	}

	private ResponseEntity<?> _activateOffline(
			String activationCode, String dxpVersion, String installationId,
			String projectExternalReferenceCode, String publicKey)
		throws Exception {

		Environment environment =
			_environmentService.fetchDXPEnvironmentByActivationCode(
				activationCode);

		if ((environment == null) ||
			!Objects.equals(
				projectExternalReferenceCode,
				environment.getProjectExternalReferenceCode())) {

			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The activation code was not found");
		}

		Environment developerEnvironment = null;
		List<Environment> developerEnvironments = null;
		boolean pending = Objects.equals(
			environment.getActivationStatus(),
			EnvironmentConstants.ACTIVATION_STATUS_PENDING);

		if (_isDeveloper(environment)) {
			developerEnvironments =
				_environmentService.getDXPDeveloperEnvironments(activationCode);

			developerEnvironment = _getDeveloperEnvironment(
				developerEnvironments, installationId);

			if (developerEnvironment != null) {
				if (_isDeactivated(developerEnvironment)) {
					return _toResponseEntity(
						HttpStatus.NOT_FOUND,
						"The installation is deactivated");
				}

				environment = developerEnvironment;
			}

			if (!_hasActiveDeveloperEntitlement(projectExternalReferenceCode)) {
				return _toResponseEntity(
					HttpStatus.UNPROCESSABLE_ENTITY,
					"The developer entitlement of the activation code has " +
						"ended");
			}
		}
		else if (_isDeactivated(environment)) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The activation code is deactivated");
		}
		else if (!pending &&
				 !_isActivatedOffline(environment, installationId, publicKey)) {

			return _toResponseEntity(
				HttpStatus.CONFLICT, "The activation code is already used");
		}
		else if (pending && _isActivated(installationId, publicKey)) {
			return _toResponseEntity(
				HttpStatus.CONFLICT,
				"The installation is already activated with another " +
					"activation code");
		}

		JSONObject manifestJSONObject = _getManifestJSONObject(
			EnvironmentConstants.ACTIVATION_MODE_OFFLINE, dxpVersion,
			environment, installationId, new JSONObject());

		if (manifestJSONObject == null) {
			return _toResponseEntity(
				HttpStatus.FORBIDDEN,
				"The project does not have a DXP entitlement");
		}

		Path path = _createOfflineActivationBundle(manifestJSONObject);

		try {
			if (developerEnvironments != null) {
				_activateDeveloperInstallation(
					EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
					developerEnvironment, developerEnvironments, installationId,
					publicKey);
			}
			else if (pending) {
				_environmentService.updateDXPEnvironmentActivation(
					EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
					environment.getId(), installationId, publicKey);

				if (_log.isInfoEnabled()) {
					_log.info(
						StringBundler.concat(
							"Activated offline DXP environment ",
							environment.getExternalReferenceCode(),
							" with installation ID ", installationId,
							" for project ", projectExternalReferenceCode));
				}
			}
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
					installationId, "-",
					ProductVersion.extractQuarterlyPatchRelease(dxpVersion),
					"-activation.zip")
			).build());
		httpHeaders.setContentLength(Files.size(path));
		httpHeaders.setContentType(MediaType.APPLICATION_OCTET_STREAM);

		return new ResponseEntity<>(
			new InputStreamResource(
				Files.newInputStream(path, StandardOpenOption.DELETE_ON_CLOSE)),
			httpHeaders, HttpStatus.OK);
	}

	private ResponseEntity<?> _activateOnline(
			String activationCode, String installationId,
			JWTClaimsSet jwtClaimsSet, String publicKey)
		throws Exception {

		Environment environment =
			_environmentService.fetchDXPEnvironmentByActivationCode(
				activationCode);

		if (environment == null) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The activation code was not found");
		}

		if (_isDeveloper(environment)) {
			return _activateDeveloper(
				activationCode, installationId, jwtClaimsSet, publicKey);
		}

		if (_isDeactivated(environment)) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The activation code is deactivated");
		}

		if (!Objects.equals(
				environment.getActivationStatus(),
				EnvironmentConstants.ACTIVATION_STATUS_PENDING)) {

			if (_isActivatedOnline(environment, installationId, publicKey)) {
				if (_log.isDebugEnabled()) {
					_log.debug(
						StringBundler.concat(
							"DXP environment ",
							environment.getExternalReferenceCode(),
							" is already activated with the same installation ",
							"ID and public key"));
				}

				_updateEnvironmentCluster(
					environment, installationId, jwtClaimsSet);

				return new ResponseEntity<>(HttpStatus.OK);
			}

			return _toResponseEntity(
				HttpStatus.CONFLICT, "The activation code is already used");
		}

		for (Environment activatedEnvironment :
				_environmentService.getDXPEnvironmentsByInstallationId(
					EnvironmentConstants.ACTIVATION_MODE_ONLINE,
					EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
					installationId)) {

			if (!_isDeveloper(activatedEnvironment) &&
				JWTSignatureValidator.equalsPublicKey(
					activatedEnvironment.getPublicKey(), publicKey)) {

				return _toResponseEntity(
					HttpStatus.CONFLICT,
					"The installation is already activated with another " +
						"activation code");
			}
		}

		_environmentService.updateDXPEnvironmentActivation(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE, environment.getId(),
			installationId, publicKey);

		if (_log.isDebugEnabled()) {
			_log.debug(
				StringBundler.concat(
					"Activated online DXP environment ",
					environment.getExternalReferenceCode(),
					" with installation ID ", installationId, " for project ",
					environment.getProjectExternalReferenceCode()));
		}

		_updateEnvironmentCluster(environment, installationId, jwtClaimsSet);

		return new ResponseEntity<>(HttpStatus.OK);
	}

	private Project _checkProject(Jwt jwt, String projectExternalReferenceCode)
		throws Exception {

		Project project =
			_environmentActivationPermission.checkLicenseKeyActivation(
				jwt, projectExternalReferenceCode);

		if (project == null) {
			throw new PrincipalException();
		}

		return project;
	}

	private Path _createOfflineActivationBundle(JSONObject manifestJSONObject)
		throws Exception {

		Path path = Files.createTempFile("dxp-activation-", ".zip");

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

			JSONArray appsJSONArray = manifestJSONObject.getJSONArray("apps");

			for (int i = 0; i < appsJSONArray.length(); i++) {
				_writeApp(appsJSONArray.getJSONObject(i), zipOutputStream);
			}
		}
		catch (Exception exception) {
			Files.deleteIfExists(path);

			throw exception;
		}

		return path;
	}

	private ResponseEntity<?> _deactivate(
			String environmentExternalReferenceCode)
		throws Exception {

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				environmentExternalReferenceCode);

		if (!_isDeactivated(environment)) {
			_environmentService.updateEnvironmentActivationStatus(
				EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, null,
				environment.getId());

			if (_log.isInfoEnabled()) {
				_log.info(
					StringBundler.concat(
						"Deactivated DXP environment ",
						environmentExternalReferenceCode,
						" with installation ID ",
						environment.getExternalEnvironmentId()));
			}
		}

		return new ResponseEntity<>(HttpStatus.NO_CONTENT);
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
		Long productId = _commerceSkuService.fetchProductId(
			entitlement.getSkuExternalReferenceCode());

		if (productId == null) {
			return null;
		}

		return _commerceProductService.fetchProduct(productId);
	}

	private String _generateLicenseXML(
			String accountName, List<Map<String, String>> appsProperties,
			String environmentType, Date expirationDate, String installationId,
			String licenseStatus, int maxClusterNodes, int maxHttpSessions,
			boolean perpetual, String productVersion, String sizing,
			Date startDate)
		throws Exception {

		return _licenseKeyExporter.toXMLVersion7(
			HashMapBuilder.put(
				"accountEntryName", accountName
			).put(
				"description", "DXP Self-Hosted"
			).put(
				"expirationDate", String.valueOf(expirationDate.getTime())
			).put(
				"installationId", installationId
			).put(
				"instanceSize", sizing
			).put(
				"maxClusterNodes", String.valueOf(maxClusterNodes)
			).put(
				"maxHttpSessions", String.valueOf(maxHttpSessions)
			).put(
				"perpetual", String.valueOf(perpetual)
			).put(
				"productEntryName", _productNames.get(environmentType)
			).put(
				"productVersion", productVersion
			).put(
				"startDate", String.valueOf(startDate.getTime())
			).put(
				"status", licenseStatus
			).put(
				"version",
				String.valueOf(LicenseVersion.getInstallationLicenseVersion())
			).build(),
			appsProperties);
	}

	private String _getActivationCodeLockKey(String activationCode) {
		return StringBundler.concat(
			EnvironmentConstants.OFFERING_DXP, StringPool.POUND,
			activationCode);
	}

	private String _getAdditionalData(JWTClaimsSet jwtClaimsSet) {
		Object additionalData = jwtClaimsSet.getClaim("additionalData");

		if (!(additionalData instanceof Map)) {
			return null;
		}

		JSONObject jsonObject = new JSONObject((Map<?, ?>)additionalData);

		return jsonObject.toString();
	}

	private Map<String, String> _getAppProperties(
		Date expirationDate, String licenseStatus, boolean perpetual,
		String productId, String productName, Date startDate) {

		return HashMapBuilder.put(
			"expirationDate", String.valueOf(expirationDate.getTime())
		).put(
			"perpetual", String.valueOf(perpetual)
		).put(
			"productEntryName", productName
		).put(
			"productId", productId
		).put(
			"startDate", String.valueOf(startDate.getTime())
		).put(
			"status", licenseStatus
		).build();
	}

	private List<App> _getApps(List<Entitlement> entitlements)
		throws Exception {

		Map<String, App> apps = new LinkedHashMap<>();

		for (Entitlement entitlement : entitlements) {
			if (LicenseKeyGenerateFormService.isLeadingLicenseKeyFamily(
					entitlement.getLicenseKeyFamily())) {

				continue;
			}

			Product product = _fetchProduct(entitlement);

			if (product == null) {
				continue;
			}

			String productId = LicenseKeyGenerateFormService.getProductId(
				entitlement, product);

			if (Objects.equals(productId, LicenseConstants.PRODUCT_ID_PORTAL)) {
				continue;
			}

			App app = apps.get(product.getExternalReferenceCode());

			if ((app != null) &&
				!_isPreferredEntitlement(entitlement, app._entitlement)) {

				continue;
			}

			apps.put(
				product.getExternalReferenceCode(),
				new App(entitlement, product, productId));
		}

		return new ArrayList<>(apps.values());
	}

	private JSONArray _getAppsJSONArray(
			List<App> apps, String dxpPatchProductVersion)
		throws Exception {

		JSONArray jsonArray = new JSONArray();

		for (App app : apps) {
			Product product = app._product;

			ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
				_commerceProductVirtualSettingsService.
					fetchProductVirtualSettingsFileEntry(
						product.getProductId(), dxpPatchProductVersion);

			if (productVirtualSettingsFileEntry == null) {
				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"No package of product ",
							product.getExternalReferenceCode(),
							" is available for DXP ", dxpPatchProductVersion));
				}

				continue;
			}

			jsonArray.put(
				new JSONObject(
				).put(
					"downloadURL",
					ServletUriComponentsBuilder.fromCurrentContextPath(
					).path(
						"/dxp/products/{externalReferenceCode}/virtual-entry" +
							"/{virtualEntryId}/download"
					).buildAndExpand(
						product.getExternalReferenceCode(),
						productVirtualSettingsFileEntry.getId()
					).toUriString()
				).put(
					"productExternalReferenceCode",
					product.getExternalReferenceCode()
				).put(
					"productId", app._productId
				).put(
					"productName", CommerceProductUtil.getName(product)
				).put(
					"sha256Checksum",
					_commerceProductVirtualSettingsService.getSHA256Checksum(
						productVirtualSettingsFileEntry)
				).put(
					"version", productVirtualSettingsFileEntry.getVersion()
				).put(
					"virtualEntryId", productVirtualSettingsFileEntry.getId()
				));
		}

		return jsonArray;
	}

	private Entitlement _getDXPEntitlement(
		List<Entitlement> entitlements, String type) {

		Entitlement dxpEntitlement = null;

		for (Entitlement entitlement : entitlements) {
			if (!EnvironmentQuotaService.isDXPEntitlementType(
					entitlement, type) ||
				((dxpEntitlement != null) &&
				 !_isPreferredEntitlement(entitlement, dxpEntitlement))) {

				continue;
			}

			dxpEntitlement = entitlement;
		}

		return dxpEntitlement;
	}

	private Environment _getDeveloperEnvironment(
		List<Environment> environments, String installationId) {

		for (Environment environment : environments) {
			if (Objects.equals(
					environment.getExternalEnvironmentId(), installationId)) {

				return environment;
			}
		}

		return null;
	}

	private Environment _getDeveloperEnvironment(
			List<Environment> environments, String installationId,
			SignedJWT signedJWT)
		throws Exception {

		Environment environment = _getDeveloperEnvironment(
			environments, installationId);

		if (environment == null) {
			return null;
		}

		if (!_jwtSignatureValidator.isSignedBy(
				environment.getPublicKey(), signedJWT)) {

			throw new InvalidSignatureException(
				"The signature does not match the installation");
		}

		return environment;
	}

	private List<Environment> _getDeveloperEnvironments(String activationCode)
		throws Exception {

		if (Validator.isNull(activationCode)) {
			return Collections.emptyList();
		}

		return _environmentService.getDXPDeveloperEnvironments(activationCode);
	}

	private List<Entitlement> _getEntitlements(Environment environment)
		throws Exception {

		String projectExternalReferenceCode =
			environment.getProjectExternalReferenceCode();

		if (Validator.isNull(projectExternalReferenceCode)) {
			return Collections.emptyList();
		}

		return _entitlementService.getProjectEntitlements(
			projectExternalReferenceCode);
	}

	private String _getEnvironmentTypeLockKey(
		String projectExternalReferenceCode, String type) {

		return StringBundler.concat(
			projectExternalReferenceCode, StringPool.POUND,
			EnvironmentConstants.OFFERING_DXP, StringPool.POUND, type);
	}

	private int _getLicenseRank(Entitlement entitlement) {
		if (!Objects.equals(
				entitlement.getTerminationStatus(),
				EntitlementConstants.TERMINATION_STATUS_ACTIVE)) {

			return 2;
		}

		if (!entitlement.isInTerm()) {
			return 1;
		}

		return 0;
	}

	private String _getLicenseStatus(
		Entitlement entitlement, Environment environment) {

		if (_isDeactivated(environment)) {
			return EnvironmentConstants.LICENSE_STATUS_DEACTIVATED;
		}

		if (entitlement.isTerminated()) {
			return EnvironmentConstants.LICENSE_STATUS_TERMINATED;
		}

		if (!Objects.equals(
				entitlement.getTerminationStatus(),
				EntitlementConstants.TERMINATION_STATUS_ACTIVE)) {

			return EnvironmentConstants.LICENSE_STATUS_SUSPENDED;
		}

		return EnvironmentConstants.LICENSE_STATUS_ACTIVE;
	}

	private JSONObject _getManifestJSONObject(
			String activationMode, String dxpVersion, Environment environment,
			String installationId, JSONObject logJSONObject)
		throws Exception {

		List<Entitlement> entitlements = _getEntitlements(environment);

		Entitlement dxpEntitlement = _getDXPEntitlement(
			entitlements, environment.getType());

		if (dxpEntitlement == null) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Environment ", environment.getExternalReferenceCode(),
						" does not have a ", environment.getType(),
						" DXP entitlement"));
			}

			return null;
		}

		Instant nowInstant = Instant.now();

		Date expirationDate = _toDate(
			dxpEntitlement.getEffectiveEndDateInstant(),
			nowInstant.plusMillis(Time.YEAR));

		if (_isDeveloper(environment)) {
			long duration = _DEVELOPER_ONLINE_LICENSE_DURATION;

			if (Objects.equals(
					activationMode,
					EnvironmentConstants.ACTIVATION_MODE_OFFLINE)) {

				duration = _DEVELOPER_OFFLINE_LICENSE_DURATION;
			}

			Date maxExpirationDate = Date.from(nowInstant.plusMillis(duration));

			if (expirationDate.after(maxExpirationDate)) {
				expirationDate = maxExpirationDate;
			}
		}

		Date startDate = _toDate(
			dxpEntitlement.getStartDateInstant(), nowInstant);

		String projectName = _getProjectName(environment);

		List<App> apps = _getApps(entitlements);

		JSONArray appsJSONArray = _getAppsJSONArray(
			apps, ProductVersion.extractQuarterlyPatchRelease(dxpVersion));

		Map<String, Entitlement> appEntitlements = new HashMap<>();

		for (App app : apps) {
			appEntitlements.put(app._productId, app._entitlement);
		}

		List<Map<String, String>> appsProperties = new ArrayList<>();

		for (int i = 0; i < appsJSONArray.length(); i++) {
			JSONObject appJSONObject = appsJSONArray.getJSONObject(i);

			String productId = appJSONObject.getString("productId");

			appsProperties.add(
				_getAppProperties(
					expirationDate,
					_getLicenseStatus(
						appEntitlements.get(productId), environment),
					false, productId, appJSONObject.getString("productName"),
					startDate));
		}

		int licenseRank = _getLicenseRank(dxpEntitlement);

		List<Entitlement> dxpLicenseEntitlements = ListUtil.filter(
			entitlements,
			entitlement -> _getLicenseRank(entitlement) == licenseRank);

		int maxClusterNodes = EnvironmentQuotaService.getDXPMaxClusterNodes(
			dxpLicenseEntitlements, environment.getType());

		int maxHttpSessions = 0;

		if (_isDeveloper(environment)) {
			maxHttpSessions =
				LicenseKeyGenerationConstants.DEVELOPER_MAX_HTTP_SESSIONS;
		}

		String licenseStatus = _getLicenseStatus(dxpEntitlement, environment);

		String licenseXML = _generateLicenseXML(
			projectName, appsProperties, environment.getType(), expirationDate,
			installationId, licenseStatus, maxClusterNodes, maxHttpSessions,
			false, ProductVersion.extractQuarterlyRelease(dxpVersion),
			_getSizing(dxpLicenseEntitlements, environment.getType()),
			startDate);

		logJSONObject.put("licenseStatus", licenseStatus);

		Base64.Encoder encoder = Base64.getEncoder();

		return new JSONObject(
		).put(
			"apps", appsJSONArray
		).put(
			"licenseXML",
			encoder.encodeToString(licenseXML.getBytes(StandardCharsets.UTF_8))
		).put(
			"maxClusterNodes", maxClusterNodes
		);
	}

	private String _getProjectName(Environment environment) throws Exception {
		String projectExternalReferenceCode =
			environment.getProjectExternalReferenceCode();

		if (Validator.isNull(projectExternalReferenceCode)) {
			return StringPool.BLANK;
		}

		Project project = _projectService.fetchProject(
			projectExternalReferenceCode);

		if (project == null) {
			return StringPool.BLANK;
		}

		return project.getName();
	}

	private Environment _getSigningEnvironment(
			boolean developer, String installationId, SignedJWT signedJWT)
		throws Exception {

		List<Environment> activeEnvironments = _getSigningEnvironments(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, developer,
			installationId);

		for (Environment environment : activeEnvironments) {
			if (_jwtSignatureValidator.isSignedBy(
					environment.getPublicKey(), signedJWT)) {

				return environment;
			}
		}

		List<Environment> inactiveEnvironments = _getSigningEnvironments(
			EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, developer,
			installationId);

		for (Environment environment : inactiveEnvironments) {
			if (_jwtSignatureValidator.isSignedBy(
					environment.getPublicKey(), signedJWT)) {

				return environment;
			}
		}

		if (activeEnvironments.isEmpty() && inactiveEnvironments.isEmpty()) {
			return null;
		}

		throw new InvalidSignatureException(
			"The signature does not match the installation");
	}

	private List<Environment> _getSigningEnvironments(
			String activationStatus, boolean developer, String installationId)
		throws Exception {

		List<Environment> environments =
			_environmentService.getDXPEnvironmentsByInstallationId(
				EnvironmentConstants.ACTIVATION_MODE_ONLINE, activationStatus,
				installationId);

		if (developer) {
			return environments;
		}

		return ListUtil.filter(
			environments, environment -> !_isDeveloper(environment));
	}

	private String _getSizing(
		List<Entitlement> entitlements, String environmentType) {

		int instanceSize = 0;

		for (Entitlement entitlement : entitlements) {
			if (!EnvironmentQuotaService.isDXPEntitlementType(
					entitlement, environmentType)) {

				continue;
			}

			instanceSize = Math.max(
				instanceSize,
				LicenseKeyGenerateFormService.getInstanceSize(entitlement));
		}

		return "Sizing " + instanceSize;
	}

	private boolean _hasActiveDeveloperEntitlement(
			String projectExternalReferenceCode)
		throws Exception {

		return ListUtil.exists(
			_entitlementService.getActiveEntitlements(
				projectExternalReferenceCode),
			entitlement -> EnvironmentQuotaService.isDXPEntitlementType(
				entitlement, EnvironmentConstants.TYPE_DEVELOPER));
	}

	private boolean _hasApp(Environment environment, Product product)
		throws Exception {

		for (App app : _getApps(_getEntitlements(environment))) {
			Product appProduct = app._product;

			if (Objects.equals(
					appProduct.getExternalReferenceCode(),
					product.getExternalReferenceCode())) {

				return true;
			}
		}

		return false;
	}

	private boolean _hasTooManyDeveloperServers(
			String bootId, List<Environment> environments)
		throws Exception {

		Set<String> bootIds = _environmentClusterService.getRunningBootIds(
			ListUtil.filter(
				environments,
				environment -> Objects.equals(
					environment.getActivationStatus(),
					EnvironmentConstants.ACTIVATION_STATUS_ACTIVE)));

		if (!bootIds.contains(bootId) &&
			(bootIds.size() >= _DEVELOPER_MAX_BOOT_IDS)) {

			return true;
		}

		return false;
	}

	private boolean _isActivated(String installationId, String publicKey)
		throws Exception {

		for (String activationMode :
				List.of(
					EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
					EnvironmentConstants.ACTIVATION_MODE_ONLINE)) {

			for (Environment environment :
					_environmentService.getDXPEnvironmentsByInstallationId(
						activationMode,
						EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
						installationId)) {

				if (!_isDeveloper(environment) &&
					JWTSignatureValidator.equalsPublicKey(
						environment.getPublicKey(), publicKey)) {

					return true;
				}
			}
		}

		return false;
	}

	private boolean _isActivatedOffline(
		Environment environment, String installationId, String publicKey) {

		if (Objects.equals(
				environment.getActivationMode(),
				EnvironmentConstants.ACTIVATION_MODE_OFFLINE) &&
			Objects.equals(
				environment.getExternalEnvironmentId(), installationId) &&
			JWTSignatureValidator.equalsPublicKey(
				environment.getPublicKey(), publicKey)) {

			return true;
		}

		return false;
	}

	private boolean _isActivatedOnline(
		Environment environment, String installationId, String publicKey) {

		if (Objects.equals(
				environment.getActivationMode(),
				EnvironmentConstants.ACTIVATION_MODE_ONLINE) &&
			Objects.equals(
				environment.getActivationStatus(),
				EnvironmentConstants.ACTIVATION_STATUS_ACTIVE) &&
			Objects.equals(
				environment.getExternalEnvironmentId(), installationId) &&
			JWTSignatureValidator.equalsPublicKey(
				environment.getPublicKey(), publicKey)) {

			return true;
		}

		return false;
	}

	private boolean _isDeactivated(Environment environment) {
		return Objects.equals(
			environment.getActivationStatus(),
			EnvironmentConstants.ACTIVATION_STATUS_INACTIVE);
	}

	private boolean _isDeveloper(Environment environment) {
		return Objects.equals(
			environment.getType(), EnvironmentConstants.TYPE_DEVELOPER);
	}

	private boolean _isPreferredEntitlement(
		Entitlement entitlement1, Entitlement entitlement2) {

		int licenseRank1 = _getLicenseRank(entitlement1);
		int licenseRank2 = _getLicenseRank(entitlement2);

		if (licenseRank1 != licenseRank2) {
			if (licenseRank1 < licenseRank2) {
				return true;
			}

			return false;
		}

		return _endsAfter(entitlement1, entitlement2);
	}

	private void _logDeveloperActivation(
		String activationMode, Environment environment, String installationId) {

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Activated ", activationMode, " developer DXP environment ",
					environment.getExternalReferenceCode(),
					" with installation ID ", installationId, " for project ",
					environment.getProjectExternalReferenceCode()));
		}
	}

	private ResponseEntity<?> _reactivate(
			String environmentExternalReferenceCode)
		throws Exception {

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				environmentExternalReferenceCode);

		if (!_isDeactivated(environment)) {
			return new ResponseEntity<>(HttpStatus.NO_CONTENT);
		}

		String projectExternalReferenceCode =
			environment.getProjectExternalReferenceCode();

		if (_isDeveloper(environment)) {
			if (!_hasActiveDeveloperEntitlement(projectExternalReferenceCode)) {
				return _toResponseEntity(
					HttpStatus.UNPROCESSABLE_ENTITY,
					"The developer entitlement of the environment has ended");
			}
		}
		else {
			EnvironmentQuota environmentQuota =
				_environmentQuotaService.getDXPEnvironmentQuota(
					projectExternalReferenceCode, environment.getType());

			if (!environmentQuota.isAvailable()) {
				return _toResponseEntity(
					HttpStatus.CONFLICT,
					StringBundler.concat(
						"Project ", projectExternalReferenceCode, " has no ",
						environment.getType(),
						" DXP installation left to activate"));
			}
		}

		String activationStatus =
			EnvironmentConstants.ACTIVATION_STATUS_PENDING;
		String installationId = environment.getExternalEnvironmentId();

		if (Validator.isNotNull(installationId)) {
			activationStatus = EnvironmentConstants.ACTIVATION_STATUS_ACTIVE;

			if (!_isDeveloper(environment) &&
				_isActivated(installationId, environment.getPublicKey())) {

				return _toResponseEntity(
					HttpStatus.CONFLICT,
					"The installation is already activated with another " +
						"activation code");
			}
		}

		_environmentService.updateEnvironmentActivationStatus(
			activationStatus, null, environment.getId());

		if (_log.isInfoEnabled()) {
			_log.info(
				StringBundler.concat(
					"Reactivated DXP environment ",
					environmentExternalReferenceCode, " with installation ID ",
					installationId));
		}

		return new ResponseEntity<>(HttpStatus.NO_CONTENT);
	}

	private JSONObject _toActivationCodeJSONObject(Environment environment) {
		return new JSONObject(
		).put(
			"activationCode", environment.getActivationCode()
		).put(
			"activationMode", environment.getActivationMode()
		).put(
			"activationStatus", environment.getActivationStatus()
		).put(
			"environmentId", environment.getExternalReferenceCode()
		).put(
			"installationId", environment.getExternalEnvironmentId()
		);
	}

	private Date _toDate(Instant instant, Instant defaultInstant) {
		if (instant == null) {
			instant = defaultInstant;
		}

		return Date.from(instant.truncatedTo(ChronoUnit.SECONDS));
	}

	private ResponseEntity<ProblemDetail> _toResponseEntity(
		HttpStatus httpStatus, String detail) {

		return new ResponseEntity<>(
			ProblemDetail.forStatusAndDetail(httpStatus, detail), httpStatus);
	}

	private ResponseEntity<ProblemDetail> _toResponseEntity(
		HttpStatus httpStatus, String detail, Exception exception) {

		if (_log.isWarnEnabled()) {
			_log.warn(detail, exception);
		}

		return _toResponseEntity(httpStatus, detail);
	}

	private ResponseEntity<ProblemDetail>
		_toTooManyDeveloperServersResponseEntity() {

		ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
			HttpStatus.FORBIDDEN,
			StringBundler.concat(
				"The activation code is already used by ",
				_DEVELOPER_MAX_BOOT_IDS,
				" developer servers that checked in during the last ",
				EnvironmentClusterService.RUNNING_TIME / Time.HOUR, " hours"));

		problemDetail.setProperty(
			"errorCode", _ERROR_CODE_SERVER_LIMIT_EXCEEDED);

		return new ResponseEntity<>(problemDetail, HttpStatus.FORBIDDEN);
	}

	private void _updateCheckIn(String dxpVersion, Environment environment) {
		try {
			_environmentService.updateDXPEnvironmentCheckIn(
				environment.getId(), Instant.now(), dxpVersion);
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to save the check-in of environment " +
						environment.getExternalReferenceCode(),
					exception);
			}
		}
	}

	private void _updateEnvironmentCluster(
		Environment environment, String installationId,
		JWTClaimsSet jwtClaimsSet) {

		String bootId = null;

		try {
			bootId = jwtClaimsSet.getStringClaim("bootId");

			if (Validator.isNull(bootId)) {
				return;
			}

			Long startTime = jwtClaimsSet.getLongClaim("startTime");

			_environmentClusterService.updateCheckIn(
				bootId, jwtClaimsSet.getIntegerClaim("clusterNodeCount"),
				environment, jwtClaimsSet.getStringClaim("hostName"),
				installationId, Instant.now(),
				jwtClaimsSet.getStringClaim("dxpVersion"),
				(startTime == null) ? null : Instant.ofEpochMilli(startTime));
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to save the check-in of boot ID ", bootId,
						" for environment ",
						environment.getExternalReferenceCode()),
					exception);
			}
		}
	}

	private void _validateDXPVersion(String dxpVersion) throws Exception {
		String quarterlyPatchRelease =
			ProductVersion.extractQuarterlyPatchRelease(dxpVersion);

		if (Validator.isNull(quarterlyPatchRelease)) {
			throw new InvalidDXPRequestException(
				"DXP version " + dxpVersion + " is not supported");
		}

		Matcher matcher = ProductVersion.getQuarterlyReleaseMatcher(
			quarterlyPatchRelease);

		if (!matcher.find() ||
			(GetterUtil.getInteger(matcher.group(1)) < _ENTITLEMENT_YEAR)) {

			throw new InvalidDXPRequestException(
				"DXP version " + dxpVersion + " is not supported");
		}
	}

	private void _validateInstallationId(
			String installationId, JWTClaimsSet jwtClaimsSet)
		throws Exception {

		if (!Objects.equals(
				installationId,
				jwtClaimsSet.getStringClaim("installationId"))) {

			throw new InvalidDXPRequestException(
				"The installation ID does not match the signed installation " +
					"ID");
		}
	}

	private void _validateInstallationPublicKey(
			String installationId, String publicKey)
		throws Exception {

		Base64.Decoder decoder = Base64.getDecoder();

		UUID uuid = UUID.nameUUIDFromBytes(
			decoder.decode(JWTSignatureValidator.toBase64PublicKey(publicKey)));

		if (!installationId.equalsIgnoreCase(uuid.toString())) {
			throw new InvalidSignatureException(
				"The installation ID does not match the public key");
		}
	}

	private void _writeApp(
			JSONObject appJSONObject, ZipOutputStream zipOutputStream)
		throws Exception {

		Product product = _commerceProductService.fetchProduct(
			appJSONObject.getString("productExternalReferenceCode"));

		if (product == null) {
			throw new IllegalStateException(
				"No product exists for external reference code " +
					appJSONObject.getString("productExternalReferenceCode"));
		}

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			_commerceProductVirtualSettingsService.
				fetchProductVirtualSettingsFileEntry(
					product.getProductId(),
					appJSONObject.getLong("virtualEntryId"));

		if (productVirtualSettingsFileEntry == null) {
			throw new IllegalStateException(
				"No package is available for product " +
					product.getExternalReferenceCode());
		}

		HttpResponse<InputStream> httpResponse =
			_commerceProductVirtualSettingsService.getAssetHttpResponse(
				productVirtualSettingsFileEntry.getSrc());

		zipOutputStream.putNextEntry(
			new ZipEntry(
				"apps/" + appJSONObject.getString("productId") + ".lpkg"));

		try (InputStream inputStream = httpResponse.body()) {
			inputStream.transferTo(zipOutputStream);
		}

		zipOutputStream.closeEntry();
	}

	private static final int _DEVELOPER_MAX_BOOT_IDS = 20;

	private static final long _DEVELOPER_OFFLINE_LICENSE_DURATION =
		30 * Time.DAY;

	private static final long _DEVELOPER_ONLINE_LICENSE_DURATION = 7 * Time.DAY;

	private static final int _ENTITLEMENT_YEAR = 2027;

	private static final String _ERROR_CODE_SERVER_LIMIT_EXCEEDED =
		"SERVER_LIMIT_EXCEEDED";

	private static final Log _log = LogFactory.getLog(
		DXPEnvironmentsRestController.class);

	private static final Map<String, String> _productNames = Map.of(
		EnvironmentConstants.TYPE_BACKUP, "DXP Backup",
		EnvironmentConstants.TYPE_DEVELOPER, "DXP Development",
		EnvironmentConstants.TYPE_NONPRODUCTION, "DXP Non-Production",
		EnvironmentConstants.TYPE_PRODUCTION, "DXP Production");

	@Autowired
	private AdminPermission _adminPermission;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;

	@Autowired
	private CommerceSkuService _commerceSkuService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private EnvironmentActivationPermission _environmentActivationPermission;

	@Autowired
	private EnvironmentClusterService _environmentClusterService;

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
	private ProjectService _projectService;

	private static class App {

		public App(Entitlement entitlement, Product product, String productId) {
			_entitlement = entitlement;
			_product = product;
			_productId = productId;
		}

		private final Entitlement _entitlement;
		private final Product _product;
		private final String _productId;

	}

}