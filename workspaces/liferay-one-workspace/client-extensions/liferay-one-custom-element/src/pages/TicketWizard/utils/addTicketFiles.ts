/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {
	MAXIMUM_FILE_COUNT,
	MAXIMUM_FILE_SIZE,
} from '~/pages/TicketWizard/utils/ticketFileConstants';

const ALLOWED_FILE_EXTENSIONS = [
	'csv',
	'gif',
	'gz',
	'har',
	'jpeg',
	'jpg',
	'json',
	'log',
	'md',
	'pdf',
	'png',
	'tgz',
	'txt',
	'webp',
	'xml',
	'zip',
];

export type TicketFileProblem = {
	fileName: string;
	reason: 'count' | 'size' | 'type';
};

function getFileProblem(
	{name, size}: File,
	fileCount: number
): TicketFileProblem['reason'] | undefined {
	if (fileCount >= MAXIMUM_FILE_COUNT) {
		return 'count';
	}

	const extension = name.includes('.')
		? name.slice(name.lastIndexOf('.') + 1).toLowerCase()
		: '';

	if (!ALLOWED_FILE_EXTENSIONS.includes(extension)) {
		return 'type';
	}

	return size > MAXIMUM_FILE_SIZE ? 'size' : undefined;
}

export default function addTicketFiles(
	files: File[],
	newFiles: File[]
): {fileProblems: TicketFileProblem[]; files: File[]} {
	const fileProblems: TicketFileProblem[] = [];
	const ticketFiles = [...files];

	for (const file of newFiles) {
		const reason = getFileProblem(file, ticketFiles.length);

		if (!reason) {
			ticketFiles.push(file);

			continue;
		}

		fileProblems.push({fileName: file.name, reason});

		if (reason === 'count') {
			break;
		}
	}

	return {fileProblems, files: ticketFiles};
}
