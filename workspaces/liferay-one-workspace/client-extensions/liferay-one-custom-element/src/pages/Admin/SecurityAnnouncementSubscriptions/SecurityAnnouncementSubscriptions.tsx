/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import ClayButton from '@clayui/button';
import ClayIcon from '@clayui/icon';
import EmptyState from '~/components/EmptyState/EmptyState';
import Loading from '~/components/Loading/Loading';
import Page from '~/components/Page/Page';
import Table from '~/components/Table/Table';
import i18n from '~/i18n';
import {exportToCSV} from '~/utils/exportToCSV';

import useSecurityAnnouncementSubscriptions from './hooks/useSecurityAnnouncementSubscriptions';

function renderEmailAddresses(emailAddresses: unknown) {
	if (!(emailAddresses as string[]).length) {
		return <span className="text-secondary">-</span>;
	}

	return (
		<ul className="list-unstyled mb-0">
			{(emailAddresses as string[]).map((emailAddress) => (
				<li key={emailAddress}>{emailAddress}</li>
			))}
		</ul>
	);
}

export default function SecurityAnnouncementSubscriptions() {
	const {error, loading, subscriptions} =
		useSecurityAnnouncementSubscriptions();

	function handleExport() {
		exportToCSV(
			`security-announcement-subscriptions.${new Date().toISOString().slice(0, 10)}.csv`,
			[
				i18n.translate('account'),
				i18n.translate('account-external-reference-code'),
				i18n.translate('project'),
				i18n.translate('project-external-reference-code'),
				i18n.translate('major-version'),
				i18n.translate('contacts'),
			],
			subscriptions.map((subscription) => [
				subscription.accountName,
				subscription.accountExternalReferenceCode,
				subscription.name,
				subscription.externalReferenceCode,
				subscription.majorVersion,
				subscription.contactEmailAddresses.join('; '),
			])
		);
	}

	function renderContent() {
		if (loading) {
			return <Loading />;
		}

		if (error) {
			return (
				<ClayAlert displayType="danger">
					{i18n.translate(
						'unable-to-load-the-security-announcement-subscriptions'
					)}
				</ClayAlert>
			);
		}

		if (!subscriptions.length) {
			return (
				<EmptyState
					className="mt-5"
					description={i18n.translate(
						'no-project-is-subscribed-to-the-security-announcements'
					)}
					title={i18n.translate('no-subscriptions')}
				/>
			);
		}

		return (
			<Table
				columns={[
					{key: 'accountName', title: i18n.translate('account')},
					{key: 'name', title: i18n.translate('project')},
					{
						key: 'majorVersion',
						title: i18n.translate('major-version'),
					},
					{
						key: 'contactEmailAddresses',
						render: renderEmailAddresses,
						title: i18n.translate('contacts'),
					},
				]}
				hasHover={false}
				rows={subscriptions}
			/>
		);
	}

	return (
		<Page
			description={i18n.translate(
				'export-the-projects-subscribed-to-the-security-announcements-and-give-the-file-to-support-to-send-an-announcement'
			)}
			rightButton={
				<ClayButton
					className="flex-shrink-0 text-nowrap"
					disabled={loading || !!error || !subscriptions.length}
					displayType="secondary"
					onClick={handleExport}
				>
					<ClayIcon className="mr-2" symbol="download" />

					{i18n.translate('export-csv')}
				</ClayButton>
			}
			title={i18n.translate('security-announcement-subscriptions')}
		>
			{renderContent()}
		</Page>
	);
}
