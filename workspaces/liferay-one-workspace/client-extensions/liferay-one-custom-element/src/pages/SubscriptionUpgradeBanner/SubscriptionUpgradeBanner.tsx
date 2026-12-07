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
import {useDataQuery} from '~/hooks/useDataQuery';
import useStorage from '~/hooks/useStorage';
import i18n from '~/i18n';
import {PROJECT_ADMIN_ERC} from '~/pages/MyAccount/ProjectMembers/projectRoles';
import {useUserProjects} from '~/pages/MyAccount/Projects/hooks/useUserProjects';
import SearchBuilder from '~/services/fetcher/SearchBuilder';
import {STORAGE_KEYS} from '~/services/liferay/MarketplaceStorage';
import {Liferay} from '~/services/liferay/liferay';
import ProjectMemberships from '~/services/objects/ProjectMemberships';
import {
	ACCOUNT_ADMINISTRATOR,
	ACCOUNT_BUYER,
} from '~/utils/accountRoleConstants';
import getSubscriptionUpgradeURL from '~/utils/getSubscriptionUpgradeURL';

import {useAIHubStudioUpgrade} from './hooks/useAIHubStudioUpgrade';

import './SubscriptionUpgradeBanner.css';

import type {APIResponse, DataQuery} from '~/types/api';

type ProjectMembershipAPIItem = {
	r_projectToProjectMembership_c_projectERC: string;
};

function projectAdminMembershipsQuery(
	accountId: number | string,
	userId: number | string
): DataQuery<APIResponse<ProjectMembershipAPIItem>> {
	const params = new URLSearchParams({
		fields: 'r_projectToProjectMembership_c_projectERC',
		filter: new SearchBuilder()
			.eq('r_accountEntryToProjectMembership_accountEntryId', accountId)
			.and()
			.eq('r_userToProjectMembership_userId', userId)
			.and()
			.eq('roleExternalReferenceCode', PROJECT_ADMIN_ERC)
			.build(),
		pageSize: '200',
	});

	return {
		fetcher: () =>
			ProjectMemberships.getProjectMemberships<ProjectMembershipAPIItem>(
				params
			),
		key: `/o/c/projectmemberships?${params}`,
	};
}

type AIHubStudioUpgradeBannerProps = {
	accountExternalReferenceCode: string;
	onDismiss: () => void;
	projectExternalReferenceCodes: string[];
};

function AIHubStudioUpgradeBanner({
	accountExternalReferenceCode,
	onDismiss,
	projectExternalReferenceCodes,
}: AIHubStudioUpgradeBannerProps) {
	const titleId = useId();

	const {data: projectAIHubStudioUpgrade} = useAIHubStudioUpgrade(
		projectExternalReferenceCodes
	);

	if (!projectAIHubStudioUpgrade) {
		return null;
	}

	const {projectExternalReferenceCode, subscriptionUpgrade} =
		projectAIHubStudioUpgrade;

	const upgradeURL = getSubscriptionUpgradeURL({
		accountExternalReferenceCode,
		projectExternalReferenceCode,
		returnTo: 'home',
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

type ProjectsBannerProps = Omit<
	AIHubStudioUpgradeBannerProps,
	'projectExternalReferenceCodes'
>;

function AccountProjectsBanner(props: ProjectsBannerProps) {
	const {loading, projects} = useUserProjects();

	return (
		<AIHubStudioUpgradeBanner
			{...props}
			projectExternalReferenceCodes={
				loading
					? []
					: projects.map((project) => project.externalReferenceCode)
			}
		/>
	);
}

type ProjectAdminProjectsBannerProps = ProjectsBannerProps & {
	accountId: number | string;
	userId: number | string;
};

function ProjectAdminProjectsBanner({
	accountId,
	userId,
	...props
}: ProjectAdminProjectsBannerProps) {
	const {data} = useDataQuery(
		projectAdminMembershipsQuery(accountId, userId)
	);

	return (
		<AIHubStudioUpgradeBanner
			{...props}
			projectExternalReferenceCodes={(data?.items ?? []).map(
				(item) => item.r_projectToProjectMembership_c_projectERC
			)}
		/>
	);
}

type DismissibleBannerProps = {
	accountId: number | string;
	userId: number | string;
};

function DismissibleBanner({accountId, userId}: DismissibleBannerProps) {
	const {userAccountModel} = useOneContext();

	const [dismissed, setDismissed] = useStorage<boolean>(
		`${STORAGE_KEYS.SUBSCRIPTION_UPGRADE_BANNER_DISMISSED}${accountId}-${userId}` as STORAGE_KEYS,
		{initialValue: false, storageType: 'persisted'}
	);

	const accountBrief = userAccountModel.accountBriefs.find(
		(accountBrief) => accountBrief.id === Number(accountId)
	);

	if (dismissed || !accountBrief) {
		return null;
	}

	const props = {
		accountExternalReferenceCode: accountBrief.externalReferenceCode,
		onDismiss: () => setDismissed(true),
	};

	if (
		userAccountModel.hasAccountRoleName(ACCOUNT_ADMINISTRATOR) ||
		userAccountModel.hasAccountRoleName(ACCOUNT_BUYER)
	) {
		return <AccountProjectsBanner {...props} />;
	}

	return (
		<ProjectAdminProjectsBanner
			{...props}
			accountId={accountId}
			userId={userId}
		/>
	);
}

export default function SubscriptionUpgradeBanner() {
	const accountId = Liferay.CommerceContext?.account?.accountId;
	const userId = Liferay.ThemeDisplay.getUserId();

	if (!Liferay.ThemeDisplay.isSignedIn() || !accountId || !userId) {
		return null;
	}

	return <DismissibleBanner accountId={accountId} userId={userId} />;
}
