/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.license;

import com.liferay.one.model.LicenseKey;
import com.liferay.portal.ee.license.shared.LicenseConstants;

import java.util.Date;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.XML;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Allen Ziegenfus
 */
@DisplayName("[CLS-LICENSEKEYEXPORTER] LicenseKeyExporter")
public class LicenseKeyExporterTest {

	@BeforeEach
	public void setUp() {
		_licenseKeyExporter = new LicenseKeyExporter();

		ReflectionTestUtils.setField(
			_licenseKeyExporter, "_licenseKeyGenerator",
			new LicenseKeyGenerator());
	}

	@Test
	public void testAggregateXMLsCombinesLicenses() throws Exception {
		String aggregateXML = _licenseKeyExporter.aggregateXMLs(
			new String[] {_toXML("KEY1"), _toXML("KEY2")});

		JSONObject jsonObject = XML.toJSONObject(aggregateXML);

		JSONObject licensesJSONObject = jsonObject.getJSONObject("licenses");

		JSONArray licenseJSONArray = licensesJSONObject.getJSONArray("license");

		Assertions.assertEquals(2, licenseJSONArray.length());

		JSONObject firstLicenseJSONObject = licenseJSONArray.getJSONObject(0);

		Assertions.assertEquals(
			"KEY1", firstLicenseJSONObject.getString("key"));

		JSONObject hostNamesJSONObject = firstLicenseJSONObject.getJSONObject(
			"host-names");

		Assertions.assertEquals(
			"host.example.com", hostNamesJSONObject.getString("host-name"));

		JSONObject secondLicenseJSONObject = licenseJSONArray.getJSONObject(1);

		Assertions.assertEquals(
			"KEY2", secondLicenseJSONObject.getString("key"));
	}

	@Test
	public void testGetFileNameFromFreeLicenseKey() {
		Assertions.assertEquals(
			"activation-key-dxp-7.4-production.xml",
			_licenseKeyExporter.getFileName(
				new LicenseKey(
					new JSONObject(
					).put(
						"accountName", "Liferay Free Activation Key"
					).put(
						"id", 1L
					).put(
						"licenseType", LicenseConstants.TYPE_FREE
					).put(
						"name", "Production"
					).put(
						"productName", "DXP"
					).put(
						"productVersion", "7.4"
					))));
	}

	@Test
	public void testGetFileNameFromLicenseKey() {
		Assertions.assertEquals(
			"activation-key-dxp-2025.q3.9-acme.xml",
			_licenseKeyExporter.getFileName(
				_toLicenseKey(1L, "KEY1", "key-1")));
	}

	@Test
	public void testGetFileNameFromLicenseKeyWithoutAnAccountName() {
		Assertions.assertEquals(
			"activation-key-dxp-7.4-production.xml",
			_licenseKeyExporter.getFileName(
				new LicenseKey(
					new JSONObject(
					).put(
						"id", 1L
					).put(
						"name", "Production"
					).put(
						"productName", "DXP"
					).put(
						"productVersion", "7.4"
					))));
	}

	@Test
	public void testGetFileNameFromLicenseKeys() {
		Assertions.assertEquals(
			"activation-key-dxp-acme.xml",
			_licenseKeyExporter.getFileName(
				List.of(
					_toLicenseKey(1L, "KEY1", "key-1"),
					_toLicenseKey(2L, "KEY2", "key-2"))));
	}

	@Test
	public void testGetFileNameHyphenatesTheProjectName() {
		Assertions.assertEquals(
			"activation-key-dxp-7.4-acme-corp-portal.xml",
			_licenseKeyExporter.getFileName("DXP", "7.4", "Acme Corp Portal!"));
	}

	@Test
	public void testGetFileNameKeepsUnicodeCharacters() {
		Assertions.assertEquals(
			"activation-key-dxp-7.2-servicios-tecnológicos-portales.xml",
			_licenseKeyExporter.getFileName(
				"DXP", "7.2", "Servicios Tecnológicos – Portales"));
	}

	@Test
	public void testGetFileNameLeavesOutABlankProjectName() {
		Assertions.assertEquals(
			"activation-key-dxp-7.4.xml",
			_licenseKeyExporter.getFileName("DXP", "7.4", "!!!"));
	}

	@Test
	public void testGetFileNameLeavesOutABlankVersion() {
		Assertions.assertEquals(
			"activation-key-dsr-developer.xml",
			_licenseKeyExporter.getFileName("DSR", null, "developer"));
	}

	@Test
	public void testGetFileNameStripsEdgeHyphens() {
		Assertions.assertEquals(
			"activation-key-dxp-7.4-acme-eu.xml",
			_licenseKeyExporter.getFileName("DXP", "7.4", "- Acme (EU) -"));
	}

	@Test
	public void testGetFileNameStripsPathSeparators() {
		Assertions.assertEquals(
			"activation-key-dxp-7.4-etccrond.xml",
			_licenseKeyExporter.getFileName(
				"DXP", "7.4", "../../../etc/cron.d"));
	}

	@Test
	public void testGetFileNameStripsQuotes() {
		Assertions.assertEquals(
			"activation-key-dxp-7.4-evil.xml",
			_licenseKeyExporter.getFileName("DXP", "7.4", "ev\"il"));
	}

	@Test
	public void testToXMLEscapesSpecialCharacters() throws Exception {
		String xml = _licenseKeyExporter.toXML(
			"TESTKEY", "Acme Corp", "Enterprise",
			LicenseConstants.TYPE_ENTERPRISE, 3, "Liferay DXP", "", "7.4",
			"Acme Corp", 0, 0, 0, 0L, 0L, "", "R&D <secure> \"team\"", "",
			"host.example.com", "127.0.0.1", "00:11:22:33:44:55", "srv-1",
			new Date(1000000000000L), new Date(2000000000000L));

		Assertions.assertTrue(xml.startsWith("<?xml "));

		JSONObject jsonObject = XML.toJSONObject(xml);

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertEquals(
			"Acme Corp", licenseJSONObject.getString("owner"));
		Assertions.assertEquals(
			"R&D <secure> \"team\"",
			licenseJSONObject.getString("description"));
		Assertions.assertEquals("TESTKEY", licenseJSONObject.getString("key"));
	}

	@Test
	public void testToXMLFormatsDates() throws Exception {
		String xml = _licenseKeyExporter.toXML(
			"TESTKEY", "Acme Corp", "Enterprise",
			LicenseConstants.TYPE_ENTERPRISE, 3, "Liferay DXP", "", "7.4",
			"Acme Corp", 0, 0, 0, 0L, 0L, "", "", "", "host.example.com",
			"127.0.0.1", "00:11:22:33:44:55", "srv-1", new Date(1000000000000L),
			new Date(2000000000000L));

		JSONObject jsonObject = XML.toJSONObject(xml);

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertEquals(
			"Wednesday, May 18, 2033 3:33:20 AM GMT",
			licenseJSONObject.getString("expiration-date"));
		Assertions.assertEquals(
			"Sunday, September 9, 2001 1:46:40 AM GMT",
			licenseJSONObject.getString("start-date"));
	}

	@Test
	public void testToXMLFromLicenseKey() throws Exception {
		String xml = _licenseKeyExporter.toXML(
			_toLicenseKey(1L, "KEY1", "key-1"));

		JSONObject jsonObject = XML.toJSONObject(xml);

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertEquals("KEY1", licenseJSONObject.getString("key"));
		Assertions.assertEquals(
			"owner@example.com", licenseJSONObject.getString("owner"));
		Assertions.assertEquals(
			"DXP", licenseJSONObject.getString("product-name"));
	}

	@Test
	public void testToXMLOmitsInstanceSizeBeforeVersion6() throws Exception {
		String xml = _licenseKeyExporter.toXML(
			"TESTKEY", "Acme Corp", "DXP Production",
			LicenseConstants.TYPE_PRODUCTION, 5, "DXP Production",
			LicenseConstants.PRODUCT_ID_PORTAL, "7.0", "Acme Corp", 0, 1, 0, 0L,
			0L, "Sizing 1", "", "", "host.example.com", "127.0.0.1", "", "",
			new Date(1000000000000L), new Date(2000000000000L));

		JSONObject jsonObject = XML.toJSONObject(xml);

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertFalse(licenseJSONObject.has("instance-size"));
	}

	@Test
	public void testToXMLWritesAVersion7AppLicense() throws Exception {
		LicenseKeyGenerator licenseKeyGenerator = new LicenseKeyGenerator();

		JSONObject jsonObject = XML.toJSONObject(
			_licenseKeyExporter.toXMLVersion7(
				"TESTKEY",
				licenseKeyGenerator.getProperties(
					"", "", LicenseConstants.TYPE_ENTERPRISE, 3,
					"Liferay Commerce", "APP-ENTRY-UUID", "1", "Acme Corp", 0,
					0, "", "Liferay Commerce DXP Installation", "",
					new Date(1000000000000L), new Date(2000000000000L),
					"active")));

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertEquals(
			"APP-ENTRY-UUID", licenseJSONObject.getString("product-id"));
		Assertions.assertEquals(
			"active", licenseJSONObject.getString("status"));
		Assertions.assertFalse(licenseJSONObject.has("account-name"));
		Assertions.assertFalse(licenseJSONObject.has("installation-id"));
		Assertions.assertFalse(licenseJSONObject.has("license-name"));
		Assertions.assertFalse(licenseJSONObject.has("max-cluster-nodes"));
	}

	@Test
	public void testToXMLWritesAVersion7ProductionLicense() throws Exception {
		LicenseKeyGenerator licenseKeyGenerator = new LicenseKeyGenerator();

		JSONObject jsonObject = XML.toJSONObject(
			_licenseKeyExporter.toXMLVersion7(
				"TESTKEY",
				licenseKeyGenerator.getProperties(
					"Acme Corp", "DXP Production",
					LicenseConstants.TYPE_PRODUCTION, 7, "DXP Production",
					LicenseConstants.PRODUCT_ID_PORTAL, "2027.Q1", "Acme Corp",
					3, 0, "Sizing 4", "", "INSTALLATION-ID",
					new Date(1000000000000L), new Date(2000000000000L), null)));

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertEquals(
			"INSTALLATION-ID", licenseJSONObject.getString("installation-id"));
		Assertions.assertEquals(
			LicenseConstants.TYPE_PRODUCTION,
			licenseJSONObject.getString("license-type"));
		Assertions.assertEquals(7, licenseJSONObject.getInt("license-version"));
		Assertions.assertEquals(
			3, licenseJSONObject.getInt("max-cluster-nodes"));
		Assertions.assertFalse(licenseJSONObject.has("host-names"));
		Assertions.assertFalse(licenseJSONObject.has("ip-addresses"));
		Assertions.assertFalse(licenseJSONObject.has("mac-addresses"));
		Assertions.assertFalse(licenseJSONObject.has("max-servers"));
		Assertions.assertFalse(licenseJSONObject.has("status"));
	}

	@Test
	public void testToXMLWritesMaxClusterNodes() throws Exception {
		String xml = _licenseKeyExporter.toXML(
			"Acme Corp", "DXP Non-Production (Virtual Cluster)",
			LicenseConstants.TYPE_VIRTUAL_CLUSTER, 6, "DXP Production", "",
			"2026.Q1", "Acme Corp", 3, 0, 0, 0L, 0L, "Sizing 4", "", "",
			new String[] {""}, new String[] {""}, new String[] {""},
			new String[] {""}, new Date(1000000000000L),
			new Date(2000000000000L));

		JSONObject jsonObject = XML.toJSONObject(xml);

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertEquals(
			3, licenseJSONObject.getInt("max-cluster-nodes"));
	}

	@Test
	public void testToXMLWritesStatus() throws Exception {
		LicenseKeyGenerator licenseKeyGenerator = new LicenseKeyGenerator();

		JSONObject jsonObject = XML.toJSONObject(
			_licenseKeyExporter.toXMLVersion7(
				"TESTKEY",
				licenseKeyGenerator.getProperties(
					"Acme Corp", "DXP Production",
					LicenseConstants.TYPE_PRODUCTION, 7, "DXP Production",
					LicenseConstants.PRODUCT_ID_PORTAL, "2027.Q1", "Acme Corp",
					3, 0, "Sizing 4", "", "INSTALLATION-ID",
					new Date(1000000000000L), new Date(2000000000000L),
					"deactivated")));

		JSONObject licenseJSONObject = jsonObject.getJSONObject("license");

		Assertions.assertEquals(
			"deactivated", licenseJSONObject.getString("status"));
	}

	private LicenseKey _toLicenseKey(
		long licenseKeyId, String key, String name) {

		return new LicenseKey(
			new JSONObject(
			).put(
				"accountName", "Acme"
			).put(
				"customExpirationDate", "2027-01-01T00:00:00Z"
			).put(
				"description", "Production license"
			).put(
				"hostName", "host.example.com"
			).put(
				"id", licenseKeyId
			).put(
				"ipAddresses", "127.0.0.1"
			).put(
				"key", key
			).put(
				"licenseName", "Enterprise"
			).put(
				"licenseType", LicenseConstants.TYPE_ENTERPRISE
			).put(
				"licenseVersion", 3
			).put(
				"macAddresses", "00:11:22:33:44:55"
			).put(
				"name", name
			).put(
				"owner", "owner@example.com"
			).put(
				"productExternalId", "portal"
			).put(
				"productName", "DXP"
			).put(
				"productVersion", "2025.q3.9"
			).put(
				"serverId", "srv-1"
			).put(
				"startDate", "2026-01-01T00:00:00Z"
			));
	}

	private String _toXML(String key) throws Exception {
		return _licenseKeyExporter.toXML(
			key, "Acme Corp", "Enterprise", LicenseConstants.TYPE_PRODUCTION, 4,
			"Liferay DXP", "", "7.4", "Acme Corp", 0, 1, 0, 0L, 0L, "",
			"Production license", "", "host.example.com", "127.0.0.1",
			"00:11:22:33:44:55", "srv-1", new Date(1000000000000L),
			new Date(2000000000000L));
	}

	private LicenseKeyExporter _licenseKeyExporter;

}