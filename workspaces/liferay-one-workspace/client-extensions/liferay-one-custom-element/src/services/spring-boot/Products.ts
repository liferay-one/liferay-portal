/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {OneSpringBootOAuth2} from './OAuth2Client';

class ProductsOAuth2 extends OneSpringBootOAuth2 {
	async postSubmit(productId: number, solution: boolean) {
		return this.post(`/${productId}/submit?solution=${solution}`);
	}
}

const Products = new ProductsOAuth2('/products');

export default Products;
