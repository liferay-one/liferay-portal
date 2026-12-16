/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {expect, oneTest as test} from '../fixtures/oneTest';
import HeadlessAPI, {HeadlessPage} from '../utils/HeadlessAPI';
import {ACCOUNT_ERC, uniqueName} from '../utils/environmentUtils';
import {
	TemporaryMember,
	clickDropdownItemBesideCheckbox,
	createTemporaryMember,
	deleteTemporaryMember,
	expectToast,
	gotoMyAccount,
	tableRow,
} from '../utils/myAccountUtils';

const APPLICATION_KEYS = ['cd', 'monitoring', 'tasks', 'viewer'];

async function addOktaGroupProperties(adminAPI: HeadlessAPI) {
	const account = await adminAPI.getAccountByERC(ACCOUNT_ERC);

	const propertyIds: number[] = [];

	for (const applicationKey of APPLICATION_KEYS) {
		const property = await adminAPI.post<{id: number}>('/o/c/properties', {
			name: `cloud-native:okta-group:${applicationKey}`,
			r_accountEntryToProperty_accountEntryId: account.id,
			value: `00ge2e${applicationKey}`,
		});

		propertyIds.push(property.id);
	}

	return propertyIds;
}

async function deleteProperties(adminAPI: HeadlessAPI, propertyIds: number[]) {
	for (const propertyId of propertyIds) {
		await adminAPI.deleteIfExists(`/o/c/properties/${propertyId}`);
	}
}

async function getAccountRoleNames(adminAPI: HeadlessAPI, userId: number) {
	const userAccount = await adminAPI.get<{
		accountBriefs?: {
			externalReferenceCode: string;
			roleBriefs?: {name: string}[];
		}[];
	}>(`/o/headless-admin-user/v1.0/user-accounts/${userId}`);

	return (
		userAccount.accountBriefs
			?.find(
				({externalReferenceCode}) =>
					externalReferenceCode === ACCOUNT_ERC
			)
			?.roleBriefs?.map(({name}) => name) ?? []
	);
}

test.describe('[ROUTE-MY-ACCOUNT-ACCOUNT-MEMBERS] CNE applications', () => {
	test.describe.configure({mode: 'serial'});

	test('[FLOW-ACCOUNT-TEAM-MEMBERS] [ROUTE-MY-ACCOUNT-ACCOUNT-MEMBERS] shows the CNE applications only with CNE groups and grants and revokes one', async ({
		adminAPI,
		page,
		signIn,
	}) => {
		let member: TemporaryMember | undefined;
		let propertyIds: number[] = [];

		try {
			member = await createTemporaryMember(adminAPI, [ACCOUNT_ERC]);

			await signIn('ACCOUNT_ADMIN');

			const row = tableRow(page, member.email);

			const gotoMember = async () => {
				await gotoMyAccount(page, `${ACCOUNT_ERC}/account-members`);

				await page
					.locator('#account-members-search')
					.fill(member!.email);
			};

			const openEditPermissions = async () => {
				await row
					.getByRole('button', {name: 'Manage User Options'})
					.click();

				await page
					.getByRole('menuitem', {name: 'Edit Permissions'})
					.click();

				await page
					.locator('#edit-permissions .account-members-roles-trigger')
					.click();
			};

			const menu = page.locator('.account-members-roles-menu');

			await gotoMember();

			await openEditPermissions();

			await expect(menu.getByText('CNE Applications')).toHaveCount(0);

			propertyIds = await addOktaGroupProperties(adminAPI);

			await page.reload();

			await gotoMember();

			await openEditPermissions();

			await expect(menu.getByText('CNE Applications')).toBeVisible();

			await expect(menu.getByText(/cne-/)).toHaveCount(0);

			await clickDropdownItemBesideCheckbox(
				menu
					.locator('.dropdown-item')
					.filter({hasText: /^Continuous Delivery$/})
			);

			await page.keyboard.press('Escape');

			await page.getByRole('button', {name: 'Save Changes'}).click();

			await expectToast(page, 'Permissions successfully updated.');

			await expect(row).toContainText('Continuous Delivery');

			expect(
				await getAccountRoleNames(adminAPI, member.userId)
			).toContain('CNE Continuous Delivery');

			await openEditPermissions();

			await clickDropdownItemBesideCheckbox(
				menu
					.locator('.dropdown-item')
					.filter({hasText: /^Continuous Delivery$/})
			);

			await page.keyboard.press('Escape');

			await page.getByRole('button', {name: 'Save Changes'}).click();

			await expectToast(page, 'Permissions successfully updated.');

			await expect(row).not.toContainText('Continuous Delivery');

			expect(
				await getAccountRoleNames(adminAPI, member.userId)
			).not.toContain('CNE Continuous Delivery');
		}
		finally {
			await deleteTemporaryMember(adminAPI, member);

			await deleteProperties(adminAPI, propertyIds);
		}
	});

	test('[FLOW-ACCOUNT-TEAM-MEMBERS] [ROUTE-MY-ACCOUNT-ACCOUNT-MEMBERS] invites a member with one CNE application', async ({
		adminAPI,
		page,
		signIn,
	}) => {
		const name = uniqueName('Invitee');

		const emailAddress = `${name
			.toLowerCase()
			.replace(/[^a-z0-9]+/g, '.')}@example.com`;

		let propertyIds: number[] = [];

		try {
			propertyIds = await addOktaGroupProperties(adminAPI);

			await signIn('ACCOUNT_ADMIN');

			await gotoMyAccount(page, `${ACCOUNT_ERC}/account-members`);

			await page.getByRole('button', {name: 'Invite Member'}).click();

			const form = page.locator('#invite-member');

			await form.locator('input[name="invites.0.givenName"]').fill(name);
			await form
				.locator('input[name="invites.0.familyName"]')
				.fill('E2E');
			await form
				.locator('input[name="invites.0.emailAddress"]')
				.fill(emailAddress);

			await form.locator('.account-members-roles-trigger').click();

			const menu = page.locator('.account-members-roles-menu');

			await expect(menu.getByText('CNE Applications')).toBeVisible();

			await clickDropdownItemBesideCheckbox(
				menu.locator('.dropdown-item').filter({hasText: /^Tasks$/})
			);

			await page.keyboard.press('Escape');

			await expect(
				form.locator('.account-members-roles-trigger')
			).toContainText('Tasks');

			await page.getByRole('button', {name: 'Send Invitation'}).click();

			await expectToast(page, 'Invitation successfully sent.');

			await page.locator('#account-members-search').fill(emailAddress);

			const row = tableRow(page, emailAddress);

			await expect(row).toContainText('Invited');

			await expect(row).toContainText('Tasks');

			const {items} = await adminAPI.get<
				HeadlessPage<{roleExternalReferenceCodes: string}>
			>(
				`/o/c/accountinvitations?filter=${encodeURIComponent(
					`emailAddress eq '${emailAddress}'`
				)}`
			);

			expect(items[0].roleExternalReferenceCodes).toContain(
				'C_CNE_TASKS'
			);
		}
		finally {
			const {items} = await adminAPI.get<HeadlessPage<{id: number}>>(
				`/o/c/accountinvitations?filter=${encodeURIComponent(
					`emailAddress eq '${emailAddress}'`
				)}`
			);

			for (const {id} of items) {
				await adminAPI.deleteIfExists(`/o/c/accountinvitations/${id}`);
			}

			await deleteProperties(adminAPI, propertyIds);
		}
	});
});
