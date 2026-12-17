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

import com.liferay.client.extension.util.spring.boot3.service.BaseService;
import com.liferay.headless.admin.address.client.dto.v1_0.Country;
import com.liferay.headless.admin.address.client.dto.v1_0.Region;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.BillingAddress;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.Order;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.OpportunityConstants;
import com.liferay.one.exception.SalesforceOpportunityException;
import com.liferay.one.model.Contract;
import com.liferay.one.salesforce.model.SalesforceQuery;
import com.liferay.one.salesforce.util.SalesforceCSVUtil;
import com.liferay.one.util.CommerceOrderItemUtil;
import com.liferay.one.util.CommerceOrderUtil;
import com.liferay.one.util.OverageOrderUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.Validator;

import java.math.BigDecimal;

import java.net.URI;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Keven Leone
 */
@Component
public class SalesforceService extends BaseService {

	/**
	 * Returns the records of each query job, in the order of the query job IDs,
	 * or <code>null</code> when a query job is not complete.
	 */
	public List<List<JSONObject>> getRecordsLists(List<String> queryJobIds)
		throws Exception {

		String authorization = _getAuthorization();

		for (String queryJobId : queryJobIds) {
			JSONObject jsonObject = new JSONObject(
				get(authorization, _getURI("/v1/jobs/query/" + queryJobId)));

			String state = jsonObject.optString("state");

			if (Objects.equals(state, "Aborted") ||
				Objects.equals(state, "Failed")) {

				throw new Exception(
					StringBundler.concat(
						"Salesforce query job ", queryJobId, " ended in state ",
						state));
			}

			if (!Objects.equals(state, "JobComplete")) {
				return null;
			}
		}

		List<List<JSONObject>> recordsLists = new ArrayList<>();

		for (String queryJobId : queryJobIds) {
			recordsLists.add(
				SalesforceCSVUtil.toJSONObjects(
					get(
						authorization,
						_getURI("/v1/jobs/query/" + queryJobId + "/results"))));
		}

		return recordsLists;
	}

	/**
	 * Creates a query job on the Salesforce gateway for each query and returns
	 * the IDs of the query jobs, in the order of the queries. Salesforce runs
	 * the query jobs at the same time.
	 */
	public List<String> postQueryJobs(List<SalesforceQuery> salesforceQueries)
		throws Exception {

		List<String> queryJobIds = new ArrayList<>();

		String authorization = _getAuthorization();

		for (SalesforceQuery salesforceQuery : salesforceQueries) {
			JSONObject jsonObject = new JSONObject(
				post(
					authorization,
					salesforceQuery.toJSONObject(
					).toString(),
					_getURI("/v1/jobs/query")));

			queryJobIds.add(jsonObject.getString("id"));
		}

		return queryJobIds;
	}

	public JSONObject postSalesforceOpportunity(
			Country country, String licenseType, Order order,
			UserAccount userAccount)
		throws Exception {

		try {
			return postSalesforceOpportunityOrThrow(
				country, null, licenseType, order, null, userAccount);
		}
		catch (SalesforceOpportunityException salesforceOpportunityException) {
			if (_log.isDebugEnabled()) {
				_log.debug(salesforceOpportunityException);
			}

			return null;
		}
	}

	public JSONObject postSalesforceOpportunityOrThrow(
			Country country, LocalDate endLocalDate, String licenseType,
			Order order, LocalDate startLocalDate, UserAccount userAccount)
		throws Exception {

		JSONObject salesforceOpportunityJSONObject =
			_getSalesforceOpportunityJSONObject(
				country, endLocalDate, licenseType, order, startLocalDate,
				userAccount);

		try {
			String response = post(
				_getAuthorization(), salesforceOpportunityJSONObject.toString(),
				UriComponentsBuilder.fromUriString(
					_gcfBaseUrl
				).path(
					"/marketplace-api/v1/opportunities"
				).build(
				).toUri());

			if (_log.isInfoEnabled()) {
				_log.info(
					"Created Salesforce opportunity " +
						salesforceOpportunityJSONObject);
			}

			return new JSONObject(response);
		}
		catch (WebClientResponseException webClientResponseException) {
			_log.error(
				StringBundler.concat(
					"Unable to create Salesforce opportunity ",
					salesforceOpportunityJSONObject, ":\n",
					webClientResponseException.getResponseBodyAsString()));

			HttpStatusCode statusCode =
				webClientResponseException.getStatusCode();

			throw new SalesforceOpportunityException(
				"Unable to create a Salesforce opportunity for order " +
					order.getId(),
				statusCode.value(), webClientResponseException);
		}
	}

	protected JSONArray getLineItemsJSONArray(
		LocalDate endLocalDate, String licenseType, Order order,
		LocalDate startLocalDate) {

		JSONArray jsonArray = new JSONArray();

		String orderType = "New";

		if ((endLocalDate != null) && (startLocalDate != null) &&
			Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "AI_HUB")) {

			orderType =
				OpportunityConstants.LINE_ITEM_ORDER_TYPE_RENEWAL_UPGRADE;
		}

		BigDecimal credit = BigDecimal.ZERO;
		String currentSkuExternalReferenceCode = null;

		if (Objects.equals(
				orderType,
				OpportunityConstants.LINE_ITEM_ORDER_TYPE_RENEWAL_UPGRADE)) {

			JSONObject orderMetadataJSONObject =
				CommerceOrderUtil.getOrderMetadataJSONObject(order);

			currentSkuExternalReferenceCode = orderMetadataJSONObject.optString(
				"subscriptionUpgradeCurrentSkuExternalReferenceCode");

			if (Validator.isNotNull(currentSkuExternalReferenceCode)) {
				credit = orderMetadataJSONObject.optBigDecimal(
					"subscriptionUpgradeCredit", BigDecimal.ZERO);
			}
		}

		for (OrderItem orderItem : order.getOrderItems()) {
			JSONObject jsonObject = new JSONObject();

			if (OverageOrderUtil.isOverageOrder(order)) {
				Instant endDateInstant =
					CommerceOrderItemUtil.getEndDateInstant(orderItem);

				if (endDateInstant != null) {
					jsonObject.put(
						"endDate",
						_format(
							Date.from(
								endDateInstant.minus(1, ChronoUnit.DAYS))));
				}

				Instant startDateInstant =
					CommerceOrderItemUtil.getStartDateInstant(orderItem);

				if (startDateInstant != null) {
					jsonObject.put(
						"startDate", _format(Date.from(startDateInstant)));
				}
			}
			else if ((endLocalDate != null) && (startLocalDate != null)) {
				jsonObject.put(
					"endDate",
					endLocalDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
				).put(
					"startDate",
					startLocalDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
				);
			}
			else if (!Objects.equals(
						order.getOrderTypeExternalReferenceCode(),
						"AI_HUB_TOKEN")) {

				jsonObject.put(
					"endDate",
					_format(
						CommerceOrderUtil.getOrderPurchaseEndDate(
							licenseType,
							CommerceOrderUtil.getSkuOptionValue(
								"license-usage-type", orderItem.getOptions())))
				).put(
					"startDate", _format(order.getCreateDate())
				);
			}

			BigDecimal unitPrice = orderItem.getUnitPrice();

			if (credit.signum() != 0) {
				unitPrice = unitPrice.subtract(credit);
			}

			jsonArray.put(
				jsonObject.put(
					"orderType", orderType
				).put(
					"productId", orderItem.getSkuExternalReferenceCode()
				).put(
					"quantity", orderItem.getQuantity()
				).put(
					"unitPrice", unitPrice
				));
		}

		if (Validator.isNull(currentSkuExternalReferenceCode)) {
			return jsonArray;
		}

		return jsonArray.put(
			new JSONObject(
			).put(
				"endDate", endLocalDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
			).put(
				"orderType", orderType
			).put(
				"productId", currentSkuExternalReferenceCode
			).put(
				"quantity", BigDecimal.ONE.negate()
			).put(
				"startDate",
				startLocalDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
			).put(
				"unitPrice", credit.negate()
			));
	}

	protected JSONObject getProjectJSONObject(
		Order order, boolean subscriptionUpgrade, UserAccount userAccount) {

		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		JSONObject projectJSONObject = new JSONObject(
		).put(
			"projectContacts", new JSONArray()
		).put(
			"projectId",
			orderMetadataJSONObject.getString("salesforceProjectId")
		);

		if (subscriptionUpgrade) {
			return projectJSONObject;
		}

		if (Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "AI_HUB")) {

			JSONObject aiHubFormJSONObject =
				orderMetadataJSONObject.getJSONObject("aiHubForm");

			return projectJSONObject.put(
				"aiHubAccountName",
				aiHubFormJSONObject.optString("aiHubAccountName")
			).put(
				"aiHubRegion", aiHubFormJSONObject.optString("aiHubRegion")
			).put(
				"projectContacts",
				new JSONArray(
				).put(
					_getPrimaryContactJSONObject(
						order, userAccount
					).put(
						"role", "AI Hub Administrator"
					)
				)
			);
		}

		if (Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "AI_HUB_TOKEN")) {

			return projectJSONObject;
		}

		JSONObject provisioningFormJSONObject =
			orderMetadataJSONObject.optJSONObject("provisioningForm");

		if (provisioningFormJSONObject == null) {
			return projectJSONObject;
		}

		return projectJSONObject.put(
			"allowedEmailDomains",
			provisioningFormJSONObject.optString("allowedEmailDomains")
		).put(
			"dataCenterLocation",
			provisioningFormJSONObject.optString("dataCenterLocation")
		).put(
			"friendlyWorkspaceURL",
			provisioningFormJSONObject.optString("friendlyWorkspaceURL")
		).put(
			"projectContacts",
			new JSONArray(
			).put(
				_getPrimaryContactJSONObject(
					order, userAccount
				).put(
					"role", "LDP Administrator"
				)
			)
		).put(
			"securityContactEmailAddress", order.getCreatorEmailAddress()
		).put(
			"workspaceName",
			provisioningFormJSONObject.optString("workspaceName")
		);
	}

	private String _format(Date date) {
		if (date == null) {
			return null;
		}

		return date.toInstant(
		).atZone(
			ZoneOffset.UTC
		).toLocalDate(
		).format(
			DateTimeFormatter.ISO_LOCAL_DATE
		);
	}

	private String _getAccountId(Order order) {
		Account account = order.getAccount();

		return account.getExternalReferenceCode();
	}

	private String _getAuthorization() throws Exception {
		IdTokenCredentials idTokenCredentials = _getIdTokenCredentials();

		idTokenCredentials.refreshIfExpired();

		AccessToken accessToken = idTokenCredentials.getAccessToken();

		if (accessToken == null) {
			throw new Exception(
				"Unable to get access token for audience " + _gcfAudience);
		}

		return "Bearer " + accessToken.getTokenValue();
	}

	private JSONObject _getBillingAddressJSONObject(
		Country country, Order order) {

		BillingAddress billingAddress = order.getBillingAddress();

		return new JSONObject(
		).put(
			"addressName", billingAddress.getName()
		).put(
			"city", billingAddress.getCity()
		).put(
			"country",
			CommerceOrderUtil.getDefaultLocale(country.getTitle_i18n())
		).put(
			"postalCode", billingAddress.getZip()
		).put(
			"state", _getState(country, order)
		).put(
			"street",
			billingAddress.getStreet1() + " " + billingAddress.getStreet2()
		);
	}

	private String _getContractId(Order order) {
		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		String salesforceContractId = orderMetadataJSONObject.optString(
			"salesforceContractId");

		if (Validator.isNull(salesforceContractId)) {
			return null;
		}

		return salesforceContractId;
	}

	private GoogleCredentials _getGoogleCredentials() throws Exception {
		GoogleCredentials googleCredentials = _googleCredentials;

		if (googleCredentials == null) {
			googleCredentials = GoogleCredentials.getApplicationDefault();

			_googleCredentials = googleCredentials;
		}

		return googleCredentials;
	}

	private IdTokenCredentials _getIdTokenCredentials() throws Exception {
		IdTokenCredentials idTokenCredentials = _idTokenCredentials;

		if (idTokenCredentials == null) {
			idTokenCredentials = IdTokenCredentials.newBuilder(
			).setIdTokenProvider(
				_getIdTokenProvider()
			).setTargetAudience(
				_gcfAudience
			).build();

			_idTokenCredentials = idTokenCredentials;
		}

		return idTokenCredentials;
	}

	private IdTokenProvider _getIdTokenProvider() throws Exception {
		if (Validator.isNotNull(_gcfServiceAccount)) {
			return ImpersonatedCredentials.create(
				_getGoogleCredentials(), _gcfServiceAccount, null, _scopes,
				3600);
		}

		return (IdTokenProvider)_getGoogleCredentials();
	}

	private String _getPaymentMethodType(
		Order order, boolean subscriptionUpgrade) {

		if (subscriptionUpgrade || OverageOrderUtil.isOverageOrder(order) ||
			Objects.equals(order.getPaymentMethod(), "money-order")) {

			return "Offline";
		}

		return "Online";
	}

	private String _getPrimaryContactEmailAddress(Order order) {
		JSONObject orderMetadataJSONObject =
			CommerceOrderUtil.getOrderMetadataJSONObject(order);

		if (Objects.equals(
				order.getOrderTypeExternalReferenceCode(), "AI_HUB")) {

			JSONObject aiHubFormJSONObject =
				orderMetadataJSONObject.optJSONObject(
					"aiHubForm", new JSONObject());

			return aiHubFormJSONObject.optString(
				"administratorEmailAddress", order.getCreatorEmailAddress());
		}

		JSONObject provisioningFormJSONObject =
			orderMetadataJSONObject.optJSONObject(
				"provisioningForm", new JSONObject());

		return provisioningFormJSONObject.optString(
			"ownerEmailAddress", order.getCreatorEmailAddress());
	}

	private JSONObject _getPrimaryContactJSONObject(
		Order order, UserAccount userAccount) {

		return new JSONObject(
		).put(
			"email", _getPrimaryContactEmailAddress(order)
		).put(
			"firstName", userAccount.getGivenName()
		).put(
			"lastName", userAccount.getFamilyName()
		).put(
			"role", "Opportunity Owner"
		);
	}

	private JSONObject _getSalesforceOpportunityJSONObject(
			Country country, LocalDate endLocalDate, String licenseType,
			Order order, LocalDate startLocalDate, UserAccount userAccount)
		throws Exception {

		boolean subscriptionUpgrade = false;

		if ((endLocalDate != null) && (startLocalDate != null)) {
			subscriptionUpgrade = true;
		}

		String salesforceContractId = _getContractId(order);

		return new JSONObject(
		).put(
			"accountId", _getAccountId(order)
		).put(
			"billingAddress", _getBillingAddressJSONObject(country, order)
		).put(
			"closeDate", _format(order.getCreateDate())
		).put(
			"contractId", salesforceContractId
		).put(
			"lineItems",
			getLineItemsJSONArray(
				endLocalDate, licenseType, order, startLocalDate)
		).put(
			"marketplaceDealId", order.getId()
		).put(
			"opportunityCurrency", order.getCurrencyCode()
		).put(
			"opportunityOwner", "Marketplace Integration"
		).put(
			"paymentMethodType",
			_getPaymentMethodType(order, subscriptionUpgrade)
		).put(
			"primaryContact", _getPrimaryContactJSONObject(order, userAccount)
		).put(
			"project",
			getProjectJSONObject(order, subscriptionUpgrade, userAccount)
		).put(
			"termType", _getTermType(salesforceContractId)
		).put(
			"typeOfBusiness", "Existing Business"
		);
	}

	private String _getState(Country country, Order order) {
		BillingAddress billingAddress = order.getBillingAddress();

		for (Region region : country.getRegions()) {
			if (Objects.equals(
					billingAddress.getRegionISOCode(),
					region.getRegionCode())) {

				return CommerceOrderUtil.getDefaultLocale(
					region.getTitle_i18n());
			}
		}

		return null;
	}

	private Object _getTermType(String salesforceContractId) throws Exception {
		if (salesforceContractId == null) {
			return OpportunityConstants.TERM_TYPE_SINGLE_YEAR;
		}

		Contract contract =
			_contractService.fetchContractByExternalReferenceCode(
				salesforceContractId);

		if ((contract == null) || (contract.getContractTerm() <= 0)) {
			if (_log.isWarnEnabled()) {
				_log.warn(
					"Unable to get the term of Salesforce contract " +
						salesforceContractId);
			}

			return JSONObject.NULL;
		}

		if (contract.getContractTerm() > 12) {
			return JSONObject.NULL;
		}

		return OpportunityConstants.TERM_TYPE_SINGLE_YEAR;
	}

	private URI _getURI(String path) {
		return UriComponentsBuilder.fromUriString(
			_gcfBaseUrl
		).path(
			"/marketplace-api" + path
		).build(
		).toUri();
	}

	private static final Log _log = LogFactory.getLog(SalesforceService.class);

	private static final List<String> _scopes = Collections.singletonList(
		"https://www.googleapis.com/auth/cloud-platform");

	@Autowired
	@Lazy
	private ContractService _contractService;

	@Value("${liferay.one.salesforce.gcf.audience}")
	private String _gcfAudience;

	@Value("${liferay.one.salesforce.gcf.base.url}")
	private String _gcfBaseUrl;

	@Value("${liferay.one.salesforce.gcf.service.account:}")
	private String _gcfServiceAccount;

	private volatile GoogleCredentials _googleCredentials;
	private volatile IdTokenCredentials _idTokenCredentials;

}