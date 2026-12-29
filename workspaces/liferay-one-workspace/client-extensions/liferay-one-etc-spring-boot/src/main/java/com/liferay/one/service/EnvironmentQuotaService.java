/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.constants.EntitlementConstants;
import com.liferay.one.constants.EnvironmentConstants;
import com.liferay.one.constants.LicenseKeyGenerationConstants;
import com.liferay.one.model.Entitlement;
import com.liferay.one.model.Environment;
import com.liferay.one.model.EnvironmentQuota;
import com.liferay.one.util.ClusterNodesUtil;
import com.liferay.portal.kernel.util.LinkedHashMapBuilder;
import com.liferay.portal.kernel.util.ListUtil;

import java.time.Instant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Ryan Schuhler
 */
@Component
public class EnvironmentQuotaService {

	public static int getDXPMaxClusterNodes(
		List<Entitlement> entitlements, String type) {

		if (!_clusterableDXPTypes.contains(type)) {
			return 1;
		}

		return Math.max(1, _getDXPTotalCount(entitlements, type));
	}

	public static boolean isDXPEntitlementType(
		Entitlement entitlement, String type) {

		if (Objects.equals(
				LicenseKeyGenerationConstants.LICENSE_KEY_FAMILY_DXP,
				entitlement.getLicenseKeyFamily()) &&
			Objects.equals(type, entitlement.getLicenseKeyType())) {

			return true;
		}

		return false;
	}

	public EnvironmentQuota getDXPEnvironmentQuota(
			String projectExternalReferenceCode, String type)
		throws Exception {

		return _getDXPEnvironmentQuota(
			_entitlementService.getActiveEntitlements(
				projectExternalReferenceCode),
			_environmentService.getDXPEnvironments(
				projectExternalReferenceCode),
			type);
	}

	public List<EnvironmentQuota> getDXPEnvironmentQuotas(
			String projectExternalReferenceCode)
		throws Exception {

		List<Entitlement> entitlements =
			_entitlementService.getActiveEntitlements(
				projectExternalReferenceCode);
		List<Environment> environments = _environmentService.getDXPEnvironments(
			projectExternalReferenceCode);

		List<EnvironmentQuota> environmentQuotas = new ArrayList<>();

		for (String type : EnvironmentConstants.dxpTypes) {
			environmentQuotas.add(
				_getDXPEnvironmentQuota(entitlements, environments, type));
		}

		return environmentQuotas;
	}

	public EnvironmentQuota getEnvironmentQuota(
			String projectExternalReferenceCode, String type)
		throws Exception {

		List<Entitlement> entitlements =
			_entitlementService.getActiveEntitlements(
				projectExternalReferenceCode);

		return _getEnvironmentQuota(
			_hasCloudNativeEntitlement(entitlements), entitlements,
			_environmentService.getCloudNativeEnvironments(
				projectExternalReferenceCode),
			type);
	}

	public List<EnvironmentQuota> getEnvironmentQuotas(
			String projectExternalReferenceCode)
		throws Exception {

		return _getEnvironmentQuotas(
			_entitlementService.getActiveEntitlements(
				projectExternalReferenceCode),
			_environmentService.getCloudNativeEnvironments(
				projectExternalReferenceCode));
	}

	private static int _getCurrentTermTotalCount(
		List<Entitlement> entitlements) {

		Instant latestEndDateInstant = null;

		for (Entitlement entitlement : entitlements) {
			Instant endDateInstant = _getEndDateInstant(entitlement);

			if ((latestEndDateInstant != null) &&
				!endDateInstant.isAfter(latestEndDateInstant)) {

				continue;
			}

			latestEndDateInstant = endDateInstant;
		}

		int totalCount = 0;

		for (Entitlement entitlement : entitlements) {
			if (!Objects.equals(
					latestEndDateInstant, _getEndDateInstant(entitlement))) {

				continue;
			}

			totalCount += LicenseKeyGenerateFormService.getTotalCount(
				entitlement);
		}

		return totalCount;
	}

	private static int _getDXPTotalCount(
		List<Entitlement> entitlements, String type) {

		Map<Long, List<Entitlement>> definitionEntitlements =
			new LinkedHashMap<>();

		for (Entitlement entitlement : entitlements) {
			if (!isDXPEntitlementType(entitlement, type) ||
				Objects.equals(
					EntitlementConstants.GRANT_TYPE_UNLIMITED,
					entitlement.getGrantType())) {

				continue;
			}

			long key = entitlement.getEntitlementDefinitionId();

			if (key <= 0) {
				key = -entitlement.getEntitlementId();
			}

			definitionEntitlements.computeIfAbsent(
				key, curKey -> new ArrayList<>()
			).add(
				entitlement
			);
		}

		int totalCount = 0;

		for (List<Entitlement> curEntitlements :
				definitionEntitlements.values()) {

			totalCount += _getCurrentTermTotalCount(curEntitlements);
		}

		return totalCount;
	}

	private static Instant _getEndDateInstant(Entitlement entitlement) {
		Instant effectiveEndDateInstant =
			entitlement.getEffectiveEndDateInstant();

		if (effectiveEndDateInstant == null) {
			return Instant.MAX;
		}

		return effectiveEndDateInstant;
	}

	private long _getContractId(Set<Long> contractIds) {
		if (contractIds.size() != 1) {
			return 0;
		}

		Iterator<Long> iterator = contractIds.iterator();

		return iterator.next();
	}

	private EnvironmentQuota _getDXPEnvironmentQuota(
		List<Entitlement> entitlements, List<Environment> environments,
		String type) {

		if (!ListUtil.exists(
				entitlements,
				entitlement -> isDXPEntitlementType(entitlement, type))) {

			return _toEnvironmentQuota(0, environments, 1, 0, type, false);
		}

		if (_clusterableDXPTypes.contains(type)) {
			return _toEnvironmentQuota(
				0, environments, getDXPMaxClusterNodes(entitlements, type), 1,
				type, false);
		}

		return _toEnvironmentQuota(
			0, environments, 1, _getDXPTotalCount(entitlements, type), type,
			ListUtil.exists(
				entitlements,
				entitlement ->
					isDXPEntitlementType(entitlement, type) &&
					Objects.equals(
						EntitlementConstants.GRANT_TYPE_UNLIMITED,
						entitlement.getGrantType())));
	}

	private EnvironmentQuota _getEnvironmentQuota(
		boolean cloudNative, List<Entitlement> entitlements,
		List<Environment> environments, String type) {

		String name = _entitlementNamesByEnvironmentType.get(type);

		Set<Long> contractIds = new HashSet<>();
		int totalCount = 0;
		boolean unlimited = false;

		for (Entitlement entitlement : entitlements) {
			if (!cloudNative || !Objects.equals(name, entitlement.getName())) {
				continue;
			}

			long contractId = entitlement.getContractId();

			if (contractId > 0) {
				contractIds.add(contractId);
			}

			// An unlimited grant carries no maximum quantity, so it has no
			// total to add. The bounded entitlements keep the single total
			// count implementation the license key generate form uses.

			if (Objects.equals(
					EntitlementConstants.GRANT_TYPE_UNLIMITED,
					entitlement.getGrantType())) {

				unlimited = true;

				continue;
			}

			totalCount += LicenseKeyGenerateFormService.getTotalCount(
				entitlement);
		}

		return _toEnvironmentQuota(
			_getContractId(contractIds), environments,
			ClusterNodesUtil.getMaxClusterNodes(entitlements, type), totalCount,
			type, unlimited);
	}

	private List<EnvironmentQuota> _getEnvironmentQuotas(
		List<Entitlement> entitlements, List<Environment> environments) {

		List<EnvironmentQuota> environmentQuotas = new ArrayList<>();

		boolean cloudNative = _hasCloudNativeEntitlement(entitlements);

		for (String type : EnvironmentConstants.types) {
			environmentQuotas.add(
				_getEnvironmentQuota(
					cloudNative, entitlements, environments, type));
		}

		return environmentQuotas;
	}

	private boolean _hasCloudNativeEntitlement(List<Entitlement> entitlements) {
		for (Entitlement entitlement : entitlements) {
			if (Objects.equals(
					EntitlementConstants.NAME_CLOUD_NATIVE,
					entitlement.getName())) {

				return true;
			}
		}

		return false;
	}

	private EnvironmentQuota _toEnvironmentQuota(
		long contractId, List<Environment> environments, int maxClusterNodes,
		int totalCount, String type, boolean unlimited) {

		List<Environment> typeEnvironments = new ArrayList<>();
		int usedCount = 0;

		for (Environment environment : environments) {
			if (!Objects.equals(type, environment.getType())) {
				continue;
			}

			typeEnvironments.add(environment);

			if (!_usedActivationStatuses.contains(
					environment.getActivationStatus())) {

				continue;
			}

			usedCount++;
		}

		return new EnvironmentQuota(
			contractId, typeEnvironments, maxClusterNodes, totalCount, type,
			unlimited, usedCount);
	}

	private static final Set<String> _clusterableDXPTypes = Set.of(
		EnvironmentConstants.TYPE_BACKUP, EnvironmentConstants.TYPE_PRODUCTION);
	private static final Map<String, String>
		_entitlementNamesByEnvironmentType = Collections.unmodifiableMap(
			LinkedHashMapBuilder.put(
				EnvironmentConstants.TYPE_NONPRODUCTION,
				EntitlementConstants.NAME_CLOUD_NATIVE_NONPRODUCTION
			).put(
				EnvironmentConstants.TYPE_PRODUCTION,
				EntitlementConstants.NAME_CLOUD_NATIVE_PRODUCTION
			).put(
				EnvironmentConstants.TYPE_UAT,
				EntitlementConstants.NAME_CLOUD_NATIVE_UAT
			).build());
	private static final Set<String> _usedActivationStatuses = Set.of(
		EnvironmentConstants.ACTIVATION_STATUS_ACTIVE,
		EnvironmentConstants.ACTIVATION_STATUS_PENDING);

	@Autowired
	private EntitlementService _entitlementService;

	@Autowired
	private EnvironmentService _environmentService;

}