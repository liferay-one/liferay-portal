/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {ClayInput} from '@clayui/form';
import {useRef, useState} from 'react';
import useSWR from 'swr';
import Button from '~/components/Button/Button';
import {FieldBase} from '~/components/FieldBase/FieldBase';
import i18n, {translate} from '~/i18n';
import PermissionsSelect from '~/pages/MyAccount/ProjectMembers/components/PermissionsSelect/PermissionsSelect';
import findExistingInvitee from '~/pages/MyAccount/ProjectMembers/utils/findExistingInvitee';
import resolveInvitationNames from '~/pages/MyAccount/ProjectMembers/utils/resolveInvitationNames';
import {Liferay} from '~/services/liferay/liferay';
import Accounts from '~/services/spring-boot/Accounts';
import Projects from '~/services/spring-boot/Projects';
import {EMAIL_PATTERN} from '~/utils/formValidationUtils';

import '~/pages/MyAccount/ProjectMembers/ProjectMembers.css';

import type {
	AccountMemberOption,
	ProjectMembersRow,
} from '~/pages/MyAccount/ProjectMembers/types';
import type {InvitationNames} from '~/pages/MyAccount/ProjectMembers/utils/resolveInvitationNames';

type InviteProjectMemberModalProps = {
	accountExternalReferenceCode: string;
	accountMemberOptions: AccountMemberOption[];
	mutate: () => Promise<unknown>;
	onClose: () => void;
	project: ProjectMembersRow;
};

const InviteProjectMemberModal = ({
	accountExternalReferenceCode,
	accountMemberOptions,
	mutate,
	onClose,
	project,
}: InviteProjectMemberModalProps) => {
	const [emailAddress, setEmailAddress] = useState('');
	const [emailError, setEmailError] = useState('');
	const [familyName, setFamilyName] = useState('');
	const [familyNameError, setFamilyNameError] = useState('');
	const [givenName, setGivenName] = useState('');
	const [givenNameError, setGivenNameError] = useState('');
	const [isSubmitting, setIsSubmitting] = useState(false);
	const [prefilledNames, setPrefilledNames] =
		useState<InvitationNames | null>(null);
	const [roleError, setRoleError] = useState('');
	const [roleExternalReferenceCode, setRoleExternalReferenceCode] =
		useState('');
	const [selectedDesignations, setSelectedDesignations] = useState<string[]>(
		[]
	);

	const submittingRef = useRef(false);

	const {data: invitations, mutate: mutateInvitations} = useSWR(
		accountExternalReferenceCode
			? ['account-invitations', accountExternalReferenceCode]
			: null,
		([, externalReferenceCode]) =>
			Accounts.getInvitations(externalReferenceCode)
	);

	const existingInvitee = findExistingInvitee({
		accountMemberOptions,
		emailAddress,
		invitations: invitations ?? [],
		project,
	});

	const accountMember =
		existingInvitee?.type === 'accountMember'
			? existingInvitee.accountMember
			: null;

	const toggleDesignation = (designationExternalReferenceCode: string) =>
		setSelectedDesignations((previous) =>
			previous.includes(designationExternalReferenceCode)
				? previous.filter(
						(value) => value !== designationExternalReferenceCode
					)
				: [...previous, designationExternalReferenceCode]
		);

	const onEmailAddressChange = (value: string) => {
		setEmailError('');
		setEmailAddress(value);

		const invitee = findExistingInvitee({
			accountMemberOptions,
			emailAddress: value,
			invitations: invitations ?? [],
			project,
		});

		const resolved = resolveInvitationNames({
			invitee,
			names: {familyName, givenName},
			prefilledNames,
		});

		if (
			resolved.names.familyName !== familyName ||
			resolved.names.givenName !== givenName
		) {
			setFamilyName(resolved.names.familyName);
			setFamilyNameError('');
			setGivenName(resolved.names.givenName);
			setGivenNameError('');
		}

		setPrefilledNames(resolved.prefilledNames);
	};

	const addAccountMember = async (userId: number) => {
		await Projects.postProjectMembership(
			project.externalReferenceCode,
			userId,
			roleExternalReferenceCode
		);

		await Promise.all(
			selectedDesignations.map((designationExternalReferenceCode) =>
				Projects.postContactRole(
					project.externalReferenceCode,
					userId,
					designationExternalReferenceCode
				)
			)
		);

		await mutate();

		Liferay.Util.openToast({
			message: translate('project-members-successfully-updated'),
			title: translate('success'),
		});
	};

	const sendInvitation = async () => {
		await Accounts.postInvitations(accountExternalReferenceCode, {
			emailAddress: emailAddress.trim(),
			familyName: familyName.trim(),
			givenName: givenName.trim(),
			projectExternalReferenceCode: project.externalReferenceCode,
			projectRoleExternalReferenceCode: roleExternalReferenceCode,
			roleExternalReferenceCodes: selectedDesignations,
		});

		await Promise.all([mutate(), mutateInvitations()]);

		Liferay.Util.openToast({
			message: translate('invitation-successfully-sent'),
			title: translate('success'),
		});
	};

	const onSubmit = async (event: React.FormEvent) => {
		event.preventDefault();

		if (submittingRef.current) {
			return;
		}

		let hasError = false;

		if (!EMAIL_PATTERN.test(emailAddress.trim())) {
			setEmailError(translate('please-enter-a-valid-email-address'));
			hasError = true;
		}
		else if (existingInvitee?.type === 'projectMember') {
			setEmailError(
				translate('this-user-is-already-a-member-of-the-project')
			);
			hasError = true;
		}

		if (!accountMember && !givenName.trim()) {
			setGivenNameError(translate('please-enter-a-valid-first-name'));
			hasError = true;
		}

		if (!accountMember && !familyName.trim()) {
			setFamilyNameError(translate('please-enter-a-valid-last-name'));
			hasError = true;
		}

		if (!roleExternalReferenceCode) {
			setRoleError(translate('a-role-is-required'));
			hasError = true;
		}

		if (hasError) {
			return;
		}

		submittingRef.current = true;

		setIsSubmitting(true);

		try {
			if (accountMember) {
				await addAccountMember(accountMember.userId);
			}
			else {
				await sendInvitation();
			}

			onClose();
		}
		catch {
			await mutate().catch(() => undefined);

			Liferay.Util.openToast({
				message: translate(
					accountMember
						? 'unable-to-update-project-members'
						: 'unable-to-invite-project-member'
				),
				title: translate('error'),
				type: 'danger',
			});
		}
		finally {
			submittingRef.current = false;

			setIsSubmitting(false);
		}
	};

	return (
		<form id="invite-project-member" onSubmit={onSubmit}>
			<p className="text-neutral-7">
				{translate(
					'invite-a-new-member-to-this-project-they-will-be-added-as-an-account-member-once-they-accept-the-invitation'
				)}
			</p>

			<FieldBase
				errorMessage={emailError}
				label={translate('email-address')}
				required
			>
				<ClayInput
					onChange={(event) =>
						onEmailAddressChange(event.target.value)
					}
					placeholder={translate('name-example-com')}
					type="email"
					value={emailAddress}
				/>
			</FieldBase>

			{accountMember && (
				<p className="text-neutral-7">
					{i18n.sub(
						'x-is-already-a-member-of-this-account-they-will-be-added-to-this-project-without-an-invitation',
						[accountMember.name || accountMember.email]
					)}
				</p>
			)}

			{existingInvitee?.type === 'invitation' &&
				existingInvitee.sameProject && (
					<p className="text-neutral-7">
						{translate(
							'this-email-address-has-a-pending-invitation-to-this-account-the-invitation-will-include-this-project'
						)}
					</p>
				)}

			{!accountMember && (
				<>
					<FieldBase
						errorMessage={givenNameError}
						label={translate('first-name')}
						required
					>
						<ClayInput
							onChange={(event) => {
								setGivenNameError('');
								setGivenName(event.target.value);
							}}
							type="text"
							value={givenName}
						/>
					</FieldBase>

					<FieldBase
						errorMessage={familyNameError}
						label={translate('last-name')}
						required
					>
						<ClayInput
							onChange={(event) => {
								setFamilyNameError('');
								setFamilyName(event.target.value);
							}}
							type="text"
							value={familyName}
						/>
					</FieldBase>
				</>
			)}

			<FieldBase
				errorMessage={roleError}
				label={translate('role')}
				required
			>
				<PermissionsSelect
					availableDesignations={project.availableDesignations}
					designations={selectedDesignations}
					onRoleChange={(erc) => {
						setRoleError('');
						setRoleExternalReferenceCode(erc);
					}}
					onToggleDesignation={toggleDesignation}
					roleExternalReferenceCode={roleExternalReferenceCode}
				/>
			</FieldBase>

			<div className="d-flex justify-content-end mt-4">
				<Button
					className="mr-3"
					disabled={isSubmitting}
					displayType="secondary"
					onClick={onClose}
					type="button"
				>
					{translate('cancel')}
				</Button>

				<Button
					disabled={isSubmitting}
					isLoading={isSubmitting}
					type="submit"
				>
					{translate(
						accountMember ? 'add-to-project' : 'send-invitation'
					)}
				</Button>
			</div>
		</form>
	);
};

export default InviteProjectMemberModal;
