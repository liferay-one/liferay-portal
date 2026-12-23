/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.headless.admin.user.client.dto.v1_0.Account;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.ProductSpecification;
import com.liferay.headless.commerce.admin.order.client.dto.v1_0.OrderItem;
import com.liferay.one.constants.CommerceOrderItemConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.constants.LicenseVersion;
import com.liferay.one.constants.ProductSpecificationConstants;
import com.liferay.one.exception.LicenseKeyDateException;
import com.liferay.one.exception.LicenseKeyEntitlementException;
import com.liferay.one.exception.LicenseKeyValidationException;
import com.liferay.one.license.LicenseEntry;
import com.liferay.one.license.LicenseKeyExporter;
import com.liferay.one.license.LicenseKeyGenerator;
import com.liferay.one.model.ActivationKey;
import com.liferay.one.model.ActivationKeyScope;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.LicenseKey;
import com.liferay.one.model.Project;
import com.liferay.one.util.KeyedLock;
import com.liferay.petra.function.UnsafeSupplier;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.ee.license.shared.LicenseConstants;
import com.liferay.portal.kernel.util.HashMapBuilder;

import java.lang.reflect.Method;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.mockito.invocation.Invocation;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Pedro Oliveira
 */
@DisplayName("[SVC-LICENSEKEYGENERATIONSERVICE] LicenseKeyGenerationService")
public class LicenseKeyGenerationServiceTest {

	@BeforeEach
	public void setUp() throws Exception {
		_activationKeyService = Mockito.mock(ActivationKeyService.class);
		_commerceOrderItemService = Mockito.mock(
			CommerceOrderItemService.class);
		_entitlementService = Mockito.mock(EntitlementService.class);
		_licenseKeyExporter = Mockito.mock(LicenseKeyExporter.class);
		_licenseKeyGenerateFormService = Mockito.mock(
			LicenseKeyGenerateFormService.class);
		_licenseKeyGenerationService = new LicenseKeyGenerationService();
		_licenseKeyGenerator = Mockito.mock(LicenseKeyGenerator.class);
		_licenseKeyService = Mockito.mock(LicenseKeyService.class);
		_projectService = Mockito.mock(ProjectService.class);

		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_activationKeyService",
			_activationKeyService);
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_commerceOrderItemService",
			_commerceOrderItemService);
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_entitlementService",
			_entitlementService);
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_keyedLock", new KeyedLock());
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_licenseKeyExporter",
			_licenseKeyExporter);
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_licenseKeyGenerateFormService",
			_licenseKeyGenerateFormService);
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_licenseKeyGenerator",
			_licenseKeyGenerator);
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_licenseKeyService",
			_licenseKeyService);
		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_projectService", _projectService);

		Mockito.when(
			_licenseKeyGenerateFormService.isAllowComplimentary(
				Mockito.anyString())
		).thenReturn(
			true
		);

		Mockito.when(
			_entitlementService.getActiveEntitlements(
				Mockito.any(ActivationKeyScope.class))
		).thenCallRealMethod();

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.any(ActivationKeyScope.class), Mockito.anyList(),
				Mockito.anyCollection())
		).thenCallRealMethod();

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString())
		).thenReturn(
			new HashMap<>()
		);
	}

	@Test
	public void testGenerateActivationKey() throws Exception {
		_stubEntitlements(_toEntitlement(1L, 5.0), _toEntitlement(2L, 5.0));

		_stubLicensedProducts();

		ActivationKey activationKey = _stubActivationKey();

		Mockito.when(
			_licenseKeyService.addLicenseKey(
				Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
				Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
				Mockito.any(), Mockito.any(), Mockito.anyLong(),
				Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyInt(), Mockito.any(), Mockito.anyInt(),
				Mockito.anyLong(), Mockito.anyInt(), Mockito.anyInt(),
				Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			Mockito.mock(LicenseKey.class)
		);

		Assertions.assertSame(
			activationKey,
			_licenseKeyGenerationService.generateActivationKey(
				_toGenerateRequest(Arrays.asList(1L, 2L), 1L, 3)));

		Mockito.verify(
			_licenseKeyService, Mockito.times(6)
		).addLicenseKey(
			Mockito.anyLong(), Mockito.any(), Mockito.eq(7L),
			Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
			Mockito.any(), Mockito.any(), Mockito.anyLong(), Mockito.anyLong(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyInt(),
			Mockito.any(), Mockito.anyInt(), Mockito.anyLong(),
			Mockito.anyInt(), Mockito.anyInt(), Mockito.anyLong(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any()
		);

		for (long entitlementId : new long[] {1L, 2L}) {
			Mockito.verify(
				_licenseKeyService, Mockito.times(3)
			).addLicenseKey(
				Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
				Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
				Mockito.any(), Mockito.any(), Mockito.anyLong(),
				Mockito.eq(entitlementId), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.anyInt(), Mockito.any(),
				Mockito.anyInt(), Mockito.anyLong(), Mockito.anyInt(),
				Mockito.anyInt(), Mockito.anyLong(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any()
			);
		}

		Assertions.assertEquals(
			Collections.nCopies(6, "Sizing 1"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 32));
	}

	@Test
	public void testGenerateActivationKeyBundlesAnAddOnWithoutALicenseEntry()
		throws Exception {

		Entitlement leadingEntitlement = _toEntitlement(1L, 5.0, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toEntitlement(2L, 5.0, "PRDCT-DSR");

		_stubEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L, 2L), 1L));

		ArgumentCaptor<String> licenseEntryNameArgumentCaptor =
			ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> productNameArgumentCaptor =
			ArgumentCaptor.forClass(String.class);

		Mockito.verify(
			_licenseKeyGenerator, Mockito.times(2)
		).generateKey(
			Mockito.any(), licenseEntryNameArgumentCaptor.capture(),
			Mockito.any(), Mockito.anyInt(),
			productNameArgumentCaptor.capture(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.anyInt(), Mockito.anyInt(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		Assertions.assertEquals(
			Arrays.asList("DXP Backup", "DXP Backup"),
			licenseEntryNameArgumentCaptor.getAllValues());

		Assertions.assertEquals(
			Arrays.asList("DXP Backup", "Digital Sales Room"),
			productNameArgumentCaptor.getAllValues());

		Assertions.assertEquals(
			Collections.singletonList("DXP"),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 3));
		Assertions.assertEquals(
			Arrays.asList("DXP", "DSR"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 14));
	}

	@Test
	public void testGenerateActivationKeyBundlesAnAddOnWithoutAMinimumVersion()
		throws Exception {

		Entitlement leadingEntitlement = _toEntitlement(1L, 5.0, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toEntitlement(2L, 5.0, "PRDCT-DSR");

		_stubEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Arrays.asList(1L, 2L), "Description", null, "Environment",
				"backup", 0, null, null, _toProject(), null, null,
				_toServers(1), null, 1L, "DXP 2026.Q2", false));

		Assertions.assertEquals(
			Arrays.asList("DXP", "DSR"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 14));
	}

	@Test
	public void testGenerateActivationKeyBundlesNoAddOnOfAnotherOrderType()
		throws Exception {

		Entitlement leadingEntitlement = _toOrderTypeEntitlement(
			1L, 1L, CommerceOrderItemConstants.ORDER_TYPE_TEMPORARY,
			"PRDCT-DXP");
		Entitlement addOnEntitlement = _toOrderTypeEntitlement(
			2L, 2L, StringPool.BLANK, "PRDCT-DSR");

		_stubEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L, 2L), 1L));

		Assertions.assertEquals(
			Collections.singletonList(1L),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 9));
	}

	@Test
	public void testGenerateActivationKeyBundlesTheAddOnOfTheSubscriptionOrderType()
		throws Exception {

		Entitlement leadingEntitlement = _toOrderTypeEntitlement(
			1L, 1L, StringPool.BLANK, "PRDCT-DXP");
		Entitlement temporaryAddOnEntitlement = _toOrderTypeEntitlement(
			2L, 2L, CommerceOrderItemConstants.ORDER_TYPE_TEMPORARY,
			"PRDCT-DSR");
		Entitlement addOnEntitlement = _toOrderTypeEntitlement(
			2L, 3L, StringPool.BLANK, "PRDCT-DSR");

		_stubEntitlements(
			leadingEntitlement, temporaryAddOnEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L, 2L), 1L));

		Assertions.assertEquals(
			Arrays.asList(1L, 3L),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 9));
	}

	@Test
	public void testGenerateActivationKeyChargesTheSelectedKeyType()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(1L, 5.0, "PRDCT-DXP"),
			_toEntitlement(2L, 5.0, "PRDCT-DXP"),
			_toEntitlement(3L, 5.0, "PRDCT-ADDON"));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L, 3L), 2L));

		ArgumentCaptor<Long> entitlementIdArgumentCaptor =
			ArgumentCaptor.forClass(Long.class);

		Mockito.verify(
			_licenseKeyService, Mockito.times(2)
		).addLicenseKey(
			Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
			Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
			Mockito.any(), Mockito.any(), Mockito.anyLong(),
			entitlementIdArgumentCaptor.capture(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.anyInt(), Mockito.any(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.anyInt(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		Assertions.assertEquals(
			Arrays.asList(2L, 3L), entitlementIdArgumentCaptor.getAllValues());
	}

	@Test
	public void testGenerateActivationKeyChargesTheSelectedSubscriptionOfTheSameProduct()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(
				1L, 2.0, "PRDCT-DXP", 0, "2027-08-09T00:00:00Z", "backup"),
			_toEntitlement(
				2L, 3.0, "PRDCT-DXP", 0, "2027-08-09T00:00:00Z", "backup"));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L), 2L, 3));

		ArgumentCaptor<Long> entitlementIdArgumentCaptor =
			ArgumentCaptor.forClass(Long.class);

		Mockito.verify(
			_licenseKeyService, Mockito.atLeastOnce()
		).addLicenseKey(
			Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
			Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
			Mockito.any(), Mockito.any(), Mockito.anyLong(),
			entitlementIdArgumentCaptor.capture(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.anyInt(), Mockito.any(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.anyInt(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		Assertions.assertEquals(
			Arrays.asList(2L, 2L, 2L),
			entitlementIdArgumentCaptor.getAllValues());
	}

	@Test
	public void testGenerateActivationKeyChargesTheSelectedSubscriptionOfTheSameProductForAVirtualCluster()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(
				1L, 2.0, "PRDCT-DXP", 0, "2027-08-09T00:00:00Z", "production"),
			_toEntitlement(
				2L, 3.0, "PRDCT-DXP", 0, "2027-08-09T00:00:00Z", "production"));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toVirtualClusterGenerateRequest(
				Arrays.asList(1L), "production", 3, 2L));

		ArgumentCaptor<Long> entitlementIdArgumentCaptor =
			ArgumentCaptor.forClass(Long.class);

		Mockito.verify(
			_licenseKeyService, Mockito.atLeastOnce()
		).addLicenseKey(
			Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
			Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
			Mockito.any(), Mockito.any(), Mockito.anyLong(),
			entitlementIdArgumentCaptor.capture(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.anyInt(), Mockito.any(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.anyInt(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any()
		);

		Assertions.assertEquals(
			Collections.singletonList(2L),
			entitlementIdArgumentCaptor.getAllValues());
	}

	@Test
	public void testGenerateActivationKeyChecksTheActivationsOfTheSelectedSubscriptionOfTheSameProduct()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(
				1L, 2.0, "PRDCT-DXP", 0, "2027-08-09T00:00:00Z", "backup"),
			_toEntitlement(
				2L, 3.0, "PRDCT-DXP", 0, "2027-08-09T00:00:00Z", "backup"));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Arrays.asList(2L), 1L, 3)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).endsWith(
				"has 2 activations left, but 3 were requested"
			));

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyComplimentaryBundlesNothingElse()
		throws Exception {

		_stubEntitlements(
			_toProductionEntitlement(1L), _toEntitlement(2L, 5.0));

		_stubLicensedProducts();

		_stubActivationKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Arrays.asList(1L, 2L), "Description", null, "Environment",
				"complimentary", 0, null, null, _toProject(), "Load testing",
				null, _toServers(1), null, 1L, "DXP 7.4", false));

		Mockito.verify(
			_licenseKeyService, Mockito.times(1)
		).addLicenseKey(
			Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
			Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
			Mockito.any(), Mockito.any(), Mockito.anyLong(), Mockito.eq(1L),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyInt(),
			Mockito.any(), Mockito.anyInt(), Mockito.anyLong(),
			Mockito.anyInt(), Mockito.anyInt(), Mockito.anyLong(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryChecksInsideTheLock()
		throws Exception {

		List<String> events = new ArrayList<>();

		ReflectionTestUtils.setField(
			_licenseKeyGenerationService, "_keyedLock",
			new KeyedLock() {

				@Override
				public <T, E extends Throwable> T withLock(
						String key, UnsafeSupplier<T, E> unsafeSupplier)
					throws E {

					events.add("lock " + key);

					try {
						return super.withLock(key, unsafeSupplier);
					}
					finally {
						events.add("unlock " + key);
					}
				}

			});

		Mockito.when(
			_licenseKeyGenerateFormService.isAllowComplimentary(
				Mockito.anyString())
		).thenAnswer(
			invocation -> {
				events.add("isAllowComplimentary");

				return true;
			}
		);

		Mockito.doAnswer(
			invocation -> {
				events.add(
					"updateLicensingSettings " +
						Arrays.toString(invocation.getArguments()));

				return null;
			}
		).when(
			_projectService
		).updateLicensingSettings(
			Mockito.anyString(), Mockito.any(JSONObject.class)
		);

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(1));

		Assertions.assertEquals(
			Arrays.asList(
				"lock project-PROJ-1", "isAllowComplimentary",
				"updateLicensingSettings [PROJ-1, " +
					"{\"allowComplimentary\":false}]",
				"unlock project-PROJ-1"),
			events);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryDeactivatesTheKeyWhenTheProjectSettingFails()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		ActivationKey activationKey = _stubActivationKey();

		_stubAddLicenseKey();

		Mockito.doThrow(
			new RuntimeException("The project could not be updated")
		).when(
			_projectService
		).updateLicensingSettings(
			Mockito.eq("PROJ-1"), _eqAllowComplimentaryFalse()
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toComplimentaryGenerateRequest(1)));

		Mockito.verify(
			_activationKeyService
		).deactivatePartialActivationKey(
			activationKey
		);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryDoesNotOutliveTheSubscription()
		throws Exception {

		Date endDate = _toDateDaysFromNow(10);

		_stubEntitlements(
			_toProductionEntitlement(
				1L,
				endDate.toInstant(
				).toString()));

		_stubLicensedProducts();

		_stubActivationKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(1));

		Assertions.assertEquals(
			Collections.singletonList(endDate),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 2));
	}

	@Test
	public void testGenerateActivationKeyComplimentaryIgnoresTheEntitlementDuration()
		throws Exception {

		_stubEntitlements(
			_toProductionEntitlement(
				1L,
				_toDateDaysFromNow(
					90
				).toInstant(
				).toString()));

		_stubLicensedProducts();

		_stubActivationKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(1));

		Assertions.assertEquals(
			TimeUnit.DAYS.toMillis(30), _getComplimentaryTermMillis());
	}

	@Test
	public void testGenerateActivationKeyComplimentaryIsFlaggedAndTimeBoxed()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		long before = System.currentTimeMillis();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.singletonList(1L), "Description", null,
				"Environment", "complimentary", 0, null, null, _toProject(),
				"Load testing", null, _toServers(1), null, 1L, "DXP 7.4",
				false));

		ArgumentCaptor<Date> expirationDateArgumentCaptor =
			ArgumentCaptor.forClass(Date.class);
		ArgumentCaptor<Date> startDateArgumentCaptor = ArgumentCaptor.forClass(
			Date.class);

		Mockito.verify(
			_activationKeyService
		).addActivationKey(
			Mockito.anyLong(), Mockito.eq(true),
			expirationDateArgumentCaptor.capture(), Mockito.any(),
			Mockito.any(), startDateArgumentCaptor.capture(),
			Mockito.eq("complimentary")
		);

		Date expirationDate = expirationDateArgumentCaptor.getValue();

		Date startDate = startDateArgumentCaptor.getValue();

		Assertions.assertTrue(startDate.getTime() >= (before - 1000));

		Assertions.assertEquals(
			TimeUnit.DAYS.toMillis(30),
			expirationDate.getTime() - startDate.getTime());
	}

	@Test
	public void testGenerateActivationKeyComplimentaryIsSizing4()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(1));

		Assertions.assertEquals(
			Collections.singletonList("Sizing 4"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 32));
		Assertions.assertEquals(
			Collections.singletonList("Sizing 4"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 13));
		Assertions.assertEquals(
			Collections.singletonList("Sizing 4"),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 14));
	}

	@Test
	public void testGenerateActivationKeyComplimentaryKeepsTheProjectSettingWhenTheRenewalFails()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		ActivationKey activationKey = _stubActivationKey();

		_stubAddLicenseKey();

		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-9")
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"id", 99L
				).put(
					"r_projectToActivationKey_c_projectERC", "PROJ-1"
				))
		);

		Mockito.doThrow(
			new RuntimeException("The renewed key could not be deactivated")
		).when(
			_activationKeyService
		).updateActivationKeyActive(
			99L, false
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				new LicenseKeyGenerationService.GenerateRequest(
					Collections.emptyList(), "Description", null, "Environment",
					"complimentary", 0, null, null, _toProject(),
					"Load testing", "ACTVK-9", _toServers(1), null, 1L,
					"DXP 7.4", false)));

		Mockito.verify(
			_activationKeyService
		).deactivatePartialActivationKey(
			activationKey
		);

		Mockito.verify(
			_projectService, Mockito.never()
		).updateLicensingSettings(
			Mockito.anyString(), Mockito.any(JSONObject.class)
		);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryOfAPortalEntitlement()
		throws Exception {

		_stubEntitlements(
			_toLicenseKeyFamilyEntitlement(1L, null, "Portal", "production"));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(1));

		_verifyComplimentaryActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyComplimentaryReactivatesTheRenewedKeyWhenTheProjectSettingFails()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		ActivationKey activationKey = _stubActivationKey();

		_stubAddLicenseKey();

		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-9")
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"id", 99L
				).put(
					"r_projectToActivationKey_c_projectERC", "PROJ-1"
				))
		);

		Mockito.doThrow(
			new RuntimeException("The project could not be updated")
		).when(
			_projectService
		).updateLicensingSettings(
			Mockito.eq("PROJ-1"), _eqAllowComplimentaryFalse()
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				new LicenseKeyGenerationService.GenerateRequest(
					Collections.emptyList(), "Description", null, "Environment",
					"complimentary", 0, null, null, _toProject(),
					"Load testing", "ACTVK-9", _toServers(1), null, 1L,
					"DXP 7.4", false)));

		InOrder inOrder = Mockito.inOrder(_activationKeyService);

		inOrder.verify(
			_activationKeyService
		).updateActivationKeyActive(
			99L, false
		);

		inOrder.verify(
			_activationKeyService
		).deactivatePartialActivationKey(
			activationKey
		);

		inOrder.verify(
			_activationKeyService
		).updateActivationKeyActive(
			99L, true
		);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsACloudNativeEntitlement()
		throws Exception {

		_stubEntitlements(
			_toLicenseKeyFamilyEntitlement(
				1L, null, "Cloud Native", "production"));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(1)));

		Assertions.assertEquals(
			"The selected entitlement does not grant a complimentary key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsAComplimentaryEntitlement()
		throws Exception {

		_stubEntitlements(_toComplimentaryEntitlement(1L, 1.0));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(1)));

		Assertions.assertEquals(
			"The selected entitlement does not grant a complimentary key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsAMissingPurpose()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		for (String purpose : new String[] {null, "", "   "}) {
			LicenseKeyValidationException licenseKeyValidationException =
				Assertions.assertThrows(
					LicenseKeyValidationException.class,
					() -> _licenseKeyGenerationService.generateActivationKey(
						_toComplimentaryGenerateRequest(purpose, 1, null)));

			Assertions.assertEquals(
				"A complimentary key requires a purpose",
				licenseKeyValidationException.getMessage());
		}

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsANonproductionEntitlement()
		throws Exception {

		_stubEntitlements(
			_toLicenseKeyFamilyEntitlement(1L, null, "DXP", "non-production"));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(1)));

		Assertions.assertEquals(
			"The selected entitlement does not grant a complimentary key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsASecondServer()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(2)));

		Assertions.assertEquals(
			"A complimentary key covers exactly one server",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsAStartDateAfterTheSubscriptionEnd()
		throws Exception {

		_stubEntitlements(
			_toProductionEntitlement(
				1L,
				_toDateDaysFromNow(
					60
				).toInstant(
				).toString()));

		_stubLicensedProducts();

		LicenseKeyDateException licenseKeyDateException =
			Assertions.assertThrows(
				LicenseKeyDateException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(
						"Load testing", 1, _toDateDaysFromNow(90))));

		Assertions.assertEquals(
			"The start date must be before the subscription end date",
			licenseKeyDateException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsAStartDateOnTheSubscriptionEnd()
		throws Exception {

		Date endDate = _toDateDaysFromNow(60);

		_stubEntitlements(
			_toProductionEntitlement(
				1L,
				endDate.toInstant(
				).toString()));

		_stubLicensedProducts();

		LicenseKeyDateException licenseKeyDateException =
			Assertions.assertThrows(
				LicenseKeyDateException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(
						"Load testing", 1, endDate)));

		Assertions.assertEquals(
			"The start date must be before the subscription end date",
			licenseKeyDateException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsATemporaryEntitlement()
		throws Exception {

		_stubEntitlements(
			new Entitlement(
				new JSONObject(
				).put(
					"entitlementDefinitionToEntitlement",
					new JSONObject(
					).put(
						"id", 1L
					)
				).put(
					"generatesActivationKey", true
				).put(
					"id", 1L
				).put(
					"licenseKeyFamily", "DXP"
				).put(
					"licenseKeyType", "production"
				).put(
					"maxQuantity", 1.0
				).put(
					"name", "Entitlement 1"
				).put(
					"orderType", CommerceOrderItemConstants.ORDER_TYPE_TEMPORARY
				)));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(1)));

		Assertions.assertEquals(
			"A temporary subscription does not allow a complimentary key",
			licenseKeyEntitlementException.getMessage());

		Mockito.verify(
			_licenseKeyGenerateFormService, Mockito.never()
		).isAllowComplimentary(
			Mockito.any()
		);

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsAnAppEntitlement()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		Product product = _toProduct("Application", "PRDCT-APPLICATION");

		product.setProductSpecifications(
			new ProductSpecification[] {
				_toProductSpecification(
					ProductSpecificationConstants.KEY_PROJECT_ITEM_TYPE,
					ProductSpecificationConstants.PROJECT_ITEM_TYPE_APPLICATION)
			});

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(Mockito.any())
		).thenReturn(
			product
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(1)));

		Assertions.assertEquals(
			"The selected entitlement does not grant a complimentary key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsAnExpiredTerm()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		LicenseKeyDateException licenseKeyDateException =
			Assertions.assertThrows(
				LicenseKeyDateException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(
						"Load testing", 1, _toDateDaysAgo(40))));

		Assertions.assertEquals(
			"Invalid start date or expiration date",
			licenseKeyDateException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRejectsAnOverLongPurpose()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		LicenseKeyValidationException licenseKeyValidationException =
			Assertions.assertThrows(
				LicenseKeyValidationException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest("a".repeat(256), 1, null)));

		Assertions.assertEquals(
			"The purpose exceeds 255 characters",
			licenseKeyValidationException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryRethrowsTheOriginalExceptionWhenTheRollbackFails()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		ActivationKey activationKey = _stubActivationKey();

		_stubAddLicenseKey();

		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-9")
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"id", 99L
				).put(
					"r_projectToActivationKey_c_projectERC", "PROJ-1"
				))
		);

		Mockito.doThrow(
			new RuntimeException("The project could not be updated")
		).when(
			_projectService
		).updateLicensingSettings(
			Mockito.eq("PROJ-1"), _eqAllowComplimentaryFalse()
		);

		Mockito.doThrow(
			new RuntimeException("The partial key could not be deactivated")
		).when(
			_activationKeyService
		).deactivatePartialActivationKey(
			activationKey
		);

		RuntimeException runtimeException = Assertions.assertThrows(
			RuntimeException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				new LicenseKeyGenerationService.GenerateRequest(
					Collections.emptyList(), "Description", null, "Environment",
					"complimentary", 0, null, null, _toProject(),
					"Load testing", "ACTVK-9", _toServers(1), null, 1L,
					"DXP 7.4", false)));

		Assertions.assertEquals(
			"The project could not be updated", runtimeException.getMessage());

		Throwable[] suppressedThrowables = runtimeException.getSuppressed();

		Assertions.assertEquals(1, suppressedThrowables.length);
		Assertions.assertEquals(
			"The partial key could not be deactivated",
			suppressedThrowables[0].getMessage());

		Mockito.verify(
			_activationKeyService
		).updateActivationKeyActive(
			99L, true
		);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryStoresThePurpose()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest("Load testing", 1, null));

		Assertions.assertEquals(
			Collections.singletonList("{\"purpose\":\"Load testing\"}"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 4));
	}

	@Test
	public void testGenerateActivationKeyComplimentaryTurnsOffTheProjectSetting()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(1));

		Mockito.verify(
			_projectService
		).updateLicensingSettings(
			Mockito.eq("PROJ-1"), _eqAllowComplimentaryFalse()
		);
	}

	@Test
	public void testGenerateActivationKeyComplimentaryUsesTheRequestedStartDate()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		Date requestedStartDate = _toDateDaysAgo(10);

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(
				"Load testing", 1, requestedStartDate));

		ArgumentCaptor<Date> expirationDateArgumentCaptor =
			ArgumentCaptor.forClass(Date.class);
		ArgumentCaptor<Date> startDateArgumentCaptor = ArgumentCaptor.forClass(
			Date.class);

		Mockito.verify(
			_activationKeyService
		).addActivationKey(
			Mockito.anyLong(), Mockito.eq(true),
			expirationDateArgumentCaptor.capture(), Mockito.any(),
			Mockito.any(), startDateArgumentCaptor.capture(),
			Mockito.eq("complimentary")
		);

		Date expirationDate = expirationDateArgumentCaptor.getValue();

		Date startDate = startDateArgumentCaptor.getValue();

		Assertions.assertEquals(requestedStartDate, startDate);
		Assertions.assertEquals(
			TimeUnit.DAYS.toMillis(30),
			expirationDate.getTime() - startDate.getTime());
	}

	@Test
	public void testGenerateActivationKeyComplimentaryWithoutActivationsLeft()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString())
		).thenReturn(
			HashMapBuilder.put(
				1L, 1
			).build()
		);

		_licenseKeyGenerationService.generateActivationKey(
			_toComplimentaryGenerateRequest(1));

		_verifyComplimentaryActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyComplimentaryWithoutAllowComplimentary()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyGenerateFormService.isAllowComplimentary(
				Mockito.anyString())
		).thenReturn(
			false
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toComplimentaryGenerateRequest(1)));

		Assertions.assertEquals(
			"The project is not allowed to generate a complimentary key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyCutsALongProjectNameAsTheOwner()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.singletonList(1L), "Description", null,
				"Environment", "backup", 0, null, null,
				new Project(
					new JSONObject(
					).put(
						"externalReferenceCode", "PROJ-1"
					).put(
						"name", "Acme " + "A".repeat(80)
					)),
				null, null, _toServers(1), null, 1L, "DXP 2026.Q3", false));

		String owner = (String)_getInvocationArguments(
			_licenseKeyGenerator, "generateKey", 7
		).get(
			0
		);

		Assertions.assertEquals("Acme " + "A".repeat(70), owner);
	}

	@Test
	public void testGenerateActivationKeyDeactivatesThePartialActivationKey()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0));

		_stubLicensedProducts();

		ActivationKey activationKey = _stubActivationKey();

		Mockito.when(
			_licenseKeyService.addLicenseKey(
				Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
				Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
				Mockito.any(), Mockito.any(), Mockito.anyLong(),
				Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyInt(), Mockito.any(), Mockito.anyInt(),
				Mockito.anyLong(), Mockito.anyInt(), Mockito.anyInt(),
				Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenThrow(
			new RuntimeException("The license key could not be added")
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toGenerateRequest(Collections.singletonList(1L), 1L)));

		Mockito.verify(
			_activationKeyService
		).deactivatePartialActivationKey(
			activationKey
		);
	}

	@Test
	public void testGenerateActivationKeyEnterpriseBundlesNothingElse()
		throws Exception {

		_assertBundlesNothingElse(
			"enterprise", _toServerlessGenerateRequest("enterprise"));
	}

	@Test
	public void testGenerateActivationKeyFlagsComplimentaryLicenseKeys()
		throws Exception {

		_stubEntitlements(_toProductionEntitlement(1L));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.emptyList(), "Description", null, "Environment",
				"complimentary", 0, null, null, _toProject(), "Load testing",
				null, _toServers(1), null, 1L, "DXP 7.4", false));

		Mockito.verify(
			_licenseKeyService, Mockito.times(1)
		).addLicenseKey(
			Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
			Mockito.anyBoolean(), Mockito.any(), Mockito.eq(true),
			Mockito.any(), Mockito.any(), Mockito.anyLong(), Mockito.anyLong(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyInt(),
			Mockito.any(), Mockito.anyInt(), Mockito.anyLong(),
			Mockito.anyInt(), Mockito.anyInt(), Mockito.anyLong(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountGeneratesAFreeKeyWithNoActivationLeft()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubLicensedProducts();

		_stubActivationKey();

		Mockito.when(
			_licenseKeyService.getActiveUnassignedLicenseKeyCounts(
				_ACCOUNT_ID, Collections.emptyList())
		).thenReturn(
			HashMapBuilder.put(
				1L, 1
			).build()
		);

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(), _toAccountFreeGenerateRequest(null, null));

		Mockito.verify(
			_licenseKeyService
		).addLicenseKeyTypeFree(
			Mockito.eq(_ACCOUNT_ID), Mockito.eq(7L), Mockito.eq("example.com"),
			Mockito.anyLong(), Mockito.eq(1L), Mockito.any(),
			Mockito.eq("Environment"), Mockito.isNull(),
			Mockito.eq("owner@example.com"), Mockito.eq("2026.Q3"),
			Mockito.isNull(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountGeneratesTheFreeKeyOfTheOrder()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubLicensedProducts();

		_stubActivationKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(), _toAccountFreeGenerateRequest("999", null));

		Mockito.verify(
			_licenseKeyService
		).addLicenseKeyTypeFree(
			Mockito.eq(_ACCOUNT_ID), Mockito.eq(7L), Mockito.eq("example.com"),
			Mockito.anyLong(), Mockito.eq(1L), Mockito.any(),
			Mockito.eq("Environment"), Mockito.eq("999"),
			Mockito.eq("owner@example.com"), Mockito.eq("2026.Q3"),
			Mockito.isNull(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountKeepsTheDatesOfAStartedEntitlement()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			1L, "2027-08-09T00:00:00Z", 30, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			2L, "2027-08-09T00:00:00Z", 30, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(),
			_toAccountGenerateRequest(
				Arrays.asList(1L, 2L), "backup", null, 1L));

		Assertions.assertEquals(
			Collections.singletonList(
				Date.from(Instant.parse("2027-08-09T00:00:00Z"))),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 2));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.anyLong(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountRefusesAFreeKeyForAnActiveDomain()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyService.fetchActiveLicenseKeyTypeFree(
				_ACCOUNT_ID, "example.com", 0L)
		).thenReturn(
			Mockito.mock(LicenseKey.class)
		);

		Assertions.assertThrows(
			LicenseKeyEntitlementException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toAccount(), _toAccountFreeGenerateRequest(null, null)));

		Mockito.verify(
			_licenseKeyService, Mockito.never()
		).addLicenseKeyTypeFree(
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(),
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountRefusesAFreeRenewalAfterAnotherRenewal()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubLicensedProducts();

		_stubRenewedFreeActivationKey(_ACCOUNT_ID, 30);

		Mockito.when(
			_licenseKeyService.fetchActiveLicenseKeyTypeFree(
				_ACCOUNT_ID, "old.example.com,localhost", 5L)
		).thenReturn(
			Mockito.mock(LicenseKey.class)
		);

		Assertions.assertThrows(
			LicenseKeyEntitlementException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toAccount(), _toAccountFreeGenerateRequest(null, "ACTVK-9")));

		Mockito.verify(
			_licenseKeyService, Mockito.never()
		).addLicenseKeyTypeFree(
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(),
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountRefusesAFreeRenewalBeforeItsWindow()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubRenewedFreeActivationKey(_ACCOUNT_ID, 120);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toAccount(),
					_toAccountFreeGenerateRequest(null, "ACTVK-9")));

		Assertions.assertEquals(
			"A free key is renewed from 90 days before it expires",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyForAccountRefusesASecondFreeKeyOfTheOrder()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyService.getActiveUnassignedLicenseKeyCounts(
				_ACCOUNT_ID, Collections.emptyList())
		).thenReturn(
			HashMapBuilder.put(
				1L, 1
			).build()
		);

		Assertions.assertThrows(
			LicenseKeyEntitlementException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toAccount(), _toAccountFreeGenerateRequest("999", null)));

		Mockito.verify(
			_licenseKeyService, Mockito.never()
		).addLicenseKeyTypeFree(
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(),
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountRejectsAComplimentaryKey()
		throws Exception {

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toAccount(),
					_toAccountGenerateRequest(
						Collections.emptyList(), "complimentary", null, 1L)));

		Assertions.assertEquals(
			"A complimentary key requires a project",
			licenseKeyEntitlementException.getMessage());

		Mockito.verifyNoInteractions(_entitlementService);

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyForAccountRejectsARenewal()
		throws Exception {

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toAccount(),
					_toAccountGenerateRequest(
						Collections.singletonList(1L), "backup", "ACTVK-1",
						1L)));

		Assertions.assertEquals(
			"An activation key without a project cannot be renewed",
			licenseKeyEntitlementException.getMessage());

		Mockito.verifyNoInteractions(_entitlementService);

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyForAccountRejectsAnUnentitledSubscription()
		throws Exception {

		_stubUnassignedEntitlements(
			_toTrialEntitlement(1L, null, 30, "PRDCT-DXP"));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toAccount(),
					_toAccountGenerateRequest(
						Collections.singletonList(1L), "backup", null, 99L)));

		Assertions.assertEquals(
			"The account is not entitled to the selected subscription",
			licenseKeyEntitlementException.getMessage());
	}

	@Test
	public void testGenerateActivationKeyForAccountRejectsAnotherAccountsFreeKey()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubRenewedFreeActivationKey(40002L, 30);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toAccount(),
					_toAccountFreeGenerateRequest(null, "ACTVK-9")));

		Assertions.assertEquals(
			"The activation key being renewed belongs to another account",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyForAccountRenewsAFreeKey()
		throws Exception {

		_stubFreeUnassignedEntitlement();

		_stubLicensedProducts();

		_stubActivationKey();

		_stubRenewedFreeActivationKey(_ACCOUNT_ID, 30);

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(), _toAccountFreeGenerateRequest(null, "ACTVK-9"));

		Mockito.verify(
			_licenseKeyService
		).fetchActiveLicenseKeyTypeFree(
			_ACCOUNT_ID, "old.example.com,localhost", 5L
		);

		Mockito.verify(
			_licenseKeyService
		).addLicenseKeyTypeFree(
			Mockito.eq(_ACCOUNT_ID), Mockito.eq(7L),
			Mockito.eq("old.example.com,localhost"), Mockito.anyLong(),
			Mockito.eq(1L), Mockito.any(), Mockito.eq("Environment"),
			Mockito.eq("998"), Mockito.eq("old@example.com"),
			Mockito.eq("2026.Q3"), Mockito.isNull(), Mockito.any()
		);

		Mockito.verify(
			_activationKeyService
		).updateActivationKeyActive(
			99L, false
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountRestoresTheDatesOfAFailedKey()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			1L, null, 30, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			2L, null, 30, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		Mockito.doThrow(
			new RuntimeException("Unavailable")
		).when(
			_entitlementService
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(1L), Mockito.any()
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toAccount(),
				_toAccountGenerateRequest(
					Arrays.asList(1L, 2L), "backup", null, 1L)));

		Mockito.verify(
			_entitlementService
		).updateEntitlementDates(
			Mockito.isNull(), Mockito.eq(2L), Mockito.isNull()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountStartsNoBundleEntitlementWithoutADuration()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			1L, null, 30, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			2L, null, 0, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(),
			_toAccountGenerateRequest(
				Arrays.asList(1L, 2L), "backup", null, 1L));

		Mockito.verify(
			_entitlementService
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(1L), Mockito.any()
		);

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(2L), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountStartsOnlyTheUnstartedEntitlements()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			1L, null, 30, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			2L, "2027-08-09T00:00:00Z", 30, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(),
			_toAccountGenerateRequest(
				Arrays.asList(1L, 2L), "backup", null, 1L));

		Mockito.verify(
			_entitlementService
		).updateEntitlementDates(
			Mockito.eq(Instant.parse("2027-08-09T00:00:00Z")), Mockito.eq(1L),
			Mockito.any()
		);

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(2L), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountStartsTheAddOnWithTheSubscriptionDates()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			1L, "2027-08-09T00:00:00Z", 30, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			2L, null, 30, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(),
			_toAccountGenerateRequest(
				Arrays.asList(1L, 2L), "backup", null, 1L));

		Assertions.assertEquals(
			Collections.singletonList(
				Date.from(Instant.parse("2027-08-09T00:00:00Z"))),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 2));

		Mockito.verify(
			_entitlementService
		).updateEntitlementDates(
			Mockito.eq(Instant.parse("2027-08-09T00:00:00Z")), Mockito.eq(2L),
			Mockito.any()
		);

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(1L), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountStartsTheLicenseKeyDuration()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			1L, null, 30, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			2L, null, 30, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		long millis = System.currentTimeMillis();

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(),
			_toAccountGenerateRequest(
				Arrays.asList(1L, 2L), "backup", null, 1L));

		Date expirationDate = (Date)_getInvocationArguments(
			_activationKeyService, "addActivationKey", 2
		).get(
			0
		);
		Date startDate = (Date)_getInvocationArguments(
			_activationKeyService, "addActivationKey", 5
		).get(
			0
		);

		Assertions.assertEquals(
			TimeUnit.DAYS.toMillis(30),
			expirationDate.getTime() - startDate.getTime());
		Assertions.assertEquals(0, startDate.getTime() % 1000);
		Assertions.assertTrue(
			Math.abs(startDate.getTime() - millis) < TimeUnit.MINUTES.toMillis(
				1));

		for (long entitlementId : new long[] {1L, 2L}) {
			Mockito.verify(
				_entitlementService
			).updateEntitlementDates(
				expirationDate.toInstant(), entitlementId, startDate.toInstant()
			);
		}

		Assertions.assertEquals(
			Arrays.asList(expirationDate, expirationDate),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 10));
	}

	@Test
	public void testGenerateActivationKeyForAccountStartsTheSubscriptionLast()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			1L, null, 30, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			2L, null, 30, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		ActivationKey activationKey = _stubActivationKey();

		_stubAddLicenseKey();

		Mockito.doThrow(
			new RuntimeException("Unavailable")
		).when(
			_entitlementService
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(2L), Mockito.any()
		);

		Assertions.assertThrows(
			RuntimeException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toAccount(),
				_toAccountGenerateRequest(
					Arrays.asList(1L, 2L), "backup", null, 1L)));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(1L), Mockito.any()
		);

		Mockito.verify(
			_activationKeyService
		).deactivatePartialActivationKey(
			activationKey
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountUsesTheSubscriptionOfTheAddOnTrial()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			11L, 1L, "2027-08-09T00:00:00Z", "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			12L, 2L, "2027-08-09T00:00:00Z", "PRDCT-DSR");
		Entitlement otherLeadingEntitlement = _toTrialEntitlement(
			21L, 3L, null, "PRDCT-DXP");

		_stubUnassignedEntitlements(
			otherLeadingEntitlement, leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubOrderItems(12L, 100L, 11L, 12L);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(),
			_toAccountGenerateRequest(
				Arrays.asList(3L, 2L), "backup", null, 3L));

		Assertions.assertEquals(
			Collections.singletonList(
				Date.from(Instant.parse("2027-08-09T00:00:00Z"))),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 2));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.anyLong(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountUsesTheSubscriptionOfTheUnstartedAddOnTrial()
		throws Exception {

		Entitlement leadingEntitlement = _toTrialEntitlement(
			11L, 1L, null, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toTrialEntitlement(
			12L, 2L, null, "PRDCT-DSR");
		Entitlement otherLeadingEntitlement = _toTrialEntitlement(
			21L, 3L, null, "PRDCT-DXP");

		_stubUnassignedEntitlements(
			otherLeadingEntitlement, leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_stubOrderItems(12L, 100L, 11L, 12L);

		_licenseKeyGenerationService.generateActivationKey(
			_toAccount(),
			_toAccountGenerateRequest(
				Arrays.asList(3L, 2L), "backup", null, 3L));

		Mockito.verify(
			_entitlementService
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(1L), Mockito.any()
		);

		Mockito.verify(
			_entitlementService
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(2L), Mockito.any()
		);

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.eq(3L), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyForAccountUsesTheUnassignedEntitlements()
		throws Exception {

		Entitlement leadingEntitlement = _toEntitlement(1L, 5.0, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toEntitlement(2L, 5.0, "PRDCT-DSR");

		_stubUnassignedEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		ActivationKey activationKey = _stubActivationKey();

		_stubAddLicenseKey();

		Assertions.assertSame(
			activationKey,
			_licenseKeyGenerationService.generateActivationKey(
				_toAccount(),
				_toAccountGenerateRequest(
					Arrays.asList(1L, 2L), "backup", null, 1L)));

		Mockito.verify(
			_entitlementService
		).getActiveSelfServiceTrialEntitlements(
			_ACCOUNT_ID
		);

		Mockito.verify(
			_entitlementService, Mockito.never()
		).getActiveEntitlements(
			Mockito.anyString()
		);

		Mockito.verify(
			_licenseKeyService
		).getActiveUnassignedLicenseKeyCounts(
			_ACCOUNT_ID, Collections.emptyList()
		);

		Mockito.verify(
			_licenseKeyService, Mockito.never()
		).getActiveLicenseKeyCounts(
			Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString()
		);

		Assertions.assertEquals(
			Collections.singletonList(_ACCOUNT_ID),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 0));
		Assertions.assertEquals(
			Collections.singletonList(null),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 4));
		Assertions.assertEquals(
			Arrays.asList("Account One", "Account One"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 1));
		Assertions.assertEquals(
			Arrays.asList(null, null),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 30));
	}

	@Test
	public void testGenerateActivationKeyForAccountWithoutActivationsLeft()
		throws Exception {

		_stubUnassignedEntitlements(
			_toTrialEntitlement(1L, null, 30, "PRDCT-DXP"));

		Mockito.when(
			_licenseKeyService.getActiveUnassignedLicenseKeyCounts(
				_ACCOUNT_ID, Collections.emptyList())
		).thenReturn(
			HashMapBuilder.put(
				1L, 1
			).build()
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toAccount(),
					_toAccountGenerateRequest(
						Collections.singletonList(1L), "backup", null, 1L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"has 0 activations left, but 1 were requested"
			));

		_verifyNoActivationKeyAdded();

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.anyLong(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyFreeGeneratesAKeyWithNoActivationLeft()
		throws Exception {

		_stubEntitlements(
			_toEntitlementOfKeyType(1L, 1.0, "free"),
			_toEntitlementOfKeyType(2L, 5.0, "production"));

		_stubLicensedProducts();

		_stubActivationKey();

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString())
		).thenReturn(
			HashMapBuilder.put(
				1L, 1
			).build()
		);

		_licenseKeyGenerationService.generateActivationKey(
			_toFreeGenerateRequest("example.com"));

		Mockito.verify(
			_licenseKeyService
		).addLicenseKeyTypeFree(
			Mockito.anyLong(), Mockito.eq(7L), Mockito.eq("example.com"),
			Mockito.anyLong(), Mockito.eq(1L), Mockito.any(),
			Mockito.eq("Environment"), Mockito.isNull(),
			Mockito.eq("owner@example.com"), Mockito.eq("2026.Q3"),
			Mockito.eq("PROJ-1"), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyFreeMatchesTheLegacyKey()
		throws Exception {

		_stubEntitlements(
			_toEntitlementOfKeyType(1L, 5.0, "free"),
			_toEntitlementOfKeyType(2L, 5.0, "production"));

		_stubLicensedProducts();

		_stubActivationKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toFreeGenerateRequest("example.com"));

		ArgumentCaptor<Date> expirationDateArgumentCaptor =
			ArgumentCaptor.forClass(Date.class);
		ArgumentCaptor<Date> startDateArgumentCaptor = ArgumentCaptor.forClass(
			Date.class);

		Mockito.verify(
			_licenseKeyService, Mockito.times(1)
		).addLicenseKeyTypeFree(
			Mockito.anyLong(), Mockito.eq(7L), Mockito.eq("example.com"),
			Mockito.anyLong(), Mockito.eq(1L),
			expirationDateArgumentCaptor.capture(), Mockito.eq("Environment"),
			Mockito.isNull(), Mockito.eq("owner@example.com"),
			Mockito.eq("2026.Q3"), Mockito.eq("PROJ-1"),
			startDateArgumentCaptor.capture()
		);

		Date expirationDate = expirationDateArgumentCaptor.getValue();
		Date startDate = startDateArgumentCaptor.getValue();

		Assertions.assertEquals(
			LicenseKeyGenerationConstants.FREE_TIER_DURATION_DAYS,
			TimeUnit.MILLISECONDS.toDays(
				expirationDate.getTime() - startDate.getTime()));

		Mockito.verify(
			_activationKeyService
		).addActivationKey(
			Mockito.anyLong(), Mockito.eq(true), Mockito.eq(expirationDate),
			Mockito.any(), Mockito.eq("PROJ-1"), Mockito.eq(startDate),
			Mockito.eq("free")
		);

		Assertions.assertEquals(
			Collections.emptyList(),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 0));
	}

	@Test
	public void testGenerateActivationKeyFreeRejectsAMissingDomain()
		throws Exception {

		LicenseKeyValidationException licenseKeyValidationException =
			Assertions.assertThrows(
				LicenseKeyValidationException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toFreeGenerateRequest("")));

		Assertions.assertEquals(
			"No domain was given for the free key",
			licenseKeyValidationException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyFreeRejectsAPaidSubscription()
		throws Exception {

		_stubEntitlements(
			_toEntitlementOfKeyType(1L, 5.0, "production"),
			_toEntitlementOfKeyType(2L, 5.0, "free"));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toFreeGenerateRequest("example.com")));

		Assertions.assertEquals(
			"The selected entitlement does not grant a free key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyGivesAVirtualClusterKeyItsClusterNodes()
		throws Exception {

		_stubEntitlements(_toEntitlementOfKeyType(1L, 5.0, "production"));

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyGenerateFormService.fetchLicenseEntry(
				Mockito.eq("production"), Mockito.any(), Mockito.any(),
				Mockito.eq(true))
		).thenReturn(
			new LicenseEntry(
				"portal", "DXP Production (Virtual Cluster)", "virtual-cluster",
				"7.0", null)
		);

		_stubActivationKey();
		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toVirtualClusterGenerateRequest(
				Arrays.asList(1L), "production", 3, 1L));

		Assertions.assertEquals(
			Collections.singletonList(""),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 11));
		Assertions.assertEquals(
			Collections.singletonList(3),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 19));
		Assertions.assertEquals(
			Collections.singletonList(3),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 9));
		Assertions.assertEquals(
			Collections.singletonList(3),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 8));
		Assertions.assertEquals(
			Collections.singletonList("virtual-cluster"),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 6));
	}

	@Test
	public void testGenerateActivationKeyGivesAnEnterpriseKeyNoServer()
		throws Exception {

		_assertServerlessKey(
			"enterprise", "DXP Unlimited Enterprise-Wide", "Enterprise");
	}

	@Test
	public void testGenerateActivationKeyGivesAnOEMKeyNoServer()
		throws Exception {

		_assertServerlessKey("oem", "DXP OEM", "OEM");
	}

	@Test
	public void testGenerateActivationKeyIgnoresPurposeAndStartDateOfOtherKeyTypes()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.singletonList(1L), "Description", null,
				"Environment", "backup", 0, null, null, _toProject(),
				"Load testing", null, _toServers(1), _toDateDaysAgo(10), 1L,
				"DXP 7.4", false));

		Assertions.assertEquals(
			Collections.singletonList(null),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 4));

		ArgumentCaptor<Date> startDateArgumentCaptor = ArgumentCaptor.forClass(
			Date.class);

		Mockito.verify(
			_activationKeyService
		).addActivationKey(
			Mockito.anyLong(), Mockito.eq(true), Mockito.any(), Mockito.any(),
			Mockito.any(), startDateArgumentCaptor.capture(),
			Mockito.eq("backup")
		);

		Assertions.assertNull(startDateArgumentCaptor.getValue());
	}

	@Test
	public void testGenerateActivationKeyLicensesAStandaloneApp()
		throws Exception {

		Entitlement appEntitlement = _toEntitlement(2L, 5.0, "PRDCT-DSR");

		_stubEntitlements(appEntitlement);

		_stubStandaloneApp(appEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Collections.singletonList(2L), 2L));

		_assertStandaloneAppLicenseKey("production");
	}

	@Test
	public void testGenerateActivationKeyLicensesAStandaloneAppForDevelopment()
		throws Exception {

		Entitlement appEntitlement = _toEntitlement(
			2L, 5.0, "PRDCT-DSR", 0, "2027-08-09T00:00:00Z", "developer");

		_stubEntitlements(appEntitlement);

		_stubStandaloneApp(appEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.singletonList(2L), "Description", null,
				"Environment", "developer", 0, null, null, _toProject(), null,
				null, _toServers(1), null, 2L, "DXP 7.4", false));

		_assertStandaloneAppLicenseKey("developer");
	}

	@Test
	public void testGenerateActivationKeyLicensesAStandaloneAppWithoutAVersion()
		throws Exception {

		Entitlement appEntitlement = _toEntitlement(2L, 5.0, "PRDCT-DSR");

		_stubEntitlements(appEntitlement);

		_stubStandaloneApp(appEntitlement);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.singletonList(2L), "Description", null,
				"Environment", "backup", 0, null, null, _toProject(), null,
				null, _toServers(1), null, 2L, null, false));

		_assertStandaloneAppLicenseKey("production");
	}

	@Test
	public void testGenerateActivationKeyLicensesAnAddOnAsItsApp()
		throws Exception {

		Entitlement leadingEntitlement = _toEntitlement(1L, 5.0, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toEntitlement(2L, 5.0, "PRDCT-DSR");

		_stubEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		Mockito.doReturn(
			_toProduct("Digital Sales Room", "PRDCT-DSR", "dsr-app-entry-uuid")
		).when(
			_licenseKeyGenerateFormService
		).fetchProduct(
			Mockito.argThat(
				entitlement ->
					(entitlement != null) &&
					(entitlement.getEntitlementId() == 2L))
		);

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L, 2L), 1L));

		List<Object> productIds = Arrays.asList(
			LicenseConstants.PRODUCT_ID_PORTAL, "dsr-app-entry-uuid");

		Assertions.assertEquals(
			productIds,
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 5));
		Assertions.assertEquals(
			productIds,
			_getInvocationArguments(_licenseKeyExporter, "toXML", 6));
		Assertions.assertEquals(
			productIds,
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 27));

		Assertions.assertEquals(
			Arrays.asList("DXP Backup", StringPool.BLANK),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 1));
		Assertions.assertEquals(
			Arrays.asList("production", "production"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 2));

		List<Object> licenseVersions = _getInvocationArguments(
			_licenseKeyGenerator, "generateKey", 3);

		Assertions.assertEquals(
			LicenseVersion.getAppLicenseVersion(), licenseVersions.get(1));

		List<Object> productVersions = _getInvocationArguments(
			_licenseKeyGenerator, "generateKey", 6);

		Assertions.assertEquals(
			LicenseKeyGenerationConstants.APP_PRODUCT_VERSION,
			productVersions.get(1));

		List<Object> licenseKeyProductVersions = _getInvocationArguments(
			_licenseKeyService, "addLicenseKey", 29);

		Assertions.assertEquals(
			LicenseKeyGenerationConstants.APP_PRODUCT_VERSION,
			licenseKeyProductVersions.get(1));
	}

	@Test
	public void testGenerateActivationKeyLicensesTheLeadingProductOnce()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(1L, 0.0, "PRDCT-SELF-HOSTED"),
			_toEntitlement(2L, 5.0, "PRDCT-DXP"),
			_toEntitlement(3L, 5.0, "PRDCT-DSR"));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L, 3L), 2L));

		Assertions.assertEquals(
			Arrays.asList(2L, 3L),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 9));
	}

	@Test
	public void testGenerateActivationKeyLimitsAProductionKeyToOneServer()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0, "PRDCT-DXP"));

		_stubLicensedProducts();

		_stubActivationKey();
		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L), 1L, 1));

		Assertions.assertEquals(
			Collections.singletonList(1),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 10));
		Assertions.assertEquals(
			Collections.singletonList(1),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 9));
	}

	@Test
	public void testGenerateActivationKeyMakesAProductionKeyPermanent()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0, "PRDCT-DXP"));

		_stubLicensedProducts();

		_stubActivationKey();
		_stubAddLicenseKey();

		Mockito.when(
			_licenseKeyGenerateFormService.isAllowPermanentLicenses(
				Mockito.anyString())
		).thenReturn(
			true
		);

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L), 1L, 1));

		Date expirationDate = (Date)_getInvocationArguments(
			_activationKeyService, "addActivationKey", 2
		).get(
			0
		);

		Assertions.assertTrue(expirationDate.after(_toDateDaysFromNow(36499)));

		Assertions.assertEquals(
			Collections.singletonList(expirationDate),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 10));
	}

	@Test
	public void testGenerateActivationKeyOEMBundlesNothingElse()
		throws Exception {

		_assertBundlesNothingElse("oem", _toServerlessGenerateRequest("oem"));
	}

	@Test
	public void testGenerateActivationKeyRejectsAComplimentaryBundleEntitlement()
		throws Exception {

		_stubEntitlements(
			_toEntitlementOfKeyType(1L, 5.0, "backup"),
			_toComplimentaryEntitlement(2L, 1.0));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Arrays.asList(1L, 2L), 1L)));

		Assertions.assertEquals(
			"The selected entitlement grants only complimentary keys",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyRejectsAComplimentarySubscriptionEntitlement()
		throws Exception {

		_stubEntitlements(_toComplimentaryEntitlement(1L, 1.0));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Collections.singletonList(1L), 1L)));

		Assertions.assertEquals(
			"The selected entitlement does not grant a backup key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();

		Mockito.verifyNoInteractions(_licenseKeyService);
	}

	@Test
	public void testGenerateActivationKeyRejectsAFreeSubscriptionEntitlement()
		throws Exception {

		_stubEntitlements(_toEntitlementOfKeyType(1L, 5.0, "free"));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Arrays.asList(1L), 1L)));

		Assertions.assertEquals(
			"The selected entitlement does not grant a backup key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyRejectsAVirtualClusterDeveloperKey()
		throws Exception {

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toVirtualClusterGenerateRequest(
						Arrays.asList(1L), "developer", 3, 1L)));

		Assertions.assertEquals(
			"A developer key cannot be a virtual cluster key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyRejectsAVirtualClusterKeyWithoutClusterNodes()
		throws Exception {

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toVirtualClusterGenerateRequest(
						Arrays.asList(1L), "production", 0, 1L)));

		Assertions.assertEquals(
			"No cluster nodes were given for the virtual cluster key",
			licenseKeyEntitlementException.getMessage());

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyRejectsAnAddOnBeforeItsMinimumVersion()
		throws Exception {

		Entitlement leadingEntitlement = _toEntitlement(1L, 5.0, "PRDCT-DXP");
		Entitlement addOnEntitlement = _toEntitlement(2L, 5.0, "PRDCT-DSR");

		_stubEntitlements(leadingEntitlement, addOnEntitlement);

		_stubBundledProducts(addOnEntitlement, leadingEntitlement);

		_stubMinimumVersion(addOnEntitlement, "2026.Q3", "Digital Sales Room");

		_stubActivationKey();

		_stubAddLicenseKey();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					new LicenseKeyGenerationService.GenerateRequest(
						Arrays.asList(1L, 2L), "Description", null,
						"Environment", "backup", 0, null, null, _toProject(),
						null, null, _toServers(1), null, 1L, "DXP 2026.Q2",
						false)));

		Assertions.assertEquals(
			"Digital Sales Room is licensed only for version 2026.Q3 and later",
			licenseKeyEntitlementException.getMessage());

		Mockito.verifyNoInteractions(_licenseKeyGenerator);
	}

	@Test
	public void testGenerateActivationKeyRejectsAnotherAddOnWithoutALicenseEntry()
		throws Exception {

		Entitlement addOnEntitlement = _toEntitlement(2L, 5.0, "PRDCT-ADDON");

		_stubEntitlements(addOnEntitlement);

		_stubBundledProducts(
			addOnEntitlement, _toEntitlement(1L, 5.0, "PRDCT-DXP"));

		_stubActivationKey();

		_stubAddLicenseKey();

		Assertions.assertThrows(
			LicenseKeyEntitlementException.class,
			() -> _licenseKeyGenerationService.generateActivationKey(
				_toGenerateRequest(Collections.singletonList(2L), 2L)));

		Mockito.verifyNoInteractions(_licenseKeyGenerator);
	}

	@Test
	public void testGenerateActivationKeyRejectsMoreClusterNodesThanActivationsLeft()
		throws Exception {

		_stubEntitlements(_toEntitlementOfKeyType(1L, 2.0, "production"));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toVirtualClusterGenerateRequest(
						Arrays.asList(1L), "production", 3, 1L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).endsWith(
				"has 2 activations left, but 3 were requested"
			));

		_verifyNoActivationKeyAdded();
	}

	@Test
	public void testGenerateActivationKeyRenewalDiscountsAndRetires()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 1.0));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		ActivationKey renewedActivationKey = new ActivationKey(
			new JSONObject(
			).put(
				"id", 99L
			).put(
				"r_projectToActivationKey_c_projectERC", "PROJ-1"
			));

		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-9")
		).thenReturn(
			renewedActivationKey
		);

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.singletonList(1L), "Description", null,
				"Environment", "backup", 0, null, null, _toProject(), null,
				"ACTVK-9", _toServers(1), null, 1L, "DXP 7.4", false));

		Mockito.verify(
			_licenseKeyService, Mockito.times(1)
		).getActiveLicenseKeyCounts(
			Mockito.anyList(), Mockito.eq(Collections.singletonList(99L)),
			Mockito.eq("PROJ-1")
		);

		Mockito.verify(
			_activationKeyService, Mockito.times(1)
		).updateActivationKeyActive(
			99L, false
		);
	}

	@Test
	public void testGenerateActivationKeyRenewalRejectsAnotherProject()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 1.0));

		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-9")
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"id", 99L
				).put(
					"r_projectToActivationKey_c_projectERC", "PROJ-2"
				))
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					new LicenseKeyGenerationService.GenerateRequest(
						Collections.singletonList(1L), "Description", null,
						"Environment", "backup", 0, null, null, _toProject(),
						null, "ACTVK-9", _toServers(1), null, 1L, "DXP 7.4",
						false)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"belongs to another project"
			));
	}

	@Test
	public void testGenerateActivationKeySignsTheProjectNameAsTheOwner()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Collections.singletonList(1L), 1L));

		Assertions.assertEquals(
			Collections.singletonList("Project One"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 7));
		Assertions.assertEquals(
			Collections.singletonList("Project One"),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 8));
		Assertions.assertEquals(
			Collections.singletonList("Environment"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 24));
		Assertions.assertEquals(
			Collections.singletonList("Project One"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 26));
	}

	@Test
	public void testGenerateActivationKeySignsTheTrimmedProjectName()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Collections.singletonList(1L), "Description", null,
				"Environment", "backup", 0, null, null,
				new Project(
					new JSONObject(
					).put(
						"externalReferenceCode", "PROJ-1"
					).put(
						"name", " Project One "
					)),
				null, null, _toServers(1), null, 1L, "DXP 2026.Q3", false));

		Assertions.assertEquals(
			Collections.singletonList("Project One"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 0));
		Assertions.assertEquals(
			Collections.singletonList("Project One"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 7));
		Assertions.assertEquals(
			Collections.singletonList("Project One"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 1));
	}

	@Test
	public void testGenerateActivationKeyStartsNoLicenseKeyDurationForAProject()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(1L, 5.0, "PRDCT-DXP", 30, null, "backup"));

		_stubLicensedProducts();

		_stubActivationKey();
		_stubAddLicenseKey();

		Mockito.when(
			_licenseKeyGenerateFormService.isAllowPermanentLicenses(
				Mockito.anyString())
		).thenReturn(
			true
		);

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L), 1L, 1));

		Date expirationDate = (Date)_getInvocationArguments(
			_activationKeyService, "addActivationKey", 2
		).get(
			0
		);

		Assertions.assertTrue(expirationDate.after(_toDateDaysFromNow(36499)));

		Mockito.verify(
			_entitlementService, Mockito.never()
		).updateEntitlementDates(
			Mockito.any(), Mockito.anyLong(), Mockito.any()
		);
	}

	@Test
	public void testGenerateActivationKeyUsesTheSizingOfTheSubscriptionEntitlement()
		throws Exception {

		_stubEntitlements(
			_toNamedEntitlement(1L, "liferay-self-hosted-prod-sizing-3"),
			_toEntitlement(2L, 5.0));

		_stubLicensedProducts();

		_stubActivationKey();

		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L, 2L), 1L));

		Assertions.assertEquals(
			Collections.nCopies(2, "Sizing 3"),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 32));
		Assertions.assertEquals(
			Collections.nCopies(2, "Sizing 3"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 13));
		Assertions.assertEquals(
			Collections.nCopies(2, "Sizing 3"),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 14));
	}

	@Test
	public void testGenerateActivationKeyVirtualClusterBundlesNothingElse()
		throws Exception {

		_assertBundlesNothingElse(
			"production",
			_toVirtualClusterGenerateRequest(
				Arrays.asList(1L, 2L), "production", 3, 1L));
	}

	@Test
	public void testGenerateActivationKeyWithMoreActiveKeysThanActivations()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 1.0));

		Map<Long, Integer> licenseKeyCounts = HashMapBuilder.put(
			1L, 3
		).build();

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString())
		).thenReturn(
			licenseKeyCounts
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Collections.singletonList(1L), 1L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"has 0 activations left, but 1 were requested"
			));
	}

	@Test
	public void testGenerateActivationKeyWithUnentitledBundleProduct()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 1.0));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Arrays.asList(1L, 2L), 1L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"not entitled to entitlement 2"
			));
	}

	@Test
	public void testGenerateActivationKeyWithUnentitledSubscription() {
		_stubEntitlements(_toEntitlement(1L, 1.0));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Collections.singletonList(1L), 99L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"not entitled to the selected subscription"
			));
	}

	@Test
	public void testGenerateActivationKeyWithoutActivationsLeft()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 1.0));

		Map<Long, Integer> licenseKeyCounts = HashMapBuilder.put(
			1L, 1
		).build();

		Mockito.when(
			_licenseKeyService.getActiveLicenseKeyCounts(
				Mockito.anyList(), Mockito.anyCollection(), Mockito.anyString())
		).thenReturn(
			licenseKeyCounts
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Collections.singletonList(1L), 1L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"has 0 activations left, but 1 were requested"
			));
	}

	@Test
	public void testGenerateActivationKeyWithoutMaxQuantity() throws Exception {
		_stubEntitlements(_toEntitlement(1L, null));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Collections.singletonList(1L), 1L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"has 0 activations left"
			));
	}

	@Test
	public void testGenerateActivationKeyWithoutPermanentLicensesEndsWithTheSubscription()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0, "PRDCT-DXP"));

		_stubLicensedProducts();

		_stubActivationKey();
		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			_toGenerateRequest(Arrays.asList(1L), 1L, 1));

		Assertions.assertEquals(
			Collections.singletonList(
				Date.from(Instant.parse("2027-08-09T00:00:00Z"))),
			_getInvocationArguments(
				_activationKeyService, "addActivationKey", 2));
	}

	@Test
	public void testGenerateActivationKeyWithoutProduct() throws Exception {
		_stubEntitlements(_toEntitlement(1L, 1.0));

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateActivationKey(
					_toGenerateRequest(Collections.singletonList(1L), 1L)));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"No product backs entitlement 1"
			));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLAggregatesTheAddOns()
		throws Exception {

		_stubEntitlements(
			_toDeveloperEntitlement(1L, "PRDCT-DXP"),
			_toEntitlement(2L, 1.0, "PRDCT-SEARCH"));

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyGenerateFormService.fetchLicenseEntry(
				Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyBoolean())
		).thenAnswer(
			invocation -> {
				if (!Objects.equals(invocation.getArgument(1), "DXP")) {
					return null;
				}

				return new LicenseEntry(
					"portal", "DXP Development (Cluster)", "developer", "7.4",
					"7.4");
			}
		);

		Product product = new Product();

		product.setExternalReferenceCode("PRDCT-SEARCH");
		product.setName(
			HashMapBuilder.put(
				"en_US", "Search"
			).build());

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(
				Mockito.argThat(
					entitlement -> entitlement.getEntitlementId() == 2L))
		).thenReturn(
			product
		);

		Mockito.when(
			_licenseKeyGenerateFormService.isLicensedForVersion(
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			true
		);

		Mockito.when(
			_licenseKeyExporter.aggregateXMLs(Mockito.any())
		).thenReturn(
			"<licenses />"
		);

		Assertions.assertEquals(
			"<licenses />",
			_licenseKeyGenerationService.generateDeveloperLicenseXML(
				Arrays.asList(1L, 2L), "developer", "Liferay DXP", _toProject(),
				"7.4"));

		Assertions.assertEquals(
			Arrays.asList("DXP Development (Cluster)", "Search Developer"),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 2));
		Assertions.assertEquals(
			Arrays.asList("DXP Development", "Search"),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 5));

		Mockito.verify(
			_licenseKeyExporter
		).aggregateXMLs(
			Mockito.argThat(xmls -> xmls.length == 2)
		);
	}

	@Test
	public void testGenerateDeveloperLicenseXMLBundlesTheDigitalSalesRoom()
		throws Exception {

		_stubEntitlements(
			_toDeveloperEntitlement(1L, "PRDCT-DXP"),
			_toEntitlement(2L, 1.0, "PRDCT-DIGITAL-SALES-ROOM"));

		_stubLicensedProducts();

		Product product = _toProduct(
			"Digital Sales Room", "PRDCT-DIGITAL-SALES-ROOM");

		product.setProductSpecifications(
			new ProductSpecification[] {
				_toProductSpecification(
					ProductSpecificationConstants.KEY_APP_ENTRY_UUID,
					"dsr-app-entry-uuid"),
				_toProductSpecification(
					ProductSpecificationConstants.KEY_MINIMUM_DXP_VERSION,
					"2026.Q3"),
				_toProductSpecification(
					ProductSpecificationConstants.KEY_PROJECT_ITEM_TYPE,
					ProductSpecificationConstants.
						PROJECT_ITEM_TYPE_APPLICATION),
				_toProductSpecification(
					ProductSpecificationConstants.KEY_SOLUTION_TYPE,
					ProductSpecificationConstants.SOLUTION_TYPE_DSR)
			});

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(
				Mockito.argThat(
					entitlement -> entitlement.getEntitlementId() == 2L))
		).thenReturn(
			product
		);

		Mockito.when(
			_licenseKeyGenerateFormService.isLicensedForVersion(
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			true
		);

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Arrays.asList(1L, 2L), "developer", "Liferay DXP", _toProject(),
			"7.4");

		Assertions.assertEquals(
			Arrays.asList(
				LicenseConstants.PRODUCT_ID_PORTAL, "dsr-app-entry-uuid"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 5));

		Mockito.verify(
			_licenseKeyGenerateFormService
		).isLicensedForVersion(
			Mockito.any(), Mockito.eq("2026.Q3"), Mockito.eq("7.4")
		);
	}

	@Test
	public void testGenerateDeveloperLicenseXMLExpiresWithTheEntitlement()
		throws Exception {

		_stubEntitlements(_toDeveloperEntitlement(1L, "PRDCT-DXP"));

		_stubLicensedProducts();

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Liferay DXP", _toProject(),
			"7.4");

		Assertions.assertEquals(
			Collections.singletonList(
				Date.from(Instant.parse("2027-08-09T00:00:00Z"))),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 21));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLGivesHTTPSessions()
		throws Exception {

		_stubEntitlements(_toDeveloperEntitlement(1L, "PRDCT-DXP"));

		_stubLicensedProducts();

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Liferay DXP", _toProject(),
			"7.4");

		Assertions.assertEquals(
			Collections.singletonList(
				LicenseKeyGenerationConstants.DEVELOPER_MAX_HTTP_SESSIONS),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 10));
		Assertions.assertEquals(
			Collections.singletonList(
				LicenseKeyGenerationConstants.DEVELOPER_MAX_HTTP_SESSIONS),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 11));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLHasNoSizing() throws Exception {
		_stubEntitlements(_toDeveloperEntitlement(1L, "PRDCT-DXP"));

		_stubLicensedProducts();

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Liferay DXP", _toProject(),
			"7.4");

		Assertions.assertEquals(
			Collections.singletonList(StringPool.BLANK),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 13));
		Assertions.assertEquals(
			Collections.singletonList(StringPool.BLANK),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 14));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLLicensesAStandaloneAppOnAnyVersion()
		throws Exception {

		Entitlement appEntitlement = _toDeveloperEntitlement(2L, "PRDCT-DSR");

		_stubEntitlements(appEntitlement);

		_stubStandaloneApp(appEntitlement);

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Digital Sales Room",
			_toProject(), "7.3");

		Assertions.assertEquals(
			Collections.singletonList("dsr-app-entry-uuid"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 5));
		Assertions.assertEquals(
			Collections.singletonList(
				LicenseKeyGenerationConstants.APP_PRODUCT_VERSION),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 6));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLLicensesAStandaloneAppWithoutAVersion()
		throws Exception {

		Entitlement appEntitlement = _toDeveloperEntitlement(2L, "PRDCT-DSR");

		_stubEntitlements(appEntitlement);

		_stubStandaloneApp(appEntitlement);

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Digital Sales Room",
			_toProject(), null);

		Assertions.assertEquals(
			Collections.singletonList("dsr-app-entry-uuid"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 5));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLLicensesAnAddOnAsItsApp()
		throws Exception {

		_stubEntitlements(
			_toDeveloperEntitlement(1L, "PRDCT-DXP"),
			_toEntitlement(2L, 1.0, "PRDCT-CONTENT-MARKETING"));

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(
				Mockito.argThat(
					entitlement -> entitlement.getEntitlementId() == 2L))
		).thenReturn(
			_toProduct(
				"Content Marketing Platform", "PRDCT-CONTENT-MARKETING",
				"cmp-app-entry-uuid")
		);

		Mockito.when(
			_licenseKeyGenerateFormService.isLicensedForVersion(
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			true
		);

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Arrays.asList(1L, 2L), "developer", "Liferay DXP", _toProject(),
			"7.4");

		List<Object> productIds = Arrays.asList(
			LicenseConstants.PRODUCT_ID_PORTAL, "cmp-app-entry-uuid");

		Assertions.assertEquals(
			productIds,
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 5));
		Assertions.assertEquals(
			productIds,
			_getInvocationArguments(_licenseKeyExporter, "toXML", 6));

		Assertions.assertEquals(
			Arrays.asList(
				"7.4", LicenseKeyGenerationConstants.APP_PRODUCT_VERSION),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 6));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLLicensesCloudNativeAsDXP()
		throws Exception {

		_stubEntitlements(_toDeveloperEntitlement(1L, "PRDCT-CLOUD-NATIVE"));

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyGenerateFormService.fetchLicenseEntry(
				Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyBoolean())
		).thenAnswer(
			invocation -> {
				if (!Objects.equals(invocation.getArgument(1), "DXP")) {
					return null;
				}

				return new LicenseEntry(
					"portal", "DXP Development", "developer", "2026.Q3",
					"2026.Q3");
			}
		);

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Cloud Native", _toProject(),
			"2026.Q3");

		Assertions.assertEquals(
			Collections.singletonList("DXP Development"),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 2));
		Assertions.assertEquals(
			Collections.singletonList("DXP Development"),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 5));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLMinimumVersion()
		throws Exception {

		_stubEntitlements(_toDeveloperEntitlement(1L, "PRDCT-DXP"));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Collections.emptyList(), "developer", "Liferay DXP",
					_toProject(), "6.2"));

		String message = licenseKeyEntitlementException.getMessage();

		Assertions.assertTrue(message.contains("minimum version is 7.0"));

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Liferay DXP", _toProject(),
			"7.0");
		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Liferay DXP", _toProject(),
			"7.3");

		Assertions.assertEquals(
			Arrays.asList(5, 6),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 3));
		Assertions.assertEquals(
			Arrays.asList("7.0", "7.3"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 6));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLRejectsADXPKeyWithoutAVersion()
		throws Exception {

		_stubEntitlements(_toDeveloperEntitlement(1L, "PRDCT-DXP"));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Collections.emptyList(), "developer", "Liferay DXP",
					_toProject(), null));

		Assertions.assertEquals(
			"No version was given for the developer key",
			licenseKeyEntitlementException.getMessage());
	}

	@Test
	public void testGenerateDeveloperLicenseXMLRejectsAProductWithoutAnEntitlementOfTheKeyType()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(1L, 1.0, "PRDCT-DXP"),
			_toComplimentaryEntitlement(2L, 1.0));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Collections.emptyList(), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"not entitled to Liferay DXP"
			));

		Mockito.verifyNoInteractions(_licenseKeyGenerator);
	}

	@Test
	public void testGenerateDeveloperLicenseXMLRejectsAnAddOnNotEntitled()
		throws Exception {

		_stubEntitlements(_toDeveloperEntitlement(1L, "PRDCT-DXP"));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Collections.singletonList(9L), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"not entitled to entitlement 9"
			));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLRejectsAnAddOnNotLicensedForTheVersion()
		throws Exception {

		_stubEntitlements(
			_toDeveloperEntitlement(1L, "PRDCT-DXP"),
			_toEntitlement(2L, 1.0, "PRDCT-SEARCH"));

		_stubLicensedProducts();

		_stubDeveloperBundleProduct(2L, "PRDCT-SEARCH", "Search");

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Arrays.asList(1L, 2L), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"Search is not licensed for version 7.4"
			));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLRejectsAnApp() throws Exception {
		_stubEntitlements(
			_toDeveloperEntitlement(1L, "PRDCT-DXP"),
			_toEntitlement(2L, 1.0, "PRDCT-TEST-APP"));

		_stubLicensedProducts();

		Product product = new Product();

		product.setExternalReferenceCode("PRDCT-TEST-APP");
		product.setName(
			HashMapBuilder.put(
				"en_US", "Test App"
			).build());

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey("project-item-type");
		productSpecification.setValue(
			HashMapBuilder.put(
				"en_US", "application"
			).build());

		product.setProductSpecifications(
			new ProductSpecification[] {productSpecification});

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(
				Mockito.argThat(
					entitlement -> entitlement.getEntitlementId() == 2L))
		).thenReturn(
			product
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Arrays.asList(1L, 2L), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertEquals(
			"Entitlement 2 is for a Marketplace app and cannot be bundled " +
				"with a developer key",
			licenseKeyEntitlementException.getMessage());
	}

	@Test
	public void testGenerateDeveloperLicenseXMLRejectsAnEntitlementWithoutAnEndDate()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(1L, 1.0, "PRDCT-DXP", 0, null, "developer"));

		_stubLicensedProducts();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Collections.emptyList(), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertEquals(
			"Entitlement Entitlement 1 has no end date or license key " +
				"duration, so no key can be generated for it",
			licenseKeyEntitlementException.getMessage());

		Mockito.verifyNoInteractions(_licenseKeyGenerator);
	}

	@Test
	public void testGenerateDeveloperLicenseXMLRejectsAnotherLeadingProduct()
		throws Exception {

		_stubEntitlements(
			_toDeveloperEntitlement(1L, "PRDCT-DXP"),
			_toEntitlement(2L, 1.0, "PRDCT-PORTAL"));

		_stubLicensedProducts();

		_stubDeveloperBundleProduct(2L, "PRDCT-PORTAL", "Portal");

		Mockito.when(
			_licenseKeyGenerateFormService.isLicensedForVersion(
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			true
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Arrays.asList(1L, 2L), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"another leading product"
			));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLTakesItsTermFromTheDefinition()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(
				1L, 1.0, "PRDCT-DXP", 90, "2027-08-09T00:00:00Z", "developer"));

		_stubLicensedProducts();

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Liferay DXP", _toProject(),
			"7.4");

		ArgumentCaptor<Date> startDateArgumentCaptor = ArgumentCaptor.forClass(
			Date.class);
		ArgumentCaptor<Date> expirationDateArgumentCaptor =
			ArgumentCaptor.forClass(Date.class);

		Mockito.verify(
			_licenseKeyGenerator
		).generateKey(
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyInt(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.anyInt(), Mockito.anyInt(), Mockito.anyInt(),
			Mockito.anyLong(), Mockito.anyLong(), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
			Mockito.any(), startDateArgumentCaptor.capture(),
			expirationDateArgumentCaptor.capture()
		);

		Date startDate = startDateArgumentCaptor.getValue();
		Date expirationDate = expirationDateArgumentCaptor.getValue();

		Assertions.assertEquals(
			90,
			TimeUnit.MILLISECONDS.toDays(
				expirationDate.getTime() - startDate.getTime()));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLUsesTheDeveloperClusterEntitlement()
		throws Exception {

		_stubEntitlements(
			_toDeveloperEntitlement(1L, "PRDCT-DXP"),
			_toEntitlement(
				2L, 1.0, "PRDCT-DXP", 45, "2027-08-09T00:00:00Z",
				"developer-cluster"));

		_stubLicensedProducts();

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer-cluster", "Liferay DXP",
			_toProject(), "7.4");

		Date startDate = (Date)_getInvocationArguments(
			_licenseKeyGenerator, "generateKey", 20
		).get(
			0
		);
		Date expirationDate = (Date)_getInvocationArguments(
			_licenseKeyGenerator, "generateKey", 21
		).get(
			0
		);

		Assertions.assertEquals(
			TimeUnit.DAYS.toMillis(45),
			expirationDate.getTime() - startDate.getTime());
	}

	@Test
	public void testGenerateDeveloperLicenseXMLUsesTheEntitlementOfTheKeyType()
		throws Exception {

		_stubEntitlements(
			_toEntitlement(
				1L, 1.0, "PRDCT-DXP", 30, "2027-08-09T00:00:00Z",
				"complimentary"),
			_toEntitlement(
				2L, 1.0, "PRDCT-DXP", 0, "2027-03-31T00:00:00Z", "developer"));

		_stubLicensedProducts();

		_licenseKeyGenerationService.generateDeveloperLicenseXML(
			Collections.emptyList(), "developer", "Liferay DXP", _toProject(),
			"7.4");

		Assertions.assertEquals(
			Collections.singletonList(
				Date.from(Instant.parse("2027-03-31T00:00:00Z"))),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 21));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLWithoutEntitledProduct() {
		_stubEntitlements();

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Collections.emptyList(), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"not entitled to Liferay DXP"
			));
	}

	@Test
	public void testGenerateDeveloperLicenseXMLWithoutGeneratesActivationKey()
		throws Exception {

		_stubEntitlements(_toEntitlement(1L, 5.0));

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyGenerateFormService.grantsLicense(Mockito.any())
		).thenReturn(
			false
		);

		LicenseKeyEntitlementException licenseKeyEntitlementException =
			Assertions.assertThrows(
				LicenseKeyEntitlementException.class,
				() -> _licenseKeyGenerationService.generateDeveloperLicenseXML(
					Collections.emptyList(), "developer", "Liferay DXP",
					_toProject(), "7.4"));

		Assertions.assertTrue(
			licenseKeyEntitlementException.getMessage(
			).contains(
				"not entitled to Liferay DXP"
			));
	}

	private void _assertBundlesNothingElse(
			String keyType,
			LicenseKeyGenerationService.GenerateRequest generateRequest)
		throws Exception {

		_stubEntitlements(
			_toEntitlementOfKeyType(1L, 5.0, keyType), _toEntitlement(2L, 5.0));

		_stubLicensedProducts();

		_stubActivationKey();
		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(generateRequest);

		Assertions.assertEquals(
			Collections.singletonList(1L),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 9));
	}

	private void _assertServerlessKey(
			String keyType, String licenseEntryName, String serverId)
		throws Exception {

		_stubEntitlements(_toEntitlementOfKeyType(1L, 1.0, keyType));

		_stubLicensedProducts();

		Mockito.when(
			_licenseKeyGenerateFormService.fetchLicenseEntry(
				Mockito.eq(keyType), Mockito.any(), Mockito.any(),
				Mockito.eq(false))
		).thenReturn(
			new LicenseEntry("portal", licenseEntryName, keyType, "7.4", "7.4")
		);

		_stubActivationKey();
		_stubAddLicenseKey();

		_licenseKeyGenerationService.generateActivationKey(
			new LicenseKeyGenerationService.GenerateRequest(
				Arrays.asList(1L), "Description", null, "Environment", keyType,
				0, null, null, _toProject(), null, null,
				Collections.emptyList(), null, 1L, "2026.Q3", false));

		Assertions.assertEquals(
			Collections.singletonList(""),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 11));
		Assertions.assertEquals(
			Collections.singletonList(serverId),
			_getInvocationArguments(_licenseKeyService, "addLicenseKey", 31));
		Assertions.assertEquals(
			Collections.singletonList(""),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 16));
		Assertions.assertEquals(
			Collections.singletonList(serverId),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 19));
		Assertions.assertEquals(
			Collections.singletonList(serverId),
			_getInvocationArguments(_licenseKeyExporter, "toXML", 20));
	}

	private void _assertStandaloneAppLicenseKey(String licenseType) {
		Assertions.assertEquals(
			Collections.singletonList(StringPool.BLANK),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 1));
		Assertions.assertEquals(
			Collections.singletonList(licenseType),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 2));
		Assertions.assertEquals(
			Collections.singletonList(LicenseVersion.getAppLicenseVersion()),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 3));
		Assertions.assertEquals(
			Collections.singletonList("Digital Sales Room"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 4));
		Assertions.assertEquals(
			Collections.singletonList("dsr-app-entry-uuid"),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 5));
		Assertions.assertEquals(
			Collections.singletonList(
				LicenseKeyGenerationConstants.APP_PRODUCT_VERSION),
			_getInvocationArguments(_licenseKeyGenerator, "generateKey", 6));
	}

	private JSONObject _eqAllowComplimentaryFalse() {
		return Mockito.argThat(
			jsonObject -> jsonObject.similar(
				new JSONObject(
				).put(
					"allowComplimentary", false
				)));
	}

	private long _getComplimentaryTermMillis() {
		Date expirationDate = (Date)_getInvocationArguments(
			_activationKeyService, "addActivationKey", 2
		).get(
			0
		);
		Date startDate = (Date)_getInvocationArguments(
			_activationKeyService, "addActivationKey", 5
		).get(
			0
		);

		return expirationDate.getTime() - startDate.getTime();
	}

	private List<Object> _getInvocationArguments(
		Object mock, String methodName, int index) {

		List<Object> arguments = new ArrayList<>();

		for (Invocation invocation :
				Mockito.mockingDetails(
					mock
				).getInvocations()) {

			Method method = invocation.getMethod();

			if (!methodName.equals(method.getName())) {
				continue;
			}

			arguments.add(invocation.getArgument(index));
		}

		return arguments;
	}

	private ActivationKey _stubActivationKey() throws Exception {
		ActivationKey activationKey = new ActivationKey(
			new JSONObject(
			).put(
				"id", 7L
			));

		Mockito.when(
			_activationKeyService.addActivationKey(
				Mockito.anyLong(), Mockito.anyBoolean(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			activationKey
		);

		return activationKey;
	}

	private void _stubAddLicenseKey() throws Exception {
		Mockito.when(
			_licenseKeyService.addLicenseKey(
				Mockito.anyLong(), Mockito.any(), Mockito.anyLong(),
				Mockito.anyBoolean(), Mockito.any(), Mockito.anyBoolean(),
				Mockito.any(), Mockito.any(), Mockito.anyLong(),
				Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyInt(), Mockito.any(), Mockito.anyInt(),
				Mockito.anyLong(), Mockito.anyInt(), Mockito.anyInt(),
				Mockito.anyLong(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.any(), Mockito.any(), Mockito.any())
		).thenReturn(
			Mockito.mock(LicenseKey.class)
		);
	}

	private void _stubBundledProducts(
			Entitlement addOnEntitlement, Entitlement leadingEntitlement)
		throws Exception {

		Map<Long, Product> products = HashMapBuilder.put(
			addOnEntitlement.getEntitlementId(),
			_toProduct("Digital Sales Room", "PRDCT-DSR")
		).put(
			leadingEntitlement.getEntitlementId(),
			_toProduct("DXP", "PRDCT-DXP")
		).build();

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(Mockito.any())
		).thenAnswer(
			invocation -> {
				Entitlement entitlement = invocation.getArgument(0);

				return products.get(entitlement.getEntitlementId());
			}
		);

		Mockito.when(
			_licenseKeyGenerateFormService.grantsLicense(Mockito.any())
		).thenReturn(
			true
		);

		Mockito.when(
			_licenseKeyGenerateFormService.fetchLicenseEntry(
				Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyBoolean())
		).thenAnswer(
			invocation -> {
				if (!Objects.equals(invocation.getArgument(1), "DXP")) {
					return null;
				}

				return new LicenseEntry(
					"portal", "DXP Backup", "production", "7.4", "7.4");
			}
		);
	}

	private void _stubDeveloperBundleProduct(
			long entitlementId, String externalReferenceCode, String name)
		throws Exception {

		Product product = new Product();

		product.setExternalReferenceCode(externalReferenceCode);
		product.setName(
			HashMapBuilder.put(
				"en_US", name
			).build());

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(
				Mockito.argThat(
					entitlement ->
						entitlement.getEntitlementId() == entitlementId))
		).thenReturn(
			product
		);
	}

	private void _stubEntitlements(Entitlement... entitlements) {
		try {
			Mockito.when(
				_entitlementService.getActiveEntitlements(Mockito.anyString())
			).thenReturn(
				Arrays.asList(entitlements)
			);
		}
		catch (Exception exception) {
			throw new RuntimeException(exception);
		}
	}

	private void _stubFreeUnassignedEntitlement() throws Exception {
		Mockito.when(
			_entitlementService.getActiveUnassignedEntitlements(_ACCOUNT_ID)
		).thenReturn(
			Collections.singletonList(_toEntitlementOfKeyType(1L, 1.0, "free"))
		);
	}

	private void _stubLicensedProducts() throws Exception {
		Product product = new Product();

		product.setExternalReferenceCode("PRDCT-DXP");
		product.setName(
			HashMapBuilder.put(
				"en_US", "DXP"
			).build());

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(Mockito.any())
		).thenReturn(
			product
		);

		Mockito.when(
			_licenseKeyGenerateFormService.grantsLicense(Mockito.any())
		).thenReturn(
			true
		);

		Mockito.when(
			_licenseKeyGenerateFormService.fetchLicenseEntry(
				Mockito.any(), Mockito.any(), Mockito.any(),
				Mockito.anyBoolean())
		).thenReturn(
			new LicenseEntry("portal", "DXP Backup", "production", "7.4", "7.4")
		);
	}

	private void _stubMinimumVersion(
			Entitlement entitlement, String minimumVersion, String name)
		throws Exception {

		Product product = _toProduct(
			name, entitlement.getSkuExternalReferenceCode());

		product.setProductSpecifications(
			new ProductSpecification[] {
				_toProductSpecification(
					ProductSpecificationConstants.KEY_MINIMUM_DXP_VERSION,
					minimumVersion)
			});

		Mockito.doReturn(
			product
		).when(
			_licenseKeyGenerateFormService
		).fetchProduct(
			Mockito.argThat(
				argument ->
					(argument != null) &&
					(argument.getEntitlementId() ==
						entitlement.getEntitlementId()))
		);
	}

	private void _stubOrderItems(
			long addOnOrderItemId, long orderId, long... orderItemIds)
		throws Exception {

		OrderItem addOnOrderItem = new OrderItem();

		addOnOrderItem.setId(addOnOrderItemId);
		addOnOrderItem.setOrderId(orderId);

		Mockito.when(
			_commerceOrderItemService.fetchCommerceOrderItem(addOnOrderItemId)
		).thenReturn(
			addOnOrderItem
		);

		List<OrderItem> orderItems = new ArrayList<>();

		for (long orderItemId : orderItemIds) {
			OrderItem orderItem = new OrderItem();

			orderItem.setId(orderItemId);
			orderItem.setOrderId(orderId);

			orderItems.add(orderItem);
		}

		Mockito.when(
			_commerceOrderItemService.getCommerceOrderItems(orderId)
		).thenReturn(
			orderItems
		);
	}

	private void _stubRenewedFreeActivationKey(
			long accountEntryId, int daysUntilEnd)
		throws Exception {

		Mockito.when(
			_activationKeyService.fetchActivationKey("ACTVK-9")
		).thenReturn(
			new ActivationKey(
				new JSONObject(
				).put(
					"endDate",
					_toDateDaysFromNow(
						daysUntilEnd
					).toInstant(
					).toString()
				).put(
					"id", 99L
				).put(
					"r_accountEntryToActivationKey_accountEntryId",
					accountEntryId
				).put(
					"type", "free"
				))
		);

		Mockito.when(
			_licenseKeyService.getLicenseKeysByActivationKeyId(99L)
		).thenReturn(
			Collections.singletonList(
				new LicenseKey(
					new JSONObject(
					).put(
						"domains", "old.example.com,localhost"
					).put(
						"id", 5L
					).put(
						"licenseType", "free"
					).put(
						"orderId", "998"
					).put(
						"owner", "old@example.com"
					)))
		);
	}

	private void _stubStandaloneApp(Entitlement appEntitlement)
		throws Exception {

		Mockito.when(
			_licenseKeyGenerateFormService.fetchProduct(appEntitlement)
		).thenReturn(
			_toProduct("Digital Sales Room", "PRDCT-DSR", "dsr-app-entry-uuid")
		);

		Mockito.when(
			_licenseKeyGenerateFormService.grantsLicense(Mockito.any())
		).thenReturn(
			true
		);
	}

	private void _stubUnassignedEntitlements(Entitlement... entitlements)
		throws Exception {

		Mockito.when(
			_entitlementService.getActiveSelfServiceTrialEntitlements(
				_ACCOUNT_ID)
		).thenReturn(
			Arrays.asList(entitlements)
		);
	}

	private Account _toAccount() {
		Account account = new Account();

		account.setId(_ACCOUNT_ID);
		account.setName("Account One");

		return account;
	}

	private LicenseKeyGenerationService.GenerateRequest
		_toAccountFreeGenerateRequest(
			String orderId, String renewedActivationKeyExternalReferenceCode) {

		return new LicenseKeyGenerationService.GenerateRequest(
			Collections.singletonList(1L), null, "example.com", "Environment",
			"free", 0, orderId, "owner@example.com", null, null,
			renewedActivationKeyExternalReferenceCode, Collections.emptyList(),
			null, 1L, "2026.Q3", false);
	}

	private LicenseKeyGenerationService.GenerateRequest
		_toAccountGenerateRequest(
			List<Long> bundleEntitlementIds, String keyType,
			String renewedActivationKeyExternalReferenceCode,
			long subscriptionEntitlementId) {

		return new LicenseKeyGenerationService.GenerateRequest(
			bundleEntitlementIds, "Description", null, "Environment", keyType,
			0, null, null, null, null,
			renewedActivationKeyExternalReferenceCode, _toServers(1), null,
			subscriptionEntitlementId, "DXP 2026.Q3", false);
	}

	private Entitlement _toComplimentaryEntitlement(
		long entitlementId, Double maxQuantity) {

		return _toEntitlementOfKeyType(
			entitlementId, maxQuantity, "complimentary", 30, null);
	}

	private LicenseKeyGenerationService.GenerateRequest
		_toComplimentaryGenerateRequest(int serverCount) {

		return _toComplimentaryGenerateRequest(
			"Load testing", serverCount, null);
	}

	private LicenseKeyGenerationService.GenerateRequest
		_toComplimentaryGenerateRequest(
			String purpose, int serverCount, Date startDate) {

		return new LicenseKeyGenerationService.GenerateRequest(
			Collections.emptyList(), "Description", null, "Environment",
			"complimentary", 0, null, null, _toProject(), purpose, null,
			_toServers(serverCount), startDate, 1L, "DXP 7.4", false);
	}

	private Date _toDateDaysAgo(int days) {
		return new Date(
			(System.currentTimeMillis() / 1000 * 1000) -
				TimeUnit.DAYS.toMillis(days));
	}

	private Date _toDateDaysFromNow(int days) {
		return new Date(
			(System.currentTimeMillis() / 1000 * 1000) +
				TimeUnit.DAYS.toMillis(days));
	}

	private Entitlement _toDeveloperEntitlement(
		long entitlementId, String skuExternalReferenceCode) {

		return _toEntitlement(
			entitlementId, 1.0, skuExternalReferenceCode, 0,
			"2027-08-09T00:00:00Z", "developer");
	}

	private Entitlement _toEntitlement(long entitlementId, Double maxQuantity) {
		JSONObject jsonObject = new JSONObject(
		).put(
			"entitlementDefinitionToEntitlement",
			new JSONObject(
			).put(
				"id", entitlementId
			)
		).put(
			"generatesActivationKey", true
		).put(
			"id", entitlementId
		).put(
			"licenseKeyType", "backup"
		).put(
			"name", "Entitlement " + entitlementId
		);

		if (maxQuantity != null) {
			jsonObject.put("maxQuantity", maxQuantity);
		}

		return new Entitlement(jsonObject);
	}

	private Entitlement _toEntitlement(
		long entitlementId, Double maxQuantity,
		String skuExternalReferenceCode) {

		return _toEntitlement(
			entitlementId, maxQuantity, skuExternalReferenceCode, 0,
			"2027-08-09T00:00:00Z", "backup");
	}

	private Entitlement _toEntitlement(
		long entitlementId, Double maxQuantity, String skuExternalReferenceCode,
		int licenseKeyDurationDays, String endDate, String licenseKeyType) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"entitlementDefinitionToEntitlement",
			new JSONObject(
			).put(
				"id", entitlementId
			).put(
				"licenseKeyDurationDays", licenseKeyDurationDays
			)
		).put(
			"generatesActivationKey", true
		).put(
			"id", entitlementId
		).put(
			"licenseKeyFamily",
			_licenseKeyFamilies.get(skuExternalReferenceCode)
		).put(
			"name", "Entitlement " + entitlementId
		).put(
			"skuExternalReferenceCode", skuExternalReferenceCode
		);

		if (licenseKeyType != null) {
			jsonObject.put("licenseKeyType", licenseKeyType);
		}

		if (endDate != null) {
			jsonObject.put("endDate", endDate);
		}

		if (maxQuantity != null) {
			jsonObject.put("maxQuantity", maxQuantity);
		}

		return new Entitlement(jsonObject);
	}

	private Entitlement _toEntitlementOfKeyType(
		long entitlementId, Double maxQuantity, String licenseKeyType) {

		return _toEntitlementOfKeyType(
			entitlementId, maxQuantity, licenseKeyType, 0, null);
	}

	private Entitlement _toEntitlementOfKeyType(
		long entitlementId, Double maxQuantity, String licenseKeyType,
		int licenseKeyDurationDays, String endDate) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"entitlementDefinitionToEntitlement",
			new JSONObject(
			).put(
				"id", entitlementId
			).put(
				"licenseKeyDurationDays", licenseKeyDurationDays
			)
		).put(
			"generatesActivationKey", true
		).put(
			"id", entitlementId
		).put(
			"licenseKeyType", licenseKeyType
		).put(
			"name", "Entitlement " + entitlementId
		);

		if (endDate != null) {
			jsonObject.put("endDate", endDate);
		}

		if (maxQuantity != null) {
			jsonObject.put("maxQuantity", maxQuantity);
		}

		return new Entitlement(jsonObject);
	}

	private LicenseKeyGenerationService.GenerateRequest _toFreeGenerateRequest(
		String domains) {

		return new LicenseKeyGenerationService.GenerateRequest(
			Arrays.asList(1L, 2L), null, domains, "Environment", "free", 0,
			null, "owner@example.com", _toProject(), null, null,
			Collections.emptyList(), null, 1L, "2026.Q3", false);
	}

	private LicenseKeyGenerationService.GenerateRequest _toGenerateRequest(
		List<Long> bundleEntitlementIds, long subscriptionEntitlementId) {

		return _toGenerateRequest(
			bundleEntitlementIds, subscriptionEntitlementId, 1);
	}

	private LicenseKeyGenerationService.GenerateRequest _toGenerateRequest(
		List<Long> bundleEntitlementIds, long subscriptionEntitlementId,
		int serverCount) {

		return new LicenseKeyGenerationService.GenerateRequest(
			bundleEntitlementIds, "Description", null, "Environment", "backup",
			0, null, null, _toProject(), null, null, _toServers(serverCount),
			null, subscriptionEntitlementId, "DXP 2026.Q3", false);
	}

	private Entitlement _toLicenseKeyFamilyEntitlement(
		long entitlementId, String endDate, String licenseKeyFamily,
		String licenseKeyType) {

		// The entitlement definition duration does not apply to a
		// complimentary key, so it is set to a value that a test would notice

		JSONObject jsonObject = new JSONObject(
		).put(
			"entitlementDefinitionToEntitlement",
			new JSONObject(
			).put(
				"id", entitlementId
			).put(
				"licenseKeyDurationDays", 365
			)
		).put(
			"generatesActivationKey", true
		).put(
			"id", entitlementId
		).put(
			"licenseKeyFamily", licenseKeyFamily
		).put(
			"licenseKeyType", licenseKeyType
		).put(
			"maxQuantity", 1.0
		).put(
			"name", "Entitlement " + entitlementId
		);

		if (endDate != null) {
			jsonObject.put("endDate", endDate);
		}

		return new Entitlement(jsonObject);
	}

	private Entitlement _toNamedEntitlement(long entitlementId, String name) {
		return new Entitlement(
			new JSONObject(
			).put(
				"entitlementDefinitionToEntitlement",
				new JSONObject(
				).put(
					"id", entitlementId
				)
			).put(
				"generatesActivationKey", true
			).put(
				"id", entitlementId
			).put(
				"licenseKeyType", "backup"
			).put(
				"maxQuantity", 5.0
			).put(
				"name", name
			));
	}

	private Entitlement _toOrderTypeEntitlement(
		long entitlementDefinitionId, long entitlementId, String orderType,
		String skuExternalReferenceCode) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"endDate", "2027-08-09T00:00:00Z"
		).put(
			"entitlementDefinitionToEntitlement",
			new JSONObject(
			).put(
				"id", entitlementDefinitionId
			)
		).put(
			"generatesActivationKey", true
		).put(
			"id", entitlementId
		).put(
			"licenseKeyFamily",
			_licenseKeyFamilies.get(skuExternalReferenceCode)
		).put(
			"licenseKeyType", "backup"
		).put(
			"maxQuantity", 5.0
		).put(
			"name", "Entitlement " + entitlementId
		).put(
			"orderType", orderType
		).put(
			"r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId",
			entitlementDefinitionId
		).put(
			"skuExternalReferenceCode", skuExternalReferenceCode
		);

		return new Entitlement(jsonObject);
	}

	private Product _toProduct(String name, String externalReferenceCode) {
		Product product = new Product();

		product.setExternalReferenceCode(externalReferenceCode);
		product.setName(
			HashMapBuilder.put(
				"en_US", name
			).build());

		return product;
	}

	private Product _toProduct(
		String name, String externalReferenceCode, String appEntryUuid) {

		Product product = _toProduct(name, externalReferenceCode);

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(
			ProductSpecificationConstants.KEY_APP_ENTRY_UUID);
		productSpecification.setValue(
			HashMapBuilder.put(
				"en_US", appEntryUuid
			).build());

		product.setProductSpecifications(
			new ProductSpecification[] {productSpecification});

		return product;
	}

	private ProductSpecification _toProductSpecification(
		String specificationKey, String value) {

		ProductSpecification productSpecification = new ProductSpecification();

		productSpecification.setSpecificationKey(specificationKey);
		productSpecification.setValue(
			HashMapBuilder.put(
				"en_US", value
			).build());

		return productSpecification;
	}

	private Entitlement _toProductionEntitlement(long entitlementId) {
		return _toProductionEntitlement(entitlementId, null);
	}

	private Entitlement _toProductionEntitlement(
		long entitlementId, String endDate) {

		return _toLicenseKeyFamilyEntitlement(
			entitlementId, endDate, "DXP", "production");
	}

	private Project _toProject() {
		return new Project(
			new JSONObject(
			).put(
				"externalReferenceCode", "PROJ-1"
			).put(
				"name", "Project One"
			));
	}

	private LicenseKeyGenerationService.GenerateRequest
		_toServerlessGenerateRequest(String keyType) {

		return new LicenseKeyGenerationService.GenerateRequest(
			Arrays.asList(1L, 2L), "Description", null, "Environment", keyType,
			0, null, null, _toProject(), null, null, Collections.emptyList(),
			null, 1L, "2026.Q3", false);
	}

	private List<LicenseKeyGenerationService.GenerateRequest.Server> _toServers(
		int serverCount) {

		List<LicenseKeyGenerationService.GenerateRequest.Server> servers =
			new ArrayList<>();

		for (int i = 0; i < serverCount; i++) {
			servers.add(
				new LicenseKeyGenerationService.GenerateRequest.Server(
					"host" + i + ".example.com", "", ""));
		}

		return servers;
	}

	private Entitlement _toTrialEntitlement(
		long commerceOrderItemId, long entitlementId, String endDate,
		String skuExternalReferenceCode) {

		JSONObject jsonObject = _toTrialEntitlementJSONObject(
			entitlementId, endDate, 30, skuExternalReferenceCode);

		jsonObject.put(
			"r_commerceOrderItemToEntitlement_commerceOrderItemId",
			commerceOrderItemId);

		return new Entitlement(jsonObject);
	}

	private Entitlement _toTrialEntitlement(
		long entitlementId, String endDate, int licenseKeyDurationDays,
		String skuExternalReferenceCode) {

		return new Entitlement(
			_toTrialEntitlementJSONObject(
				entitlementId, endDate, licenseKeyDurationDays,
				skuExternalReferenceCode));
	}

	private JSONObject _toTrialEntitlementJSONObject(
		long entitlementId, String endDate, int licenseKeyDurationDays,
		String skuExternalReferenceCode) {

		JSONObject jsonObject = new JSONObject(
		).put(
			"entitlementDefinitionToEntitlement",
			new JSONObject(
			).put(
				"id", entitlementId
			).put(
				"skuExternalReferenceCode", skuExternalReferenceCode
			)
		).put(
			"generatesActivationKey", true
		).put(
			"id", entitlementId
		).put(
			"licenseKeyDurationDays", licenseKeyDurationDays
		).put(
			"licenseKeyFamily",
			_licenseKeyFamilies.get(skuExternalReferenceCode)
		).put(
			"licenseKeyType", "backup"
		).put(
			"maxQuantity", 1.0
		).put(
			"name", "Entitlement " + entitlementId
		).put(
			"skuExternalReferenceCode", skuExternalReferenceCode
		);

		if (endDate != null) {
			jsonObject.put("endDate", endDate);
		}

		return jsonObject;
	}

	private LicenseKeyGenerationService.GenerateRequest
		_toVirtualClusterGenerateRequest(
			List<Long> bundleEntitlementIds, String keyType,
			int maxClusterNodes, long subscriptionEntitlementId) {

		return new LicenseKeyGenerationService.GenerateRequest(
			bundleEntitlementIds, "Description", null, "Environment", keyType,
			maxClusterNodes, null, null, _toProject(), null, null,
			Collections.emptyList(), null, subscriptionEntitlementId, "DXP 7.4",
			true);
	}

	private void _verifyComplimentaryActivationKeyAdded() throws Exception {
		Mockito.verify(
			_activationKeyService
		).addActivationKey(
			Mockito.anyLong(), Mockito.eq(true), Mockito.any(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.eq("complimentary")
		);
	}

	private void _verifyNoActivationKeyAdded() throws Exception {
		Mockito.verify(
			_activationKeyService, Mockito.never()
		).addActivationKey(
			Mockito.anyLong(), Mockito.anyBoolean(), Mockito.any(),
			Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()
		);
	}

	private static final long _ACCOUNT_ID = 40001;

	private static final Map<String, String> _licenseKeyFamilies =
		HashMapBuilder.put(
			"PRDCT-CLOUD-NATIVE", "Cloud Native"
		).put(
			"PRDCT-DSR", "DSR"
		).put(
			"PRDCT-DXP", "DXP"
		).put(
			"PRDCT-PORTAL", "Portal"
		).put(
			"PRDCT-SELF-HOSTED", "DXP"
		).build();

	private ActivationKeyService _activationKeyService;
	private CommerceOrderItemService _commerceOrderItemService;
	private EntitlementService _entitlementService;
	private LicenseKeyExporter _licenseKeyExporter;
	private LicenseKeyGenerateFormService _licenseKeyGenerateFormService;
	private LicenseKeyGenerationService _licenseKeyGenerationService;
	private LicenseKeyGenerator _licenseKeyGenerator;
	private LicenseKeyService _licenseKeyService;
	private ProjectService _projectService;

}