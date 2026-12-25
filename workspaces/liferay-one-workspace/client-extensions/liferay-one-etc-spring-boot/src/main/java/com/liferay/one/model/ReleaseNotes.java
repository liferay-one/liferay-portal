/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.liferay.portal.kernel.util.StringUtil;

import java.util.Locale;
import java.util.Set;

/**
 * @author Ibai Ruiz
 */
public class ReleaseNotes {

	public ReleaseNotes(Set<String> issueKeys, String url, String version) {
		_issueKeys = Set.copyOf(issueKeys);
		_url = url;
		_version = version;
	}

	public Set<String> getIssueKeys() {
		return _issueKeys;
	}

	public String getURL() {
		return _url;
	}

	public String getVersion() {
		return _version;
	}

	public boolean hasIssueKey(String issueKey) {
		if (issueKey == null) {
			return false;
		}

		return _issueKeys.contains(
			StringUtil.toUpperCase(StringUtil.trim(issueKey), Locale.ROOT));
	}

	private final Set<String> _issueKeys;
	private final String _url;
	private final String _version;

}