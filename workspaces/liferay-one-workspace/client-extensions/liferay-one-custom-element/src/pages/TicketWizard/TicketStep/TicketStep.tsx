/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import ClayIcon from '@clayui/icon';
import {useRef, useState} from 'react';
import Button from '~/components/Button/Button';
import {sub, translate, translateLabel} from '~/i18n';
import Attachments from '~/pages/TicketWizard/components/Attachments/Attachments';
import ProjectRefusalMessage from '~/pages/TicketWizard/components/ProjectRefusalMessage/ProjectRefusalMessage';
import TicketField from '~/pages/TicketWizard/components/TicketField/TicketField';
import getProjectRefusalMessageKey from '~/pages/TicketWizard/utils/getProjectRefusalMessageKey';
import getSubmitErrorMessageKey from '~/pages/TicketWizard/utils/getSubmitErrorMessageKey';
import {SUMMARY_MAXIMUM_LENGTH} from '~/pages/TicketWizard/utils/ticketDetailsUtils';
import {getIconSpriteMap} from '~/services/liferay/liferay';

import MoreFiles from './components/MoreFiles/MoreFiles';

import type {FormEvent} from 'react';
import type {Word} from '~/i18n';
import type {TicketFileProblem} from '~/pages/TicketWizard/utils/addTicketFiles';
import type {
	TicketDetail,
	TicketDetails,
} from '~/pages/TicketWizard/utils/ticketDetailsUtils';
import type {EngineerReason, TicketOption} from '~/types/ticketWizard';

const REASON_LABELS: Record<EngineerReason, Word> = {
	'critical': 'this-problem-is-urgent-a-support-engineer-must-look-at-it-now',
	'human-requested':
		'you-asked-for-a-support-engineer-a-support-engineer-continues-from-here',
	'liferay-action':
		'only-liferay-can-make-this-change-a-support-engineer-continues-from-here',
	'low-confidence':
		'ai-did-not-find-a-reliable-answer-a-support-engineer-can-help-you',
};

type TicketStepProps = {
	accountName: string;
	analysisUnavailable: boolean;
	askedDetails: TicketDetail[];
	components: TicketOption[];
	contextIncomplete?: boolean;
	description: string;
	details: TicketDetails;
	emptyDetails: TicketDetail[];
	exitForm?: boolean;
	fileProblems: TicketFileProblem[];
	files: File[];
	filesUnconfirmed: boolean;
	offeringName: string;
	onAddFiles: (files: File[]) => void;
	onBack: () => void;
	onChangeDescription: (description: string) => void;
	onChangeDetail: (detail: TicketDetail, value: string) => void;
	onConfirmFiles: (confirmed: boolean) => void;
	onRemoveFile: (file: File) => void;
	onSubmit: () => void;
	reason?: EngineerReason;
	showNoSolution: boolean;
	submitErrorCode?: string;
	submitFailed: boolean;
	submitting: boolean;
	suggestedDetails: TicketDetail[];
	summary: string;
	systemStatuses: TicketOption[];
	version: string;
};

export default function TicketStep({
	accountName,
	analysisUnavailable,
	askedDetails,
	components,
	contextIncomplete = false,
	description,
	details,
	emptyDetails,
	exitForm = false,
	fileProblems,
	files,
	filesUnconfirmed,
	offeringName,
	onAddFiles,
	onBack,
	onChangeDescription,
	onChangeDetail,
	onConfirmFiles,
	onRemoveFile,
	onSubmit,
	reason,
	showNoSolution,
	submitErrorCode,
	submitFailed,
	submitting,
	suggestedDetails,
	summary,
	systemStatuses,
	version,
}: TicketStepProps) {
	const formRef = useRef<HTMLFormElement>(null);

	const [analysisUnavailableAlert] = useState(() => (
		<ClayAlert displayType="warning" spritemap={getIconSpriteMap()}>
			{translate(
				'ai-suggestions-are-not-available-enter-the-missing-details-to-create-the-ticket'
			)}
		</ClayAlert>
	));

	const [showErrors, setShowErrors] = useState(false);

	const descriptionEmpty = !description.trim();

	const descriptionHint = [
		accountName && sub('the-account-x', accountName),
		offeringName && sub('the-offering-x', offeringName),
		version && sub('the-liferay-version-x', version),
		translate('the-environment-and-system-status-below'),
		!analysisUnavailable &&
			!exitForm &&
			translate('what-this-assistant-already-checked'),
	]
		.filter(Boolean)
		.join(', ');

	const getFirstInvalidId = () => {
		if (emptyDetails.includes('summary')) {
			return 'ticket-wizard-summary';
		}

		if (descriptionEmpty) {
			return 'ticket-wizard-description';
		}

		return `ticket-wizard-${emptyDetails[0]}`;
	};

	const getFieldProps = (detail: TicketDetail) => ({
		errorMessage:
			showErrors && emptyDetails.includes(detail)
				? translate('this-field-is-required')
				: undefined,
		id: `ticket-wizard-${detail}`,
		onChange: (value: string) => onChangeDetail(detail, value),
		required: true,
		suggested:
			suggestedDetails.includes(detail) && Boolean(details[detail]),
	});

	const handleSubmit = (event: FormEvent) => {
		event.preventDefault();

		if (!emptyDetails.length && !descriptionEmpty) {
			onSubmit();

			return;
		}

		setShowErrors(true);

		formRef.current
			?.querySelector<HTMLElement>(`#${getFirstInvalidId()}`)
			?.focus();
	};

	return (
		<section
			aria-labelledby="ticket-wizard-ticket-title"
			className="ticket-wizard-card"
		>
			<div className="ticket-wizard-heading">
				<ClayIcon
					aria-hidden="true"
					className="ticket-wizard-heading-icon"
					symbol="document"
				/>

				<h2
					className="ticket-wizard-card-title"
					data-step-heading
					id="ticket-wizard-ticket-title"
					tabIndex={-1}
				>
					{translate('create-a-ticket')}
				</h2>
			</div>

			{exitForm ? (
				<>
					{reason && (
						<p className="ticket-wizard-card-intro">
							{translate(REASON_LABELS[reason])}
						</p>
					)}

					<p className="lo-section-subtitle ticket-wizard-card-intro">
						{translate(
							'we-added-your-account-project-liferay-version-and-environment-tell-us-about-the-problem-and-a-support-engineer-will-pick-it-up'
						)}
					</p>
				</>
			) : analysisUnavailable ? (
				analysisUnavailableAlert
			) : (
				<>
					{showNoSolution && (
						<p className="ticket-wizard-card-intro">
							{translate(
								'we-did-not-find-an-answer-or-a-known-issue-so-we-prepared-a-ticket-for-you'
							)}
						</p>
					)}

					<p className="lo-section-subtitle ticket-wizard-card-intro">
						{translate(
							'we-prepared-these-details-based-on-your-description-please-review-them-and-correct-anything-that-is-not-accurate'
						)}
					</p>
				</>
			)}

			<form noValidate onSubmit={handleSubmit} ref={formRef}>
				<TicketField
					{...getFieldProps('summary')}
					label={translate('ticket-summary')}
					maxLength={SUMMARY_MAXIMUM_LENGTH}
					placeholder={translate(
						'summarize-the-problem-in-one-sentence'
					)}
					value={summary}
				/>

				<TicketField
					errorMessage={
						showErrors && descriptionEmpty
							? translate('this-field-is-required')
							: undefined
					}
					helpText={`${translate(
						'add-anything-that-helps-support-steps-to-reproduce-the-exact-error-when-it-started'
					)} ${sub('the-ticket-also-gets-x', descriptionHint)}`}
					id="ticket-wizard-description"
					label={translate('what-seems-to-be-the-problem')}
					multiline
					onChange={onChangeDescription}
					placeholder={translate(
						'say-what-happened-what-you-expected-when-it-started-and-who-is-affected'
					)}
					required
					value={description}
				/>

				{askedDetails.includes('componentKey') && (
					<TicketField
						{...getFieldProps('componentKey')}
						label={translate('component')}
						options={components}
						value={details.componentKey}
					/>
				)}

				<TicketField
					{...getFieldProps('systemStatusKey')}
					helpText={translate(
						'the-system-status-sets-the-priority-of-the-ticket'
					)}
					label={translate('system-status')}
					options={systemStatuses.map(({key, name}) => ({
						key,
						name: translateLabel(name),
					}))}
					value={details.systemStatusKey}
				/>

				{exitForm ? (
					<Attachments
						files={files}
						filesUnconfirmed={filesUnconfirmed}
						onAddFiles={onAddFiles}
						onConfirmFiles={onConfirmFiles}
						onRemoveFile={onRemoveFile}
						problems={fileProblems}
					/>
				) : (
					<MoreFiles
						files={files}
						filesUnconfirmed={filesUnconfirmed}
						onAddFiles={onAddFiles}
						onConfirmFiles={onConfirmFiles}
						onRemoveFile={onRemoveFile}
						problems={fileProblems}
					/>
				)}

				{showErrors && (!!emptyDetails.length || descriptionEmpty) && (
					<p className="ticket-wizard-error-summary" role="alert">
						{translate(
							'check-the-highlighted-fields-to-create-your-ticket'
						)}
					</p>
				)}

				{submitFailed && (
					<ClayAlert
						displayType="danger"
						spritemap={getIconSpriteMap()}
					>
						{getProjectRefusalMessageKey(submitErrorCode) ? (
							<ProjectRefusalMessage code={submitErrorCode} />
						) : (
							translate(getSubmitErrorMessageKey(submitErrorCode))
						)}
					</ClayAlert>
				)}

				<div className="ticket-wizard-actions">
					<Button
						disabled={submitting}
						displayType="secondary"
						onClick={onBack}
					>
						{translate('back')}
					</Button>

					<Button
						aria-busy={submitting}
						aria-describedby={
							[
								contextIncomplete &&
									'ticket-wizard-ticket-context-missing',
								filesUnconfirmed &&
									'ticket-wizard-ticket-files-missing',
							]
								.filter(Boolean)
								.join(' ') || undefined
						}
						disabled={
							contextIncomplete || filesUnconfirmed || submitting
						}
						type="submit"
					>
						{translate(
							submitting
								? 'creating-your-ticket'
								: 'create-ticket'
						)}
					</Button>

					{contextIncomplete && (
						<small
							className="form-text"
							id="ticket-wizard-ticket-context-missing"
						>
							{translate(
								'complete-the-support-context-before-you-create-the-ticket'
							)}
						</small>
					)}

					{filesUnconfirmed && (
						<small
							className="form-text"
							id="ticket-wizard-ticket-files-missing"
						>
							{translate(
								'check-the-box-above-to-confirm-that-your-files-contain-no-personal-data'
							)}
						</small>
					)}
				</div>
			</form>
		</section>
	);
}
