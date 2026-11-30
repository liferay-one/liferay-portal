/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.headless.commerce.admin.catalog.client.dto.v1_0.Product;
import com.liferay.one.exception.NoSuchProductException;
import com.liferay.one.permission.ProductPermission;
import com.liferay.one.service.CommerceProductService;
import com.liferay.portal.kernel.security.auth.PrincipalException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Beatriz Costa
 */
@RequestMapping("/products")
@RestController
public class ProductsRestController extends OneBaseRestController {

	@PostMapping("/{productId}/submit")
	public void postProductsSubmit(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable("productId") long productId,
			@RequestParam(defaultValue = "false") boolean solution)
		throws Exception {

		Product product = null;

		try {
			product = _commerceProductService.getProduct(productId);
		}
		catch (NoSuchProductException noSuchProductException) {
			throw new PrincipalException(noSuchProductException);
		}

		_productPermission.check(jwt, product);

		_commerceProductService.sendNewAppSubmittedNotification(
			product, solution);
	}

	@Autowired
	private CommerceProductService _commerceProductService;

	@Autowired
	private ProductPermission _productPermission;

}