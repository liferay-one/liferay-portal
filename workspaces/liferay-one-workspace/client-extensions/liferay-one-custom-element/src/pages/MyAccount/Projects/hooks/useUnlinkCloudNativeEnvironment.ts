/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useConfirmationModal} from '~/hooks/useConfirmationModal';
import {translate} from '~/i18n';
import {Liferay} from '~/services/liferay/liferay';
import Cloud from '~/services/spring-boot/Cloud';

export function useUnlinkCloudNativeEnvironment(
	onUnlink: () => Promise<unknown>,
	projectExternalReferenceCode: string
) {
	const {openModal} = useConfirmationModal();

	return (environmentExternalReferenceCode: string) =>
		openModal({
			body: translate('unlink-cloud-native-environment-confirmation'),
			header: translate('unlink-cloud-native-environment'),
			onConfirm: async () => {
				try {
					await Cloud.patchProjectsEnvironmentsActive(
						false,
						environmentExternalReferenceCode,
						projectExternalReferenceCode
					);
				}
				catch (error) {
					Liferay.Util.openToast({
						message: translate('an-unexpected-error-occurred'),
						type: 'danger',
					});

					return;
				}

				Liferay.Util.openToast({
					message: translate('the-environment-was-unlinked'),
					type: 'success',
				});

				try {
					await onUnlink();
				}
				catch (error) {
					Liferay.Util.openToast({
						message: translate('an-unexpected-error-occurred'),
						type: 'danger',
					});
				}
			},
			status: 'danger',
		});
}

export default useUnlinkCloudNativeEnvironment;
