/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getTicketContext from './getTicketContext';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';
import type {TicketOffering} from '~/types/ticketWizard';

const DXP: TicketOffering = {
	components: [],
	key: 'self-hosted',
	name: 'Liferay Self-Hosted',
	versionRequired: true,
};

const SAAS: TicketOffering = {
	components: [],
	key: 'saas',
	name: 'Liferay SaaS',
	versionRequired: false,
};

const dxpEnvironment = {
	externalReferenceCode: 'ENV-DXP',
	offering: 'On-Prem',
	productVersion: '2025.Q1.5',
} as ProjectEnvironment;

const saasEnvironment = {
	externalReferenceCode: 'ENV-SAAS',
	offering: 'SaaS',
	productVersion: '2025.Q2.1',
} as ProjectEnvironment;

const source = {
	environmentERC: '',
	environmentType: '' as const,
	environments: [dxpEnvironment],
	offeringKey: '',
	offerings: [DXP, SAAS],
	project: {
		externalReferenceCode: 'PRJCT-1',
		id: 1,
		liferayVersion: '2024.Q1.1',
		name: 'Sample Project',
	},
	version: '',
};

describe('[MOD-TICKETWIZARD-GETTICKETCONTEXT] getTicketContext', () => {
	it('uses the only environment without a question', () => {
		expect(getTicketContext(source)).toEqual({
			complete: true,
			environment: dxpEnvironment,
			environmentType: '',
			installedVersion: '2025.Q1.5',
			knownVersion: '2025.Q1.5',
			needsEnvironment: false,
			needsOffering: false,
			offering: DXP,
			version: '2025.Q1.5',
		});
	});

	it('asks only for the environment when the project has several', () => {
		expect(
			getTicketContext({
				...source,
				environments: [dxpEnvironment, saasEnvironment],
			})
		).toEqual({
			complete: false,
			environment: undefined,
			environmentType: '',
			installedVersion: '2024.Q1.1',
			knownVersion: '',
			needsEnvironment: true,
			needsOffering: false,
			offering: undefined,
			version: '',
		});
	});

	it('takes the offering from the selected environment', () => {
		const context = getTicketContext({
			...source,
			environmentERC: 'ENV-SAAS',
			environments: [dxpEnvironment, saasEnvironment],
			offeringKey: 'self-hosted',
		});

		expect(context.complete).toBe(true);
		expect(context.offering).toEqual(SAAS);
	});

	it.each([
		['Analytics Cloud', 'analytics'],
		['Cloud Native', 'cloud-native'],
		['On-Prem', 'self-hosted'],
		['SaaS', 'saas'],
	])('reads the %s environment as the %s offering', (offering, key) => {
		const offerings = [
			'analytics',
			'cloud-native',
			'saas',
			'self-hosted',
		].map((optionKey) => ({
			components: [],
			key: optionKey,
			name: optionKey,
			versionRequired: false,
		}));

		expect(
			getTicketContext({
				...source,
				environments: [{...dxpEnvironment, offering}],
				offerings,
			})
		).toMatchObject({needsOffering: false, offering: {key}});
	});

	it('gives no version for an offering without versions', () => {
		expect(
			getTicketContext({
				...source,
				environments: [saasEnvironment],
				version: '2025.Q2.1',
			})
		).toMatchObject({knownVersion: '', version: ''});
	});

	it('asks for a version that One does not have', () => {
		const unknownVersionSource = {
			...source,
			environments: [{...dxpEnvironment, productVersion: ''}],
			project: undefined,
		};

		expect(getTicketContext(unknownVersionSource)).toMatchObject({
			complete: false,
			knownVersion: '',
			version: '',
		});
		expect(
			getTicketContext({...unknownVersionSource, version: '2025.Q2.1'})
				.complete
		).toBe(true);
	});

	it('uses the version that the user selects before the known version', () => {
		expect(
			getTicketContext({...source, version: '2025.Q2.1'})
		).toMatchObject({knownVersion: '2025.Q1.5', version: '2025.Q2.1'});
	});

	it.each([
		['the project has no environments', []],
		[
			'support does not accept the offering of the environment',
			[{...dxpEnvironment, offering: 'DSR'}],
		],
		[
			'no offering of support matches the environment',
			[{...dxpEnvironment, offering: 'PaaS'}],
		],
	])('asks for the offering when %s', (_case, environments) => {
		const context = getTicketContext({...source, environments});

		expect(context.complete).toBe(false);
		expect(context.needsOffering).toBe(true);

		expect(
			getTicketContext({
				...source,
				environmentType: 'production',
				environments,
				offeringKey: 'self-hosted',
			})
		).toMatchObject({complete: true, needsOffering: true, offering: DXP});
	});

	it('asks for the type of environment when the project has no environment records', () => {
		const noRecords = {
			...source,
			environments: [],
			offeringKey: 'self-hosted',
		};

		expect(getTicketContext(noRecords)).toMatchObject({
			complete: false,
			environment: undefined,
			environmentType: '',
		});
		expect(
			getTicketContext({
				...noRecords,
				environmentType: 'non-production',
			})
		).toMatchObject({
			complete: true,
			environmentType: 'non-production',
		});
	});

	it('ignores the type of environment when the project has environment records', () => {
		expect(
			getTicketContext({...source, environmentType: 'non-production'})
				.environmentType
		).toBe('');
	});

	it('uses the version of the project when the environment has none', () => {
		const environments = [{...dxpEnvironment, productVersion: ''}];

		expect(getTicketContext({...source, environments})).toMatchObject({
			complete: true,
			version: '2024.Q1.1',
		});
	});
});
