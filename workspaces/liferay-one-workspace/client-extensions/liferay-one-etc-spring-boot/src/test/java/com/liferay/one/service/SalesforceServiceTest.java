/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.IdTokenCredentials;
import com.google.auth.oauth2.IdTokenProvider;
import com.google.auth.oauth2.ImpersonatedCredentials;

import com.liferay.headless.admin.address.client.dto.v1_0.Country;
import com.liferay.headless.admin.address.client.dto.v1_0.Region;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.BillingAddress;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.exception.SalesforceOpportunityException;
import com.liferay.one.model.Contract;
import com.liferay.one.salesforce.model.SalesforceQuery;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.petra.string.StringBundler;

import java.math.BigDecimal;

import java.net.URI;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mockito;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * @author Felipe Veloso
 */
@DisplayName("[SVC-SALESFORCESERVICE] SalesforceService")
@ExtendWith(OutputCaptureExtension.class)
public class SalesforceServiceTest {

	@BeforeEach
	public void setUp() {
		_salesforceService = new SalesforceService();

		ReflectionTestUtils.setField(
			_salesforceService, "_gcfAudience", _AUDIENCE);
		ReflectionTestUtils.setField(
			_salesforceService, "_googleCredentials", _googleCredentials);
	}

	@Test
	public void testGetIdTokenCredentialsReusesOneInstance() {
		ReflectionTestUtils.setField(
			_salesforceService, "_gcfServiceAccount", _SERVICE_ACCOUNT);

		IdTokenCredentials idTokenCredentials =
			ReflectionTestUtils.invokeMethod(
				_salesforceService, "_getIdTokenCredentials");

		Assertions.assertSame(
			idTokenCredentials,
			ReflectionTestUtils.invokeMethod(
				_salesforceService, "_getIdTokenCredentials"));
	}

	@Test
	public void testGetIdTokenProviderImpersonatesTheConfiguredAccount() {
		ReflectionTestUtils.setField(
			_salesforceService, "_gcfServiceAccount", _SERVICE_ACCOUNT);

		IdTokenProvider idTokenProvider = ReflectionTestUtils.invokeMethod(
			_salesforceService, "_getIdTokenProvider");

		Assertions.assertInstanceOf(
			ImpersonatedCredentials.class, idTokenProvider);

		ImpersonatedCredentials impersonatedCredentials =
			(ImpersonatedCredentials)idTokenProvider;

		Assertions.assertEquals(
			_SERVICE_ACCOUNT, impersonatedCredentials.getAccount());
	}

	@Test
	public void testGetIdTokenProviderUsesApplicationDefaultCredentials() {
		ReflectionTestUtils.setField(
			_salesforceService, "_gcfServiceAccount", "");

		Assertions.assertSame(
			_googleCredentials,
			ReflectionTestUtils.invokeMethod(
				_salesforceService, "_getIdTokenProvider"));
	}

	@Test
	public void testGetLineItemsJSONArrayIgnoresATermInTheOrderMetadata() {
		Order order = new Order();

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"subscriptionUpgradeEndDate\": \"2099-12-31\", " +
					"\"subscriptionUpgradeStartDate\": \"2026-01-01\"}"));
		order.setOrderItems(
			() -> new OrderItem[] {_createOrderItem(1, "PROD-1")});
		order.setOrderTypeExternalReferenceCode(() -> "AI_HUB_TOKEN");

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			null, "Subscription", order, null);

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertFalse(jsonObject.has("endDate"));
		Assertions.assertFalse(jsonObject.has("startDate"));
	}

	@Test
	public void testGetLineItemsJSONArraySendsAnAIHubUpgradeAsARenewalUpgrade() {
		Order order = new Order();

		order.setOrderItems(
			() -> new OrderItem[] {_createOrderItem(1, "PROD-1")});
		order.setOrderTypeExternalReferenceCode(() -> "AI_HUB");

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			LocalDate.of(2027, 10, 31), "Subscription", order,
			LocalDate.of(2026, 12, 3));

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			"Renewal Upgrade", jsonObject.getString("orderType"));
	}

	@Test
	public void testGetLineItemsJSONArraySendsEachMonthOfAQuarterlyOverageOrder() {
		Order order = new Order();

		order.setCustomFields(Map.of("marketplaceOrderType", "overage"));

		OrderItem[] orderItems = {
			_createOrderItem(2, "01tVO00000QiCQ2YAN"),
			_createOrderItem(5, "01tVO00000QiCQ2YAN"),
			_createOrderItem(3, "01tVO00000QiCQ2YAN")
		};

		for (int i = 0; i < orderItems.length; i++) {
			YearMonth yearMonth = YearMonth.of(2026, 10 + i);

			YearMonth nextYearMonth = yearMonth.plusMonths(1);

			orderItems[i].setCustomFields(
				CommerceOrderItemUtil.toCustomFields(
					Map.of(
						"endDate", nextYearMonth.atDay(1) + "T00:00:00Z",
						"startDate", yearMonth.atDay(1) + "T00:00:00Z")));

			orderItems[i].setUnitPrice(() -> BigDecimal.ZERO);
		}

		order.setOrderItems(() -> orderItems);

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			null, "Subscription", order, null);

		Assertions.assertEquals(3, jsonArray.length());

		_assertLineItem("2026-10-31", jsonArray.getJSONObject(0), 2);
		_assertLineItem("2026-11-30", jsonArray.getJSONObject(1), 5);
		_assertLineItem("2026-12-31", jsonArray.getJSONObject(2), 3);
	}

	@Test
	public void testGetLineItemsJSONArraySendsEachOrderItemSku() {
		Order order = new Order();

		order.setOrderItems(
			() -> new OrderItem[] {
				_createOrderItem(1, "PROD-1"), _createOrderItem(3, "PROD-2")
			});
		order.setOrderTypeExternalReferenceCode(() -> "AI_HUB_TOKEN");

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			null, "Subscription", order, null);

		Assertions.assertEquals(2, jsonArray.length());

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals("New", jsonObject.getString("orderType"));
		Assertions.assertEquals("PROD-1", jsonObject.getString("productId"));
		Assertions.assertEquals(1, jsonObject.getInt("quantity"));

		jsonObject = jsonArray.getJSONObject(1);

		Assertions.assertEquals("PROD-2", jsonObject.getString("productId"));
		Assertions.assertEquals(3, jsonObject.getInt("quantity"));
	}

	@Test
	public void testGetLineItemsJSONArraySendsOneLineForACMPUpgrade() {
		Order order = new Order();

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"subscriptionUpgradeCurrentSkuExternalReferenceCode\": " +
					"\"SKU_PLATFORM\"}"));
		order.setOrderItems(
			() -> new OrderItem[] {_createOrderItem(1, "SKU_CMP")});
		order.setOrderTypeExternalReferenceCode(() -> "CMP");

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			LocalDate.of(2027, 10, 31), "Subscription", order,
			LocalDate.of(2026, 12, 3));

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals("New", jsonObject.getString("orderType"));
		Assertions.assertEquals("SKU_CMP", jsonObject.getString("productId"));
	}

	@Test
	public void testGetLineItemsJSONArraySendsTheCurrentSkuOfAnAIHubUpgradeAsANegativeLine() {
		Order order = new Order();

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"subscriptionUpgradeCredit\": -5, " +
					"\"subscriptionUpgradeCurrentSkuExternalReferenceCode\": " +
						"\"SKU_ACTIVATE\"}"));
		order.setOrderItems(
			() -> new OrderItem[] {_createOrderItem(1, "SKU_STUDIO")});
		order.setOrderTypeExternalReferenceCode(() -> "AI_HUB");

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			LocalDate.of(2027, 10, 31), "Subscription", order,
			LocalDate.of(2026, 12, 3));

		Assertions.assertEquals(2, jsonArray.length());

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals(
			"Renewal Upgrade", jsonObject.getString("orderType"));
		Assertions.assertEquals(
			"SKU_STUDIO", jsonObject.getString("productId"));
		Assertions.assertEquals(1, jsonObject.getInt("quantity"));
		Assertions.assertEquals(
			0,
			new BigDecimal(
				"15"
			).compareTo(
				jsonObject.getBigDecimal("unitPrice")
			));

		jsonObject = jsonArray.getJSONObject(1);

		Assertions.assertEquals("2027-10-31", jsonObject.getString("endDate"));
		Assertions.assertEquals(
			"Renewal Upgrade", jsonObject.getString("orderType"));
		Assertions.assertEquals(
			"SKU_ACTIVATE", jsonObject.getString("productId"));
		Assertions.assertEquals(-1, jsonObject.getInt("quantity"));
		Assertions.assertEquals(
			"2026-12-03", jsonObject.getString("startDate"));
		Assertions.assertEquals(
			0,
			new BigDecimal(
				"5"
			).compareTo(
				jsonObject.getBigDecimal("unitPrice")
			));

		BigDecimal total = BigDecimal.ZERO;

		for (int i = 0; i < jsonArray.length(); i++) {
			jsonObject = jsonArray.getJSONObject(i);

			total = total.add(
				jsonObject.getBigDecimal(
					"quantity"
				).multiply(
					jsonObject.getBigDecimal("unitPrice")
				));
		}

		Assertions.assertEquals(0, BigDecimal.TEN.compareTo(total));
	}

	@Test
	public void testGetLineItemsJSONArraySendsTheGivenTerm() {
		Order order = new Order();

		order.setCreateDate(
			() -> Date.from(Instant.parse("2026-12-02T15:00:00Z")));
		order.setOrderItems(
			() -> new OrderItem[] {_createOrderItem(1, "PROD-1")});
		order.setOrderTypeExternalReferenceCode(() -> "CMP");

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			LocalDate.of(2027, 10, 31), "Subscription", order,
			LocalDate.of(2026, 12, 3));

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals("2027-10-31", jsonObject.getString("endDate"));
		Assertions.assertEquals("New", jsonObject.getString("orderType"));
		Assertions.assertEquals(
			"2026-12-03", jsonObject.getString("startDate"));
	}

	@Test
	public void testGetLineItemsJSONArraySendsTheUsagePeriodOfAnOverageOrder() {
		Order order = new Order();

		order.setCustomFields(Map.of("marketplaceOrderType", "overage"));

		OrderItem orderItem = _createOrderItem(2, "KOR-17691682");

		orderItem.setCustomFields(
			CommerceOrderItemUtil.toCustomFields(
				Map.of(
					"endDate", "2026-09-01T00:00:00Z", "startDate",
					"2026-08-01T00:00:00Z")));
		orderItem.setUnitPrice(() -> BigDecimal.ZERO);

		order.setOrderItems(() -> new OrderItem[] {orderItem});

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			null, "Subscription", order, null);

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertEquals("2026-08-31", jsonObject.getString("endDate"));
		Assertions.assertEquals(
			"2026-08-01", jsonObject.getString("startDate"));
		Assertions.assertEquals(
			0,
			BigDecimal.ZERO.compareTo(jsonObject.getBigDecimal("unitPrice")));
	}

	@Test
	public void testGetLineItemsJSONArraySkipsTheMissingDatesOfAnOverageOrderItem() {
		Order order = new Order();

		order.setCustomFields(Map.of("marketplaceOrderType", "overage"));

		OrderItem orderItem = _createOrderItem(2, "KOR-17691682");

		orderItem.setUnitPrice(() -> BigDecimal.ZERO);

		order.setOrderItems(() -> new OrderItem[] {orderItem});

		JSONArray jsonArray = _salesforceService.getLineItemsJSONArray(
			null, "Subscription", order, null);

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertFalse(jsonObject.has("endDate"));
		Assertions.assertFalse(jsonObject.has("startDate"));
	}

	@Test
	public void testGetProjectJSONObjectOfASubscriptionUpgradeSendsNoAIHubFields() {
		Order order = new Order();

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"aiHubForm\": {\"aiHubAccountName\": \"Customer\"}, " +
					"\"salesforceContractId\": \"CONTRACT\", " +
						"\"salesforceProjectId\": \"PROJECT\"}"));
		order.setOrderTypeExternalReferenceCode(() -> "AI_HUB");

		JSONObject jsonObject = _salesforceService.getProjectJSONObject(
			order, true, new UserAccount());

		Assertions.assertFalse(jsonObject.has("aiHubAccountName"));
		Assertions.assertFalse(jsonObject.has("contractId"));
		Assertions.assertEquals("PROJECT", jsonObject.getString("projectId"));

		JSONArray projectContactsJSONArray = jsonObject.getJSONArray(
			"projectContacts");

		Assertions.assertTrue(projectContactsJSONArray.isEmpty());

		order.setOrderTypeExternalReferenceCode(() -> "CMP");

		jsonObject = _salesforceService.getProjectJSONObject(
			order, true, new UserAccount());

		projectContactsJSONArray = jsonObject.getJSONArray("projectContacts");

		Assertions.assertTrue(projectContactsJSONArray.isEmpty());
	}

	@Test
	public void testGetProjectJSONObjectOfAnOrderWithNoFormSendsEmptyProjectContacts() {
		Order order = new Order();

		order.setCustomFields(
			() -> Map.of(
				"order-metadata", "{\"salesforceProjectId\": \"PROJECT\"}"));

		JSONObject jsonObject = _salesforceService.getProjectJSONObject(
			order, false, new UserAccount());

		Assertions.assertEquals("PROJECT", jsonObject.getString("projectId"));

		JSONArray projectContactsJSONArray = jsonObject.getJSONArray(
			"projectContacts");

		Assertions.assertTrue(projectContactsJSONArray.isEmpty());
	}

	@Test
	public void testGetProjectJSONObjectRequiresTheAIHubFormOfAnAIHubOrder() {
		Order order = new Order();

		order.setCustomFields(
			() -> Map.of(
				"order-metadata", "{\"salesforceProjectId\": \"PROJECT\"}"));
		order.setOrderTypeExternalReferenceCode(() -> "AI_HUB");

		Assertions.assertThrows(
			JSONException.class,
			() -> _salesforceService.getProjectJSONObject(
				order, false, new UserAccount()));
	}

	@Test
	public void testGetProjectJSONObjectSendsAIHubRegion() {
		Order order = new Order();

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				new JSONObject(
				).put(
					"aiHubForm",
					new JSONObject(
					).put(
						"administratorEmailAddress", "admin@example.com"
					).put(
						"aiHubAccountName", "Acme AI"
					).put(
						"aiHubRegion", "EU"
					)
				).put(
					"salesforceProjectId", "a1tTEST"
				).toString()));
		order.setOrderTypeExternalReferenceCode(() -> "AI_HUB");

		UserAccount userAccount = new UserAccount();

		userAccount.setFamilyName(() -> "Doe");
		userAccount.setGivenName(() -> "Jane");

		JSONObject projectJSONObject = _salesforceService.getProjectJSONObject(
			order, false, userAccount);

		Assertions.assertEquals(
			"Acme AI", projectJSONObject.getString("aiHubAccountName"));
		Assertions.assertEquals(
			"EU", projectJSONObject.getString("aiHubRegion"));
		Assertions.assertEquals(
			"a1tTEST", projectJSONObject.getString("projectId"));
	}

	@Test
	public void testGetRecordsListsReturnsNullWhenAQueryJobIsNotComplete()
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			Map.of(
				"/marketplace-api/v1/jobs/query/750A",
				new ArrayDeque<>(List.of("{\"state\": \"JobComplete\"}")),
				"/marketplace-api/v1/jobs/query/750B",
				new ArrayDeque<>(List.of("{\"state\": \"InProgress\"}"))));

		Assertions.assertNull(
			salesforceService.getRecordsLists(List.of("750A", "750B")));
	}

	@Test
	public void testGetRecordsListsReturnsTheRecordsInQueryJobOrder()
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			Map.of(
				"/marketplace-api/v1/jobs/query/750A",
				new ArrayDeque<>(List.of("{\"state\": \"JobComplete\"}")),
				"/marketplace-api/v1/jobs/query/750A/results",
				new ArrayDeque<>(List.of("\"Id\"\n\"001A\"\n")),
				"/marketplace-api/v1/jobs/query/750B",
				new ArrayDeque<>(List.of("{\"state\": \"JobComplete\"}")),
				"/marketplace-api/v1/jobs/query/750B/results",
				new ArrayDeque<>(List.of("\"Id\"\n\"800A\"\n\"800B\"\n"))));

		List<List<JSONObject>> recordsLists = salesforceService.getRecordsLists(
			List.of("750A", "750B"));

		Assertions.assertEquals(2, recordsLists.size());

		List<JSONObject> accountJSONObjects = recordsLists.get(0);

		Assertions.assertEquals(1, accountJSONObjects.size());
		Assertions.assertEquals(
			"001A",
			accountJSONObjects.get(
				0
			).getString(
				"Id"
			));

		List<JSONObject> contractJSONObjects = recordsLists.get(1);

		Assertions.assertEquals(2, contractJSONObjects.size());
		Assertions.assertEquals(
			"800B",
			contractJSONObjects.get(
				1
			).getString(
				"Id"
			));
	}

	@Test
	public void testGetRecordsListsWhenAQueryJobFails() {
		SalesforceService salesforceService = _createSalesforceService(
			Map.of(
				"/marketplace-api/v1/jobs/query/750A",
				new ArrayDeque<>(List.of("{\"state\": \"Failed\"}"))));

		Exception exception = Assertions.assertThrows(
			Exception.class,
			() -> salesforceService.getRecordsLists(List.of("750A")));

		Assertions.assertEquals(
			"Salesforce query job 750A ended in state Failed",
			exception.getMessage());
	}

	@Test
	public void testPostQueryJobsReturnsTheQueryJobIdsInQueryOrder()
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			Map.of());

		Assertions.assertEquals(
			List.of("750A", "750B"),
			salesforceService.postQueryJobs(
				List.of(
					new SalesforceQuery(
						"Account", List.of("Id"), "Id = '001A'"),
					new SalesforceQuery(
						"Contract", List.of("Id"), "AccountId = '001A'"))));

		Assertions.assertEquals(2, _postBodies.size());
		Assertions.assertEquals(
			"Id = '001A'",
			new JSONObject(
				_postBodies.get(0)
			).getString(
				"where"
			));
		Assertions.assertEquals(
			"Contract",
			new JSONObject(
				_postBodies.get(1)
			).getString(
				"object"
			));
	}

	@Test
	public void testPostSalesforceOpportunityOrThrowCarriesTheStatusOfAFailedRequest()
		throws Exception {

		_testPostSalesforceOpportunityOrThrowCarriesTheStatusOfAFailedRequest(
			400);
		_testPostSalesforceOpportunityOrThrowCarriesTheStatusOfAFailedRequest(
			401);
		_testPostSalesforceOpportunityOrThrowCarriesTheStatusOfAFailedRequest(
			408);
		_testPostSalesforceOpportunityOrThrowCarriesTheStatusOfAFailedRequest(
			429);
		_testPostSalesforceOpportunityOrThrowCarriesTheStatusOfAFailedRequest(
			502);
	}

	@Test
	public void testPostSalesforceOpportunityOrThrowPaysAnInvoicedOrderOffline()
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			Map.of());

		salesforceService.postSalesforceOpportunityOrThrow(
			_createCountry(), LocalDate.of(2027, 10, 31), "Subscription",
			_createOpportunityOrder("CMP"), LocalDate.of(2026, 12, 3),
			new UserAccount());

		Order order = _createOpportunityOrder("SALESFORCE");

		order.setCustomFields(
			() -> Map.of(
				"marketplaceOrderType", "overage", "order-metadata",
				"{\"salesforceProjectId\": \"PROJECT\"}"));

		salesforceService.postSalesforceOpportunity(
			_createCountry(), "Subscription", order, new UserAccount());

		salesforceService.postSalesforceOpportunity(
			_createCountry(), "Subscription",
			_createOpportunityOrder("AI_HUB_TOKEN"), new UserAccount());

		Assertions.assertEquals(3, _postBodies.size());

		JSONObject jsonObject = new JSONObject(_postBodies.get(0));

		Assertions.assertEquals(
			"Offline", jsonObject.getString("paymentMethodType"));

		jsonObject = new JSONObject(_postBodies.get(1));

		Assertions.assertEquals(
			"Offline", jsonObject.getString("paymentMethodType"));

		jsonObject = new JSONObject(_postBodies.get(2));

		Assertions.assertEquals(
			"Online", jsonObject.getString("paymentMethodType"));
	}

	@Test
	public void testPostSalesforceOpportunityOrThrowSendsTheContractOutsideTheProject()
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			Map.of());

		Order order = _createOpportunityOrder("CMP");

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"salesforceContractId\": \"CONTRACT\", " +
					"\"salesforceProjectId\": \"PROJECT\"}"));

		salesforceService.postSalesforceOpportunityOrThrow(
			_createCountry(), LocalDate.of(2027, 10, 31), "Subscription", order,
			LocalDate.of(2026, 12, 3), new UserAccount());

		salesforceService.postSalesforceOpportunity(
			_createCountry(), "Subscription",
			_createOpportunityOrder("AI_HUB_TOKEN"), new UserAccount());

		order = _createOpportunityOrder("AI_HUB_TOKEN");

		order.setCustomFields(
			() -> Map.of(
				"order-metadata",
				"{\"salesforceContractId\": \"TOKEN_CONTRACT\", " +
					"\"salesforceProjectId\": \"PROJECT\"}"));

		salesforceService.postSalesforceOpportunity(
			_createCountry(), "Subscription", order, new UserAccount());

		Assertions.assertEquals(3, _postBodies.size());

		JSONObject jsonObject = new JSONObject(_postBodies.get(0));

		Assertions.assertEquals("CONTRACT", jsonObject.getString("contractId"));

		JSONObject projectJSONObject = jsonObject.getJSONObject("project");

		Assertions.assertFalse(projectJSONObject.has("contractId"));

		JSONArray projectContactsJSONArray = projectJSONObject.getJSONArray(
			"projectContacts");

		Assertions.assertTrue(projectContactsJSONArray.isEmpty());

		jsonObject = new JSONObject(_postBodies.get(1));

		Assertions.assertFalse(jsonObject.has("contractId"));

		jsonObject = new JSONObject(_postBodies.get(2));

		Assertions.assertEquals(
			"TOKEN_CONTRACT", jsonObject.getString("contractId"));

		projectJSONObject = jsonObject.getJSONObject("project");

		Assertions.assertFalse(projectJSONObject.has("contractId"));
	}

	@Test
	public void
			testPostSalesforceOpportunityOrThrowSendsTheTermTypeOfTheContract(
				CapturedOutput capturedOutput)
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			Map.of());

		ContractService contractService = Mockito.mock(ContractService.class);

		Mockito.when(
			contractService.fetchContractByExternalReferenceCode("MULTI_YEAR")
		).thenReturn(
			new Contract(
				new JSONObject(
				).put(
					"contractTerm", 13
				))
		);

		Mockito.when(
			contractService.fetchContractByExternalReferenceCode("NO_TERM")
		).thenReturn(
			new Contract(new JSONObject())
		);

		Mockito.when(
			contractService.fetchContractByExternalReferenceCode("SINGLE_YEAR")
		).thenReturn(
			new Contract(
				new JSONObject(
				).put(
					"contractTerm", 12
				))
		);

		ReflectionTestUtils.setField(
			salesforceService, "_contractService", contractService);

		for (String salesforceContractId :
				List.of("MISSING", "MULTI_YEAR", "NO_TERM", "SINGLE_YEAR")) {

			Order order = _createOpportunityOrder("CMP");

			order.setCustomFields(
				() -> Map.of(
					"order-metadata",
					StringBundler.concat(
						"{\"salesforceContractId\": \"", salesforceContractId,
						"\", \"salesforceProjectId\": \"PROJECT\"}")));

			salesforceService.postSalesforceOpportunityOrThrow(
				_createCountry(), LocalDate.of(2027, 10, 31), "Subscription",
				order, LocalDate.of(2026, 12, 3), new UserAccount());
		}

		salesforceService.postSalesforceOpportunity(
			_createCountry(), "Subscription",
			_createOpportunityOrder("AI_HUB_TOKEN"), new UserAccount());

		Assertions.assertEquals(5, _postBodies.size());

		_assertPostBodyContains("\"termType\":null", 0);
		_assertPostBodyContains("\"termType\":null", 1);
		_assertPostBodyContains("\"termType\":null", 2);
		_assertPostBodyContains("\"termType\":\"Single Year\"", 3);
		_assertPostBodyContains("\"termType\":\"Single Year\"", 4);

		String output = capturedOutput.getOut();

		Assertions.assertTrue(
			output.contains(
				"Unable to get the term of Salesforce contract MISSING"));
		Assertions.assertFalse(
			output.contains(
				"Unable to get the term of Salesforce contract MULTI_YEAR"));
		Assertions.assertTrue(
			output.contains(
				"Unable to get the term of Salesforce contract NO_TERM"));
	}

	@Test
	public void testPostSalesforceOpportunityReturnsNullWhenTheRequestFails()
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(502);

		Assertions.assertNull(
			salesforceService.postSalesforceOpportunity(
				_createCountry(), "Subscription",
				_createOpportunityOrder("AI_HUB_TOKEN"), new UserAccount()));
	}

	@Test
	public void testPostSalesforceOpportunitySendsTheCurrencyOfTheOrder()
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			Map.of());

		Order order = _createOpportunityOrder("SALESFORCE");

		order.setCurrencyCode(() -> "GBP");
		order.setCustomFields(
			() -> Map.of(
				"marketplaceOrderType", "overage", "order-metadata",
				"{\"salesforceProjectId\": \"PROJECT\"}"));

		salesforceService.postSalesforceOpportunity(
			_createCountry(), "Subscription", order, new UserAccount());

		JSONObject jsonObject = new JSONObject(_postBodies.get(0));

		Assertions.assertEquals(
			"GBP", jsonObject.getString("opportunityCurrency"));
	}

	private void _assertLineItem(
		String expectedEndDate, JSONObject jsonObject, int expectedQuantity) {

		Assertions.assertEquals(
			expectedEndDate, jsonObject.getString("endDate"));
		Assertions.assertEquals(
			"01tVO00000QiCQ2YAN", jsonObject.getString("productId"));
		Assertions.assertEquals(
			expectedQuantity, jsonObject.getInt("quantity"));
		Assertions.assertEquals(
			expectedEndDate.substring(0, 8) + "01",
			jsonObject.getString("startDate"));
	}

	private void _assertPostBodyContains(String expected, int index) {
		String postBody = _postBodies.get(index);

		Assertions.assertTrue(postBody.contains(expected), postBody);
	}

	private Country _createCountry() {
		Country country = new Country();

		country.setRegions(() -> new Region[0]);
		country.setTitle_i18n(() -> Map.of("en_US", "United States"));

		return country;
	}

	private Order _createOpportunityOrder(
		String orderTypeExternalReferenceCode) {

		Account account = new Account();

		account.setExternalReferenceCode(() -> "ACCOUNT");

		BillingAddress billingAddress = new BillingAddress();

		billingAddress.setCity(() -> String.valueOf(UUID.randomUUID()));
		billingAddress.setName(() -> String.valueOf(UUID.randomUUID()));
		billingAddress.setStreet1(() -> String.valueOf(UUID.randomUUID()));
		billingAddress.setZip(() -> String.valueOf(UUID.randomUUID()));

		Order order = new Order();

		order.setAccount(() -> account);
		order.setBillingAddress(() -> billingAddress);
		order.setCreateDate(
			() -> Date.from(Instant.parse("2026-12-02T15:00:00Z")));
		order.setCreatorEmailAddress(() -> "buyer@liferay.com");
		order.setCurrencyCode(() -> "USD");
		order.setCustomFields(
			() -> Map.of(
				"order-metadata", "{\"salesforceProjectId\": \"PROJECT\"}"));
		order.setId(() -> 55L);
		order.setOrderItems(
			() -> new OrderItem[] {_createOrderItem(1, "PROD-1")});
		order.setOrderTypeExternalReferenceCode(
			() -> orderTypeExternalReferenceCode);

		return order;
	}

	private OrderItem _createOrderItem(
		int quantity, String skuExternalReferenceCode) {

		OrderItem orderItem = new OrderItem();

		orderItem.setQuantity(() -> BigDecimal.valueOf(quantity));
		orderItem.setSkuExternalReferenceCode(() -> skuExternalReferenceCode);
		orderItem.setUnitPrice(() -> BigDecimal.TEN);

		return orderItem;
	}

	private SalesforceService _createSalesforceService(int statusCode) {
		SalesforceService salesforceService = new SalesforceService() {

			@Override
			protected String post(String authorization, String body, URI uri) {
				throw WebClientResponseException.create(
					statusCode, String.valueOf(UUID.randomUUID()),
					HttpHeaders.EMPTY, new byte[0], null);
			}

		};

		IdTokenCredentials idTokenCredentials = Mockito.mock(
			IdTokenCredentials.class);

		Mockito.when(
			idTokenCredentials.getAccessToken()
		).thenReturn(
			new AccessToken("token", null)
		);

		ReflectionTestUtils.setField(
			salesforceService, "_gcfBaseUrl", "https://gcf.liferay.com");
		ReflectionTestUtils.setField(
			salesforceService, "_idTokenCredentials", idTokenCredentials);

		return salesforceService;
	}

	private SalesforceService _createSalesforceService(
		Map<String, Deque<String>> responses) {

		Deque<String> queryJobIds = new ArrayDeque<>(List.of("750A", "750B"));

		SalesforceService salesforceService = new SalesforceService() {

			@Override
			protected String get(String authorization, URI uri) {
				Deque<String> deque = responses.get(uri.getPath());

				if (deque.size() > 1) {
					return deque.poll();
				}

				return deque.peek();
			}

			@Override
			protected String post(String authorization, String body, URI uri) {
				_postBodies.add(body);

				return "{\"id\": \"" + queryJobIds.poll() + "\"}";
			}

		};

		IdTokenCredentials idTokenCredentials = Mockito.mock(
			IdTokenCredentials.class);

		Mockito.when(
			idTokenCredentials.getAccessToken()
		).thenReturn(
			new AccessToken("token", null)
		);

		ReflectionTestUtils.setField(
			salesforceService, "_contractService",
			Mockito.mock(ContractService.class));
		ReflectionTestUtils.setField(
			salesforceService, "_gcfBaseUrl", "https://gcf.liferay.com");
		ReflectionTestUtils.setField(
			salesforceService, "_idTokenCredentials", idTokenCredentials);

		return salesforceService;
	}

	private void
			_testPostSalesforceOpportunityOrThrowCarriesTheStatusOfAFailedRequest(
				int statusCode)
		throws Exception {

		SalesforceService salesforceService = _createSalesforceService(
			statusCode);

		SalesforceOpportunityException salesforceOpportunityException =
			Assertions.assertThrows(
				SalesforceOpportunityException.class,
				() -> salesforceService.postSalesforceOpportunityOrThrow(
					_createCountry(), LocalDate.of(2027, 10, 31),
					"Subscription", _createOpportunityOrder("CMP"),
					LocalDate.of(2026, 12, 3), new UserAccount()));

		Assertions.assertEquals(
			statusCode, salesforceOpportunityException.getStatusCode());
	}

	private static final String _AUDIENCE =
		"https://us-west2-is-sales.cloudfunctions.net/marketplace-api";

	private static final String _SERVICE_ACCOUNT =
		"marketplace-portal@is-sales.iam.gserviceaccount.com";

	private final GoogleCredentials _googleCredentials = Mockito.mock(
		GoogleCredentials.class,
		Mockito.withSettings(
		).extraInterfaces(
			IdTokenProvider.class
		));
	private final List<String> _postBodies = new ArrayList<>();
	private SalesforceService _salesforceService;

}