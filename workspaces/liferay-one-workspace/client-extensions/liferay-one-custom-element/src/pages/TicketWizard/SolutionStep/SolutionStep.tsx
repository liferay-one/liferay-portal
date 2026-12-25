/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import Button from '~/components/Button/Button';
import Loading from '~/components/Loading/Loading';
import {translate} from '~/i18n';
import ProjectRefusalMessage from '~/pages/TicketWizard/components/ProjectRefusalMessage/ProjectRefusalMessage';
import getProjectRefusalMessageKey from '~/pages/TicketWizard/utils/getProjectRefusalMessageKey';
import {getIconSpriteMap} from '~/services/liferay/liferay';

import AnswerCard from './components/AnswerCard/AnswerCard';
import KnownIssueCard from './components/KnownIssueCard/KnownIssueCard';

import type {
	KnownIssue,
	TicketAnalysisStage,
	TicketAnswer,
} from '~/types/ticketWizard';

const ANALYSIS_STAGES: TicketAnalysisStage[] = [
	'checking-liferay-documentation',
	'looking-for-known-issues',
	'preparing-your-ticket',
];

type SolutionStepProps = {
	analyzing: boolean;
	answer?: TicketAnswer;
	answerRejected: boolean;
	filesUnconfirmed: boolean;
	knownIssue?: KnownIssue;
	onBack: () => void;
	onConfirmFiles: (confirmed: boolean) => void;
	onDecideKnownIssue: (confirmed: boolean) => void;
	onRejectAnswer: () => void;
	onRequestFix: () => void;
	onSolve: () => void;
	stage: TicketAnalysisStage;
	submitErrorCode?: string;
	submitFailed: boolean;
	submitting: boolean;
};

export default function SolutionStep({
	analyzing,
	answer,
	answerRejected,
	filesUnconfirmed,
	knownIssue,
	onBack,
	onConfirmFiles,
	onDecideKnownIssue,
	onRejectAnswer,
	onRequestFix,
	onSolve,
	stage,
	submitErrorCode,
	submitFailed,
	submitting,
}: SolutionStepProps) {
	return (
		<section
			aria-busy={analyzing}
			aria-labelledby="ticket-wizard-solution-title"
			className="ticket-wizard-stack"
		>
			<h2
				className="ticket-wizard-card-title"
				data-step-heading
				id="ticket-wizard-solution-title"
				tabIndex={-1}
			>
				{translate('what-we-found')}
			</h2>

			<p aria-live="polite" className="sr-only" role="status">
				{translate(analyzing ? stage : 'the-results-are-ready')}
			</p>

			{analyzing && (
				<div
					aria-hidden="true"
					className="ticket-wizard-enter ticket-wizard-panel ticket-wizard-working"
				>
					<Loading.Inline shape="circle">
						{translate(stage)}
					</Loading.Inline>

					<ol className="ticket-wizard-stages">
						{ANALYSIS_STAGES.map((analysisStage) => (
							<li
								data-current={
									analysisStage === stage || undefined
								}
								key={analysisStage}
							>
								{translate(analysisStage)}
							</li>
						))}
					</ol>
				</div>
			)}

			{answer && (
				<AnswerCard
					answer={answer}
					onBack={knownIssue ? undefined : onBack}
					onReject={onRejectAnswer}
					onSolve={onSolve}
					rejected={answerRejected}
				/>
			)}

			{knownIssue && (
				<KnownIssueCard
					filesUnconfirmed={filesUnconfirmed}
					knownIssue={knownIssue}
					onBack={onBack}
					onConfirmFiles={onConfirmFiles}
					onDecide={onDecideKnownIssue}
					onRequestFix={onRequestFix}
					submitting={submitting}
				/>
			)}

			{submitFailed && (
				<ClayAlert displayType="danger" spritemap={getIconSpriteMap()}>
					{getProjectRefusalMessageKey(submitErrorCode) ? (
						<ProjectRefusalMessage code={submitErrorCode} />
					) : (
						translate('the-fix-was-not-requested-try-again')
					)}
				</ClayAlert>
			)}

			{!answer && !knownIssue && (
				<div className="ticket-wizard-actions ticket-wizard-actions-start">
					<Button
						disabled={submitting}
						displayType="link"
						onClick={onBack}
					>
						{translate('back')}
					</Button>
				</div>
			)}
		</section>
	);
}
