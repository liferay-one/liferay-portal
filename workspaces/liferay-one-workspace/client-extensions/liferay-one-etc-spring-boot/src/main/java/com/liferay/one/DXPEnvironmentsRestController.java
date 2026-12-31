/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.ProductVersion;
import com.liferay.one.exception.ExpiredActivationTokenException;
import com.liferay.one.exception.InvalidDXPRequestException;
import com.liferay.one.exception.InvalidSignatureException;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Environment;
import com.liferay.one.model.EnvironmentQuota;
import com.liferay.one.model.Project;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.EnvironmentActivationPermission;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.DXPActivationService;
import com.liferay.one.service.DXPManifestService;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentQuotaService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.util.ActivationCodeUtil;
import com.liferay.one.util.JWTSignatureValidator;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.io.InputStream;

import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import java.text.ParseException;

import java.util.List;
import java.util.Objects;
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
						"lastCheckInDate",
						Objects.toString(
							environment.getLastCheckInDateInstant(), null)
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

			Entitlement dxpEntitlement = _dxpManifestService.getDXPEntitlement(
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
				_dxpActivationService.getActivationCodeLockKey(
					environment.getActivationCode()),
				() -> _deactivate(environmentExternalReferenceCode));
		}

		if (environment.isDeveloper()) {
			return _keyedLock.withLock(
				_dxpActivationService.getActivationCodeLockKey(
					environment.getActivationCode()),
				() -> _reactivate(environmentExternalReferenceCode));
		}

		return _keyedLock.withLock(
			_getEnvironmentTypeLockKey(
				projectExternalReferenceCode, environment.getType()),
			() -> _reactivate(environmentExternalReferenceCode));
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

		if (!_entitlementService.hasActiveDXPEntitlement(
				projectExternalReferenceCode,
				EnvironmentConstants.TYPE_DEVELOPER)) {

			return _toResponseEntity(
				HttpStatus.UNPROCESSABLE_ENTITY,
				StringBundler.concat(
					"Project ", projectExternalReferenceCode,
					" has no developer DXP entitlement"));
		}

		UserAccount userAccount = getMyUserAccount(jwt);

		Environment environment = _keyedLock.withLock(
			StringBundler.concat(
				projectExternalReferenceCode, StringPool.POUND,
				EnvironmentConstants.OFFERING_DXP, StringPool.POUND,
				EnvironmentConstants.TYPE_DEVELOPER, StringPool.POUND,
				userAccount.getId()),
			() -> {
				Environment developerEnvironment =
					_environmentService.fetchDXPDeveloperEnvironment(
						projectExternalReferenceCode, userAccount.getId());

				if (developerEnvironment != null) {
					return developerEnvironment;
				}

				return _environmentService.addPendingEnvironment(
					project.getAccountId(), ActivationCodeUtil.generate(), null,
					EnvironmentConstants.OFFERING_DXP,
					projectExternalReferenceCode,
					EnvironmentConstants.TYPE_DEVELOPER, userAccount.getId());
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

		_dxpActivationService.validateDXPVersion(dxpVersion);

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

		_dxpActivationService.validateInstallationPublicKey(
			installationId, publicKey);

		return _keyedLock.withLock(
			_dxpActivationService.getActivationCodeLockKey(activationCode),
			() -> _activateOffline(
				activationCode, dxpVersion, installationId,
				projectExternalReferenceCode, publicKey));
	}

	private ResponseEntity<?> _activateOffline(
			String activationCode, String dxpVersion, String installationId,
			String projectExternalReferenceCode, String publicKey)
		throws Exception {

		List<Environment> activationCodeEnvironments =
			_environmentService.getDXPEnvironmentsByActivationCode(
				activationCode);

		Environment environment = null;

		if (!activationCodeEnvironments.isEmpty()) {
			environment = activationCodeEnvironments.get(0);
		}

		if ((environment == null) ||
			!Objects.equals(
				projectExternalReferenceCode,
				environment.getProjectExternalReferenceCode())) {

			return _toResponseEntity(
				HttpStatus.NOT_FOUND, "The activation code was not found");
		}

		Environment developerEnvironment = null;
		boolean pending = Objects.equals(
			environment.getActivationStatus(),
			EnvironmentConstants.ACTIVATION_STATUS_PENDING);

		if (environment.isDeveloper()) {
			developerEnvironment =
				_dxpActivationService.getInstallationEnvironment(
					activationCodeEnvironments, installationId);

			if (developerEnvironment != null) {
				if (developerEnvironment.isDeactivated()) {
					return _toResponseEntity(
						HttpStatus.NOT_FOUND,
						"The installation is deactivated");
				}

				environment = developerEnvironment;
			}

			if (!_entitlementService.hasActiveDXPEntitlement(
					projectExternalReferenceCode,
					EnvironmentConstants.TYPE_DEVELOPER)) {

				return _toResponseEntity(
					HttpStatus.UNPROCESSABLE_ENTITY,
					"The project's developer entitlement has ended");
			}
		}
		else if (environment.isDeactivated()) {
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

		JSONObject manifestJSONObject =
			_dxpManifestService.getManifestJSONObject(
				EnvironmentConstants.ACTIVATION_MODE_OFFLINE, dxpVersion,
				environment, installationId, new JSONObject());

		if (manifestJSONObject == null) {
			return _toResponseEntity(
				HttpStatus.FORBIDDEN,
				"The project does not have a DXP entitlement");
		}

		Path path = _createOfflineActivationBundle(manifestJSONObject);

		try {
			if (environment.isDeveloper()) {
				_dxpActivationService.activateDeveloperInstallation(
					EnvironmentConstants.ACTIVATION_MODE_OFFLINE,
					developerEnvironment, activationCodeEnvironments,
					installationId, publicKey);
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

		if (!environment.isDeactivated()) {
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

	private String _getEnvironmentTypeLockKey(
		String projectExternalReferenceCode, String type) {

		return StringBundler.concat(
			projectExternalReferenceCode, StringPool.POUND,
			EnvironmentConstants.OFFERING_DXP, StringPool.POUND, type);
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

				if (!environment.isDeveloper() &&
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

	private ResponseEntity<?> _reactivate(
			String environmentExternalReferenceCode)
		throws Exception {

		Environment environment =
			_environmentService.fetchEnvironmentByExternalReferenceCode(
				environmentExternalReferenceCode);

		if (!environment.isDeactivated()) {
			return new ResponseEntity<>(HttpStatus.NO_CONTENT);
		}

		if (environment.isDeveloper()) {
			if (!_entitlementService.hasActiveDXPEntitlement(
					environment.getProjectExternalReferenceCode(),
					EnvironmentConstants.TYPE_DEVELOPER)) {

				return _toResponseEntity(
					HttpStatus.UNPROCESSABLE_ENTITY,
					"The project's developer entitlement has ended");
			}
		}
		else {
			EnvironmentQuota environmentQuota =
				_environmentQuotaService.getDXPEnvironmentQuota(
					environment.getProjectExternalReferenceCode(),
					environment.getType());

			if (!environmentQuota.isAvailable()) {
				return _toResponseEntity(
					HttpStatus.CONFLICT,
					StringBundler.concat(
						"There are no ", environment.getType(),
						" DXP installations left to activate"));
			}
		}

		String activationStatus =
			EnvironmentConstants.ACTIVATION_STATUS_PENDING;
		String installationId = environment.getExternalEnvironmentId();

		if (Validator.isNotNull(installationId)) {
			activationStatus = EnvironmentConstants.ACTIVATION_STATUS_ACTIVE;

			if (!environment.isDeveloper() &&
				_isActivated(installationId, environment.getPublicKey())) {

				return _toResponseEntity(
					HttpStatus.CONFLICT,
					"The installation is already activated with another " +
						"activation code");
			}
		}

		_environmentService.updateEnvironmentActivationStatus(
			activationStatus, null, environment.getId());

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
		).put(
			"type", environment.getType()
		);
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

	private static final Log _log = LogFactory.getLog(
		DXPEnvironmentsRestController.class);

	@Autowired
	private AdminPermission _adminPermission;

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
	private EnvironmentActivationPermission _environmentActivationPermission;

	@Autowired
	private EnvironmentQuotaService _environmentQuotaService;

	@Autowired
	private EnvironmentService _environmentService;

	@Autowired
	private JWTSignatureValidator _jwtSignatureValidator;

	@Autowired
	private KeyedLock _keyedLock;

}