/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayForm, {ClayInput, ClaySelect} from '@clayui/form';
import ClayIcon from '@clayui/icon';
import ClayLabel from '@clayui/label';
import classNames from 'classnames';
import {translate} from '~/i18n';

import type {ReactNode} from 'react';
import type {TicketOption} from '~/types/ticketWizard';

type TicketFieldProps = {
	errorMessage?: ReactNode;
	helpText?: ReactNode;
	id: string;
	label: string;
	maxLength?: number;
	multiline?: boolean;
	onChange?: (value: string) => void;
	options?: TicketOption[];
	placeholder?: string;
	readOnly?: boolean;
	required?: boolean;
	suggested?: boolean;
	value: string;
};

export default function TicketField({
	errorMessage,
	helpText,
	id,
	label,
	maxLength,
	multiline,
	onChange,
	options,
	placeholder,
	readOnly,
	required,
	suggested,
	value,
}: TicketFieldProps) {
	const errorId = `${id}-error`;
	const helpId = `${id}-help`;

	const controlProps = {
		'aria-describedby':
			[errorMessage && errorId, helpText && helpId]
				.filter(Boolean)
				.join(' ') || undefined,
		'aria-invalid': errorMessage ? true : undefined,
		'aria-required': required || undefined,
		id,
		value,
	};

	return (
		<ClayForm.Group
			className={classNames({'has-error': Boolean(errorMessage)})}
		>
			<label htmlFor={id}>
				{label}

				{required && (
					<span aria-hidden="true" className="ticket-wizard-required">
						*
					</span>
				)}

				{suggested && (
					<ClayLabel
						className="ticket-wizard-suggested"
						displayType="info"
					>
						{translate('suggested')}
					</ClayLabel>
				)}
			</label>

			{options ? (
				<div className="ticket-wizard-select">
					<ClaySelect
						{...controlProps}
						onChange={(event) => onChange?.(event.target.value)}
					>
						<ClaySelect.Option
							disabled
							label={translate('select-the-option')}
							value=""
						/>

						{options.map(({key, name}) => (
							<ClaySelect.Option
								key={key}
								label={name}
								value={key}
							/>
						))}
					</ClaySelect>

					<ClayIcon
						className="ticket-wizard-select-icon"
						symbol="caret-bottom"
					/>
				</div>
			) : (
				<ClayInput
					{...controlProps}
					className={multiline ? 'ticket-wizard-textarea' : undefined}
					component={multiline ? 'textarea' : 'input'}
					maxLength={maxLength}
					onChange={(event) => onChange?.(event.target.value)}
					placeholder={placeholder}
					readOnly={readOnly}
					type={multiline ? undefined : 'text'}
				/>
			)}

			{helpText && (
				<small className="form-text" id={helpId}>
					{helpText}
				</small>
			)}

			{errorMessage && (
				<ClayForm.FeedbackGroup id={errorId}>
					<ClayForm.FeedbackItem>
						<ClayForm.FeedbackIndicator symbol="exclamation-full" />

						{errorMessage}
					</ClayForm.FeedbackItem>
				</ClayForm.FeedbackGroup>
			)}
		</ClayForm.Group>
	);
}
