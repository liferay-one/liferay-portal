/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.jira.converter;

import com.liferay.one.jira.model.JiraAssetObject;
import com.liferay.one.jira.service.JiraAssetSchemaService;
import com.liferay.one.jira.util.AQLUtil;

import java.text.SimpleDateFormat;

import java.util.Date;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.function.Consumer;

import org.json.JSONObject;

import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author Amos Fong
 * @author Drew Brokke
 */
public abstract class BaseJiraAssetObjectConverter {

	public JiraAssetObject createJiraAssetObject() {
		return new JiraAssetObject(_getAttributeIds(), _getAttributeOptions());
	}

	public String formatDate(Date date) {
		if (date == null) {
			return null;
		}

		SimpleDateFormat simpleDateFormat = new SimpleDateFormat(
			"yyyy-MM-dd'T'HH:mm:ssXX");

		simpleDateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));

		return simpleDateFormat.format(date);
	}

	public String getAQLWithBuilder(Consumer<AQLUtil.Builder> consumer) {
		AQLUtil.Builder builder = AQLUtil.builder(getBaseAQL());

		if (consumer != null) {
			consumer.accept(builder);
		}

		return builder.build();
	}

	/**
	 * @return the name of the boolean attribute that marks an asset object as
	 *         soft deleted
	 * @throws UnsupportedOperationException if the asset object type does not
	 *         support soft deletion
	 */
	public String getDeletedAttributeName() {
		throw new UnsupportedOperationException(
			"The object type " + getObjectTypeName() +
				" does not support soft deletion");
	}

	public String getExternalKeyAttributeName() {
		return _ATTRIBUTE_NAME_EXTERNAL_KEY;
	}

	public String getExternalUpdatedAtAttributeName() {
		return _ATTRIBUTE_NAME_EXTERNAL_UPDATED_AT;
	}

	public String getObjectTypeId() {
		return _jiraAssetSchemaService.getObjectTypeId(
			getObjectSchemaName(), getObjectTypeName());
	}

	public abstract String getObjectTypeName();

	public boolean isSoftDeletable() {
		return false;
	}

	/**
	 * Returns <code>true</code> if the service may write asset objects of
	 * this type and the lists of references to them. A type that the service
	 * only reads keeps the default.
	 *
	 * @return <code>true</code> if the sync of this asset object type is
	 *         enabled
	 */
	public boolean isSyncEnabled() {
		return true;
	}

	public JiraAssetObject toJiraAssetObject(JSONObject jsonObject) {
		return new JiraAssetObject(
			jsonObject, _getAttributeIds(), _getAttributeOptions());
	}

	protected String getBaseAQL() {
		return AQLUtil.getBaseAQL(getObjectSchemaName(), getObjectTypeName());
	}

	protected abstract String getObjectSchemaName();

	private Map<String, String> _getAttributeIds() {
		return _jiraAssetSchemaService.getAttributeIds(
			getObjectSchemaName(), getObjectTypeName());
	}

	private Map<String, Set<String>> _getAttributeOptions() {
		return _jiraAssetSchemaService.getAttributeOptions(
			getObjectSchemaName(), getObjectTypeName());
	}

	private static final String _ATTRIBUTE_NAME_EXTERNAL_KEY = "External Key";

	private static final String _ATTRIBUTE_NAME_EXTERNAL_UPDATED_AT =
		"External Updated At";

	@Autowired
	private JiraAssetSchemaService _jiraAssetSchemaService;

}