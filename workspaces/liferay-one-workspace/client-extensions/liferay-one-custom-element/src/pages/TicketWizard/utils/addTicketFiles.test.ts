/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import addTicketFiles from './addTicketFiles';
import {MAXIMUM_FILE_COUNT, MAXIMUM_FILE_SIZE} from './ticketFileConstants';

const logFile = new File(['log'], 'liferay.log');

describe('[MOD-TICKETWIZARD-ADDTICKETFILES] addTicketFiles', () => {
	it('adds files of a supported type to the current files', () => {
		const screenshot = new File(['image'], 'Screenshot.PNG');

		expect(addTicketFiles([logFile], [screenshot])).toEqual({
			fileProblems: [],
			files: [logFile, screenshot],
		});
	});

	it('refuses a file of another type or without an extension', () => {
		expect(
			addTicketFiles(
				[],
				[new File([''], 'tool.exe'), logFile, new File([''], 'log')]
			)
		).toEqual({
			fileProblems: [
				{fileName: 'tool.exe', reason: 'type'},
				{fileName: 'log', reason: 'type'},
			],
			files: [logFile],
		});
	});

	it('refuses a file that is too large', () => {
		const largeFile = new File([''], 'large.zip');

		Object.defineProperty(largeFile, 'size', {
			value: MAXIMUM_FILE_SIZE + 1,
		});

		expect(addTicketFiles([], [largeFile])).toEqual({
			fileProblems: [{fileName: 'large.zip', reason: 'size'}],
			files: [],
		});
	});

	it('stops at the maximum number of files', () => {
		const files = Array.from(
			{length: MAXIMUM_FILE_COUNT - 1},
			(_, index) => new File(['log'], `${index}.log`)
		);

		const result = addTicketFiles(files, [logFile, logFile, logFile]);

		expect(result.files).toHaveLength(MAXIMUM_FILE_COUNT);
		expect(result.fileProblems).toEqual([
			{fileName: 'liferay.log', reason: 'count'},
		]);
	});
});
