/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.util;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Category;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;

import java.io.File;
import java.io.InputStream;
import java.io.StringReader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Beatriz Costa
 */
@DisplayName("[CLS-LPKGUTIL] LPKGUtil")
public class LPKGUtilTest {

	@Test
	public void testCreateLPKGFileIsFlatAndSorted() throws Exception {
		Map<String, File> files = new LinkedHashMap<>();

		files.put("b.war", _createJARFile("b.war", null, null, null));
		files.put("a.jar", _createJARFile("a.jar", null, null, null));

		Properties properties = new Properties();

		properties.setProperty("version", "1.0.42");

		File lpkgFile = LPKGUtil.createLPKGFile(
			null, _tempDirectoryPath, "PRODUCT_ERC.lpkg", files, properties);

		Assertions.assertEquals("PRODUCT_ERC.lpkg", lpkgFile.getName());

		try (ZipFile zipFile = new ZipFile(lpkgFile)) {
			List<String> entryNames = new ArrayList<>();

			zipFile.stream(
			).forEach(
				zipEntry -> entryNames.add(zipEntry.getName())
			);

			Assertions.assertEquals(
				List.of("a.jar", "b.war", "liferay-marketplace.properties"),
				entryNames);

			Properties lpkgProperties = new Properties();

			try (InputStream inputStream = zipFile.getInputStream(
					zipFile.getEntry("liferay-marketplace.properties"))) {

				lpkgProperties.load(inputStream);
			}

			Assertions.assertEquals(
				"1.0.42", lpkgProperties.getProperty("version"));
		}
	}

	@Test
	public void testCreateLPKGFileThrowsForInvalidArchive() throws Exception {
		Map<String, File> files = Map.of(
			"module.jar", _createFile("module.jar", "text"));
		Properties appLicenseProperties = LPKGUtil.createAppLicenseProperties(
			"PRODUCT_ERC");

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> LPKGUtil.createLPKGFile(
				appLicenseProperties, _tempDirectoryPath, "PRODUCT_ERC.lpkg",
				files, new Properties()));
	}

	@Test
	public void testCreateLPKGFileWithAppLicenseProperties() throws Exception {
		File lpkgFile = LPKGUtil.createLPKGFile(
			LPKGUtil.createAppLicenseProperties("PRODUCT_ERC"),
			_tempDirectoryPath, "PRODUCT_ERC.lpkg",
			Map.of(
				"module.jar",
				_createZIPFile(
					Map.of(
						"META-INF/marketplace.properties", "product-id=OLD",
						"com/acme/Module.class", "class"))),
			new Properties());

		Map<String, String> entries = _getEntries(lpkgFile, "module.jar");

		Assertions.assertEquals("class", entries.get("com/acme/Module.class"));

		Properties properties = new Properties();

		properties.load(
			new StringReader(entries.get("META-INF/marketplace.properties")));

		Assertions.assertEquals(
			Map.of(
				"license-version", "1.0.0", "product-id", "PRODUCT_ERC",
				"product-version-id", "1"),
			properties);
	}

	@Test
	public void testCreateLPKGFileWithoutAppLicenseProperties()
		throws Exception {

		File plainJARFile = _createZIPFile(
			Map.of("com/acme/Plain.class", "plain"));

		File lpkgFile = LPKGUtil.createLPKGFile(
			null, _tempDirectoryPath, "PRODUCT_ERC.lpkg",
			Map.of(
				"module.jar",
				_createZIPFile(
					Map.of(
						"META-INF/marketplace.properties", "product-id=OLD",
						"com/acme/Module.class", "class")),
				"plain.jar", plainJARFile),
			new Properties());

		Assertions.assertEquals(
			Map.of("com/acme/Module.class", "class"),
			_getEntries(lpkgFile, "module.jar"));

		try (ZipFile zipFile = new ZipFile(lpkgFile)) {
			Assertions.assertArrayEquals(
				Files.readAllBytes(plainJARFile.toPath()),
				zipFile.getInputStream(
					zipFile.getEntry("plain.jar")
				).readAllBytes());
		}
	}

	@Test
	public void testCreateMarketplaceProperties() throws Exception {
		Map<String, File> files = new LinkedHashMap<>();

		files.put(
			"web.jar",
			_createJARFile(
				"web.jar", "com.acme.web;singleton:=true", "1.0.1",
				"/acme-web"));
		files.put(
			"api.jar",
			_createJARFile("api.jar", "com.acme.api", "1.0.0", null));
		files.put(
			"legacy-theme.war",
			_createJARFile("legacy-theme.war", null, null, null));
		files.put("plain.jar", _createJARFile("plain.jar", null, null, null));

		Product product = new Product();

		product.setCategories(
			new Category[] {
				_createCategory("app", "marketplace-product-type"),
				_createCategory("payment-methods", "Marketplace-Category")
			});
		product.setDescription(
			Map.of("en_US", "<p>An <strong>app</strong> for DXP</p>"));
		product.setName(Map.of("en_US", "My App"));
		product.setProductId(42L);

		Properties properties = LPKGUtil.createMarketplaceProperties(
			files, "http://one.localhost/thumbnail.png", product,
			"1.0.0.000000000007");

		Assertions.assertEquals(
			"com.acme.api#1.0.0##,com.acme.web#1.0.1#acme-web#",
			properties.getProperty("bundles"));
		Assertions.assertEquals(
			"Payment Methods", properties.getProperty("category"));
		Assertions.assertEquals(
			"legacy-theme", properties.getProperty("context-names"));
		Assertions.assertEquals(
			"An app for DXP", properties.getProperty("description"));
		Assertions.assertEquals(
			"http://one.localhost/thumbnail.png",
			properties.getProperty("icon-url"));
		Assertions.assertEquals("42", properties.getProperty("remote-app-id"));
		Assertions.assertEquals("false", properties.getProperty("required"));
		Assertions.assertEquals(
			"false", properties.getProperty("restart-required"));
		Assertions.assertEquals("My App", properties.getProperty("title"));
		Assertions.assertEquals(
			"1.0.0.000000000007", properties.getProperty("version"));
	}

	@Test
	public void testCreateMarketplacePropertiesThrowsForInvalidArchive()
		throws Exception {

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> LPKGUtil.createMarketplaceProperties(
				Map.of("module.jar", _createFile("module.jar", "text")), null,
				new Product(), "1.0.0.000000000001"));
	}

	@Test
	public void testCreateMarketplacePropertiesWithoutAppCategory()
		throws Exception {

		Product product = new Product();

		product.setCategories(
			new Category[] {
				_createCategory("site-initializer", "marketplace-product-type")
			});

		Assertions.assertEquals(
			"Site Initializer",
			LPKGUtil.createMarketplaceProperties(
				Map.of(), null, product, "1.0.0.000000000001"
			).getProperty(
				"category"
			));

		Assertions.assertEquals(
			"",
			LPKGUtil.createMarketplaceProperties(
				Map.of(), null, new Product(), "1.0.0.000000000001"
			).getProperty(
				"category"
			));
	}

	@Test
	public void testGetDeployableFilesIgnoresOtherFiles() throws Exception {
		Assertions.assertTrue(
			LPKGUtil.getDeployableFiles(
				_tempDirectoryPath, _createFile("readme.txt", "text"),
				"readme.txt"
			).isEmpty());
	}

	@Test
	public void testGetDeployableFilesReturnsJARAndWARFiles() throws Exception {
		File jarFile = _createFile("module.jar", "jar");

		Assertions.assertEquals(
			Map.of("module.jar", jarFile),
			LPKGUtil.getDeployableFiles(
				_tempDirectoryPath, jarFile, "module.jar"));

		Assertions.assertEquals(
			Map.of("module.jar", jarFile),
			LPKGUtil.getDeployableFiles(
				_tempDirectoryPath, jarFile, "../lib/module.jar"));

		File warFile = _createFile("theme.WAR", "war");

		Assertions.assertEquals(
			Map.of("theme.WAR", warFile),
			LPKGUtil.getDeployableFiles(
				_tempDirectoryPath, warFile, "theme.WAR"));
	}

	@Test
	public void testGetDeployableFilesThrowsForDuplicateZIPEntries()
		throws Exception {

		File zipFile = _createZIPFile(
			Map.of("a/module.jar", "a", "b/module.jar", "b"));

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> LPKGUtil.getDeployableFiles(
				_tempDirectoryPath, zipFile, "package.zip"));
	}

	@Test
	public void testGetDeployableFilesThrowsForInvalidZIPFile()
		throws Exception {

		File file = _createFile("package.zip", "text");

		Assertions.assertThrows(
			IllegalArgumentException.class,
			() -> LPKGUtil.getDeployableFiles(
				_tempDirectoryPath, file, "package.zip"));
	}

	@Test
	public void testGetDeployableFilesUnpacksZIPFile() throws Exception {
		Map<String, String> entries = new LinkedHashMap<>();

		entries.put("../../escape.jar", "escape");
		entries.put("._theme.war", "apple double");
		entries.put("README.md", "readme");
		entries.put("__MACOSX/modules/._api.jar", "apple double");
		entries.put("modules/api.jar", "api");
		entries.put("modules/impl/impl.jar", "impl");
		entries.put("theme.war", "theme");

		Map<String, File> deployableFiles = LPKGUtil.getDeployableFiles(
			_tempDirectoryPath, _createZIPFile(entries), "package.zip");

		Assertions.assertEquals(
			List.of("escape.jar", "api.jar", "impl.jar", "theme.war"),
			new ArrayList<>(deployableFiles.keySet()));

		for (File file : deployableFiles.values()) {
			Assertions.assertEquals(
				_tempDirectoryPath,
				file.toPath(
				).getParent());
		}

		Assertions.assertEquals(
			"impl",
			Files.readString(
				deployableFiles.get(
					"impl.jar"
				).toPath()));
	}

	@Test
	public void testGetVersion() {
		Assertions.assertEquals(
			"1.0.0.000000000042", LPKGUtil.getVersion(null, 42));
		Assertions.assertEquals(
			"1.0.0.000000000042", LPKGUtil.getVersion("beta", 42));
		Assertions.assertEquals(
			"2.0.0.000000000042", LPKGUtil.getVersion("2", 42));
		Assertions.assertEquals(
			"2.1.0.000000000042", LPKGUtil.getVersion(" v2.01 ", 42));
		Assertions.assertEquals(
			"2.1.3.000000135670",
			LPKGUtil.getVersion("2.1.3.4-SNAPSHOT", 135670));
	}

	@Test
	public void testGetVersionIncreasesWithThePublisherAssetID() {
		String version = LPKGUtil.getVersion("1.0.0", 99);

		Assertions.assertTrue(
			version.compareTo(LPKGUtil.getVersion("1.0.0", 100)) < 0);
	}

	private Category _createCategory(String name, String vocabulary) {
		Category category = new Category();

		category.setName(name);
		category.setVocabulary(vocabulary);

		return category;
	}

	private File _createFile(String fileName, String content) throws Exception {
		Path path = Files.createTempDirectory(_tempDirectoryPath, "file-");

		return Files.writeString(
			path.resolve(fileName), content
		).toFile();
	}

	private File _createJARFile(
			String fileName, String bundleSymbolicName, String bundleVersion,
			String webContextPath)
		throws Exception {

		Manifest manifest = new Manifest();

		Attributes attributes = manifest.getMainAttributes();

		attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");

		if (bundleSymbolicName != null) {
			attributes.putValue("Bundle-SymbolicName", bundleSymbolicName);
			attributes.putValue("Bundle-Version", bundleVersion);
		}

		if (webContextPath != null) {
			attributes.putValue("Web-ContextPath", webContextPath);
		}

		Path path = Files.createTempDirectory(
			_tempDirectoryPath, "jar-"
		).resolve(
			fileName
		);

		JarOutputStream jarOutputStream = new JarOutputStream(
			Files.newOutputStream(path), manifest);

		jarOutputStream.close();

		return path.toFile();
	}

	private File _createZIPFile(Map<String, String> entries) throws Exception {
		Path path = Files.createTempDirectory(
			_tempDirectoryPath, "zip-"
		).resolve(
			"package.zip"
		);

		try (ZipOutputStream zipOutputStream = new ZipOutputStream(
				Files.newOutputStream(path))) {

			for (Map.Entry<String, String> entry : entries.entrySet()) {
				zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));

				zipOutputStream.write(
					entry.getValue(
					).getBytes(
						StandardCharsets.UTF_8
					));

				zipOutputStream.closeEntry();
			}
		}

		return path.toFile();
	}

	private Map<String, String> _getEntries(File lpkgFile, String fileName)
		throws Exception {

		Map<String, String> entries = new LinkedHashMap<>();

		try (ZipFile zipFile = new ZipFile(lpkgFile)) {
			ZipInputStream zipInputStream = new ZipInputStream(
				zipFile.getInputStream(zipFile.getEntry(fileName)));

			ZipEntry zipEntry = null;

			while ((zipEntry = zipInputStream.getNextEntry()) != null) {
				Assertions.assertNull(
					entries.put(
						zipEntry.getName(),
						new String(
							zipInputStream.readAllBytes(),
							StandardCharsets.ISO_8859_1)));
			}
		}

		return entries;
	}

	@TempDir
	private Path _tempDirectoryPath;

}