/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import {useState} from 'react';
import {sub, translate} from '~/i18n';

import type {
	TicketWizardStep,
	TicketWizardStepStatus,
} from '~/pages/TicketWizard/utils/ticketWizardStateUtils';

type TicketWizardStepsProps = {
	canOpenStep: (step: TicketWizardStep) => boolean;
	finished?: boolean;
	getStepStatus: (step: TicketWizardStep) => TicketWizardStepStatus;
	onOpenStep: (step: TicketWizardStep) => void;
	steps: TicketWizardStep[];
};

export default function TicketWizardSteps({
	canOpenStep,
	finished = false,
	getStepStatus,
	onOpenStep,
	steps,
}: TicketWizardStepsProps) {
	const [initialSteps] = useState(steps);

	return (
		<nav aria-label={translate('progress')}>
			<ol className="ticket-wizard-progress">
				{steps.map((step, index) => {
					const status = getStepStatus(step);

					const current = status === 'current';
					const skipped = status === 'skipped';

					const complete =
						status === 'complete' || (current && finished);

					const enabled = !current && canOpenStep(step);

					const label = sub('step-x-x', [
						String(index + 1),
						translate(step),
					]);

					const statusLabel =
						(complete && translate('completed')) ||
						(skipped && translate('skipped'));

					const visualStatus =
						(current && 'current') ||
						(complete && 'complete') ||
						(skipped && 'skipped') ||
						'upcoming';

					return (
						<li
							data-arriving={
								!initialSteps.includes(step) || undefined
							}
							key={step}
						>
							<button
								aria-current={current ? 'step' : undefined}
								aria-label={
									statusLabel
										? `${label}. ${statusLabel}`
										: label
								}
								className="ticket-wizard-progress-node"
								data-status={visualStatus}
								disabled={!enabled}
								onClick={() => onOpenStep(step)}
								type="button"
							>
								<span
									aria-hidden="true"
									className="ticket-wizard-progress-marker"
								>
									{visualStatus === 'complete' && (
										<ClayIcon symbol="check" />
									)}
								</span>

								{translate(step)}
							</button>
						</li>
					);
				})}
			</ol>
		</nav>
	);
}
