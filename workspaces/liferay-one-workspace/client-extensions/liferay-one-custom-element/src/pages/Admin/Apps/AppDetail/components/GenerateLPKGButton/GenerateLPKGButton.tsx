/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useState} from 'react';
import Button from '~/components/Button/Button';
import i18n from '~/i18n';
import {Liferay} from '~/services/liferay/liferay';
import Products from '~/services/spring-boot/Products';
import {
	ProductSpecificationKey,
	ProductType,
	ProductWorkflowStatusCode,
	getAdminProductSpecificationValue,
} from '~/utils/productUtils';

import type FetcherError from '~/services/fetcher/FetcherError';
import type {Product} from '~/types/product';

type GenerateLPKGButtonProps = {
	product: Product;
};

export default function GenerateLPKGButton({product}: GenerateLPKGButtonProps) {
	const [generating, setGenerating] = useState(false);

	const approvedDXPApp =
		product.workflowStatusInfo?.code ===
			ProductWorkflowStatusCode.APPROVED &&
		getAdminProductSpecificationValue(
			ProductSpecificationKey.APP_TYPE,
			product.productSpecifications
		) === ProductType.DXP;

	if (!approvedDXPApp) {
		return null;
	}

	const handleClick = async () => {
		setGenerating(true);

		try {
			const {count} = await Products.postLPKG(product.productId);

			Liferay.Util.openToast({
				message: count
					? i18n.sub('the-number-of-generated-lpkg-files-is-x', [
							String(count),
						])
					: i18n.translate(
							'every-package-of-the-app-already-has-an-lpkg-file'
						),
				type: count ? 'success' : 'info',
			});
		}
		catch (error) {
			const info = (error as FetcherError)?.info;

			Liferay.Util.openToast({
				message:
					info?.detail ??
					info?.title ??
					i18n.translate('an-unexpected-error-occurred'),
				type: 'danger',
			});
		}
		finally {
			setGenerating(false);
		}
	};

	return (
		<Button
			className="ml-auto"
			disabled={generating}
			displayType="secondary"
			isLoading={generating}
			onClick={handleClick}
			prependIcon="download"
		>
			{generating
				? i18n.translate('generating-lpkg-files')
				: i18n.translate('generate-lpkg-files')}
		</Button>
	);
}
