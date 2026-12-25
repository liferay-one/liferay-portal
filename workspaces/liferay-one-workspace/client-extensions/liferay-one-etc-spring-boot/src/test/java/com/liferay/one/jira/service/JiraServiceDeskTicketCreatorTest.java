/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.jira.constants.AccountConstants;
import com.liferay.one.jira.model.JiraAssetObject;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Project;
import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.model.TicketRequest;
import com.liferay.one.service.DryRunTicketCreator;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.TicketWizardOptionsService;
import com.liferay.one.service.UserAccountService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-JIRASERVICEDESKTICKETCREATOR] JiraServiceDeskTicketCreator")
public class JiraServiceDeskTicketCreatorTest {

	@BeforeEach
	public void setUp() throws Exception {
		_set("_accountAssetService", _accountAssetService);
		_set("_entitlementService", _entitlementService);
		_set("_environmentService", _environmentService);
		_set("_fieldComponent", "customfield_2");
		_set("_fieldEnvironment", "customfield_3");
		_set("_fieldOffering", "customfield_4");
		_set("_fieldOrganization", "customfield_5");
		_set("_fieldSystemStatus", "customfield_7");
		_set("_fieldVersion", "customfield_8");
		_set("_jiraCustomerService", _jiraCustomerService);
		_set("_jiraServiceDeskService", _jiraServiceDeskService);
		_set("_label", "wizard-test");
		_set("_projectService", _projectService);
		_set("_requestTypeId", "type-1");
		_set("_serviceDeskId", "desk-1");
		_set(
			"_systemEnvironmentByType",
			"production=Production, non-production=Non Production");
		_set("_ticketWizardOptionsService", _ticketWizardOptionsService);
		_set("_userAccountService", _userAccountService);
		_set("_workspaceId", "ws-1");

		_setActiveSubscription(false, true);
		_setEntitlements("Cloud Native", "Cloud Native Production");
		_setProject(_ACCOUNT_ERC);

		Mockito.when(
			_environmentService.fetchEnvironmentByExternalReferenceCode("ENV-1")
		).thenReturn(
			_environment
		);

		Mockito.when(
			_environment.getType()
		).thenReturn(
			"production"
		);

		Mockito.when(
			_ticketWizardOptionsService.getTicketOptions()
		).thenReturn(
			new TicketOptions(
				List.of(
					new TicketOfferingOption(
						List.of(new TicketOption("content", "Content")),
						"cloud-native", "Cloud Native", true),
					new TicketOfferingOption(List.of(), "saas", "SaaS", false)),
				List.of(new TicketOption("unstable", "Unstable")))
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setEmailAddress("user@example.com");

		Mockito.when(
			_userAccountService.getMyUserAccount(_jwt)
		).thenReturn(
			userAccount
		);

		Mockito.when(
			_jiraCustomerService.getJiraAccountId("user@example.com")
		).thenReturn(
			"account-1"
		);

		Mockito.when(
			_jiraServiceDeskService.createRequest(
				Mockito.eq("account-1"), Mockito.any(), Mockito.eq("type-1"),
				Mockito.eq("desk-1"))
		).thenReturn(
			"SUP-7"
		);
	}

	@Test
	public void testCreateTicketAnswersAWarningWhenTheCommentIsNotAdded() {
		Mockito.doThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		).when(
			_jiraServiceDeskService
		).addInternalComment(
			Mockito.anyString(), Mockito.anyString()
		);

		JSONObject jsonObject = _createTicketRequestJSONObject();

		jsonObject.put("answerRejected", true);

		TicketCreated ticketCreated = _createTicket(jsonObject);

		Assertions.assertEquals("SUP-7", ticketCreated.getTicketId());
		Assertions.assertEquals(
			List.of("JIRA_COMMENT_NOT_ADDED"), ticketCreated.getWarnings());
	}

	@Test
	public void testCreateTicketAnswersAWarningWhenTheFieldsAreNotSet() {
		Mockito.doThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		).when(
			_jiraServiceDeskService
		).updateIssue(
			Mockito.any(), Mockito.eq("SUP-7")
		);

		TicketCreated ticketCreated = _createTicket();

		Assertions.assertEquals("SUP-7", ticketCreated.getTicketId());
		Assertions.assertEquals(
			List.of("JIRA_FIELDS_NOT_SET"), ticketCreated.getWarnings());

		Assertions.assertEquals(
			List.of(_getMissingFieldsLine("Label, Component, Version")),
			_captureCommentLines());
	}

	@Test
	public void testCreateTicketAnswersTheKeyOfTheNewRequest() {
		TicketCreated ticketCreated = _createTicket();

		Assertions.assertEquals("Printer fails", ticketCreated.getSummary());
		Assertions.assertEquals("SUP-7", ticketCreated.getTicketId());

		List<String> warnings = ticketCreated.getWarnings();

		Assertions.assertTrue(warnings.isEmpty());

		InOrder inOrder = Mockito.inOrder(_jiraServiceDeskService);

		inOrder.verify(
			_jiraServiceDeskService
		).createRequest(
			Mockito.eq("account-1"), Mockito.any(), Mockito.eq("type-1"),
			Mockito.eq("desk-1")
		);

		inOrder.verify(
			_jiraServiceDeskService, Mockito.times(2)
		).updateIssue(
			Mockito.any(), Mockito.eq("SUP-7")
		);

		Mockito.verify(
			_jiraServiceDeskService, Mockito.never()
		).addInternalComment(
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testCreateTicketFailsWhenTheCustomerJiraUserIsMissing() {
		Mockito.when(
			_jiraCustomerService.getJiraAccountId("user@example.com")
		).thenThrow(
			new ResponseStatusException(
				HttpStatus.BAD_REQUEST, "JIRA_REPORTER_ERROR")
		);

		_assertStatus(
			this::_createTicket, HttpStatus.BAD_REQUEST, "JIRA_REPORTER_ERROR");

		Mockito.verifyNoInteractions(_jiraServiceDeskService);
	}

	@Test
	public void testCreateTicketFailsWhenTheProjectAssetsObjectIsNull() {
		Mockito.when(
			_accountAssetService.fetchAccountJiraAssetObjectByExternalKey(
				_PROJECT_ERC)
		).thenReturn(
			null
		);

		_assertStatus(
			this::_createTicket, HttpStatus.INTERNAL_SERVER_ERROR,
			"JIRA_ORGANIZATION_ERROR");

		Mockito.verifyNoInteractions(
			_jiraCustomerService, _jiraServiceDeskService);
	}

	@Test
	public void testCreateTicketFailsWhenTheRequestIsNotCreated() {
		Mockito.when(
			_jiraServiceDeskService.createRequest(
				Mockito.eq("account-1"), Mockito.any(), Mockito.eq("type-1"),
				Mockito.eq("desk-1"))
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		JSONObject jsonObject = _createTicketRequestJSONObject();

		jsonObject.put("answerRejected", true);

		_assertStatus(
			() -> _createTicket(jsonObject), HttpStatus.BAD_GATEWAY,
			"JIRA_UNAVAILABLE");

		Mockito.verify(
			_jiraServiceDeskService, Mockito.never()
		).updateIssue(
			Mockito.any(), Mockito.anyString()
		);

		Mockito.verify(
			_jiraServiceDeskService, Mockito.never()
		).addInternalComment(
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testCreateTicketFailsWhenTheServiceDeskIsNotSet() {
		_set("_serviceDeskId", "");

		_assertStatus(
			this::_createTicket, HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");

		Mockito.verifyNoInteractions(
			_jiraCustomerService, _jiraServiceDeskService);

		_set("_requestTypeId", "");
		_set("_serviceDeskId", "desk-1");

		_assertStatus(
			this::_createTicket, HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
	}

	@Test
	public void testCreateTicketFailsWhenTheUserCannotBeRead()
		throws Exception {

		Mockito.when(
			_userAccountService.getMyUserAccount(_jwt)
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		_assertStatus(
			this::_createTicket, HttpStatus.INTERNAL_SERVER_ERROR,
			"UNEXPECTED_ERROR");

		Mockito.verifyNoInteractions(
			_jiraCustomerService, _jiraServiceDeskService);
	}

	@Test
	public void testCreateTicketKeepsTheLabelWhenTheOtherFieldsAreRefused() {
		_refuseTheUpdateOf("fields");

		TicketCreated ticketCreated = _createTicket();

		Assertions.assertEquals(
			List.of("JIRA_FIELDS_NOT_SET"), ticketCreated.getWarnings());

		List<JSONObject> bodyJSONObjects = _captureUpdateBodies();

		JSONObject labelBodyJSONObject = bodyJSONObjects.get(0);

		Assertions.assertTrue(labelBodyJSONObject.has("update"));

		Assertions.assertEquals(
			List.of(_getMissingFieldsLine("Component, Version")),
			_captureCommentLines());
	}

	@Test
	public void testCreateTicketLeavesOutAFieldWithoutAnIdAndListsIt() {
		_set("_fieldComponent", "");
		_set("_fieldOffering", "");
		_set("_fieldVersion", "");
		_set("_label", "");

		_createTicket();

		Assertions.assertFalse(
			_captureRequestFieldValues().has("customfield_4"));

		Mockito.verify(
			_jiraServiceDeskService, Mockito.never()
		).updateIssue(
			Mockito.any(), Mockito.anyString()
		);

		Assertions.assertEquals(
			List.of(_getMissingFieldsLine("Offering, Component, Version")),
			_captureCommentLines());
	}

	@Test
	public void testCreateTicketListsALabelThatIsRefusedAndSetsTheOtherFields() {
		_refuseTheUpdateOf("update");

		TicketCreated ticketCreated = _createTicket();

		Assertions.assertEquals(
			List.of("JIRA_FIELDS_NOT_SET"), ticketCreated.getWarnings());

		List<JSONObject> bodyJSONObjects = _captureUpdateBodies();

		JSONObject fieldsBodyJSONObject = bodyJSONObjects.get(1);

		Assertions.assertTrue(fieldsBodyJSONObject.has("fields"));

		Assertions.assertEquals(
			List.of(_getMissingFieldsLine("Label")), _captureCommentLines());
	}

	@Test
	public void testCreateTicketListsAnEnvironmentTypeWithoutAValue() {
		_set("_systemEnvironmentByType", "non-production=Non Production");

		_createTicket();

		Assertions.assertFalse(
			_captureRequestFieldValues().has("customfield_3"));
		Assertions.assertEquals(
			List.of(_getMissingFieldsLine("System Environment")),
			_captureCommentLines());
	}

	@Test
	public void testCreateTicketListsAnOfferingThatHasMoreThanOnePlan() {
		_setEntitlements(
			"Liferay SaaS", "Liferay SaaS - Business", "Liferay SaaS - Pro");

		_assertNoOffering("saas");
	}

	@Test
	public void testCreateTicketListsAnOfferingThatIsNotAmongSeveral() {
		_setEntitlements("Developer Tools", "Liferay Self-Hosted");

		_assertNoOffering("saas");
	}

	@Test
	public void testCreateTicketListsAnOfferingWithoutAnEntitlement() {
		_setEntitlements(
			"Active Subscription", "Cloud Native Production", "SaaS (Legacy)");

		_assertNoOffering("saas");
	}

	@Test
	public void testCreateTicketPicksTheEntitlementThatContainsTheOffering() {
		_setEntitlements(
			"Active Subscription", "Liferay SaaS", "Liferay Self-Hosted");

		_assertOffering("302", "saas");
	}

	@Test
	public void testCreateTicketPicksTheOnlyOfferingOfTheProject() {
		_setEntitlements("Active Subscription", "Liferay PaaS");

		_assertOffering("302", "saas");
	}

	@Test
	public void testCreateTicketPicksTheSaaSPlanOverItsProduct() {
		_setEntitlements(
			"Liferay SaaS", "Liferay SaaS - Enterprise",
			"Liferay SaaS - Enterprise Plan");

		_assertOffering("302", "saas");
	}

	@Test
	public void testCreateTicketPutsTheDecisionsOfTheCustomerInAComment() {
		JSONObject jsonObject = _createTicketRequestJSONObject();

		jsonObject.put(
			"answerRejected", true
		).put(
			"confirmedIssueKey", "LPD-123"
		).put(
			"dismissedIssueKey", "LPD-456"
		);

		_createTicket(jsonObject);

		Assertions.assertEquals(
			List.of(
				"The customer rejected the answer of AI.",
				"Known issue that the customer confirmed: LPD-123",
				"Known issue that the customer dismissed: LPD-456"),
			_captureCommentLines());
	}

	@Test
	public void testCreateTicketSendsTheRoutingFieldsInTheCreateCall() {
		_createTicket();

		JSONObject requestFieldValuesJSONObject = _captureRequestFieldValues();

		Assertions.assertEquals(
			"Printer fails", requestFieldValuesJSONObject.getString("summary"));

		JSONObject descriptionJSONObject =
			requestFieldValuesJSONObject.getJSONObject("description");

		Assertions.assertEquals("doc", descriptionJSONObject.getString("type"));

		Assertions.assertFalse(
			requestFieldValuesJSONObject.has("customfield_2"));
		Assertions.assertEquals(
			"Production",
			_getSelectValue("customfield_3", requestFieldValuesJSONObject));
		Assertions.assertEquals(
			"ws-1:301",
			_getAssetObjectId("customfield_4", requestFieldValuesJSONObject));
		Assertions.assertEquals(
			"ws-1:77",
			_getAssetObjectId("customfield_5", requestFieldValuesJSONObject));
		Assertions.assertEquals(
			"Unstable",
			_getSelectValue("customfield_7", requestFieldValuesJSONObject));
		Assertions.assertFalse(
			requestFieldValuesJSONObject.has("customfield_8"));
		Assertions.assertFalse(requestFieldValuesJSONObject.has("priority"));
	}

	@Test
	public void testCreateTicketSendsTheTypeOfAnEnvironmentWithoutARecord()
		throws Exception {

		JSONObject jsonObject = _createTicketRequestJSONObject();

		jsonObject.put("environmentType", "non-production");
		jsonObject.remove("environmentExternalReferenceCode");

		_createTicket(jsonObject);

		Assertions.assertEquals(
			"Non Production",
			_getSelectValue("customfield_3", _captureRequestFieldValues()));

		Mockito.verify(
			_environmentService, Mockito.never()
		).fetchEnvironmentByExternalReferenceCode(
			Mockito.anyString()
		);
	}

	@Test
	public void testCreateTicketSetsTheLabelThenTheOtherFields() {
		_createTicket();

		List<JSONObject> bodyJSONObjects = _captureUpdateBodies();

		JSONObject labelBodyJSONObject = bodyJSONObjects.get(0);

		Assertions.assertEquals(1, labelBodyJSONObject.length());

		JSONObject updateJSONObject = labelBodyJSONObject.getJSONObject(
			"update");

		JSONArray labelsJSONArray = updateJSONObject.getJSONArray("labels");

		JSONObject labelJSONObject = labelsJSONArray.getJSONObject(0);

		Assertions.assertEquals(
			"wizard-test", labelJSONObject.getString("add"));

		JSONObject fieldsBodyJSONObject = bodyJSONObjects.get(1);

		Assertions.assertEquals(1, fieldsBodyJSONObject.length());

		JSONObject fieldsJSONObject = fieldsBodyJSONObject.getJSONObject(
			"fields");

		Assertions.assertEquals(
			"Content", _getSelectValue("customfield_2", fieldsJSONObject));
		Assertions.assertEquals(
			"7.4", fieldsJSONObject.getString("customfield_8"));
		Assertions.assertEquals(2, fieldsJSONObject.length());
	}

	@Test
	public void testCreateTicketSkipsTheUpdateWithoutAFieldToSet() {
		_set("_label", "");

		JSONObject jsonObject = _createTicketRequestJSONObject();

		jsonObject.remove("componentKey");
		jsonObject.remove("version");

		TicketCreated ticketCreated = _createTicket(jsonObject);

		List<String> warnings = ticketCreated.getWarnings();

		Assertions.assertTrue(warnings.isEmpty());

		Mockito.verify(
			_jiraServiceDeskService, Mockito.never()
		).updateIssue(
			Mockito.any(), Mockito.anyString()
		);

		Mockito.verify(
			_jiraServiceDeskService, Mockito.never()
		).addInternalComment(
			Mockito.anyString(), Mockito.anyString()
		);
	}

	@Test
	public void testCreateTicketSwitchPicksTheServiceDeskCreator() {
		ConditionalOnProperty conditionalOnProperty =
			JiraServiceDeskTicketCreator.class.getAnnotation(
				ConditionalOnProperty.class);

		Assertions.assertEquals(
			"servicedesk", conditionalOnProperty.havingValue());
		Assertions.assertFalse(conditionalOnProperty.matchIfMissing());

		ConditionalOnProperty otherConditionalOnProperty =
			DryRunTicketCreator.class.getAnnotation(
				ConditionalOnProperty.class);

		Assertions.assertArrayEquals(
			otherConditionalOnProperty.name(), conditionalOnProperty.name());
	}

	@Test
	public void testFetchProjectRefusalCodeAcceptsAProjectWithoutTheFlag() {
		Assertions.assertNull(
			_jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC));

		_assertFetchProjectRefusalCodeIsNull("");
		_assertFetchProjectRefusalCodeIsNull("false");
		_assertFetchProjectRefusalCodeIsNull("unknown");
	}

	@Test
	public void testFetchProjectRefusalCodeAcceptsTheSubscriptionOfTheAccount()
		throws Exception {

		_setActiveSubscription(true, false);

		Assertions.assertNull(
			_jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC));
	}

	@Test
	public void testFetchProjectRefusalCodeFailsWhenAssetsCannotBeRead() {
		Mockito.when(
			_accountAssetService.fetchAccountJiraAssetObjectByExternalKey(
				_ACCOUNT_ERC)
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		_assertStatus(
			() -> _jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC),
			HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
	}

	@Test
	public void testFetchProjectRefusalCodeFailsWhenTheProjectCannotBeRead()
		throws Exception {

		Mockito.when(
			_projectService.getProject(_PROJECT_ERC)
		).thenThrow(
			new IllegalStateException(String.valueOf(UUID.randomUUID()))
		);

		_assertStatus(
			() -> _jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC),
			HttpStatus.INTERNAL_SERVER_ERROR, "UNEXPECTED_ERROR");

		Mockito.verifyNoInteractions(_accountAssetService);
	}

	@Test
	public void testFetchProjectRefusalCodeRefusesACustomerOfFirstLineSupport() {
		_setFLSManaged(_ACCOUNT_ERC, "true");

		Assertions.assertEquals(
			"FIRST_LINE_SUPPORT",
			_jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC));
	}

	@Test
	public void testFetchProjectRefusalCodeRefusesAProjectOfFirstLineSupport() {
		_setFLSManaged(_PROJECT_ERC, true);

		Assertions.assertEquals(
			"FIRST_LINE_SUPPORT",
			_jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC));
	}

	@Test
	public void testFetchProjectRefusalCodeRefusesAProjectWithoutASubscription()
		throws Exception {

		_setActiveSubscription(false, false);
		_setFLSManaged(_PROJECT_ERC, "true");

		Assertions.assertEquals(
			"NO_ACTIVE_SUBSCRIPTION",
			_jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC));

		Mockito.verifyNoInteractions(_accountAssetService);
	}

	@Test
	public void testFetchProjectRefusalCodeSkipsAnAccountWithoutAKey()
		throws Exception {

		_setProject("");

		Assertions.assertNull(
			_jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC));

		Mockito.verify(
			_accountAssetService
		).fetchAccountJiraAssetObjectByExternalKey(
			Mockito.any()
		);
	}

	private void _assertFetchProjectRefusalCodeIsNull(String value) {
		_setFLSManaged(_ACCOUNT_ERC, value);
		_setFLSManaged(_PROJECT_ERC, value);

		Assertions.assertNull(
			_jiraServiceDeskTicketCreator.fetchProjectRefusalCode(
				_PROJECT_ERC));
	}

	private void _assertNoOffering(String offeringKey) {
		_createTicket(_createTicketRequestJSONObject(offeringKey));

		Assertions.assertFalse(
			_captureRequestFieldValues().has("customfield_4"));
		Assertions.assertEquals(
			List.of(_getMissingFieldsLine("Offering")), _captureCommentLines());
	}

	private void _assertOffering(String objectId, String offeringKey) {
		_createTicket(_createTicketRequestJSONObject(offeringKey));

		Assertions.assertEquals(
			"ws-1:" + objectId,
			_getAssetObjectId("customfield_4", _captureRequestFieldValues()));
	}

	private void _assertStatus(
		Executable executable, HttpStatus httpStatus, String reason) {

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(ResponseStatusException.class, executable);

		Assertions.assertEquals(reason, responseStatusException.getReason());
		Assertions.assertEquals(
			httpStatus, responseStatusException.getStatusCode());
	}

	private List<String> _captureCommentLines() {
		ArgumentCaptor<String> argumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_jiraServiceDeskService
		).addInternalComment(
			argumentCaptor.capture(), Mockito.eq("SUP-7")
		);

		String comment = argumentCaptor.getValue();

		return List.of(comment.split("\n"));
	}

	private JSONObject _captureRequestFieldValues() {
		ArgumentCaptor<JSONObject> argumentCaptor = ArgumentCaptor.forClass(
			JSONObject.class);

		Mockito.verify(
			_jiraServiceDeskService
		).createRequest(
			Mockito.eq("account-1"), argumentCaptor.capture(),
			Mockito.eq("type-1"), Mockito.eq("desk-1")
		);

		return argumentCaptor.getValue();
	}

	private List<JSONObject> _captureUpdateBodies() {
		ArgumentCaptor<JSONObject> argumentCaptor = ArgumentCaptor.forClass(
			JSONObject.class);

		Mockito.verify(
			_jiraServiceDeskService, Mockito.times(2)
		).updateIssue(
			argumentCaptor.capture(), Mockito.eq("SUP-7")
		);

		return argumentCaptor.getAllValues();
	}

	private JSONObject _createDescriptionJSONObject() {
		return new JSONObject(
		).put(
			"content",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"content",
					new JSONArray(
					).put(
						new JSONObject(
						).put(
							"text", "Printer fails"
						).put(
							"type", "text"
						)
					)
				).put(
					"type", "paragraph"
				)
			)
		).put(
			"type", "doc"
		).put(
			"version", 1
		);
	}

	private TicketCreated _createTicket() {
		return _createTicket(_createTicketRequestJSONObject());
	}

	private TicketCreated _createTicket(JSONObject jsonObject) {
		return _jiraServiceDeskTicketCreator.createTicket(
			_createDescriptionJSONObject(), _jwt, _PROJECT_ERC, "Printer fails",
			new TicketRequest(jsonObject));
	}

	private JSONObject _createTicketRequestJSONObject() {
		return new JSONObject(
		).put(
			"componentKey", "content"
		).put(
			"description", "Printer fails"
		).put(
			"environmentExternalReferenceCode", "ENV-1"
		).put(
			"offeringKey", "cloud-native"
		).put(
			"summary", "Printer fails"
		).put(
			"systemStatusKey", "unstable"
		).put(
			"version", "7.4"
		);
	}

	private JSONObject _createTicketRequestJSONObject(String offeringKey) {
		JSONObject jsonObject = _createTicketRequestJSONObject();

		jsonObject.put("offeringKey", offeringKey);

		return jsonObject;
	}

	private String _getAssetObjectId(String fieldId, JSONObject jsonObject) {
		JSONArray jsonArray = jsonObject.getJSONArray(fieldId);

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject assetJSONObject = jsonArray.getJSONObject(0);

		return assetJSONObject.getString("id");
	}

	private String _getMissingFieldsLine(String fieldNames) {
		return "The Ticket Wizard could not set these fields: " + fieldNames +
			". The description has what the customer chose.";
	}

	private String _getSelectValue(String fieldId, JSONObject jsonObject) {
		JSONObject valueJSONObject = jsonObject.getJSONObject(fieldId);

		return valueJSONObject.getString("value");
	}

	private void _refuseTheUpdateOf(String name) {
		Mockito.doThrow(
			new IllegalStateException(name)
		).when(
			_jiraServiceDeskService
		).updateIssue(
			Mockito.argThat(
				jsonObject -> (jsonObject != null) && jsonObject.has(name)),
			Mockito.eq("SUP-7")
		);
	}

	private void _set(String name, Object value) {
		ReflectionTestUtils.setField(
			_jiraServiceDeskTicketCreator, name, value);
	}

	private void _setActiveSubscription(boolean account, boolean project)
		throws Exception {

		Mockito.when(
			_entitlementService.hasActiveEntitlement(
				_PROJECT_ERC, "active-subscription")
		).thenReturn(
			project
		);

		Mockito.when(
			_entitlementService.hasActiveUnassignedEntitlement(
				5, List.of("active-subscription"))
		).thenReturn(
			account
		);
	}

	private void _setEntitlements(String... names) {
		JSONArray entitlementsJSONArray = new JSONArray();

		for (int i = 0; i < names.length; i++) {
			entitlementsJSONArray.put(
				new JSONObject(
				).put(
					"displayValue", names[i]
				).put(
					"referencedObject",
					new JSONObject(
					).put(
						"id", String.valueOf(301 + i)
					)
				));
		}

		Mockito.when(
			_accountAssetService.fetchAccountJiraAssetObjectByExternalKey(
				_PROJECT_ERC)
		).thenReturn(
			new JiraAssetObject(
				new JSONObject(
				).put(
					"attributes",
					new JSONArray(
					).put(
						new JSONObject(
						).put(
							"objectAttributeValues", entitlementsJSONArray
						).put(
							"objectTypeAttributeId", "1"
						)
					)
				).put(
					"id", "77"
				),
				Map.of(AccountConstants.ATTRIBUTE_NAME_ENTITLEMENTS, "1"),
				Map.of())
		);
	}

	private void _setFLSManaged(String externalKey, Object value) {
		Mockito.when(
			_accountAssetService.fetchAccountJiraAssetObjectByExternalKey(
				externalKey)
		).thenReturn(
			new JiraAssetObject(
				new JSONObject(
				).put(
					"attributes",
					new JSONArray(
					).put(
						new JSONObject(
						).put(
							"objectAttributeValues",
							new JSONArray(
							).put(
								new JSONObject(
								).put(
									"value", value
								)
							)
						).put(
							"objectTypeAttributeId", "2"
						)
					)
				),
				Map.of("FLS Managed", "2"), Map.of())
		);
	}

	private void _setProject(String accountExternalReferenceCode)
		throws Exception {

		Mockito.when(
			_projectService.getProject(_PROJECT_ERC)
		).thenReturn(
			new Project(
				new JSONObject(
				).put(
					"externalReferenceCode", _PROJECT_ERC
				).put(
					"r_accountEntryToProject_accountEntryERC",
					accountExternalReferenceCode
				).put(
					"r_accountEntryToProject_accountEntryId", 5
				))
		);
	}

	private static final String _ACCOUNT_ERC = "ACCNT-1";

	private static final String _PROJECT_ERC = "PRJCT-1";

	private final AccountAssetService _accountAssetService = Mockito.mock(
		AccountAssetService.class);
	private final EntitlementService _entitlementService = Mockito.mock(
		EntitlementService.class);
	private final Environment _environment = Mockito.mock(Environment.class);
	private final EnvironmentService _environmentService = Mockito.mock(
		EnvironmentService.class);
	private final JiraCustomerService _jiraCustomerService = Mockito.mock(
		JiraCustomerService.class);
	private final JiraServiceDeskService _jiraServiceDeskService = Mockito.mock(
		JiraServiceDeskService.class);
	private final JiraServiceDeskTicketCreator _jiraServiceDeskTicketCreator =
		new JiraServiceDeskTicketCreator();
	private final Jwt _jwt = Mockito.mock(Jwt.class);
	private final ProjectService _projectService = Mockito.mock(
		ProjectService.class);
	private final TicketWizardOptionsService _ticketWizardOptionsService =
		Mockito.mock(TicketWizardOptionsService.class);
	private final UserAccountService _userAccountService = Mockito.mock(
		UserAccountService.class);

}