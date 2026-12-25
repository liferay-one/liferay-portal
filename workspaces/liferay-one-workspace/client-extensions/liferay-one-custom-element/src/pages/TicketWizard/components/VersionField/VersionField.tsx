/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import Loading from '~/components/Loading/Loading';
import {translate} from '~/i18n';
import useGetLiferayVersions from '~/pages/BusinessEvents/hooks/useGetLiferayVersions';
import TicketField from '~/pages/TicketWizard/components/TicketField/TicketField';

import type {ReactNode} from 'react';

type VersionFieldProps = {
	helpText?: ReactNode;
	id: string;
	onChange: (version: string) => void;
	value: string;
};

export default function VersionField({
	value,
	...otherProps
}: VersionFieldProps) {
	const {loading, productVersions} = useGetLiferayVersions();

	const label = translate('liferay-version');

	if (loading) {
		return <Loading.Inline>{label}</Loading.Inline>;
	}

	const versions = productVersions.map((productVersion) =>
		String(productVersion.label)
	);

	if (value && versions.length && !versions.includes(value)) {
		versions.unshift(value);
	}

	return (
		<TicketField
			{...otherProps}
			label={label}
			options={
				versions.length
					? versions.map((version) => ({key: version, name: version}))
					: undefined
			}
			value={value}
		/>
	);
}
