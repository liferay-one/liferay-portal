/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {ClayCheckbox} from '@clayui/form';
import {translate} from '~/i18n';

type PersonalDataConfirmationProps = {
	checked: boolean;
	onChange: (checked: boolean) => void;
};

export default function PersonalDataConfirmation({
	checked,
	onChange,
}: PersonalDataConfirmationProps) {
	return (
		<div className="ticket-wizard-confirmation">
			<ClayCheckbox
				checked={checked}
				label={translate(
					'please-check-this-box-if-the-file-you-upload-does-not-contain-any-personal-data-and-therefore-can-be-uploaded-to-and-accessed-from-any-liferay-support-location-globally'
				)}
				onChange={(event) => onChange(event.target.checked)}
			/>
		</div>
	);
}
