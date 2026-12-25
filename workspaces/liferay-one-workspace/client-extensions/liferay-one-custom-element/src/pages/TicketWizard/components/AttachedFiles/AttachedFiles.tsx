/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import Button from '~/components/Button/Button';
import {translate} from '~/i18n';
import formatFileSize from '~/pages/TicketAttachments/utils/formatFileSize';

type AttachedFilesProps = {
	files: File[];
	onRemoveFile: (file: File) => void;
};

export default function AttachedFiles({
	files,
	onRemoveFile,
}: AttachedFilesProps) {
	if (!files.length) {
		return null;
	}

	return (
		<ul
			aria-label={translate('attachments')}
			className="ticket-wizard-attachment-list"
		>
			{files.map((file, index) => (
				<li
					className="ticket-wizard-attachment"
					key={`${index}-${file.name}`}
				>
					<span
						aria-hidden="true"
						className="ticket-wizard-attachment-icon"
					>
						<ClayIcon symbol="folder" />
					</span>

					<span className="ticket-wizard-attachment-info">
						<span className="ticket-wizard-attachment-name">
							{file.name}
						</span>

						<span className="ticket-wizard-attachment-size">
							{formatFileSize(String(file.size))}
						</span>
					</span>

					<Button
						aria-label={`${translate('remove')}: ${file.name}`}
						displayType="secondary"
						onClick={() => onRemoveFile(file)}
						size="sm"
					>
						{translate('remove')}
					</Button>
				</li>
			))}
		</ul>
	);
}
