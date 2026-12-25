/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * @author Ibai Ruiz
 */
@DisplayName("[CLS-FIXREQUESTCREATED] FixRequestCreated")
public class FixRequestCreatedTest {

	@Test
	public void testGetHotfixKeyWhenSerialized() throws Exception {
		JsonNode jsonNode = _objectMapper.valueToTree(
			new FixRequestCreated(
				"LPD-1", "Fix request: LPD-1 Search fails", "SUP-1",
				List.of("JIRA_FIELDS_NOT_SET")));

		Iterator<String> iterator = jsonNode.fieldNames();

		List<String> names = new ArrayList<>();

		iterator.forEachRemaining(names::add);

		Assertions.assertEquals(
			List.of("hotfixKey", "summary", "ticketId", "warnings"),
			names.stream(
			).sorted(
			).toList());

		Assertions.assertEquals("LPD-1", _getText(jsonNode, "/hotfixKey"));
		Assertions.assertEquals(
			"Fix request: LPD-1 Search fails", _getText(jsonNode, "/summary"));
		Assertions.assertEquals("SUP-1", _getText(jsonNode, "/ticketId"));
		Assertions.assertEquals(
			"JIRA_FIELDS_NOT_SET", _getText(jsonNode, "/warnings/0"));
	}

	@Test
	public void testGetWarningsWhenSourceListIsModified() {
		List<String> warnings = new ArrayList<>(List.of("DRY_RUN"));

		FixRequestCreated fixRequestCreated = new FixRequestCreated(
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()),
			String.valueOf(UUID.randomUUID()), warnings);

		warnings.add(String.valueOf(UUID.randomUUID()));

		Assertions.assertEquals(
			List.of("DRY_RUN"), fixRequestCreated.getWarnings());
	}

	private String _getText(JsonNode jsonNode, String pointer) {
		JsonNode valueJsonNode = jsonNode.at(pointer);

		return valueJsonNode.asText();
	}

	private final ObjectMapper _objectMapper = new ObjectMapper();

}