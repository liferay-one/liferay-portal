/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {sub} from '~/i18n';
import formatFileSize from '~/pages/TicketAttachments/utils/formatFileSize';
import {
	MAXIMUM_FILE_COUNT,
	MAXIMUM_FILE_SIZE,
} from '~/pages/TicketWizard/utils/ticketFileConstants';

import type {TicketFileProblem} from '~/pages/TicketWizard/utils/addTicketFiles';

function getProblemText({fileName, reason}: TicketFileProblem): string {
	if (reason === 'count') {
		return sub(
			'you-cannot-upload-more-than-x-files',
			String(MAXIMUM_FILE_COUNT)
		);
	}

	return reason === 'size'
		? sub('x-is-larger-than-x', [
				fileName,
				formatFileSize(String(MAXIMUM_FILE_SIZE)),
			])
		: sub('x-is-not-a-supported-file-type', fileName);
}

export default function FileProblems({
	problems,
}: {
	problems: TicketFileProblem[];
}) {
	if (!problems.length) {
		return null;
	}

	return (
		<ul className="ticket-wizard-file-problems" role="alert">
			{problems.map((problem, index) => (
				<li key={`${index}-${problem.fileName}`}>
					{getProblemText(problem)}
				</li>
			))}
		</ul>
	);
}
