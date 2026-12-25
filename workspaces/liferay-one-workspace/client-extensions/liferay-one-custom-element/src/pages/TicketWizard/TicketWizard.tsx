/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {useState} from 'react';
import {useNavigate, useParams} from 'react-router';
import Button from '~/components/Button/Button';
import EmptyState from '~/components/EmptyState/EmptyState';
import Loading from '~/components/Loading/Loading';
import NoAccessPage from '~/components/NoAccessPage/NoAccessPage';
import PageTitle from '~/components/PageTitle/PageTitle';
import {translate} from '~/i18n';

import ContextStep from './ContextStep/ContextStep';
import DescribeStep from './DescribeStep/DescribeStep';
import DoneStep from './DoneStep/DoneStep';
import SolutionStep from './SolutionStep/SolutionStep';
import TicketStep from './TicketStep/TicketStep';
import CompactContext from './components/CompactContext/CompactContext';
import TicketWizardHeader from './components/TicketWizardHeader/TicketWizardHeader';
import TicketWizardSteps from './components/TicketWizardSteps/TicketWizardSteps';
import useStepTransition from './hooks/useStepTransition';
import useTicketWizard from './hooks/useTicketWizard';
import useTicketWizardData from './hooks/useTicketWizardData';
import {getTicketWizardPath} from './utils/getTicketWizardPath';
import {
	TICKET_WIZARD_STEPS,
	getProgressSteps,
	getSolution,
	getStepStatus,
	hasSolution,
	leavesSolution,
} from './utils/ticketWizardStateUtils';

import './TicketWizard.css';

import type {TicketWizardStep} from './utils/ticketWizardStateUtils';

export default function TicketWizard() {
	const {accountERC = '', projectERC = ''} = useParams();

	const navigate = useNavigate();

	const [uploading, setUploading] = useState(false);

	const {
		accountName,
		canCreateTicket,
		checkingProject,
		contact,
		environments,
		error,
		loading,
		project,
		projectRefusalCode,
		projects,
		retry,
		ticketOptions,
	} = useTicketWizardData(projectERC);

	const wizard = useTicketWizard({
		environments,
		project,
		projectERC,
		ticketOptions,
	});

	const {context, state} = wizard;

	const {analysis, exitDraft, exitFormOpen, status, step} = state;

	const viewKey = exitFormOpen ? 'exit' : step;

	const {frameProps, leave, leaving} = useStepTransition(
		viewKey,
		TICKET_WIZARD_STEPS.indexOf(step) + (exitFormOpen ? 0.5 : 0)
	);

	const title = translate('get-help-from-liferay-support');

	if (loading) {
		return <Loading.Page />;
	}

	if (!canCreateTicket) {
		return <NoAccessPage title={title} />;
	}

	if (error) {
		return (
			<PageTitle title={title}>
				<EmptyState
					className="mt-5"
					description=""
					title={translate('an-unexpected-error-occurred')}
				>
					<Button displayType="secondary" onClick={retry}>
						{translate('try-again')}
					</Button>
				</EmptyState>
			</PageTitle>
		);
	}

	const analyzing = status === 'analyzing';
	const projectName = project?.name ?? '';
	const projectUnavailable = checkingProject || Boolean(projectRefusalCode);
	const submitting = status === 'submitting';

	const {answer, knownIssue} = getSolution(state);

	const decide = (decision: 'answer' | 'known-issue', change: () => void) => {
		if (leavesSolution(decision, state)) {
			leave(change);
		}
		else {
			change();
		}
	};

	const openStep = (nextStep: TicketWizardStep) =>
		leave(() => wizard.openStep(nextStep));

	const changeContext = () => leave(wizard.startContextChange);

	const {contextVisit} = state;

	const changingContext = projects.some(
		({externalReferenceCode}) =>
			externalReferenceCode === contextVisit?.projectERC
	);

	const cancelContextChange = () =>
		leave(() => {
			wizard.cancelContextChange();

			if (contextVisit && contextVisit.projectERC !== projectERC) {
				navigate(
					getTicketWizardPath(accountERC, contextVisit.projectERC)
				);
			}
		});

	return (
		<div className="ticket-wizard">
			<TicketWizardHeader
				askEngineerDisabled={
					projectUnavailable || (step === 'done' && uploading)
				}
				onAskEngineer={() => leave(() => wizard.toggleExitForm(true))}
				showAskEngineer={!exitFormOpen}
			>
				{(step !== 'context' || exitFormOpen) && (
					<CompactContext
						accountName={accountName}
						context={context}
						onChange={
							wizard.canOpenStep('context') && !leaving
								? changeContext
								: undefined
						}
						projectName={projectName}
					/>
				)}
			</TicketWizardHeader>

			<div className="ticket-wizard-form">
				<TicketWizardSteps
					canOpenStep={(wizardStep) =>
						!leaving &&
						(!projectUnavailable || wizardStep === 'context') &&
						wizard.canOpenStep(wizardStep)
					}
					finished={step === 'done' && !exitFormOpen}
					getStepStatus={(wizardStep) =>
						exitFormOpen &&
						!context.complete &&
						wizardStep === 'context'
							? 'upcoming'
							: getStepStatus(state, wizardStep)
					}
					onOpenStep={exitFormOpen ? changeContext : openStep}
					steps={getProgressSteps(state)}
				/>

				<div
					{...frameProps}
					className="ticket-wizard-stack ticket-wizard-step"
					key={step === 'done' ? 'done' : viewKey}
				>
					{viewKey === 'exit' && (
						<TicketStep
							accountName={accountName}
							analysisUnavailable={false}
							askedDetails={wizard.exit.askedDetails}
							components={context.offering?.components ?? []}
							contextIncomplete={!context.complete}
							description={exitDraft.description}
							details={wizard.exit.details}
							emptyDetails={wizard.exit.emptyDetails}
							exitForm
							fileProblems={exitDraft.fileProblems}
							files={exitDraft.files}
							filesUnconfirmed={wizard.filesUnconfirmed}
							offeringName={context.offering?.name ?? ''}
							onAddFiles={wizard.addFiles}
							onBack={() =>
								leave(() => wizard.toggleExitForm(false))
							}
							onChangeDescription={wizard.changeDescription}
							onChangeDetail={wizard.changeDetail}
							onConfirmFiles={wizard.confirmFiles}
							onRemoveFile={wizard.removeFile}
							onSubmit={wizard.askEngineer}
							reason={
								step !== 'done' &&
								analysis?.status === 'needs-engineer'
									? analysis.reason
									: undefined
							}
							showNoSolution={false}
							submitErrorCode={state.submitErrorCode}
							submitFailed={state.submitFailed}
							submitting={submitting}
							suggestedDetails={[]}
							summary={exitDraft.details.summary}
							systemStatuses={ticketOptions.systemStatuses}
							version={context.version}
						/>
					)}

					{viewKey === 'context' && (
						<ContextStep
							accountName={accountName}
							checkingProject={checkingProject}
							contact={contact}
							context={context}
							environments={environments}
							offerings={ticketOptions.offerings}
							onCancel={
								changingContext
									? cancelContextChange
									: undefined
							}
							onChangeEnvironment={wizard.changeEnvironment}
							onChangeEnvironmentType={
								wizard.changeEnvironmentType
							}
							onChangeOffering={wizard.changeOffering}
							onChangeVersion={wizard.changeVersion}
							onContinue={() =>
								changingContext
									? leave(wizard.saveContextChange)
									: openStep('describe')
							}
							onSelectProject={(selectedProjectERC) =>
								navigate(
									getTicketWizardPath(
										accountERC,
										selectedProjectERC
									)
								)
							}
							projectERC={projectERC}
							projectName={projectName}
							projectRefusalCode={projectRefusalCode}
							projects={projects}
							supportRegion={ticketOptions.supportRegion}
						/>
					)}

					{viewKey === 'describe' && (
						<DescribeStep
							description={state.description}
							fileProblems={state.fileProblems}
							files={state.files}
							filesUnconfirmed={wizard.filesUnconfirmed}
							onAddFiles={wizard.addFiles}
							onBack={() => openStep('context')}
							onChangeDescription={wizard.changeDescription}
							onConfirmFiles={wizard.confirmFiles}
							onContinue={() => leave(wizard.analyze)}
							onRemoveFile={wizard.removeFile}
							questions={
								analysis?.status === 'needs-details'
									? analysis.questions
									: []
							}
						/>
					)}

					{viewKey === 'solution' && (
						<SolutionStep
							analyzing={analyzing}
							answer={answer}
							answerRejected={state.answerStatus === 'rejected'}
							filesUnconfirmed={wizard.filesUnconfirmed}
							knownIssue={knownIssue}
							onBack={() =>
								analyzing
									? leave(wizard.cancelAnalysis)
									: openStep('describe')
							}
							onConfirmFiles={wizard.confirmFiles}
							onDecideKnownIssue={(confirmed) =>
								decide('known-issue', () =>
									wizard.decideKnownIssue(confirmed)
								)
							}
							onRejectAnswer={() =>
								decide('answer', wizard.rejectAnswer)
							}
							onRequestFix={wizard.requestFix}
							onSolve={() => leave(wizard.solve)}
							stage={state.analysisStage}
							submitErrorCode={state.submitErrorCode}
							submitFailed={state.submitFailed}
							submitting={submitting}
						/>
					)}

					{viewKey === 'ticket' && (
						<TicketStep
							accountName={accountName}
							analysisUnavailable={
								analysis?.status === 'unavailable'
							}
							askedDetails={wizard.askedDetails}
							components={context.offering?.components ?? []}
							description={state.description}
							details={wizard.details}
							emptyDetails={wizard.emptyDetails}
							fileProblems={state.fileProblems}
							files={state.files}
							filesUnconfirmed={wizard.filesUnconfirmed}
							offeringName={context.offering?.name ?? ''}
							onAddFiles={wizard.addFiles}
							onBack={() =>
								openStep(
									hasSolution(state) ? 'solution' : 'describe'
								)
							}
							onChangeDescription={wizard.changeDescription}
							onChangeDetail={wizard.changeDetail}
							onConfirmFiles={wizard.confirmFiles}
							onRemoveFile={wizard.removeFile}
							onSubmit={wizard.submit}
							showNoSolution={
								analysis?.status === 'suggested' &&
								!hasSolution(state)
							}
							submitErrorCode={state.submitErrorCode}
							submitFailed={state.submitFailed}
							submitting={submitting}
							suggestedDetails={state.suggestedDetails}
							summary={state.details.summary}
							systemStatuses={ticketOptions.systemStatuses}
							version={context.version}
						/>
					)}

					{step === 'done' && (
						<div hidden={exitFormOpen}>
							<DoneStep
								files={state.files}
								key={state.ticket?.ticketId}
								knownIssueKey={knownIssue?.key}
								onRestart={() => leave(wizard.restart)}
								onUploadingChange={setUploading}
								outcome={state.outcome}
								ticket={state.ticket}
							/>
						</div>
					)}
				</div>
			</div>

			<div className="ticket-wizard-footer">
				<p>
					{translate(
						'we-use-ai-to-analyze-your-request-and-it-can-make-mistakes-please-check-any-answer-it-gives-before-you-act-on-it'
					)}
				</p>
			</div>
		</div>
	);
}
