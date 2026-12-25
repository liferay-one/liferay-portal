/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';
import type {UserProject} from '~/pages/MyAccount/Projects/types';
import type {EnvironmentType, TicketOffering} from '~/types/ticketWizard';

export type TicketContext = {
	complete: boolean;
	environment?: ProjectEnvironment;
	environmentType: EnvironmentType | '';
	installedVersion: string;
	knownVersion: string;
	needsEnvironment: boolean;
	needsOffering: boolean;
	offering?: TicketOffering;
	version: string;
};

type TicketContextSource = {
	environmentERC: string;
	environmentType: EnvironmentType | '';
	environments: ProjectEnvironment[];
	offeringKey: string;
	offerings: TicketOffering[];
	project?: UserProject;
	version: string;
};

const TICKET_OFFERING_KEYS: Record<string, string> = {
	'Analytics Cloud': 'analytics',
	'Cloud Native': 'cloud-native',
	'On-Prem': 'self-hosted',
	'SaaS': 'saas',
};

export default function getTicketContext({
	environmentERC,
	environmentType,
	environments,
	offeringKey,
	offerings,
	project,
	version,
}: TicketContextSource): TicketContext {
	const needsEnvironment = environments.length > 1;

	const environment = needsEnvironment
		? environments.find(
				({externalReferenceCode}) =>
					externalReferenceCode === environmentERC
			)
		: environments[0];

	const environmentOfferingKey = environment
		? TICKET_OFFERING_KEYS[environment.offering] ?? environment.offering
		: '';

	const environmentOffering = offerings.find(
		({key}) => key === environmentOfferingKey
	);

	const environmentPending = needsEnvironment && !environment;

	const pickedType = environments.length ? '' : environmentType;

	const needsOffering = !environmentOffering && !environmentPending;

	const offering = needsOffering
		? offerings.find(({key}) => key === offeringKey)
		: environmentOffering;

	const installedVersion =
		environment?.productVersion || project?.liferayVersion || '';

	const knownVersion = offering?.versionRequired ? installedVersion : '';

	const ticketVersion = offering?.versionRequired
		? version || knownVersion
		: '';

	return {
		complete:
			Boolean(environments.length || pickedType) &&
			Boolean(offering) &&
			(!offering?.versionRequired || Boolean(ticketVersion)),
		environment,
		environmentType: pickedType,
		installedVersion,
		knownVersion,
		needsEnvironment,
		needsOffering,
		offering,
		version: ticketVersion,
	};
}
