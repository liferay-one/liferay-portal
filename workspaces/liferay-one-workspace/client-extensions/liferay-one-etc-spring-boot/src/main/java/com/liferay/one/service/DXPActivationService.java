/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.ProductVersion;
import com.liferay.one.exception.InvalidDXPRequestException;
import com.liferay.one.exception.InvalidSignatureException;
import com.liferay.one.model.Environment;
import com.liferay.one.util.JWTSignatureValidator;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Validator;

import com.nimbusds.jwt.SignedJWT;

import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Amos Fong
 */
@Component
public class DXPActivationService {

	public Environment activateDeveloperInstallation(
			String activationMode, Environment environment,
			List<Environment> activationCodeEnvironments, String installationId,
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

		for (Environment curEnvironment : activationCodeEnvironments) {
			if (!Objects.equals(
					curEnvironment.getActivationStatus(),
					EnvironmentConstants.ACTIVATION_STATUS_PENDING)) {

				continue;
			}

			_environmentService.updateDXPEnvironmentActivation(
				activationMode, curEnvironment.getId(), installationId,
				publicKey);

			return curEnvironment;
		}

		Environment firstEnvironment = activationCodeEnvironments.get(0);

		return _environmentService.addActiveEnvironment(
			firstEnvironment.getAccountEntryId(),
			firstEnvironment.getActivationCode(), activationMode, null,
			installationId, EnvironmentConstants.OFFERING_DXP,
			firstEnvironment.getProjectExternalReferenceCode(), publicKey,
			EnvironmentConstants.TYPE_DEVELOPER, firstEnvironment.getUserId());
	}

	public String getActivationCodeLockKey(String activationCode) {
		return StringBundler.concat(
			EnvironmentConstants.OFFERING_DXP, StringPool.POUND,
			activationCode);
	}

	public Environment getInstallationEnvironment(
		List<Environment> environments, String installationId) {

		for (Environment environment : environments) {
			if (Objects.equals(
					environment.getExternalEnvironmentId(), installationId)) {

				return environment;
			}
		}

		return null;
	}

	public Environment getInstallationEnvironment(
			List<Environment> environments, String installationId,
			SignedJWT signedJWT)
		throws Exception {

		Environment environment = getInstallationEnvironment(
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

	public void validateDXPVersion(String dxpVersion) throws Exception {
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

	public void validateInstallationPublicKey(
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

	private static final int _ENTITLEMENT_YEAR = 2027;

	@Autowired
	private EnvironmentService _environmentService;

	@Autowired
	private JWTSignatureValidator _jwtSignatureValidator;

}