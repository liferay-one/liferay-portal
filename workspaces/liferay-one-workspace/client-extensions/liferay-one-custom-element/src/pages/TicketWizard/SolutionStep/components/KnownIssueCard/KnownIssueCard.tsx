/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import ClayLabel from '@clayui/label';
import {useState} from 'react';
import Button from '~/components/Button/Button';
import {sub, translate} from '~/i18n';
import PersonalDataConfirmation from '~/pages/TicketWizard/components/PersonalDataConfirmation/PersonalDataConfirmation';
import TicketLink from '~/pages/TicketWizard/components/TicketLink/TicketLink';
import isLiferayURL from '~/pages/TicketWizard/utils/isLiferayURL';

import type {Word} from '~/i18n';
import type {KnownIssue} from '~/types/ticketWizard';

const FIX_STATUS_LABELS: Record<KnownIssue['fixStatus'], Word> = {
	'available': 'fix-available',
	'in-progress': 'fix-in-progress',
	'none': 'no-fix-yet',
};

type KnownIssueCardProps = {
	filesUnconfirmed: boolean;
	knownIssue: KnownIssue;
	onBack: () => void;
	onConfirmFiles: (confirmed: boolean) => void;
	onDecide: (confirmed: boolean) => void;
	onRequestFix: () => void;
	submitting: boolean;
};

function getFixStatusLabel({
	fixStatus,
	fixVersion,
	includedInVersion,
}: KnownIssue): string {
	if (includedInVersion) {
		return translate('included-in-your-version');
	}

	return fixStatus === 'available' && fixVersion
		? sub('fix-available-in-x', fixVersion)
		: translate(FIX_STATUS_LABELS[fixStatus]);
}

export default function KnownIssueCard({
	filesUnconfirmed,
	knownIssue,
	onBack,
	onConfirmFiles,
	onDecide,
	onRequestFix,
	submitting,
}: KnownIssueCardProps) {
	const [showConfirmation] = useState(filesUnconfirmed);

	const {
		fixStatus,
		includedInVersion,
		key,
		summary,
		title,
		url = '',
	} = knownIssue;

	const canRequestFix = fixStatus !== 'none' && !includedInVersion;

	return (
		<article
			aria-labelledby="ticket-wizard-known-issue-title"
			className="ticket-wizard-enter ticket-wizard-panel"
		>
			<div className="ticket-wizard-result-head">
				<ClayIcon aria-hidden="true" symbol="warning" />

				<h3
					className="ticket-wizard-card-title"
					id="ticket-wizard-known-issue-title"
				>
					{translate('known-issue')}
				</h3>

				<ClayLabel
					displayType={
						fixStatus === 'none' && !includedInVersion
							? 'secondary'
							: 'success'
					}
				>
					{getFixStatusLabel(knownIssue)}
				</ClayLabel>
			</div>

			<p>
				<strong>{title}</strong>
			</p>

			{summary !== title && <p>{summary}</p>}

			{key && isLiferayURL(url) && (
				<p>
					<TicketLink url={url}>
						{sub('view-x-in-liferay-jira', key)}
					</TicketLink>
				</p>
			)}

			{includedInVersion && (
				<p>
					{sub(
						'your-version-x-already-includes-this-fix-create-a-ticket-if-you-still-see-the-problem',
						includedInVersion
					)}
				</p>
			)}

			{canRequestFix && (
				<p className="lo-section-subtitle">
					{translate(
						'we-will-notify-you-in-one-liferay-and-on-your-ticket-when-the-fix-is-ready'
					)}
				</p>
			)}

			{canRequestFix && showConfirmation && (
				<PersonalDataConfirmation
					checked={!filesUnconfirmed}
					onChange={onConfirmFiles}
				/>
			)}

			<div className="ticket-wizard-actions">
				<Button
					className="ticket-wizard-back"
					disabled={submitting}
					displayType="link"
					onClick={onBack}
				>
					{translate('back')}
				</Button>

				<Button
					disabled={submitting}
					displayType="secondary"
					onClick={() => onDecide(Boolean(includedInVersion))}
				>
					{translate(
						includedInVersion
							? 'i-still-see-the-problem'
							: 'this-is-not-my-problem'
					)}
				</Button>

				{canRequestFix && (
					<Button
						aria-busy={submitting}
						aria-describedby={
							filesUnconfirmed
								? 'ticket-wizard-fix-files-missing'
								: undefined
						}
						disabled={filesUnconfirmed || submitting}
						onClick={onRequestFix}
					>
						{translate('request-the-fix')}
					</Button>
				)}

				{canRequestFix && filesUnconfirmed && (
					<small
						className="form-text"
						id="ticket-wizard-fix-files-missing"
					>
						{translate(
							'check-the-box-above-to-confirm-that-your-files-contain-no-personal-data'
						)}
					</small>
				)}
			</div>
		</article>
	);
}
