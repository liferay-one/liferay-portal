/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.client.extension.util.spring.boot3.BaseRestController;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.exception.CommonLicenseKeyEntitlementException;
import com.liferay.one.exception.DuplicateAccountException;
import com.liferay.one.exception.LicenseKeyEntitlementException;
import com.liferay.one.exception.LicenseKeyValidationException;
import com.liferay.one.exception.NoSuchAccountException;
import com.liferay.one.exception.NoSuchActivationKeyException;
import com.liferay.one.exception.NoSuchEntitlementException;
import com.liferay.one.exception.NoSuchLicenseKeyException;
import com.liferay.one.exception.NoSuchProductException;
import com.liferay.one.exception.ProjectNotFoundException;
import com.liferay.one.exception.SalesforceQueryJobException;
import com.liferay.one.jira.exception.AccountNotFoundException;
import com.liferay.one.jira.exception.JiraAssetObjectException;
import com.liferay.one.service.UserAccountService;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.security.Principal;

import java.util.List;
import java.util.function.Function;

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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Amos Fong
 */
public abstract class OneBaseRestController extends BaseRestController {

	@ExceptionHandler(AccountNotFoundException.class)
	public ResponseEntity<?> handleException(
		AccountNotFoundException accountNotFoundException) {

		if (_log.isWarnEnabled()) {
			_log.warn("The account was not found", accountNotFoundException);
		}

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, "The account was not found");
	}

	@ExceptionHandler(DuplicateAccountException.class)
	public ResponseEntity<?> handleException(
		DuplicateAccountException duplicateAccountException) {

		if (_log.isWarnEnabled()) {
			_log.warn(duplicateAccountException);
		}

		return _toResponseEntity(
			HttpStatus.CONFLICT, duplicateAccountException.getMessage());
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<?> handleException(Exception exception) {
		_log.error("An unexpected error occurred", exception);

		return _toResponseEntity(
			HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
	}

	@ExceptionHandler(JiraAssetObjectException.class)
	public ResponseEntity<?> handleException(
		JiraAssetObjectException jiraAssetObjectException) {

		_log.error("The asset object was not found", jiraAssetObjectException);

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, jiraAssetObjectException.getMessage());
	}

	@ExceptionHandler(LicenseKeyEntitlementException.class)
	public ResponseEntity<?> handleException(
		LicenseKeyEntitlementException licenseKeyEntitlementException) {

		if (_log.isWarnEnabled()) {
			_log.warn(licenseKeyEntitlementException);
		}

		return _toResponseEntity(
			HttpStatus.CONFLICT, licenseKeyEntitlementException.getMessage());
	}

	@ExceptionHandler(LicenseKeyValidationException.class)
	public ResponseEntity<?> handleException(
		LicenseKeyValidationException licenseKeyValidationException) {

		_log.error(
			"The license key is not valid", licenseKeyValidationException);

		return _toResponseEntity(
			HttpStatus.BAD_REQUEST, licenseKeyValidationException.getMessage());
	}

	@ExceptionHandler(NoSuchAccountException.class)
	public ResponseEntity<?> handleException(
		NoSuchAccountException noSuchAccountException) {

		if (_log.isWarnEnabled()) {
			_log.warn(noSuchAccountException);
		}

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, "The account was not found");
	}

	@ExceptionHandler(NoSuchActivationKeyException.class)
	public ResponseEntity<?> handleException(
		NoSuchActivationKeyException noSuchActivationKeyException) {

		if (_log.isWarnEnabled()) {
			_log.warn(noSuchActivationKeyException);
		}

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, "The activation key was not found");
	}

	@ExceptionHandler(NoSuchEntitlementException.class)
	public ResponseEntity<?> handleException(
		NoSuchEntitlementException noSuchEntitlementException) {

		if (_log.isWarnEnabled()) {
			_log.warn(noSuchEntitlementException);
		}

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, "The entitlement was not found");
	}

	@ExceptionHandler(NoSuchLicenseKeyException.class)
	public ResponseEntity<?> handleException(
		NoSuchLicenseKeyException noSuchLicenseKeyException) {

		_log.error("The license key was not found", noSuchLicenseKeyException);

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, "The license key was not found");
	}

	@ExceptionHandler(NoSuchProductException.class)
	public ResponseEntity<?> handleException(
		NoSuchProductException noSuchProductException) {

		if (_log.isWarnEnabled()) {
			_log.warn(noSuchProductException);
		}

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, "The product was not found");
	}

	@ExceptionHandler(CommonLicenseKeyEntitlementException.class)
	public ResponseEntity<?> handleException(
		Principal principal,
		CommonLicenseKeyEntitlementException
			commonLicenseKeyEntitlementException) {

		if (_log.isWarnEnabled()) {
			_log.warn(
				StringBundler.concat(
					"User ", _getSubject(principal),
					" is not entitled to download a common license key for ",
					"product family ",
					commonLicenseKeyEntitlementException.getProductFamily()));
		}

		return _toResponseEntity(
			HttpStatus.FORBIDDEN,
			"You do not have permission to access this resource");
	}

	@ExceptionHandler(PrincipalException.class)
	public ResponseEntity<?> handleException(
		Principal principal, PrincipalException principalException) {

		_log.error(
			"Permission denied for " + _getSubject(principal),
			principalException);

		return _toResponseEntity(
			HttpStatus.FORBIDDEN,
			"You do not have permission to access this resource");
	}

	@ExceptionHandler(ProjectNotFoundException.class)
	public ResponseEntity<?> handleException(
		ProjectNotFoundException projectNotFoundException) {

		if (_log.isWarnEnabled()) {
			_log.warn("The project was not found", projectNotFoundException);
		}

		return _toResponseEntity(
			HttpStatus.NOT_FOUND, "The project was not found");
	}

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<?> handleException(
		ResponseStatusException responseStatusException) {

		_log.error(responseStatusException.getBody(), responseStatusException);

		return new ResponseEntity<>(
			responseStatusException.getBody(),
			responseStatusException.getStatusCode());
	}

	@ExceptionHandler(SalesforceQueryJobException.class)
	public ResponseEntity<?> handleException(
		SalesforceQueryJobException salesforceQueryJobException) {

		if (_log.isWarnEnabled()) {
			_log.warn(salesforceQueryJobException);
		}

		return _toResponseEntity(
			HttpStatus.BAD_REQUEST, salesforceQueryJobException.getMessage());
	}

	protected ResponseEntity<String> getDownloadResponseEntity(
		String body, String fileName, MediaType mediaType) {

		return ResponseEntity.ok(
		).contentType(
			mediaType
		).header(
			HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
			HttpHeaders.CONTENT_DISPOSITION
		).header(
			HttpHeaders.CONTENT_DISPOSITION,
			ContentDisposition.attachment(
			).filename(
				fileName
			).build(
			).toString()
		).body(
			body
		);
	}

	protected UserAccount getMyUserAccount(Jwt jwt) throws Exception {
		try {
			return _userAccountService.getMyUserAccount(jwt);
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn("Unable to get user account", exception);
			}

			throw new PrincipalException();
		}
	}

	protected boolean getRequiredBoolean(JSONObject jsonObject, String name)
		throws LicenseKeyValidationException {

		// An absent or malformed flag must not read as false. Defaulting it
		// turns a typo in the body into a deactivation the caller never asked
		// for.

		Object value = jsonObject.opt(name);

		if (!(value instanceof Boolean)) {
			throw new LicenseKeyValidationException(
				"No boolean " + name + " was given");
		}

		return (Boolean)value;
	}

	protected <T> ResponseEntity<String> getResponseEntity(
		List<T> items, Function<T, JSONObject> transformFunction) {

		JSONObject responseJSONObject = new JSONObject();

		JSONArray itemsJSONArray = new JSONArray();

		for (T item : items) {
			itemsJSONArray.put(transformFunction.apply(item));
		}

		responseJSONObject.put("items", itemsJSONArray);

		return new ResponseEntity<>(
			responseJSONObject.toString(), HttpStatus.OK);
	}

	private String _getSubject(Principal principal) {
		if (principal == null) {
			return "an unauthenticated request";
		}

		JwtAuthenticationToken jwtAuthenticationToken =
			(JwtAuthenticationToken)principal;

		Jwt jwt = jwtAuthenticationToken.getToken();

		return jwt.getSubject();
	}

	private ResponseEntity<ProblemDetail> _toResponseEntity(
		HttpStatus httpStatus, String detail) {

		return new ResponseEntity<>(
			ProblemDetail.forStatusAndDetail(httpStatus, detail), httpStatus);
	}

	private static final Log _log = LogFactory.getLog(
		OneBaseRestController.class);

	@Autowired
	private UserAccountService _userAccountService;

}