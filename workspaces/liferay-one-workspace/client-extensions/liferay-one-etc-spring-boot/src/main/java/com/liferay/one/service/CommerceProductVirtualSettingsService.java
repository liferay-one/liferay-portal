/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettings;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductVirtualSettingsFileEntryResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductVirtualSettingsResource;
import com.liferay.one.constants.ProductVersion;
import com.liferay.one.model.PublisherAssetAttachment;
import com.liferay.one.util.HTTPTimeoutUtil;
import com.liferay.one.util.UserAgentUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.io.IOException;
import java.io.InputStream;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.security.MessageDigest;

import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * @author Amos Fong
 */
@Component
public class CommerceProductVirtualSettingsService extends OneBaseService {

	public ProductVirtualSettingsFileEntry fetchProductVirtualSettingsFileEntry(
			long productId, long productVirtualSettingsFileEntryId)
		throws Exception {

		for (ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry :
				getProductVirtualSettingsFileEntries(productId)) {

			if (Objects.equals(
					productVirtualSettingsFileEntry.getId(),
					productVirtualSettingsFileEntryId)) {

				return productVirtualSettingsFileEntry;
			}
		}

		return null;
	}

	public ProductVirtualSettingsFileEntry fetchProductVirtualSettingsFileEntry(
			long productId, String dxpVersion)
		throws Exception {

		Matcher matcher = ProductVersion.getQuarterlyReleaseMatcher(
			GetterUtil.getString(dxpVersion));

		if (!matcher.find()) {
			return null;
		}

		int dxpQuarterlyRelease = _getQuarterlyRelease(matcher);

		ProductVirtualSettingsFileEntry
			latestCompatibleProductVirtualSettingsFileEntry = null;
		int latestCompatibleQuarterlyRelease = -1;

		for (ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry :
				getProductVirtualSettingsFileEntries(productId)) {

			int quarterlyRelease = _getLatestCompatibleQuarterlyRelease(
				dxpQuarterlyRelease,
				productVirtualSettingsFileEntry.getVersion());

			if ((quarterlyRelease < 0) ||
				(quarterlyRelease < latestCompatibleQuarterlyRelease) ||
				((quarterlyRelease == latestCompatibleQuarterlyRelease) &&
				 (GetterUtil.getLong(productVirtualSettingsFileEntry.getId()) <
					 GetterUtil.getLong(
						 latestCompatibleProductVirtualSettingsFileEntry.
							 getId())))) {

				continue;
			}

			latestCompatibleProductVirtualSettingsFileEntry =
				productVirtualSettingsFileEntry;
			latestCompatibleQuarterlyRelease = quarterlyRelease;
		}

		return latestCompatibleProductVirtualSettingsFileEntry;
	}

	public HttpResponse<InputStream> getAssetHttpResponse(String assetURL)
		throws Exception {

		HttpClient httpClient = HTTPTimeoutUtil.newHttpClient();

		HttpRequest httpRequest = HttpRequest.newBuilder(
		).uri(
			URI.create(
				StringBundler.concat(
					lxcDXPServerProtocol, "://", lxcDXPMainDomain, assetURL))
		).header(
			HttpHeaders.AUTHORIZATION, getAuthorization()
		).timeout(
			HTTPTimeoutUtil.READ_TIMEOUT
		).GET(
		).build();

		HttpResponse<InputStream> httpResponse = httpClient.send(
			httpRequest, HttpResponse.BodyHandlers.ofInputStream());

		if (httpResponse.statusCode() >= HttpURLConnection.HTTP_BAD_REQUEST) {
			throw new IOException(
				StringBundler.concat(
					"Unable to download ", assetURL, " ",
					httpResponse.statusCode()));
		}

		return httpResponse;
	}

	public List<ProductVirtualSettingsFileEntry>
			getProductVirtualSettingsFileEntries(long productId)
		throws Exception {

		ProductVirtualSettingsResource productVirtualSettingsResource =
			ProductVirtualSettingsResource.builder(
			).endpoint(
				getDXPEndpointAddress(), lxcDXPServerProtocol
			).header(
				HttpHeaders.AUTHORIZATION, getAuthorization()
			).header(
				HttpHeaders.USER_AGENT,
				UserAgentUtil.getUserAgent(ProductVirtualSettingsResource.class)
			).build();

		ProductVirtualSettings productVirtualSettings =
			productVirtualSettingsResource.getProductIdProductVirtualSettings(
				productId);

		if (productVirtualSettings == null) {
			return Collections.emptyList();
		}

		ProductVirtualSettingsFileEntryResource
			productVirtualSettingsFileEntryResource =
				ProductVirtualSettingsFileEntryResource.builder(
				).endpoint(
					getDXPEndpointAddress(), lxcDXPServerProtocol
				).header(
					HttpHeaders.AUTHORIZATION, getAuthorization()
				).header(
					HttpHeaders.USER_AGENT,
					UserAgentUtil.getUserAgent(
						ProductVirtualSettingsFileEntryResource.class)
				).build();

		return List.copyOf(
			productVirtualSettingsFileEntryResource.
				getProductVirtualSettingIdProductVirtualSettingsFileEntriesPage(
					productVirtualSettings.getId(), Pagination.of(1, 100)
				).getItems());
	}

	@Cacheable(
		key = "#productVirtualSettingsFileEntry.id",
		value = "productVirtualSettingsFileEntryChecksum"
	)
	public String getSHA256Checksum(
			ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry)
		throws Exception {

		PublisherAssetAttachment publisherAssetAttachment = null;

		try {
			publisherAssetAttachment =
				_publisherAssetAttachmentService.fetchPublisherAssetAttachment(
					productVirtualSettingsFileEntry.getId());
		}
		catch (Exception exception) {
			_log.error(
				"Unable to get the publisher asset attachment of virtual " +
					"entry " + productVirtualSettingsFileEntry.getId(),
				exception);
		}

		if ((publisherAssetAttachment != null) &&
			Validator.isNotNull(publisherAssetAttachment.getSHA256Checksum())) {

			return publisherAssetAttachment.getSHA256Checksum();
		}

		MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

		HttpResponse<InputStream> httpResponse = getAssetHttpResponse(
			productVirtualSettingsFileEntry.getSrc());

		try (InputStream inputStream = httpResponse.body()) {
			byte[] buffer = new byte[_BUFFER_SIZE];

			while (true) {
				int count = inputStream.read(buffer);

				if (count == -1) {
					break;
				}

				messageDigest.update(buffer, 0, count);
			}
		}

		HexFormat hexFormat = HexFormat.of();

		String sha256Checksum = hexFormat.formatHex(messageDigest.digest());

		if (publisherAssetAttachment == null) {
			return sha256Checksum;
		}

		try {
			_publisherAssetAttachmentService.updatePublisherAssetAttachment(
				new JSONObject(
				).put(
					"sha256Checksum", sha256Checksum
				),
				publisherAssetAttachment.getId());
		}
		catch (Exception exception) {
			_log.error(
				"Unable to update publisher asset attachment " +
					publisherAssetAttachment.getId(),
				exception);
		}

		return sha256Checksum;
	}

	private int _getLatestCompatibleQuarterlyRelease(
		int dxpQuarterlyRelease, String versions) {

		int latestCompatibleQuarterlyRelease = -1;

		for (String version : StringUtil.split(versions)) {
			version = StringUtil.trim(version);

			boolean laterReleases = version.endsWith(StringPool.PLUS);

			if (laterReleases) {
				version = version.substring(0, version.length() - 1);
			}

			Matcher matcher = ProductVersion.getQuarterlyReleaseMatcher(
				version);

			if (!matcher.matches()) {
				continue;
			}

			int quarterlyRelease = _getQuarterlyRelease(matcher);

			if (!_isCompatible(
					dxpQuarterlyRelease, laterReleases, quarterlyRelease)) {

				continue;
			}

			latestCompatibleQuarterlyRelease = Math.max(
				latestCompatibleQuarterlyRelease, quarterlyRelease);
		}

		return latestCompatibleQuarterlyRelease;
	}

	private int _getQuarterlyRelease(Matcher matcher) {
		return (GetterUtil.getInteger(matcher.group(1)) * 10) +
			GetterUtil.getInteger(matcher.group(2));
	}

	private boolean _isCompatible(
		int dxpQuarterlyRelease, boolean laterReleases, int quarterlyRelease) {

		if ((quarterlyRelease == dxpQuarterlyRelease) ||
			(laterReleases && (quarterlyRelease < dxpQuarterlyRelease))) {

			return true;
		}

		return false;
	}

	private static final int _BUFFER_SIZE = 8192;

	private static final Log _log = LogFactory.getLog(
		CommerceProductVirtualSettingsService.class);

	@Autowired
	private PublisherAssetAttachmentService _publisherAssetAttachmentService;

}