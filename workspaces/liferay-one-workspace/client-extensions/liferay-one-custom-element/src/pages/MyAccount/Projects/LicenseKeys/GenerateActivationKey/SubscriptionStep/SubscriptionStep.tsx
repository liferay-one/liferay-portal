/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import {ClaySelect} from '@clayui/form';
import {useEffect, useMemo, useRef} from 'react';
import {UseFormReturn} from 'react-hook-form';
import RadioCardList from '~/components/RadioCardList/RadioCardList';
import {Word, sub, translate} from '~/i18n';
import {isPermanentKey} from '~/pages/MyAccount/Projects/utils/isPermanentKey';
import {getIconSpriteMap} from '~/services/liferay/liferay';
import {
	GenerateForm,
	GenerateFormProduct,
	GenerateFormSubscription,
} from '~/services/spring-boot/ActivationKeys';
import {formatDate, toLastTermDay} from '~/utils/dateUtils';

import WizardFooter from '../../../CloudAppInstall/WizardFooter/WizardFooter';
import SelectField from '../components/SelectField/SelectField';
import {GenerateActivationKeyForm} from '../types';
import {
	FREE_KEY_TYPE,
	getComplimentaryExpiration,
	hasAvailableActivations,
	hasAvailableKeyType,
	hasRemainingActivations,
	isCloudNativeProduct,
	isComplimentaryKeyType,
	isDeveloperKeyType,
} from '../utils';

type SubscriptionStepProps = {
	contractTermHelp?: Word;
	form: UseFormReturn<GenerateActivationKeyForm>;
	generateForm: GenerateForm;
	onClickCancel: () => void;
	onClickContinue: () => void;
	renewing?: boolean;
	submitting?: boolean;
};

function formatUTCDate(value?: string) {
	return formatDate(value);
}

export default function SubscriptionStep({
	contractTermHelp,
	form,
	generateForm,
	onClickCancel,
	onClickContinue,
	renewing,
	submitting,
}: SubscriptionStepProps) {
	const {register, setValue, watch} = form;

	const keyType = watch('keyType');
	const productExternalReferenceCode = watch('productExternalReferenceCode');
	const subscriptionEntitlementId = watch('subscriptionEntitlementId');

	const product: GenerateFormProduct | undefined = useMemo(
		() =>
			generateForm.products.find(
				(current) =>
					current.externalReferenceCode ===
					productExternalReferenceCode
			),
		[generateForm.products, productExternalReferenceCode]
	);

	const app = Boolean(product?.app);
	const cloudNative = isCloudNativeProduct(product);
	const complimentary = isComplimentaryKeyType(keyType);
	const developer = isDeveloperKeyType(keyType);
	const download = Boolean(product?.appLicense) && developer;
	const free = keyType === FREE_KEY_TYPE;

	const requiresContractTerm =
		!app && !cloudNative && !complimentary && !developer && !free;

	const keyTypes = useMemo(() => product?.keyTypes ?? [], [product]);

	const subscriptions = useMemo(() => {
		const selectedKeyType = keyTypes.find(
			(current) => current.key === keyType
		);

		return selectedKeyType?.subscriptions ?? [];
	}, [keyType, keyTypes]);

	const previousProductExternalReferenceCodeRef = useRef(
		productExternalReferenceCode
	);

	useEffect(() => {
		const productChanged =
			previousProductExternalReferenceCodeRef.current !==
			productExternalReferenceCode;

		previousProductExternalReferenceCodeRef.current =
			productExternalReferenceCode;

		const selectableKeyType =
			keyTypes.find(hasRemainingActivations) ??
			keyTypes.find(hasAvailableActivations) ??
			keyTypes[0];

		const selectedKeyType = keyTypes.find(
			(current) => current.key === keyType
		);

		if (
			(!renewing || !keyType) &&
			selectableKeyType &&
			(!selectedKeyType ||
				(productChanged && !hasAvailableActivations(selectedKeyType)))
		) {
			setValue('keyType', selectableKeyType.key);
		}
	}, [keyType, keyTypes, productExternalReferenceCode, renewing, setValue]);

	useEffect(() => {
		if (renewing) {
			return;
		}

		if (app) {
			const subscription =
				subscriptions.find((current) => current.availableCount > 0) ??
				subscriptions[0];

			if (subscription) {
				setValue(
					'subscriptionEntitlementId',
					subscription.entitlementId
				);
			}

			return;
		}

		if (!requiresContractTerm) {
			const selectedKeyType = keyTypes.find(
				(current) => current.key === keyType
			);

			if (selectedKeyType) {
				setValue(
					'subscriptionEntitlementId',
					selectedKeyType.entitlementId
				);
			}

			return;
		}

		if (
			subscriptionEntitlementId &&
			!subscriptions.some(
				(subscription) =>
					subscription.entitlementId === subscriptionEntitlementId
			)
		) {
			setValue('subscriptionEntitlementId', 0);
		}
	}, [
		app,
		keyType,
		keyTypes,
		renewing,
		requiresContractTerm,
		setValue,
		subscriptionEntitlementId,
		subscriptions,
	]);

	const selectedSubscription = subscriptions.find(
		(subscription) =>
			subscription.entitlementId === subscriptionEntitlementId
	);

	const selectedSubscriptionKeyExpirationDate =
		selectedSubscription?.licenseKeyExpirationDate ??
		selectedSubscription?.endDate;

	const selectedSubscriptionKeyPermanent = isPermanentKey(
		selectedSubscriptionKeyExpirationDate,
		selectedSubscription?.startDate
	);

	function toContentListItem(subscription: GenerateFormSubscription) {
		const available = subscription.availableCount > 0;

		return {
			description: (
				<span className="d-flex flex-column">
					<span
						className={
							available
								? 'generate-activation-key-subscription-available'
								: 'generate-activation-key-subscription-unavailable'
						}
					>
						{sub('key-activations-available-x-of-x', [
							String(subscription.availableCount),
							String(subscription.totalCount),
						])}
					</span>

					<span className="generate-activation-key-subscription-size">
						{sub('instance-size-x', [
							String(subscription.instanceSize),
						])}
					</span>
				</span>
			),
			disabled: !available,
			id: subscription.entitlementId,
			selected: subscription.entitlementId === subscriptionEntitlementId,
			title: (
				<span className="generate-activation-key-subscription-title">
					{`${formatUTCDate(subscription.startDate)} - ${formatUTCDate(
						toLastTermDay(subscription.endDate)
					)}`}
				</span>
			),
			value: subscription,
		};
	}

	const noActivationsAvailable =
		!developer &&
		Boolean(subscriptions.length) &&
		(selectedSubscription
			? selectedSubscription.availableCount <= 0
			: subscriptions.every(
					(subscription) => subscription.availableCount <= 0
				));

	const noActivationsAlert = (
		<ClayAlert
			className="generate-activation-key-subscription-alert"
			displayType="warning"
			role={null}
			spritemap={getIconSpriteMap()}
			symbol="warning-full"
		>
			{translate(
				'there-are-no-key-activations-available-deactivate-a-key-or-contact-the-provisioning-team'
			)}
		</ClayAlert>
	);

	const canContinue = Boolean(
		productExternalReferenceCode &&
			keyType &&
			(!requiresContractTerm || subscriptionEntitlementId) &&
			!noActivationsAvailable
	);

	if (!generateForm.products.length) {
		return (
			<>
				<ClayAlert
					className="generate-activation-key-subscription-alert"
					displayType="warning"
					role={null}
					spritemap={getIconSpriteMap()}
					symbol="warning-full"
				>
					{translate(
						'this-project-has-no-subscriptions-that-can-generate-activation-keys-contact-your-liferay-sales-representative'
					)}
				</ClayAlert>

				<WizardFooter cancelButtonProps={{onClick: onClickCancel}} />
			</>
		);
	}

	return (
		<>
			<div className="row">
				<div className="col-md-6">
					<div className="form-group">
						<label className="ml-0" htmlFor="generateKeyProduct">
							{translate('product')}
						</label>

						<SelectField
							id="generateKeyProduct"
							single={
								(renewing &&
									Boolean(productExternalReferenceCode)) ||
								generateForm.products.length <= 1
							}
						>
							<ClaySelect
								disabled={
									(renewing &&
										Boolean(
											productExternalReferenceCode
										)) ||
									generateForm.products.length <= 1
								}
								id="generateKeyProduct"
								{...register('productExternalReferenceCode')}
							>
								{generateForm.products.map((current) => (
									<ClaySelect.Option
										disabled={
											!renewing &&
											!hasAvailableKeyType(current)
										}
										key={current.externalReferenceCode}
										label={current.name}
										value={current.externalReferenceCode}
									/>
								))}
							</ClaySelect>
						</SelectField>
					</div>
				</div>

				<div className="col-md-6">
					<div className="form-group">
						<label className="ml-0" htmlFor="generateKeyKeyType">
							{translate('key-type')}
						</label>

						<SelectField
							id="generateKeyKeyType"
							single={
								(renewing && Boolean(keyType)) ||
								keyTypes.length <= 1
							}
						>
							<ClaySelect
								disabled={
									(renewing && Boolean(keyType)) ||
									keyTypes.length <= 1
								}
								id="generateKeyKeyType"
								{...register('keyType')}
							>
								{renewing && keyType ? (
									<ClaySelect.Option
										label={translate(keyType as Word)}
										value={keyType}
									/>
								) : (
									keyTypes.map((current) => (
										<ClaySelect.Option
											disabled={
												!renewing &&
												!hasAvailableActivations(
													current
												)
											}
											key={current.key}
											label={translate(
												current.key as Word
											)}
											value={current.key}
										/>
									))
								)}
							</ClaySelect>
						</SelectField>
					</div>
				</div>
			</div>

			{complimentary && (
				<ClayAlert
					className="generate-activation-key-subscription-alert"
					displayType="warning"
					role={null}
					spritemap={getIconSpriteMap()}
					symbol="warning-full"
					title={translate('complimentary')}
				>
					<ul className="mb-0 pl-4">
						<li>{translate('this-key-can-be-generated-once')}</li>

						{selectedSubscription && (
							<li>
								{getComplimentaryExpiration(
									selectedSubscription
								)}
							</li>
						)}

						<li>
							{translate(
								'this-key-is-not-tied-to-a-subscription-and-is-intended-for-temporary-access-only'
							)}
						</li>
					</ul>
				</ClayAlert>
			)}

			{app && noActivationsAvailable && noActivationsAlert}

			{requiresContractTerm && (
				<div className="form-group">
					<label className="ml-0">{translate('contract-term')}</label>

					{contractTermHelp ? (
						<p className="generate-activation-key-subscription-help">
							{translate(contractTermHelp)}
						</p>
					) : null}

					<RadioCardList
						contentList={subscriptions.map(toContentListItem)}
						leftRadio
						onSelect={({value}) =>
							setValue(
								'subscriptionEntitlementId',
								(value as GenerateFormSubscription)
									.entitlementId
							)
						}
					/>

					{noActivationsAvailable && noActivationsAlert}

					{selectedSubscription &&
						!complimentary &&
						!noActivationsAvailable && (
							<ClayAlert
								className="generate-activation-key-subscription-alert"
								displayType="info"
								role={null}
								spritemap={getIconSpriteMap()}
								symbol="info-circle"
							>
								{translate('activation-key-will-be-valid')}{' '}
								<strong>
									{`${formatDate(
										selectedSubscription.startDate
									)} - ${
										selectedSubscriptionKeyPermanent
											? translate('does-not-expire')
											: formatDate(
													selectedSubscriptionKeyExpirationDate
												)
									}`}
								</strong>
							</ClayAlert>
						)}
				</div>
			)}

			<WizardFooter
				cancelButtonProps={{
					disabled: submitting,
					onClick: onClickCancel,
				}}
				continueButtonProps={{
					children: translate(download ? 'download' : 'next'),
					disabled: !canContinue || submitting,
					onClick: onClickContinue,
				}}
			/>
		</>
	);
}
