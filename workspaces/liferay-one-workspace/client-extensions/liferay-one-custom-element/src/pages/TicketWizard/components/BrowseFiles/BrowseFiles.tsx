/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useRef} from 'react';
import Button from '~/components/Button/Button';
import {translate} from '~/i18n';

type BrowseFilesProps = {
	label: string;
	onAddFiles: (files: File[]) => void;
};

export default function BrowseFiles({label, onAddFiles}: BrowseFilesProps) {
	const inputRef = useRef<HTMLInputElement>(null);

	return (
		<>
			<Button
				displayType="secondary"
				onClick={() => inputRef.current?.click()}
				size="sm"
			>
				{translate('select-files')}
			</Button>

			<input
				aria-label={label}
				hidden
				multiple
				onChange={(event) => {
					onAddFiles([...(event.target.files ?? [])]);

					event.target.value = '';
				}}
				ref={inputRef}
				type="file"
			/>
		</>
	);
}
