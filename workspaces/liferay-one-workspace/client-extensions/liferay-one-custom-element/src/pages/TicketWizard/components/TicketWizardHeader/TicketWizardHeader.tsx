/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import Button from '~/components/Button/Button';
import {translate} from '~/i18n';

import type {ReactNode} from 'react';

type TicketWizardHeaderProps = {
	askEngineerDisabled?: boolean;
	children?: ReactNode;
	onAskEngineer: () => void;
	showAskEngineer: boolean;
};

export default function TicketWizardHeader({
	askEngineerDisabled,
	children,
	onAskEngineer,
	showAskEngineer,
}: TicketWizardHeaderProps) {
	return (
		<div className="ticket-wizard-header">
			<div className="ticket-wizard-header-main">
				<div className="ticket-wizard-header-text">
					<div className="ticket-wizard-title-row">
						<h1 className="ticket-wizard-title">
							{translate('get-help-from-liferay-support')}
						</h1>

						<span className="beta-badge-label">
							{translate('ai-assistant')}
						</span>
					</div>

					<p className="lo-section-subtitle ticket-wizard-subtitle">
						{translate(
							'describe-the-problem-and-we-will-look-for-a-solution-if-you-still-need-help-we-will-prepare-a-support-ticket-for-you'
						)}
					</p>
				</div>

				{showAskEngineer && (
					<Button
						disabled={askEngineerDisabled}
						displayType="secondary"
						onClick={onAskEngineer}
						prependIcon="file-template"
						size="sm"
					>
						{translate('create-a-ticket')}
					</Button>
				)}
			</div>

			{children}
		</div>
	);
}
