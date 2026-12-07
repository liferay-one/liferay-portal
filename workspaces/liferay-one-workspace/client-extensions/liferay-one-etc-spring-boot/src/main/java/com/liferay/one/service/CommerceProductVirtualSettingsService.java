/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettings;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettingsFileEntry;
import com.liferay.headless.commerce.admin.catalog.client.http.HttpInvoker;
import com.liferay.headless.commerce.admin.catalog.client.pagination.Pagination;
import com.liferay.headless.commerce.admin.catalog.client.problem.Problem;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductVirtualSettingsFileEntryResource;
import com.liferay.headless.commerce.admin.catalog.client.resource.v1_0.ProductVirtualSettingsResource;
import com.liferay.headless.commerce.admin.catalog.client.serdes.v1_0.ProductVirtualSettingsSerDes;
import com.liferay.one.util.HTTPTimeoutUtil;
import com.liferay.one.util.LiferayVersionUtil;
import com.liferay.one.util.UserAgentUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.Validator;

import java.io.File;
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

import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * @author Amos Fong
 */
@Component
public class CommerceProductVirtualSettingsService extends OneBaseService {

	public ProductVirtualSettingsFileEntry addProductVirtualSettingsFileEntry(
			File file, long productVirtualSettingsId, String version)
		throws Exception {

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

		ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry =
			new ProductVirtualSettingsFileEntry();

		productVirtualSettingsFileEntry.setVersion(() -> version);

		return productVirtualSettingsFileEntryResource.
			postProductVirtualSettingIdProductVirtualSettingsFileEntry(
				productVirtualSettingsId, productVirtualSettingsFileEntry,
				HashMapBuilder.<String, File>put(
					"file", file
				).build());
	}

	public ProductVirtualSettings fetchProductVirtualSettings(long productId)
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

		HttpInvoker.HttpResponse httpResponse =
			productVirtualSettingsResource.
				getProductIdProductVirtualSettingsHttpResponse(productId);

		String content = httpResponse.getContent();

		if ((httpResponse.getStatusCode() < 200) ||
			(httpResponse.getStatusCode() > 299)) {

			throw new Problem.ProblemException(Problem.toDTO(content));
		}

		if (Validator.isNull(content)) {
			return null;
		}

		return ProductVirtualSettingsSerDes.toDTO(content);
	}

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
			long productId, String version)
		throws Exception {

		ProductVirtualSettingsFileEntry latestProductVirtualSettingsFileEntry =
			null;
		ProductVirtualSettingsFileEntry
			latestVersionListProductVirtualSettingsFileEntry = null;
		long latestVersionListOrdinal = -1;
		ProductVirtualSettingsFileEntry
			newestVersionListProductVirtualSettingsFileEntry = null;
		long newestVersionListOrdinal = -1;
		ProductVirtualSettingsFileEntry
			versionListProductVirtualSettingsFileEntry = null;

		String versionKey = LiferayVersionUtil.toVersionKey(version);

		for (ProductVirtualSettingsFileEntry productVirtualSettingsFileEntry :
				getProductVirtualSettingsFileEntries(productId)) {

			String curVersion = productVirtualSettingsFileEntry.getVersion();

			if (Validator.isNotNull(version) &&
				Objects.equals(curVersion, version)) {

				return productVirtualSettingsFileEntry;
			}

			if (LiferayVersionUtil.isVersionList(curVersion)) {
				if (LiferayVersionUtil.contains(curVersion, versionKey) &&
					((versionListProductVirtualSettingsFileEntry == null) ||
					 (productVirtualSettingsFileEntry.getId() >
						 versionListProductVirtualSettingsFileEntry.getId()))) {

					versionListProductVirtualSettingsFileEntry =
						productVirtualSettingsFileEntry;
				}

				long newestOrdinal = LiferayVersionUtil.getLatestOrdinal(
					curVersion, StringPool.BLANK);

				if ((newestOrdinal > newestVersionListOrdinal) ||
					((newestOrdinal >= 0) &&
					 (newestOrdinal == newestVersionListOrdinal) &&
					 (productVirtualSettingsFileEntry.getId() >
						 newestVersionListProductVirtualSettingsFileEntry.
							 getId()))) {

					newestVersionListOrdinal = newestOrdinal;
					newestVersionListProductVirtualSettingsFileEntry =
						productVirtualSettingsFileEntry;
				}

				if (Validator.isNotNull(version) &&
					Validator.isNull(versionKey)) {

					continue;
				}

				long ordinal = LiferayVersionUtil.getLatestOrdinal(
					curVersion, versionKey);

				if ((ordinal > latestVersionListOrdinal) ||
					((ordinal >= 0) && (ordinal == latestVersionListOrdinal) &&
					 (productVirtualSettingsFileEntry.getId() >
						 latestVersionListProductVirtualSettingsFileEntry.
							 getId()))) {

					latestVersionListOrdinal = ordinal;
					latestVersionListProductVirtualSettingsFileEntry =
						productVirtualSettingsFileEntry;
				}

				continue;
			}

			if (latestProductVirtualSettingsFileEntry == null) {
				latestProductVirtualSettingsFileEntry =
					productVirtualSettingsFileEntry;

				continue;
			}

			if (Validator.isNull(curVersion)) {
				continue;
			}

			int compareTo = curVersion.compareTo(
				latestProductVirtualSettingsFileEntry.getVersion());

			if (compareTo <= 0) {
				continue;
			}

			latestProductVirtualSettingsFileEntry =
				productVirtualSettingsFileEntry;
		}

		if (versionListProductVirtualSettingsFileEntry != null) {
			return versionListProductVirtualSettingsFileEntry;
		}

		if ((latestVersionListProductVirtualSettingsFileEntry != null) &&
			(Validator.isNull(version) ||
			 (LiferayVersionUtil.getOrdinal(versionKey) >
				 latestVersionListOrdinal))) {

			return latestVersionListProductVirtualSettingsFileEntry;
		}

		if (latestProductVirtualSettingsFileEntry != null) {
			return latestProductVirtualSettingsFileEntry;
		}

		if (latestVersionListProductVirtualSettingsFileEntry != null) {
			return latestVersionListProductVirtualSettingsFileEntry;
		}

		return newestVersionListProductVirtualSettingsFileEntry;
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

		ProductVirtualSettings productVirtualSettings =
			fetchProductVirtualSettings(productId);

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

	@Cacheable("productVirtualSettingsFileEntryChecksum")
	public String getSHA256Checksum(String src) throws Exception {
		MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

		HttpResponse<InputStream> httpResponse = getAssetHttpResponse(src);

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

		return hexFormat.formatHex(messageDigest.digest());
	}

	private static final int _BUFFER_SIZE = 8192;

}