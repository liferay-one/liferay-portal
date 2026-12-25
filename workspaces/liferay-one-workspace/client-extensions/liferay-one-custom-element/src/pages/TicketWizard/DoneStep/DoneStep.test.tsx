/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';

import DoneStep from './DoneStep';

const NO_UPLOADS = {
	failedCount: 0,
	retry: () => {},
	uploadedCount: 0,
	uploading: false,
	uploads: [],
};

const {useUploadTicketFiles} = vi.hoisted(() => ({
	useUploadTicketFiles: vi.fn(),
}));

vi.mock('~/hooks/useJiraTicketURL', () => ({
	default: (ticketId: string) => `https://jira.example.com/${ticketId}`,
}));
vi.mock('~/pages/TicketWizard/hooks/useUploadTicketFiles', () => ({
	default: useUploadTicketFiles,
}));
vi.mock('~/utils/routerPath', () => ({
	default: () => ({
		ticketAttachments: () =>
			'https://portal.example.com/web/one/support/ticket-attachments',
	}),
}));

useUploadTicketFiles.mockReturnValue(NO_UPLOADS);

describe('[FLOW-TICKET-WIZARD] DoneStep with a real ticket', () => {
	it('links to the ticket that the wizard created', () => {
		render(
			<DoneStep
				onRestart={vi.fn()}
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(
			screen.getByRole('heading', {name: 'Ticket LPD-1 Created'})
		).toBeInTheDocument();
		expect(
			screen.getByRole('link', {
				name: 'View Ticket LPD-1 (Opens in a new tab)',
			})
		).toHaveAttribute('href', 'https://jira.example.com/LPD-1');
	});

	it('shows no summary line and no sentence under the title of a ticket', () => {
		render(
			<DoneStep
				onRestart={vi.fn()}
				outcome="ticket-created"
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(screen.queryByText('Users are signed out')).toBeNull();
		expect(
			screen.queryByText('Your ticket is with Liferay Support.')
		).toBeNull();
		expect(
			screen.getByRole('button', {name: 'Start Another Request'})
		).toBeInTheDocument();
	});

	it('names the ticket and the issue of a fix request, and says that the user is notified', () => {
		render(
			<DoneStep
				knownIssueKey="LPD-12345"
				onRestart={vi.fn()}
				outcome="fix-requested"
				ticket={{
					hotfixKey: 'LPD-12345',
					summary: 'Fix',
					ticketId: 'LRHC-12345',
				}}
			/>
		);

		expect(
			screen.getByRole('heading', {name: 'Fix Requested'})
		).toBeInTheDocument();
		expect(
			screen.getByText(
				'We created LRHC-12345 to request the fix for LPD-12345.'
			)
		).toBeInTheDocument();
		expect(
			screen.getByText(
				'We will notify you in One Liferay and on your ticket when the fix is ready.'
			)
		).toBeInTheDocument();
		expect(screen.queryByText(/We also requested a hotfix/)).toBeNull();
	});

	it('takes the issue key of the ticket when the page gives none, and has a plain sentence when there is no key', () => {
		const {rerender} = render(
			<DoneStep
				onRestart={vi.fn()}
				outcome="fix-requested"
				ticket={{
					hotfixKey: 'LPD-777',
					summary: 'Fix',
					ticketId: 'LRHC-1',
				}}
			/>
		);

		expect(
			screen.getByText(
				'We created LRHC-1 to request the fix for LPD-777.'
			)
		).toBeInTheDocument();

		rerender(
			<DoneStep
				onRestart={vi.fn()}
				outcome="fix-requested"
				ticket={{summary: 'Fix', ticketId: 'LRHC-2'}}
			/>
		);

		expect(
			screen.getByText(
				'We created ticket LRHC-2 for the fix. We will update you there.'
			)
		).toBeInTheDocument();
	});

	it('links to a fix ticket and to a support engineer ticket', () => {
		const {rerender} = render(
			<DoneStep
				onRestart={vi.fn()}
				outcome="fix-requested"
				ticket={{summary: 'Fix', ticketId: 'LPD-2'}}
			/>
		);

		expect(
			screen.getByRole('link', {
				name: 'View Ticket LPD-2 (Opens in a new tab)',
			})
		).toBeInTheDocument();

		rerender(
			<DoneStep
				onRestart={vi.fn()}
				outcome="engineer-asked"
				ticket={{summary: 'Help', ticketId: 'LPD-3'}}
			/>
		);

		expect(
			screen.getByRole('link', {
				name: 'View Ticket LPD-3 (Opens in a new tab)',
			})
		).toHaveAttribute('href', 'https://jira.example.com/LPD-3');
	});

	it('shows no link when the answer solved the problem', () => {
		render(<DoneStep onRestart={vi.fn()} />);

		expect(
			screen.getByRole('heading', {name: 'Glad That Helped'})
		).toBeInTheDocument();
		expect(screen.queryByRole('link')).toBeNull();
	});
});

describe('[FLOW-TICKET-WIZARD] DoneStep with files', () => {
	const files = [
		new File(['a'], 'logs.zip'),
		new File(['b'], 'screenshot.png'),
	];

	afterEach(() => {
		useUploadTicketFiles.mockClear();
		useUploadTicketFiles.mockReturnValue(NO_UPLOADS);
	});

	it('uploads the files to the ticket that the wizard created, and to a fix ticket', () => {
		const {rerender} = render(
			<DoneStep
				files={files}
				onRestart={vi.fn()}
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(useUploadTicketFiles).toHaveBeenLastCalledWith({
			files,
			ticketId: 'LPD-1',
		});

		rerender(
			<DoneStep
				files={files}
				onRestart={vi.fn()}
				outcome="fix-requested"
				ticket={{summary: 'Fix', ticketId: 'LPD-2'}}
			/>
		);

		expect(useUploadTicketFiles).toHaveBeenLastCalledWith({
			files,
			ticketId: 'LPD-2',
		});
	});

	it('uploads the files to a support engineer ticket, and nothing when the answer solved the problem', () => {
		const {rerender} = render(
			<DoneStep
				files={files}
				onRestart={vi.fn()}
				outcome="engineer-asked"
				ticket={{summary: 'Help', ticketId: 'LPD-3'}}
			/>
		);

		expect(useUploadTicketFiles).toHaveBeenLastCalledWith({
			files,
			ticketId: 'LPD-3',
		});

		rerender(<DoneStep files={files} onRestart={vi.fn()} />);

		expect(useUploadTicketFiles).toHaveBeenLastCalledWith({
			files,
			ticketId: undefined,
		});
		expect(
			screen.queryByText('Adding Your Files to the Ticket')
		).toBeNull();
	});

	it('shows no file list when the ticket has no files', () => {
		render(
			<DoneStep
				onRestart={vi.fn()}
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(
			screen.queryByText('Adding Your Files to the Ticket')
		).toBeNull();
		expect(
			screen.getByRole('button', {name: 'Start Another Request'})
		).toBeEnabled();
	});

	it('shows the state of each file, and keeps the user here while files are added', () => {
		useUploadTicketFiles.mockReturnValue({
			...NO_UPLOADS,
			uploadedCount: 1,
			uploading: true,
			uploads: [
				{file: files[0], status: 'uploaded'},
				{file: files[1], status: 'uploading'},
				{file: new File(['c'], 'trace.txt'), status: 'queued'},
			],
		});

		render(
			<DoneStep
				files={files}
				onRestart={vi.fn()}
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(
			screen.getByText('Adding Your Files to the Ticket')
		).toBeInTheDocument();
		expect(screen.getByText('Files added: 1 of 3')).toBeInTheDocument();

		const [added, uploading, waiting] = screen.getAllByRole('listitem');

		expect(added).toHaveTextContent('logs.zip');
		expect(added).toHaveTextContent('Added');
		expect(uploading).toHaveTextContent('screenshot.png');
		expect(uploading).toHaveTextContent('Uploading…');
		expect(waiting).toHaveTextContent('trace.txt');
		expect(waiting).toHaveTextContent('Waiting');
		expect(
			screen.getByRole('button', {name: 'Start Another Request'})
		).toBeDisabled();
		expect(
			screen.getByText(
				'Wait until your files are added to start another request.'
			)
		).toBeInTheDocument();
		expect(
			screen.queryByText('Your files were added to the ticket.')
		).toBeNull();
		expect(
			screen.getByRole('link', {
				name: 'View Ticket LPD-1 (Opens in a new tab)',
			})
		).toBeInTheDocument();
	});

	it('tells the page while files are being added', () => {
		const onUploadingChange = vi.fn();

		useUploadTicketFiles.mockReturnValue({...NO_UPLOADS, uploading: true});

		const {unmount} = render(
			<DoneStep
				files={files}
				onRestart={vi.fn()}
				onUploadingChange={onUploadingChange}
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(onUploadingChange).toHaveBeenLastCalledWith(true);

		unmount();

		expect(onUploadingChange).toHaveBeenLastCalledWith(false);
	});

	it('says that the files were added, and lets the user start again', () => {
		const onRestart = vi.fn();

		useUploadTicketFiles.mockReturnValue({
			...NO_UPLOADS,
			uploadedCount: 2,
			uploads: files.map((file) => ({file, status: 'uploaded'})),
		});

		render(
			<DoneStep
				files={files}
				onRestart={onRestart}
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(screen.getByText('Files added: 2 of 2')).toBeInTheDocument();
		expect(
			screen.getByText('Your files were added to the ticket.')
		).toBeInTheDocument();
		expect(screen.queryByText(/could not be added/)).toBeNull();

		fireEvent.click(
			screen.getByRole('button', {name: 'Start Another Request'})
		);

		expect(onRestart).toHaveBeenCalledTimes(1);
	});

	it('counts the files that failed, retries them, and links to the uploader', () => {
		const retry = vi.fn();

		useUploadTicketFiles.mockReturnValue({
			...NO_UPLOADS,
			failedCount: 1,
			retry,
			uploadedCount: 1,
			uploads: [
				{file: files[0], status: 'uploaded'},
				{file: files[1], status: 'failed'},
			],
		});

		render(
			<DoneStep
				files={files}
				onRestart={vi.fn()}
				ticket={{summary: 'Users are signed out', ticketId: 'LPD-1'}}
			/>
		);

		expect(screen.getByText('Files added: 1 of 2')).toBeInTheDocument();
		expect(
			screen.getByText('Files that could not be added: 1')
		).toBeInTheDocument();
		expect(screen.getAllByRole('listitem')[1]).toHaveTextContent('Failed');
		expect(
			screen.queryByText('Your files were added to the ticket.')
		).toBeNull();
		expect(
			screen.getByRole('link', {
				name: 'Open the File Uploader (Opens in a new tab)',
			})
		).toHaveAttribute(
			'href',
			'https://portal.example.com/web/one/support/ticket-attachments/#/new/LPD-1'
		);
		expect(
			screen.getByRole('button', {name: 'Start Another Request'})
		).toBeEnabled();

		fireEvent.click(
			screen.getByRole('button', {name: 'Try the Failed Files Again'})
		);

		expect(retry).toHaveBeenCalledTimes(1);
	});
});
