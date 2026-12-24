/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, renderHook, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useUploadTicketFiles from './useUploadTicketFiles';

const mocks = vi.hoisted(() => ({
	abortGenerateMd5: vi.fn(),
	abortInitiateUpload: vi.fn(),
	abortUpload: vi.fn(),
	generateMd5: vi.fn(),
	initiateUpload: vi.fn(),
	uploadFile: vi.fn(),
}));

vi.mock('~/hooks/useGenerateFileMd5', () => ({
	default: () => ({
		abortGenerateMd5: mocks.abortGenerateMd5,
		generateMd5: mocks.generateMd5,
		loading: false,
		md5: null,
	}),
}));
vi.mock('~/hooks/useTicketAttachmentsInitiateUpload', () => ({
	default: () => ({
		abort: mocks.abortInitiateUpload,
		gcsSessionURL: '',
		initiateUpload: mocks.initiateUpload,
		loading: false,
		ticketAttachmentId: '',
	}),
}));
vi.mock('~/hooks/useGCSUploadFile', () => ({
	default: () => ({
		abortUpload: mocks.abortUpload,
		loading: false,
		progress: 0,
		uploadFile: mocks.uploadFile,
	}),
}));

type Deferred = {resolve: (value: unknown) => void};

function createFile(name: string) {
	return new File(['content'], name, {type: 'text/plain'});
}

function stubUploadSuccess() {
	mocks.generateMd5.mockImplementation(async ({file}: {file: File}) => ({
		hash: `md5-${file.name}`,
		success: true,
	}));

	mocks.initiateUpload.mockResolvedValue({
		success: true,
		uploadProperties: {
			gcsSessionURL: 'https://storage.example.com/session',
			projectKey: 'LPD',
			ticketAttachmentId: 'attachment-1',
		},
	});

	mocks.uploadFile.mockResolvedValue({
		success: true,
		uploadProperties: {attachmentName: 'a.txt'},
	});
}

function getStatuses(
	uploads: {file: File; status: string}[]
): Record<string, string> {
	return Object.fromEntries(
		uploads.map(({file, status}) => [file.name, status])
	);
}

describe('[HOOK-TICKETWIZARD-USEUPLOADTICKETFILES] useUploadTicketFiles', () => {
	beforeEach(() => {
		Object.values(mocks).forEach((mock) => mock.mockReset());

		stubUploadSuccess();
	});

	it('uploads a file through the three steps of the existing upload flow', async () => {
		const file = createFile('a.txt');

		const {result} = renderHook(() =>
			useUploadTicketFiles({files: [file], ticketId: 'LPD-1'})
		);

		await waitFor(() => expect(result.current.uploadedCount).toBe(1));

		expect(mocks.generateMd5).toHaveBeenCalledWith({
			file,
			ticketId: 'LPD-1',
		});
		expect(mocks.initiateUpload).toHaveBeenCalledWith({
			fileMd5: 'md5-a.txt',
			fileName: 'a.txt',
			fileSize: String(file.size),
			ticketId: 'LPD-1',
		});
		expect(mocks.uploadFile).toHaveBeenCalledWith({
			comment: '',
			file,
			fileMd5: 'md5-a.txt',
			gcsSessionURL: 'https://storage.example.com/session',
			projectKey: 'LPD',
			ticketAttachmentId: 'attachment-1',
			ticketId: 'LPD-1',
		});
		expect(result.current.failedCount).toBe(0);
		expect(result.current.uploading).toBe(false);
		expect(result.current.uploads).toEqual([{file, status: 'uploaded'}]);
	});

	it('gives each file its own state, and uploads at most two files at once', async () => {
		const pending: Deferred[] = [];

		mocks.uploadFile.mockImplementation(
			() =>
				new Promise((resolve) => {
					pending.push({resolve});
				})
		);

		const files = ['a', 'b', 'c', 'd', 'e'].map(createFile);

		const {result} = renderHook(() =>
			useUploadTicketFiles({files, ticketId: 'LPD-1'})
		);

		await waitFor(() => expect(pending).toHaveLength(2));

		expect(getStatuses(result.current.uploads)).toEqual({
			a: 'uploading',
			b: 'uploading',
			c: 'queued',
			d: 'queued',
			e: 'queued',
		});
		expect(result.current.uploading).toBe(true);
		expect(mocks.generateMd5).toHaveBeenCalledTimes(2);

		await act(async () => {
			pending[0].resolve({success: true});
		});

		await waitFor(() => expect(pending).toHaveLength(3));

		expect(getStatuses(result.current.uploads)).toEqual({
			a: 'uploaded',
			b: 'uploading',
			c: 'uploading',
			d: 'queued',
			e: 'queued',
		});

		await act(async () => {
			pending[1].resolve({success: true});
			pending[2].resolve({success: true});
		});

		await waitFor(() => expect(pending).toHaveLength(5));

		await act(async () => {
			pending[3].resolve({success: true});
			pending[4].resolve({success: true});
		});

		await waitFor(() => expect(result.current.uploadedCount).toBe(5));

		expect(result.current.uploading).toBe(false);
		expect(mocks.generateMd5).toHaveBeenCalledTimes(5);
	});

	it.each([
		[
			'the checksum cannot be made',
			() => mocks.generateMd5.mockResolvedValue({success: false}),
		],
		[
			'the checksum is empty',
			() =>
				mocks.generateMd5.mockResolvedValue({hash: '', success: true}),
		],
		[
			'the service does not start the upload',
			() => mocks.initiateUpload.mockResolvedValue({success: false}),
		],
		[
			'the service answers nothing',
			() => mocks.initiateUpload.mockResolvedValue(null),
		],
		[
			'the file cannot be sent',
			() => mocks.uploadFile.mockResolvedValue({success: false}),
		],
		[
			'the upload fails with another error code',
			() =>
				mocks.uploadFile.mockResolvedValue({
					success: false,
					uploadProperties: {errorCode: 'UNEXPECTED_ERROR'},
				}),
		],
		[
			'a step throws',
			() => mocks.uploadFile.mockRejectedValue(new Error('offline')),
		],
	])('marks a file as failed when %s', async (_name, stub) => {
		stub();

		const {result} = renderHook(() =>
			useUploadTicketFiles({
				files: [createFile('a.txt')],
				ticketId: 'LPD-1',
			})
		);

		await waitFor(() => expect(result.current.failedCount).toBe(1));

		expect(result.current.uploadedCount).toBe(0);
		expect(result.current.uploading).toBe(false);
		expect(getStatuses(result.current.uploads)).toEqual({
			'a.txt': 'failed',
		});
	});

	it('keeps uploading the other files after one file fails', async () => {
		mocks.generateMd5.mockImplementation(async ({file}: {file: File}) =>
			file.name === 'b.txt'
				? {success: false}
				: {hash: `md5-${file.name}`, success: true}
		);

		const {result} = renderHook(() =>
			useUploadTicketFiles({
				files: ['a.txt', 'b.txt', 'c.txt'].map(createFile),
				ticketId: 'LPD-1',
			})
		);

		await waitFor(() => expect(result.current.uploading).toBe(false));

		expect(getStatuses(result.current.uploads)).toEqual({
			'a.txt': 'uploaded',
			'b.txt': 'failed',
			'c.txt': 'uploaded',
		});
		expect(result.current.failedCount).toBe(1);
		expect(result.current.uploadedCount).toBe(2);
	});

	it('counts a file that the ticket already has as added', async () => {
		mocks.initiateUpload.mockImplementation(
			async ({fileName}: {fileName: string}) =>
				fileName === 'a.txt'
					? {
							success: false,
							uploadProperties: {
								errorCode: 'ATTACHMENT_ALREADY_EXISTS',
							},
						}
					: {
							success: true,
							uploadProperties: {
								gcsSessionURL: 'https://storage.example.com/s',
								projectKey: 'LPD',
								ticketAttachmentId: 'attachment-2',
							},
						}
		);

		mocks.uploadFile.mockResolvedValue({
			success: false,
			uploadProperties: {errorCode: 'ATTACHMENT_ALREADY_EXISTS'},
		});

		const {result} = renderHook(() =>
			useUploadTicketFiles({
				files: ['a.txt', 'b.txt'].map(createFile),
				ticketId: 'LPD-1',
			})
		);

		await waitFor(() => expect(result.current.uploadedCount).toBe(2));

		expect(mocks.uploadFile).toHaveBeenCalledTimes(1);
		expect(result.current.failedCount).toBe(0);
	});

	it('retries only the files that failed, and never starts a second ticket', async () => {
		let failB = true;

		mocks.generateMd5.mockImplementation(async ({file}: {file: File}) =>
			file.name === 'b.txt' && failB
				? {success: false}
				: {hash: `md5-${file.name}`, success: true}
		);

		const {result} = renderHook(() =>
			useUploadTicketFiles({
				files: ['a.txt', 'b.txt', 'c.txt'].map(createFile),
				ticketId: 'LPD-1',
			})
		);

		await waitFor(() => expect(result.current.failedCount).toBe(1));

		expect(mocks.generateMd5).toHaveBeenCalledTimes(3);

		failB = false;

		act(() => result.current.retry());

		expect(getStatuses(result.current.uploads)['b.txt']).toMatch(
			/queued|uploading/
		);
		expect(result.current.uploading).toBe(true);

		await waitFor(() => expect(result.current.uploadedCount).toBe(3));

		expect(result.current.failedCount).toBe(0);
		expect(mocks.generateMd5).toHaveBeenCalledTimes(4);
		expect(
			mocks.generateMd5.mock.calls.filter(
				([{file}]) => file.name === 'a.txt'
			)
		).toHaveLength(1);
		expect(
			mocks.generateMd5.mock.calls.filter(
				([{file}]) => file.name === 'b.txt'
			)
		).toHaveLength(2);
		expect(mocks.uploadFile).toHaveBeenCalledTimes(3);
	});

	it('does nothing on a retry when no file failed', async () => {
		const {result} = renderHook(() =>
			useUploadTicketFiles({
				files: [createFile('a.txt')],
				ticketId: 'LPD-1',
			})
		);

		await waitFor(() => expect(result.current.uploadedCount).toBe(1));

		act(() => result.current.retry());

		expect(result.current.uploading).toBe(false);
		expect(mocks.generateMd5).toHaveBeenCalledTimes(1);
	});

	it('starts no upload and lists no file without a ticket', async () => {
		const {result} = renderHook(() =>
			useUploadTicketFiles({files: [createFile('a.txt')]})
		);

		expect(result.current).toMatchObject({
			failedCount: 0,
			uploadedCount: 0,
			uploading: false,
			uploads: [],
		});
		expect(mocks.generateMd5).not.toHaveBeenCalled();
	});

	it('has nothing to upload for a ticket with no files', async () => {
		const {result} = renderHook(() =>
			useUploadTicketFiles({files: [], ticketId: 'LPD-1'})
		);

		expect(result.current.uploads).toEqual([]);
		expect(result.current.uploading).toBe(false);
		expect(mocks.generateMd5).not.toHaveBeenCalled();
	});

	it('aborts the running uploads when the page is left, and ignores their result', async () => {
		let finishUpload: (value: unknown) => void = () => {};

		mocks.uploadFile.mockImplementation(
			() =>
				new Promise((resolve) => {
					finishUpload = resolve;
				})
		);

		const {result, unmount} = renderHook(() =>
			useUploadTicketFiles({
				files: [createFile('a.txt')],
				ticketId: 'LPD-1',
			})
		);

		await waitFor(() => expect(mocks.uploadFile).toHaveBeenCalledTimes(1));

		expect(result.current.uploading).toBe(true);

		unmount();

		expect(mocks.abortUpload).toHaveBeenCalled();
		expect(mocks.abortGenerateMd5).toHaveBeenCalled();
		expect(mocks.abortInitiateUpload).toHaveBeenCalled();

		await act(async () => {
			finishUpload({success: false});
		});

		expect(mocks.generateMd5).toHaveBeenCalledTimes(1);
	});
});
