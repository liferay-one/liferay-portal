/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import classNames from 'classnames';
import {useDropzone} from 'react-dropzone';
import {sub, translate} from '~/i18n';
import formatFileSize from '~/pages/TicketAttachments/utils/formatFileSize';
import AttachedFiles from '~/pages/TicketWizard/components/AttachedFiles/AttachedFiles';
import BrowseFiles from '~/pages/TicketWizard/components/BrowseFiles/BrowseFiles';
import FileProblems from '~/pages/TicketWizard/components/FileProblems/FileProblems';
import PersonalDataConfirmation from '~/pages/TicketWizard/components/PersonalDataConfirmation/PersonalDataConfirmation';
import {
	MAXIMUM_FILE_COUNT,
	MAXIMUM_FILE_SIZE,
} from '~/pages/TicketWizard/utils/ticketFileConstants';

import type {TicketFileProblem} from '~/pages/TicketWizard/utils/addTicketFiles';

type AttachmentsProps = {
	caption?: string;
	files: File[];
	filesUnconfirmed: boolean;
	onAddFiles: (files: File[]) => void;
	onConfirmFiles: (confirmed: boolean) => void;
	onRemoveFile: (file: File) => void;
	problems: TicketFileProblem[];
};

export default function Attachments({
	caption,
	files,
	filesUnconfirmed,
	onAddFiles,
	onConfirmFiles,
	onRemoveFile,
	problems,
}: AttachmentsProps) {
	const {getRootProps, isDragActive} = useDropzone({
		noClick: true,
		noKeyboard: true,
		onDrop: (droppedFiles) => onAddFiles(droppedFiles),
	});

	return (
		<div
			aria-labelledby="ticket-wizard-attachments-label"
			className="ticket-wizard-attachments"
			role="group"
		>
			<div className="ticket-wizard-attachments-heading">
				<span
					className="ticket-wizard-legend"
					id="ticket-wizard-attachments-label"
				>
					{translate('attachments')}

					<span className="ticket-wizard-optional">
						{translate('optional')}
					</span>
				</span>

				{caption && (
					<small className="d-block form-text">{caption}</small>
				)}
			</div>

			<AttachedFiles files={files} onRemoveFile={onRemoveFile} />

			<div
				{...getRootProps({
					className: classNames('ticket-wizard-drop', {
						'ticket-wizard-drop-active': isDragActive,
					}),
				})}
			>
				<ClayIcon symbol="upload" />

				<div className="ticket-wizard-drop-line">
					<span>{translate('drag-and-drop-files-here-or')}</span>

					<BrowseFiles
						label={translate('attachments')}
						onAddFiles={onAddFiles}
					/>
				</div>

				<small className="ticket-wizard-drop-caption">
					{sub(
						'logs-screenshots-har-files-or-thread-dumps-up-to-x-files-x-each',
						[
							String(MAXIMUM_FILE_COUNT),
							formatFileSize(String(MAXIMUM_FILE_SIZE)),
						]
					)}
				</small>
			</div>

			<FileProblems problems={problems} />

			{!!files.length && (
				<PersonalDataConfirmation
					checked={!filesUnconfirmed}
					onChange={onConfirmFiles}
				/>
			)}
		</div>
	);
}
