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
import {useDataQuery} from '~/hooks/useDataQuery';
import i18n from '~/i18n';
import {securityReportSubscriptionsQuery} from '~/services/queries/securityReportSubscriptionsQuery';
import {formatDate} from '~/utils/dateUtils';
import {exportToCSV} from '~/utils/exportToCSV';

function renderDate(dateCreated: unknown) {
	return formatDate(dateCreated as string);
}

function renderList(values: unknown) {
	if (!(values as string[]).length) {
		return <span className="text-secondary">-</span>;
	}

	return (values as string[]).join(', ');
}

export default function SecurityReportSubscriptions() {
	const {
		data: securityReportSubscriptions = [],
		error,
		isLoading: loading,
	} = useDataQuery(securityReportSubscriptionsQuery, {
		revalidateOnFocus: false,
	});

	function handleExport() {
		exportToCSV(
			`security-report-subscriptions.${new Date().toISOString().slice(0, 10)}.csv`,
			[
				i18n.translate('name'),
				i18n.translate('email-address'),
				i18n.translate('accounts'),
				i18n.translate('versions'),
				i18n.translate('date-created'),
			],
			securityReportSubscriptions.map((securityReportSubscription) => [
				securityReportSubscription.name,
				securityReportSubscription.emailAddress,
				securityReportSubscription.accountNames.join('; '),
				securityReportSubscription.productVersions.join('; '),
				formatDate(securityReportSubscription.dateCreated),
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
						'unable-to-load-the-security-report-subscriptions'
					)}
				</ClayAlert>
			);
		}

		if (!securityReportSubscriptions.length) {
			return (
				<EmptyState
					className="mt-5"
					description={i18n.translate(
						'no-one-is-subscribed-to-the-security-reports'
					)}
					title={i18n.translate('no-subscriptions')}
				/>
			);
		}

		return (
			<Table
				columns={[
					{key: 'name', title: i18n.translate('name')},
					{
						key: 'emailAddress',
						title: i18n.translate('email-address'),
					},
					{
						key: 'accountNames',
						render: renderList,
						title: i18n.translate('accounts'),
					},
					{
						key: 'productVersions',
						render: renderList,
						title: i18n.translate('versions'),
					},
					{
						key: 'dateCreated',
						render: renderDate,
						title: i18n.translate('date-created'),
					},
				]}
				hasHover={false}
				rows={securityReportSubscriptions}
			/>
		);
	}

	return (
		<Page
			description={i18n.translate(
				'export-the-users-subscribed-to-the-security-reports-and-give-the-file-to-support-to-send-a-report'
			)}
			rightButton={
				<ClayButton
					className="flex-shrink-0 text-nowrap"
					disabled={
						loading ||
						!!error ||
						!securityReportSubscriptions.length
					}
					displayType="secondary"
					onClick={handleExport}
				>
					<ClayIcon className="mr-2" symbol="download" />

					{i18n.translate('export-csv')}
				</ClayButton>
			}
			title={i18n.translate('security-report-subscriptions')}
		>
			{renderContent()}
		</Page>
	);
}
