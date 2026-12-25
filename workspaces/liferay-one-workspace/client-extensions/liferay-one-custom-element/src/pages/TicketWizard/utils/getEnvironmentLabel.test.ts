/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import getEnvironmentLabel, {getEnvironmentName} from './getEnvironmentLabel';

import type {ProjectEnvironment} from '~/hooks/useProjectEnvironments';

const environment = {
	externalReferenceCode: 'ENV-1',
	hostName: 'sample.example.com',
	name: 'Sample',
	offering: 'PaaS',
	type: 'non-production',
} as ProjectEnvironment;

describe('[MOD-TICKETWIZARD-GETENVIRONMENTLABEL] getEnvironmentLabel', () => {
	it('shows the name, the offering, and the translated type', () => {
		expect(getEnvironmentLabel(environment)).toBe(
			'Sample (PaaS, Non-Production)'
		);
	});

	it('uses the host name, then the external reference code, without a name', () => {
		expect(getEnvironmentLabel({...environment, name: ''})).toBe(
			'sample.example.com (PaaS, Non-Production)'
		);
		expect(
			getEnvironmentLabel({...environment, hostName: '', name: ''})
		).toBe('ENV-1 (PaaS, Non-Production)');
	});

	it('gives the name alone for a chip', () => {
		expect(getEnvironmentName(environment)).toBe('Sample');
	});

	it('shows only the name without an offering and a type', () => {
		expect(
			getEnvironmentLabel({...environment, offering: '', type: ''})
		).toBe('Sample');
	});
});
