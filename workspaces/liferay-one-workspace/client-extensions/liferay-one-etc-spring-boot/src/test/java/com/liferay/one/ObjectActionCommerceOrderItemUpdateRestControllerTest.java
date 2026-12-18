/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.order.client.custom.field.CustomField;
import com.liferay.headless.commerce.admin.order.client.custom.field.CustomValue;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.CommerceOrderItemConstants;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.model.Property;
import com.liferay.one.okta.service.OktaService;
import com.liferay.one.service.CommerceOrderItemService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.CommerceProductService;
import com.liferay.one.service.PropertyService;
import com.liferay.one.service.ProvisioningEnvironmentService;
import com.liferay.one.util.KeyedLock;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.json.JSONObject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Amos Fong
 */
public class ObjectActionCommerceOrderItemUpdateRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		_objectActionCommerceOrderItemUpdateRestController =
			new ObjectActionCommerceOrderItemUpdateRestController();

		ReflectionTestUtils.setField(
			_objectActionCommerceOrderItemUpdateRestController,
			"_commerceOrderItemService", _commerceOrderItemService);
		ReflectionTestUtils.setField(
			_objectActionCommerceOrderItemUpdateRestController,
			"_commerceOrderService", _commerceOrderService);
		ReflectionTestUtils.setField(
			_objectActionCommerceOrderItemUpdateRestController,
			"_commerceProductService", _commerceProductService);
		ReflectionTestUtils.setField(
			_objectActionCommerceOrderItemUpdateRestController, "_keyedLock",
			new KeyedLock());
		ReflectionTestUtils.setField(
			_objectActionCommerceOrderItemUpdateRestController, "_oktaService",
			_oktaService);
		ReflectionTestUtils.setField(
			_objectActionCommerceOrderItemUpdateRestController,
			"_propertyService", _propertyService);
		ReflectionTestUtils.setField(
			_objectActionCommerceOrderItemUpdateRestController,
			"_provisioningEnvironmentService", _provisioningEnvironmentService);

		Order order = new Order();

		order.setAccountId(_ACCOUNT_ID);
		order.setId(_ORDER_ID);

		Mockito.when(
			_commerceOrderService.getCommerceOrder(_ORDER_ID)
		).thenReturn(
			order
		);

		Mockito.when(
			_propertyService.getPropertyValue(
				_ACCOUNT_ID, PropertyConstants.NAME_OKTA_APPLICATION)
		).thenReturn(
			_OKTA_APPLICATION_ID
		);

		_mockProduct(
			_PRODUCT_ID,
			CommerceProductConstants.EXTERNAL_REFERENCE_CODE_PAAS_EXPERIENCE);
		_mockProduct(_OTHER_PRODUCT_ID, "salesforce-product-" + UUID.randomUUID());
	}

	@Test
	public void testPostDeletesOktaApplicationAndProperty() throws Exception {
		_mockOrderItem(
			_createOrderItem(
				CommerceOrderItemConstants.STATUS_CANCELED, _ORDER_ITEM_ID));

		_objectActionCommerceOrderItemUpdateRestController.post(_createJSON());

		InOrder inOrder = Mockito.inOrder(_oktaService, _propertyService);

		inOrder.verify(
			_oktaService
		).deleteApplication(
			_OKTA_APPLICATION_ID
		);

		inOrder.verify(
			_propertyService
		).deleteAccountProperties(
			_ACCOUNT_ID, PropertyConstants.NAME_OKTA_APPLICATION
		);
	}

	@Test
	public void testPostDeletesEachOktaGroupBeforeItsProperty()
		throws Exception {

		_mockOrderItem(
			_createOrderItem(
				CommerceOrderItemConstants.STATUS_CANCELED, _ORDER_ITEM_ID));

		_mockOktaGroupProperties(
			CloudNativeApplicationConstants.KEY_CD,
			_createProperty(_PROPERTY_ID_CD, _OKTA_GROUP_ID_CD));
		_mockOktaGroupProperties(
			CloudNativeApplicationConstants.KEY_TASKS,
			_createProperty(_PROPERTY_ID_TASKS, _OKTA_GROUP_ID_TASKS));

		_objectActionCommerceOrderItemUpdateRestController.post(_createJSON());

		InOrder inOrder = Mockito.inOrder(_oktaService, _propertyService);

		inOrder.verify(
			_oktaService
		).deleteGroup(
			_OKTA_GROUP_ID_CD
		);

		inOrder.verify(
			_propertyService
		).deleteProperty(
			_PROPERTY_ID_CD
		);

		inOrder.verify(
			_oktaService
		).deleteGroup(
			_OKTA_GROUP_ID_TASKS
		);

		inOrder.verify(
			_propertyService
		).deleteProperty(
			_PROPERTY_ID_TASKS
		);

		Mockito.verify(
			_oktaService, Mockito.times(2)
		).deleteGroup(
			Mockito.any()
		);
		Mockito.verify(
			_propertyService, Mockito.times(2)
		).deleteProperty(
			Mockito.anyLong()
		);
	}

	@Test
	public void testPostDeletesTheOktaGroupOfEachPropertyWithTheSameName()
		throws Exception {

		_mockOrderItem(
			_createOrderItem(
				CommerceOrderItemConstants.STATUS_CANCELED, _ORDER_ITEM_ID));

		_mockOktaGroupProperties(
			CloudNativeApplicationConstants.KEY_CD,
			_createProperty(_PROPERTY_ID_CD, _OKTA_GROUP_ID_CD),
			_createProperty(_PROPERTY_ID_TASKS, _OKTA_GROUP_ID_TASKS));

		_objectActionCommerceOrderItemUpdateRestController.post(_createJSON());

		Mockito.verify(
			_oktaService
		).deleteGroup(
			_OKTA_GROUP_ID_CD
		);
		Mockito.verify(
			_oktaService
		).deleteGroup(
			_OKTA_GROUP_ID_TASKS
		);
		Mockito.verify(
			_propertyService
		).deleteProperty(
			_PROPERTY_ID_CD
		);
		Mockito.verify(
			_propertyService
		).deleteProperty(
			_PROPERTY_ID_TASKS
		);
	}

	@Test
	public void testPostDeletesTheHeldCloudNativeEnvironments()
		throws Exception {

		_mockOrderItem(
			_createOrderItem(
				CommerceOrderItemConstants.STATUS_CANCELED, _ORDER_ITEM_ID));

		_objectActionCommerceOrderItemUpdateRestController.post(_createJSON());

		Mockito.verify(
			_provisioningEnvironmentService
		).deletePendingCloudNativeEnvironments(
			_ACCOUNT_ID
		);
	}

	@Test
	public void testPostKeepsOktaApplicationWithOtherActivePaasExperience()
		throws Exception {

		_mockOrderItem(
			_createOrderItem(
				CommerceOrderItemConstants.STATUS_CANCELED, _ORDER_ITEM_ID));

		Order otherOrder = new Order();

		otherOrder.setOrderItems(
			new OrderItem[] {
				_createOrderItem(
					CommerceOrderItemConstants.STATUS_APPROVED,
					_OTHER_ORDER_ITEM_ID)
			});

		Mockito.when(
			_commerceOrderService.getAccountOrders(_ACCOUNT_ID)
		).thenReturn(
			List.of(otherOrder)
		);

		_objectActionCommerceOrderItemUpdateRestController.post(_createJSON());

		Mockito.verifyNoInteractions(_oktaService);
		Mockito.verifyNoInteractions(_provisioningEnvironmentService);

		Mockito.verify(
			_propertyService, Mockito.never()
		).deleteAccountProperties(
			Mockito.anyLong(), Mockito.anyString()
		);
	}

	@Test
	public void testPostSkipsOrderItemOfAnotherProduct() throws Exception {
		OrderItem orderItem = _createOrderItem(
			CommerceOrderItemConstants.STATUS_CANCELED, _ORDER_ITEM_ID);

		orderItem.setProductId(_OTHER_PRODUCT_ID);

		_mockOrderItem(orderItem);

		_objectActionCommerceOrderItemUpdateRestController.post(_createJSON());

		Mockito.verifyNoInteractions(_oktaService, _propertyService);
	}

	@Test
	public void testPostSkipsOrderItemThatIsNotCanceled() throws Exception {
		_mockOrderItem(
			_createOrderItem(
				CommerceOrderItemConstants.STATUS_APPROVED, _ORDER_ITEM_ID));

		_objectActionCommerceOrderItemUpdateRestController.post(_createJSON());

		Mockito.verifyNoInteractions(_oktaService, _propertyService);
	}

	private String _createJSON() {
		return new JSONObject(
		).put(
			"classPK", _ORDER_ITEM_ID
		).toString();
	}

	private OrderItem _createOrderItem(String customStatus, long orderItemId) {
		OrderItem orderItem = new OrderItem();

		CustomValue customValue = new CustomValue();

		customValue.setData(customStatus);

		CustomField customField = new CustomField();

		customField.setCustomValue(customValue);
		customField.setName("customStatus");

		orderItem.setCustomFields(new CustomField[] {customField});

		orderItem.setId(orderItemId);
		orderItem.setName(Map.of("en_US", "Product " + UUID.randomUUID()));
		orderItem.setOrderId(_ORDER_ID);
		orderItem.setProductId(_PRODUCT_ID);

		return orderItem;
	}

	private Property _createProperty(long propertyId, String value) {
		return new Property(
			new JSONObject(
			).put(
				"id", propertyId
			).put(
				"value", value
			));
	}

	private void _mockOktaGroupProperties(
			String applicationKey, Property... properties)
		throws Exception {

		Mockito.when(
			_propertyService.getAccountPropertiesByName(
				_ACCOUNT_ID,
				PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
					applicationKey)
		).thenReturn(
			List.of(properties)
		);
	}

	private void _mockOrderItem(OrderItem orderItem) throws Exception {
		Mockito.when(
			_commerceOrderItemService.fetchCommerceOrderItem(_ORDER_ITEM_ID)
		).thenReturn(
			orderItem
		);
	}

	private void _mockProduct(long productId, String externalReferenceCode)
		throws Exception {

		Product product = new Product();

		product.setExternalReferenceCode(externalReferenceCode);
		product.setProductId(productId);

		Mockito.when(
			_commerceProductService.fetchProduct(productId)
		).thenReturn(
			product
		);
	}

	private static final long _ACCOUNT_ID = 1000L;

	private static final String _OKTA_APPLICATION_ID = "0oa-cloud-native";

	private static final String _OKTA_GROUP_ID_CD = "00g-cd";

	private static final String _OKTA_GROUP_ID_TASKS = "00g-tasks";

	private static final long _ORDER_ID = 2000L;

	private static final long _ORDER_ITEM_ID = 3000L;

	private static final long _OTHER_ORDER_ITEM_ID = 3001L;

	private static final long _OTHER_PRODUCT_ID = 5001L;

	private static final long _PRODUCT_ID = 5000L;

	private static final long _PROPERTY_ID_CD = 4000L;

	private static final long _PROPERTY_ID_TASKS = 4001L;

	private final CommerceOrderItemService _commerceOrderItemService =
		Mockito.mock(CommerceOrderItemService.class);
	private final CommerceOrderService _commerceOrderService = Mockito.mock(
		CommerceOrderService.class);
	private final CommerceProductService _commerceProductService =
		Mockito.mock(CommerceProductService.class);
	private ObjectActionCommerceOrderItemUpdateRestController
		_objectActionCommerceOrderItemUpdateRestController;
	private final OktaService _oktaService = Mockito.mock(OktaService.class);
	private final PropertyService _propertyService = Mockito.mock(
		PropertyService.class);
	private final ProvisioningEnvironmentService
		_provisioningEnvironmentService = Mockito.mock(
			ProvisioningEnvironmentService.class);

}