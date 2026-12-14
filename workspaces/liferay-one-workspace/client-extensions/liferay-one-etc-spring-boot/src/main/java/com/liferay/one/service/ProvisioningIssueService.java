/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.one.jira.service.JiraIssueService;
import com.liferay.one.jira.util.JiraDocumentUtil;
import com.liferay.one.pubsub.Message;
import com.liferay.one.salesforce.model.SalesforceAccount;
import com.liferay.one.salesforce.model.SalesforceOpportunity;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;
import com.liferay.one.util.SupportRegionUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.StackTraceUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * @author Kyle Bischof
 */
@Component
public class ProvisioningIssueService {

	public void addErrorIssue(Message message, Exception exception) {
		_addErrorIssue(message, null, message.getPayload(), exception);
	}

	public void addErrorIssue(
		Message message, JSONObject recordJSONObject, Exception exception) {

		String opportunityId = null;

		JSONObject opportunityJSONObject = recordJSONObject.optJSONObject(
			"opportunity");

		if (opportunityJSONObject != null) {
			opportunityId = opportunityJSONObject.optString("Id");
		}

		_addErrorIssue(
			message, opportunityId, recordJSONObject.toString(), exception);
	}

	public void addOpportunityInvoicedIssue(
		Account account, SalesforceAccount salesforceAccount,
		SalesforceOpportunity salesforceOpportunity,
		List<SalesforceOpportunityLineItem> salesforceOpportunityLineItems,
		List<String> warningMessages) {

		try {
			JSONArray contentJSONArray = new JSONArray(
			).put(
				JiraDocumentUtil.createParagraph(
					"Opportunity Information", true)
			).put(
				JiraDocumentUtil.createParagraph(
					"Account Name: " + account.getName(), false)
			).put(
				JiraDocumentUtil.createParagraph(
					"Account ID: " + account.getExternalReferenceCode(), false)
			).put(
				JiraDocumentUtil.createParagraph(
					"Opportunity Type: " + salesforceOpportunity.getType(),
					false)
			).put(
				JiraDocumentUtil.createLinkParagraph(
					"One Liferay Account Link",
					StringBundler.concat(
						_portalURL, "/my-account/#/",
						account.getExternalReferenceCode(), "/account-details"))
			).put(
				JiraDocumentUtil.createLinkParagraph(
					"Salesforce Opportunity Link",
					"https://liferay.my.salesforce.com/" +
						salesforceOpportunity.getId())
			);

			if (!warningMessages.isEmpty()) {
				contentJSONArray.put(
					JiraDocumentUtil.createParagraph("Warnings", true));

				for (String warningMessage : warningMessages) {
					contentJSONArray.put(
						JiraDocumentUtil.createParagraph(
							"- " + warningMessage, false));
				}
			}

			contentJSONArray.put(
				JiraDocumentUtil.createParagraph(
					"Products Purchased in this Opportunity", true));

			for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
					salesforceOpportunityLineItems) {

				contentJSONArray.put(
					JiraDocumentUtil.createParagraph(
						StringBundler.concat(
							salesforceOpportunityLineItem.getProductName(),
							" (Quantity: ",
							salesforceOpportunityLineItem.getQuantity(), ")"),
						false));

				if (Validator.isNotNull(
						salesforceOpportunityLineItem.getProductType())) {

					contentJSONArray.put(
						JiraDocumentUtil.createParagraph(
							"Product Type: " +
								salesforceOpportunityLineItem.getProductType(),
							false));
				}

				contentJSONArray.put(
					JiraDocumentUtil.createParagraph(
						StringBundler.concat(
							"Date Range: ",
							salesforceOpportunityLineItem.
								getServiceDateInstant(),
							" - ",
							_getLastDayInstant(
								salesforceOpportunityLineItem.
									getEndDateInstant())),
						false)
				).put(
					JiraDocumentUtil.createHorizontalRule()
				);
			}

			Map<String, Object> customFields = new HashMap<>();

			if (Validator.isNotNull(salesforceAccount.getBillingCountry())) {
				customFields.put(
					_jiraIssueProvisioningFieldCountry,
					salesforceAccount.getBillingCountry());
			}

			if (Validator.isNotNull(
					salesforceOpportunity.getOwnerEmailAddress())) {

				customFields.put(
					_jiraIssueProvisioningFieldOwner,
					salesforceOpportunity.getOwnerEmailAddress());
			}

			customFields.put(
				_jiraIssueProvisioningFieldProvisioningComponent,
				new JSONObject(
				).put(
					"value", "Opportunity Invoiced"
				));
			customFields.put(
				_jiraIssueProvisioningFieldSupportRegion,
				new JSONObject(
				).put(
					"value",
					SupportRegionUtil.getSupportRegion(
						salesforceOpportunity.getSoldBy(),
						salesforceAccount.getBillingCountry())
				));

			_putJiraOrganizationCustomFields(customFields);

			StringBundler sb = new StringBundler(7);

			if (!warningMessages.isEmpty()) {
				sb.append("[Warning] ");
			}

			sb.append(salesforceOpportunity.getType());
			sb.append(": ");

			Set<String> productTypes = new LinkedHashSet<>();

			for (SalesforceOpportunityLineItem salesforceOpportunityLineItem :
					salesforceOpportunityLineItems) {

				if (Validator.isNull(
						salesforceOpportunityLineItem.getProductType())) {

					continue;
				}

				productTypes.add(
					salesforceOpportunityLineItem.getProductType());
			}

			if (!productTypes.isEmpty()) {
				sb.append(StringUtil.merge(productTypes, ", "));
				sb.append(" ");
			}

			sb.append("Subscription(s) for ");
			sb.append(account.getName());

			_jiraIssueService.addIssue(
				customFields,
				new JSONObject(
				).put(
					"content", contentJSONArray
				).put(
					"type", "doc"
				).put(
					"version", 1
				),
				_jiraIssueProvisioningId, _jiraProjectSupportHC, sb.toString());
		}
		catch (Exception exception) {
			_log.error(
				"Unable to add Jira issue for opportunity " +
					salesforceOpportunity.getId(),
				exception);
		}
	}

	public void addSubscriptionUpgradeEntitlementErrorIssue(
			Exception exception, long orderId, List<Long> orderItemIds,
			String projectExternalReferenceCode)
		throws Exception {

		String orderItemsMessage = "";

		if (!orderItemIds.isEmpty()) {
			orderItemsMessage = " of order items " + orderItemIds;
		}

		_addSubscriptionUpgradeErrorIssue(
			exception,
			StringBundler.concat(
				"Unable to generate the entitlements", orderItemsMessage,
				" of subscription upgrade order ", orderId, " for project ",
				projectExternalReferenceCode,
				". The order is Completed and the customer has no license. ",
				"Check that the SKU of each order item has an active ",
				"entitlement definition. The scheduled reconcile generates ",
				"the entitlements again for 7 days after the order was last ",
				"modified."),
			"Subscription Upgrade Entitlement Error for Order " + orderId);
	}

	public void addSubscriptionUpgradeOpportunityErrorIssue(
		Exception exception, long orderId,
		String projectExternalReferenceCode) {

		_tryAddSubscriptionUpgradeErrorIssue(
			exception,
			StringBundler.concat(
				"Unable to create the Salesforce opportunity of subscription ",
				"upgrade order ", orderId, " for project ",
				projectExternalReferenceCode,
				". Nothing sends the order again, and an opportunity may ",
				"already exist when the request reached Salesforce. Look in ",
				"Salesforce for an opportunity with the marketplace deal ID ",
				orderId, " before creating one by hand."),
			orderId,
			"Subscription Upgrade Opportunity Error for Order " + orderId);
	}

	public void addSubscriptionUpgradeOrderErrorIssue(
		Exception exception, long orderId,
		String projectExternalReferenceCode) {

		_tryAddSubscriptionUpgradeErrorIssue(
			exception,
			StringBundler.concat(
				"Unable to process subscription upgrade order ", orderId,
				" for project ", projectExternalReferenceCode,
				". The order is still Pending and has no Salesforce ",
				"opportunity. Nothing processes it again until the order is ",
				"updated."),
			orderId, "Subscription Upgrade Order Error for Order " + orderId);
	}

	public void addSubscriptionUpgradeOrderWithoutOpportunityIssue(
		long orderId, String projectExternalReferenceCode) {

		_tryAddSubscriptionUpgradeErrorIssue(
			null,
			StringBundler.concat(
				"Subscription upgrade order ", orderId, " for project ",
				projectExternalReferenceCode,
				" is Processing and has no Salesforce opportunity. Nothing ",
				"sends the order again, and an opportunity may already exist. ",
				"Look in Salesforce for an opportunity with the marketplace ",
				"deal ID ", orderId, " before creating one by hand. The order ",
				"refuses every new order of the same upgrade until it has an ",
				"opportunity or is canceled."),
			orderId,
			"Subscription Upgrade Order Without Opportunity for Order " +
				orderId);
	}

	public void addSubscriptionUpgradeTierChangeErrorIssue(
		Exception exception, long orderId,
		String projectExternalReferenceCode) {

		_tryAddSubscriptionUpgradeErrorIssue(
			exception,
			StringBundler.concat(
				"Unable to change the AI Hub tier for subscription upgrade ",
				"order ", orderId, " of project ", projectExternalReferenceCode,
				". The order is completed, but the AI Hub of the project ",
				"still has its old tier. Nothing tries again. Change the tier ",
				"in AI Hub by hand."),
			orderId,
			"Subscription Upgrade Tier Change Error for Order " + orderId);
	}

	private void _addErrorIssue(
		Message message, String opportunityId, String payload,
		Exception exception1) {

		try {
			JSONArray contentJSONArray = new JSONArray(
			).put(
				JiraDocumentUtil.createParagraph(
					"An unexpected auto provisioning error occurred.", true)
			).put(
				JiraDocumentUtil.createParagraph(
					"Topic: " + message.getTopic(), false)
			);

			if (Validator.isNotNull(opportunityId)) {
				contentJSONArray.put(
					JiraDocumentUtil.createParagraph(
						"Opportunity ID: " + opportunityId, false));
			}

			contentJSONArray.put(
				JiraDocumentUtil.createParagraph("Message:", false)
			).put(
				JiraDocumentUtil.createCodeBlock(payload)
			).put(
				JiraDocumentUtil.createParagraph("Error(s):", false)
			).put(
				JiraDocumentUtil.createCodeBlock(
					StackTraceUtil.getStackTrace(exception1))
			);

			String summary = "Auto-Provisioning Error";

			if (Validator.isNotNull(opportunityId)) {
				summary =
					"Auto-Provisioning Error for opportunity " + opportunityId;
			}

			_addProvisioningErrorIssue(contentJSONArray, summary);
		}
		catch (Exception exception2) {
			_log.error(
				"Unable to add Jira issue for the provisioning error",
				exception2);
		}
	}

	private void _addProvisioningErrorIssue(
			JSONArray contentJSONArray, String summary)
		throws Exception {

		Map<String, Object> customFields = HashMapBuilder.<String, Object>put(
			"labels",
			new JSONArray(
			).put(
				"auto-generated"
			).put(
				"provisioning-error"
			)
		).build();

		_putJiraOrganizationCustomFields(customFields);

		_jiraIssueService.addIssue(
			customFields,
			new JSONObject(
			).put(
				"content", contentJSONArray
			).put(
				"type", "doc"
			).put(
				"version", 1
			),
			_jiraIssueProvisioningId, _jiraProjectSupportHC, summary);
	}

	private void _addSubscriptionUpgradeErrorIssue(
			Exception exception, String message, String summary)
		throws Exception {

		JSONArray contentJSONArray = new JSONArray(
		).put(
			JiraDocumentUtil.createParagraph(message, true)
		);

		if (exception != null) {
			contentJSONArray.put(
				JiraDocumentUtil.createParagraph("Error(s):", false)
			).put(
				JiraDocumentUtil.createCodeBlock(
					StackTraceUtil.getStackTrace(exception))
			);
		}

		_addProvisioningErrorIssue(contentJSONArray, summary);
	}

	private Instant _getLastDayInstant(Instant endDateInstant) {
		if (endDateInstant == null) {
			return null;
		}

		return endDateInstant.minus(1, ChronoUnit.DAYS);
	}

	private void _putJiraOrganizationCustomFields(
		Map<String, Object> customFields) {

		customFields.put(
			_jiraIssueProvisioningFieldOffering,
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"id",
					_jiraWorkspaceId + ":" + _jiraIssueProvisioningOfferingId
				)
			));
		customFields.put(
			_jiraIssueProvisioningFieldOrganization,
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"id",
					_jiraWorkspaceId + ":" + _jiraOrganizationProvisioningId
				)
			));
		customFields.put(
			_jiraIssueSupportHCFieldRequestType, _jiraRequestProvisioningId);
	}

	private void _tryAddSubscriptionUpgradeErrorIssue(
		Exception exception1, String message, long orderId, String summary) {

		try {
			_addSubscriptionUpgradeErrorIssue(exception1, message, summary);
		}
		catch (Exception exception2) {
			_log.error(
				"Unable to add the Jira issue for subscription upgrade order " +
					orderId,
				exception2);
		}
	}

	private static final Log _log = LogFactory.getLog(
		ProvisioningIssueService.class);

	@Value("${liferay.one.jira.issue.provisioning.field.country}")
	private String _jiraIssueProvisioningFieldCountry;

	@Value("${liferay.one.jira.issue.provisioning.field.offering}")
	private String _jiraIssueProvisioningFieldOffering;

	@Value("${liferay.one.jira.issue.provisioning.field.organization}")
	private String _jiraIssueProvisioningFieldOrganization;

	@Value("${liferay.one.jira.issue.provisioning.field.owner}")
	private String _jiraIssueProvisioningFieldOwner;

	@Value(
		"${liferay.one.jira.issue.provisioning.field.provisioning.component}"
	)
	private String _jiraIssueProvisioningFieldProvisioningComponent;

	@Value("${liferay.one.jira.issue.provisioning.field.support.region}")
	private String _jiraIssueProvisioningFieldSupportRegion;

	@Value("${liferay.one.jira.issue.provisioning.id}")
	private String _jiraIssueProvisioningId;

	@Value("${liferay.one.jira.issue.provisioning.offering.id}")
	private String _jiraIssueProvisioningOfferingId;

	@Autowired
	private JiraIssueService _jiraIssueService;

	@Value("${liferay.one.jira.issue.support.hc.field.request.type}")
	private String _jiraIssueSupportHCFieldRequestType;

	@Value("${liferay.one.jira.organization.provisioning.id}")
	private String _jiraOrganizationProvisioningId;

	@Value("${liferay.one.jira.project.support.hc}")
	private String _jiraProjectSupportHC;

	@Value("${liferay.one.jira.request.provisioning.id}")
	private String _jiraRequestProvisioningId;

	@Value("${liferay.one.jira.workspace.id}")
	private String _jiraWorkspaceId;

	@Value("${liferay.one.portal.url}")
	private String _portalURL;

}