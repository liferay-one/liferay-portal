/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import Button from '~/components/Button/Button';
import {translate} from '~/i18n';
import MarkdownText from '~/pages/TicketWizard/components/MarkdownText/MarkdownText';
import TicketLink from '~/pages/TicketWizard/components/TicketLink/TicketLink';
import isLiferayURL from '~/pages/TicketWizard/utils/isLiferayURL';

import type {TicketAnswer} from '~/types/ticketWizard';

type AnswerCardProps = {
	answer: TicketAnswer;
	onBack?: () => void;
	onReject: () => void;
	onSolve: () => void;
	rejected: boolean;
};

export default function AnswerCard({
	answer,
	onBack,
	onReject,
	onSolve,
	rejected,
}: AnswerCardProps) {
	const sources = answer.sources.filter(({url}) => isLiferayURL(url));

	return (
		<article
			aria-labelledby="ticket-wizard-answer-title"
			className="ticket-wizard-enter ticket-wizard-panel"
		>
			<div className="ticket-wizard-result-head">
				<ClayIcon
					aria-hidden="true"
					className="ticket-wizard-answer-icon"
					symbol="stars"
				/>

				<h3
					className="ticket-wizard-card-title"
					id="ticket-wizard-answer-title"
				>
					{translate('likely-answer')}
				</h3>

				<span className="beta-badge-label">
					{translate('ai-assistant')}
				</span>
			</div>

			<MarkdownText text={answer.text} />

			{!!sources.length && (
				<div>
					<p className="card-subtitle">{translate('sources')}</p>

					<ul className="ticket-wizard-sources">
						{sources.map(({title, url}) => (
							<li key={title}>
								<TicketLink url={url}>{title}</TicketLink>
							</li>
						))}
					</ul>
				</div>
			)}

			{rejected && (
				<p>
					{translate(
						'thank-you-we-use-this-information-in-your-ticket'
					)}
				</p>
			)}

			<div className="ticket-wizard-actions">
				{onBack && (
					<Button
						className="ticket-wizard-back"
						displayType="link"
						onClick={onBack}
					>
						{translate('back')}
					</Button>
				)}

				<Button displayType="secondary" onClick={onReject}>
					{translate('not-quite')}
				</Button>

				<Button onClick={onSolve}>{translate('this-solved-it')}</Button>
			</div>

			<p className="ticket-wizard-answer-note">
				{translate(
					'ai-wrote-this-answer-check-it-before-you-act-on-it'
				)}
			</p>
		</article>
	);
}
