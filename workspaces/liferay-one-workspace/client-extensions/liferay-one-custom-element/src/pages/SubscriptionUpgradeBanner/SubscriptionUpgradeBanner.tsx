/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayButton, {ClayButtonWithIcon} from '@clayui/button';
import ClayIcon from '@clayui/icon';
import {useId} from 'react';
import aiHubIconUrl from '~/assets/icons/ai_hub_icon.svg';
import backgroundImageUrl from '~/assets/images/subscription_upgrade_banner_background.png';
import {useOneContext} from '~/context/OneContextProvider';
import useStorage from '~/hooks/useStorage';
import i18n from '~/i18n';
import {useUserProjects} from '~/pages/MyAccount/Projects/hooks/useUserProjects';
import {
	CONSENT_TYPE,
	STORAGE_KEYS,
} from '~/services/liferay/MarketplaceStorage';
import {Liferay} from '~/services/liferay/liferay';
import {
	ACCOUNT_ADMINISTRATOR,
	ACCOUNT_BUYER,
} from '~/utils/accountRoleConstants';
import getSubscriptionUpgradeURL from '~/utils/getSubscriptionUpgradeURL';

import {useAIHubStudioUpgrade} from './hooks/useAIHubStudioUpgrade';

import './SubscriptionUpgradeBanner.css';

type AIHubStudioUpgradeBannerProps = {
	onDismiss: () => void;
};

function AIHubStudioUpgradeBanner({onDismiss}: AIHubStudioUpgradeBannerProps) {
	const titleId = useId();

	const {userAccountModel} = useOneContext();

	const {loading, projects} = useUserProjects();

	const accountBrief = userAccountModel.accountBriefs.find(
		(accountBrief) =>
			accountBrief.id ===
			Number(Liferay.CommerceContext.account?.accountId)
	);

	const canUpgrade = Boolean(
		accountBrief?.roleBriefs.some(
			(roleBrief) =>
				roleBrief.name === ACCOUNT_ADMINISTRATOR ||
				roleBrief.name === ACCOUNT_BUYER
		)
	);

	const {data: projectAIHubStudioUpgrade} = useAIHubStudioUpgrade(
		canUpgrade && !loading
			? projects.map((project) => project.externalReferenceCode)
			: []
	);

	if (!accountBrief || !canUpgrade || !projectAIHubStudioUpgrade) {
		return null;
	}

	const {projectExternalReferenceCode, subscriptionUpgrade} =
		projectAIHubStudioUpgrade;

	const upgradeURL = getSubscriptionUpgradeURL({
		accountExternalReferenceCode: accountBrief.externalReferenceCode,
		projectExternalReferenceCode,
		subscriptionUpgrade,
	});

	return (
		<div
			aria-labelledby={titleId}
			className="align-items-md-center d-flex flex-column flex-md-row mt-6 p-4 subscription-upgrade-banner"
			role="region"
		>
			<img
				alt=""
				className="subscription-upgrade-banner-background"
				draggable="false"
				src={backgroundImageUrl}
			/>

			<div className="align-items-center d-flex flex-grow-1 pr-5 pr-md-0">
				<img
					alt=""
					className="flex-shrink-0 mr-3"
					draggable="false"
					height={56}
					src={aiHubIconUrl}
					width={56}
				/>

				<div>
					<h2
						className="mb-1 subscription-upgrade-banner-title"
						id={titleId}
					>
						{i18n.translate('ai-hub-studio')}
					</h2>

					<p className="mb-0 subscription-upgrade-banner-description">
						{i18n.translate(
							'your-platform-just-got-smarter-try-our-new-ai-hub-and-see-how-liferay-agents-can-supercharge-your-digital-experiences'
						)}
					</p>
				</div>
			</div>

			<ClayButton
				className="align-self-md-center align-self-start flex-shrink-0 ml-md-4 mr-md-5 mt-3 mt-md-0 subscription-upgrade-banner-button"
				onClick={() => Liferay.Util.navigate(upgradeURL)}
				size="sm"
			>
				{i18n.translate('begin-trial')}

				<ClayIcon className="ml-1" symbol="order-arrow-right" />
			</ClayButton>

			<ClayButtonWithIcon
				aria-label={i18n.translate('close')}
				borderless
				className="subscription-upgrade-banner-close"
				displayType="secondary"
				monospaced
				onClick={onDismiss}
				size="sm"
				symbol="times"
				title={i18n.translate('close')}
			/>
		</div>
	);
}

type DismissibleBannerProps = {
	accountId: number | string;
};

function DismissibleBanner({accountId}: DismissibleBannerProps) {
	const [dismissed, setDismissed] = useStorage<boolean>(
		(STORAGE_KEYS.SUBSCRIPTION_UPGRADE_BANNER_DISMISSED +
			accountId) as STORAGE_KEYS,
		{
			consentType: CONSENT_TYPE.FUNCTIONAL,
			initialValue: false,
			storageType: 'persisted',
		}
	);

	if (dismissed) {
		return null;
	}

	return <AIHubStudioUpgradeBanner onDismiss={() => setDismissed(true)} />;
}

export default function SubscriptionUpgradeBanner() {
	const accountId = Liferay.CommerceContext?.account?.accountId;

	if (!Liferay.ThemeDisplay.isSignedIn() || !accountId) {
		return null;
	}

	return <DismissibleBanner accountId={accountId} />;
}
