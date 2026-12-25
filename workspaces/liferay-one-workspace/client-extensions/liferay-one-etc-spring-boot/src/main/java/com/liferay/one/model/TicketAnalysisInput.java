/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.petra.string.StringPool;

/**
 * @author Ibai Ruiz
 */
public class TicketAnalysisInput {

	public TicketAnalysisInput(
		String deployment, String description, String environment,
		String language, String offeringKey, String version) {

		_deployment = _getString(deployment);
		_description = _getString(description);
		_environment = _getString(environment);
		_language = _getString(language);
		_offeringKey = _getString(offeringKey);
		_version = _getString(version);
	}

	public String getDeployment() {
		return _deployment;
	}

	public String getDescription() {
		return _description;
	}

	public String getEnvironment() {
		return _environment;
	}

	public String getLanguage() {
		return _language;
	}

	public String getOfferingKey() {
		return _offeringKey;
	}

	public String getVersion() {
		return _version;
	}

	private String _getString(String value) {
		if (value == null) {
			return StringPool.BLANK;
		}

		return value;
	}

	private final String _deployment;
	private final String _description;
	private final String _environment;
	private final String _language;
	private final String _offeringKey;
	private final String _version;

}