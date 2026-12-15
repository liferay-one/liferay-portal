/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import i18n from '~/i18n';

type ReloadErrorAlertProps = {
	errorDetail?: string;
	visible?: boolean;
};

export default function ReloadErrorAlert({
	errorDetail,
	visible,
}: ReloadErrorAlertProps) {
	if (!visible) {
		return null;
	}

	return (
		<ClayAlert
			displayType="danger"
			title={i18n.translate('unable-to-load-the-new-data')}
		>
			{errorDetail ?? i18n.translate('an-unexpected-error-occurred')}
		</ClayAlert>
	);
}
