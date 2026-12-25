/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import ClayLink from '@clayui/link';
import {useEffect} from 'react';
import Button from '~/components/Button/Button';
import useJiraTicketURL from '~/hooks/useJiraTicketURL';
import {sub, translate} from '~/i18n';
import useUploadTicketFiles from '~/pages/TicketWizard/hooks/useUploadTicketFiles';
import routerPath from '~/utils/routerPath';

import type {Word} from '~/i18n';
import type {TicketFileUploadStatus} from '~/pages/TicketWizard/hooks/useUploadTicketFiles';
import type {CreatedTicket, TicketOutcome} from '~/types/ticketWizard';

type DoneStepProps = {
	files?: File[];
	knownIssueKey?: string;
	onRestart: () => void;
	onUploadingChange?: (uploading: boolean) => void;
	outcome?: TicketOutcome;
	ticket?: CreatedTicket;
};

const NO_FILES: File[] = [];

const UPLOAD_STATUS_LABELS: Record<TicketFileUploadStatus, Word> = {
	failed: 'failed',
	queued: 'waiting',
	uploaded: 'added',
	uploading: 'uploading',
};

function getMessages(
	outcome?: TicketOutcome,
	ticket?: CreatedTicket,
	knownIssueKey?: string
): {lead?: string; text?: string; title: string} {
	if (!ticket) {
		return {
			text: translate(
				'if-the-problem-occurs-again-you-can-start-a-new-request-at-any-time'
			),
			title: translate('glad-that-helped'),
		};
	}

	if (outcome === 'fix-requested') {
		const fixKey = knownIssueKey ?? ticket.hotfixKey;

		return fixKey
			? {
					lead: sub('we-created-x-to-request-the-fix-for-y', [
						ticket.ticketId,
						fixKey,
					]),
					text: translate(
						'we-will-notify-you-in-one-liferay-and-on-your-ticket-when-the-fix-is-ready'
					),
					title: translate('fix-requested'),
				}
			: {
					text: sub(
						'we-created-ticket-x-for-the-fix-we-will-update-you-there',
						ticket.ticketId
					),
					title: translate('fix-requested'),
				};
	}

	return {title: sub('ticket-x-created', ticket.ticketId)};
}

function ViewTicketLink({ticketId}: {ticketId: string}) {
	const ticketURL = useJiraTicketURL(ticketId);

	return (
		<ClayLink
			button
			displayType="primary"
			href={ticketURL}
			messages={{
				opensNewWindow: ` (${translate('opens-in-a-new-tab')})`,
			}}
			rel="noreferrer"
			target="_blank"
		>
			{sub('view-ticket-x', ticketId)}
		</ClayLink>
	);
}

function getUploaderURL(ticketId: string) {
	return `${routerPath().ticketAttachments()}/#/new/${encodeURIComponent(ticketId)}`;
}

function TicketFileUploads({
	failedCount,
	onRetry,
	ticketId,
	uploadedCount,
	uploading,
	uploads,
}: {
	failedCount: number;
	onRetry: () => void;
	ticketId: string;
	uploadedCount: number;
	uploading: boolean;
	uploads: {file: File; status: TicketFileUploadStatus}[];
}) {
	if (!uploads.length) {
		return null;
	}

	return (
		<div className="text-left w-100">
			<p>
				<strong>{translate('adding-your-files-to-the-ticket')}</strong>
			</p>

			<p>
				{sub('files-added-x-of-y', [
					String(uploadedCount),
					String(uploads.length),
				])}
			</p>

			<ul
				aria-label={translate('attachments')}
				className="ticket-wizard-files"
			>
				{uploads.map(({file, status}, index) => (
					<li key={`${index}-${file.name}`}>
						<ClayIcon symbol="document" />

						<span className="ticket-wizard-file-name">
							{file.name}
						</span>

						<span className="ticket-wizard-file-size">
							{translate(UPLOAD_STATUS_LABELS[status])}
						</span>
					</li>
				))}
			</ul>

			{!uploading && !failedCount && (
				<p className="mt-3">
					{translate('your-files-were-added-to-the-ticket')}
				</p>
			)}

			{!uploading && failedCount > 0 && (
				<>
					<p className="mt-3">
						{sub(
							'files-that-could-not-be-added-x',
							String(failedCount)
						)}
					</p>

					<div className="ticket-wizard-actions">
						<Button displayType="secondary" onClick={onRetry}>
							{translate('try-the-failed-files-again')}
						</Button>

						<ClayLink
							button
							displayType="secondary"
							href={getUploaderURL(ticketId)}
							messages={{
								opensNewWindow: ` (${translate('opens-in-a-new-tab')})`,
							}}
							rel="noreferrer"
							target="_blank"
						>
							{translate('open-the-file-uploader')}
						</ClayLink>
					</div>
				</>
			)}
		</div>
	);
}

export default function DoneStep({
	files = NO_FILES,
	knownIssueKey,
	onRestart,
	onUploadingChange,
	outcome,
	ticket,
}: DoneStepProps) {
	const {lead, text, title} = getMessages(outcome, ticket, knownIssueKey);

	const uploadTicketId = ticket?.ticketId;

	const {failedCount, retry, uploadedCount, uploading, uploads} =
		useUploadTicketFiles({files, ticketId: uploadTicketId});

	useEffect(() => {
		onUploadingChange?.(uploading);

		return () => onUploadingChange?.(false);
	}, [onUploadingChange, uploading]);

	return (
		<section
			aria-labelledby="ticket-wizard-done-title"
			className="ticket-wizard-card ticket-wizard-outcome"
			role="status"
		>
			<ClayIcon
				aria-hidden="true"
				className="ticket-wizard-outcome-icon"
				symbol="check-circle-full"
			/>

			<h2
				className="ticket-wizard-card-title"
				data-step-heading
				id="ticket-wizard-done-title"
				tabIndex={-1}
			>
				{title}
			</h2>

			{lead && (
				<p>
					<strong>{lead}</strong>
				</p>
			)}

			{text && <p>{text}</p>}

			{uploadTicketId && (
				<TicketFileUploads
					failedCount={failedCount}
					onRetry={retry}
					ticketId={uploadTicketId}
					uploadedCount={uploadedCount}
					uploading={uploading}
					uploads={uploads}
				/>
			)}

			<div className="ticket-wizard-actions">
				{ticket && <ViewTicketLink ticketId={ticket.ticketId} />}

				<Button
					disabled={uploading}
					displayType="secondary"
					onClick={onRestart}
				>
					{translate('start-another-request')}
				</Button>
			</div>

			{uploading && (
				<p>
					{translate(
						'wait-until-your-files-are-added-to-start-another-request'
					)}
				</p>
			)}
		</section>
	);
}
