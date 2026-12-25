/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import useDebounce from '~/hooks/useDebounce';
import {translate} from '~/i18n';
import getWritingHints from '~/pages/TicketWizard/utils/getWritingHints';

const HINT_DELAY = 800;

export default function WritingHints({description}: {description: string}) {
	const hints = getWritingHints(useDebounce(description, HINT_DELAY));

	return (
		<div aria-live="polite" className="ticket-wizard-hints">
			{!!hints.length && (
				<>
					<p>{translate('tips-to-make-this-clearer')}</p>

					<ul>
						{hints.map((hint) => (
							<li key={hint}>{translate(hint)}</li>
						))}
					</ul>
				</>
			)}
		</div>
	);
}
