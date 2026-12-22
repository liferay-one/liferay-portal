/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.one.constants.CommerceCurrencyConstants;
import com.liferay.one.constants.SkuOptionConstants;
import com.liferay.one.exception.InvalidUsageParameterException;
import com.liferay.one.jira.synchronizer.TeamRoleSynchronizer;
import com.liferay.one.model.UsageReport;
import com.liferay.one.permission.AdminPermission;
import com.liferay.one.pubsub.Message;
import com.liferay.one.pubsub.subscriber.BasePubsubSubscriber;
import com.liferay.one.service.CloudNativeOktaService;
import com.liferay.one.service.UsageReportService;
import com.liferay.one.usage.OverageOrderGenerator;
import com.liferay.one.usage.UsageReportGenerator;
import com.liferay.one.usage.UsageSource;
import com.liferay.one.usage.UsageSourceRegistry;
import com.liferay.one.util.UsageUnitUtil;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Karoline Silva
 */
public class AdminRestControllerTest {

	@Test
	public void testGetPubsubSubscribersChecksAdminPermission()
		throws Exception {

		AdminRestController adminRestController = _createController(
			_createSubscriber("test-topic"));

		_denyAdminPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> adminRestController.getPubsubSubscribers(null));
	}

	@Test
	public void testGetPubsubSubscribersSkipsSubscribersWithoutTopic()
		throws Exception {

		AdminRestController adminRestController = _createController(
			_createSubscriber("test-topic"), _createSubscriber(null),
			_createSubscriber(StringPool.BLANK));

		ResponseEntity<String> responseEntity =
			adminRestController.getPubsubSubscribers(null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONArray jsonArray = new JSONArray(responseEntity.getBody());

		Assertions.assertEquals(1, jsonArray.length());

		JSONObject jsonObject = jsonArray.getJSONObject(0);

		Assertions.assertTrue(
			jsonObject.getString(
				"name"
			).startsWith(
				BasePubsubSubscriber.class.getSimpleName()
			));
		Assertions.assertEquals("test-topic", jsonObject.getString("topic"));
	}

	@Test
	public void testGetUsageReportsSettingsChecksAdminPermission()
		throws Exception {

		AdminRestController adminRestController = _createController();

		_denyAdminPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> adminRestController.getUsageReportsSettings(null));

		Mockito.verifyNoInteractions(_usageSourceRegistry);
	}

	@Test
	public void testGetUsageReportsSettingsReturnsTheGeneratorSettings()
		throws Exception {

		AdminRestController adminRestController = _createController();

		ReflectionTestUtils.setField(
			adminRestController, "_commerceChannelExternalReferenceCode",
			"TEST_CHANNEL");

		UsageSource usageSource = Mockito.mock(UsageSource.class);

		Mockito.when(
			usageSource.getKey()
		).thenReturn(
			"test-usage-source"
		);

		Mockito.when(
			usageSource.isKeyedByAccount()
		).thenReturn(
			true
		);

		Mockito.when(
			_usageSourceRegistry.getUsageSources()
		).thenReturn(
			Arrays.asList(usageSource)
		);

		ResponseEntity<String> responseEntity =
			adminRestController.getUsageReportsSettings(null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			UsageUnitUtil.getByteUnits(),
			jsonObject.getJSONArray(
				"byteUnits"
			).toList());
		Assertions.assertEquals(
			"TEST_CHANNEL",
			jsonObject.getString("commerceChannelExternalReferenceCode"));
		Assertions.assertEquals(
			SkuOptionConstants.VALUE_CONSUMPTION_ROLE_ADD_ON,
			jsonObject.getString("consumptionRoleAddOn"));
		Assertions.assertEquals(
			SkuOptionConstants.VALUE_CONSUMPTION_ROLE_ALLOTMENT,
			jsonObject.getString("consumptionRoleAllotment"));
		Assertions.assertEquals(
			SkuOptionConstants.KEY_CONSUMPTION_ROLE,
			jsonObject.getString("consumptionRoleOptionKey"));
		Assertions.assertEquals(
			SkuOptionConstants.VALUE_CONSUMPTION_ROLE_OVERAGE,
			jsonObject.getString("consumptionRoleOverage"));
		Assertions.assertEquals(
			CommerceCurrencyConstants.CODE_DEFAULT,
			jsonObject.getString("defaultCurrencyCode"));
		Assertions.assertEquals(
			OverageOrderGenerator.QUARTERLY_ORDER_DAY_OF_MONTH,
			jsonObject.getInt("quarterlyOrderDayOfMonth"));
		Assertions.assertEquals(
			UsageReportService.REVIEW_STATUS_READY_FOR_REVIEW,
			jsonObject.getString("reviewStatusReadyForReview"));

		JSONArray usageSourcesJSONArray = jsonObject.getJSONArray(
			"usageSources");

		Assertions.assertEquals(1, usageSourcesJSONArray.length());

		JSONObject usageSourceJSONObject = usageSourcesJSONArray.getJSONObject(
			0);

		Assertions.assertEquals(
			"test-usage-source", usageSourceJSONObject.getString("key"));
		Assertions.assertTrue(
			usageSourceJSONObject.getBoolean("keyedByAccount"));
	}

	@Test
	public void testPostCloudNativeOktaGroupsProvisionChecksAdminPermission()
		throws Exception {

		AdminRestController adminRestController = _createController();

		_denyAdminPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> adminRestController.postCloudNativeOktaGroupsProvision(null));

		Mockito.verifyNoInteractions(_cloudNativeOktaService);
	}

	@Test
	public void testPostCloudNativeOktaGroupsProvisionReturnsTheAccountKeys()
		throws Exception {

		AdminRestController adminRestController = _createController();

		List<String> accountKeys = List.of(
			"ERC-" + UUID.randomUUID(), "ERC-" + UUID.randomUUID());

		Mockito.when(
			_cloudNativeOktaService.provisionAccounts()
		).thenReturn(
			accountKeys
		);

		ResponseEntity<String> responseEntity =
			adminRestController.postCloudNativeOktaGroupsProvision(null);

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			accountKeys,
			jsonObject.getJSONArray(
				"accountKeys"
			).toList());
	}

	@Test
	public void testPostDispatchesMessageToMatchingSubscriber()
		throws Exception {

		BasePubsubSubscriber basePubsubSubscriber = _createSubscriber(
			"test-topic");

		AdminRestController adminRestController = _createController(
			basePubsubSubscriber);

		String json = new JSONObject(
		).put(
			"attributes", "a=1\nb=2"
		).put(
			"payload", "line1\nline2"
		).put(
			"topic", "test-topic"
		).toString();

		ResponseEntity<Void> responseEntity =
			adminRestController.postPubsubDispatch(null, json);

		Assertions.assertEquals(
			HttpStatus.OK.value(),
			responseEntity.getStatusCode(
			).value());

		ArgumentCaptor<Message> messageArgumentCaptor = ArgumentCaptor.forClass(
			Message.class);

		Mockito.verify(
			basePubsubSubscriber
		).receive(
			messageArgumentCaptor.capture()
		);

		Message message = messageArgumentCaptor.getValue();

		Assertions.assertEquals("line1line2", message.getPayload());
		Assertions.assertEquals("test-topic", message.getTopic());
		Assertions.assertEquals(
			Arrays.asList("a", "b"),
			new ArrayList<>(
				message.getAttributes(
				).keySet()));
		Assertions.assertEquals("1", message.get("a"));
		Assertions.assertEquals("2", message.get("b"));
	}

	@Test
	public void testPostJiraTeamRolesSyncRefreshesAndReturnsObjectId()
		throws Exception {

		AdminRestController adminRestController = _createController();

		TeamRoleSynchronizer teamRoleSynchronizer = Mockito.mock(
			TeamRoleSynchronizer.class);

		Mockito.when(
			teamRoleSynchronizer.getFirstLineSupportTeamRoleObjectId()
		).thenReturn(
			"12345"
		);

		ReflectionTestUtils.setField(
			adminRestController, "_teamRoleSynchronizer", teamRoleSynchronizer);

		ResponseEntity<String> responseEntity =
			adminRestController.postJiraTeamRolesSync(null);

		Assertions.assertEquals(
			HttpStatus.OK.value(),
			responseEntity.getStatusCode(
			).value());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			"12345", jsonObject.getString("firstLineSupportTeamRoleObjectId"));

		Mockito.verify(
			teamRoleSynchronizer
		).syncTeamRoles();
	}

	@Test
	public void testPostParsesValueContainingEquals() throws Exception {
		BasePubsubSubscriber basePubsubSubscriber = _createSubscriber(
			"test-topic");

		AdminRestController adminRestController = _createController(
			basePubsubSubscriber);

		String json = new JSONObject(
		).put(
			"attributes", "url=https://example.com?a=1&b=2"
		).put(
			"payload", "body"
		).put(
			"topic", "test-topic"
		).toString();

		adminRestController.postPubsubDispatch(null, json);

		ArgumentCaptor<Message> messageArgumentCaptor = ArgumentCaptor.forClass(
			Message.class);

		Mockito.verify(
			basePubsubSubscriber
		).receive(
			messageArgumentCaptor.capture()
		);

		Message message = messageArgumentCaptor.getValue();

		Assertions.assertEquals(
			"https://example.com?a=1&b=2", message.get("url"));
	}

	@Test
	public void testPostThrowsBadGatewayWhenDispatchFails() throws Exception {
		BasePubsubSubscriber basePubsubSubscriber = _createSubscriber(
			"test-topic");

		Mockito.doThrow(
			new RuntimeException("downstream boom")
		).when(
			basePubsubSubscriber
		).receive(
			Mockito.any()
		);

		AdminRestController adminRestController = _createController(
			basePubsubSubscriber);

		String json = new JSONObject(
		).put(
			"attributes", StringPool.BLANK
		).put(
			"payload", "body"
		).put(
			"topic", "test-topic"
		).toString();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postPubsubDispatch(null, json));

		Assertions.assertEquals(
			HttpStatus.BAD_GATEWAY.value(),
			responseStatusException.getStatusCode(
			).value());
	}

	@Test
	public void testPostThrowsBadRequestWhenPropertiesAreMalformed()
		throws Exception {

		BasePubsubSubscriber basePubsubSubscriber = _createSubscriber(
			"test-topic");

		AdminRestController adminRestController = _createController(
			basePubsubSubscriber);

		String json = new JSONObject(
		).put(
			"attributes", "missing-delimiter"
		).put(
			"payload", "body"
		).put(
			"topic", "test-topic"
		).toString();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postPubsubDispatch(null, json));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST.value(),
			responseStatusException.getStatusCode(
			).value());

		Mockito.verify(
			basePubsubSubscriber, Mockito.never()
		).receive(
			Mockito.any()
		);
	}

	@Test
	public void testPostThrowsNotFoundWhenTopicIsUnknown() throws Exception {
		BasePubsubSubscriber basePubsubSubscriber = _createSubscriber(
			"other-topic");

		AdminRestController adminRestController = _createController(
			basePubsubSubscriber);

		String json = new JSONObject(
		).put(
			"attributes", StringPool.BLANK
		).put(
			"payload", "body"
		).put(
			"topic", "test-topic"
		).toString();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postPubsubDispatch(null, json));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND.value(),
			responseStatusException.getStatusCode(
			).value());

		Mockito.verify(
			basePubsubSubscriber, Mockito.never()
		).receive(
			Mockito.any()
		);
	}

	@Test
	public void testPostUsageReportsGenerateChecksAdminPermission()
		throws Exception {

		AdminRestController adminRestController = _createController();

		_denyAdminPermission();

		Assertions.assertThrows(
			PrincipalException.class,
			() -> adminRestController.postUsageReportsGenerate(
				null, "2026-08"));

		Mockito.verifyNoInteractions(_usageReportGenerator);
	}

	@Test
	public void testPostUsageReportsGenerateDefaultsToThePreviousMonth()
		throws Exception {

		AdminRestController adminRestController = _createController();

		YearMonth beforeYearMonth = _getPreviousYearMonth();

		ResponseEntity<String> responseEntity =
			adminRestController.postUsageReportsGenerate(null, null);

		YearMonth afterYearMonth = _getPreviousYearMonth();

		ArgumentCaptor<YearMonth> argumentCaptor = ArgumentCaptor.forClass(
			YearMonth.class);

		Mockito.verify(
			_usageReportGenerator
		).generateUsageReports(
			argumentCaptor.capture()
		);

		YearMonth yearMonth = argumentCaptor.getValue();

		Assertions.assertTrue(
			List.of(
				beforeYearMonth, afterYearMonth
			).contains(
				yearMonth
			));

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			yearMonth.toString(), jsonObject.getString("yearMonth"));
	}

	@Test
	public void testPostUsageReportsGenerateGeneratesTheGivenMonth()
		throws Exception {

		AdminRestController adminRestController = _createController();

		ResponseEntity<String> responseEntity =
			adminRestController.postUsageReportsGenerate(null, "2026-08");

		Assertions.assertEquals(HttpStatus.OK, responseEntity.getStatusCode());

		Mockito.verify(
			_usageReportGenerator
		).generateUsageReports(
			YearMonth.of(2026, 8)
		);

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals("2026-08", jsonObject.getString("yearMonth"));
	}

	@Test
	public void testPostUsageReportsGenerateOverageOrders() throws Exception {
		AdminRestController adminRestController = _createController();

		Mockito.when(
			_overageOrderGenerator.generateOverageOrders(
				Mockito.any(), Mockito.any())
		).thenReturn(
			true
		);

		YearMonth beforeYearMonth = _getPreviousYearMonth();

		ResponseEntity<String> responseEntity =
			adminRestController.postUsageReportsGenerateOverageOrders(null);

		YearMonth afterYearMonth = _getPreviousYearMonth();

		ArgumentCaptor<Instant> instantArgumentCaptor = ArgumentCaptor.forClass(
			Instant.class);
		ArgumentCaptor<YearMonth> yearMonthArgumentCaptor =
			ArgumentCaptor.forClass(YearMonth.class);

		Mockito.verify(
			_overageOrderGenerator
		).generateOverageOrders(
			instantArgumentCaptor.capture(), yearMonthArgumentCaptor.capture()
		);

		YearMonth yearMonth = yearMonthArgumentCaptor.getValue();

		Assertions.assertTrue(
			List.of(
				beforeYearMonth, afterYearMonth
			).contains(
				yearMonth
			));

		YearMonth nextYearMonth = yearMonth.plusMonths(1);

		LocalDate localDate = nextYearMonth.atDay(1);

		Assertions.assertEquals(
			localDate.atStartOfDay(
				ZoneOffset.UTC
			).toInstant(),
			instantArgumentCaptor.getValue());

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			yearMonth.toString(), jsonObject.getString("yearMonth"));
	}

	@Test
	public void testPostUsageReportsGenerateOverageOrdersThrowsConflictWhenInProgress()
		throws Exception {

		AdminRestController adminRestController = _createController();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postUsageReportsGenerateOverageOrders(
					null));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());
	}

	@Test
	public void testPostUsageReportsGenerateRejectsAMalformedMonth()
		throws Exception {

		AdminRestController adminRestController = _createController();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postUsageReportsGenerate(
					null, "08-2026"));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_usageReportGenerator);
	}

	@Test
	public void testPostUsageReportsGenerateRejectsAnInvalidParameter()
		throws Exception {

		AdminRestController adminRestController = _createController();

		Mockito.doThrow(
			new InvalidUsageParameterException("Month is in the future")
		).when(
			_usageReportGenerator
		).generateUsageReports(
			YearMonth.of(2099, 1)
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postUsageReportsGenerate(
					null, "2099-01"));

		Assertions.assertEquals(
			HttpStatus.BAD_REQUEST, responseStatusException.getStatusCode());
		Assertions.assertEquals(
			"Month is in the future", responseStatusException.getReason());
	}

	@Test
	public void testPostUsageReportsRecalculateOverage() throws Exception {
		AdminRestController adminRestController = _createController();

		UsageReport usageReport = _createUsageReport(0);

		Mockito.when(
			_usageReportService.fetchUsageReport(
				_USAGE_REPORT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			usageReport
		);

		ResponseEntity<String> responseEntity =
			adminRestController.postUsageReportsRecalculateOverage(
				_USAGE_REPORT_EXTERNAL_REFERENCE_CODE, null);

		Mockito.verify(
			_usageReportGenerator
		).recalculateOverage(
			usageReport
		);

		Mockito.verify(
			_overageOrderGenerator
		).releaseLock();

		JSONObject jsonObject = new JSONObject(responseEntity.getBody());

		Assertions.assertEquals(
			_USAGE_REPORT_EXTERNAL_REFERENCE_CODE,
			jsonObject.getString("externalReferenceCode"));
	}

	@Test
	public void testPostUsageReportsRecalculateOverageThrowsConflictWhenGenerating()
		throws Exception {

		AdminRestController adminRestController = _createController();

		Mockito.when(
			_overageOrderGenerator.acquireLock()
		).thenReturn(
			false
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postUsageReportsRecalculateOverage(
					_USAGE_REPORT_EXTERNAL_REFERENCE_CODE, null));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verify(
			_overageOrderGenerator, Mockito.never()
		).releaseLock();

		Mockito.verifyNoInteractions(
			_usageReportGenerator, _usageReportService);
	}

	@Test
	public void testPostUsageReportsRecalculateOverageThrowsConflictWhenOrdered()
		throws Exception {

		AdminRestController adminRestController = _createController();

		Mockito.when(
			_usageReportService.fetchUsageReport(
				_USAGE_REPORT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			_createUsageReport(55)
		);

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postUsageReportsRecalculateOverage(
					_USAGE_REPORT_EXTERNAL_REFERENCE_CODE, null));

		Assertions.assertEquals(
			HttpStatus.CONFLICT, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_usageReportGenerator);
	}

	@Test
	public void testPostUsageReportsRecalculateOverageThrowsNotFoundWhenMissing()
		throws Exception {

		AdminRestController adminRestController = _createController();

		ResponseStatusException responseStatusException =
			Assertions.assertThrows(
				ResponseStatusException.class,
				() -> adminRestController.postUsageReportsRecalculateOverage(
					_USAGE_REPORT_EXTERNAL_REFERENCE_CODE, null));

		Assertions.assertEquals(
			HttpStatus.NOT_FOUND, responseStatusException.getStatusCode());

		Mockito.verifyNoInteractions(_usageReportGenerator);
	}

	private AdminRestController _createController(
		BasePubsubSubscriber... basePubsubSubscribers) {

		AdminRestController adminRestController = new AdminRestController();

		ReflectionTestUtils.setField(
			adminRestController, "_basePubsubSubscribers",
			Arrays.asList(basePubsubSubscribers));
		ReflectionTestUtils.setField(
			adminRestController, "_adminPermission", _adminPermission);
		ReflectionTestUtils.setField(
			adminRestController, "_overageOrderGenerator",
			_overageOrderGenerator);

		Mockito.when(
			_overageOrderGenerator.acquireLock()
		).thenReturn(
			true
		);

		ReflectionTestUtils.setField(
			adminRestController, "_cloudNativeOktaService",
			_cloudNativeOktaService);
		ReflectionTestUtils.setField(
			adminRestController, "_usageReportGenerator",
			_usageReportGenerator);
		ReflectionTestUtils.setField(
			adminRestController, "_usageReportService", _usageReportService);
		ReflectionTestUtils.setField(
			adminRestController, "_usageSourceRegistry", _usageSourceRegistry);

		return adminRestController;
	}

	private BasePubsubSubscriber _createSubscriber(String topic) {
		BasePubsubSubscriber basePubsubSubscriber = Mockito.mock(
			BasePubsubSubscriber.class);

		Mockito.when(
			basePubsubSubscriber.getTopic()
		).thenReturn(
			topic
		);

		return basePubsubSubscriber;
	}

	private UsageReport _createUsageReport(long commerceOrderId) {
		return new UsageReport(
			new JSONObject(
			).put(
				"commerceOrderId", commerceOrderId
			).put(
				"externalReferenceCode", _USAGE_REPORT_EXTERNAL_REFERENCE_CODE
			).put(
				"id", 1L
			));
	}

	private void _denyAdminPermission() throws Exception {
		Mockito.doThrow(
			new PrincipalException()
		).when(
			_adminPermission
		).check(
			null
		);
	}

	private YearMonth _getPreviousYearMonth() {
		return YearMonth.now(
			ZoneOffset.UTC
		).minusMonths(
			1
		);
	}

	private static final String _USAGE_REPORT_EXTERNAL_REFERENCE_CODE =
		"C_USAGE_REPORT_PRJCT_001_EVENTS_MONTHLY_2026_08";

	private final AdminPermission _adminPermission = Mockito.mock(
		AdminPermission.class);
	private final CloudNativeOktaService _cloudNativeOktaService = Mockito.mock(
		CloudNativeOktaService.class);
	private final OverageOrderGenerator _overageOrderGenerator = Mockito.mock(
		OverageOrderGenerator.class);
	private final UsageReportGenerator _usageReportGenerator = Mockito.mock(
		UsageReportGenerator.class);
	private final UsageReportService _usageReportService = Mockito.mock(
		UsageReportService.class);
	private final UsageSourceRegistry _usageSourceRegistry = Mockito.mock(
		UsageSourceRegistry.class);

}