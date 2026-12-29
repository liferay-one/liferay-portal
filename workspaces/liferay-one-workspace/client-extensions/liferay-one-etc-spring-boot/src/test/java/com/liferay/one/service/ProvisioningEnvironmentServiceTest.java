/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.one.constants.CloudNativeApplicationConstants;
import com.liferay.one.constants.CommerceProductConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.PropertyConstants;
import com.liferay.one.model.Contract;
import com.liferay.one.model.Environment;
import com.liferay.one.model.Property;
import com.liferay.one.salesforce.model.SalesforceModelTestUtil;
import com.liferay.one.salesforce.model.SalesforceOpportunityLineItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Amos Fong
 */
@DisplayName(
	"[SVC-PROVISIONINGENVIRONMENTSERVICE] ProvisioningEnvironmentService"
)
public class ProvisioningEnvironmentServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		_provisioningEnvironmentService = new ProvisioningEnvironmentService();

		_accountService = Mockito.mock(AccountService.class);
		_environmentService = Mockito.mock(EnvironmentService.class);

		_account = new Account();

		_account.setExternalReferenceCode(_ACCOUNT_ERC);
		_account.setId(_ACCOUNT_ID);

		Mockito.when(
			_accountService.fetchAccount(_ACCOUNT_ID)
		).thenReturn(
			_account
		);

		_contract = new Contract(
			new JSONObject(
			).put(
				"endDate", "2027-03-31T00:00:00Z"
			).put(
				"externalReferenceCode", _CONTRACT_ERC
			).put(
				"id", 5000L
			).put(
				"r_projectToContract_c_projectERC", _PROJECT_ERC
			));

		_propertyService = Mockito.mock(PropertyService.class);

		Mockito.when(
			_propertyService.getAccountProperties(_ACCOUNT_ID)
		).thenReturn(
			_accountProperties
		);

		ReflectionTestUtils.setField(
			_provisioningEnvironmentService, "_accountService",
			_accountService);
		ReflectionTestUtils.setField(
			_provisioningEnvironmentService, "_environmentService",
			_environmentService);
		ReflectionTestUtils.setField(
			_provisioningEnvironmentService, "_propertyService",
			_propertyService);
	}

	@Test
	public void testDeletePendingCloudNativeEnvironmentsDeletesTheProperty()
		throws Exception {

		_provisioningEnvironmentService.deletePendingCloudNativeEnvironments(
			_ACCOUNT_ID);

		Mockito.verify(
			_propertyService
		).deleteAccountProperties(
			_ACCOUNT_ID,
			PropertyConstants.NAME_CLOUD_NATIVE_PENDING_ENVIRONMENTS
		);
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsAddsEnvironmentsWhenOktaGroupsExist()
		throws Exception {

		_enableOktaGroups();
		_mockSubdomain();
		_mockOktaGroups(CloudNativeApplicationConstants.KEYS.size());
		_mockNoEnvironments();

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), true,
			List.of(_createCloudNativeLineItem()));

		_verifyAddedEnvironments(3);
		_verifyNoPendingProperty();
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsAddsEnvironmentsWithoutPaasExperience()
		throws Exception {

		_enableOktaGroups();
		_mockSubdomain();
		_mockNoEnvironments();

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), false,
			List.of(_createCloudNativeLineItem()));

		_verifyAddedEnvironments(3);
		_verifyNoPendingProperty();
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsAddsEnvironmentsWithoutSubdomain()
		throws Exception {

		_enableOktaGroups();
		_mockNoEnvironments();

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), true,
			List.of(_createCloudNativeLineItem()));

		_verifyAddedEnvironments(3);
		_verifyNoPendingProperty();
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsCreatesThreeEnvironments()
		throws Exception {

		Mockito.when(
			_environmentService.getEnvironments(Mockito.anyString())
		).thenReturn(
			Collections.emptyList()
		);

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), false,
			List.of(_createCloudNativeLineItem()));

		ArgumentCaptor<String> activationCodeArgumentCaptor =
			ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> typeArgumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_environmentService, Mockito.times(3)
		).addPendingEnvironment(
			Mockito.eq(_ACCOUNT_ID), activationCodeArgumentCaptor.capture(),
			Mockito.eq(_CONTRACT_ERC),
			Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
			Mockito.eq(_PROJECT_ERC), typeArgumentCaptor.capture(),
			Mockito.eq(0L)
		);

		Assertions.assertEquals(
			List.of(
				EnvironmentConstants.TYPE_NONPRODUCTION,
				EnvironmentConstants.TYPE_PRODUCTION,
				EnvironmentConstants.TYPE_UAT),
			typeArgumentCaptor.getAllValues());

		List<String> activationCodes =
			activationCodeArgumentCaptor.getAllValues();

		Assertions.assertEquals(3, activationCodes.size());

		Assertions.assertEquals(
			activationCodes.size(),
			new HashSet<>(
				activationCodes
			).size());

		for (String activationCode : activationCodes) {
			Assertions.assertTrue(
				activationCode.matches("[0-9a-f]{32}"),
				"Expected a UUID without dashes but got " + activationCode);
		}
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsLeavesAPendingAccountToTheJob()
		throws Exception {

		_mockNoEnvironments();
		_mockPendingProperty(
			"C_CONTRACT_" + UUID.randomUUID(), "PRJCT-" + UUID.randomUUID());

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), false,
			List.of(_createCloudNativeLineItem()));

		Mockito.verifyNoInteractions(_environmentService);

		_verifyNoPendingProperty();
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsSkipsExistingEnvironments()
		throws Exception {

		Mockito.when(
			_environmentService.getEnvironments(Mockito.anyString())
		).thenReturn(
			List.of(
				new Environment(
					new JSONObject(
					).put(
						"id", 1L
					)))
		);

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), false,
			List.of(_createCloudNativeLineItem()));

		Mockito.verify(
			_environmentService
		).getEnvironments(
			Mockito.anyString()
		);

		Mockito.verifyNoMoreInteractions(_environmentService);
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsSkipsWithTwoContractsWithoutMatch()
		throws Exception {

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account,
			List.of(
				_contract,
				new Contract(
					new JSONObject(
					).put(
						"endDate", "2029-03-31T00:00:00Z"
					).put(
						"externalReferenceCode", "C_CONTRACT_OTHER"
					).put(
						"id", 5001L
					))),
			false, List.of(_createUnmatchedCloudNativeLineItem()));

		Mockito.verifyNoInteractions(_environmentService);
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsSkipsWithoutCloudNative()
		throws Exception {

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), false,
			List.of(
				new SalesforceOpportunityLineItem(
					SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
						"USD", "2027-03-31", "LINE-1", "PROD-1",
						"PaaS Experience", "Subscription", 1, null))));

		Mockito.verifyNoInteractions(_environmentService);
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsSkipsWithoutContract()
		throws Exception {

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, Collections.emptyList(), false,
			List.of(_createCloudNativeLineItem()));

		Mockito.verifyNoInteractions(_environmentService);
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsUsesTheSingleContractWithoutMatch()
		throws Exception {

		Mockito.when(
			_environmentService.getEnvironments(Mockito.anyString())
		).thenReturn(
			Collections.emptyList()
		);

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), false,
			List.of(_createUnmatchedCloudNativeLineItem()));

		Mockito.verify(
			_environmentService, Mockito.times(3)
		).addPendingEnvironment(
			Mockito.eq(_ACCOUNT_ID), Mockito.anyString(),
			Mockito.eq(_CONTRACT_ERC),
			Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
			Mockito.eq(_PROJECT_ERC), Mockito.anyString(), Mockito.eq(0L)
		);
	}

	@Test
	public void testProvisionCloudNativeEnvironmentsWaitsForOktaGroups()
		throws Exception {

		_enableOktaGroups();
		_mockSubdomain();
		_mockOktaGroups(CloudNativeApplicationConstants.KEYS.size() - 1);
		_mockNoEnvironments();

		_provisioningEnvironmentService.provisionCloudNativeEnvironments(
			_account, List.of(_contract), true,
			List.of(_createCloudNativeLineItem()));

		_verifyAddedEnvironments(0);

		Mockito.verify(
			_propertyService
		).getAccountProperties(
			_ACCOUNT_ID
		);

		Mockito.verify(
			_propertyService, Mockito.never()
		).getPropertyValue(
			Mockito.anyLong(), Mockito.anyString()
		);

		ArgumentCaptor<String> valueArgumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_propertyService
		).addProperty(
			Mockito.eq(_ACCOUNT_ID),
			Mockito.eq(
				PropertyConstants.NAME_CLOUD_NATIVE_PENDING_ENVIRONMENTS),
			valueArgumentCaptor.capture()
		);

		JSONObject jsonObject = new JSONObject(valueArgumentCaptor.getValue());

		Assertions.assertEquals(
			_CONTRACT_ERC,
			jsonObject.getString("contractExternalReferenceCode"));
		Assertions.assertEquals(
			_PROJECT_ERC, jsonObject.getString("projectExternalReferenceCode"));
		Assertions.assertTrue(jsonObject.getLong("addedTime") > 0);
	}

	@Test
	public void testProvisionPendingCloudNativeEnvironmentsAddsOnlyTheMissingTypes()
		throws Exception {

		_enableOktaGroups();
		_mockSubdomain();
		_mockOktaGroups(CloudNativeApplicationConstants.KEYS.size());

		Property property = _mockPendingProperty(_CONTRACT_ERC, _PROJECT_ERC);

		Mockito.when(
			_environmentService.getEnvironments(Mockito.anyString())
		).thenReturn(
			List.of(_createEnvironment(EnvironmentConstants.TYPE_PRODUCTION))
		);

		_provisioningEnvironmentService.
			provisionPendingCloudNativeEnvironments();

		ArgumentCaptor<String> typeArgumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_environmentService, Mockito.times(2)
		).addPendingEnvironment(
			Mockito.eq(_ACCOUNT_ID), Mockito.anyString(),
			Mockito.eq(_CONTRACT_ERC),
			Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
			Mockito.eq(_PROJECT_ERC), typeArgumentCaptor.capture(),
			Mockito.eq(0L)
		);

		Assertions.assertEquals(
			List.of(
				EnvironmentConstants.TYPE_NONPRODUCTION,
				EnvironmentConstants.TYPE_UAT),
			typeArgumentCaptor.getAllValues());

		Mockito.verify(
			_propertyService
		).deleteProperty(
			property.getPropertyId()
		);
	}

	@Test
	public void testProvisionPendingCloudNativeEnvironmentsAddsTheEnvironmentsWhenOktaGroupsAreDisabled()
		throws Exception {

		_mockSubdomain();
		_mockNoEnvironments();

		String contractExternalReferenceCode =
			"C_CONTRACT_" + UUID.randomUUID();
		String projectExternalReferenceCode = "PRJCT-" + UUID.randomUUID();

		Property property = _mockPendingProperty(
			contractExternalReferenceCode, projectExternalReferenceCode);

		_provisioningEnvironmentService.
			provisionPendingCloudNativeEnvironments();

		Mockito.verify(
			_environmentService, Mockito.times(3)
		).addPendingEnvironment(
			Mockito.eq(_ACCOUNT_ID), Mockito.anyString(),
			Mockito.eq(contractExternalReferenceCode),
			Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
			Mockito.eq(projectExternalReferenceCode), Mockito.anyString(),
			Mockito.eq(0L)
		);

		Mockito.verify(
			_propertyService
		).deleteProperty(
			property.getPropertyId()
		);
	}

	@Test
	public void testProvisionPendingCloudNativeEnvironmentsKeepsThePropertyAfterAFailure()
		throws Exception {

		_mockNoEnvironments();

		_mockPendingProperty(_CONTRACT_ERC, _PROJECT_ERC);

		Mockito.doThrow(
			new RuntimeException()
		).when(
			_environmentService
		).addPendingEnvironment(
			Mockito.anyLong(), Mockito.anyString(), Mockito.anyString(),
			Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
			Mockito.anyString(), Mockito.eq(EnvironmentConstants.TYPE_UAT),
			Mockito.eq(0L)
		);

		_provisioningEnvironmentService.
			provisionPendingCloudNativeEnvironments();

		_verifyAddedEnvironments(3);

		Mockito.verify(
			_propertyService, Mockito.never()
		).deleteProperty(
			Mockito.anyLong()
		);
	}

	@Test
	public void testProvisionPendingCloudNativeEnvironmentsSkipsAnInvalidPropertyAndGoesOn()
		throws Exception {

		_mockNoEnvironments();

		Account otherAccount = new Account();

		otherAccount.setExternalReferenceCode("ACCOUNT-" + UUID.randomUUID());
		otherAccount.setId(_ACCOUNT_ID + 1);

		Mockito.when(
			_accountService.fetchAccount(otherAccount.getId())
		).thenReturn(
			otherAccount
		);

		Property validProperty = _createPendingProperty(
			_ACCOUNT_ID, _CONTRACT_ERC, _PROJECT_ERC);

		Mockito.when(
			_propertyService.getProperties(Mockito.anyString())
		).thenReturn(
			List.of(
				new Property(
					new JSONObject(
					).put(
						"id", _randomId()
					).put(
						"r_accountEntryToProperty_accountEntryId",
						otherAccount.getId()
					).put(
						"value", "not json " + UUID.randomUUID()
					)),
				validProperty)
		);

		_provisioningEnvironmentService.
			provisionPendingCloudNativeEnvironments();

		Mockito.verify(
			_environmentService, Mockito.times(3)
		).addPendingEnvironment(
			Mockito.eq(_ACCOUNT_ID), Mockito.anyString(),
			Mockito.eq(_CONTRACT_ERC),
			Mockito.eq(EnvironmentConstants.OFFERING_CLOUD_NATIVE),
			Mockito.eq(_PROJECT_ERC), Mockito.anyString(), Mockito.eq(0L)
		);

		Mockito.verify(
			_propertyService
		).deleteProperty(
			validProperty.getPropertyId()
		);

		Mockito.verify(
			_propertyService, Mockito.times(1)
		).deleteProperty(
			Mockito.anyLong()
		);
	}

	@Test
	public void testProvisionPendingCloudNativeEnvironmentsWaitsForAllOktaGroups()
		throws Exception {

		_enableOktaGroups();
		_mockSubdomain();
		_mockOktaGroups(CloudNativeApplicationConstants.KEYS.size() - 1);
		_mockPendingProperty(_CONTRACT_ERC, _PROJECT_ERC);

		_provisioningEnvironmentService.
			provisionPendingCloudNativeEnvironments();

		Mockito.verifyNoInteractions(_environmentService);

		Mockito.verify(
			_propertyService, Mockito.never()
		).deleteProperty(
			Mockito.anyLong()
		);
	}

	@Test
	public void testProvisionPendingCloudNativeEnvironmentsWarnsOnceAfterADay()
		throws Exception {

		_enableOktaGroups();
		_mockSubdomain();
		_mockOktaGroups(CloudNativeApplicationConstants.KEYS.size() - 1);

		long oldPropertyId = _randomId();
		long recentPropertyId = _randomId();

		Mockito.when(
			_propertyService.getProperties(Mockito.anyString())
		).thenReturn(
			List.of(
				_createPendingProperty(
					oldPropertyId,
					System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2)),
				_createPendingProperty(
					recentPropertyId,
					System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)))
		);

		_provisioningEnvironmentService.
			provisionPendingCloudNativeEnvironments();
		_provisioningEnvironmentService.
			provisionPendingCloudNativeEnvironments();

		Assertions.assertEquals(
			Set.of(oldPropertyId),
			ReflectionTestUtils.getField(
				_provisioningEnvironmentService, "_warnedPropertyIds"));

		Mockito.verifyNoInteractions(_environmentService);
	}

	private SalesforceOpportunityLineItem _createCloudNativeLineItem() {
		return new SalesforceOpportunityLineItem(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", "2027-03-31", "LINE-1", "PROD-1",
				CommerceProductConstants.
					NAME_LIFERAY_CLOUD_NATIVE_STANDARD_OPERATIONS_BUNDLE,
				"Subscription", 1, null));
	}

	private Environment _createEnvironment(String type) {
		return new Environment(
			new JSONObject(
			).put(
				"id", _randomId()
			).put(
				"type", type
			));
	}

	private Property _createPendingProperty(long propertyId, long addedTime) {
		return new Property(
			new JSONObject(
			).put(
				"id", propertyId
			).put(
				"r_accountEntryToProperty_accountEntryId", _ACCOUNT_ID
			).put(
				"value",
				new JSONObject(
				).put(
					"addedTime", addedTime
				).put(
					"contractExternalReferenceCode", _CONTRACT_ERC
				).put(
					"projectExternalReferenceCode", _PROJECT_ERC
				).toString()
			));
	}

	private Property _createPendingProperty(
		long accountId, String contractExternalReferenceCode,
		String projectExternalReferenceCode) {

		return new Property(
			new JSONObject(
			).put(
				"id", _randomId()
			).put(
				"name", PropertyConstants.NAME_CLOUD_NATIVE_PENDING_ENVIRONMENTS
			).put(
				"r_accountEntryToProperty_accountEntryId", accountId
			).put(
				"value",
				new JSONObject(
				).put(
					"contractExternalReferenceCode",
					contractExternalReferenceCode
				).put(
					"projectExternalReferenceCode", projectExternalReferenceCode
				).toString()
			));
	}

	private SalesforceOpportunityLineItem
		_createUnmatchedCloudNativeLineItem() {

		return new SalesforceOpportunityLineItem(
			SalesforceModelTestUtil.createOpportunityLineItemJSONObject(
				"USD", "2028-03-31", "LINE-1", "PROD-1",
				CommerceProductConstants.
					NAME_LIFERAY_CLOUD_NATIVE_STANDARD_OPERATIONS_BUNDLE,
				"Subscription", 1, null));
	}

	private void _enableOktaGroups() {
		ReflectionTestUtils.setField(
			_provisioningEnvironmentService,
			"_groupCreatedPubsubSubscriberEnabled", true);
	}

	private void _mockNoEnvironments() throws Exception {
		Mockito.when(
			_environmentService.getEnvironments(Mockito.anyString())
		).thenReturn(
			Collections.emptyList()
		);
	}

	private void _mockOktaGroups(int count) {
		for (int i = 0; i < count; i++) {
			_mockProperty(
				PropertyConstants.NAME_CLOUD_NATIVE_OKTA_GROUP_PREFIX +
					CloudNativeApplicationConstants.KEYS.get(i),
				"00g" + UUID.randomUUID());
		}
	}

	private Property _mockPendingProperty(
			String contractExternalReferenceCode,
			String projectExternalReferenceCode)
		throws Exception {

		Property property = _createPendingProperty(
			_ACCOUNT_ID, contractExternalReferenceCode,
			projectExternalReferenceCode);

		_accountProperties.add(property);

		Mockito.when(
			_propertyService.getProperties(Mockito.anyString())
		).thenReturn(
			List.of(property)
		);

		return property;
	}

	private void _mockProperty(String name, String value) {
		_accountProperties.add(
			new Property(
				new JSONObject(
				).put(
					"id", _randomId()
				).put(
					"name", name
				).put(
					"r_accountEntryToProperty_accountEntryId", _ACCOUNT_ID
				).put(
					"value", value
				)));
	}

	private void _mockSubdomain() {
		_mockProperty(
			PropertyConstants.NAME_CLOUD_NATIVE_SUBDOMAIN,
			UUID.randomUUID(
			).toString(
			).substring(
				0, 8
			));
	}

	private long _randomId() {
		return ThreadLocalRandom.current(
		).nextLong(
			1, Long.MAX_VALUE
		);
	}

	private void _verifyAddedEnvironments(int count) throws Exception {
		Mockito.verify(
			_environmentService, Mockito.times(count)
		).addPendingEnvironment(
			Mockito.anyLong(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyString(), Mockito.anyString(), Mockito.anyString(),
			Mockito.anyLong()
		);
	}

	private void _verifyNoPendingProperty() throws Exception {
		Mockito.verify(
			_propertyService, Mockito.never()
		).addProperty(
			Mockito.anyLong(), Mockito.anyString(), Mockito.anyString()
		);
	}

	private static final String _ACCOUNT_ERC = "ACCOUNT-1";

	private static final long _ACCOUNT_ID = 1000L;

	private static final String _CONTRACT_ERC = "C_CONTRACT_CLOUD_NATIVE";

	private static final String _PROJECT_ERC = "PRJCT-001";

	private Account _account;
	private final List<Property> _accountProperties = new ArrayList<>();
	private AccountService _accountService;
	private Contract _contract;
	private EnvironmentService _environmentService;
	private PropertyService _propertyService;
	private ProvisioningEnvironmentService _provisioningEnvironmentService;

}