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

	public UsageReport addUsageReport(
			double aggregateQuantity, String contractExternalReferenceCode,
			Instant dateFromInstant, Instant dateToInstant,
			double entitledQuantity, String externalReferenceCode,
			OveragePricing overagePricing, String productExternalReferenceCode,
			String productName, Project project,
			UsageDefinition usageDefinition)
		throws Exception {

		Overage overage = new Overage(
			aggregateQuantity, entitledQuantity, overagePricing,
			usageDefinition);

		return addUsageReport(
			project.getAccountExternalReferenceCode(), aggregateQuantity,
			contractExternalReferenceCode, dateFromInstant, dateToInstant,
			entitledQuantity, externalReferenceCode, overage.getAmount(),
			overage.getQuantity(), overage.getSkuQuantity(),
			productExternalReferenceCode, productName, project.getProjectId(),
			overage.getReviewStatus(), overage.getSkuExternalReferenceCode(),
			usageDefinition.getUsageDefinitionId());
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
			double entitledQuantity, OveragePricing overagePricing,
			UsageDefinition usageDefinition, UsageReport usageReport)
		throws Exception {

		Double aggregateQuantity = usageReport.getAggregateQuantity();

		if (aggregateQuantity == null) {
			aggregateQuantity = 0.0;
		}

		Overage overage = new Overage(
			aggregateQuantity, entitledQuantity, overagePricing,
			usageDefinition);

		patchOverage(
			entitledQuantity, overage.getAmount(), overage.getQuantity(),
			overage.getSkuQuantity(), overage.getReviewStatus(),
			overage.getSkuExternalReferenceCode(),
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
			double entitledQuantity, Double overageAmount,
			double overageQuantity, long overageSkuQuantity,
			String reviewStatus, String skuExternalReferenceCode,
			long usageReportId)
		throws Exception {

		patch(
			getAuthorization(),
			new JSONObject(
			).put(
				"entitledQuantity", entitledQuantity
			).put(
				"overageAmount", (overageAmount == null) ? 0 : overageAmount
			).put(
				"overageQuantity", overageQuantity
			).put(
				"overageSkuQuantity", overageSkuQuantity
			).put(
				"reviewStatus", reviewStatus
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

	private static class Overage {

		public Overage(
			double aggregateQuantity, double entitledQuantity,
			OveragePricing overagePricing, UsageDefinition usageDefinition) {

			_quantity = Math.max(aggregateQuantity - entitledQuantity, 0);

			if (_quantity > 0) {
				_reviewStatus = REVIEW_STATUS_READY_FOR_REVIEW;
			}
			else {
				_reviewStatus = REVIEW_STATUS_COMPLETED;
			}

			_skuQuantity = usageDefinition.getOverageBucketQuantity(_quantity);

			if (overagePricing != null) {
				_amount = overagePricing.getAmount(_skuQuantity);
				_skuExternalReferenceCode =
					overagePricing.getSkuExternalReferenceCode();
			}
			else {
				_amount = null;
				_skuExternalReferenceCode = null;
			}
		}

		public Double getAmount() {
			return _amount;
		}

		public double getQuantity() {
			return _quantity;
		}

		public String getReviewStatus() {
			return _reviewStatus;
		}

		public String getSkuExternalReferenceCode() {
			return _skuExternalReferenceCode;
		}

		public long getSkuQuantity() {
			return _skuQuantity;
		}

		private final Double _amount;
		private final double _quantity;
		private final String _reviewStatus;
		private final String _skuExternalReferenceCode;
		private final long _skuQuantity;

	}

}