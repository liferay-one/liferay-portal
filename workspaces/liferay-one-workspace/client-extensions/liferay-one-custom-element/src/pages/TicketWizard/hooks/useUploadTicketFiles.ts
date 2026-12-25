/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useCallback, useEffect, useRef, useState} from 'react';
import useUploadSlot from '~/pages/TicketWizard/hooks/useUploadSlot';

import type {UploadResult} from '~/pages/TicketWizard/hooks/useUploadSlot';

export type TicketFileUpload = {
	file: File;
	status: TicketFileUploadStatus;
};

export type TicketFileUploadStatus =
	| 'failed'
	| 'queued'
	| 'uploaded'
	| 'uploading';

type UseUploadTicketFilesOptions = {
	files: File[];
	ticketId?: string;
};

export default function useUploadTicketFiles({
	files,
	ticketId,
}: UseUploadTicketFilesOptions) {
	const firstSlot = useUploadSlot();

	const secondSlot = useUploadSlot();

	const slotsRef = useRef([firstSlot, secondSlot]);

	slotsRef.current = [firstSlot, secondSlot];

	const busyRef = useRef([false, false]);

	const unmountedRef = useRef(false);

	const uploadsRef = useRef<TicketFileUpload[]>([]);

	const [uploads, setUploads] = useState<TicketFileUpload[]>(() => {
		uploadsRef.current = files.map(
			(file): TicketFileUpload => ({file, status: 'queued'})
		);

		return uploadsRef.current;
	});

	const publish = useCallback(() => {
		if (!unmountedRef.current) {
			setUploads([...uploadsRef.current]);
		}
	}, []);

	useEffect(() => {
		unmountedRef.current = false;

		return () => {
			unmountedRef.current = true;

			slotsRef.current.forEach(({abort}) => abort());
		};
	}, []);

	useEffect(() => {
		if (!ticketId) {
			return;
		}

		const finishUpload = async (
			upload: (file: File, ticketId: string) => Promise<UploadResult>,
			file: File,
			slotIndex: number,
			uploadIndex: number
		) => {
			const status = await upload(file, ticketId);

			busyRef.current[slotIndex] = false;

			uploadsRef.current[uploadIndex] = {file, status};

			publish();
		};

		slotsRef.current.forEach(({upload}, slotIndex) => {
			if (busyRef.current[slotIndex]) {
				return;
			}

			const uploadIndex = uploadsRef.current.findIndex(
				({status}) => status === 'queued'
			);

			if (uploadIndex === -1) {
				return;
			}

			const {file} = uploadsRef.current[uploadIndex];

			busyRef.current[slotIndex] = true;

			uploadsRef.current[uploadIndex] = {file, status: 'uploading'};

			publish();

			finishUpload(upload, file, slotIndex, uploadIndex);
		});
	}, [publish, ticketId, uploads]);

	const retry = useCallback(() => {
		uploadsRef.current = uploadsRef.current.map(
			(upload): TicketFileUpload =>
				upload.status === 'failed'
					? {...upload, status: 'queued'}
					: upload
		);

		publish();
	}, [publish]);

	const visibleUploads = ticketId ? uploads : [];

	return {
		failedCount: visibleUploads.filter(({status}) => status === 'failed')
			.length,
		retry,
		uploadedCount: visibleUploads.filter(
			({status}) => status === 'uploaded'
		).length,
		uploading: visibleUploads.some(
			({status}) => status === 'queued' || status === 'uploading'
		),
		uploads: visibleUploads,
	};
}
