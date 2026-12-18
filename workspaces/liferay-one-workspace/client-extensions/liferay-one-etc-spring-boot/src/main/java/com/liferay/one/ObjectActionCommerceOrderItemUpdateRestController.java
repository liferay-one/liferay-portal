/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.model.Property;
import com.liferay.one.okta.service.OktaService;
import com.liferay.one.service.CommerceOrderItemService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.PropertyService;
import com.liferay.one.service.ProvisioningEnvironmentService;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.Validator;

import java.time.Instant;

import java.util.List;
import java.util.Objects;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Felipe Veloso
 */
@RequestMapping("/object/action/commerce/order/item/update")
@RestController
public class ObjectActionCommerceOrderItemUpdateRestController
	extends OneBaseRestController {

	@PostMapping
	public void post(@RequestBody String json) throws Exception {
		JSONObject jsonObject = new JSONObject(json);

		OrderItem orderItem = _commerceOrderItemService.fetchCommerceOrderItem(
			jsonObject.getLong("classPK"));

		if (orderItem == null) {
			return;
		}

		if (!CommerceOrderItemUtil.isCanceled(orderItem) ||
			!_isPaasExperience(orderItem)) {

			return;
		}

		Order order = _commerceOrderService.getCommerceOrder(
			orderItem.getOrderId());

		if (_hasOtherActivePaasExperience(
				order.getAccountId(), orderItem.getId())) {

			return;
		}

		String oktaApplicationId = _propertyService.getPropertyValue(
			order.getAccountId(), PropertyConstants.NAME_OKTA_APPLICATION);

		if (Validator.isNotNull(oktaApplicationId)) {
			_oktaService.deleteApplication(oktaApplicationId);

			_propertyService.deleteAccountProperties(
				order.getAccountId(), PropertyConstants.NAME_OKTA_APPLICATION);
		}

		for (String applicationKey : CloudNativeApplicationConstants.KEYS) {
			String propertyName =
				PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
					applicationKey;

			_keyedLock.withLock(
				StringBundler.concat(
					propertyName, StringPool.POUND, order.getAccountId()),
				() -> _deleteOktaGroups(order.getAccountId(), propertyName));
		}

		_provisioningEnvironmentService.deletePendingCloudNativeEnvironments(
			order.getAccountId());
	}

	private void _deleteOktaGroups(long accountId, String propertyName)
		throws Exception {

		List<Property> properties = _propertyService.getAccountPropertiesByName(
			accountId, propertyName);

		for (Property property : properties) {
			if (Validator.isNotNull(property.getValue())) {
				_oktaService.deleteGroup(property.getValue());
			}

			_propertyService.deleteProperty(property.getPropertyId());
		}
	}

	private boolean _hasOtherActivePaasExperience(
			long accountId, long commerceOrderItemId)
		throws Exception {

		Instant now = Instant.now();

		for (Order order : _commerceOrderService.getAccountOrders(accountId)) {
			OrderItem[] orderItems = order.getOrderItems();

			if (orderItems == null) {
				continue;
			}

			for (OrderItem orderItem : orderItems) {
				if (Objects.equals(orderItem.getId(), commerceOrderItemId) ||
					!_isActiveOrderItem(orderItem, now) ||
					!_isPaasExperience(orderItem)) {

					continue;
				}

				return true;
			}
		}

		return false;
	}

	private boolean _isActiveOrderItem(OrderItem orderItem, Instant now) {
		if (!CommerceOrderItemUtil.isApproved(orderItem)) {
			return false;
		}

		Instant endDateInstant =
			CommerceOrderItemUtil.getEffectiveEndDateInstant(orderItem);

		if (endDateInstant == null) {
			endDateInstant = CommerceOrderItemUtil.getEndDateInstant(orderItem);
		}

		if ((endDateInstant == null) || !endDateInstant.isBefore(now)) {
			return true;
		}

		return false;
	}

	private boolean _isPaasExperience(OrderItem orderItem) throws Exception {
		Long productId = orderItem.getProductId();

		if (productId == null) {
			return false;
		}

		Product product = _commerceProductService.fetchProduct(productId);

		if ((product != null) &&
			Objects.equals(
				product.getExternalReferenceCode(),
				CommerceProductConstants.
					EXTERNAL_REFERENCE_CODE_PAAS_EXPERIENCE)) {

			return true;
		}

		return false;
	}

	@Autowired
	private CommerceOrderItemService _commerceOrderItemService;

	@Autowired
	private CommerceOrderService _commerceOrderService;

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private KeyedLock _keyedLock;

	@Autowired
	private OktaService _oktaService;

	@Autowired
	private PropertyService _propertyService;

	@Autowired
	private ProvisioningEnvironmentService _provisioningEnvironmentService;

}