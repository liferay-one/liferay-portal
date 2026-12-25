/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.ReleaseNotes;
import com.liferay.one.util.VersionUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.StringUtil;

import java.io.IOException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.time.Duration;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * @author Ibai Ruiz
 */
@Service
public class ReleaseNotesService {

	public ReleaseNotes getReleaseNotes(String version) {
		String exactVersion = VersionUtil.normalizeVersion(version);

		Matcher matcher = _exactVersionPattern.matcher(exactVersion);

		if (!matcher.matches()) {
			return null;
		}

		CompletableFuture<ReleaseNotes> completableFuture =
			CompletableFuture.supplyAsync(
				() -> _loadReleaseNotes(exactVersion));

		try {
			return completableFuture.get(_timeoutSeconds, TimeUnit.SECONDS);
		}
		catch (InterruptedException interruptedException) {
			Thread currentThread = Thread.currentThread();

			currentThread.interrupt();

			if (_log.isDebugEnabled()) {
				_log.debug(
					"The release notes of " + exactVersion + " are late",
					interruptedException);
			}

			return null;
		}
		catch (Exception exception) {
			_log.warn("The release notes of " + exactVersion + " are late");

			if (_log.isDebugEnabled()) {
				_log.debug(
					"The release notes of " + exactVersion + " are late",
					exception);
			}

			return null;
		}
	}

	protected String fetchText(URI uri) throws Exception {
		HttpClient httpClient = HttpClient.newBuilder(
		).connectTimeout(
			Duration.ofSeconds(_timeoutSeconds)
		).followRedirects(
			HttpClient.Redirect.NORMAL
		).build();

		HttpResponse<String> httpResponse = httpClient.send(
			HttpRequest.newBuilder(
				uri
			).GET(
			).timeout(
				Duration.ofSeconds(_timeoutSeconds)
			).build(),
			HttpResponse.BodyHandlers.ofString());

		if (httpResponse.statusCode() != 200) {
			throw new IOException(
				"Request failed with status " + httpResponse.statusCode());
		}

		return httpResponse.body();
	}

	private ReleaseNotes _getCached(String key) {
		synchronized (_releaseNotesByVersion) {
			ReleaseNotes releaseNotes = _releaseNotesByVersion.remove(key);

			if (releaseNotes != null) {
				_releaseNotesByVersion.put(key, releaseNotes);
			}

			return releaseNotes;
		}
	}

	private Map<String, String> _getReleaseURLs() throws Exception {
		synchronized (_releaseURLsLock) {
			if ((_releaseURLs != null) &&
				((System.currentTimeMillis() - _releaseURLsFetchedAt) <
					(60 * 60 * 1000))) {

				return _releaseURLs;
			}

			JSONArray releasesJSONArray = new JSONArray(
				fetchText(URI.create(_getReleasesURL() + "/releases.json")));

			Map<String, String> releaseURLs = new HashMap<>();

			for (int i = 0; i < releasesJSONArray.length(); i++) {
				JSONObject releaseJSONObject = releasesJSONArray.optJSONObject(
					i);

				if (releaseJSONObject == null) {
					continue;
				}

				String product = releaseJSONObject.optString(
					"product", StringPool.BLANK);
				String targetPlatformVersion = releaseJSONObject.optString(
					"targetPlatformVersion", StringPool.BLANK);
				String url = releaseJSONObject.optString(
					"url", StringPool.BLANK);

				if (!product.equals("dxp") || targetPlatformVersion.isEmpty() ||
					url.isEmpty()) {

					continue;
				}

				releaseURLs.put(
					_normalize(targetPlatformVersion),
					_removeTrailingSlashes(url));
			}

			_releaseURLs = releaseURLs;
			_releaseURLsFetchedAt = System.currentTimeMillis();

			return releaseURLs;
		}
	}

	private String _getReleasesURL() {
		return _removeTrailingSlashes(StringUtil.trim(_releasesURL));
	}

	private boolean _isWebURL(String url) {
		try {
			URI uri = URI.create(url);

			String scheme = uri.getScheme();

			if (Objects.equals(scheme, "http") ||
				Objects.equals(scheme, "https")) {

				return true;
			}

			return false;
		}
		catch (IllegalArgumentException illegalArgumentException) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"The release URL is not valid", illegalArgumentException);
			}

			return false;
		}
	}

	private ReleaseNotes _loadReleaseNotes(String exactVersion) {
		String key = _normalize(exactVersion);

		ReleaseNotes releaseNotes = _getCached(key);

		if (releaseNotes != null) {
			return releaseNotes;
		}

		try {
			Map<String, String> releaseURLs = _getReleaseURLs();

			String releaseURL = releaseURLs.get(key);

			if ((releaseURL == null) || !_isWebURL(releaseURL)) {
				_log.info("No release was found for " + exactVersion);

				return null;
			}

			String url = releaseURL + "/release-notes.txt";

			Set<String> issueKeys = new LinkedHashSet<>();

			Matcher matcher = _issueKeyPattern.matcher(
				fetchText(URI.create(url)));

			while (matcher.find()) {
				issueKeys.add(StringUtil.toUpperCase(matcher.group()));
			}

			if (issueKeys.isEmpty()) {
				_log.info(
					"The release notes of " + exactVersion +
						" contain no issues");

				return null;
			}

			releaseNotes = new ReleaseNotes(issueKeys, url, exactVersion);

			_put(key, releaseNotes);

			return releaseNotes;
		}
		catch (Exception exception) {
			Class<?> exceptionClass = exception.getClass();

			_log.warn(
				StringBundler.concat(
					"Unable to get the release notes of ", exactVersion, ": ",
					exceptionClass.getSimpleName()));

			return null;
		}
	}

	private String _normalize(String version) {
		String normalizedVersion = StringUtil.toLowerCase(
			StringUtil.trim(version), Locale.ROOT);

		Matcher matcher = _ltsSuffixPattern.matcher(normalizedVersion);

		return matcher.replaceFirst(StringPool.BLANK);
	}

	private void _put(String key, ReleaseNotes releaseNotes) {
		synchronized (_releaseNotesByVersion) {
			if (_releaseNotesByVersion.size() >= 30) {
				Set<String> keySet = _releaseNotesByVersion.keySet();

				Iterator<String> iterator = keySet.iterator();

				String eldestKey = iterator.next();

				_releaseNotesByVersion.remove(eldestKey);
			}

			_releaseNotesByVersion.put(key, releaseNotes);
		}
	}

	private String _removeTrailingSlashes(String url) {
		Matcher matcher = _trailingSlashesPattern.matcher(url);

		return matcher.replaceFirst(StringPool.BLANK);
	}

	private static final Log _log = LogFactory.getLog(
		ReleaseNotesService.class);

	private static final Pattern _exactVersionPattern = Pattern.compile(
		"\\d{4}\\.Q[1-4]\\.\\d+");
	private static final Pattern _issueKeyPattern = Pattern.compile(
		"\\bLPD-\\d+\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern _ltsSuffixPattern = Pattern.compile(
		"[\\s-]+lts$");
	private static final Pattern _trailingSlashesPattern = Pattern.compile(
		"/+$");

	private final Map<String, ReleaseNotes> _releaseNotesByVersion =
		new LinkedHashMap<>();
	private Map<String, String> _releaseURLs;
	private long _releaseURLsFetchedAt;
	private final Object _releaseURLsLock = new Object();

	@Value("${liferay.one.releases.url:https://releases.liferay.com}")
	private String _releasesURL;

	@Value("${liferay.one.releases.timeout.seconds:8}")
	private long _timeoutSeconds;

}