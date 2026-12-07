/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductVirtualSettings;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Status;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.exception.NoSuchProductException;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.permission.ProductPermission;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.CommerceProductVirtualSettingsService;
import com.liferay.one.service.LiferayVersionService;
import com.liferay.one.service.PublisherAssetService;
import com.liferay.one.util.CommerceProductUtil;
import com.liferay.one.util.KeyedLock;
import com.liferay.one.util.LPKGUtil;
import com.liferay.petra.string.CharPool;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import java.io.File;

import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Beatriz Costa
 */
@RequestMapping("/products")
@RestController
public class ProductsRestController extends OneBaseRestController {

	@PostMapping("/{productId}/lpkg")
	public ResponseEntity<String> postProductsLPKG(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("productId") long productId)
		throws Exception {

		if (_log.isInfoEnabled()) {
			_log.info("POST LPKG for product " + productId);
		}

		_adminPermission.check(jwt);

		Product product = _getProduct(productId);

		if (!_isApproved(product)) {
			throw new ResponseStatusException(
				HttpStatus.CONFLICT, "The app is not approved");
		}

		if (!Objects.equals(
				CommerceProductUtil.getSpecificationValue(
					product, ProductSpecificationConstants.KEY_TYPE),
				ProductSpecificationConstants.TYPE_DXP)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST, "The app is not a DXP app");
		}

		ProductVirtualSettings productVirtualSettings =
			_commerceProductVirtualSettingsService.fetchProductVirtualSettings(
				product.getProductId());

		if (productVirtualSettings == null) {
			throw new ResponseStatusException(
				HttpStatus.CONFLICT, "The app has no virtual settings");
		}

		List<JSONObject> publisherAssetJSONObjects = new ArrayList<>();

		for (JSONObject publisherAssetJSONObject :
				_publisherAssetService.getPublisherAssetJSONObjects(
					product.getId(), product.getProductId())) {

			if (_getUnprocessedPublisherAssetAttachmentJSONObjects(
					publisherAssetJSONObject
			).isEmpty()) {

				continue;
			}

			publisherAssetJSONObjects.add(publisherAssetJSONObject);
		}

		if (publisherAssetJSONObjects.isEmpty()) {
			return _getResponseEntity(0);
		}

		publisherAssetJSONObjects.sort(
			Comparator.comparingLong(jsonObject -> jsonObject.getLong("id")));

		Properties appLicenseProperties = _createAppLicenseProperties(product);
		String appVersion = CommerceProductUtil.getSpecificationValue(
			product, ProductSpecificationConstants.KEY_LATEST_VERSION);
		String iconURL = _commerceProductService.getIconURL(product);
		Map<String, String> versionKeys =
			_liferayVersionService.getVersionKeys();

		int count = 0;

		for (JSONObject publisherAssetJSONObject : publisherAssetJSONObjects) {
			long publisherAssetId = publisherAssetJSONObject.getLong("id");

			if (!_keyedLock.withLock(
					String.valueOf(publisherAssetId),
					() -> _generateLPKG(
						appLicenseProperties, appVersion, iconURL, product,
						productVirtualSettings.getId(), publisherAssetId,
						versionKeys))) {

				continue;
			}

			count++;
		}

		return _getResponseEntity(count);
	}

	@PostMapping("/{productId}/submit")
	public void postProductsSubmit(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("productId") long productId,
			@RequestParam(defaultValue = "false") boolean solution)
		throws Exception {

		Product product = null;

		try {
			product = _commerceProductService.getProduct(productId);
		}
		catch (NoSuchProductException noSuchProductException) {
			throw new PrincipalException(noSuchProductException);
		}

		_productPermission.check(jwt, product);

		_commerceProductService.sendNewAppSubmittedNotification(
			product, solution);
	}

	private Properties _createAppLicenseProperties(Product product) {
		if (!Objects.equals(
				CommerceProductUtil.getSpecificationValue(
					product, ProductSpecificationConstants.KEY_PRICE_MODEL),
				ProductSpecificationConstants.PRICE_MODEL_PAID)) {

			return null;
		}

		return LPKGUtil.createAppLicenseProperties(
			CommerceProductUtil.getLicenseProductId(product));
	}

	private boolean _generateLPKG(
			Properties appLicenseProperties, String appVersion, String iconURL,
			Product product, long productVirtualSettingsId,
			long publisherAssetId, Map<String, String> versionKeys)
		throws Exception {

		JSONObject publisherAssetJSONObject =
			_publisherAssetService.fetchPublisherAsset(publisherAssetId);

		if (publisherAssetJSONObject == null) {
			return false;
		}

		List<JSONObject> unprocessedPublisherAssetAttachmentJSONObjects =
			_getUnprocessedPublisherAssetAttachmentJSONObjects(
				publisherAssetJSONObject);

		if (unprocessedPublisherAssetAttachmentJSONObjects.isEmpty()) {
			return false;
		}

		String versionList = _getVersionList(
			publisherAssetId, publisherAssetJSONObject, versionKeys);

		Path directoryPath = Files.createTempDirectory("lpkg-");

		try {
			Map<String, File> deployableFiles = new LinkedHashMap<>();

			for (JSONObject publisherAssetAttachmentJSONObject :
					_getPublisherAssetAttachmentJSONObjects(
						publisherAssetJSONObject)) {

				_putDeployableFiles(
					deployableFiles, directoryPath,
					publisherAssetAttachmentJSONObject, publisherAssetId);
			}

			if (deployableFiles.isEmpty()) {
				throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST,
					"The package " + publisherAssetId +
						" has no JAR or WAR file");
			}

			File lpkgFile = null;

			try {
				lpkgFile = LPKGUtil.createLPKGFile(
					appLicenseProperties, directoryPath,
					_getLPKGFileName(product, publisherAssetId, versionList),
					deployableFiles,
					LPKGUtil.createMarketplaceProperties(
						deployableFiles, iconURL, product,
						LPKGUtil.getVersion(appVersion, publisherAssetId)));
			}
			catch (IllegalArgumentException illegalArgumentException) {
				throw _toResponseStatusException(
					illegalArgumentException, publisherAssetId);
			}

			_commerceProductVirtualSettingsService.
				addProductVirtualSettingsFileEntry(
					lpkgFile, productVirtualSettingsId, versionList);

			for (JSONObject publisherAssetAttachmentJSONObject :
					unprocessedPublisherAssetAttachmentJSONObjects) {

				_publisherAssetService.patchPublisherAssetAttachmentProcessed(
					publisherAssetAttachmentJSONObject.getLong("id"));
			}

			return true;
		}
		catch (ResponseStatusException responseStatusException) {
			throw responseStatusException;
		}
		catch (Exception exception) {
			_log.error(
				"Unable to generate LPKG for publisher asset " +
					publisherAssetId,
				exception);

			throw exception;
		}
		finally {
			FileSystemUtils.deleteRecursively(directoryPath);
		}
	}

	private String _getLPKGFileName(
		Product product, long publisherAssetId, String versionList) {

		return StringBundler.concat(
			_getLPKGName(product), _FILE_NAME_SEPARATOR,
			StringUtil.replace(versionList, CharPool.COMMA, CharPool.UNDERLINE),
			_FILE_NAME_SEPARATOR, publisherAssetId, ".lpkg");
	}

	private String _getLPKGName(Product product) {
		String name = _toFileName(CommerceProductUtil.getName(product));

		if (name.isEmpty()) {
			name = _toFileName(product.getExternalReferenceCode());
		}

		if (name.isEmpty()) {
			return String.valueOf(product.getProductId());
		}

		return name;
	}

	private Product _getProduct(long productId) throws Exception {
		try {
			return _commerceProductService.getProduct(productId);
		}
		catch (NoSuchProductException noSuchProductException) {
			throw new ResponseStatusException(
				HttpStatus.NOT_FOUND, noSuchProductException.getMessage());
		}
	}

	private List<JSONObject> _getPublisherAssetAttachmentJSONObjects(
		JSONObject publisherAssetJSONObject) {

		List<JSONObject> publisherAssetAttachmentJSONObjects =
			new ArrayList<>();

		JSONArray jsonArray = publisherAssetJSONObject.optJSONArray(
			"publisherAssetToAttachment");

		if (jsonArray == null) {
			return publisherAssetAttachmentJSONObjects;
		}

		for (int i = 0; i < jsonArray.length(); i++) {
			JSONObject jsonObject = jsonArray.getJSONObject(i);

			if (!_isPackage(jsonObject)) {
				continue;
			}

			publisherAssetAttachmentJSONObjects.add(jsonObject);
		}

		publisherAssetAttachmentJSONObjects.sort(
			Comparator.comparingLong(jsonObject -> jsonObject.optLong("id")));

		return publisherAssetAttachmentJSONObjects;
	}

	private ResponseEntity<String> _getResponseEntity(int count) {
		return ResponseEntity.ok(
			new JSONObject(
			).put(
				"count", count
			).toString());
	}

	private List<JSONObject> _getUnprocessedPublisherAssetAttachmentJSONObjects(
		JSONObject publisherAssetJSONObject) {

		List<JSONObject> publisherAssetAttachmentJSONObjects =
			new ArrayList<>();

		for (JSONObject publisherAssetAttachmentJSONObject :
				_getPublisherAssetAttachmentJSONObjects(
					publisherAssetJSONObject)) {

			if (publisherAssetAttachmentJSONObject.optBoolean("processed")) {
				continue;
			}

			publisherAssetAttachmentJSONObjects.add(
				publisherAssetAttachmentJSONObject);
		}

		return publisherAssetAttachmentJSONObjects;
	}

	private String _getVersionList(
		long publisherAssetId, JSONObject publisherAssetJSONObject,
		Map<String, String> versionKeys) {

		String versionList = null;

		try {
			versionList = _liferayVersionService.getVersionList(
				versionKeys, publisherAssetJSONObject.optString("version"));
		}
		catch (IllegalArgumentException illegalArgumentException) {
			throw _toResponseStatusException(
				illegalArgumentException, publisherAssetId);
		}

		if (versionList.length() > _VERSION_MAX_LENGTH) {
			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				StringBundler.concat(
					"The version list ", versionList, " of the package ",
					publisherAssetId, " is longer than ", _VERSION_MAX_LENGTH,
					" characters"));
		}

		return versionList;
	}

	private boolean _isApproved(Product product) {
		Status status = product.getWorkflowStatusInfo();

		if ((status != null) &&
			Objects.equals(
				status.getCode(), WorkflowConstants.STATUS_APPROVED)) {

			return true;
		}

		return false;
	}

	private boolean _isPackage(JSONObject publisherAssetAttachmentJSONObject) {
		String type = null;

		JSONObject typeJSONObject =
			publisherAssetAttachmentJSONObject.optJSONObject(
				"publisherAssetAttachmentType");

		if (typeJSONObject != null) {
			type = typeJSONObject.optString("key");
		}
		else {
			type = publisherAssetAttachmentJSONObject.optString(
				"publisherAssetAttachmentType");
		}

		if (Validator.isNull(type) ||
			Objects.equals(type, _PUBLISHER_ASSET_ATTACHMENT_TYPE_PACKAGE)) {

			return true;
		}

		return false;
	}

	private void _putDeployableFiles(
			Map<String, File> deployableFiles, Path directoryPath,
			JSONObject publisherAssetAttachmentJSONObject,
			long publisherAssetId)
		throws Exception {

		JSONObject sourceCodeJSONObject =
			publisherAssetAttachmentJSONObject.optJSONObject("sourceCode");

		if ((sourceCodeJSONObject == null) ||
			Validator.isNull(sourceCodeJSONObject.optString("name")) ||
			(sourceCodeJSONObject.optJSONObject("link") == null)) {

			throw new ResponseStatusException(
				HttpStatus.BAD_REQUEST,
				StringBundler.concat(
					"The package ", publisherAssetId, " has the attachment ",
					publisherAssetAttachmentJSONObject.optLong("id"),
					" with no file"));
		}

		File file = _publisherAssetService.downloadPublisherAssetAttachment(
			directoryPath, publisherAssetAttachmentJSONObject);

		try {
			deployableFiles.putAll(
				LPKGUtil.getDeployableFiles(
					directoryPath, file,
					sourceCodeJSONObject.getString("name")));
		}
		catch (IllegalArgumentException illegalArgumentException) {
			throw _toResponseStatusException(
				illegalArgumentException, publisherAssetId);
		}
	}

	private String _toFileName(String name) {
		Matcher matcher = _invalidFileNameCharactersPattern.matcher(
			GetterUtil.getString(name));

		name = matcher.replaceAll(StringPool.SPACE);

		if (name.length() > _NAME_MAX_LENGTH) {
			name = name.substring(0, _NAME_MAX_LENGTH);
		}

		return name.trim();
	}

	private ResponseStatusException _toResponseStatusException(
		IllegalArgumentException illegalArgumentException,
		long publisherAssetId) {

		return new ResponseStatusException(
			HttpStatus.BAD_REQUEST,
			StringBundler.concat(
				"The package ", publisherAssetId, " is not valid. ",
				illegalArgumentException.getMessage()));
	}

	private static final String _FILE_NAME_SEPARATOR = " - ";

	private static final int _NAME_MAX_LENGTH = 100;

	private static final String _PUBLISHER_ASSET_ATTACHMENT_TYPE_PACKAGE =
		"package";

	private static final int _VERSION_MAX_LENGTH = 75;

	private static final Log _log = LogFactory.getLog(
		ProductsRestController.class);

	private static final Pattern _invalidFileNameCharactersPattern =
		Pattern.compile("[^\\p{L}\\p{N}()._-]+");

	@Autowired
	private AdminPermission _adminPermission;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private CommerceProductVirtualSettingsService
		_commerceProductVirtualSettingsService;

	private final KeyedLock _keyedLock = new KeyedLock();

	@Autowired
	private LiferayVersionService _liferayVersionService;

	@Autowired
	private ProductPermission _productPermission;

	@Autowired
	private PublisherAssetService _publisherAssetService;

}