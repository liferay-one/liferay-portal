/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.exception.ExpiredActivationTokenException;
import com.liferay.one.exception.InvalidDXPRequestException;
import com.liferay.one.exception.InvalidSignatureException;
import com.liferay.one.model.Environment;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.DXPActivationService;
import com.liferay.one.service.DXPManifestService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentClusterService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.util.JWTSignatureValidator;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.kernel.util.Validator;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import jakarta.servlet.http.HttpServletRequest;

import java.io.InputStream;

import java.net.http.HttpResponse;

import java.text.ParseException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Amos Fong
 */
@RestController
public class DXPInstallationsRestController extends OneBaseRestController {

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

	@PostMapping("/dxp/installations/{installationId}/activation")
	public ResponseEntity<?> postDXPInstallationsActivation(
			@PathVariable String installationId, @RequestBody String body)
		throws Exception {

		SignedJWT signedJWT = SignedJWT.parse(body);

		JWTClaimsSet jwtClaimsSet = signedJWT.getJWTClaimsSet();

		String activationCode = jwtClaimsSet.getStringClaim("activationCode");
		String bootId = jwtClaimsSet.getStringClaim("bootId");
		String publicKey = jwtClaimsSet.getStringClaim("publicKey");

		if (Validator.isNull(activationCode) || Validator.isNull(bootId) ||
			Validator.isNull(installationId) || Validator.isNull(publicKey)) {

			throw new InvalidDXPRequestException(
				"The request is missing a required value");
		}

		_jwtSignatureValidator.validateSignature(signedJWT);

		_validateInstallationId(
			installationId, jwtClaimsSet.getStringClaim("installationId"));
		_dxpActivationService.validateInstallationPublicKey(
			installationId, publicKey);

		Integer clusterNodeCount = jwtClaimsSet.getIntegerClaim(
			"clusterNodeCount");
		String dxpVersion = jwtClaimsSet.getStringClaim("dxpVersion");
		String hostName = jwtClaimsSet.getStringClaim("hostName");
		Long startTime = jwtClaimsSet.getLongClaim("startTime");

		return _keyedLock.withLock(
			_dxpActivationService.getActivationCodeLockKey(activationCode),
			() -> _activateOnline(
				activationCode, bootId, clusterNodeCount, dxpVersion, hostName,
				installationId, publicKey, startTime));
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

		Integer clusterNodeCount = jwtClaimsSet.getIntegerClaim(
			"clusterNodeCount");
		String hostName = jwtClaimsSet.getStringClaim("hostName");

		logJSONObject.put(
			"additionalData",
			_getAdditionalData(jwtClaimsSet.getClaim("additionalData"))
		).put(
			"bootId", bootId
		).put(
			"clusterNodeCount", clusterNodeCount
		).put(
			"dxpVersion", dxpVersion
		).put(
			"hostName", hostName
		);

		Long startTime = jwtClaimsSet.getLongClaim("startTime");

		if (startTime != null) {
			logJSONObject.put(
				"startTime", TimeUnit.MILLISECONDS.toMicros(startTime));
		}

		_validateInstallationId(
			installationId, jwtClaimsSet.getStringClaim("installationId"));

		_dxpActivationService.validateDXPVersion(dxpVersion);

		Environment environment = null;

		List<Environment> developerEnvironments = _getDeveloperEnvironments(
			jwtClaimsSet.getStringClaim("activationCode"));

		if (developerEnvironments.isEmpty()) {
			environment = _getSigningEnvironment(
				false, installationId, signedJWT);
		}
		else {
			environment = _dxpActivationService.getInstallationEnvironment(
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

		if (environment.isDeveloper() && !environment.isDeactivated() &&
			_exceedsDeveloperLimit(bootId, developerEnvironments)) {

			return _exceedsDeveloperLimitResponseEntity();
		}

		_updateCheckIn(dxpVersion, environment);
		_updateEnvironmentCluster(
			bootId, clusterNodeCount, dxpVersion, environment, hostName,
			installationId, startTime);

		JSONObject manifestJSONObject =
			_dxpManifestService.getManifestJSONObject(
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

		if (!_dxpManifestService.hasApp(environment, product)) {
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

	private ResponseEntity<?> _activateOnline(
			String activationCode, String bootId, Integer clusterNodeCount,
			String dxpVersion, String hostName, String installationId,
			String publicKey, Long startTime)
		throws Exception {

		List<Environment> activationCodeEnvironments =
			_environmentService.getDXPEnvironmentsByActivationCode(
				activationCode);

		if (activationCodeEnvironments.isEmpty()) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The activation code was not found");
		}

		Environment environment = activationCodeEnvironments.get(0);

		if (environment.isDeveloper()) {
			return _activateOnlineDeveloper(
				activationCodeEnvironments, bootId, clusterNodeCount,
				dxpVersion, hostName, installationId, publicKey, startTime);
		}

		if (environment.isDeactivated()) {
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
					bootId, clusterNodeCount, dxpVersion, environment, hostName,
					installationId, startTime);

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

			if (!activatedEnvironment.isDeveloper() &&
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

		_updateEnvironmentCluster(
			bootId, clusterNodeCount, dxpVersion, environment, hostName,
			installationId, startTime);

		return new ResponseEntity<>(HttpStatus.OK);
	}

	private ResponseEntity<?> _activateOnlineDeveloper(
			List<Environment> activationCodeEnvironments, String bootId,
			Integer clusterNodeCount, String dxpVersion, String hostName,
			String installationId, String publicKey, Long startTime)
		throws Exception {

		Environment environment =
			_dxpActivationService.getInstallationEnvironment(
				activationCodeEnvironments, installationId);

		if ((environment != null) && environment.isDeactivated()) {
			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The installation is deactivated");
		}

		Environment firstEnvironment = activationCodeEnvironments.get(0);

		if (!_entitlementService.hasActiveDXPEntitlement(
				firstEnvironment.getProjectExternalReferenceCode(),
				EnvironmentConstants.TYPE_DEVELOPER)) {

			return _toResponseEntity(
				HttpStatus.UNPROCESSABLE_ENTITY,
				"The project's developer entitlement has ended");
		}

		if (_exceedsDeveloperLimit(bootId, activationCodeEnvironments)) {
			return _exceedsDeveloperLimitResponseEntity();
		}

		environment = _dxpActivationService.activateDeveloperInstallation(
			EnvironmentConstants.ACTIVATION_MODE_ONLINE, environment,
			activationCodeEnvironments, installationId, publicKey);

		_updateEnvironmentCluster(
			bootId, clusterNodeCount, dxpVersion, environment, hostName,
			installationId, startTime);

		return new ResponseEntity<>(HttpStatus.OK);
	}

	private boolean _exceedsDeveloperLimit(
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

	private ResponseEntity<ProblemDetail>
		_exceedsDeveloperLimitResponseEntity() {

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

	private String _getAdditionalData(Object additionalData) {
		if (!(additionalData instanceof Map)) {
			return null;
		}

		JSONObject jsonObject = new JSONObject((Map<?, ?>)additionalData);

		return jsonObject.toString();
	}

	private List<Environment> _getDeveloperEnvironments(String activationCode)
		throws Exception {

		if (Validator.isNull(activationCode)) {
			return Collections.emptyList();
		}

		return _environmentService.getDXPDeveloperEnvironments(activationCode);
	}

	private Environment _getSigningEnvironment(
			boolean includeDeveloper, String installationId,
			SignedJWT signedJWT)
		throws Exception {

		List<Environment> activeEnvironments = _getSigningEnvironments(
			EnvironmentConstants.ACTIVATION_STATUS_ACTIVE, includeDeveloper,
			installationId);

		for (Environment environment : activeEnvironments) {
			if (_jwtSignatureValidator.isSignedBy(
					environment.getPublicKey(), signedJWT)) {

				return environment;
			}
		}

		List<Environment> inactiveEnvironments = _getSigningEnvironments(
			EnvironmentConstants.ACTIVATION_STATUS_INACTIVE, includeDeveloper,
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
			String activationStatus, boolean includeDeveloper,
			String installationId)
		throws Exception {

		List<Environment> environments =
			_environmentService.getDXPEnvironmentsByInstallationId(
				EnvironmentConstants.ACTIVATION_MODE_ONLINE, activationStatus,
				installationId);

		if (includeDeveloper) {
			return environments;
		}

		return ListUtil.filter(
			environments, environment -> !environment.isDeveloper());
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

	private void _updateCheckIn(String dxpVersion, Environment environment) {
		try {
			_environmentService.updateDXPEnvironmentCheckIn(
				environment.getId(), Instant.now(), dxpVersion);
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to check in environment " +
						environment.getExternalReferenceCode(),
					exception);
			}
		}
	}

	private void _updateEnvironmentCluster(
		String bootId, Integer clusterNodeCount, String dxpVersion,
		Environment environment, String hostName, String installationId,
		Long startTime) {

		Instant startDateInstant = null;

		if (startTime != null) {
			startDateInstant = Instant.ofEpochMilli(startTime);
		}

		try {
			_environmentClusterService.updateCheckIn(
				bootId, clusterNodeCount, environment, hostName, installationId,
				Instant.now(), dxpVersion, startDateInstant);
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unable to check in the boot ID ", bootId,
						" for environment ",
						environment.getExternalReferenceCode()),
					exception);
			}
		}
	}

	private void _validateInstallationId(
			String installationId, String signedInstallationId)
		throws Exception {

		if (!Objects.equals(installationId, signedInstallationId)) {
			throw new InvalidDXPRequestException(
				"The installation ID does not match the signed installation " +
					"ID");
		}
	}

	private static final int _DEVELOPER_MAX_BOOT_IDS = 20;

	private static final String _ERROR_CODE_SERVER_LIMIT_EXCEEDED =
		"SERVER_LIMIT_EXCEEDED";

	private static final Log _log = LogFactory.getLog(
		DXPInstallationsRestController.class);

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;

	@Autowired
	private DXPActivationService _dxpActivationService;

	@Autowired
	private DXPManifestService _dxpManifestService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private EnvironmentClusterService _environmentClusterService;

	@Autowired
	private EnvironmentService _environmentService;

	@Autowired
	private JWTSignatureValidator _jwtSignatureValidator;

	@Autowired
	private KeyedLock _keyedLock;

}