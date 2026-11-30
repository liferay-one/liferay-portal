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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Beatriz Costa
 */
public class ProductsRestControllerTest {

	@BeforeEach
	public void setUp() throws Exception {
		_productsRestController = new ProductsRestController();

		ReflectionTestUtils.setField(
			_productsRestController, "_commerceProductService",
			_commerceProductService);
		ReflectionTestUtils.setField(
			_productsRestController, "_productPermission", _productPermission);

		Mockito.when(
			_commerceProductService.getProduct(_PRODUCT_ID)
		).thenReturn(
			_product
		);
	}

	@Test
	public void testPostProductsSubmit() throws Exception {
		_productsRestController.postProductsSubmit(_jwt, _PRODUCT_ID, true);

		Mockito.verify(
			_commerceProductService
		).sendNewAppSubmittedNotification(
			_product, true
		);
	}

	@Test
	public void testPostProductsSubmitChecksProductPermission()
		throws Exception {

		Mockito.doThrow(
			new PrincipalException()
		).when(
			_productPermission
		).check(
			_jwt, _product
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productsRestController.postProductsSubmit(
				_jwt, _PRODUCT_ID, false));

		Mockito.verify(
			_commerceProductService, Mockito.never()
		).sendNewAppSubmittedNotification(
			ArgumentMatchers.any(), ArgumentMatchers.anyBoolean()
		);
	}

	@Test
	public void testPostProductsSubmitMissingProduct() throws Exception {
		Mockito.when(
			_commerceProductService.getProduct(_PRODUCT_ID)
		).thenThrow(
			new NoSuchProductException()
		);

		Assertions.assertThrows(
			PrincipalException.class,
			() -> _productsRestController.postProductsSubmit(
				_jwt, _PRODUCT_ID, false));

		Mockito.verify(
			_commerceProductService, Mockito.never()
		).sendNewAppSubmittedNotification(
			ArgumentMatchers.any(), ArgumentMatchers.anyBoolean()
		);
	}

	private static final long _PRODUCT_ID = 3000L;

	private final CommerceProductService _commerceProductService = Mockito.mock(
		CommerceProductService.class);
	private final Jwt _jwt = Mockito.mock(Jwt.class);
	private final Product _product = new Product();
	private final ProductPermission _productPermission = Mockito.mock(
		ProductPermission.class);
	private ProductsRestController _productsRestController;

}