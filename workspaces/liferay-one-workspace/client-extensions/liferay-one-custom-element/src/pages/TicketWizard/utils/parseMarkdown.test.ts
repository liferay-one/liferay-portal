/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {describe, expect, it} from 'vitest';

import parseMarkdown from './parseMarkdown';

function text(value: string) {
	return {text: value, type: 'text'};
}

describe('[MOD-TICKETWIZARD-PARSEMARKDOWN] parseMarkdown', () => {
	it('reads the styles and the links in a paragraph', () => {
		expect(
			parseMarkdown(
				'Run `date` on **each** node, *then* [read](https://liferay.com/).'
			)
		).toEqual([
			{
				spans: [
					text('Run '),
					{text: 'date', type: 'code'},
					text(' on '),
					{text: 'each', type: 'strong'},
					text(' node, '),
					{text: 'then', type: 'emphasis'},
					text(' '),
					{
						text: 'read',
						type: 'link',
						url: 'https://liferay.com/',
					},
					text('.'),
				],
				type: 'paragraph',
			},
		]);
	});

	it('joins the lines of a paragraph and splits on an empty line', () => {
		expect(parseMarkdown('## Title\nOne\r\n\r\nTwo')).toEqual([
			{spans: [text('Title One')], type: 'paragraph'},
			{spans: [text('Two')], type: 'paragraph'},
		]);
	});

	it('reads bulleted and numbered lists', () => {
		expect(parseMarkdown('Do this:\n1. One\n2. Two\n- Three')).toEqual([
			{spans: [text('Do this:')], type: 'paragraph'},
			{items: [[text('One')], [text('Two')]], type: 'numbered-list'},
			{items: [[text('Three')]], type: 'bulleted-list'},
		]);
	});

	it('keeps the text of a code block as it is', () => {
		expect(parseMarkdown('```bash\nls **a**\n- b\n```\nEnd')).toEqual([
			{text: 'ls **a**\n- b', type: 'code'},
			{spans: [text('End')], type: 'paragraph'},
		]);
		expect(parseMarkdown('```\nls')).toEqual([{text: 'ls', type: 'code'}]);
	});

	it('gives no HTML and no blocks for an empty text', () => {
		expect(parseMarkdown('<b>One</b>')).toEqual([
			{spans: [text('<b>One</b>')], type: 'paragraph'},
		]);
		expect(parseMarkdown(' \n ')).toEqual([]);
	});
});
