/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one.service;

import com.liferay.one.model.TicketOfferingOption;
import com.liferay.one.model.TicketOption;
import com.liferay.one.model.TicketOptions;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * @author Ibai Ruiz
 */
@Component
public class StaticTicketOptionsProvider implements TicketOptionsProvider {

	@Override
	public TicketOptions getTicketOptions() {
		return new TicketOptions(
			List.of(
				new TicketOfferingOption(
					_dxpComponents, "cloud-native", "Cloud Native", true),
				new TicketOfferingOption(
					List.of(
						new TicketOption("backups", "Backups"),
						new TicketOption("deployment", "Deployment")),
					"saas", "SaaS", false),
				new TicketOfferingOption(
					_dxpComponents, "self-hosted", "Self-Hosted", true),
				new TicketOfferingOption(
					List.of(), "analytics", "Analytics", false)),
			List.of(
				new TicketOption("completely-shutdown", "Completely shutdown"),
				new TicketOption("severely-impacted", "Severely impacted"),
				new TicketOption("unstable", "Unstable"),
				new TicketOption(
					"limited-capabilities", "Limited capabilities"),
				new TicketOption("fully-functional", "Fully functional")));
	}

	private static final List<TicketOption> _dxpComponents = List.of(
		new TicketOption("content", "Content"),
		new TicketOption("login", "Login"),
		new TicketOption("search", "Search"));

}