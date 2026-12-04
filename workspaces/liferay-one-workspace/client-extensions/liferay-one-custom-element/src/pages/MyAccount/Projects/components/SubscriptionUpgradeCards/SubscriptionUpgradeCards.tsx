/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayButton from '@clayui/button';
import ClayIcon from '@clayui/icon';
import {useAccount} from '~/context/AccountContext';
import {useProject} from '~/context/ProjectContext';
import {useSubscriptionUpgrades} from '~/hooks/useSubscriptionUpgrades';
import i18n, {Word} from '~/i18n';
import {isUnassignedProject} from '~/pages/MyAccount/Projects/utils/isUnassignedProject';
import {Liferay} from '~/services/liferay/liferay';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';
import {getSiteURL} from '~/utils/siteUtils';

import './SubscriptionUpgradeCards.css';

type SubscriptionUpgradeCardsProps = {
	productExternalReferenceCode: string;
	skuExternalReferenceCodes: string[];
};

const subscriptionUpgradeCards: Partial<
	Record<SubscriptionUpgradeType, {description: Word; title: Word}>
> = {
	[SubscriptionUpgradeType.CMP_ADD_ON]: {
		description:
			'streamline-how-you-create-and-publish-content-add-our-content-marketing-platform-to-your-liferay-platform-now',
		title: 'content-marketing-platform',
	},
};

export default function SubscriptionUpgradeCards({
	productExternalReferenceCode,
	skuExternalReferenceCodes,
}: SubscriptionUpgradeCardsProps) {
	const {account} = useAccount();

	const {projectId} = useProject();

	const {data: subscriptionUpgrades = []} = useSubscriptionUpgrades(
		isUnassignedProject(projectId) ? '' : projectId
	);

	return (
		<>
			{subscriptionUpgrades
				.filter(
					(subscriptionUpgrade) =>
						skuExternalReferenceCodes.includes(
							subscriptionUpgrade.currentSkuExternalReferenceCode
						) && subscriptionUpgradeCards[subscriptionUpgrade.type]
				)
				.map((subscriptionUpgrade) => {
					const {description, title} =
						subscriptionUpgradeCards[subscriptionUpgrade.type]!;

					return (
						<div
							className="d-flex flex-shrink-0 ml-lg-4 mt-3 p-3 subscription-upgrade-card"
							key={subscriptionUpgrade.key}
						>
							<ClayIcon
								className="flex-shrink-0 mr-3 subscription-upgrade-card-icon"
								symbol="plus-squares"
							/>

							<div>
								<strong className="d-block">
									{i18n.translate(title)}
								</strong>

								<p className="mb-2 text-muted">
									{i18n.translate(description)}
								</p>

								<ClayButton
									className="font-weight-semi-bold text-primary"
									displayType="unstyled"
									onClick={() =>
										Liferay.Util.navigate(
											`${getSiteURL()}/product-purchase?${new URLSearchParams(
												{
													accountExternalReferenceCode:
														account?.externalReferenceCode ??
														'',
													currentProductExternalReferenceCode:
														productExternalReferenceCode,
													productId: String(
														subscriptionUpgrade.targetProductId
													),
													projectExternalReferenceCode:
														projectId,
													subscriptionUpgradeKey:
														subscriptionUpgrade.key,
													upgradeType:
														subscriptionUpgrade.type,
												}
											)}#/`
										)
									}
								>
									{i18n.translate('upgrade-now')}

									<ClayIcon
										className="ml-2"
										symbol="order-arrow-right"
									/>
								</ClayButton>
							</div>
						</div>
					);
				})}
		</>
	);
}
