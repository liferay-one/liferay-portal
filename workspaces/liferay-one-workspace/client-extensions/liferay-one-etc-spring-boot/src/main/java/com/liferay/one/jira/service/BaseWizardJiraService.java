/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import com.liferay.client.extension.util.spring.boot3.service.BaseService;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.Validator;

import java.nio.charset.StandardCharsets;

import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;

/**
 * @author Ibai Ruiz
 */
public abstract class BaseWizardJiraService extends BaseService {

	protected String getAuthorization() {
		if (Validator.isNull(_jiraAPIEmailAddress) ||
			Validator.isNull(_jiraAPIToken)) {

			throw new IllegalStateException(
				"The Jira account of the ticket wizard is not set");
		}

		String credentials =
			_jiraAPIEmailAddress + StringPool.COLON + _jiraAPIToken;

		Base64.Encoder encoder = Base64.getEncoder();

		String encodedString = encoder.encodeToString(
			credentials.getBytes(StandardCharsets.UTF_8));

		return "Basic " + encodedString;
	}

	@Value("${liferay.one.ticket.wizard.jira.api.email.address:}")
	private String _jiraAPIEmailAddress;

	@Value("${liferay.one.ticket.wizard.jira.api.token:}")
	private String _jiraAPIToken;

}