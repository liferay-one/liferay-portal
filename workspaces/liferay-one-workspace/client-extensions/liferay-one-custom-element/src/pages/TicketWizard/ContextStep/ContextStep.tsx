/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useState} from 'react';
import Button from '~/components/Button/Button';
import {translate} from '~/i18n';
import ContextChips from '~/pages/TicketWizard/components/ContextChips/ContextChips';
import ProjectRefusalMessage from '~/pages/TicketWizard/components/ProjectRefusalMessage/ProjectRefusalMessage';
import TicketField from '~/pages/TicketWizard/components/TicketField/TicketField';
import VersionField from '~/pages/TicketWizard/components/VersionField/VersionField';
import getEnvironmentLabel from '~/pages/TicketWizard/utils/getEnvironmentLabel';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';
import type {UserProject} from '~/pages/MyAccount/Projects/types';
import type {TicketContext} from '~/pages/TicketWizard/utils/getTicketContext';
import type {EnvironmentType, TicketOffering} from '~/types/ticketWizard';

const ENVIRONMENT_TYPES: EnvironmentType[] = ['production', 'non-production'];

const PROJECT_FIELD_ID = 'ticket-wizard-project';

const VERSION_FIELD_ID = 'ticket-wizard-version';

type ContextStepProps = {
	accountName: string;
	checkingProject?: boolean;
	contact: string;
	context: TicketContext;
	environments: ProjectEnvironment[];
	offerings: TicketOffering[];
	onCancel?: () => void;
	onChangeEnvironment: (environmentERC: string) => void;
	onChangeEnvironmentType: (environmentType: EnvironmentType) => void;
	onChangeOffering: (offeringKey: string) => void;
	onChangeVersion: (version: string) => void;
	onContinue: () => void;
	onSelectProject: (projectERC: string) => void;
	projectERC: string;
	projectName: string;
	projectRefusalCode?: string;
	projects: UserProject[];
	supportRegion: string;
};

export default function ContextStep({
	accountName,
	checkingProject = false,
	contact,
	context,
	environments,
	offerings,
	onCancel,
	onChangeEnvironment,
	onChangeEnvironmentType,
	onChangeOffering,
	onChangeVersion,
	onContinue,
	onSelectProject,
	projectERC,
	projectName,
	projectRefusalCode,
	projects,
	supportRegion,
}: ContextStepProps) {
	const [changingVersion, setChangingVersion] = useState(false);

	const {
		complete,
		environment,
		installedVersion,
		knownVersion,
		needsOffering,
		offering,
		version,
	} = context;

	const showKnownVersion =
		Boolean(knownVersion) && knownVersion === version && !changingVersion;

	return (
		<section
			aria-labelledby="ticket-wizard-context-title"
			className="ticket-wizard-card"
		>
			<h2
				className="ticket-wizard-card-title"
				data-step-heading
				id="ticket-wizard-context-title"
				tabIndex={-1}
			>
				{translate('your-support-context')}
			</h2>

			<p className="lo-section-subtitle ticket-wizard-card-intro">
				{onCancel
					? translate('update-the-details-for-this-request')
					: translate(
							'these-details-come-from-your-one-liferay-account-please-make-sure-they-match-the-project-this-request-is-about'
						)}
			</p>

			<ContextChips
				accountName={accountName}
				context={context}
				projectName={projectName}
				supportRegion={supportRegion}
			/>

			<div className="ticket-wizard-grid">
				<TicketField
					id="ticket-wizard-account"
					label={translate('account')}
					readOnly
					value={accountName}
				/>

				<TicketField
					errorMessage={
						projectRefusalCode && (
							<span role="alert">
								<ProjectRefusalMessage
									code={projectRefusalCode}
								/>
							</span>
						)
					}
					id={PROJECT_FIELD_ID}
					label={translate('project')}
					onChange={onSelectProject}
					options={projects.map(({externalReferenceCode, name}) => ({
						key: externalReferenceCode,
						name,
					}))}
					value={projectERC}
				/>

				{environments.length ? (
					<TicketField
						id="ticket-wizard-environment"
						label={translate('environment')}
						onChange={onChangeEnvironment}
						options={environments.map((projectEnvironment) => ({
							key: projectEnvironment.externalReferenceCode,
							name: getEnvironmentLabel(projectEnvironment),
						}))}
						value={environment?.externalReferenceCode ?? ''}
					/>
				) : (
					<TicketField
						id="ticket-wizard-environment"
						label={translate('environment')}
						onChange={(value) =>
							onChangeEnvironmentType(value as EnvironmentType)
						}
						options={ENVIRONMENT_TYPES.map((environmentType) => ({
							key: environmentType,
							name: translate(environmentType),
						}))}
						value={context.environmentType}
					/>
				)}

				{needsOffering ? (
					<TicketField
						id="ticket-wizard-offering"
						label={translate('offering')}
						onChange={onChangeOffering}
						options={offerings}
						value={offering?.key ?? ''}
					/>
				) : (
					<TicketField
						id="ticket-wizard-offering"
						label={translate('offering')}
						readOnly
						value={offering?.name ?? ''}
					/>
				)}

				{offering?.versionRequired ? (
					showKnownVersion ? (
						<TicketField
							helpText={
								<>
									{translate('from-your-one-liferay-account')}

									<Button
										aria-label={`${translate('change')}: ${translate('liferay-version')}`}
										className="ticket-wizard-inline-button"
										displayType="link"
										onClick={() => setChangingVersion(true)}
										size="sm"
									>
										{translate('change')}
									</Button>
								</>
							}
							id={VERSION_FIELD_ID}
							label={translate('liferay-version')}
							readOnly
							value={version}
						/>
					) : (
						<VersionField
							helpText={
								version
									? undefined
									: translate(
											'we-do-not-know-your-version-yet-add-it-so-that-we-find-the-correct-answer'
										)
							}
							id={VERSION_FIELD_ID}
							onChange={onChangeVersion}
							value={version}
						/>
					)
				) : (
					<TicketField
						id={VERSION_FIELD_ID}
						label={translate('liferay-version')}
						readOnly
						value={offering ? installedVersion : ''}
					/>
				)}
			</div>

			{contact && (
				<p className="ticket-wizard-contact">
					<span className="ticket-wizard-contact-label">
						{translate('contact')}
					</span>

					{contact}
				</p>
			)}

			<div className="ticket-wizard-actions">
				{onCancel && (
					<Button
						className="ticket-wizard-back"
						displayType="link"
						onClick={onCancel}
					>
						{translate('cancel')}
					</Button>
				)}

				<Button
					aria-busy={checkingProject}
					aria-describedby={
						(projectRefusalCode && `${PROJECT_FIELD_ID}-error`) ||
						(complete ? undefined : 'ticket-wizard-context-missing')
					}
					disabled={
						!complete ||
						checkingProject ||
						Boolean(projectRefusalCode)
					}
					isLoading={checkingProject}
					onClick={onContinue}
				>
					{translate(onCancel ? 'save-changes' : 'next')}
				</Button>

				{!complete && !projectRefusalCode && (
					<small
						className="form-text"
						id="ticket-wizard-context-missing"
					>
						{translate(
							'complete-the-information-above-to-continue'
						)}
					</small>
				)}
			</div>
		</section>
	);
}
