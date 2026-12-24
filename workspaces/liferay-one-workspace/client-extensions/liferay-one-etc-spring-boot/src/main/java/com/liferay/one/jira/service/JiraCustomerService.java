/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import com.liferay.one.jira.constants.ContactConstants;
import com.liferay.one.jira.util.AQLUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.Validator;

import java.net.URI;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Ibai Ruiz
 */
@Component
public class JiraCustomerService extends BaseWizardJiraService {

	public String getJiraAccountId(String emailAddress) {
		Matcher matcher = _emailAddressPattern.matcher(
			GetterUtil.getString(emailAddress));

		if (!matcher.matches()) {
			throw _createReporterException();
		}

		try {
			String objectId = _getContactObjectId(emailAddress);

			if (objectId == null) {
				throw _createReporterException();
			}

			String jiraAccountId = _getJiraAccountId(
				new JSONObject(
					get(
						getAuthorization(),
						_getURI(null, "object/" + objectId))));

			if (Validator.isNull(jiraAccountId)) {
				throw _createReporterException();
			}

			return jiraAccountId;
		}
		catch (ResponseStatusException responseStatusException) {
			throw responseStatusException;
		}
		catch (Exception exception) {
			_log.error(
				"Unable to read the Jira contact of a customer: " +
					_toMessage(exception));

			throw new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		}
	}

	private ResponseStatusException _createReporterException() {
		return new ResponseStatusException(
			HttpStatus.BAD_REQUEST, "JIRA_REPORTER_ERROR");
	}

	private String _getContactObjectId(String emailAddress) {
		JSONObject searchJSONObject = new JSONObject(
			post(
				new JSONObject(
				).put(
					"qlQuery",
					AQLUtil.builder(
						AQLUtil.getBaseAQL(
							_schemaName, ContactConstants.OBJECT_TYPE_NAME)
					).andEquals(
						emailAddress,
						ContactConstants.ATTRIBUTE_NAME_EMAIL_ADDRESS
					).build()
				).toString(),
				HashMapBuilder.put(
					HttpHeaders.AUTHORIZATION, getAuthorization()
				).put(
					HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE
				).build(),
				_getURI(1, "object/aql")));

		JSONArray valuesJSONArray = searchJSONObject.optJSONArray("values");

		if ((valuesJSONArray == null) || valuesJSONArray.isEmpty()) {
			return null;
		}

		return valuesJSONArray.getJSONObject(
			0
		).optString(
			"id", null
		);
	}

	private String _getJiraAccountId(JSONObject contactJSONObject) {
		JSONArray attributesJSONArray = contactJSONObject.optJSONArray(
			"attributes");

		if (attributesJSONArray == null) {
			return null;
		}

		for (int i = 0; i < attributesJSONArray.length(); i++) {
			JSONObject attributeJSONObject = attributesJSONArray.getJSONObject(
				i);

			JSONObject objectTypeAttributeJSONObject =
				attributeJSONObject.optJSONObject("objectTypeAttribute");

			if ((objectTypeAttributeJSONObject == null) ||
				!_jiraUserAttributeName.equals(
					objectTypeAttributeJSONObject.optString("name"))) {

				continue;
			}

			JSONArray objectAttributeValuesJSONArray =
				attributeJSONObject.optJSONArray("objectAttributeValues");

			if ((objectAttributeValuesJSONArray == null) ||
				objectAttributeValuesJSONArray.isEmpty()) {

				return null;
			}

			return objectAttributeValuesJSONArray.getJSONObject(
				0
			).optString(
				"searchValue", null
			);
		}

		return null;
	}

	private URI _getURI(Integer maxResults, String path) {
		UriComponentsBuilder uriComponentsBuilder =
			UriComponentsBuilder.fromUriString(
				StringBundler.concat(
					"https://api.atlassian.com/jsm/assets/workspace/",
					_workspaceId, "/v1/", path));

		if (maxResults != null) {
			uriComponentsBuilder.queryParam("maxResults", maxResults);
		}

		UriComponents uriComponents = uriComponentsBuilder.build();

		return uriComponents.toUri();
	}

	private String _toMessage(Exception exception) {
		if (exception instanceof WebClientResponseException) {
			WebClientResponseException webClientResponseException =
				(WebClientResponseException)exception;

			return "status " + webClientResponseException.getStatusCode();
		}

		Class<?> clazz = exception.getClass();

		return clazz.getSimpleName();
	}

	private static final Log _log = LogFactory.getLog(
		JiraCustomerService.class);

	private static final Pattern _emailAddressPattern = Pattern.compile(
		"[^\"\\s@]+@[^\"\\s@]+");

	@Value("${liferay.one.ticket.wizard.jira.customer.attribute:Jira User}")
	private String _jiraUserAttributeName;

	@Value("${liferay.one.jira.asset.schema.name}")
	private String _schemaName;

	@Value("${liferay.one.jira.workspace.id}")
	private String _workspaceId;

}