/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.license;

import com.liferay.one.model.LicenseKey;
import com.liferay.one.util.LocaleUtil;
import com.liferay.one.xml.Document;
import com.liferay.one.xml.Element;
import com.liferay.one.xml.SAXReaderUtil;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.text.DateFormat;
import java.text.SimpleDateFormat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Amos Fong
 */
@Component
public class LicenseKeyExporter {

	public String aggregateXMLs(String[] xmls) throws Exception {
		Document document = SAXReaderUtil.createDocument();

		Element rootElement = document.addElement("licenses");

		for (String xml : xmls) {
			Document curDocument = SAXReaderUtil.read(xml);

			rootElement.add(curDocument.getRootElement());
		}

		return document.formattedString();
	}

	public String getFileName(LicenseKey licenseKey) {
		return getFileName(
			licenseKey.getProductName(), licenseKey.getProductVersion(),
			_getName(licenseKey));
	}

	public String getFileName(List<LicenseKey> licenseKeys) {
		if (licenseKeys.size() == 1) {
			return getFileName(licenseKeys.get(0));
		}

		Set<String> licenseKeyNames = new LinkedHashSet<>();
		Set<String> productNames = new LinkedHashSet<>();

		for (LicenseKey licenseKey : licenseKeys) {
			licenseKeyNames.add(_getName(licenseKey));
			productNames.add(licenseKey.getProductName());
		}

		return getFileName(
			productNames.toArray(new String[0]),
			licenseKeyNames.toArray(new String[0]));
	}

	public String getFileName(
		String productName, String productVersion, String licenseKeyName) {

		StringBundler sb = new StringBundler(6);

		productName = StringUtil.extractChars(productName);

		sb.append("activation-key-");
		sb.append(productName);

		if (Validator.isNotNull(productVersion)) {
			sb.append(StringPool.DASH);
			sb.append(productVersion);
		}

		String fileNamePart = _toFileNamePart(licenseKeyName);

		if (Validator.isNotNull(fileNamePart)) {
			sb.append(StringPool.DASH);
			sb.append(fileNamePart);
		}

		return formatFileName(sb.toString());
	}

	public String getFileName(String[] productNames, String[] licenseKeyNames) {
		StringBundler sb = new StringBundler(
			1 + (2 * productNames.length) + (2 * licenseKeyNames.length));

		sb.append("activation-key");

		for (String productName : productNames) {
			sb.append(StringPool.DASH);
			sb.append(StringUtil.extractChars(productName));
		}

		for (String licenseKeyName : licenseKeyNames) {
			String fileNamePart = _toFileNamePart(licenseKeyName);

			if (Validator.isNull(fileNamePart)) {
				continue;
			}

			sb.append(StringPool.DASH);
			sb.append(fileNamePart);
		}

		return formatFileName(sb.toString());
	}

	public String toXML(LicenseKey licenseKey) throws Exception {
		String key = licenseKey.getKey();

		if (_isXMLDocument(key)) {
			return key;
		}

		return toXML(
			key, licenseKey.getAccountName(), licenseKey.getLicenseName(),
			licenseKey.getLicenseType(), licenseKey.getLicenseVersion(),
			licenseKey.getProductName(), licenseKey.getProductExternalId(),
			licenseKey.getProductVersion(), licenseKey.getOwner(),
			licenseKey.getMaxClusterNodes(), licenseKey.getMaxServers(),
			licenseKey.getMaxHttpSessions(), licenseKey.getMaxConcurrentUsers(),
			licenseKey.getMaxUsers(), licenseKey.getSizing(),
			licenseKey.getDescription(), licenseKey.getDomains(),
			licenseKey.getHostName(), licenseKey.getIpAddresses(),
			licenseKey.getMacAddresses(), licenseKey.getServerId(),
			Date.from(licenseKey.getStartDateInstant()),
			Date.from(licenseKey.getCustomExpirationDateInstant()));
	}

	public String toXML(List<LicenseKey> licenseKeys) throws Exception {
		String[] xmls = new String[licenseKeys.size()];

		for (int i = 0; i < licenseKeys.size(); i++) {
			xmls[i] = toXML(licenseKeys.get(i));
		}

		return aggregateXMLs(xmls);
	}

	public String toXML(
			String accountName, String licenseEntryName, String licenseType,
			int licenseVersion, String productName, String productId,
			String productVersion, String owner, int maxClusterNodes,
			int maxServers, int maxHttpSessions, long maxConcurrentUsers,
			long maxUsers, String sizing, String description, String domains,
			String[] hostNames, String[] ipAddresses, String[] macAddresses,
			String[] serverIds, Date startDate, Date expirationDate)
		throws Exception {

		Map<String, String> properties = _licenseKeyGenerator.getProperties(
			accountName, licenseEntryName, licenseType, licenseVersion,
			productName, productId, productVersion, owner, maxClusterNodes,
			maxServers, maxHttpSessions, maxConcurrentUsers, maxUsers, sizing,
			description, domains, hostNames[0], ipAddresses[0], macAddresses[0],
			serverIds[0], startDate, expirationDate);

		if ((licenseVersion >= 4) &&
			licenseType.equals(LicenseConstants.TYPE_PRODUCTION)) {

			properties.put("maxServers", String.valueOf(serverIds.length));
		}

		Document document = toXMLVersion3_4(properties, StringPool.BLANK, true);

		Element rootElement = document.getRootElement();

		List<String> allHostNames = new ArrayList<>();
		List<String> allIpAddresses = new ArrayList<>();
		List<String> allMacAddresses = new ArrayList<>();

		Element serversElement = rootElement.addElement("servers");

		for (int i = 0; i < serverIds.length; i++) {
			Map<String, String> curProperties =
				_licenseKeyGenerator.getProperties(
					accountName, licenseEntryName, licenseType, licenseVersion,
					productName, productId, productVersion, owner,
					maxClusterNodes, maxServers, maxHttpSessions,
					maxConcurrentUsers, maxUsers, sizing, description, domains,
					hostNames[i], ipAddresses[i], macAddresses[i], serverIds[i],
					startDate, expirationDate);

			Element serverElement = serversElement.addElement("server");

			exportServerToXML(serverElement, curProperties);

			String curHostName = curProperties.get("hostNames");

			if (Validator.isNotNull(curHostName)) {
				allHostNames.add(curHostName);
			}

			List<String> curIpAddresses = ListUtil.fromArray(
				StringUtil.split(curProperties.get("ipAddresses")));

			allIpAddresses.addAll(curIpAddresses);

			List<String> curMacAddresses = ListUtil.fromArray(
				StringUtil.split(curProperties.get("macAddresses")));

			allMacAddresses.addAll(curMacAddresses);
		}

		properties.put("hostNames", StringUtil.merge(allHostNames));
		properties.put("ipAddresses", StringUtil.merge(allIpAddresses));
		properties.put("macAddresses", StringUtil.merge(allMacAddresses));

		String key = _licenseKeyGenerator.encrypt(properties);

		_addElement(rootElement, "key", key);

		return document.formattedString();
	}

	public String toXML(
			String key, String accountName, String licenseEntryName,
			String licenseType, int licenseVersion, String productName,
			String productId, String productVersion, String owner,
			int maxClusterNodes, int maxServers, int maxHttpSessions,
			long maxConcurrentUsers, long maxUsers, String sizing,
			String description, String domains, String hostNames,
			String ipAddresses, String macAddresses, String serverIds,
			Date startDate, Date expirationDate)
		throws Exception {

		Document document = null;

		Map<String, String> properties = _licenseKeyGenerator.getProperties(
			accountName, licenseEntryName, licenseType, licenseVersion,
			productName, productId, productVersion, owner, maxClusterNodes,
			maxServers, maxHttpSessions, maxConcurrentUsers, maxUsers, sizing,
			description, domains, hostNames, ipAddresses, macAddresses,
			serverIds, startDate, expirationDate);

		if (licenseVersion >= 3) {
			document = toXMLVersion3_4(properties, key, false);
		}
		else {
			document = toXMLVersion2(properties, key);
		}

		return document.formattedString();
	}

	public String toXMLVersion7(Map<String, String> properties)
		throws Exception {

		return toXMLVersion7(properties, Collections.emptyList());
	}

	public String toXMLVersion7(
			Map<String, String> properties,
			List<Map<String, String>> appsProperties)
		throws Exception {

		Document document = SAXReaderUtil.createDocument();

		Element rootElement = document.addElement("license");

		_addElement(
			rootElement, "account-name", properties.get("accountEntryName"));
		_addElement(rootElement, "description", properties.get("description"));
		_addOptionalElement(
			rootElement, "expiration-date",
			_formatLicenseDate(properties.get("expirationDate")));
		_addElement(
			rootElement, "installation-id", properties.get("installationId"));
		_addOptionalElement(
			rootElement, "instance-size", properties.get("instanceSize"));
		_addElement(rootElement, "license-version", properties.get("version"));
		_addOptionalElement(
			rootElement, "max-cluster-nodes",
			GetterUtil.getInteger(properties.get("maxClusterNodes")));
		_addOptionalElement(
			rootElement, "max-http-sessions",
			GetterUtil.getInteger(properties.get("maxHttpSessions")));
		_addOptionalElement(
			rootElement, "perpetual",
			GetterUtil.getBoolean(properties.get("perpetual")));
		_addOptionalElement(
			rootElement, "product-category", properties.get("productCategory"));
		_addElement(rootElement, "product-id", _getProductId(properties));
		_addElement(
			rootElement, "product-name", properties.get("productEntryName"));
		_addElement(
			rootElement, "product-version", properties.get("productVersion"));
		_addElement(
			rootElement, "start-date",
			_formatLicenseDate(properties.get("startDate")));
		_addElement(rootElement, "status", properties.get("status"));

		if (ListUtil.isNotEmpty(appsProperties)) {
			_addAppElements(rootElement.addElement("apps"), appsProperties);
		}

		_addElement(
			rootElement, "key",
			_licenseKeyGenerator.encrypt(document.formattedString()));

		return document.formattedString();
	}

	protected void exportServerToXML(
		Element element, Map<String, String> properties) {

		Element hostNamesElement = element.addElement("host-names");

		String[] hostNames = StringUtil.split(properties.get("hostNames"));

		for (String hostName : hostNames) {
			_addElement(hostNamesElement, "host-name", hostName);
		}

		Element ipAddressesElement = element.addElement("ip-addresses");

		String[] ipAddresses = StringUtil.split(properties.get("ipAddresses"));

		for (String ipAddress : ipAddresses) {
			_addElement(ipAddressesElement, "ip-address", ipAddress);
		}

		Element macAddressesElement = element.addElement("mac-addresses");

		String[] macAddresses = StringUtil.split(
			properties.get("macAddresses"));

		for (String macAddress : macAddresses) {
			_addElement(macAddressesElement, "mac-address", macAddress);
		}

		String[] serverIds = StringUtil.split(properties.get("serverIds"));

		if (serverIds.length > 0) {
			Element serverIdElement = element.addElement("server-ids");

			for (String serverId : serverIds) {
				_addElement(serverIdElement, "server-id", serverId);
			}
		}
	}

	protected String formatFileName(String fileName) {
		fileName = StringUtil.replace(
			fileName, CharPool.SPACE, StringPool.BLANK);
		fileName = StringUtil.replace(
			fileName, CharPool.SLASH, StringPool.BLANK);
		fileName = StringUtil.replace(
			fileName, CharPool.BACK_SLASH, StringPool.BLANK);
		fileName = StringUtil.replace(
			fileName, CharPool.QUOTE, StringPool.BLANK);
		fileName = StringUtil.toLowerCase(fileName, Locale.ROOT);
		fileName = fileName.substring(0, Math.min(fileName.length(), 251));

		return fileName.concat(".xml");
	}

	protected Document toXMLVersion2(Map<String, String> properties, String key)
		throws Exception {

		Document document = SAXReaderUtil.createDocument();

		Element rootElement = document.addElement("license");

		String licenseEntryType = properties.get("type");

		_addElement(
			rootElement, "account-name", properties.get("accountEntryName"));

		_addElement(rootElement, "owner", properties.get("owner"));

		_addElement(rootElement, "description", properties.get("description"));

		_addElement(
			rootElement, "product-name", properties.get("productEntryName"));

		_addElement(
			rootElement, "product-version", properties.get("productVersion"));

		_addElement(
			rootElement, "license-name", properties.get("licenseEntryName"));

		_addElement(rootElement, "license-type", licenseEntryType);

		_addElement(rootElement, "license-version", properties.get("version"));

		_addElement(
			rootElement, "start-date",
			_formatLicenseDate(properties.get("startDate")));
		_addElement(
			rootElement, "expiration-date",
			_formatLicenseDate(properties.get("expirationDate")));

		if (licenseEntryType.equals(LicenseConstants.TYPE_CLUSTER) ||
			licenseEntryType.equals(LicenseConstants.TYPE_DEVELOPER_CLUSTER)) {

			_addElement(
				rootElement, "max-servers", properties.get("maxServers"));
		}

		if (licenseEntryType.equals(LicenseConstants.TYPE_DEVELOPER) ||
			licenseEntryType.equals(LicenseConstants.TYPE_DEVELOPER_CLUSTER)) {

			_addElement(
				rootElement, "max-http-sessions",
				properties.get("maxHttpSessions"));
		}

		if (licenseEntryType.equals(LicenseConstants.TYPE_PRODUCTION)) {
			Element serverIdElement = rootElement.addElement("server-ids");

			String[] serverIds = StringUtil.split(properties.get("serverIds"));

			for (String serverId : serverIds) {
				_addElement(serverIdElement, "server-id", serverId);
			}
		}

		_addElement(rootElement, "key", key);

		return document;
	}

	protected Document toXMLVersion3_4(
			Map<String, String> properties, String key, boolean aggregate)
		throws Exception {

		Document document = SAXReaderUtil.createDocument();

		Element rootElement = document.addElement("license");

		String productId = properties.get("productId");
		String licenseEntryType = properties.get("type");
		long licenseVersion = GetterUtil.getLong(properties.get("version"));

		if (Validator.isNull(productId)) {
			_addElement(
				rootElement, "account-name",
				properties.get("accountEntryName"));
		}

		_addElement(rootElement, "owner", properties.get("owner"));

		_addElement(rootElement, "description", properties.get("description"));

		_addElement(
			rootElement, "product-name", properties.get("productEntryName"));

		if (Validator.isNotNull(productId)) {
			_addElement(rootElement, "product-id", productId);
		}

		_addElement(
			rootElement, "product-version", properties.get("productVersion"));

		if (Validator.isNull(productId)) {
			_addElement(
				rootElement, "license-name",
				properties.get("licenseEntryName"));
		}

		_addElement(rootElement, "license-type", licenseEntryType);

		_addElement(
			rootElement, "license-version", String.valueOf(licenseVersion));

		_addElement(
			rootElement, "start-date",
			_formatLicenseDate(properties.get("startDate")));
		_addElement(
			rootElement, "expiration-date",
			_formatLicenseDate(properties.get("expirationDate")));

		if (licenseEntryType.equals(LicenseConstants.TYPE_FREE) ||
			licenseEntryType.equals(LicenseConstants.TYPE_VIRTUAL_CLUSTER)) {

			_addElement(
				rootElement, "max-cluster-nodes",
				properties.get("maxClusterNodes"));
		}

		if (licenseEntryType.equals(LicenseConstants.TYPE_CLUSTER) ||
			((licenseVersion >= 4) &&
			 (licenseEntryType.equals(LicenseConstants.TYPE_LIMITED) ||
			  licenseEntryType.equals(LicenseConstants.TYPE_PRODUCTION)))) {

			_addElement(
				rootElement, "max-servers", properties.get("maxServers"));
		}

		if (licenseEntryType.equals(LicenseConstants.TYPE_DEVELOPER) ||
			licenseEntryType.equals(LicenseConstants.TYPE_DEVELOPER_CLUSTER)) {

			_addElement(
				rootElement, "max-http-sessions",
				properties.get("maxHttpSessions"));
		}

		if (licenseEntryType.equals(LicenseConstants.TYPE_FREE)) {
			Element domainsElement = rootElement.addElement("domains");

			String[] domains = StringUtil.split(properties.get("domains"));

			for (String domain : domains) {
				_addElement(domainsElement, "domain", domain);
			}
		}

		if (licenseEntryType.equals(LicenseConstants.TYPE_PER_USER)) {
			String maxConcurrentUsers = properties.get("maxConcurrentUsers");

			if (Validator.isNotNull(maxConcurrentUsers)) {
				_addElement(
					rootElement, "max-concurrent-users",
					properties.get("maxConcurrentUsers"));
			}

			String maxUsers = properties.get("maxUsers");

			if (Validator.isNotNull(maxUsers)) {
				_addElement(
					rootElement, "max-users", properties.get("maxUsers"));
			}
		}

		String instanceSize = properties.get("instanceSize");

		if (Validator.isNotNull(instanceSize)) {
			_addElement(rootElement, "instance-size", instanceSize);
		}

		if (!aggregate) {
			if (licenseEntryType.equals(LicenseConstants.TYPE_CLUSTER) ||
				licenseEntryType.equals(LicenseConstants.TYPE_LIMITED) ||
				licenseEntryType.equals(LicenseConstants.TYPE_PER_USER) ||
				licenseEntryType.equals(LicenseConstants.TYPE_PRODUCTION)) {

				exportServerToXML(rootElement, properties);
			}

			_addElement(rootElement, "key", key);
		}

		return document;
	}

	private void _addAppElements(
		Element appsElement, List<Map<String, String>> appsProperties) {

		for (Map<String, String> appProperties : appsProperties) {
			Element appElement = appsElement.addElement("app");

			_addOptionalElement(
				appElement, "expiration-date",
				_formatLicenseDate(appProperties.get("expirationDate")));
			_addOptionalElement(
				appElement, "perpetual",
				GetterUtil.getBoolean(appProperties.get("perpetual")));
			_addOptionalElement(
				appElement, "product-category",
				appProperties.get("productCategory"));
			_addElement(
				appElement, "product-id", appProperties.get("productId"));
			_addElement(
				appElement, "product-name",
				appProperties.get("productEntryName"));
			_addElement(
				appElement, "start-date",
				_formatLicenseDate(appProperties.get("startDate")));
			_addElement(appElement, "status", appProperties.get("status"));
		}
	}

	private void _addElement(Element parentElement, String name, String value) {
		Element childElement = parentElement.addElement(name);

		if (value != null) {
			childElement.addText(value);
		}
	}

	private void _addOptionalElement(
		Element parentElement, String name, boolean value) {

		if (value) {
			_addElement(parentElement, name, StringPool.TRUE);
		}
	}

	private void _addOptionalElement(
		Element parentElement, String name, int value) {

		if (value > 0) {
			_addElement(parentElement, name, String.valueOf(value));
		}
	}

	private void _addOptionalElement(
		Element parentElement, String name, String value) {

		if (Validator.isNotNull(value)) {
			_addElement(parentElement, name, value);
		}
	}

	private String _formatLicenseDate(String time) {
		if (Validator.isNull(time)) {
			return null;
		}

		DateFormat dateFormat = new SimpleDateFormat(
			_LICENSE_DATE_FORMAT, LocaleUtil.US);

		dateFormat.setTimeZone(TimeZone.getTimeZone("GMT"));

		return dateFormat.format(new Date(GetterUtil.getLong(time)));
	}

	private String _getName(LicenseKey licenseKey) {
		if (Validator.isNull(licenseKey.getAccountName()) ||
			Objects.equals(
				licenseKey.getLicenseType(), LicenseConstants.TYPE_FREE)) {

			return licenseKey.getName();
		}

		return licenseKey.getAccountName();
	}

	private String _getProductId(Map<String, String> properties) {
		String productId = properties.get("productId");

		if (Validator.isNotNull(productId)) {
			return productId;
		}

		String productEntryName = GetterUtil.getString(
			properties.get("productEntryName"));

		if (productEntryName.startsWith("CMS ")) {
			return LicenseConstants.PRODUCT_ID_CMS;
		}

		return LicenseConstants.PRODUCT_ID_DXP;
	}

	private boolean _isXMLDocument(String key) {
		if (key == null) {
			return false;
		}

		return key.startsWith(StringPool.LESS_THAN);
	}

	private String _toFileNamePart(String name) {
		if (Validator.isNull(name)) {
			return StringPool.BLANK;
		}

		name = StringUtil.toLowerCase(StringUtil.trim(name), Locale.ROOT);

		name = name.replaceAll("\\s+", StringPool.DASH);
		name = name.replaceAll("[^\\p{L}\\p{N}-]", StringPool.BLANK);

		name = name.replaceAll("-{2,}", StringPool.DASH);

		return name.replaceAll("^-|-$", StringPool.BLANK);
	}

	private static final String _LICENSE_DATE_FORMAT =
		"EEEE, MMMM d, yyyy h:mm:ss a z";

	@Autowired
	private LicenseKeyGenerator _licenseKeyGenerator;

}