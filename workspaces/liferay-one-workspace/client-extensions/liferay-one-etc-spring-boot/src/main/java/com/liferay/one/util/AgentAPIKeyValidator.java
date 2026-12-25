/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import java.nio.charset.StandardCharsets;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * @author Ibai Ruiz
 */
@Component
public class AgentAPIKeyValidator {

	public boolean isValid(Object actualKey) throws NoSuchAlgorithmException {
		if ((_apiKey == null) || _apiKey.isEmpty() ||
			!(actualKey instanceof String)) {

			return false;
		}

		return MessageDigest.isEqual(
			_digest(_apiKey), _digest((String)actualKey));
	}

	private byte[] _digest(String value) throws NoSuchAlgorithmException {
		MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

		return messageDigest.digest(value.getBytes(StandardCharsets.UTF_8));
	}

	@Value("${liferay.one.ticket.wizard.agent.api.key:}")
	private String _apiKey;

}