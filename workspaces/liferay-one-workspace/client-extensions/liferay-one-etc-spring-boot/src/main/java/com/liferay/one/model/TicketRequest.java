/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONObject;

/**
 * @author Ibai Ruiz
 */
public class TicketRequest {

	public TicketRequest(JSONObject jsonObject) {
		_description = _getString(jsonObject, "description", false);
		_summary = _getString(jsonObject, "summary", true);
		_environmentExternalReferenceCode = _getString(
			jsonObject, "environmentExternalReferenceCode", true);
		_environmentType = _getString(jsonObject, "environmentType", true);
		_offeringKey = _getString(jsonObject, "offeringKey", true);
		_version = _getString(jsonObject, "version", true);
		_componentKey = _getString(jsonObject, "componentKey", true);
		_systemStatusKey = _getString(jsonObject, "systemStatusKey", true);
		_confirmedIssueKey = _getString(jsonObject, "confirmedIssueKey", true);
		_dismissedIssueKey = _getString(jsonObject, "dismissedIssueKey", true);
		_requestId = _getString(jsonObject, "requestId", true);

		Object answerRejected = jsonObject.opt("answerRejected");

		if (answerRejected instanceof Boolean) {
			_answerRejected = (Boolean)answerRejected;
		}
		else {
			_answerRejected = false;

			if ((answerRejected != null) &&
				!JSONObject.NULL.equals(answerRejected)) {

				_malformedFields.add("answerRejected");
			}
		}
	}

	public String getComponentKey() {
		return _componentKey;
	}

	public String getConfirmedIssueKey() {
		return _confirmedIssueKey;
	}

	public String getDescription() {
		return _description;
	}

	public String getDismissedIssueKey() {
		return _dismissedIssueKey;
	}

	public String getEnvironmentExternalReferenceCode() {
		return _environmentExternalReferenceCode;
	}

	public String getEnvironmentType() {
		return _environmentType;
	}

	public List<String> getMalformedFields() {
		return List.copyOf(_malformedFields);
	}

	public String getOfferingKey() {
		return _offeringKey;
	}

	public String getRequestId() {
		return _requestId;
	}

	public String getSummary() {
		return _summary;
	}

	public String getSystemStatusKey() {
		return _systemStatusKey;
	}

	public String getVersion() {
		return _version;
	}

	public boolean isAnswerRejected() {
		return _answerRejected;
	}

	private String _getString(
		JSONObject jsonObject, String name, boolean trim) {

		Object value = jsonObject.opt(name);

		if ((value == null) || JSONObject.NULL.equals(value)) {
			return "";
		}

		if (!(value instanceof String)) {
			_malformedFields.add(name);

			return "";
		}

		String string = (String)value;

		if (trim) {
			return string.trim();
		}

		return string;
	}

	private final boolean _answerRejected;
	private final String _componentKey;
	private final String _confirmedIssueKey;
	private final String _description;
	private final String _dismissedIssueKey;
	private final String _environmentExternalReferenceCode;
	private final String _environmentType;
	private final List<String> _malformedFields = new ArrayList<>();
	private final String _offeringKey;
	private final String _requestId;
	private final String _summary;
	private final String _systemStatusKey;
	private final String _version;

}