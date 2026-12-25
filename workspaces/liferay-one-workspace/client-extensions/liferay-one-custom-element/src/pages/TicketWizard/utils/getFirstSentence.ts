/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

const SENTENCE_PATTERN = /^.*?(?:[.!?](?=\s|$)|[。！？])/;

export default function getFirstSentence(
	maximumLength: number,
	text: string
): string {
	const [firstLine = ''] = text.trim().split(/\r?\n/);

	const sentence = (
		firstLine.match(SENTENCE_PATTERN)?.[0] ?? firstLine
	).trim();

	if (sentence.length <= maximumLength) {
		return sentence;
	}

	return `${sentence.slice(0, maximumLength - 1).trimEnd()}…`;
}
