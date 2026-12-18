/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.salesforce.pubsub;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Sku;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CommerceOrderConstants;
import com.liferay.one.constants.OpportunityConstants;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Project;
import com.liferay.one.pubsub.Message;
import com.liferay.one.salesforce.model.SalesforceModelTestUtil;
import com.liferay.one.salesforce.model.SalesforceOpportunity;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;
import com.liferay.one.salesforce.model.SalesforceProject;
import com.liferay.one.salesforce.model.SalesforceProjectContactRole;
import com.liferay.one.service.AIHubService;
import com.liferay.one.service.AccountService;
import com.liferay.one.service.CommerceAccountCurrencyService;
import com.liferay.one.service.CommerceOrderItemService;
import com.liferay.one.service.CommerceOrderService;
import com.liferay.one.service.CommerceSkuService;
import com.liferay.one.service.ContractService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.ProvisioningAnalyticsCloudService;
import com.liferay.one.service.ProvisioningContactService;
import com.liferay.one.service.ProvisioningEmailService;
import com.liferay.one.service.ProvisioningEnvironmentService;
import com.liferay.one.service.ProvisioningIssueService;
import com.liferay.one.service.ProvisioningOrderService;
import com.liferay.one.service.ProvisioningProjectEntitlementService;
import com.liferay.one.service.ProvisioningSubdomainService;
import com.liferay.one.service.UserAccountService;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.petra.string.StringBundler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Felipe Franca
 */
@DisplayName(
	"[SUB-SALESFORCEOPPORTUNITYPUBSUBSUBSCRIBER] " +
		"SalesforceOpportunityPubsubSubscriber"
)
public class SalesforceOpportunityPubsubSubscriberTest {

	@BeforeEach
	public void setUp() throws Exception {
		_subscriber = new SalesforceOpportunityPubsubSubscriber();

		_accountService = Mockito.mock(AccountService.class);
		_commerceAccountCurrencyService = Mockito.mock(
			CommerceAccountCurrencyService.class);
		_commerceOrderItemService = Mockito.mock(
			CommerceOrderItemService.class);
		_commerceOrderService = Mockito.mock(CommerceOrderService.class);
		_commerceSkuService = Mockito.mock(CommerceSkuService.class);
		_contractService = Mockito.mock(ContractService.class);
		_projectService = Mockito.mock(ProjectService.class);
		_provisioningAnalyticsCloudService = Mockito.mock(
			ProvisioningAnalyticsCloudService.class);
		_provisioningContactService = Mockito.mock(
			ProvisioningContactService.class);
		_provisioningEmailService = Mockito.mock(
			ProvisioningEmailService.class);
		_provisioningEnvironmentService = Mockito.mock(
			ProvisioningEnvironmentService.class);
		_provisioningIssueService = Mockito.mock(
			ProvisioningIssueService.class);
		_provisioningOrderService = Mockito.mock(
			ProvisioningOrderService.class);
		_provisioningProjectEntitlementService = Mockito.mock(
			ProvisioningProjectEntitlementService.class);
		_provisioningSubdomainService = Mockito.mock(
			ProvisioningSubdomainService.class);
		_userAccountService = Mockito.mock(UserAccountService.class);

		_account = new Account();

		_account.setExternalReferenceCode(_ACCOUNT_ID_SF);
		_account.setId(_ACCOUNT_ID);
		_account.setName("Test Account");

		Mockito.when(
			_accountService.fetchAccountByExternalReferenceCode(
				Mockito.anyString())
		).thenReturn(
			_account
		);

		Sku sku = new Sku();

		sku.setId(_SKU_ID);

		Mockito.when(
			_commerceSkuService.fetchSku(Mockito.anyString())
		).thenReturn(
			sku
		);

		Order newOrder = new Order();

		newOrder.setId(_NEW_ORDER_ID);

		Mockito.when(
			_commerceOrderService.upsertOrder(
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
				Mockito.any())
		).thenReturn(
			newOrder
		);

		ReflectionTestUtils.setField(
			_subscriber, "_accountService", _accountService);
		ReflectionTestUtils.setField(
			_subscriber, "_aiHubService", new AIHubService());
		ReflectionTestUtils.setField(
			_subscriber, "_commerceAccountCurrencyService",
			_commerceAccountCurrencyService);
		ReflectionTestUtils.setField(
			_subscriber, "_commerceOrderItemService",
			_commerceOrderItemService);
		ReflectionTestUtils.setField(
			_subscriber, "_commerceOrderService", _commerceOrderService);
		ReflectionTestUtils.setField(
			_subscriber, "_commerceSkuService", _commerceSkuService);
		ReflectionTestUtils.setField(
			_subscriber, "_contractService", _contractService);
		ReflectionTestUtils.setField(_subscriber, "_projectId", "test-project");
		ReflectionTestUtils.setField(
			_subscriber, "_projectService", _projectService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningAnalyticsCloudService",
			_provisioningAnalyticsCloudService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningContactService",
			_provisioningContactService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningEmailService",
			_provisioningEmailService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningIssueService",
			_provisioningIssueService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningOrderService",
			_provisioningOrderService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningProjectEntitlementService",
			_provisioningProjectEntitlementService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningEnvironmentService",
			_provisioningEnvironmentService);
		ReflectionTestUtils.setField(
			_subscriber, "_provisioningSubdomainService",
			_provisioningSubdomainService);
		ReflectionTestUtils.setField(
			_subscriber, "_subscription", "test-subscription");
		ReflectionTestUtils.setField(_subscriber, "_topic", "test-topic");
		ReflectionTestUtils.setField(
			_subscriber, "_userAccountService", _userAccountService);
	}

	@Test
	public void testReceiveAddsErrorIssueForEveryFailedRecord()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to upsert account")
		).when(
			_accountService
		).upsertAccount(
			Mockito.any()
		);

		Message message = new Message(
			Collections.emptyMap(),
			SalesforceModelTestUtil.createOpportunityMessagePayload(
				_createNewBusinessRecordJSONObject("OPP-FAIL-1"),
				_createNewBusinessRecordJSONObject("OPP-FAIL-2")
			).toString(),
			"test-topic");

		Assertions.assertDoesNotThrow(() -> _subscriber.receive(message));

		Mockito.verify(
			_provisioningIssueService, Mockito.times(2)
		).addErrorIssue(
			Mockito.eq(message), Mockito.any(JSONObject.class),
			Mockito.any(Exception.class)
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addErrorIssue(
			Mockito.any(Message.class), Mockito.any(Exception.class)
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveAddsErrorIssueForMalformedPayload()
		throws Exception {

		Message message = new Message(
			Collections.emptyMap(), "not json", "test-topic");

		Assertions.assertDoesNotThrow(() -> _subscriber.receive(message));

		Mockito.verify(
			_provisioningIssueService
		).addErrorIssue(
			Mockito.eq(message), Mockito.any(Exception.class)
		);
	}

	@Test
	public void testReceiveAddsErrorIssueWhenRecordHasNoOpportunityKey()
		throws Exception {

		JSONObject recordJSONObject = new JSONObject(
		).put(
			"someOtherKey", "x"
		);

		Message message = new Message(
			Collections.emptyMap(),
			SalesforceModelTestUtil.createOpportunityMessagePayload(
				recordJSONObject
			).toString(),
			"test-topic");

		Assertions.assertDoesNotThrow(() -> _subscriber.receive(message));

		ArgumentCaptor<JSONObject> recordJSONObjectArgumentCaptor =
			ArgumentCaptor.forClass(JSONObject.class);

		Mockito.verify(
			_provisioningIssueService
		).addErrorIssue(
			Mockito.eq(message), recordJSONObjectArgumentCaptor.capture(),
			Mockito.any(Exception.class)
		);

		Assertions.assertTrue(
			recordJSONObjectArgumentCaptor.getValue(
			).has(
				"someOtherKey"
			));
	}

	@Test
	public void testReceiveAddsErrorIssueWhenRecordProcessingThrows()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to upsert account")
		).when(
			_accountService
		).upsertAccount(
			Mockito.any()
		);

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		Message message = new Message(
			Collections.emptyMap(),
			SalesforceModelTestUtil.createOpportunityMessagePayload(
				recordJSONObject
			).toString(),
			"test-topic");

		Assertions.assertDoesNotThrow(() -> _subscriber.receive(message));

		Mockito.verify(
			_provisioningIssueService
		).addErrorIssue(
			Mockito.eq(message), Mockito.any(JSONObject.class),
			Mockito.any(Exception.class)
		);
	}

	@Test
	public void testReceiveAddsOpportunityInvoicedIssueWhenAProvisionedOpportunityHasNoLineItems()
		throws Exception {

		_stubExistingOrder();
		_stubTrimRemovedOrderItemsWarning(_NO_LINE_ITEMS_WARNING);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObjectWithoutLineItems("E"));

		Mockito.verify(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.argThat(List::isEmpty), Mockito.anyList()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.eq(_account), Mockito.any(), Mockito.any(),
			Mockito.argThat(List::isEmpty),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertEquals(
			List.of(_NO_LINE_ITEMS_WARNING),
			warningMessagesArgumentCaptor.getValue());

		_verifyNoRecordFlowWrites();
	}

	@Test
	public void testReceiveAddsOpportunityInvoicedIssueWhenAReprocessWarnsAboutLicenseKeys()
		throws Exception {

		_stubExistingOrder();

		Mockito.doAnswer(
			invocation -> {
				List<String> warningMessages = invocation.getArgument(2);

				warningMessages.add(_LICENSE_KEY_WARNING);

				return null;
			}
		).when(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				_LICENSE_KEY_WARNING,
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveAddsOpportunityInvoicedIssueWhenOnlyProjectEntitlementLineItemsArriveForAProvisionedOrder()
		throws Exception {

		_stubExistingOrder();
		_stubTrimRemovedOrderItemsWarning(_NO_LINE_ITEMS_WARNING);

		_receiveOpportunityMessage(_createProjectEntitlementRecordJSONObject());

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				_NO_LINE_ITEMS_WARNING,
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveAddsOpportunityInvoicedIssueWhenTheTrimFailsOnReprocess()
		throws Exception {

		_stubExistingOrder();

		Mockito.doThrow(
			new Exception("Unable to end")
		).when(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to end the line items",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveAttachesContractToAccountWhenContractHasNoAccount()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(Mockito.anyList())
		).thenReturn(
			List.of(
				new Contract(
					new JSONObject(
					).put(
						"id", 888L
					)))
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_contractService
		).attachContractToAccount(
			888L, _ACCOUNT_ID
		);
	}

	@Test
	public void testReceiveAttachesContractToProjectWhenProjectExternalReferenceCodeBlank()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(Mockito.anyList())
		).thenReturn(
			List.of(
				new Contract(
					new JSONObject(
					).put(
						"id", 888L
					)))
		);

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject projectJSONObject = new JSONObject(
		).put(
			"Id", "SF-PROJ-2"
		).put(
			"Name", "My Project"
		);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), projectJSONObject);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_contractService
		).attachContractToProject(
			888L, "SF-PROJ-2"
		);
	}

	@Test
	public void testReceiveCompletesOrderBeforeProvisioningSubdomain()
		throws Exception {

		Mockito.when(
			_provisioningSubdomainService.hasPaasExperience(Mockito.anyList())
		).thenReturn(
			true
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		InOrder inOrder = Mockito.inOrder(
			_commerceOrderItemService, _commerceOrderService,
			_provisioningEmailService, _provisioningSubdomainService);

		inOrder.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);

		inOrder.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		inOrder.verify(
			_commerceOrderService
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		inOrder.verify(
			_provisioningSubdomainService
		).provisionSubdomain(
			Mockito.any()
		);

		inOrder.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.any(), Mockito.any(), Mockito.anyList()
		);
	}

	@Test
	public void testReceiveCompletesOrderOnFirstDelivery() throws Exception {
		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		Mockito.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.eq(_account),
			Mockito.eq(OpportunityConstants.TYPE_NEW_BUSINESS),
			Mockito.anyList()
		);

		Mockito.verify(
			_provisioningEmailService, Mockito.never()
		).sendAssignedWelcomeEmails(
			Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveCompletesOrderOnReprocessWhenNotYetCompleted()
		throws Exception {

		OrderItem existingOrderItem = SalesforceModelTestUtil.createOrderItem(
			null, null, null, "LINE-1", _EXISTING_ORDER_ITEM_ID, "PROD-1",
			null);

		Order existingOrder = new Order();

		existingOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		existingOrder.setOrderItems(new OrderItem[] {existingOrderItem});
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		Mockito.verify(
			_provisioningEmailService
		).sendAssignedWelcomeEmails(
			Mockito.eq(_account), Mockito.anyList()
		);
	}

	@Test
	public void testReceiveCompletesOrderWhenOrderMetadataIsInvalid()
		throws Exception {

		_setUpAIHubOrder();
		_stubExistingAIHubOrder(
			"{", CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		_receiveOpportunityMessage(
			_createAIHubRecordJSONObject(
				new JSONArray(
				).put(
					SalesforceModelTestUtil.createProjectContactRoleJSONObject(
						"AI Hub Administrator", "admin@example.com", "Jane",
						"Doe", _PROJECT_ID)
				)));

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);
	}

	@Test
	public void testReceiveCompletesOverageOrderOnce() throws Exception {
		Order order = _stubOverageOrder(
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		Mockito.doAnswer(
			invocation -> {
				order.setOrderStatus(
					CommerceOrderConstants.ORDER_STATUS_COMPLETED);

				return null;
			}
		).when(
			_commerceOrderService
		).updateOrder(
			Mockito.any(), Mockito.anyLong(), Mockito.anyInt(), Mockito.anyInt()
		);

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "O", _PROJECT_ID, "Closed Won",
			OpportunityConstants.TYPE_EXISTING_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);
		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService
		).updateOrder(
			null, _EXISTING_ORDER_ID,
			CommerceOrderConstants.ORDER_STATUS_COMPLETED,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		_verifyOnlyOrderReads(2);
	}

	@Test
	public void testReceiveCompletesOverageOrderWithValidProductFamily()
		throws Exception {

		_stubOverageOrder(CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObject(
				_OPPORTUNITY_ID, "E;O", _PROJECT_ID, "Closed Won",
				OpportunityConstants.TYPE_EXISTING_BUSINESS));

		Mockito.verify(
			_commerceOrderService
		).updateOrder(
			null, _EXISTING_ORDER_ID,
			CommerceOrderConstants.ORDER_STATUS_COMPLETED,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		_verifyOnlyOrderReads(1);
	}

	@Test
	public void testReceiveCompletesSubscriptionUpgradeOrderWithoutAIHubForm()
		throws Exception {

		_setUpAIHubOrder();
		_stubExistingAIHubOrder(
			"{\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
			CommerceOrderConstants.ORDER_STATUS_PROCESSING);
		_stubTrimRemovedOrderItemsWarning("Trim warning");

		_receiveOpportunityMessage(
			_createAIHubRecordJSONObject(
				new JSONArray(
				).put(
					SalesforceModelTestUtil.createProjectContactRoleJSONObject(
						"AI Hub Administrator", "admin@example.com", "Jane",
						"Doe", _PROJECT_ID)
				)));

		Mockito.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.isNull(), Mockito.isNull(), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(), Mockito.anyList(), Mockito.isNull(),
			Mockito.anyList()
		);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		List<String> warningMessages = warningMessagesArgumentCaptor.getValue();

		Assertions.assertTrue(warningMessages.contains("Trim warning"));
		Assertions.assertFalse(
			_containsSubstring("Unable to provision AI Hub", warningMessages));
	}

	@Test
	public void testReceiveDefaultsToUsdWhenLineCurrenciesAreBlank()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<String> currencyCodeArgumentCaptor =
			ArgumentCaptor.forClass(String.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), currencyCodeArgumentCaptor.capture(), Mockito.any(),
			Mockito.anyList(), Mockito.any()
		);

		Assertions.assertEquals("USD", currencyCodeArgumentCaptor.getValue());

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertFalse(
			_containsSubstring(
				"reconcile mixed currencies",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveDoesNotAttachContractToAccountWhenAccountAlreadyAttached()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(Mockito.anyList())
		).thenReturn(
			List.of(
				new Contract(
					new JSONObject(
					).put(
						"id", 888L
					).put(
						"r_accountEntryToContract_accountEntryId", _ACCOUNT_ID
					)))
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_contractService, Mockito.never()
		).attachContractToAccount(
			Mockito.anyLong(), Mockito.anyLong()
		);
	}

	@Test
	public void testReceiveDoesNotAttachContractToProjectWhenProjectAlreadyAttached()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(Mockito.anyList())
		).thenReturn(
			List.of(
				new Contract(
					new JSONObject(
					).put(
						"id", 888L
					).put(
						"r_projectToContract_c_projectERC", "SF-PROJ-EXISTING"
					)))
		);

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject projectJSONObject = new JSONObject(
		).put(
			"Id", "SF-PROJ-2"
		).put(
			"Name", "My Project"
		);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), projectJSONObject);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_contractService, Mockito.never()
		).attachContractToProject(
			Mockito.anyLong(), Mockito.anyString()
		);

		_verifyContractIds(888L);
	}

	@Test
	public void testReceiveDoesNotCompleteSubscriptionUpgradeOrderAgain()
		throws Exception {

		_setUpAIHubOrder();
		_stubExistingAIHubOrder(
			"{\"subscriptionUpgradeKey\": \"ai-hub-studio\"}",
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		_receiveOpportunityMessage(
			_createAIHubRecordJSONObject(
				new JSONArray(
				).put(
					SalesforceModelTestUtil.createProjectContactRoleJSONObject(
						"AI Hub Administrator", "admin@example.com", "Jane",
						"Doe", _PROJECT_ID)
				)));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		Mockito.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.isNull(), Mockito.isNull(), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(), Mockito.anyList(), Mockito.isNull(),
			Mockito.anyList()
		);

		Mockito.verify(
			_contractService
		).updateEntitlementContracts(
			Mockito.any(Order.class),
			Mockito.argThat(
				salesforceOpportunityLineItems -> _hasLineItemIds(
					salesforceOpportunityLineItems, "LINE-1")),
			Mockito.anyBoolean()
		);
	}

	@Test
	public void testReceiveDoesNotRepeatIssueAndWelcomeEmailWhenProjectEntitlementRecordIsReplayed()
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		existingOrder.setOrderItems(new OrderItem[0]);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(_createProjectEntitlementRecordJSONObject());

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		Mockito.verify(
			_provisioningEmailService
		).sendAssignedWelcomeEmails(
			Mockito.eq(_account), Mockito.anyList()
		);

		Mockito.verify(
			_provisioningEmailService, Mockito.never()
		).sendWelcomeEmails(
			Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testReceiveDoesNotTrimRemovedOrderItemsOnFirstDelivery()
		throws Exception {

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_provisioningOrderService, Mockito.never()
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);
	}

	@Test
	public void testReceiveDoesNotWarnWhenAIHubFormExists() throws Exception {
		_setUpAIHubOrder();

		Mockito.when(
			_commerceOrderService.updateAIHubOrderMetadata(
				Mockito.any(), Mockito.any(), Mockito.anyLong(), Mockito.any(),
				Mockito.anyList(), Mockito.any(), Mockito.anyList())
		).thenReturn(
			true
		);

		_receiveOpportunityMessage(
			_createAIHubRecordJSONObject(new JSONArray()));

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertFalse(
			_containsSubstring(
				"Unable to provision AI Hub",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveDoesNotWarnWhenLineEndsOnTheLastDayOfContract()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(Mockito.anyList())
		).thenReturn(
			List.of(
				new Contract(
					new JSONObject(
					).put(
						"endDate", "2025-06-01T00:00:00Z"
					).put(
						"id", 999L
					)))
		);

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", "2025-06-01", "LINE-1", "PROD-1", "Widget",
				"Subscription", 5, null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService, Mockito.atMost(1)
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		for (List<String> warningMessages :
				warningMessagesArgumentCaptor.getAllValues()) {

			Assertions.assertFalse(
				_containsSubstring("matches no contract", warningMessages));
		}
	}

	@Test
	public void testReceiveDoesNothingWhenRecordsArrayIsEmpty()
		throws Exception {

		Message message = new Message(
			Collections.emptyMap(),
			SalesforceModelTestUtil.createOpportunityMessagePayload(
			).toString(),
			"test-topic");

		Assertions.assertDoesNotThrow(() -> _subscriber.receive(message));

		_verifyNoProvisioningInteractions();
	}

	@Test
	public void testReceiveForwardsProjectContactRolesToAddProjectContacts()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject contactRoleJSONObject =
			SalesforceModelTestUtil.createProjectContactRoleJSONObject(
				"Member", "contact@example.com", "Jane", "Doe", _PROJECT_ID);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(
				).put(
					contactRoleJSONObject
				),
				null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<SalesforceProjectContactRole>>
			contactRolesArgumentCaptor = ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningContactService
		).addProjectContacts(
			Mockito.any(), contactRolesArgumentCaptor.capture(), Mockito.any(),
			Mockito.any()
		);

		List<SalesforceProjectContactRole> contactRoles =
			contactRolesArgumentCaptor.getValue();

		Assertions.assertEquals(1, contactRoles.size());
		Assertions.assertEquals(
			"contact@example.com",
			contactRoles.get(
				0
			).getEmailAddress());
	}

	@Test
	public void testReceiveIgnoresAIHubAccountNameOfAnotherProject()
		throws Exception {

		_setUpAIHubOrder();

		JSONObject recordJSONObject = _createAIHubRecordJSONObject(
			new JSONArray(
			).put(
				SalesforceModelTestUtil.createProjectContactRoleJSONObject(
					"AI Hub Administrator", "admin@example.com", "Jane", "Doe",
					_PROJECT_ID)
			));

		JSONObject projectJSONObject = recordJSONObject.getJSONObject(
			"project");

		projectJSONObject.put("Id", "PROJECT-2");

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.isNull(), Mockito.isNull(), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(), Mockito.anyList(),
			Mockito.argThat(
				salesforceProjectContactRole -> Objects.equals(
					salesforceProjectContactRole.getEmailAddress(),
					"admin@example.com")),
			Mockito.anyList()
		);
	}

	@Test
	public void testReceiveIgnoresOpportunityLineItemCurrency()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject firstLineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject secondLineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-2", "PROD-2", "Gadget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					true, "", "EUR", _ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					firstLineItemJSONObject
				).put(
					secondLineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceAccountCurrencyService
		).upsertAccountCurrency(
			_ACCOUNT_ID_SF, "EUR"
		);

		Mockito.verify(
			_commerceAccountCurrencyService, Mockito.never()
		).upsertAccountCurrency(
			Mockito.any(), Mockito.eq("USD")
		);
	}

	@Test
	public void testReceiveIssuesAndSendsWelcomeEmailOnFirstDeliveryOfProjectEntitlementRecord()
		throws Exception {

		_receiveOpportunityMessage(_createProjectEntitlementRecordJSONObject());

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		Mockito.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.eq(_account),
			Mockito.eq(OpportunityConstants.TYPE_NEW_BUSINESS),
			Mockito.anyList()
		);

		Mockito.verify(
			_provisioningEmailService, Mockito.never()
		).sendAssignedWelcomeEmails(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testReceivePassesPaasExperienceToTheEnvironments()
		throws Exception {

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_provisioningSubdomainService
		).hasPaasExperience(
			Mockito.anyList()
		);

		Mockito.verify(
			_provisioningSubdomainService, Mockito.never()
		).provisionSubdomain(
			Mockito.any()
		);

		Mockito.verify(
			_provisioningEnvironmentService
		).provisionCloudNativeEnvironments(
			Mockito.eq(_account), Mockito.anyList(), Mockito.eq(false),
			Mockito.anyList()
		);
	}

	@Test
	public void testReceiveProcessesAnEmptyContractsArray() throws Exception {
		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		recordJSONObject.put("contracts", new JSONArray());

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_contractService
		).getContracts(
			List.of()
		);

		_verifyContractIds();

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to find a contract for opportunity " + _OPPORTUNITY_ID,
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveProcessesEveryRecordWhenAllRecordsSucceed()
		throws Exception {

		Message message = new Message(
			Collections.emptyMap(),
			SalesforceModelTestUtil.createOpportunityMessagePayload(
				_createNewBusinessRecordJSONObject("OPP-1"),
				_createNewBusinessRecordJSONObject("OPP-2")
			).toString(),
			"test-topic");

		_subscriber.receive(message);

		Mockito.verify(
			_commerceOrderService, Mockito.times(2)
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);

		Mockito.verify(
			_provisioningEmailService, Mockito.times(2)
		).sendWelcomeEmails(
			Mockito.any(), Mockito.any(), Mockito.anyList()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.times(2)
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addErrorIssue(
			Mockito.any(Message.class), Mockito.any(JSONObject.class),
			Mockito.any(Exception.class)
		);
	}

	@Test
	public void testReceiveProcessesRemainingRecordAfterOneRecordFails()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to upsert account")
		).doNothing(
		).when(
			_accountService
		).upsertAccount(
			Mockito.any()
		);

		JSONObject firstRecordJSONObject = _createNewBusinessRecordJSONObject(
			"OPP-FAIL");
		JSONObject secondRecordJSONObject = _createNewBusinessRecordJSONObject(
			_OPPORTUNITY_ID);

		Message message = new Message(
			Collections.emptyMap(),
			SalesforceModelTestUtil.createOpportunityMessagePayload(
				firstRecordJSONObject, secondRecordJSONObject
			).toString(),
			"test-topic");

		_subscriber.receive(message);

		Mockito.verify(
			_provisioningIssueService
		).addErrorIssue(
			Mockito.eq(message), Mockito.any(JSONObject.class),
			Mockito.any(Exception.class)
		);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveProcessesTheLinesOfSeveralContracts()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(List.of("C1", "C2"))
		).thenReturn(
			List.of(
				_createContract("C1", 777L, "2026-12-31T00:00:00Z"),
				_createContract("C2", 778L, "2027-12-31T00:00:00Z"))
		);

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2026-12-31", "LINE-1", "PROD-1", "Widget",
						"Subscription", 5, "2026-01-01")
				).put(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2027-12-31", "LINE-2", "PROD-1", "Widget",
						"Subscription", 5, "2027-01-01")
				),
				new JSONArray(), null);

		recordJSONObject.put(
			"contracts",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"Id", "C1"
				)
			).put(
				new JSONObject(
				).put(
					"Id", "C2"
				)
			));

		_receiveOpportunityMessage(recordJSONObject);

		_verifyContractIds(777L, 778L);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertFalse(
			_containsSubstring(
				"matches no contract",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveProvisionsAnalyticsCloudAfterCompletingOrder()
		throws Exception {

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		InOrder inOrder = Mockito.inOrder(
			_commerceOrderService, _provisioningAnalyticsCloudService);

		inOrder.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		inOrder.verify(
			_provisioningAnalyticsCloudService
		).provisionAnalyticsCloudProject(
			Mockito.eq(_account), Mockito.eq(_NEW_ORDER_ID), Mockito.any(),
			Mockito.anyList(), Mockito.any(), Mockito.anyList(),
			Mockito.anyList()
		);
	}

	@Test
	public void testReceiveProvisionsEachRepeatedLineItemAsItsOwnOrderItem()
		throws Exception {

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ID)
		).thenReturn(
			new Project(new JSONObject())
		);

		Mockito.when(
			_commerceSkuService.fetchSku(_PRODUCT2_ID_RESELLER_DISCOUNT)
		).thenReturn(
			null
		);

		_receiveOpportunityMessage(_createRepeatedLineItemsRecordJSONObject());

		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			salesforceOpportunityLineItemsArgumentCaptor =
				ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(),
			salesforceOpportunityLineItemsArgumentCaptor.capture(),
			Mockito.any(), Mockito.anyBoolean()
		);

		List<String> lineItemIds = new ArrayList<>();
		Map<String, List<Double>> quantities = new HashMap<>();
		Map<String, Double> totalPrices = new HashMap<>();

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItemsArgumentCaptor.getValue()) {

			lineItemIds.add(salesforceOpportunityLineItem.getId());

			List<Double> productQuantities = quantities.computeIfAbsent(
				salesforceOpportunityLineItem.getProduct2Id(),
				product2Id -> new ArrayList<>());

			productQuantities.add(salesforceOpportunityLineItem.getQuantity());

			totalPrices.put(
				salesforceOpportunityLineItem.getId(),
				salesforceOpportunityLineItem.getTotalPrice());
		}

		Assertions.assertEquals(
			Arrays.asList(
				"LPD105056-Ta5", "LPD105056-Ta6", "LPD105056-Ta7",
				"LPD105056-Ta8", "LPD105056-Ta9", "LPD105056-TaA",
				"LPD105056-TaB", "LPD105056-TaC", "LPD105056-TaD",
				"LPD105056-TaE", "LPD105056-TaF", "LPD105056-TaG"),
			lineItemIds);

		Assertions.assertEquals(
			12,
			new HashSet<>(
				lineItemIds
			).size());

		Assertions.assertEquals(
			Arrays.asList(2.0, 3.0),
			quantities.get(_PRODUCT2_ID_PLATINUM_PROD));
		Assertions.assertEquals(
			Arrays.asList(3.0, 2.0),
			quantities.get(_PRODUCT2_ID_PLATINUM_NONPROD));
		Assertions.assertEquals(
			Arrays.asList(2.0, 1.0),
			quantities.get(_PRODUCT2_ID_PLATINUM_BACKUP));
		Assertions.assertEquals(
			Arrays.asList(3.0, 2.0), quantities.get(_PRODUCT2_ID_SEARCH_PROD));
		Assertions.assertEquals(
			Arrays.asList(4.0), quantities.get(_PRODUCT2_ID_SEARCH_NONPROD));
		Assertions.assertEquals(
			Arrays.asList(3.0), quantities.get(_PRODUCT2_ID_SEARCH_BACKUP));

		Assertions.assertEquals(
			5.0, _sum(quantities, _PRODUCT2_ID_PLATINUM_PROD));
		Assertions.assertEquals(
			5.0, _sum(quantities, _PRODUCT2_ID_PLATINUM_NONPROD));
		Assertions.assertEquals(
			3.0, _sum(quantities, _PRODUCT2_ID_PLATINUM_BACKUP));
		Assertions.assertEquals(
			5.0, _sum(quantities, _PRODUCT2_ID_SEARCH_PROD));

		Assertions.assertEquals(0.0, totalPrices.get("LPD105056-Ta6"));
		Assertions.assertEquals(0.0, totalPrices.get("LPD105056-Ta8"));
		Assertions.assertEquals(0.0, totalPrices.get("LPD105056-Ta9"));

		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			upsertedLineItemsArgumentCaptor = ArgumentCaptor.forClass(
				List.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(),
			upsertedLineItemsArgumentCaptor.capture(), Mockito.any()
		);

		List<SalesforceOpportunityLineItem> upsertedLineItems =
			upsertedLineItemsArgumentCaptor.getValue();

		Assertions.assertEquals(13, upsertedLineItems.size());

		SalesforceOpportunityLineItem discountSalesforceOpportunityLineItem =
			upsertedLineItems.get(12);

		Assertions.assertEquals(
			_PRODUCT2_ID_RESELLER_DISCOUNT,
			discountSalesforceOpportunityLineItem.getProduct2Id());
		Assertions.assertEquals(
			-59914.81, discountSalesforceOpportunityLineItem.getTotalPrice());

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		List<String> warningMessages = warningMessagesArgumentCaptor.getValue();

		Assertions.assertEquals(
			1,
			Collections.frequency(
				warningMessages,
				"Unable to find SKU for Salesforce product " +
					_PRODUCT2_ID_RESELLER_DISCOUNT));
		Assertions.assertFalse(
			_containsSubstring("Unable to provision line", warningMessages));

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);
	}

	@Test
	public void testReceiveProvisionsExistingBusinessOpportunity()
		throws Exception {

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ID)
		).thenReturn(
			new Project(new JSONObject())
		);

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "E", _PROJECT_ID, "Closed Won",
			OpportunityConstants.TYPE_EXISTING_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.eq(_account),
			Mockito.eq(OpportunityConstants.TYPE_EXISTING_BUSINESS),
			Mockito.anyList()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		for (String warningMessage : warningMessagesArgumentCaptor.getValue()) {
			Assertions.assertFalse(
				warningMessage.contains("project does not exist"));
		}
	}

	@Test
	public void testReceiveProvisionsNewBusinessOpportunity() throws Exception {
		Mockito.when(
			_provisioningSubdomainService.hasPaasExperience(Mockito.anyList())
		).thenReturn(
			true
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		ArgumentCaptor<String> currencyCodeArgumentCaptor =
			ArgumentCaptor.forClass(String.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), currencyCodeArgumentCaptor.capture(), Mockito.any(),
			Mockito.anyList(), Mockito.any()
		);

		Assertions.assertEquals("USD", currencyCodeArgumentCaptor.getValue());

		Mockito.verify(
			_provisioningSubdomainService
		).provisionSubdomain(
			_account
		);

		Mockito.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		Mockito.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.eq(_account),
			Mockito.eq(OpportunityConstants.TYPE_NEW_BUSINESS),
			Mockito.anyList()
		);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		Mockito.verify(
			_provisioningOrderService, Mockito.never()
		).trimRealignedOrderItems(
			Mockito.anyLong(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyList(), Mockito.anyList()
		);

		Mockito.verify(
			_provisioningOrderService, Mockito.never()
		).trimRenewedOrderItems(
			Mockito.anyLong(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyList(), Mockito.anyList()
		);
	}

	@Test
	public void testReceiveProvisionsOpportunityLineItemsAndProjectEntitlements()
		throws Exception {

		Mockito.when(
			_provisioningProjectEntitlementService.
				hasProjectEntitlementLineItems(Mockito.any(JSONObject.class))
		).thenReturn(
			true
		);

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		JSONArray opportunityLineItemsJSONArray = recordJSONObject.getJSONArray(
			"opportunityLineItems");

		opportunityLineItemsJSONArray.put(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-2", "PROD-2", "Gadget", "Subscription", 1,
				null)
		).put(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-3", "PROD-3", "Gizmo", "Subscription", 1,
				null)
		);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.times(1)
		).upsertOrderItems(
			Mockito.any(),
			Mockito.argThat(order -> order.getId() == _NEW_ORDER_ID),
			Mockito.argThat(
				salesforceOpportunityLineItems ->
					salesforceOpportunityLineItems.size() == 3),
			Mockito.any(), Mockito.anyBoolean()
		);

		Mockito.verify(
			_provisioningProjectEntitlementService
		).processProjectEntitlements(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.anyBoolean(), Mockito.any(), Mockito.any(),
			Mockito.anyList()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			Mockito.anyLong(), Mockito.anyMap()
		);
	}

	@Test
	public void testReceiveProvisionsOpportunityWithSupportProductFamily()
		throws Exception {

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "S", "", "Closed Won",
			OpportunityConstants.TYPE_NEW_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveProvisionsProjectEntitlementsWithoutOpportunityLineItems()
		throws Exception {

		_receiveOpportunityMessage(_createProjectEntitlementRecordJSONObject());

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		Mockito.verify(
			_provisioningProjectEntitlementService
		).processProjectEntitlements(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.anyBoolean(), Mockito.any(), Mockito.any(),
			Mockito.anyList()
		);
	}

	@Test
	public void testReceiveProvisionsRenewalOpportunity() throws Exception {
		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "E", "", "Closed Lost",
			OpportunityConstants.TYPE_RENEWAL);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_provisioningOrderService
		).trimRenewedOrderItems(
			Mockito.eq(_ACCOUNT_ID), Mockito.eq(_OPPORTUNITY_ID),
			Mockito.anyString(), Mockito.anyList(), Mockito.anyList()
		);

		Mockito.verify(
			_provisioningContactService, Mockito.never()
		).addProjectContacts(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.eq(_account), Mockito.eq(OpportunityConstants.TYPE_RENEWAL),
			Mockito.anyList()
		);
	}

	@Test
	public void testReceiveProvisionsWhenSettingAccountCurrencyFails()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to fetch active currency")
		).when(
			_commerceAccountCurrencyService
		).upsertAccountCurrency(
			Mockito.any(), Mockito.any()
		);

		Assertions.assertDoesNotThrow(
			() -> _receiveOpportunityMessage(
				_createNewBusinessRecordJSONObject()));

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveReconcilesTheOpportunityOfEachContractOnceAfterTheOrderItems()
		throws Exception {

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		recordJSONObject.put(
			"contracts",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"Id", "C1"
				).put(
					"SBQQ__Opportunity__c", "OPP-A"
				)
			).put(
				new JSONObject(
				).put(
					"Id", "C2"
				).put(
					"SBQQ__Opportunity__c", "OPP-A"
				)
			).put(
				new JSONObject(
				).put(
					"Id", "C3"
				).put(
					"SBQQ__Opportunity__c", "OPP-B"
				)
			));

		_receiveOpportunityMessage(recordJSONObject);

		InOrder inOrder = Mockito.inOrder(
			_commerceOrderItemService, _contractService);

		inOrder.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.anyBoolean()
		);

		inOrder.verify(
			_contractService
		).reconcileOpportunityContract(
			"OPP-A"
		);

		inOrder.verify(
			_contractService
		).reconcileOpportunityContract(
			"OPP-B"
		);

		Mockito.verify(
			_contractService, Mockito.times(1)
		).reconcileOpportunityContract(
			"OPP-A"
		);
	}

	@Test
	public void testReceiveReprocessesRedeliveredMessageWithoutDuplicating()
		throws Exception {

		OrderItem existingOrderItem = SalesforceModelTestUtil.createOrderItem(
			null, null, null, "LINE-1", _EXISTING_ORDER_ITEM_ID, "PROD-1",
			null);

		Order existingOrder = new Order();

		existingOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		existingOrder.setOrderItems(new OrderItem[] {existingOrderItem});
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		Mockito.verify(
			_provisioningEmailService
		).sendAssignedWelcomeEmails(
			Mockito.eq(_account), Mockito.anyList()
		);

		Mockito.verify(
			_provisioningEmailService, Mockito.never()
		).sendWelcomeEmails(
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		ArgumentCaptor<SalesforceOpportunity>
			salesforceOpportunityArgumentCaptor = ArgumentCaptor.forClass(
				SalesforceOpportunity.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(),
			salesforceOpportunityArgumentCaptor.capture(), Mockito.anyList(),
			Mockito.any()
		);

		Assertions.assertEquals(
			_OPPORTUNITY_ID,
			salesforceOpportunityArgumentCaptor.getValue(
			).getId());
	}

	@Test
	public void testReceiveReprocessesRepeatedLineItemsWithoutDuplicating()
		throws Exception {

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ID)
		).thenReturn(
			new Project(new JSONObject())
		);

		Mockito.when(
			_commerceSkuService.fetchSku(_PRODUCT2_ID_RESELLER_DISCOUNT)
		).thenReturn(
			null
		);

		JSONObject recordJSONObject =
			_createRepeatedLineItemsRecordJSONObject();

		JSONArray opportunityLineItemsJSONArray = recordJSONObject.getJSONArray(
			"opportunityLineItems");

		Map<String, OrderItem> existingOrderItems = new HashMap<>();
		Map<String, Double> expectedQuantities = new HashMap<>();

		for (int i = 0; i < opportunityLineItemsJSONArray.length(); i++) {
			JSONObject lineItemJSONObject =
				opportunityLineItemsJSONArray.getJSONObject(i);

			String product2Id = lineItemJSONObject.getString("Product2Id");

			if (product2Id.equals(_PRODUCT2_ID_RESELLER_DISCOUNT)) {
				continue;
			}

			String lineItemId = lineItemJSONObject.getString("Id");

			existingOrderItems.put(
				lineItemId,
				SalesforceModelTestUtil.createOrderItem(
					null, null, null, lineItemId, _EXISTING_ORDER_ITEM_ID + i,
					product2Id, null));
			expectedQuantities.put(
				lineItemId, lineItemJSONObject.getDouble("Quantity"));
		}

		Order existingOrder = new Order();

		existingOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		existingOrder.setId(_NEW_ORDER_ID);
		existingOrder.setOrderItems(
			existingOrderItems.values(
			).toArray(
				new OrderItem[0]
			));
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		Mockito.when(
			_commerceOrderService.upsertOrder(
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
				Mockito.any())
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			salesforceOpportunityLineItemsArgumentCaptor =
				ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.eq(existingOrder),
			salesforceOpportunityLineItemsArgumentCaptor.capture(),
			Mockito.any(), Mockito.anyBoolean()
		);

		Set<Long> resolvedOrderItemIds = new HashSet<>();

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItemsArgumentCaptor.getValue()) {

			OrderItem resolvedOrderItem = CommerceOrderItemUtil.fetchOrderItem(
				salesforceOpportunityLineItem.getId(), existingOrder);

			Assertions.assertSame(
				existingOrderItems.get(salesforceOpportunityLineItem.getId()),
				resolvedOrderItem);

			resolvedOrderItemIds.add(resolvedOrderItem.getId());

			Assertions.assertEquals(
				expectedQuantities.get(salesforceOpportunityLineItem.getId()),
				salesforceOpportunityLineItem.getQuantity());
		}

		Assertions.assertEquals(12, resolvedOrderItemIds.size());

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		Mockito.verify(
			_provisioningEmailService
		).sendAssignedWelcomeEmails(
			Mockito.eq(_account), Mockito.anyList()
		);
	}

	@Test
	public void testReceiveReprocessesWithoutTheContractsOfTheFirstMessage()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(List.of("C1"))
		).thenReturn(
			List.of(_createContract("C1", 777L, "2026-12-31T00:00:00Z"))
		);

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		JSONObject recordWithContractsJSONObject = new JSONObject(
			recordJSONObject.toString());

		recordWithContractsJSONObject.put(
			"contracts",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"Id", "C1"
				)
			));

		_receiveOpportunityMessage(recordWithContractsJSONObject);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<Contract>> contractsArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderItemService, Mockito.times(2)
		).upsertOrderItems(
			contractsArgumentCaptor.capture(), Mockito.any(), Mockito.anyList(),
			Mockito.any(), Mockito.anyBoolean()
		);

		List<List<Contract>> contractsList =
			contractsArgumentCaptor.getAllValues();

		Assertions.assertEquals(
			1,
			contractsList.get(
				0
			).size());
		Assertions.assertTrue(
			contractsList.get(
				1
			).isEmpty());
	}

	@Test
	public void testReceiveResolvesSingleLineCurrency() throws Exception {
		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"EUR", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<String> currencyCodeArgumentCaptor =
			ArgumentCaptor.forClass(String.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), currencyCodeArgumentCaptor.capture(), Mockito.any(),
			Mockito.anyList(), Mockito.any()
		);

		Assertions.assertEquals("EUR", currencyCodeArgumentCaptor.getValue());
	}

	@Test
	public void testReceiveSetsAccountCurrencyFromAccount() throws Exception {
		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					true, "", "EUR", _ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceAccountCurrencyService
		).upsertAccountCurrency(
			_ACCOUNT_ID_SF, "EUR"
		);
	}

	@Test
	public void testReceiveSkipsAIHubFormForAmendment() throws Exception {
		_setUpAIHubOrder();

		JSONObject recordJSONObject = _createAIHubRecordJSONObject(
			new JSONArray(
			).put(
				SalesforceModelTestUtil.createProjectContactRoleJSONObject(
					"AI Hub Administrator", "admin@example.com", "Jane", "Doe",
					_PROJECT_ID)
			));

		JSONObject opportunityJSONObject = recordJSONObject.getJSONObject(
			"opportunity");

		opportunityJSONObject.put(
			"SBQQ__AmendedContract__r.SBQQ__Opportunity__c",
			_PARENT_OPPORTUNITY_ID);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.isNull(), Mockito.isNull(), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(), Mockito.anyList(), Mockito.isNull(),
			Mockito.anyList()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertFalse(
			_containsSubstring(
				"Unable to provision AI Hub",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveSkipsAIHubFormForRenewal() throws Exception {
		_setUpAIHubOrder();

		JSONObject recordJSONObject = _createAIHubRecordJSONObject(
			new JSONArray(
			).put(
				SalesforceModelTestUtil.createProjectContactRoleJSONObject(
					"AI Hub Administrator", "admin@example.com", "Jane", "Doe",
					_PROJECT_ID)
			));

		JSONObject opportunityJSONObject = recordJSONObject.getJSONObject(
			"opportunity");

		opportunityJSONObject.put("Has_Renewal__c", 1);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.isNull(), Mockito.isNull(), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(), Mockito.anyList(), Mockito.isNull(),
			Mockito.anyList()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertFalse(
			_containsSubstring(
				"Unable to provision AI Hub",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveSkipsAIHubOrderMetadataForOtherOrderTypes()
		throws Exception {

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).updateAIHubOrderMetadata(
			Mockito.any(), Mockito.any(), Mockito.anyLong(), Mockito.any(),
			Mockito.anyList(), Mockito.any(), Mockito.anyList()
		);
	}

	@Test
	public void testReceiveSkipsAIHubTierOfRealignmentLine() throws Exception {
		_setUpAIHubOrder();

		JSONObject recordJSONObject = _createAIHubRecordJSONObject(
			new JSONArray());

		recordJSONObject.put(
			"opportunityLineItems",
			new JSONArray(
			).put(
				SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
					"USD", null, "LINE-1", "01tVO00000TVrljYAD",
					"PLAN ACTIVATE", "Subscription", -1, null)
			).put(
				SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
					"USD", null, "LINE-2", "01tVO00000UlE1RYAV", "PLAN STUDIO",
					"Subscription", 1, null)
			));

		JSONObject opportunityJSONObject = recordJSONObject.getJSONObject(
			"opportunity");

		opportunityJSONObject.put(
			"SBQQ__AmendedContract__r.SBQQ__Opportunity__c",
			_PARENT_OPPORTUNITY_ID);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			salesforceOpportunityLineItemsArgumentCaptor =
				ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.isNull(), Mockito.isNull(), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(),
			salesforceOpportunityLineItemsArgumentCaptor.capture(),
			Mockito.isNull(), Mockito.anyList()
		);

		List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems =
			salesforceOpportunityLineItemsArgumentCaptor.getValue();

		Assertions.assertEquals(1, salesforceOpportunityLineItems.size());

		SalesforceOpportunityLineItem salesforceOpportunityLineItem =
			salesforceOpportunityLineItems.get(0);

		Assertions.assertEquals(
			"01tVO00000UlE1RYAV",
			salesforceOpportunityLineItem.getProduct2Id());
	}

	@Test
	public void testReceiveSkipsCanceledOverageOrder() throws Exception {
		_stubOverageOrder(CommerceOrderConstants.ORDER_STATUS_CANCELLED);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObject(
				_OPPORTUNITY_ID, "O", _PROJECT_ID, "Closed Won",
				OpportunityConstants.TYPE_EXISTING_BUSINESS));

		_verifyOnlyOrderReads(1);
	}

	@Test
	public void testReceiveSkipsLineItemWithoutMatchingSku() throws Exception {
		Mockito.when(
			_commerceSkuService.fetchSku(Mockito.anyString())
		).thenReturn(
			null
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_commerceOrderItemService, Mockito.never()
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		Mockito.verify(
			_provisioningAnalyticsCloudService, Mockito.never()
		).provisionAnalyticsCloudProject(
			Mockito.any(), Mockito.anyLong(), Mockito.any(), Mockito.anyList(),
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to find SKU",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveSkipsOpportunityInvoicedIssueForProductFamilyP()
		throws Exception {

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "P", "", "Closed Won",
			OpportunityConstants.TYPE_NEW_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);

		Mockito.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.eq(_account),
			Mockito.eq(OpportunityConstants.TYPE_NEW_BUSINESS),
			Mockito.anyList()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveSkipsOpportunityThatIsNotClosedWon()
		throws Exception {

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "E", "", "Negotiation",
			OpportunityConstants.TYPE_NEW_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		_verifyNoProvisioningInteractions();
	}

	@Test
	public void testReceiveSkipsOpportunityWithUnmatchedProductFamily()
		throws Exception {

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "O", "", "Closed Won",
			OpportunityConstants.TYPE_NEW_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		_verifyOnlyOrderReads(1);
	}

	@Test
	public void testReceiveSkipsOpportunityWithoutLineItems() throws Exception {
		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObjectWithoutLineItems("E"));

		Mockito.verify(
			_commerceOrderService
		).fetchOrderByExternalReferenceCode(
			_OPPORTUNITY_ID
		);

		Mockito.verifyNoMoreInteractions(_commerceOrderService);

		Mockito.verifyNoInteractions(
			_accountService, _commerceAccountCurrencyService,
			_commerceOrderItemService, _commerceSkuService, _contractService,
			_projectService, _provisioningAnalyticsCloudService,
			_provisioningContactService, _provisioningEmailService,
			_provisioningEnvironmentService, _provisioningIssueService,
			_provisioningOrderService, _provisioningSubdomainService,
			_userAccountService);
	}

	@Test
	public void testReceiveSkipsOpportunityWithoutProductFamily()
		throws Exception {

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "", "", "Closed Won",
			OpportunityConstants.TYPE_NEW_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		_verifyOnlyOrderReads(1);
	}

	@Test
	public void testReceiveSkipsOverageOrderOfClosedLostRenewal()
		throws Exception {

		_stubOverageOrder(CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObject(
				_OPPORTUNITY_ID, "O", _PROJECT_ID, "Closed Lost",
				OpportunityConstants.TYPE_RENEWAL));

		_verifyOnlyOrderReads(1);
	}

	@Test
	public void testReceiveSkipsOverageOrderThatIsNotClosedWon()
		throws Exception {

		_stubOverageOrder(CommerceOrderConstants.ORDER_STATUS_PROCESSING);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObject(
				_OPPORTUNITY_ID, "O", _PROJECT_ID, "Negotiation",
				OpportunityConstants.TYPE_EXISTING_BUSINESS));

		_verifyNoProvisioningInteractions();
	}

	@Test
	public void testReceiveSkipsRenewalOpportunityThatIsClosedWon()
		throws Exception {

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "E", "", "Closed Won",
			OpportunityConstants.TYPE_RENEWAL);

		_receiveOpportunityMessage(recordJSONObject);

		_verifyNoProvisioningInteractions();
	}

	@Test
	public void testReceiveSkipsTheEntitlementContractsWhenUpsertOrderItemsThrows()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to upsert order item")
		).when(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_contractService, Mockito.never()
		).updateEntitlementContracts(
			Mockito.any(), Mockito.anyList(), Mockito.anyBoolean()
		);
	}

	@Test
	public void testReceiveSkipsTheIssueForProductFamilyPWithoutLineItems()
		throws Exception {

		_stubExistingOrder();
		_stubTrimRemovedOrderItemsWarning(_NO_LINE_ITEMS_WARNING);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObjectWithoutLineItems("P"));

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveSkipsTheIssueWhenAProvisionedOpportunityWithoutLineItemsHasNoActiveItem()
		throws Exception {

		_stubExistingOrder();

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObjectWithoutLineItems("E"));

		Mockito.verify(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveSkipsTheReprocessIssueForProductFamilyP()
		throws Exception {

		_stubExistingOrder();

		Mockito.doAnswer(
			invocation -> {
				List<String> warningMessages = invocation.getArgument(2);

				warningMessages.add(_LICENSE_KEY_WARNING);

				return null;
			}
		).when(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObject(
				_OPPORTUNITY_ID, "P", "", "Closed Won",
				OpportunityConstants.TYPE_NEW_BUSINESS));

		Mockito.verify(
			_provisioningIssueService, Mockito.never()
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveSkipsWhenAccountNotFoundAfterUpsert()
		throws Exception {

		Mockito.when(
			_accountService.fetchAccountByExternalReferenceCode(
				Mockito.anyString())
		).thenReturn(
			null
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);

		Mockito.verify(
			_commerceAccountCurrencyService, Mockito.never()
		).upsertAccountCurrency(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testReceiveSkipsWhenSalesforceAccountIdIsBlank()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					"", "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_accountService, Mockito.never()
		).upsertAccount(
			Mockito.any()
		);

		Mockito.verify(
			_commerceAccountCurrencyService, Mockito.never()
		).upsertAccountCurrency(
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testReceiveTreatsOrderWithoutOrderItemsAsFirstDelivery()
		throws Exception {

		Order existingOrder = new Order();

		existingOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_provisioningEmailService
		).sendWelcomeEmails(
			Mockito.eq(_account),
			Mockito.eq(OpportunityConstants.TYPE_NEW_BUSINESS),
			Mockito.anyList()
		);

		Mockito.verify(
			_provisioningEmailService, Mockito.never()
		).sendAssignedWelcomeEmails(
			Mockito.any(), Mockito.any()
		);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);
	}

	@Test
	public void testReceiveTrimsRealignedOrderItemsForAmendment()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, _PARENT_OPPORTUNITY_ID, false, _OPPORTUNITY_ID,
				"", "E", "", "", "Closed Won", "Amendment");

		JSONObject realignmentLineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-R", "PROD-R", "Widget", "Subscription", 0,
				null);
		JSONObject provisionableLineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-P", "PROD-P", "Gadget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					realignmentLineItemJSONObject
				).put(
					provisionableLineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			realignedLinesArgumentCaptor = ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningOrderService
		).trimRealignedOrderItems(
			Mockito.eq(_ACCOUNT_ID), Mockito.eq(_OPPORTUNITY_ID),
			Mockito.eq(_PARENT_OPPORTUNITY_ID),
			realignedLinesArgumentCaptor.capture(), Mockito.anyList()
		);

		List<SalesforceOpportunityLineItem> realignedLines =
			realignedLinesArgumentCaptor.getValue();

		Assertions.assertEquals(1, realignedLines.size());

		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			provisionableLinesArgumentCaptor = ArgumentCaptor.forClass(
				List.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(),
			provisionableLinesArgumentCaptor.capture(), Mockito.any()
		);

		Assertions.assertEquals(
			1,
			provisionableLinesArgumentCaptor.getValue(
			).size());
	}

	@Test
	public void testReceiveTrimsRemovedOrderItemsOnReprocess()
		throws Exception {

		Order existingOrder = _createExistingOrder();

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		InOrder inOrder = Mockito.inOrder(
			_commerceOrderService, _provisioningOrderService);

		inOrder.verify(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.eq(_OPPORTUNITY_ID),
			Mockito.argThat(
				salesforceOpportunityLineItems -> _hasLineItemIds(
					salesforceOpportunityLineItems, "LINE-1")),
			Mockito.anyList()
		);

		inOrder.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveTrimsRemovedOrderItemsWithOnlyProjectEntitlementLineItems()
		throws Exception {

		Order existingOrder = _createExistingOrder();

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(_createProjectEntitlementRecordJSONObject());

		Mockito.verify(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.eq(_OPPORTUNITY_ID), Mockito.argThat(List::isEmpty),
			Mockito.anyList()
		);
	}

	@Test
	public void testReceiveTrimsRenewedOrderItemsWhenHasRenewalFlagSet()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", true, _OPPORTUNITY_ID, "", "E", _PROJECT_ID,
				"", "Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_provisioningOrderService
		).trimRenewedOrderItems(
			Mockito.eq(_ACCOUNT_ID), Mockito.eq(_OPPORTUNITY_ID),
			Mockito.eq(_PROJECT_ID), Mockito.anyList(), Mockito.anyList()
		);

		Mockito.verify(
			_provisioningProjectEntitlementService
		).processProjectEntitlements(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.eq(true), Mockito.any(), Mockito.any(), Mockito.anyList()
		);
	}

	@Test
	public void testReceiveUpdatesAIHubOrderMetadataBeforeCompletingOrder()
		throws Exception {

		_setUpAIHubOrder();

		_receiveOpportunityMessage(
			_createAIHubRecordJSONObject(
				new JSONArray(
				).put(
					SalesforceModelTestUtil.createProjectContactRoleJSONObject(
						"AI Hub Administrator", "admin@example.com", "Jane",
						"Doe", _PROJECT_ID)
				)));

		InOrder inOrder = Mockito.inOrder(_commerceOrderService);

		inOrder.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.eq("Acme AI"), Mockito.eq("EU"), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(), Mockito.anyList(),
			Mockito.argThat(
				salesforceProjectContactRole -> Objects.equals(
					salesforceProjectContactRole.getEmailAddress(),
					"admin@example.com")),
			Mockito.anyList()
		);

		inOrder.verify(
			_commerceOrderService
		).completeOrder(
			_NEW_ORDER_ID,
			CommerceOrderConstants.ORDER_PAYMENT_STATUS_NOT_REQUIRED
		);
	}

	@Test
	public void testReceiveUpdatesPreStampedOrderItemInPlace()
		throws Exception {

		OrderItem existingOrderItem = SalesforceModelTestUtil.createOrderItem(
			null, null, null, "LINE-1", _EXISTING_ORDER_ITEM_ID, "PROD-1",
			null);

		Order existingOrder = new Order();

		existingOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		existingOrder.setOrderItems(new OrderItem[] {existingOrderItem});
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_PENDING);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		Mockito.when(
			_commerceOrderService.upsertOrder(
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
				Mockito.any())
		).thenReturn(
			existingOrder
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		ArgumentCaptor<Order> orderArgumentCaptor = ArgumentCaptor.forClass(
			Order.class);
		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			salesforceOpportunityLineItemsArgumentCaptor =
				ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), orderArgumentCaptor.capture(),
			salesforceOpportunityLineItemsArgumentCaptor.capture(),
			Mockito.any(), Mockito.anyBoolean()
		);

		Order capturedOrder = orderArgumentCaptor.getValue();

		SalesforceOpportunityLineItem capturedSalesforceOpportunityLineItem =
			salesforceOpportunityLineItemsArgumentCaptor.getValue(
			).get(
				0
			);

		Assertions.assertEquals(
			existingOrderItem.getExternalReferenceCode(),
			capturedSalesforceOpportunityLineItem.getId());

		Assertions.assertSame(
			existingOrderItem,
			CommerceOrderItemUtil.fetchOrderItem(
				capturedSalesforceOpportunityLineItem.getId(), capturedOrder));
	}

	@Test
	public void testReceiveUpdatesTheEntitlementContractsAfterTheOrderItems()
		throws Exception {

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		InOrder inOrder = Mockito.inOrder(
			_commerceOrderItemService, _commerceOrderService, _contractService);

		inOrder.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		inOrder.verify(
			_contractService
		).updateEntitlementContracts(
			Mockito.any(Order.class),
			Mockito.argThat(
				salesforceOpportunityLineItems -> _hasLineItemIds(
					salesforceOpportunityLineItems, "LINE-1")),
			Mockito.eq(true)
		);

		inOrder.verify(
			_commerceOrderService
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);
	}

	@Test
	public void testReceiveUpdatesTheEntitlementContractsOnEveryMessage()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(List.of("C1"))
		).thenReturn(
			List.of(_createContract("C1", 777L, "2026-12-31T00:00:00Z"))
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		_receiveOpportunityMessage(_createContractsRecordJSONObject("C1"));

		Mockito.verify(
			_contractService, Mockito.times(2)
		).updateEntitlementContracts(
			Mockito.any(Order.class),
			Mockito.argThat(
				salesforceOpportunityLineItems -> _hasLineItemIds(
					salesforceOpportunityLineItems, "LINE-1")),
			Mockito.eq(true)
		);

		ArgumentCaptor<List<Contract>> contractsArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderItemService, Mockito.times(2)
		).upsertOrderItems(
			contractsArgumentCaptor.capture(), Mockito.any(), Mockito.anyList(),
			Mockito.any(), Mockito.eq(true)
		);

		List<List<Contract>> contractsList =
			contractsArgumentCaptor.getAllValues();

		Assertions.assertTrue(
			contractsList.get(
				0
			).isEmpty());
		Assertions.assertEquals(
			1,
			contractsList.get(
				1
			).size());
	}

	@Test
	public void testReceiveUpsertsEveryContractOfTheContractsArrayBeforeTheLookup()
		throws Exception {

		_receiveOpportunityMessage(
			_createContractsRecordJSONObject("C1", "C2"));

		InOrder inOrder = Mockito.inOrder(_contractService);

		inOrder.verify(
			_contractService
		).upsertContract(
			Mockito.eq("update"), Mockito.eq(false),
			Mockito.argThat(
				salesforceContract -> Objects.equals(
					salesforceContract.getId(), "C1"))
		);

		inOrder.verify(
			_contractService
		).upsertContract(
			Mockito.eq("update"), Mockito.eq(false),
			Mockito.argThat(
				salesforceContract -> Objects.equals(
					salesforceContract.getId(), "C2"))
		);

		inOrder.verify(
			_contractService
		).getContracts(
			List.of("C1", "C2")
		);
	}

	@Test
	public void testReceiveUpsertsLineItemsInOneCall() throws Exception {
		Mockito.when(
			_commerceSkuService.fetchSku("PROD-2")
		).thenReturn(
			null
		);

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		JSONArray opportunityLineItemsJSONArray = recordJSONObject.getJSONArray(
			"opportunityLineItems");

		opportunityLineItemsJSONArray.put(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-2", "PROD-2", "Gadget", "Subscription", 1,
				null));

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<SalesforceOpportunityLineItem>>
			salesforceOpportunityLineItemsArgumentCaptor =
				ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderItemService, Mockito.times(1)
		).upsertOrderItems(
			Mockito.any(), Mockito.any(),
			salesforceOpportunityLineItemsArgumentCaptor.capture(),
			Mockito.any(), Mockito.anyBoolean()
		);

		List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems =
			salesforceOpportunityLineItemsArgumentCaptor.getValue();

		Assertions.assertEquals(1, salesforceOpportunityLineItems.size());

		SalesforceOpportunityLineItem salesforceOpportunityLineItem =
			salesforceOpportunityLineItems.get(0);

		Assertions.assertEquals(
			"LINE-1", salesforceOpportunityLineItem.getId());

		Mockito.verify(
			_contractService
		).updateEntitlementContracts(
			Mockito.any(Order.class),
			Mockito.argThat(
				relinkedSalesforceOpportunityLineItems -> _hasLineItemIds(
					relinkedSalesforceOpportunityLineItems, "LINE-1")),
			Mockito.eq(true)
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to find SKU for Salesforce product PROD-2",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveUpsertsProjectWhenProjectNodePresent()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		opportunityJSONObject.put(
			"AccountAddress_Billing_Address__r.Country__c", "Ireland");

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject projectJSONObject = new JSONObject(
		).put(
			"Id", "SF-PROJ-1"
		).put(
			"Name", "My Project"
		);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), projectJSONObject);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_projectService
		).upsertProject(
			Mockito.eq(_ACCOUNT_ID_SF), Mockito.eq("Ireland"), Mockito.any()
		);

		ArgumentCaptor<SalesforceProject> salesforceProjectArgumentCaptor =
			ArgumentCaptor.forClass(SalesforceProject.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			salesforceProjectArgumentCaptor.capture()
		);

		Assertions.assertNotNull(salesforceProjectArgumentCaptor.getValue());
	}

	@Test
	public void testReceiveUsesAmendedContractForAmendment() throws Exception {
		Mockito.when(
			_contractService.getContracts(List.of("AMENDED-CONTRACT-1"))
		).thenReturn(
			List.of(
				new Contract(
					new JSONObject(
					).put(
						"externalReferenceCode", "AMENDED-CONTRACT-1"
					).put(
						"id", 555L
					)))
		);

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		JSONObject opportunityJSONObject = recordJSONObject.getJSONObject(
			"opportunity");

		opportunityJSONObject.put(
			"SBQQ__AmendedContract__c", "AMENDED-CONTRACT-1");

		_receiveOpportunityMessage(recordJSONObject);

		_verifyContractIds(555L);
	}

	@Test
	public void testReceiveUsesTheContractsOfTheMessage() throws Exception {
		Mockito.when(
			_contractService.getContracts(List.of("C1", "C2"))
		).thenReturn(
			List.of(
				_createContract("C1", 777L, "2026-12-31T00:00:00Z"),
				_createContract("C2", 778L, "2027-12-31T00:00:00Z"))
		);

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		recordJSONObject.put(
			"contracts",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"Id", "C1"
				)
			).put(
				new JSONObject(
				).put(
					"Id", "C2"
				)
			));

		_receiveOpportunityMessage(recordJSONObject);

		_verifyContractIds(777L, 778L);

		Mockito.verify(
			_contractService
		).attachContractToAccount(
			777L, _ACCOUNT_ID
		);

		Mockito.verify(
			_contractService
		).attachContractToAccount(
			778L, _ACCOUNT_ID
		);
	}

	@Test
	public void testReceiveWarnsAndContinuesWhenCompleteOrderThrows()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to complete order")
		).when(
			_commerceOrderService
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		Assertions.assertDoesNotThrow(
			() -> _receiveOpportunityMessage(
				_createNewBusinessRecordJSONObject()));

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to complete order",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsAndContinuesWhenContractUpsertThrows()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to upsert contract")
		).when(
			_contractService
		).upsertContract(
			Mockito.anyString(), Mockito.anyBoolean(),
			Mockito.argThat(
				salesforceContract -> Objects.equals(
					salesforceContract.getId(), "C1"))
		);

		_receiveOpportunityMessage(
			_createContractsRecordJSONObject("C1", "C2"));

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to upsert contract C1 for opportunity OPP-1",
				warningMessagesArgumentCaptor.getValue()));

		Mockito.verify(
			_contractService
		).upsertContract(
			Mockito.eq("update"), Mockito.eq(false),
			Mockito.argThat(
				salesforceContract -> Objects.equals(
					salesforceContract.getId(), "C2"))
		);
	}

	@Test
	public void testReceiveWarnsAndContinuesWhenTheTrimFails()
		throws Exception {

		Order existingOrder = _createExistingOrder();

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			existingOrder
		);

		Mockito.doThrow(
			new Exception("Unable to end")
		).when(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		Mockito.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);
	}

	@Test
	public void testReceiveWarnsAndContinuesWhenUpdateEntitlementContractsThrows()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to update entitlement")
		).when(
			_contractService
		).updateEntitlementContracts(
			Mockito.any(), Mockito.anyList(), Mockito.anyBoolean()
		);

		Assertions.assertDoesNotThrow(
			() -> _receiveOpportunityMessage(
				_createNewBusinessRecordJSONObject()));

		Mockito.verify(
			_commerceOrderService
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to update the entitlement contracts of opportunity " +
					_OPPORTUNITY_ID,
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsAndContinuesWhenUpsertOrderItemsThrows()
		throws Exception {

		Mockito.doThrow(
			new RuntimeException("Unable to upsert order item")
		).when(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		Assertions.assertDoesNotThrow(
			() -> _receiveOpportunityMessage(
				_createNewBusinessRecordJSONObject()));

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to provision line",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsForEveryLineWhenUpsertFails() throws Exception {
		Mockito.doThrow(
			new RuntimeException("Unable to upsert order items")
		).when(
			_commerceOrderItemService
		).upsertOrderItems(
			Mockito.any(), Mockito.any(), Mockito.anyList(), Mockito.any(),
			Mockito.anyBoolean()
		);

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		JSONArray opportunityLineItemsJSONArray = recordJSONObject.getJSONArray(
			"opportunityLineItems");

		opportunityLineItemsJSONArray.put(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-2", "PROD-2", "Gadget", "Subscription", 1,
				null));

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).completeOrder(
			Mockito.anyLong(), Mockito.anyInt()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		List<String> warningMessages = warningMessagesArgumentCaptor.getValue();

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to provision line Widget", warningMessages));
		Assertions.assertTrue(
			_containsSubstring(
				"Unable to provision line Gadget", warningMessages));
	}

	@Test
	public void testReceiveWarnsOnMixedLineCurrenciesAndDefaultsToUsd()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject firstLineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);
		JSONObject secondLineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"EUR", null, "LINE-2", "PROD-2", "Gadget", "Subscription", 3,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					firstLineItemJSONObject
				).put(
					secondLineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<String> currencyCodeArgumentCaptor =
			ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), currencyCodeArgumentCaptor.capture(), Mockito.any(),
			Mockito.anyList(), Mockito.any()
		);

		Assertions.assertEquals("USD", currencyCodeArgumentCaptor.getValue());

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"reconcile mixed currencies",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsWhenAContractOfTheMessageIsNotFound()
		throws Exception {

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		recordJSONObject.put(
			"contracts",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"Id", "C-MISSING"
				)
			));

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to find contract C-MISSING for opportunity " +
					_OPPORTUNITY_ID,
				warningMessagesArgumentCaptor.getValue()));
		Assertions.assertTrue(
			_containsSubstring(
				"Unable to find a contract for opportunity " + _OPPORTUNITY_ID,
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsWhenAIHubAdministratorIsMissing()
		throws Exception {

		_setUpAIHubOrder();

		_receiveOpportunityMessage(
			_createAIHubRecordJSONObject(
				new JSONArray(
				).put(
					SalesforceModelTestUtil.createProjectContactRoleJSONObject(
						"Account Member", "member@example.com", "Jane", "Doe",
						_PROJECT_ID)
				)));

		Mockito.verify(
			_commerceOrderService
		).updateAIHubOrderMetadata(
			Mockito.eq("Acme AI"), Mockito.eq("EU"), Mockito.eq(_NEW_ORDER_ID),
			Mockito.any(), Mockito.anyList(), Mockito.isNull(),
			Mockito.anyList()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"without its project, an AI Hub account name, and an AI Hub " +
					"administrator",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsWhenAmendmentHasNoParentOpportunity()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", "Amendment");

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-R", "PROD-R", "Widget", "Subscription", 0,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		Mockito.verify(
			_provisioningOrderService, Mockito.never()
		).trimRealignedOrderItems(
			Mockito.anyLong(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyList(), Mockito.anyList()
		);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		boolean hasProductWarning = false;

		for (String warningMessage : warningMessagesArgumentCaptor.getValue()) {
			if (!warningMessage.contains("Widget")) {
				continue;
			}

			hasProductWarning = true;
		}

		Assertions.assertTrue(hasProductWarning);
	}

	@Test
	public void testReceiveWarnsWhenContractNotFound() throws Exception {
		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		_verifyContractIds();

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to find a contract for opportunity " + _OPPORTUNITY_ID,
				warningMessagesArgumentCaptor.getValue()));

		Mockito.verify(
			_contractService, Mockito.never()
		).attachContractToProject(
			Mockito.anyLong(), Mockito.anyString()
		);
	}

	@Test
	public void testReceiveWarnsWhenDuplicateAccountName() throws Exception {
		Mockito.when(
			_accountService.hasDuplicateAccountName(
				Mockito.any(), Mockito.any())
		).thenReturn(
			true
		);

		_receiveOpportunityMessage(_createNewBusinessRecordJSONObject());

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Another account already uses the name",
				warningMessagesArgumentCaptor.getValue()));

		Mockito.verify(
			_commerceOrderService
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);
	}

	@Test
	public void testReceiveWarnsWhenLineEndDateMatchesNoContract()
		throws Exception {

		Mockito.when(
			_contractService.getContracts(Mockito.anyList())
		).thenReturn(
			List.of(
				new Contract(
					new JSONObject(
					).put(
						"endDate", "2026-01-01T00:00:00Z"
					).put(
						"id", 999L
					)))
		);

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", "2025-06-01", "LINE-1", "PROD-1", "Widget",
				"Subscription", 5, null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"matches no single contract of opportunity " + _OPPORTUNITY_ID,
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsWhenOpportunityOwnerNotFound()
		throws Exception {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "owner@example.com",
				"E", "", "", "Closed Won",
				OpportunityConstants.TYPE_NEW_BUSINESS);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		JSONObject recordJSONObject =
			SalesforceModelTestUtil.createOpportunityRecordJSONObject(
				SalesforceModelTestUtil.createAccountJSONObject(
					_ACCOUNT_ID_SF, "Test Salesforce Account"),
				opportunityJSONObject,
				new JSONArray(
				).put(
					lineItemJSONObject
				),
				new JSONArray(), null);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"Unable to find portal user",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsWhenProjectAlreadyExistsForNewBusiness()
		throws Exception {

		Mockito.when(
			_projectService.fetchProject(_PROJECT_ID)
		).thenReturn(
			new Project(new JSONObject())
		);

		_receiveOpportunityMessage(
			_createOpportunityRecordJSONObject(
				_OPPORTUNITY_ID, "E", _PROJECT_ID, "Closed Won",
				OpportunityConstants.TYPE_NEW_BUSINESS));

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"project already exists",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsWhenProjectAlreadyExistsForNewProjectExistingBusiness()
		throws Exception {

		Mockito.when(
			_projectService.fetchProject(Mockito.anyString())
		).thenReturn(
			new Project(new JSONObject())
		);

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "E", _PROJECT_ID, "Closed Won",
			OpportunityConstants.TYPE_NEW_PROJECT_EXISTING_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				StringBundler.concat(
					"The opportunity type is ",
					OpportunityConstants.TYPE_NEW_PROJECT_EXISTING_BUSINESS,
					" and the project already exists"),
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testReceiveWarnsWhenProjectDoesNotExistForExistingBusiness()
		throws Exception {

		JSONObject recordJSONObject = _createOpportunityRecordJSONObject(
			_OPPORTUNITY_ID, "E", _PROJECT_ID, "Closed Won",
			OpportunityConstants.TYPE_EXISTING_BUSINESS);

		_receiveOpportunityMessage(recordJSONObject);

		ArgumentCaptor<List<String>> warningMessagesArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_provisioningIssueService
		).addOpportunityInvoicedIssue(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			warningMessagesArgumentCaptor.capture()
		);

		Assertions.assertTrue(
			_containsSubstring(
				"project does not exist",
				warningMessagesArgumentCaptor.getValue()));
	}

	@Test
	public void testUpdateAIHubOrderMetadataKeepsAIHubRegionOfCheckoutForm()
		throws Exception {

		CommerceOrderService commerceOrderService = _spyCommerceOrderService(
			"{\"aiHubForm\": {\"aiHubAccountName\": \"Checkout\", " +
				"\"aiHubRegion\": \"EU\"}}");

		List<String> warningMessages = _updateAIHubOrderMetadata(null);

		Assertions.assertFalse(
			_containsSubstring("has no valid AI Hub region", warningMessages));

		Mockito.verify(
			commerceOrderService, Mockito.never()
		).patchOrderCustomFields(
			Mockito.anyLong(), Mockito.any()
		);
	}

	@Test
	public void testUpdateAIHubOrderMetadataWarnsWhenAIHubRegionIsMissing()
		throws Exception {

		CommerceOrderService commerceOrderService = _spyCommerceOrderService(
			"{}");

		List<String> warningMessages = _updateAIHubOrderMetadata("BR");

		Assertions.assertTrue(
			_containsSubstring(
				"Opportunity " + _OPPORTUNITY_ID +
					" has no valid AI Hub region, so AI Hub uses the US region",
				warningMessages));

		Assertions.assertEquals(
			"US", _capturePatchedAIHubRegion(commerceOrderService));
	}

	@Test
	public void testUpdateAIHubOrderMetadataWarnsWhenCheckoutFormHasNoAIHubRegion()
		throws Exception {

		CommerceOrderService commerceOrderService = _spyCommerceOrderService(
			"{\"aiHubForm\": {\"aiHubAccountName\": \"Checkout\"}}");

		List<String> warningMessages = _updateAIHubOrderMetadata(null);

		Assertions.assertTrue(
			_containsSubstring(
				"Opportunity " + _OPPORTUNITY_ID +
					" has no valid AI Hub region, so AI Hub uses the US region",
				warningMessages));

		Assertions.assertEquals(
			"US", _capturePatchedAIHubRegion(commerceOrderService));
	}

	private String _capturePatchedAIHubRegion(
			CommerceOrderService commerceOrderService)
		throws Exception {

		ArgumentCaptor<Map<String, ?>> customFieldsArgumentCaptor =
			ArgumentCaptor.forClass(Map.class);

		Mockito.verify(
			commerceOrderService
		).patchOrderCustomFields(
			Mockito.eq(_NEW_ORDER_ID), customFieldsArgumentCaptor.capture()
		);

		Map<String, ?> customFields = customFieldsArgumentCaptor.getValue();

		JSONObject orderMetadataJSONObject = new JSONObject(
			(String)customFields.get("order-metadata"));

		JSONObject aiHubFormJSONObject = orderMetadataJSONObject.getJSONObject(
			"aiHubForm");

		return aiHubFormJSONObject.getString("aiHubRegion");
	}

	private boolean _containsSubstring(
		String substring, List<String> warningMessages) {

		for (String warningMessage : warningMessages) {
			if (warningMessage.contains(substring)) {
				return true;
			}
		}

		return false;
	}

	private JSONObject _createAIHubRecordJSONObject(
		JSONArray projectContactRolesJSONArray) {

		return SalesforceModelTestUtil.createOpportunityRecordJSONObject(
			SalesforceModelTestUtil.createAccountJSONObject(
				_ACCOUNT_ID_SF, "Test Salesforce Account"),
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "S",
				_PROJECT_ID, "", "Closed Won",
				OpportunityConstants.TYPE_NEW_BUSINESS),
			new JSONArray(
			).put(
				SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
					"USD", null, "LINE-1", "01tVO00000TVrljYAD",
					"PLAN ACTIVATE", "Subscription", 1, null)
			),
			projectContactRolesJSONArray,
			new JSONObject(
			).put(
				"AI_Hub_Account_Name__c", "Acme AI"
			).put(
				"AI_Hub_Region__c", "eu"
			).put(
				"Id", _PROJECT_ID
			).put(
				"Name", "Acme Project"
			));
	}

	private Contract _createContract(
		String externalReferenceCode, long id, String endDate) {

		return new Contract(
			new JSONObject(
			).put(
				"endDate", endDate
			).put(
				"externalReferenceCode", externalReferenceCode
			).put(
				"id", id
			));
	}

	private JSONObject _createContractsRecordJSONObject(
		String... contractExternalReferenceCodes) {

		JSONObject recordJSONObject = _createNewBusinessRecordJSONObject();

		JSONArray contractsJSONArray = new JSONArray();

		for (String contractExternalReferenceCode :
				contractExternalReferenceCodes) {

			contractsJSONArray.put(
				new JSONObject(
				).put(
					"Id", contractExternalReferenceCode
				));
		}

		recordJSONObject.put("contracts", contractsJSONArray);

		return recordJSONObject;
	}

	private Order _createExistingOrder() {
		Order existingOrder = new Order();

		existingOrder.setExternalReferenceCode(_OPPORTUNITY_ID);
		existingOrder.setOrderItems(
			new OrderItem[] {
				SalesforceModelTestUtil.createOrderItem(
					null, null, null, "LINE-1", _EXISTING_ORDER_ITEM_ID,
					"PROD-1", null)
			});
		existingOrder.setOrderStatus(
			CommerceOrderConstants.ORDER_STATUS_COMPLETED);

		return existingOrder;
	}

	private JSONObject _createNewBusinessRecordJSONObject() {
		return _createNewBusinessRecordJSONObject(_OPPORTUNITY_ID);
	}

	private JSONObject _createNewBusinessRecordJSONObject(
		String opportunityId) {

		return _createOpportunityRecordJSONObject(
			opportunityId, "E", "", "Closed Won",
			OpportunityConstants.TYPE_NEW_BUSINESS);
	}

	private JSONObject _createOpportunityRecordJSONObject(
		String opportunityId, String productFamily, String projectId,
		String stageName, String type) {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, opportunityId, "", productFamily,
				projectId, "", stageName, type);

		JSONObject lineItemJSONObject =
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", null, "LINE-1", "PROD-1", "Widget", "Subscription", 5,
				null);

		return SalesforceModelTestUtil.createOpportunityRecordJSONObject(
			SalesforceModelTestUtil.createAccountJSONObject(
				_ACCOUNT_ID_SF, "Test Salesforce Account"),
			opportunityJSONObject,
			new JSONArray(
			).put(
				lineItemJSONObject
			),
			new JSONArray(), null);
	}

	private JSONObject _createOpportunityRecordJSONObjectWithoutLineItems(
		String productFamily) {

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", productFamily,
				"", "", "Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		return SalesforceModelTestUtil.createOpportunityRecordJSONObject(
			SalesforceModelTestUtil.createAccountJSONObject(
				_ACCOUNT_ID_SF, "Test Salesforce Account"),
			opportunityJSONObject, new JSONArray(), new JSONArray(), null);
	}

	private JSONObject _createProjectEntitlementRecordJSONObject() {
		Mockito.when(
			_provisioningProjectEntitlementService.
				hasProjectEntitlementLineItems(Mockito.any(JSONObject.class))
		).thenReturn(
			true
		);

		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "E", "", "",
				"Closed Won", OpportunityConstants.TYPE_NEW_BUSINESS);

		return SalesforceModelTestUtil.createOpportunityRecordJSONObject(
			SalesforceModelTestUtil.createAccountJSONObject(
				_ACCOUNT_ID_SF, "Test Salesforce Account"),
			opportunityJSONObject, new JSONArray(), new JSONArray(), null);
	}

	private JSONObject _createRepeatedLineItemJSONObject(
		String id, String product2Id, String productName, double quantity,
		double totalPrice) {

		return SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
			"USD", "2027-03-20", id, product2Id, productName, "Renewal",
			quantity, "2026-03-21", totalPrice);
	}

	private JSONObject _createRepeatedLineItemsRecordJSONObject() {
		JSONObject opportunityJSONObject =
			SalesforceModelTestUtil.createOpportunityJSONObject(
				_ACCOUNT_ID_SF, "", true, _OPPORTUNITY_ID, "", "S", _PROJECT_ID,
				"Liferay US", "Closed Won",
				OpportunityConstants.TYPE_EXISTING_BUSINESS);

		return SalesforceModelTestUtil.createOpportunityRecordJSONObject(
			SalesforceModelTestUtil.createAccountJSONObject(
				_ACCOUNT_ID_SF, "Test Salesforce Account"),
			opportunityJSONObject,
			new JSONArray(
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-Ta5", "01t4u00000f7p5RAAQ",
					"Liferay Self-Hosted - Enterprise Plan", 1, 165670.6)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-Ta6", _PRODUCT2_ID_PLATINUM_PROD,
					"Liferay Self-Hosted Subscription - Platinum Prod Sizing 1",
					2, 0)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-Ta7", _PRODUCT2_ID_SEARCH_PROD,
					"Liferay Enterprise Search - Production", 3, 0)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-Ta8", _PRODUCT2_ID_PLATINUM_NONPROD,
					"Liferay Self-Hosted Subscription - Platinum Non-Prod " +
						"Sizing 1",
					3, 0)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-Ta9", _PRODUCT2_ID_PLATINUM_BACKUP,
					"Liferay Self-Hosted Subscription - Platinum Backup " +
						"Sizing 1",
					2, 0)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaA", _PRODUCT2_ID_SEARCH_NONPROD,
					"Liferay Enterprise Search - Non-Production", 4, 0)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaB", _PRODUCT2_ID_SEARCH_BACKUP,
					"Liferay Enterprise Search - Backup", 3, 0)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaC", _PRODUCT2_ID_PLATINUM_PROD,
					"Liferay Self-Hosted Subscription - Platinum Prod Sizing 1",
					3, 113481.320001)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaD", _PRODUCT2_ID_PLATINUM_NONPROD,
					"Liferay Self-Hosted Subscription - Platinum Non-Prod " +
						"Sizing 1",
					2, 18812.41)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaE", _PRODUCT2_ID_PLATINUM_BACKUP,
					"Liferay Self-Hosted Subscription - Platinum Backup " +
						"Sizing 1",
					1, 18912.55)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaF", _PRODUCT2_ID_SEARCH_PROD,
					"Liferay Enterprise Search - Production", 2, 14561.34)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaG", "01tVO000008HvenYAC",
					"Technical Account Management Services", 1, 68000)
			).put(
				_createRepeatedLineItemJSONObject(
					"LPD105056-TaH", _PRODUCT2_ID_RESELLER_DISCOUNT,
					"Reseller Discount", 1, -59914.81)
			),
			new JSONArray(), null);
	}

	private boolean _hasLineItemIds(
		List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems,
		String... lineItemIds) {

		List<String> actualLineItemIds = new ArrayList<>();

		for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
				salesforceOpportunityLineItems) {

			actualLineItemIds.add(salesforceOpportunityLineItem.getId());
		}

		return actualLineItemIds.equals(List.of(lineItemIds));
	}

	private void _receiveOpportunityMessage(JSONObject recordJSONObject)
		throws Exception {

		Message message = new Message(
			Collections.emptyMap(),
			SalesforceModelTestUtil.createOpportunityMessagePayload(
				recordJSONObject
			).toString(),
			"test-topic");

		_subscriber.receive(message);
	}

	private void _setUpAIHubOrder() throws Exception {
		Order newOrder = new Order();

		newOrder.setId(_NEW_ORDER_ID);
		newOrder.setOrderTypeExternalReferenceCode("AI_HUB");

		Mockito.when(
			_commerceOrderService.upsertOrder(
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
				Mockito.any())
		).thenReturn(
			newOrder
		);
	}

	private CommerceOrderService _spyCommerceOrderService(String orderMetadata)
		throws Exception {

		CommerceOrderService commerceOrderService = Mockito.spy(
			new CommerceOrderService());

		ReflectionTestUtils.setField(
			commerceOrderService, "_aiHubService", new AIHubService());
		ReflectionTestUtils.setField(
			commerceOrderService, "_commerceSkuService", _commerceSkuService);

		Order order = new Order();

		order.setCustomFields(() -> Map.of("order-metadata", orderMetadata));
		order.setId(_NEW_ORDER_ID);
		order.setOrderTypeExternalReferenceCode("AI_HUB");

		Mockito.doReturn(
			order
		).when(
			commerceOrderService
		).fetchCommerceOrder(
			_NEW_ORDER_ID
		);

		Mockito.doNothing(
		).when(
			commerceOrderService
		).patchOrderCustomFields(
			Mockito.anyLong(), Mockito.any()
		);

		ReflectionTestUtils.setField(
			_subscriber, "_commerceOrderService", commerceOrderService);

		return commerceOrderService;
	}

	private void _stubExistingAIHubOrder(String orderMetadata, int orderStatus)
		throws Exception {

		Order order = new Order();

		order.setCustomFields(() -> Map.of("order-metadata", orderMetadata));
		order.setExternalReferenceCode(_OPPORTUNITY_ID);
		order.setOrderItems(
			new OrderItem[] {
				SalesforceModelTestUtil.createOrderItem(
					null, null, null, "LINE-1", _EXISTING_ORDER_ITEM_ID,
					"01tVO00000TVrljYAD", null)
			});
		order.setOrderStatus(orderStatus);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			order
		);
	}

	private void _stubExistingOrder() throws Exception {
		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			_createExistingOrder()
		);
	}

	private Order _stubOverageOrder(int orderStatus) throws Exception {
		Order order = _createExistingOrder();

		order.setCustomFields(
			Map.of(
				"marketplaceOrderType",
				CommerceOrderConstants.MARKETPLACE_ORDER_TYPE_OVERAGE));
		order.setId(_EXISTING_ORDER_ID);
		order.setOrderStatus(orderStatus);

		Mockito.when(
			_commerceOrderService.fetchOrderByExternalReferenceCode(
				_OPPORTUNITY_ID)
		).thenReturn(
			order
		);

		return order;
	}

	private void _stubTrimRemovedOrderItemsWarning(String warningMessage)
		throws Exception {

		Mockito.doAnswer(
			invocation -> {
				List<String> warningMessages = invocation.getArgument(2);

				warningMessages.add(warningMessage);

				return null;
			}
		).when(
			_provisioningOrderService
		).trimRemovedOrderItems(
			Mockito.any(), Mockito.anyList(), Mockito.anyList()
		);
	}

	private double _sum(
		Map<String, List<Double>> quantities, String product2Id) {

		double sum = 0;

		for (Double quantity : quantities.get(product2Id)) {
			sum += quantity;
		}

		return sum;
	}

	private List<String> _updateAIHubOrderMetadata(String aiHubRegion) {
		Order order = new Order();

		order.setId(_NEW_ORDER_ID);

		List<String> warningMessages = new ArrayList<>();

		ReflectionTestUtils.invokeMethod(
			_subscriber, "_updateAIHubOrderMetadata", order, false,
			new SalesforceOpportunity(
				SalesforceModelTestUtil.createOpportunityJSONObject(
					_ACCOUNT_ID_SF, "", false, _OPPORTUNITY_ID, "", "S",
					_PROJECT_ID, "", "Closed Won",
					OpportunityConstants.TYPE_NEW_BUSINESS)),
			new ArrayList<SalesforceOpportunityLineItem>(),
			new SalesforceProject(
				new JSONObject(
				).put(
					"AI_Hub_Account_Name__c", "Acme AI"
				).put(
					"AI_Hub_Region__c", aiHubRegion
				).put(
					"Id", _PROJECT_ID
				)),
			List.of(
				new SalesforceProjectContactRole(
					SalesforceModelTestUtil.createProjectContactRoleJSONObject(
						"AI Hub Administrator", "admin@example.com", "Jane",
						"Doe", _PROJECT_ID))),
			false, warningMessages);

		return warningMessages;
	}

	private void _verifyContractIds(long... contractIds) throws Exception {
		ArgumentCaptor<List<Contract>> contractsArgumentCaptor =
			ArgumentCaptor.forClass(List.class);

		Mockito.verify(
			_commerceOrderItemService
		).upsertOrderItems(
			contractsArgumentCaptor.capture(), Mockito.any(), Mockito.anyList(),
			Mockito.any(), Mockito.anyBoolean()
		);

		List<Long> actualContractIds = new ArrayList<>();

		for (Contract contract : contractsArgumentCaptor.getValue()) {
			actualContractIds.add(contract.getId());
		}

		List<Long> expectedContractIds = new ArrayList<>();

		for (long contractId : contractIds) {
			expectedContractIds.add(contractId);
		}

		Assertions.assertEquals(expectedContractIds, actualContractIds);

		Mockito.verify(
			_provisioningEnvironmentService
		).provisionCloudNativeEnvironments(
			Mockito.any(), Mockito.same(contractsArgumentCaptor.getValue()),
			Mockito.anyBoolean(), Mockito.anyList()
		);
	}

	private void _verifyNoProvisioningInteractions() {
		Mockito.verifyNoInteractions(
			_accountService, _commerceAccountCurrencyService,
			_commerceOrderItemService, _commerceOrderService,
			_commerceSkuService, _contractService, _projectService,
			_provisioningAnalyticsCloudService, _provisioningContactService,
			_provisioningEmailService, _provisioningEnvironmentService,
			_provisioningIssueService, _provisioningOrderService,
			_provisioningSubdomainService, _userAccountService);
	}

	private void _verifyNoRecordFlowWrites() throws Exception {
		Mockito.verify(
			_accountService, Mockito.never()
		).upsertAccount(
			Mockito.any()
		);

		Mockito.verify(
			_commerceOrderService, Mockito.never()
		).upsertOrder(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyList(),
			Mockito.any()
		);

		Mockito.verifyNoInteractions(
			_commerceAccountCurrencyService, _commerceOrderItemService,
			_contractService, _projectService,
			_provisioningAnalyticsCloudService, _provisioningContactService,
			_provisioningEmailService, _provisioningEnvironmentService,
			_provisioningSubdomainService);
	}

	private void _verifyOnlyOrderReads(int count) throws Exception {
		Mockito.verify(
			_commerceOrderService, Mockito.times(count)
		).fetchOrderByExternalReferenceCode(
			_OPPORTUNITY_ID
		);

		Mockito.verifyNoMoreInteractions(_commerceOrderService);

		Mockito.verifyNoInteractions(
			_accountService, _commerceAccountCurrencyService,
			_commerceOrderItemService, _commerceSkuService, _contractService,
			_projectService, _provisioningAnalyticsCloudService,
			_provisioningContactService, _provisioningEmailService,
			_provisioningEnvironmentService, _provisioningIssueService,
			_provisioningOrderService, _provisioningSubdomainService,
			_userAccountService);
	}

	private static final long _ACCOUNT_ID = 1000L;

	private static final String _ACCOUNT_ID_SF = "SF-ACCOUNT-1";

	private static final long _EXISTING_ORDER_ID = 3000L;

	private static final long _EXISTING_ORDER_ITEM_ID = 555L;

	private static final String _LICENSE_KEY_WARNING =
		"Entitlement liferay-dxp for SKU PROD-1 of opportunity OPP-1 uses 3 " +
			"activations, but its new quantity allows 0. Support must " +
				"contact the customer.";

	private static final long _NEW_ORDER_ID = 4000L;

	private static final String _NO_LINE_ITEMS_WARNING =
		"Opportunity OPP-1 has no line items, but its order has active order " +
			"items. The system did not end them.";

	private static final String _OPPORTUNITY_ID = "OPP-1";

	private static final String _PARENT_OPPORTUNITY_ID = "OPP-PARENT";

	private static final String _PRODUCT2_ID_PLATINUM_BACKUP =
		"01t70000004cXzqAAE";

	private static final String _PRODUCT2_ID_PLATINUM_NONPROD =
		"01t70000004cXzlAAE";

	private static final String _PRODUCT2_ID_PLATINUM_PROD =
		"01t70000004cXzbAAE";

	private static final String _PRODUCT2_ID_RESELLER_DISCOUNT =
		"PROD-RESELLER-DISCOUNT";

	private static final String _PRODUCT2_ID_SEARCH_BACKUP =
		"01t7000000UuEnnAAF";

	private static final String _PRODUCT2_ID_SEARCH_NONPROD =
		"01t7000000GdbICAAZ";

	private static final String _PRODUCT2_ID_SEARCH_PROD = "01t7000000GdbI2AAJ";

	private static final String _PROJECT_ID = "PROJECT-1";

	private static final long _SKU_ID = 2000L;

	private Account _account;
	private AccountService _accountService;
	private CommerceAccountCurrencyService _commerceAccountCurrencyService;
	private CommerceOrderItemService _commerceOrderItemService;
	private CommerceOrderService _commerceOrderService;
	private CommerceSkuService _commerceSkuService;
	private ContractService _contractService;
	private ProjectService _projectService;
	private ProvisioningAnalyticsCloudService
		_provisioningAnalyticsCloudService;
	private ProvisioningContactService _provisioningContactService;
	private ProvisioningEmailService _provisioningEmailService;
	private ProvisioningEnvironmentService _provisioningEnvironmentService;
	private ProvisioningIssueService _provisioningIssueService;
	private ProvisioningOrderService _provisioningOrderService;
	private ProvisioningProjectEntitlementService
		_provisioningProjectEntitlementService;
	private ProvisioningSubdomainService _provisioningSubdomainService;
	private SalesforceOpportunityPubsubSubscriber _subscriber;
	private UserAccountService _userAccountService;

}