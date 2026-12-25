/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import ClayLabel from '@clayui/label';
import {translate} from '~/i18n';

import type {Word} from '~/i18n';

const TIPS: Word[] = [
	'say-what-you-saw-not-what-you-think-caused-it',
	'say-what-you-expected-to-happen-instead',
	'say-when-it-started-and-what-changed-an-upgrade-a-deployment-a-setting',
	'paste-the-exact-error-message-or-log-lines-do-not-paraphrase-them',
	'say-who-is-affected-and-how-badly-one-user-a-team-all-of-production',
];

export default function WritingTips({open}: {open: boolean}) {
	return (
		<details className="ticket-wizard-help" open={open}>
			<summary>{translate('how-to-describe-your-problem')}</summary>

			<ul className="card-bullet-list ticket-wizard-tips">
				{TIPS.map((tip) => (
					<li className="card-bullet-item" key={tip}>
						<span className="card-bullet-icon">
							<ClayIcon symbol="check" />
						</span>

						<span>{translate(tip)}</span>
					</li>
				))}
			</ul>

			<div className="ticket-wizard-examples">
				<div>
					<ClayLabel displayType="warning">
						{translate('weak')}
					</ClayLabel>

					<p>{translate('the-site-is-slow')}</p>
				</div>

				<div>
					<ClayLabel displayType="success">
						{translate('better')}
					</ClayLabel>

					<p>
						{translate(
							'since-the-upgrade-on-nov-28-the-home-page-takes-about-12-seconds-on-production-eu-for-all-users-the-log-shows-no-errors-and-nothing-else-changed'
						)}
					</p>
				</div>
			</div>
		</details>
	);
}
