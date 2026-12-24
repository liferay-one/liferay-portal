/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import ClayForm, {ClayInput} from '@clayui/form';
import Button from '~/components/Button/Button';
import {sub, translate} from '~/i18n';
import {getIconSpriteMap} from '~/services/liferay/liferay';

import FileDrop from './components/FileDrop/FileDrop';
import WritingHints from './components/WritingHints/WritingHints';
import WritingTips from './components/WritingTips/WritingTips';

import type {TicketFileProblem} from '~/pages/TicketWizard/utils/addTicketFiles';

const DESCRIPTION_MINIMUM_LENGTH = 15;

type DescribeStepProps = {
	description: string;
	fileProblems: TicketFileProblem[];
	files: File[];
	filesUnconfirmed: boolean;
	onAddFiles: (files: File[]) => void;
	onBack: () => void;
	onChangeDescription: (description: string) => void;
	onConfirmFiles: (confirmed: boolean) => void;
	onContinue: () => void;
	onRemoveFile: (file: File) => void;
	questions: string[];
};

export default function DescribeStep({
	description,
	fileProblems,
	files,
	filesUnconfirmed,
	onAddFiles,
	onBack,
	onChangeDescription,
	onConfirmFiles,
	onContinue,
	onRemoveFile,
	questions,
}: DescribeStepProps) {
	const descriptionLength = description.trim().length;

	return (
		<>
			<section
				aria-labelledby="ticket-wizard-describe-title"
				className="ticket-wizard-card"
			>
				<h2
					className="ticket-wizard-card-title"
					data-step-heading
					id="ticket-wizard-describe-title"
					tabIndex={-1}
				>
					{translate('describe-your-problem')}
				</h2>

				<ClayForm.Group>
					<label htmlFor="ticket-wizard-description">
						{translate('what-seems-to-be-the-problem')}
					</label>

					<ClayInput
						aria-describedby="ticket-wizard-description-length"
						className="ticket-wizard-textarea"
						component="textarea"
						id="ticket-wizard-description"
						onChange={(event) =>
							onChangeDescription(event.target.value)
						}
						onPaste={(event) => {
							const pastedFiles = [...event.clipboardData.files];

							if (pastedFiles.length) {
								event.preventDefault();

								onAddFiles(pastedFiles);
							}
						}}
						placeholder={translate(
							'say-what-happened-what-you-expected-when-it-started-and-who-is-affected'
						)}
						value={description}
					/>

					<small
						className="form-text ticket-wizard-counter"
						id="ticket-wizard-description-length"
					>
						{sub('x-of-at-least-x-characters', [
							String(descriptionLength),
							String(DESCRIPTION_MINIMUM_LENGTH),
						])}
					</small>
				</ClayForm.Group>

				<WritingHints description={description} />

				<FileDrop
					files={files}
					filesUnconfirmed={filesUnconfirmed}
					onAddFiles={onAddFiles}
					onConfirmFiles={onConfirmFiles}
					onRemoveFile={onRemoveFile}
					problems={fileProblems}
				/>

				<WritingTips open={!questions.length} />

				<div className="ticket-wizard-actions">
					<Button displayType="secondary" onClick={onBack}>
						{translate('back')}
					</Button>

					<Button
						aria-describedby={
							filesUnconfirmed
								? 'ticket-wizard-describe-files-missing'
								: undefined
						}
						disabled={
							descriptionLength < DESCRIPTION_MINIMUM_LENGTH ||
							filesUnconfirmed
						}
						onClick={onContinue}
					>
						{translate('find-an-answer')}
					</Button>

					{filesUnconfirmed && (
						<small
							className="form-text"
							id="ticket-wizard-describe-files-missing"
						>
							{translate(
								'check-the-box-above-to-confirm-that-your-files-contain-no-personal-data'
							)}
						</small>
					)}
				</div>
			</section>

			{!!questions.length && (
				<ClayAlert
					className="ticket-wizard-enter"
					displayType="info"
					spritemap={getIconSpriteMap()}
				>
					<strong className="d-block">
						{translate('tell-us-more')}
					</strong>

					{translate(
						'add-the-answers-to-these-questions-to-your-description'
					)}

					<ul className="mb-0 mt-2">
						{questions.map((question) => (
							<li key={question}>{question}</li>
						))}
					</ul>
				</ClayAlert>
			)}
		</>
	);
}
