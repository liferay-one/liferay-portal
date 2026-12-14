/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayButton from '@clayui/button';
import {useModal} from '@clayui/modal';
import Modal from '~/components/Modal/Modal';
import i18n from '~/i18n';

type GenerateOverageOrdersModalProps = {
	onCancel: () => void;
	onConfirm: () => void;
	saving: boolean;
	visible: boolean;
};

export default function GenerateOverageOrdersModal({
	onCancel,
	onConfirm,
	saving,
	visible,
}: GenerateOverageOrdersModalProps) {
	const {observer, onClose} = useModal({onClose: onCancel});

	return (
		<Modal
			last={
				<ClayButton.Group spaced>
					<ClayButton
						disabled={saving}
						displayType="secondary"
						onClick={onClose}
					>
						{i18n.translate('cancel')}
					</ClayButton>

					<ClayButton disabled={saving} onClick={onConfirm}>
						{i18n.translate('generate-overage-orders')}
					</ClayButton>
				</ClayButton.Group>
			}
			observer={observer}
			status="warning"
			title={i18n.translate('generate-overage-orders')}
			visible={visible}
		>
			<p>
				{i18n.translate(
					'this-action-creates-the-overage-orders-for-all-the-eligible-usage-reports-not-only-the-ones-on-this-page'
				)}
			</p>

			<p className="mb-0">
				{i18n.translate(
					'you-cannot-recalculate-the-overage-of-a-usage-report-after-it-has-an-order'
				)}
			</p>
		</Modal>
	);
}
