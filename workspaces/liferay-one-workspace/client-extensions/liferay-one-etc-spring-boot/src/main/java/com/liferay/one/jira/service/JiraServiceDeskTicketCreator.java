/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.service;

import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.jira.constants.AccountConstants;
import com.liferay.one.jira.model.JiraAssetObject;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Project;
import com.liferay.one.model.TicketCreated;
import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;
import com.liferay.one.model.TicketRequest;
import com.liferay.one.service.EntitlementService;
import com.liferay.one.service.EnvironmentService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.TicketCreator;
import com.liferay.one.service.TicketWizardOptionsService;
import com.liferay.one.service.UserAccountService;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ibai Ruiz
 */
@Component
@ConditionalOnProperty(
	havingValue = "servicedesk",
	name = "liferay.one.ticket.wizard.ticket.creator"
)
public class JiraServiceDeskTicketCreator implements TicketCreator {

	@Override
	public TicketCreated createTicket(
		JSONObject descriptionJSONObject, Jwt jwt,
		String projectExternalReferenceCode, String summary,
		TicketRequest ticketRequest) {

		if (Validator.isNull(_serviceDeskId) ||
			Validator.isNull(_requestTypeId)) {

			_log.error("The Jira service desk of the wizard is not set");

			throw new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		}

		JiraAssetObject jiraAssetObject = _fetchJiraAssetObject(
			projectExternalReferenceCode);

		if (jiraAssetObject == null) {
			_log.error(
				"No Jira asset object has the external key of project " +
					projectExternalReferenceCode);

			throw new ResponseStatusException(
				HttpStatus.INTERNAL_SERVER_ERROR, "JIRA_ORGANIZATION_ERROR");
		}

		Environment environment = null;
		TicketOptions ticketOptions = null;

		try {
			String environmentExternalReferenceCode =
				ticketRequest.getEnvironmentExternalReferenceCode();

			if (!environmentExternalReferenceCode.isEmpty()) {
				environment =
					_environmentService.fetchEnvironmentByExternalReferenceCode(
						environmentExternalReferenceCode);
			}

			ticketOptions = _ticketWizardOptionsService.getTicketOptions();
		}
		catch (Exception exception) {
			_log.error(
				"Unable to read the data of a ticket for project " +
					projectExternalReferenceCode,
				exception);

			throw new ResponseStatusException(
				HttpStatus.INTERNAL_SERVER_ERROR, "UNEXPECTED_ERROR");
		}

		List<String> missingFieldNames = new ArrayList<>();

		JSONObject requestFieldValuesJSONObject = _createRequestFieldValues(
			descriptionJSONObject, environment, jiraAssetObject,
			missingFieldNames, summary, ticketOptions, ticketRequest);

		String issueKey = _createRequest(
			projectExternalReferenceCode, _getJiraAccountId(jwt),
			requestFieldValuesJSONObject);

		List<String> warnings = new ArrayList<>();

		if (Validator.isNotNull(_label) &&
			!_updateIssue(
				_createLabelBody(), issueKey, projectExternalReferenceCode)) {

			missingFieldNames.add("Label");

			warnings.add("JIRA_FIELDS_NOT_SET");
		}

		List<String> fieldNames = new ArrayList<>();

		JSONObject fieldsBodyJSONObject = _createFieldsBody(
			fieldNames, missingFieldNames, ticketOptions, ticketRequest);

		if ((fieldsBodyJSONObject != null) &&
			!_updateIssue(
				fieldsBodyJSONObject, issueKey, projectExternalReferenceCode)) {

			missingFieldNames.addAll(fieldNames);

			if (warnings.isEmpty()) {
				warnings.add("JIRA_FIELDS_NOT_SET");
			}
		}

		if (!missingFieldNames.isEmpty() && _log.isWarnEnabled()) {
			_log.warn(
				StringBundler.concat(
					"The Jira issue ", issueKey, " of project ",
					projectExternalReferenceCode, " has no ",
					StringUtil.merge(
						missingFieldNames, StringPool.COMMA_AND_SPACE)));
		}

		String comment = _getComment(missingFieldNames, ticketRequest);

		if ((comment != null) &&
			!_addInternalComment(
				comment, issueKey, projectExternalReferenceCode)) {

			warnings.add("JIRA_COMMENT_NOT_ADDED");
		}

		return new TicketCreated(summary, issueKey, warnings);
	}

	@Override
	public String fetchProjectRefusalCode(String projectExternalReferenceCode) {
		Project project = null;

		try {
			project = _projectService.getProject(projectExternalReferenceCode);

			if (!_hasActiveSubscription(project)) {
				return "NO_ACTIVE_SUBSCRIPTION";
			}
		}
		catch (Exception exception) {
			_log.error(
				"Unable to read the subscription of project " +
					projectExternalReferenceCode,
				exception);

			throw new ResponseStatusException(
				HttpStatus.INTERNAL_SERVER_ERROR, "UNEXPECTED_ERROR");
		}

		if (_isFLSManaged(projectExternalReferenceCode) ||
			_isFLSManaged(project.getAccountExternalReferenceCode())) {

			return "FIRST_LINE_SUPPORT";
		}

		return null;
	}

	private boolean _addInternalComment(
		String comment, String issueKey, String projectExternalReferenceCode) {

		try {
			_jiraServiceDeskService.addInternalComment(comment, issueKey);

			return true;
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to comment on the Jira issue ", issueKey,
					" of project ", projectExternalReferenceCode, ": ",
					_toMessage(exception)));

			return false;
		}
	}

	private JSONObject _createFieldsBody(
		List<String> fieldNames, List<String> missingFieldNames,
		TicketOptions ticketOptions, TicketRequest ticketRequest) {

		JSONObject fieldsJSONObject = new JSONObject();

		if (Validator.isNotNull(ticketRequest.getComponentKey()) &&
			_putField(
				_fieldComponent, "Component", fieldsJSONObject,
				missingFieldNames,
				_toValue(_getComponentName(ticketOptions, ticketRequest)))) {

			fieldNames.add("Component");
		}

		if (Validator.isNotNull(ticketRequest.getVersion()) &&
			_putField(
				_fieldVersion, "Version", fieldsJSONObject, missingFieldNames,
				ticketRequest.getVersion())) {

			fieldNames.add("Version");
		}

		if (fieldsJSONObject.isEmpty()) {
			return null;
		}

		return new JSONObject(
		).put(
			"fields", fieldsJSONObject
		);
	}

	private JSONObject _createLabelBody() {
		return new JSONObject(
		).put(
			"update",
			new JSONObject(
			).put(
				"labels",
				new JSONArray(
				).put(
					new JSONObject(
					).put(
						"add", _label
					)
				)
			)
		);
	}

	private String _createRequest(
		String projectExternalReferenceCode, String raiseOnBehalfOf,
		JSONObject requestFieldValuesJSONObject) {

		try {
			return _jiraServiceDeskService.createRequest(
				raiseOnBehalfOf, requestFieldValuesJSONObject, _requestTypeId,
				_serviceDeskId);
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to create the Jira request for project ",
					projectExternalReferenceCode, ": ", _toMessage(exception)));

			throw new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		}
	}

	private JSONObject _createRequestFieldValues(
		JSONObject descriptionJSONObject, Environment environment,
		JiraAssetObject jiraAssetObject, List<String> missingFieldNames,
		String summary, TicketOptions ticketOptions,
		TicketRequest ticketRequest) {

		JSONObject requestFieldValuesJSONObject = new JSONObject(
		).put(
			"description", descriptionJSONObject
		).put(
			"summary", summary
		);

		_putField(
			_fieldOffering, "Offering", requestFieldValuesJSONObject,
			missingFieldNames,
			_toAssetValue(
				_getOfferingObjectId(
					jiraAssetObject,
					_getName(
						ticketRequest.getOfferingKey(),
						ticketOptions.getOfferings()))));
		_putField(
			_fieldOrganization, "Organization", requestFieldValuesJSONObject,
			missingFieldNames, _toAssetValue(jiraAssetObject.getObjectId()));

		_putField(
			_fieldEnvironment, "System Environment",
			requestFieldValuesJSONObject, missingFieldNames,
			_toValue(
				_getValue(
					(environment != null) ? environment.getType() :
						ticketRequest.getEnvironmentType(),
					_systemEnvironmentByType)));
		_putField(
			_fieldSystemStatus, "System Status", requestFieldValuesJSONObject,
			missingFieldNames,
			_toValue(
				_getName(
					ticketRequest.getSystemStatusKey(),
					ticketOptions.getSystemStatuses())));

		return requestFieldValuesJSONObject;
	}

	private JiraAssetObject _fetchJiraAssetObject(String externalKey) {
		try {
			return _accountAssetService.
				fetchAccountJiraAssetObjectByExternalKey(externalKey);
		}
		catch (RuntimeException runtimeException) {
			_log.error(
				"Unable to read the Jira asset with the external key " +
					externalKey,
				runtimeException);

			throw new ResponseStatusException(
				HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE");
		}
	}

	private String _getComment(
		List<String> missingFieldNames, TicketRequest ticketRequest) {

		List<String> lines = new ArrayList<>();

		if (ticketRequest.isAnswerRejected()) {
			lines.add("The customer rejected the answer of AI.");
		}

		if (Validator.isNotNull(ticketRequest.getConfirmedIssueKey())) {
			lines.add(
				"Known issue that the customer confirmed: " +
					ticketRequest.getConfirmedIssueKey());
		}

		if (Validator.isNotNull(ticketRequest.getDismissedIssueKey())) {
			lines.add(
				"Known issue that the customer dismissed: " +
					ticketRequest.getDismissedIssueKey());
		}

		if (!missingFieldNames.isEmpty()) {
			lines.add(
				StringBundler.concat(
					"The Ticket Wizard could not set these fields: ",
					StringUtil.merge(
						missingFieldNames, StringPool.COMMA_AND_SPACE),
					". The description has what the customer chose."));
		}

		if (lines.isEmpty()) {
			return null;
		}

		return StringUtil.merge(lines, StringPool.NEW_LINE);
	}

	private String _getComponentName(
		TicketOptions ticketOptions, TicketRequest ticketRequest) {

		for (TicketOfferingOption ticketOfferingOption :
				ticketOptions.getOfferings()) {

			if (Objects.equals(
					ticketOfferingOption.getKey(),
					ticketRequest.getOfferingKey())) {

				return _getName(
					ticketRequest.getComponentKey(),
					ticketOfferingOption.getComponents());
			}
		}

		return ticketRequest.getComponentKey();
	}

	private String _getJiraAccountId(Jwt jwt) {
		String emailAddress = null;

		try {
			UserAccount userAccount = _userAccountService.getMyUserAccount(jwt);

			emailAddress = userAccount.getEmailAddress();
		}
		catch (Exception exception) {
			_log.error("Unable to read the user of a ticket", exception);

			throw new ResponseStatusException(
				HttpStatus.INTERNAL_SERVER_ERROR, "UNEXPECTED_ERROR");
		}

		return _jiraCustomerService.getJiraAccountId(emailAddress);
	}

	private String _getName(
		String key, List<? extends TicketOption> ticketOptions) {

		for (TicketOption ticketOption : ticketOptions) {
			if (Objects.equals(key, ticketOption.getKey())) {
				return ticketOption.getName();
			}
		}

		return key;
	}

	private String _getOfferingObjectId(
		JiraAssetObject jiraAssetObject, String offeringName) {

		Map<String, String> objectIds = _getOfferingObjectIds(jiraAssetObject);

		String name = StringUtil.toLowerCase(offeringName, Locale.ROOT);

		String objectId = objectIds.get(name);

		if (objectId != null) {
			return objectId;
		}

		List<String> matchingObjectIds = new ArrayList<>();

		for (Map.Entry<String, String> entry : objectIds.entrySet()) {
			String curName = entry.getKey();

			if (!curName.contains(name)) {
				continue;
			}

			matchingObjectIds.add(entry.getValue());
		}

		if (matchingObjectIds.isEmpty()) {
			matchingObjectIds.addAll(objectIds.values());
		}

		if (matchingObjectIds.size() == 1) {
			return matchingObjectIds.get(0);
		}

		return null;
	}

	private Map<String, String> _getOfferingObjectIds(
		JiraAssetObject jiraAssetObject) {

		Map<String, String> objectIds = new LinkedHashMap<>();

		Map<String, String> displayValues =
			jiraAssetObject.getAttributeDisplayValues(
				AccountConstants.ATTRIBUTE_NAME_ENTITLEMENTS);

		for (Map.Entry<String, String> entry : displayValues.entrySet()) {
			String name = StringUtil.toLowerCase(
				StringUtil.trim(entry.getValue()), Locale.ROOT);

			if (!_offeringNames.contains(name)) {
				continue;
			}

			objectIds.putIfAbsent(name, entry.getKey());
		}

		if (!Collections.disjoint(_saasPlanNames, objectIds.keySet())) {
			objectIds.remove("liferay saas");
		}

		return objectIds;
	}

	private String _getValue(String key, String values) {
		if (Validator.isNull(values) || Validator.isNull(key)) {
			return null;
		}

		for (String entry : values.split(",")) {
			String[] parts = entry.split("=", 2);

			if ((parts.length == 2) && Objects.equals(key, parts[0].trim())) {
				return parts[1].trim();
			}
		}

		return null;
	}

	private boolean _hasActiveSubscription(Project project) throws Exception {
		if (_entitlementService.hasActiveEntitlement(
				project.getExternalReferenceCode(),
				EntitlementConstants.NAME_ACTIVE_SUBSCRIPTION)) {

			return true;
		}

		return _entitlementService.hasActiveUnassignedEntitlement(
			project.getAccountId(),
			List.of(EntitlementConstants.NAME_ACTIVE_SUBSCRIPTION));
	}

	private boolean _isFLSManaged(String externalKey) {
		if (Validator.isNull(externalKey)) {
			return false;
		}

		JiraAssetObject jiraAssetObject = _fetchJiraAssetObject(externalKey);

		if (jiraAssetObject == null) {
			return false;
		}

		return GetterUtil.getBoolean(
			jiraAssetObject.getAttributeValue(
				AccountConstants.ATTRIBUTE_NAME_FLS_MANAGED));
	}

	private boolean _putField(
		String fieldId, String fieldName, JSONObject fieldsJSONObject,
		List<String> missingFieldNames, Object value) {

		if (Validator.isNull(fieldId) || (value == null)) {
			missingFieldNames.add(fieldName);

			return false;
		}

		fieldsJSONObject.put(fieldId, value);

		return true;
	}

	private JSONArray _toAssetValue(String objectId) {
		if (Validator.isNull(objectId)) {
			return null;
		}

		return new JSONArray(
		).put(
			new JSONObject(
			).put(
				"id", _workspaceId + ":" + objectId
			)
		);
	}

	private String _toMessage(Exception exception) {
		if (exception instanceof WebClientResponseException) {
			WebClientResponseException webClientResponseException =
				(WebClientResponseException)exception;

			return "status " + webClientResponseException.getStatusCode();
		}

		Class<?> clazz = exception.getClass();

		return clazz.getSimpleName();
	}

	private JSONObject _toValue(String value) {
		if (Validator.isNull(value)) {
			return null;
		}

		return new JSONObject(
		).put(
			"value", value
		);
	}

	private boolean _updateIssue(
		JSONObject bodyJSONObject, String issueKey,
		String projectExternalReferenceCode) {

		try {
			_jiraServiceDeskService.updateIssue(bodyJSONObject, issueKey);

			return true;
		}
		catch (Exception exception) {
			_log.error(
				StringBundler.concat(
					"Unable to update the Jira issue ", issueKey,
					" of project ", projectExternalReferenceCode, ": ",
					_toMessage(exception)));

			return false;
		}
	}

	private static final Log _log = LogFactory.getLog(
		JiraServiceDeskTicketCreator.class);

	private static final Set<String> _offeringNames = Set.of(
		"ai hub", "cloud native", "developer tools", "liferay analytics cloud",
		"liferay commerce", "liferay data platform",
		"liferay enterprise search", "liferay paas", "liferay portal",
		"liferay saas", "liferay saas - business", "liferay saas - enterprise",
		"liferay saas - pro", "liferay self-hosted");
	private static final Set<String> _saasPlanNames = Set.of(
		"liferay saas - business", "liferay saas - enterprise",
		"liferay saas - pro");

	@Autowired
	private AccountAssetService _accountAssetService;

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private EnvironmentService _environmentService;

	@Value("${liferay.one.jira.issue.support.hc.field.component:}")
	private String _fieldComponent;

	@Value("${liferay.one.jira.issue.support.hc.field.environment:}")
	private String _fieldEnvironment;

	@Value("${liferay.one.jira.issue.support.hc.field.offering:}")
	private String _fieldOffering;

	@Value("${liferay.one.jira.issue.support.hc.field.organization}")
	private String _fieldOrganization;

	@Value("${liferay.one.jira.issue.support.hc.field.system.status:}")
	private String _fieldSystemStatus;

	@Value("${liferay.one.jira.issue.support.hc.field.version:}")
	private String _fieldVersion;

	@Autowired
	private JiraCustomerService _jiraCustomerService;

	@Autowired
	private JiraServiceDeskService _jiraServiceDeskService;

	@Value("${liferay.one.ticket.wizard.ticket.label:}")
	private String _label;

	@Autowired
	private ProjectService _projectService;

	@Value("${liferay.one.ticket.wizard.jira.service.desk.request.type.id:}")
	private String _requestTypeId;

	@Value("${liferay.one.ticket.wizard.jira.service.desk.id:}")
	private String _serviceDeskId;

	@Value("${liferay.one.ticket.wizard.jira.system.environment.by.type:}")
	private String _systemEnvironmentByType;

	@Autowired
	private TicketWizardOptionsService _ticketWizardOptionsService;

	@Autowired
	private UserAccountService _userAccountService;

	@Value("${liferay.one.jira.workspace.id}")
	private String _workspaceId;

}