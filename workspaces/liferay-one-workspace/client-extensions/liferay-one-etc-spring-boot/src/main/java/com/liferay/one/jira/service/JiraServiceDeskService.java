/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Ibai Ruiz
 */
@Component
public class JiraServiceDeskService extends BaseWizardJiraService {

	public void addInternalComment(String body, String issueKey) {
		Matcher matcher = _issueKeyPattern.matcher(issueKey);

		if (!matcher.matches()) {
			throw new IllegalArgumentException("The issue key is not valid");
		}

		UriComponents uriComponents = UriComponentsBuilder.fromUriString(
			StringBundler.concat(
				_jiraURL, "/rest/servicedeskapi/request/", issueKey, "/comment")
		).build();

		post(
			new JSONObject(
			).put(
				"body", body
			).put(
				"public", false
			).toString(),
			_getHeaders(), uriComponents.toUri());
	}

	public String createRequest(
		String raiseOnBehalfOf, JSONObject requestFieldValuesJSONObject,
		String requestTypeId, String serviceDeskId) {

		UriComponents uriComponents = UriComponentsBuilder.fromUriString(
			_jiraURL + "/rest/servicedeskapi/request"
		).build();

		JSONObject responseJSONObject = new JSONObject(
			post(
				new JSONObject(
				).put(
					"isAdfRequest", true
				).put(
					"raiseOnBehalfOf", raiseOnBehalfOf
				).put(
					"requestFieldValues", requestFieldValuesJSONObject
				).put(
					"requestTypeId", requestTypeId
				).put(
					"serviceDeskId", serviceDeskId
				).toString(),
				_getHeaders(), uriComponents.toUri()));

		String issueKey = responseJSONObject.getString("issueKey");

		Matcher matcher = _issueKeyPattern.matcher(issueKey);

		if (!matcher.matches()) {
			throw new IllegalStateException(
				"The answer of Jira has no valid issue key");
		}

		return issueKey;
	}

	public void updateIssue(JSONObject bodyJSONObject, String issueKey) {
		Matcher matcher = _issueKeyPattern.matcher(issueKey);

		if (!matcher.matches()) {
			throw new IllegalArgumentException("The issue key is not valid");
		}

		UriComponents uriComponents = UriComponentsBuilder.fromUriString(
			StringBundler.concat(_jiraURL, "/rest/api/3/issue/", issueKey)
		).build();

		put(bodyJSONObject.toString(), _getHeaders(), uriComponents.toUri());
	}

	private Map<String, String> _getHeaders() {
		return HashMapBuilder.put(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).put(
			HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE
		).build();
	}

	private static final Pattern _issueKeyPattern = Pattern.compile(
		"[A-Z][A-Z0-9_]*-[0-9]+");

	@Value("${liferay.one.jira.url}")
	private String _jiraURL;

}