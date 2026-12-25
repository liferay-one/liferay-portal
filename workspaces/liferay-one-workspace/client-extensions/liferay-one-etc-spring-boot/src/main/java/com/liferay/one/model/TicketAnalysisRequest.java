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
public class TicketAnalysisRequest {

	public TicketAnalysisRequest(JSONObject jsonObject) {
		_description = _getString(jsonObject, "description", false);
		_environmentExternalReferenceCode = _getString(
			jsonObject, "environmentExternalReferenceCode", true);
		_environmentType = _getString(jsonObject, "environmentType", true);
		_language = _getString(jsonObject, "language", true);
		_offeringKey = _getString(jsonObject, "offeringKey", true);
		_version = _getString(jsonObject, "version", true);
	}

	public String getDescription() {
		return _description;
	}

	public String getEnvironmentExternalReferenceCode() {
		return _environmentExternalReferenceCode;
	}

	public String getEnvironmentType() {
		return _environmentType;
	}

	public String getLanguage() {
		return _language;
	}

	public List<String> getMalformedFields() {
		return List.copyOf(_malformedFields);
	}

	public String getOfferingKey() {
		return _offeringKey;
	}

	public String getVersion() {
		return _version;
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

	private final String _description;
	private final String _environmentExternalReferenceCode;
	private final String _environmentType;
	private final String _language;
	private final List<String> _malformedFields = new ArrayList<>();
	private final String _offeringKey;
	private final String _version;

}