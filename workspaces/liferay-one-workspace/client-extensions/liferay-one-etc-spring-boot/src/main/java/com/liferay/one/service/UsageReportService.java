/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.OveragePricing;
import com.liferay.one.model.Project;
import com.liferay.one.model.UsageDefinition;
import com.liferay.one.model.UsageReport;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.Validator;

import java.net.URI;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.List;

import org.json.JSONObject;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * @author Drew Brokke
 */
@Component
public class UsageReportService extends OneBaseService {

	public static final String REVIEW_STATUS_APPROVED = "approved";

	public static final String REVIEW_STATUS_COMPLETED = "completed";

	public static final String REVIEW_STATUS_READY_FOR_REVIEW =
		"readyForReview";

	public static final String TARGET_TYPE_PROJECT = "project";

	/**
	 * Adds a usage report for consumption beyond the entitled quantity.
	 * The SKU stays empty when there is no overage SKU. The
	 * amount also stays empty when the overage SKU has no rate, so that the
	 * overage is priced downstream. The product is the one whose SKU granted the allotment the
	 * report measures against, recorded so downstream consumers need not
	 * derive it.
	 */
	public UsageReport addUsageReport(
			double aggregateQuantity, String contractExternalReferenceCode,
			Instant dateFromInstant, Instant dateToInstant,
			double entitledQuantity, String externalReferenceCode,
			OveragePricing overagePricing, String productExternalReferenceCode,
			String productName, Project project,
			UsageDefinition usageDefinition)
		throws Exception {

		double overageQuantity = Math.max(
			aggregateQuantity - entitledQuantity, 0);

		String reviewStatus = REVIEW_STATUS_COMPLETED;

		if (overageQuantity > 0) {
			reviewStatus = REVIEW_STATUS_READY_FOR_REVIEW;
		}

		Double overageAmount = null;
		Long overageSkuQuantity = usageDefinition.getOverageBucketQuantity(
			overageQuantity);
		String skuExternalReferenceCode = null;

		if (overagePricing != null) {
			overageAmount = overagePricing.getAmount(overageSkuQuantity);

			skuExternalReferenceCode =
				overagePricing.getSkuExternalReferenceCode();
		}

		return addUsageReport(
			project.getAccountExternalReferenceCode(), aggregateQuantity,
			contractExternalReferenceCode, dateFromInstant, dateToInstant,
			entitledQuantity, externalReferenceCode, overageAmount,
			overageQuantity, overageSkuQuantity, productExternalReferenceCode,
			productName, project.getProjectId(), reviewStatus,
			skuExternalReferenceCode, usageDefinition.getUsageDefinitionId());
	}

	public UsageReport fetchUsageReport(String externalReferenceCode)
		throws Exception {

		String response = fetch(
			getAuthorization(),
			_getByExternalReferenceCodeURI(externalReferenceCode));

		if (Validator.isNull(response)) {
			return null;
		}

		return new UsageReport(new JSONObject(response));
	}

	public List<UsageReport> getCommerceOrderUsageReports(long commerceOrderId)
		throws Exception {

		return getUsageReports("commerceOrderId eq " + commerceOrderId);
	}

	public List<UsageReport> getUsageReports(String filterString)
		throws Exception {

		return getAllItems(_BASE_PATH, filterString, UsageReport::new);
	}

	public void patchCommerceOrderId(long commerceOrderId, long usageReportId)
		throws Exception {

		patch(
			getAuthorization(),
			new JSONObject(
			).put(
				"commerceOrderId", commerceOrderId
			).toString(),
			UriComponentsBuilder.fromPath(
				_BASE_PATH + "/{usageReportId}"
			).buildAndExpand(
				usageReportId
			).toUri());
	}

	public void patchOverage(
			OveragePricing overagePricing, UsageDefinition usageDefinition,
			UsageReport usageReport)
		throws Exception {

		Double overageAmount = null;
		long overageSkuQuantity = 0;
		String skuExternalReferenceCode = null;

		Double overageQuantity = usageReport.getOverageQuantity();

		if (overageQuantity != null) {
			overageSkuQuantity = usageDefinition.getOverageBucketQuantity(
				overageQuantity);
		}

		if (overagePricing != null) {
			overageAmount = overagePricing.getAmount(overageSkuQuantity);

			skuExternalReferenceCode =
				overagePricing.getSkuExternalReferenceCode();
		}

		patchOverage(
			overageAmount, overageSkuQuantity, skuExternalReferenceCode,
			usageReport.getUsageReportId());
	}

	public void patchReviewStatus(String reviewStatus, long usageReportId)
		throws Exception {

		patch(
			getAuthorization(),
			new JSONObject(
			).put(
				"reviewStatus", reviewStatus
			).toString(),
			UriComponentsBuilder.fromPath(
				_BASE_PATH + "/{usageReportId}"
			).buildAndExpand(
				usageReportId
			).toUri());
	}

	protected UsageReport addUsageReport(
			String accountExternalReferenceCode, double aggregateQuantity,
			String contractExternalReferenceCode, Instant dateFromInstant,
			Instant dateToInstant, double entitledQuantity,
			String externalReferenceCode, Double overageAmount,
			double overageQuantity, Long overageSkuQuantity,
			String productExternalReferenceCode, String productName,
			long projectId, String reviewStatus,
			String skuExternalReferenceCode, long usageDefinitionId)
		throws Exception {

		JSONObject usageReportJSONObject = new JSONObject(
		).put(
			"accountExternalReferenceCode", accountExternalReferenceCode
		).put(
			"aggregateQuantity", aggregateQuantity
		).put(
			"contractExternalReferenceCode", contractExternalReferenceCode
		).put(
			"dateFrom", dateFromInstant.toString()
		).put(
			"dateTo", dateToInstant.toString()
		).put(
			"entitledQuantity", entitledQuantity
		).put(
			"externalReferenceCode", externalReferenceCode
		).put(
			"generatedAt",
			Instant.now(
			).truncatedTo(
				ChronoUnit.MILLIS
			).toString()
		).put(
			"generatorClassName", UsageReportService.class.getName()
		).put(
			"overageAmount", overageAmount
		).put(
			"overageQuantity", overageQuantity
		).put(
			"overageSkuQuantity", overageSkuQuantity
		).put(
			"productExternalReferenceCode", productExternalReferenceCode
		).put(
			"productName", productName
		).put(
			"r_projectToUsageReport_c_projectId", projectId
		).put(
			"r_usageDefinitionToUsageReport_c_usageDefinitionId",
			usageDefinitionId
		).put(
			"reviewStatus", reviewStatus
		).put(
			"skuExternalReferenceCode", skuExternalReferenceCode
		).put(
			"targetClassName", _TARGET_CLASS_NAME_PROJECT
		).put(
			"targetPK", projectId
		).put(
			"targetType", TARGET_TYPE_PROJECT
		);

		String response = put(
			getAuthorization(), usageReportJSONObject.toString(),
			_getByExternalReferenceCodeURI(externalReferenceCode));

		return new UsageReport(new JSONObject(response));
	}

	protected void patchOverage(
			Double overageAmount, long overageSkuQuantity,
			String skuExternalReferenceCode, long usageReportId)
		throws Exception {

		patch(
			getAuthorization(),
			new JSONObject(
			).put(
				"overageAmount", (overageAmount == null) ? 0 : overageAmount
			).put(
				"overageSkuQuantity", overageSkuQuantity
			).put(
				"skuExternalReferenceCode",
				(skuExternalReferenceCode == null) ? StringPool.BLANK :
					skuExternalReferenceCode
			).toString(),
			UriComponentsBuilder.fromPath(
				_BASE_PATH + "/{usageReportId}"
			).buildAndExpand(
				usageReportId
			).toUri());
	}

	private URI _getByExternalReferenceCodeURI(String externalReferenceCode) {
		return UriComponentsBuilder.fromPath(
			_BASE_PATH + "/by-external-reference-code/{externalReferenceCode}"
		).buildAndExpand(
			externalReferenceCode
		).toUri();
	}

	private static final String _BASE_PATH = "/o/c/usagereports";

	private static final String _TARGET_CLASS_NAME_PROJECT =
		"com.liferay.object.model.ObjectDefinition#C_PROJECT";

}