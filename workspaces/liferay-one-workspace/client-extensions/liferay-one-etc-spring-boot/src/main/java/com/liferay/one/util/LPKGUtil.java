/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Category;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.one.constants.AppLicenseConstants;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.ArrayUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.TextFormatter;
import com.liferay.portal.kernel.util.Validator;

import java.io.File;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeMap;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * @author Beatriz Costa
 */
public class LPKGUtil {

	public static Properties createAppLicenseProperties(String productId) {
		Properties properties = new Properties();

		properties.setProperty(
			"license-version", AppLicenseConstants.VERIFIER_VERSION);
		properties.setProperty("product-id", productId);
		properties.setProperty(
			"product-version-id", AppLicenseConstants.PRODUCT_VERSION);

		return properties;
	}

	public static File createLPKGFile(
			Properties appLicenseProperties, Path directoryPath,
			String fileName, Map<String, File> files, Properties properties)
		throws IOException {

		Path path = directoryPath.resolve(fileName);

		try (ZipOutputStream zipOutputStream = new ZipOutputStream(
				Files.newOutputStream(path))) {

			for (Map.Entry<String, File> entry :
					new TreeMap<>(files).entrySet()) {

				zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));

				File file = entry.getValue();

				try {
					if ((appLicenseProperties == null) &&
						!_hasAppLicenseProperties(file)) {

						Files.copy(file.toPath(), zipOutputStream);
					}
					else {
						_writeDeployableFile(
							appLicenseProperties, file, zipOutputStream);
					}
				}
				catch (ZipException zipException) {
					throw new IllegalArgumentException(
						"The file " + entry.getKey() +
							" is not a valid archive",
						zipException);
				}

				zipOutputStream.closeEntry();
			}

			zipOutputStream.putNextEntry(
				new ZipEntry(_MARKETPLACE_PROPERTIES_FILE_NAME));

			properties.store(zipOutputStream, null);

			zipOutputStream.closeEntry();
		}

		return path.toFile();
	}

	public static Properties createMarketplaceProperties(
			Map<String, File> files, String iconURL, Product product,
			String version)
		throws IOException {

		List<String> bundles = new ArrayList<>();
		List<String> contextNames = new ArrayList<>();

		for (Map.Entry<String, File> entry : new TreeMap<>(files).entrySet()) {
			_addBundleOrContextName(
				bundles, contextNames, entry.getValue(), entry.getKey());
		}

		Properties properties = new Properties();

		properties.setProperty("bundles", StringUtil.merge(bundles));
		properties.setProperty("category", _getCategoryName(product));
		properties.setProperty("context-names", StringUtil.merge(contextNames));
		properties.setProperty(
			"description",
			HtmlUtil.stripHtml(
				GetterUtil.getString(_getValue(product.getDescription()))));
		properties.setProperty("icon-url", GetterUtil.getString(iconURL));
		properties.setProperty(
			"remote-app-id", String.valueOf(product.getProductId()));
		properties.setProperty("required", "false");
		properties.setProperty("restart-required", "false");
		properties.setProperty(
			"title", GetterUtil.getString(_getValue(product.getName())));
		properties.setProperty("version", version);

		return properties;
	}

	public static Map<String, File> getDeployableFiles(
			Path directoryPath, File file, String fileName)
		throws IOException {

		Map<String, File> deployableFiles = new LinkedHashMap<>();

		if (_isDeployable(fileName)) {
			deployableFiles.put(_getFileName(fileName), file);

			return deployableFiles;
		}

		if (!StringUtil.endsWith(
				StringUtil.toLowerCase(fileName), _EXTENSION_ZIP)) {

			return deployableFiles;
		}

		try (ZipFile zipFile = new ZipFile(file)) {
			Enumeration<? extends ZipEntry> enumeration = zipFile.entries();

			while (enumeration.hasMoreElements()) {
				ZipEntry zipEntry = enumeration.nextElement();

				String entryFileName = _getFileName(zipEntry.getName());

				if (zipEntry.isDirectory() ||
					entryFileName.startsWith(_PREFIX_APPLE_DOUBLE) ||
					!_isDeployable(entryFileName)) {

					continue;
				}

				if (deployableFiles.containsKey(entryFileName)) {
					throw new IllegalArgumentException(
						"Duplicate file " + entryFileName);
				}

				Path entryPath = Files.createTempFile(
					directoryPath, "entry-", ".tmp");

				try (InputStream inputStream = zipFile.getInputStream(
						zipEntry)) {

					Files.copy(
						inputStream, entryPath,
						StandardCopyOption.REPLACE_EXISTING);
				}

				deployableFiles.put(entryFileName, entryPath.toFile());
			}
		}
		catch (ZipException zipException) {
			throw new IllegalArgumentException(
				"The file " + fileName + " is not a valid archive",
				zipException);
		}

		return deployableFiles;
	}

	public static String getVersion(String appVersion, long publisherAssetId) {
		String major = "1";
		String micro = "0";
		String minor = "0";

		Matcher matcher = _appVersionPattern.matcher(
			StringUtil.trim(GetterUtil.getString(appVersion)));

		if (matcher.find()) {
			major = matcher.group(1);
			micro = GetterUtil.getString(matcher.group(3), "0");
			minor = GetterUtil.getString(matcher.group(2), "0");
		}

		return StringBundler.concat(
			Integer.parseInt(major), StringPool.PERIOD, Integer.parseInt(minor),
			StringPool.PERIOD, Integer.parseInt(micro), StringPool.PERIOD,
			String.format(_QUALIFIER_FORMAT, publisherAssetId));
	}

	private static void _addBundleOrContextName(
			List<String> bundles, List<String> contextNames, File file,
			String fileName)
		throws IOException {

		Attributes attributes = _getManifestAttributes(file, fileName);

		String bundleSymbolicName = null;

		if (attributes != null) {
			bundleSymbolicName = attributes.getValue("Bundle-SymbolicName");
		}

		if (Validator.isNotNull(bundleSymbolicName)) {
			int index = bundleSymbolicName.indexOf(CharPool.SEMICOLON);

			if (index != -1) {
				bundleSymbolicName = bundleSymbolicName.substring(0, index);
			}

			String contextName = GetterUtil.getString(
				attributes.getValue("Web-ContextPath"));

			if (contextName.startsWith(StringPool.SLASH)) {
				contextName = contextName.substring(1);
			}

			bundles.add(
				StringBundler.concat(
					StringUtil.trim(bundleSymbolicName), StringPool.POUND,
					GetterUtil.getString(
						attributes.getValue("Bundle-Version"), "0.0.0"),
					StringPool.POUND, contextName, StringPool.POUND));

			return;
		}

		if (StringUtil.endsWith(
				StringUtil.toLowerCase(fileName), _EXTENSION_WAR)) {

			contextNames.add(
				fileName.substring(
					0, fileName.length() - _EXTENSION_WAR.length()));
		}
	}

	private static String _getCategoryName(Product product) {
		Category[] categories = product.getCategories();

		if (ArrayUtil.isEmpty(categories)) {
			return StringPool.BLANK;
		}

		for (Category category : categories) {
			if (StringUtil.equalsIgnoreCase(
					category.getVocabulary(), _VOCABULARY_APP_CATEGORY)) {

				return TextFormatter.format(
					GetterUtil.getString(category.getName()), TextFormatter.J);
			}
		}

		return TextFormatter.format(
			GetterUtil.getString(categories[0].getName()), TextFormatter.J);
	}

	private static String _getFileName(String entryName) {
		int index = Math.max(
			entryName.lastIndexOf(CharPool.SLASH),
			entryName.lastIndexOf(CharPool.BACK_SLASH));

		return entryName.substring(index + 1);
	}

	private static Attributes _getManifestAttributes(File file, String fileName)
		throws IOException {

		try (JarFile jarFile = new JarFile(file)) {
			Manifest manifest = jarFile.getManifest();

			if (manifest == null) {
				return null;
			}

			return manifest.getMainAttributes();
		}
		catch (ZipException zipException) {
			throw new IllegalArgumentException(
				"The file " + fileName + " is not a valid archive",
				zipException);
		}
	}

	private static String _getValue(Map<String, String> map) {
		if (map == null) {
			return null;
		}

		return map.get("en_US");
	}

	private static boolean _hasAppLicenseProperties(File file)
		throws IOException {

		try (ZipFile zipFile = new ZipFile(file)) {
			if (zipFile.getEntry(_APP_LICENSE_PROPERTIES_FILE_NAME) != null) {
				return true;
			}

			return false;
		}
	}

	private static boolean _isDeployable(String fileName) {
		fileName = StringUtil.toLowerCase(fileName);

		if (StringUtil.endsWith(fileName, _EXTENSION_JAR) ||
			StringUtil.endsWith(fileName, _EXTENSION_WAR)) {

			return true;
		}

		return false;
	}

	private static void _writeDeployableFile(
			Properties appLicenseProperties, File file,
			OutputStream outputStream)
		throws IOException {

		OutputStream unclosableOutputStream = new FilterOutputStream(
			outputStream) {

			@Override
			public void close() throws IOException {
				flush();
			}

			@Override
			public void write(byte[] bytes, int offset, int length)
				throws IOException {

				out.write(bytes, offset, length);
			}

		};

		try (ZipFile zipFile = new ZipFile(file);
			ZipOutputStream zipOutputStream = new ZipOutputStream(
				unclosableOutputStream)) {

			Enumeration<? extends ZipEntry> enumeration = zipFile.entries();

			while (enumeration.hasMoreElements()) {
				ZipEntry zipEntry = enumeration.nextElement();

				if (Objects.equals(
						zipEntry.getName(),
						_APP_LICENSE_PROPERTIES_FILE_NAME)) {

					continue;
				}

				ZipEntry newZipEntry = new ZipEntry(zipEntry.getName());

				newZipEntry.setTime(zipEntry.getTime());

				zipOutputStream.putNextEntry(newZipEntry);

				try (InputStream inputStream = zipFile.getInputStream(
						zipEntry)) {

					inputStream.transferTo(zipOutputStream);
				}

				zipOutputStream.closeEntry();
			}

			if (appLicenseProperties == null) {
				return;
			}

			zipOutputStream.putNextEntry(
				new ZipEntry(_APP_LICENSE_PROPERTIES_FILE_NAME));

			appLicenseProperties.store(zipOutputStream, null);

			zipOutputStream.closeEntry();
		}
	}

	private static final String _APP_LICENSE_PROPERTIES_FILE_NAME =
		"META-INF/marketplace.properties";

	private static final String _EXTENSION_JAR = ".jar";

	private static final String _EXTENSION_WAR = ".war";

	private static final String _EXTENSION_ZIP = ".zip";

	private static final String _MARKETPLACE_PROPERTIES_FILE_NAME =
		"liferay-marketplace.properties";

	private static final String _PREFIX_APPLE_DOUBLE = "._";

	private static final String _QUALIFIER_FORMAT = "%012d";

	private static final String _VOCABULARY_APP_CATEGORY =
		"marketplace-category";

	private static final Pattern _appVersionPattern = Pattern.compile(
		"^[vV]?(\\d{1,9})(?:\\.(\\d{1,9}))?(?:\\.(\\d{1,9}))?");

}