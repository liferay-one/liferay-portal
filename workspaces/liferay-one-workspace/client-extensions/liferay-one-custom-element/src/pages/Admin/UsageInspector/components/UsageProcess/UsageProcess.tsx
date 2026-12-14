/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayLabel from '@clayui/label';
import i18n from '~/i18n';
import InspectorSection from '~/pages/Admin/AccountInspector/AccountInspectorDetail/components/InspectorSection/InspectorSection';
import formatInspectorText from '~/pages/Admin/ProductInspector/utils/formatInspectorText';

import {
	USAGE_PROCESS_STEP_LABELS,
	USAGE_PROCESS_STEP_STATUS_LABELS,
} from '../../utils/usageInspectorUtils';

import type {UsageProcessStep} from '~/types/usageInspection';

type UsageProcessProps = {
	steps: UsageProcessStep[];
};

export default function UsageProcess({steps}: UsageProcessProps) {
	return (
		<InspectorSection defaultExpanded title={i18n.translate('process')}>
			<p className="text-secondary">
				{i18n.translate(
					'each-step-shows-the-values-that-the-generator-uses-and-the-missing-values'
				)}
			</p>

			<ol className="list-unstyled mb-0 usage-process">
				{steps.map(
					({description, facts, findings, key, status}, position) => (
						<li
							className={`usage-process-step usage-process-step-${status}`}
							key={key}
						>
							<div className="align-items-center d-flex mb-2">
								<span className="mr-2 usage-process-step-number">
									{position + 1}
								</span>

								<span className="flex-grow-1 font-weight-semi-bold">
									{i18n.translate(
										USAGE_PROCESS_STEP_LABELS[key]
									)}
								</span>

								<ClayLabel
									displayType={
										status === 'notReached'
											? 'secondary'
											: status
									}
								>
									{i18n.translate(
										USAGE_PROCESS_STEP_STATUS_LABELS[status]
									)}
								</ClayLabel>
							</div>

							<p className="small text-secondary">
								{description}
							</p>

							<dl className="mb-0 small">
								{facts.map(({label, required, values}) => (
									<div className="mb-1" key={label}>
										<dt>{label}</dt>

										<dd className="mb-0 text-break">
											{values.join(', ')}

											{!values.length && required && (
												<span className="font-weight-semi-bold text-danger">
													{i18n.translate('missing')}
												</span>
											)}

											{!values.length && !required && (
												<span className="text-secondary">
													{i18n.translate('none')}
												</span>
											)}
										</dd>
									</div>
								))}
							</dl>

							{Boolean(findings.length) && (
								<ul className="list-unstyled mb-0 mt-2 small">
									{findings.map(
										({
											message,
											messageValues,
											severity,
										}) => (
											<li
												className={`mt-1 text-${severity}`}
												key={message}
											>
												{formatInspectorText(
													message,
													messageValues
												)}
											</li>
										)
									)}
								</ul>
							)}
						</li>
					)
				)}
			</ol>
		</InspectorSection>
	);
}
