/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;

import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Jenny Chen
 */
@Configuration
public class CacheConfiguration {

	@Bean
	public CacheManager cacheManager() {
		CaffeineCacheManager caffeineCacheManager = new CaffeineCacheManager(
			"assetObjectFieldOptions", "assetObjectTypeAttributeIds",
			"assetObjectTypeAttributeOptions", "assetObjectTypeIds",
			"productVersions");

		caffeineCacheManager.setCaffeine(
			Caffeine.newBuilder(
			).maximumSize(
				1000
			));

		caffeineCacheManager.registerCustomCache(
			"accountRoles",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"accountRolesByExternalReferenceCode",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"accountRolesByName",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"accountSupportInfo",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"channel",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"composableProjectUsage",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"currency",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"customerProjectUsage",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"ldpProjectEventHistory",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"ldpProjectEventSummary",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"ldpProjectUsage",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"oktaGroupIds",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1
			).build());

		caffeineCacheManager.registerCustomCache(
			"product",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"productVersionsByProductGroup",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"productVirtualSettingsFileEntryChecksum",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(24)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"quarterlyPatchVersions",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"sku",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"skuAIHubTier",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		caffeineCacheManager.registerCustomCache(
			"skuConsumptionRole",
			Caffeine.newBuilder(
			).expireAfterWrite(
				Duration.ofHours(1)
			).maximumSize(
				1000
			).build());

		return caffeineCacheManager;
	}

}