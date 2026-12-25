/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useCallback, useRef} from 'react';
import useGCSUploadFile from '~/hooks/useGCSUploadFile';
import useGenerateFileMd5 from '~/hooks/useGenerateFileMd5';
import useTicketAttachmentsInitiateUpload from '~/hooks/useTicketAttachmentsInitiateUpload';

export type UploadResult = 'failed' | 'uploaded';

const ATTACHMENT_ALREADY_EXISTS = 'ATTACHMENT_ALREADY_EXISTS';

export default function useUploadSlot() {
	const {abortGenerateMd5, generateMd5} = useGenerateFileMd5();

	const {abort: abortInitiateUpload, initiateUpload} =
		useTicketAttachmentsInitiateUpload();

	const {abortUpload, uploadFile} = useGCSUploadFile();

	const latestRef = useRef({
		abortGenerateMd5,
		abortInitiateUpload,
		abortUpload,
		generateMd5,
		initiateUpload,
		uploadFile,
	});

	latestRef.current = {
		abortGenerateMd5,
		abortInitiateUpload,
		abortUpload,
		generateMd5,
		initiateUpload,
		uploadFile,
	};

	const abort = useCallback(() => {
		latestRef.current.abortUpload();
		latestRef.current.abortGenerateMd5();
		latestRef.current.abortInitiateUpload();
	}, []);

	const upload = useCallback(
		async (file: File, ticketId: string): Promise<UploadResult> => {
			const {generateMd5, initiateUpload, uploadFile} = latestRef.current;

			try {
				const {hash, success} = await generateMd5({file, ticketId});

				if (!success || !hash) {
					return 'failed';
				}

				const initiation = await initiateUpload({
					fileMd5: hash,
					fileName: file.name,
					fileSize: String(file.size),
					ticketId,
				});

				if (
					initiation?.uploadProperties?.errorCode ===
					ATTACHMENT_ALREADY_EXISTS
				) {
					return 'uploaded';
				}

				if (!initiation?.success) {
					return 'failed';
				}

				const {
					gcsSessionURL = '',
					projectKey = '',
					ticketAttachmentId = '',
				} = initiation.uploadProperties ?? {};

				const result = await uploadFile({
					comment: '',
					file,
					fileMd5: hash,
					gcsSessionURL,
					projectKey,
					ticketAttachmentId,
					ticketId,
				});

				return result.success ||
					result.uploadProperties?.errorCode ===
						ATTACHMENT_ALREADY_EXISTS
					? 'uploaded'
					: 'failed';
			}
			catch {
				return 'failed';
			}
		},
		[]
	);

	return {abort, upload};
}
