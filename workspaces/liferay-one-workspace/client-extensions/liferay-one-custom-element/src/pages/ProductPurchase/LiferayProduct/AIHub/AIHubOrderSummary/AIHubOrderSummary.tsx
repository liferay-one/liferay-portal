/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayBadge from '@clayui/badge';
import ClayButton from '@clayui/button';
import {ClayCheckbox} from '@clayui/form';
import ClayIcon from '@clayui/icon';
import {useEffect, useMemo, useRef, useState} from 'react';
import {Navigate} from 'react-router';
import {z} from 'zod';
import Loading from '~/components/Loading/Loading';
import ProductPurchase from '~/components/ProductPurchase/ProductPurchase';
import Section from '~/components/Section/Section';
import i18n from '~/i18n';
import BillingAddress from '~/pages/ProductPurchase/PaymentMethod/components/BillingAddress/BillingAddress';
import {useProductPurchaseLayoutContext as useProductPurchaseOutletContext} from '~/pages/ProductPurchase/components/ProductPurchaseLayout/ProductPurchaseLayout';
import {useAppPurchaseContext} from '~/pages/ProductPurchase/context';
import useAccountAddresses from '~/pages/ProductPurchase/hooks/useAccountAddresses';
import {adminSchemas as zodSchema} from '~/schemas/adminSchemas';
import {commerceSchemas as commerceZodSchema} from '~/schemas/commerceSchemas';
import {ProductPurchaseAIHub} from '~/services/commerce/ProductPurchaseAIHub';
import {Liferay} from '~/services/liferay/liferay';
import {getAIHubRegionLabel} from '~/utils/aiHubEnvironmentUtils';
import {formatCurrency} from '~/utils/formatCurrency';
import {isBillingAddress} from '~/utils/orderUtils';
import {productAgreements} from '~/utils/productAgreements';
import {getAiHubTier, getAiHubTierSKU} from '~/utils/productUtils';

import './AIHubOrderSummary.css';

import type {BillingAddress as BillingAddressType} from '~/types/orders';

const AIHubOrderSummary = () => {
	const {
		accountCurrencyCode,
		form,
		handlePurchase,
		isUpdatingCart,
		payment: contextPayment,
		product,
		productPurchaseCart,
		selectedAccount,
		skuRef,
	} = useProductPurchaseOutletContext();

	const [termsAndConditions, setTermsAndConditions] = useState(false);
	const [userAgreement, setUserAgreement] = useState(false);

	const {
		payment: paymentStore,
		salesforceContract,
		salesforceProject,
		setBillingAddress,
	} = useAppPurchaseContext();

	const aiHubTierSKU = useMemo(
		() => getAiHubTierSKU(product, skuRef.current),
		[product, skuRef]
	);

	const {data: addressResponse} = useAccountAddresses(selectedAccount?.id);

	const addresses = useMemo(
		() => (addressResponse?.items ?? []).filter(isBillingAddress),
		[addressResponse?.items]
	);

	const isBillingAddressValid = commerceZodSchema.billingAddress.safeParse(
		paymentStore.billingAddress
	).success;

	const [hasSetAddress, setHasSetAddress] = useState(false);

	const mirroredBillingAddressRef = useRef<BillingAddressType>();

	useEffect(() => {
		if (hasSetAddress) {
			return;
		}

		if (addresses.length === 1 && !paymentStore.billingAddress?.name) {
			const postalAddress = addresses[0];

			const billingAddress = {
				city: postalAddress.city || '',
				country: postalAddress.countryISOCode || '',
				countryISOCode: postalAddress.countryISOCode || 'US',
				name: postalAddress.name || 'Default Address',
				phoneNumber: postalAddress.phoneNumber || '',
				regionISOCode: postalAddress.regionISOCode || '',
				street1: postalAddress.street1 || '',
				street2: postalAddress.street2 || '',
				zip: postalAddress.zip || '',
			};

			setBillingAddress(billingAddress);

			setHasSetAddress(true);
		}
	}, [
		addresses,
		hasSetAddress,
		paymentStore.billingAddress?.name,
		setBillingAddress,
	]);

	useEffect(() => {
		const billingAddress = contextPayment?.billingAddress;

		if (
			billingAddress &&
			'name' in billingAddress &&
			billingAddress !== mirroredBillingAddressRef.current
		) {
			mirroredBillingAddressRef.current = billingAddress;

			setBillingAddress(billingAddress);
		}
	}, [contextPayment?.billingAddress, setBillingAddress]);

	const summary = productPurchaseCart.cart.summary;
	const currencyCode =
		accountCurrencyCode ?? Liferay.CommerceContext.currency.currencyCode;

	const valueFallBack = (value: string) => {
		if (!value) {
			return (
				aiHubTierSKU?.price?.priceFormatted ??
				formatCurrency(0, currencyCode)
			);
		}

		return value;
	};

	const onSubmit = async (
		form: z.infer<typeof zodSchema.aiHubForm> & {
			salesforceProjectId: string;
		}
	) => {
		const productPurchase = new ProductPurchaseAIHub(
			selectedAccount,
			product
		);

		form.salesforceProjectId = String(
			salesforceProject?.externalReferenceCode
		);

		productPurchase.setForm(form);

		if (salesforceContract) {
			productPurchase.setSalesforceContract(salesforceContract);
		}

		if (!aiHubTierSKU?.id) {
			return;
		}

		productPurchase.setSKUId(aiHubTierSKU.id);

		const aiHubTier = getAiHubTier(aiHubTierSKU);

		if (aiHubTier) {
			productPurchase.setTier(aiHubTier);
		}

		await handlePurchase(productPurchase, {
			...productPurchaseCart.cart,
			billingAddress: paymentStore.billingAddress,
			currencyCode,
			paymentMethod: 'money-order',
			shippingAddress: paymentStore.billingAddress,
		});
	};

	if (!salesforceProject) {
		return <Navigate replace to="/" />;
	}

	if (!salesforceContract) {
		return <Navigate replace to="/contract" />;
	}

	return (
		<ProductPurchase.Shell
			className="ai-hub-order-summary product-purchase-summary select-payment-step"
			subtitle={
				<div className="mb-3 mt-4 small text-black-50">
					{i18n.translate(
						'please-review-the-order-summary-below-and-flag-the-checkbox-to-complete-your-purchase'
					)}
				</div>
			}
			title={i18n.translate('summary')}
		>
			<Section
				className="ai-hub-summary"
				label={i18n.translate('ai-hub-information')}
			>
				<div className="ai-hub-summary-infomation-card">
					<ClayIcon
						className="mr-3"
						color="#0B5FFF"
						fontSize={16}
						symbol="globe"
					/>
					<div>
						<div className="text">
							{i18n.translate('ai-hub-region')}
						</div>
						<div className="sub-text">
							{getAIHubRegionLabel(form?.aiHubRegion as string)}
						</div>
					</div>
				</div>
			</Section>

			{addresses.length === 1 ? (
				<Section className="ai-hub-summary" label="Billing Address">
					<div className="ai-hub-summary-infomation-card">
						<ClayIcon
							className="mr-3"
							color="#0B5FFF"
							fontSize={16}
							symbol="geolocation"
						/>
						<div>
							<div className="text">
								{paymentStore.billingAddress?.name}
							</div>
							<div className="sub-text">
								{`${paymentStore.billingAddress?.street1}, ${paymentStore.billingAddress?.city}, ${paymentStore.billingAddress?.regionISOCode}, ${paymentStore.billingAddress?.country}`}
							</div>
						</div>
					</div>
				</Section>
			) : (
				<BillingAddress />
			)}

			<Section
				className="ai-hub-summary"
				label={i18n.translate('payment-method')}
			>
				<div className="ai-hub-alert-card">
					<ClayIcon
						className="mr-3"
						color="#25488A"
						fontSize={24}
						symbol="info-circle"
					/>
					<p className="ai-hub-alert-card-text m-0">
						{i18n.translate(
							'this-purchase-will-be-billed-under-your-existing-payment-agreement-the-payment-method-cannot-be-changed-and-no-online-payment-is-required'
						)}
					</p>
				</div>

				<div className="ai-hub-summary-infomation-card">
					<ClayIcon
						className="mr-3"
						color="#0B5FFF"
						fontSize={16}
						symbol="document-text"
					/>
					<div>
						<div className="text">
							{i18n.translate('pay-with-invoice')}
						</div>
						<div className="sub-text">
							{i18n.translate(
								'offline-payments-using-the-invoice'
							)}
						</div>
					</div>
				</div>
			</Section>

			<Section
				className="ai-hub-summary"
				label={i18n.translate('order-summary')}
			>
				<div className="d-flex mx-5">
					<div className="col-1 d-flex justify-content-end m-0 p-0 text-nowrap">
						{i18n.translate('net-price')}:
					</div>
					<span className="font-weight-bold ml-2">
						{valueFallBack(summary?.subtotalFormatted)}
					</span>
				</div>

				<div className="d-flex mx-5">
					<div className="col-1 d-flex justify-content-end m-0 p-0">
						{i18n.translate('vat')}:
					</div>
					<span className="font-weight-bold ml-2">
						{summary?.taxValueFormatted ||
							formatCurrency(0, currencyCode)}
					</span>
				</div>

				<div className="d-flex mx-5">
					<div className="col-1 d-flex justify-content-end m-0 p-0">
						{i18n.translate('total')}:
					</div>
					<span className="d-flex font-weight-bold ml-2">
						{valueFallBack(summary?.totalFormatted)}{' '}
						<ClayBadge
							className="font-weight-normal ml-4 monthly-badge px-2 rounded text-2"
							label="Monthly"
						/>
					</span>
				</div>
			</Section>

			<p className="liferay-ai-hub-form-aggreements-text text-justify">
				Please read
				<a
					className="mx-1"
					href={productAgreements.links.aiHub.agreement}
					target="_blank"
				>
					this agreement
				</a>
				carefully before accessing or in any way using the AI Hub
				experience.
			</p>

			<div className="d-flex flex-row text-justify">
				<ClayCheckbox
					checked={termsAndConditions}
					id="terms-and-conditions"
					onChange={() => {
						setTermsAndConditions(!termsAndConditions);
					}}
					required
				/>

				<label
					className="font-weight-normal px-1 small"
					htmlFor="terms-and-conditions"
				>
					I signify my assent to and acceptance of this agreement and
					acknowledge that I have read and understand the terms. If I
					am an individual acting on behalf of an entity, I represent
					that I have the authority to enter into this agreement on
					behalf of that entity.
				</label>
			</div>

			<div className="d-flex flex-row my-3 text-justify">
				<ClayCheckbox
					checked={userAgreement}
					id="user-agreement"
					onChange={() => {
						setUserAgreement(!userAgreement);
					}}
					required
				/>

				<label
					className="font-weight-normal px-1 small"
					htmlFor="user-agreement"
				>
					<span>
						{i18n.translate(
							'i-agree-to-the-processing-of-my-personal-data-for-the-purpose-of-evaluating-my-beta-access-request-in-accordance-with'
						)}
						<span className="ml-1">
							{i18n.translate('liferay-s-privacy-policy')}
						</span>
					</span>
				</label>
			</div>

			<p className="liferay-ai-hub-form-aggreements-text mt-2 text-justify">
				<span>
					You can stop receiving marketing emails by clicking the
					unsubscribe link in each email or withdraw your consent at
					any time by either using opt-out functionality accessible
					through the messages you receive or via email to
				</span>

				<a className="ml-1" href="mailto:dataprotection@liferay.com">
					dataprotection@liferay.com
				</a>

				<span className="ml-1">See</span>

				<a
					className="ml-1"
					href={productAgreements.links.privacyPolicy}
					target="_blank"
				>
					privacy policy
				</a>

				<span className="ml-1">for details.</span>
			</p>

			<div className="d-flex flex-column mt-4 w-100">
				<ClayButton
					className="font-weight-bold w-100"
					disabled={
						!aiHubTierSKU ||
						!isBillingAddressValid ||
						isUpdatingCart ||
						!termsAndConditions ||
						!userAgreement
					}
					displayType="primary"
					onClick={() =>
						onSubmit(
							form as z.infer<typeof zodSchema.aiHubForm> & {
								salesforceProjectId: string;
							}
						)
					}
					size="regular"
				>
					{isUpdatingCart ? (
						<Loading.Inline>
							{i18n.translate('purchase')}
						</Loading.Inline>
					) : (
						i18n.translate('purchase')
					)}
				</ClayButton>
			</div>
		</ProductPurchase.Shell>
	);
};

export default AIHubOrderSummary;
