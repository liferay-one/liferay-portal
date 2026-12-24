/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import TicketLink from '~/pages/TicketWizard/components/TicketLink/TicketLink';
import parseMarkdown from '~/pages/TicketWizard/utils/parseMarkdown';

import type {
	MarkdownBlock,
	MarkdownSpan,
} from '~/pages/TicketWizard/utils/parseMarkdown';

function renderSpan({text, type, url = ''}: MarkdownSpan, index: number) {
	switch (type) {
		case 'code':
			return <code key={index}>{text}</code>;
		case 'emphasis':
			return <em key={index}>{text}</em>;
		case 'link':
			return (
				<TicketLink key={index} url={url}>
					{text}
				</TicketLink>
			);
		case 'strong':
			return <strong key={index}>{text}</strong>;
		default:
			return text;
	}
}

function renderBlock(block: MarkdownBlock, index: number) {
	if (block.type === 'code') {
		return (
			<pre key={index}>
				<code>{block.text}</code>
			</pre>
		);
	}

	if (block.type === 'paragraph') {
		return <p key={index}>{block.spans.map(renderSpan)}</p>;
	}

	const List = block.type === 'numbered-list' ? 'ol' : 'ul';

	return (
		<List key={index}>
			{block.items.map((spans, itemIndex) => (
				<li key={itemIndex}>{spans.map(renderSpan)}</li>
			))}
		</List>
	);
}

export default function MarkdownText({text}: {text: string}) {
	return (
		<div className="ticket-wizard-markdown">
			{parseMarkdown(text).map(renderBlock)}
		</div>
	);
}
