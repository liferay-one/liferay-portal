/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

const BULLET_PATTERN = /^\s*[-*]\s+/;

const FENCE = '```';

const HEADING_PATTERN = /^#{1,6}\s+/;

const LINK_PATTERN = /^\[([^\]]+)\]\(([^)\s]+)\)$/;

const NUMBER_PATTERN = /^\s*\d+\.\s+/;

const SPAN_PATTERN =
	/(`[^`]+`|\*\*[^*]+\*\*|\*[^*\s][^*]*\*|\[[^\]]+\]\([^)\s]+\))/;

export type MarkdownBlock =
	| {items: MarkdownSpan[][]; type: 'bulleted-list' | 'numbered-list'}
	| {spans: MarkdownSpan[]; type: 'paragraph'}
	| {text: string; type: 'code'};

export type MarkdownSpan = {
	text: string;
	type: 'code' | 'emphasis' | 'link' | 'strong' | 'text';
	url?: string;
};

function isListItem(line: string): boolean {
	return BULLET_PATTERN.test(line) || NUMBER_PATTERN.test(line);
}

function isParagraphLine(line: string): boolean {
	return Boolean(line.trim()) && !line.startsWith(FENCE) && !isListItem(line);
}

function parseSpan(text: string): MarkdownSpan {
	const [, linkText, url] = text.match(LINK_PATTERN) ?? [];

	if (linkText) {
		return {text: linkText, type: 'link', url};
	}

	if (!SPAN_PATTERN.test(text)) {
		return {text, type: 'text'};
	}

	if (text.startsWith('`')) {
		return {text: text.slice(1, -1), type: 'code'};
	}

	if (text.startsWith('**')) {
		return {text: text.slice(2, -2), type: 'strong'};
	}

	return {text: text.slice(1, -1), type: 'emphasis'};
}

function parseSpans(text: string): MarkdownSpan[] {
	return text.split(SPAN_PATTERN).filter(Boolean).map(parseSpan);
}

function takeWhile(
	lines: string[],
	matches: (line: string) => boolean
): string[] {
	const end = lines.findIndex((line) => !matches(line));

	return end === -1 ? lines : lines.slice(0, end);
}

export default function parseMarkdown(markdown: string): MarkdownBlock[] {
	const blocks: MarkdownBlock[] = [];

	let lines = markdown.split(/\r?\n/);

	while (lines.length) {
		const [line] = lines;

		if (!line.trim()) {
			lines = lines.slice(1);
		}
		else if (line.startsWith(FENCE)) {
			const codeLines = takeWhile(
				lines.slice(1),
				(codeLine) => !codeLine.startsWith(FENCE)
			);

			blocks.push({text: codeLines.join('\n'), type: 'code'});

			lines = lines.slice(codeLines.length + 2);
		}
		else if (isListItem(line)) {
			const pattern = NUMBER_PATTERN.test(line)
				? NUMBER_PATTERN
				: BULLET_PATTERN;

			const itemLines = takeWhile(lines, (itemLine) =>
				pattern.test(itemLine)
			);

			blocks.push({
				items: itemLines.map((itemLine) =>
					parseSpans(itemLine.replace(pattern, ''))
				),
				type:
					pattern === NUMBER_PATTERN
						? 'numbered-list'
						: 'bulleted-list',
			});

			lines = lines.slice(itemLines.length);
		}
		else {
			const paragraphLines = takeWhile(lines, isParagraphLine);

			blocks.push({
				spans: parseSpans(
					paragraphLines
						.map((paragraphLine) =>
							paragraphLine.replace(HEADING_PATTERN, '')
						)
						.join(' ')
				),
				type: 'paragraph',
			});

			lines = lines.slice(paragraphLines.length);
		}
	}

	return blocks;
}
