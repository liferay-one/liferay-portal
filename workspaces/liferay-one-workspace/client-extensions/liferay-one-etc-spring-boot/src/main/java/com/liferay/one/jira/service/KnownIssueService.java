/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import com.liferay.one.jira.util.JQLUtil;
import com.liferay.one.model.ReleaseNotes;
import com.liferay.one.service.ReleaseNotesService;
import com.liferay.one.util.KnownIssueUtil;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.StringUtil;

import java.net.URI;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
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
public class KnownIssueService extends BaseWizardJiraService {

	public List<JSONObject> getIssues(List<String> keys) {
		Set<String> issueKeys = _getIssueKeys(keys);

		if (issueKeys.isEmpty()) {
			return new ArrayList<>();
		}

		JSONObject resultJSONObject = search(JQLUtil.getKeysClause(issueKeys));

		String error = resultJSONObject.optString("error", StringPool.BLANK);

		if (!error.isEmpty()) {
			Set<String> remainingKeys = new LinkedHashSet<>(issueKeys);

			Pattern issueKeyPattern = _getIssueKeyPattern();

			Matcher matcher = issueKeyPattern.matcher(error);

			boolean missing = false;

			while (matcher.find()) {
				missing =
					remainingKeys.remove(
						StringUtil.toUpperCase(matcher.group())) ||
					missing;
			}

			if (!missing || remainingKeys.isEmpty()) {
				return new ArrayList<>();
			}

			resultJSONObject = search(JQLUtil.getKeysClause(remainingKeys));
		}

		return _sort(resultJSONObject.optJSONArray("issues"), issueKeys);
	}

	public List<JSONObject> getKnownIssueEvents(
		List<String> keys, String version) {

		Set<String> issueKeys = _getIssueKeys(keys);

		if (issueKeys.isEmpty()) {
			return new ArrayList<>();
		}

		List<JSONObject> issueJSONObjects;

		try {
			issueJSONObjects = getIssues(new ArrayList<>(issueKeys));
		}
		catch (ResponseStatusException responseStatusException) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"Unable to search the known issues",
					responseStatusException);
			}

			issueJSONObjects = new ArrayList<>();
		}

		if (issueJSONObjects.isEmpty()) {
			for (String issueKey : issueKeys) {
				issueJSONObjects.add(
					new JSONObject(
					).put(
						"fixVersions", new JSONArray()
					).put(
						"key", issueKey
					).put(
						"status", StringPool.BLANK
					).put(
						"summary", issueKey
					));
			}
		}

		List<JSONObject> eventJSONObjects = new ArrayList<>();

		ReleaseNotes releaseNotes = _releaseNotesService.getReleaseNotes(
			version);

		for (int i = 0; i < issueJSONObjects.size(); i++) {
			JSONObject issueJSONObject = issueJSONObjects.get(i);

			String alreadyIn = StringPool.BLANK;

			if ((releaseNotes != null) &&
				releaseNotes.hasIssueKey(issueJSONObject.optString("key"))) {

				alreadyIn = releaseNotes.getVersion();
			}

			eventJSONObjects.add(
				KnownIssueUtil.getKnownIssueEvent(
					alreadyIn, i, issueJSONObject));
		}

		return eventJSONObjects;
	}

	public JSONObject search(String jql) {
		List<String> projectKeys = _getProjectKeys();

		String restrictedJQL;

		try {
			restrictedJQL = JQLUtil.restrictToProjects(jql, projectKeys);
		}
		catch (IllegalArgumentException illegalArgumentException) {
			return _toErrorJSONObject(illegalArgumentException.getMessage());
		}

		String responseJSON;

		try {
			responseJSON = post(
				new JSONObject(
				).put(
					"fields",
					new JSONArray(
						new String[] {
							"description", "fixVersions", "resolution",
							"status", "summary"
						})
				).put(
					"jql", restrictedJQL
				).put(
					"maxResults", _maxResults
				).toString(),
				HashMapBuilder.put(
					HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE
				).put(
					HttpHeaders.AUTHORIZATION, getAuthorization()
				).put(
					HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE
				).build(),
				_getSearchURI());
		}
		catch (WebClientResponseException webClientResponseException) {
			if (HttpStatus.BAD_REQUEST.equals(
					webClientResponseException.getStatusCode())) {

				return _toErrorJSONObject(
					_getErrorMessage(
						webClientResponseException.getResponseBodyAsString()));
			}

			throw _createUnavailableException(webClientResponseException);
		}
		catch (Exception exception) {
			throw _createUnavailableException(exception);
		}

		try {
			return _toResultJSONObject(
				projectKeys, new JSONObject(responseJSON));
		}
		catch (Exception exception) {
			throw _createUnavailableException(exception);
		}
	}

	private ResponseStatusException _createUnavailableException(
		Exception exception) {

		Class<?> exceptionClass = exception.getClass();

		String message = exceptionClass.getSimpleName();

		if (exception instanceof WebClientResponseException) {
			WebClientResponseException webClientResponseException =
				(WebClientResponseException)exception;

			message = "status " + webClientResponseException.getStatusCode();
		}

		_log.error("Unable to search the known issues: " + message);

		return new ResponseStatusException(
			HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
	}

	private String _getErrorMessage(String body) {
		try {
			JSONArray errorMessagesJSONArray = new JSONObject(
				body
			).optJSONArray(
				"errorMessages"
			);

			if (errorMessagesJSONArray != null) {
				return StringUtil.merge(
					errorMessagesJSONArray.toList(), StringPool.SPACE);
			}
		}
		catch (Exception exception) {
			if (_log.isDebugEnabled()) {
				_log.debug("The Jira error is not JSON", exception);
			}
		}

		if ((body == null) || (body.length() <= _MAX_ERROR_LENGTH)) {
			return StringUtil.trim(body);
		}

		return body.substring(0, _MAX_ERROR_LENGTH);
	}

	private Pattern _getIssueKeyPattern() {
		return Pattern.compile(
			"\\b(?:" + StringUtil.merge(_getProjectKeys(), StringPool.PIPE) +
				")-\\d+\\b",
			Pattern.CASE_INSENSITIVE);
	}

	private Set<String> _getIssueKeys(List<String> keys) {
		Set<String> issueKeys = new LinkedHashSet<>();

		if (keys == null) {
			return issueKeys;
		}

		List<String> projectKeys = _getProjectKeys();

		for (String key : keys) {
			if (key == null) {
				continue;
			}

			String issueKey = StringUtil.toUpperCase(
				StringUtil.trim(key), Locale.ROOT);

			if (JQLUtil.isIssueKey(issueKey, projectKeys)) {
				issueKeys.add(issueKey);
			}

			if (issueKeys.size() >= _maxResults) {
				break;
			}
		}

		return issueKeys;
	}

	private List<String> _getProjectKeys() {
		return TransformUtil.transformToList(
			StringUtil.split(_projectKeys),
			projectKey -> {
				String trimmedProjectKey = StringUtil.toUpperCase(
					StringUtil.trim(projectKey), Locale.ROOT);

				if (trimmedProjectKey.isEmpty()) {
					return null;
				}

				return trimmedProjectKey;
			});
	}

	private URI _getSearchURI() {
		UriComponents uriComponents = UriComponentsBuilder.fromUriString(
			_jiraURL + "/rest/api/2/search/jql"
		).build();

		return uriComponents.toUri();
	}

	private String _removePlaceholders(String text) {
		Matcher matcher = _monospacePattern.matcher(text);

		String plainText = matcher.replaceAll("$1");

		plainText = StringUtil.replace(plainText, "{{", "{");

		return StringUtil.replace(plainText, "}}", "}");
	}

	private List<JSONObject> _sort(
		JSONArray issuesJSONArray, Set<String> keys) {

		List<JSONObject> issueJSONObjects = new ArrayList<>();

		if (issuesJSONArray == null) {
			return issueJSONObjects;
		}

		for (String key : keys) {
			for (int i = 0; i < issuesJSONArray.length(); i++) {
				JSONObject issueJSONObject = issuesJSONArray.getJSONObject(i);

				if (key.equals(issueJSONObject.optString("key"))) {
					issueJSONObjects.add(issueJSONObject);

					break;
				}
			}
		}

		return issueJSONObjects;
	}

	private JSONObject _toErrorJSONObject(String error) {
		return new JSONObject(
		).put(
			"count", 0
		).put(
			"error", error
		).put(
			"issues", new JSONArray()
		);
	}

	private JSONObject _toIssueJSONObject(JSONObject issueJSONObject) {
		JSONObject fieldsJSONObject = issueJSONObject.optJSONObject("fields");

		if (fieldsJSONObject == null) {
			fieldsJSONObject = new JSONObject();
		}

		JSONArray resultFixVersionsJSONArray = new JSONArray();

		JSONArray fixVersionsJSONArray = fieldsJSONObject.optJSONArray(
			"fixVersions");

		if (fixVersionsJSONArray != null) {
			for (int i = 0; i < fixVersionsJSONArray.length(); i++) {
				JSONObject versionJSONObject =
					fixVersionsJSONArray.optJSONObject(i);

				if (versionJSONObject == null) {
					continue;
				}

				resultFixVersionsJSONArray.put(
					versionJSONObject.optString("name", StringPool.BLANK));
			}
		}

		String description = _removePlaceholders(
			fieldsJSONObject.optString("description", StringPool.BLANK));

		if (description.length() > _maxDescriptionLength) {
			description = description.substring(0, _maxDescriptionLength);
		}

		return new JSONObject(
		).put(
			"description", description
		).put(
			"fixVersions", resultFixVersionsJSONArray
		).put(
			"key", issueJSONObject.optString("key", StringPool.BLANK)
		).put(
			"resolution", _toName(fieldsJSONObject.optJSONObject("resolution"))
		).put(
			"status", _toName(fieldsJSONObject.optJSONObject("status"))
		).put(
			"summary",
			_removePlaceholders(
				fieldsJSONObject.optString("summary", StringPool.BLANK))
		);
	}

	private String _toName(JSONObject jsonObject) {
		if (jsonObject == null) {
			return StringPool.BLANK;
		}

		return jsonObject.optString("name", StringPool.BLANK);
	}

	private JSONObject _toResultJSONObject(
		List<String> projectKeys, JSONObject responseJSONObject) {

		JSONArray issuesJSONArray = new JSONArray();

		JSONArray responseIssuesJSONArray = responseJSONObject.optJSONArray(
			"issues");

		if (responseIssuesJSONArray != null) {
			for (int i = 0; i < responseIssuesJSONArray.length(); i++) {
				JSONObject issueJSONObject =
					responseIssuesJSONArray.getJSONObject(i);

				if (!JQLUtil.isIssueKey(
						issueJSONObject.optString("key"), projectKeys)) {

					continue;
				}

				issuesJSONArray.put(_toIssueJSONObject(issueJSONObject));
			}
		}

		return new JSONObject(
		).put(
			"count", issuesJSONArray.length()
		).put(
			"issues", issuesJSONArray
		);
	}

	private static final int _MAX_ERROR_LENGTH = 300;

	private static final Log _log = LogFactory.getLog(KnownIssueService.class);

	private static final Pattern _monospacePattern = Pattern.compile(
		"\\{\\{([\\s\\S]*?)\\}\\}");

	@Value("${liferay.one.jira.url}")
	private String _jiraURL;

	@Value("${liferay.one.jira.known.issue.max.description.length:600}")
	private int _maxDescriptionLength;

	@Value("${liferay.one.jira.known.issue.max.results:10}")
	private int _maxResults;

	@Value("${liferay.one.jira.known.issue.projects:LPD,LPE}")
	private String _projectKeys;

	@Autowired
	private ReleaseNotesService _releaseNotesService;

}