/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useEffect, useRef, useState} from 'react';

const LEAVE_DURATION = 180;

type StepView = {
	direction: 'back' | 'forward' | 'none';
	key: string;
	position: number;
};

function prefersReducedMotion(): boolean {
	return (
		typeof window.matchMedia !== 'function' ||
		window.matchMedia('(prefers-reduced-motion: reduce)').matches
	);
}

function scrollToHeading(heading: HTMLElement) {
	const {bottom, top} = heading.getBoundingClientRect();

	const margin = parseFloat(getComputedStyle(heading).scrollMarginTop) || 0;

	if (top < margin || bottom > window.innerHeight) {
		window.scrollBy({
			behavior: prefersReducedMotion() ? 'auto' : 'smooth',
			top: top - margin,
		});
	}
}

export default function useStepTransition(
	viewKey: string,
	viewPosition: number
) {
	const frameRef = useRef<HTMLDivElement>(null);
	const leaveTimeoutRef = useRef<ReturnType<typeof setTimeout>>();
	const previousViewKeyRef = useRef(viewKey);

	const [leaving, setLeaving] = useState(false);
	const [view, setView] = useState<StepView>({
		direction: 'none',
		key: viewKey,
		position: viewPosition,
	});

	if (view.key !== viewKey) {
		setView({
			direction: viewPosition > view.position ? 'forward' : 'back',
			key: viewKey,
			position: viewPosition,
		});
	}

	useEffect(() => () => clearTimeout(leaveTimeoutRef.current), []);

	useEffect(() => {
		if (previousViewKeyRef.current === viewKey) {
			return;
		}

		previousViewKeyRef.current = viewKey;

		const heading = frameRef.current?.querySelector<HTMLElement>(
			'[data-step-heading]'
		);

		if (heading) {
			heading.focus({preventScroll: true});

			scrollToHeading(heading);
		}
	}, [viewKey]);

	const leave = (change: () => void) => {
		if (leaving) {
			return;
		}

		if (prefersReducedMotion()) {
			change();

			return;
		}

		setLeaving(true);

		leaveTimeoutRef.current = setTimeout(() => {
			setLeaving(false);

			change();
		}, LEAVE_DURATION);
	};

	return {
		frameProps: {
			'data-direction': view.direction,
			'data-leaving': leaving || undefined,
			'ref': frameRef,
			'style': leaving
				? {animationDuration: `${LEAVE_DURATION}ms`}
				: undefined,
		},
		leave,
		leaving,
	};
}
