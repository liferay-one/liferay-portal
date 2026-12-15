/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @author Ryan Schuhler
 */
@Configuration
public class WebConfiguration implements WebMvcConfigurer {

	@Override
	public void addInterceptors(InterceptorRegistry interceptorRegistry) {
		interceptorRegistry.addInterceptor(_dxpManifestAPILogInterceptor);
		interceptorRegistry.addInterceptor(_externalDXPPathInterceptor);
		interceptorRegistry.addInterceptor(_impersonationInterceptor);
		interceptorRegistry.addInterceptor(_releaseTeamPathInterceptor);
	}

	@Autowired
	private DXPManifestAPILogInterceptor _dxpManifestAPILogInterceptor;

	@Autowired
	private ExternalDXPPathInterceptor _externalDXPPathInterceptor;

	@Autowired
	private ImpersonationInterceptor _impersonationInterceptor;

	@Autowired
	private ReleaseTeamPathInterceptor _releaseTeamPathInterceptor;

}