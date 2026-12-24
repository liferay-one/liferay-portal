/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import useStepTransition from './useStepTransition';

function mockReducedMotion(matches: boolean) {
	vi.stubGlobal('matchMedia', () => ({matches}));
}

function renderTransition() {
	return renderHook(
		({position, viewKey}) => useStepTransition(viewKey, position),
		{initialProps: {position: 1, viewKey: 'describe'}}
	);
}

describe('[HOOK-TICKETWIZARD-USESTEPTRANSITION] useStepTransition', () => {
	beforeEach(() => {
		vi.useFakeTimers();

		mockReducedMotion(false);
	});

	afterEach(() => {
		vi.unstubAllGlobals();
		vi.useRealTimers();
	});

	it('shows the first view without a direction', () => {
		const {result} = renderTransition();

		expect(result.current.frameProps['data-direction']).toBe('none');
		expect(result.current.leaving).toBe(false);
	});

	it('gives the direction of each change', () => {
		const {rerender, result} = renderTransition();

		rerender({position: 2, viewKey: 'solution'});

		expect(result.current.frameProps['data-direction']).toBe('forward');

		rerender({position: 0, viewKey: 'context'});

		expect(result.current.frameProps['data-direction']).toBe('back');
	});

	it('changes the view after the leave animation and only once', () => {
		const change = vi.fn();

		const {result} = renderTransition();

		act(() => result.current.leave(change));
		act(() => result.current.leave(change));

		expect(result.current.leaving).toBe(true);
		expect(result.current.frameProps).toMatchObject({
			'data-leaving': true,
			'style': {animationDuration: '180ms'},
		});
		expect(change).not.toHaveBeenCalled();

		act(() => vi.advanceTimersByTime(180));

		expect(change).toHaveBeenCalledTimes(1);
		expect(result.current.leaving).toBe(false);
	});

	it('changes the view immediately when the user prefers reduced motion', () => {
		mockReducedMotion(true);

		const change = vi.fn();

		const {result} = renderTransition();

		act(() => result.current.leave(change));

		expect(change).toHaveBeenCalledTimes(1);
		expect(result.current.leaving).toBe(false);
	});

	it('does not change the view after the page closes', () => {
		const change = vi.fn();

		const {result, unmount} = renderTransition();

		act(() => result.current.leave(change));

		unmount();

		vi.advanceTimersByTime(180);

		expect(change).not.toHaveBeenCalled();
	});

	it.each([
		['above the page', -100, 1],
		['below the page', window.innerHeight, 1],
		['visible', 300, 0],
	])(
		'moves the focus to a heading that is %s and scrolls only if necessary',
		(_position, top, scrolls) => {
			const scrollBy = vi.fn();

			vi.stubGlobal('scrollBy', scrollBy);

			const {rerender, result} = renderTransition();

			const frame = document.createElement('div');

			const heading = document.createElement('h2');

			heading.dataset.stepHeading = '';
			heading.getBoundingClientRect = () => new DOMRect(0, top, 100, 20);
			heading.tabIndex = -1;

			frame.append(heading);

			document.body.append(frame);

			Object.assign(result.current.frameProps.ref, {current: frame});

			rerender({position: 2, viewKey: 'solution'});

			expect(heading).toHaveFocus();
			expect(scrollBy).toHaveBeenCalledTimes(scrolls);

			if (scrolls) {
				expect(scrollBy).toHaveBeenCalledWith({
					behavior: 'smooth',
					top,
				});
			}

			frame.remove();
		}
	);
});
