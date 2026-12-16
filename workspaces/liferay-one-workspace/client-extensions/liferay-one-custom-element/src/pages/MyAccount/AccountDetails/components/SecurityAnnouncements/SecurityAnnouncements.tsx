/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {ClaySelect, ClayToggle} from '@clayui/form';
import ClayTable from '@clayui/table';
import {useState} from 'react';
import {DetailedCard} from '~/components/DetailedCard/DetailedCard';
import Loading from '~/components/Loading/Loading';
import {useOneContext} from '~/context/OneContextProvider';
import i18n from '~/i18n';
import useMajorProductVersions from '~/pages/MyAccount/AccountDetails/hooks/useMajorProductVersions';
import useProjectSecurityAnnouncements from '~/pages/MyAccount/AccountDetails/hooks/useProjectSecurityAnnouncements';
import {canEditSecurityAnnouncements} from '~/pages/MyAccount/AccountMembers/accountRoles';
import {Liferay} from '~/services/liferay/liferay';
import Projects from '~/services/spring-boot/Projects';

import type FetcherError from '~/services/fetcher/FetcherError';
import type {
	ProjectSecurityAnnouncements,
	ProjectSecurityAnnouncementsRow,
} from '~/types/projects';

type SecurityAnnouncementsChanges = Partial<
	Omit<ProjectSecurityAnnouncements, 'externalReferenceCode'>
>;

export default function SecurityAnnouncements() {
	const {userAccountModel} = useOneContext();

	const {
		error: majorProductVersionsError,
		isLoading: majorProductVersionsLoading,
		majorProductVersions,
	} = useMajorProductVersions();

	const {
		accountId,
		error: projectsError,
		isLoading: projectsLoading,
		mutate,
		projects,
	} = useProjectSecurityAnnouncements();

	const canEdit = canEditSecurityAnnouncements(accountId, userAccountModel);

	const [saving, setSaving] = useState(false);

	const handleChange = async (
		changes: SecurityAnnouncementsChanges,
		project: ProjectSecurityAnnouncementsRow
	) => {
		setSaving(true);

		try {
			const securityAnnouncements =
				await Projects.patchSecurityAnnouncements(
					project.externalReferenceCode,
					changes
				);

			await mutate(
				(current) =>
					current && {
						...current,
						items: current.items.map((item) =>
							item.externalReferenceCode ===
							project.externalReferenceCode
								? {
										...item,
										r_productVersionToProject_c_productVersionERC:
											securityAnnouncements.productVersionExternalReferenceCode,
										subscribeToSecurityAnnouncements:
											securityAnnouncements.subscribeToSecurityAnnouncements,
									}
								: item
						),
					},
				{revalidate: false}
			);

			Liferay.Util.openToast({
				message: i18n.translate('the-changes-were-saved-successfully'),
				type: 'success',
			});
		}
		catch (error) {
			const info = (error as FetcherError)?.info;

			Liferay.Util.openToast({
				message:
					info?.detail ??
					info?.title ??
					i18n.translate('an-unexpected-error-occurred'),
				type: 'danger',
			});

			await mutate();
		}
		finally {
			setSaving(false);
		}
	};

	const getProductVersionOptions = (
		project: ProjectSecurityAnnouncementsRow
	) => {
		const options = majorProductVersions.map((majorProductVersion) => ({
			label:
				majorProductVersion.productVersion ??
				majorProductVersion.externalReferenceCode,
			value: majorProductVersion.externalReferenceCode,
		}));

		if (
			project.productVersionExternalReferenceCode &&
			!options.some(
				({value}) =>
					value === project.productVersionExternalReferenceCode
			)
		) {
			options.push({
				label: project.productVersionExternalReferenceCode,
				value: project.productVersionExternalReferenceCode,
			});
		}

		return options;
	};

	const renderContent = () => {
		if (majorProductVersionsLoading || projectsLoading) {
			return <Loading className="my-4" size="sm" />;
		}

		if (majorProductVersionsError || projectsError) {
			return (
				<p className="mb-0 mt-3 text-danger">
					{i18n.translate('an-unexpected-error-occurred')}
				</p>
			);
		}

		if (!projects.length) {
			return (
				<p className="mb-0 mt-3">
					{i18n.translate('no-projects-were-found')}
				</p>
			);
		}

		return (
			<ClayTable borderless className="mt-3">
				<ClayTable.Head>
					<ClayTable.Row>
						<ClayTable.Cell headingCell>
							{i18n.translate('project')}
						</ClayTable.Cell>

						<ClayTable.Cell headingCell>
							{i18n.translate('major-version')}
						</ClayTable.Cell>

						<ClayTable.Cell headingCell>
							{i18n.translate('subscribed')}
						</ClayTable.Cell>
					</ClayTable.Row>
				</ClayTable.Head>

				<ClayTable.Body>
					{projects.map((project) => (
						<ClayTable.Row key={project.externalReferenceCode}>
							<ClayTable.Cell>{project.name}</ClayTable.Cell>

							<ClayTable.Cell>
								<ClaySelect
									aria-label={`${i18n.translate('major-version')} ${project.name}`}
									disabled={!canEdit || saving}
									onChange={(event) =>
										handleChange(
											{
												productVersionExternalReferenceCode:
													event.target.value,
												...(!event.target.value && {
													subscribeToSecurityAnnouncements:
														false,
												}),
											},
											project
										)
									}
									sizing="sm"
									value={
										project.productVersionExternalReferenceCode
									}
								>
									<ClaySelect.Option
										label={i18n.translate(
											'select-a-major-version'
										)}
										value=""
									/>

									{getProductVersionOptions(project).map(
										({label, value}) => (
											<ClaySelect.Option
												key={value}
												label={label}
												value={value}
											/>
										)
									)}
								</ClaySelect>
							</ClayTable.Cell>

							<ClayTable.Cell>
								<ClayToggle
									aria-label={`${i18n.translate('subscribed')} ${project.name}`}
									disabled={
										!canEdit ||
										saving ||
										!project.productVersionExternalReferenceCode
									}
									onToggle={(value) =>
										handleChange(
											{
												subscribeToSecurityAnnouncements:
													value,
											},
											project
										)
									}
									toggled={
										project.subscribeToSecurityAnnouncements
									}
								/>
							</ClayTable.Cell>
						</ClayTable.Row>
					))}
				</ClayTable.Body>
			</ClayTable>
		);
	};

	return (
		<DetailedCard
			cardIconAltText={i18n.translate('security-announcements')}
			cardTitle={i18n.translate('security-announcements')}
			clayIcon="lock"
		>
			<p className="mb-0 mt-3 text-secondary">
				{i18n.translate('security-announcements-description')}
			</p>

			{renderContent()}
		</DetailedCard>
	);
}
