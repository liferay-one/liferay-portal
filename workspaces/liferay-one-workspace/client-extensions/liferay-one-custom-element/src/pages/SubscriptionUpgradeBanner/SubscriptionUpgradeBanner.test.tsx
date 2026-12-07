/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {SWRConfig} from 'swr';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {useOneContext} from '~/context/OneContextProvider';
import {useUserProjects} from '~/pages/MyAccount/Projects/hooks/useUserProjects';
import {Liferay} from '~/services/liferay/liferay';
import {UserAccountModel} from '~/services/models/UserAccountModel';
import ProjectMemberships from '~/services/objects/ProjectMemberships';
import Projects from '~/services/spring-boot/Projects';
import {SubscriptionUpgradeType} from '~/types/SubscriptionUpgradeType';

import SubscriptionUpgradeBanner from './SubscriptionUpgradeBanner';

import type {UserAccount} from '~/types/accounts';
import type {SubscriptionUpgrade} from '~/types/subscriptionUpgrade';

vi.hoisted(() => {
	const liferay = (
		window as unknown as {Liferay: {Util: Record<string, unknown>}}
	).Liferay;

	liferay.Util.LocalStorage = {
		getItem: (key: string) => localStorage.getItem(key),
		removeItem: (key: string) => localStorage.removeItem(key),
		setItem: (key: string, value: string) =>
			localStorage.setItem(key, value),
	};
});

vi.mock('~/context/OneContextProvider', () => ({
	useOneContext: vi.fn(),
}));

vi.mock('~/pages/MyAccount/Projects/hooks/useUserProjects', () => ({
	useUserProjects: vi.fn(),
}));

vi.mock('~/services/objects/ProjectMemberships', () => ({
	default: {getProjectMemberships: vi.fn()},
}));

vi.mock('~/services/spring-boot/Projects', () => ({
	default: {getSubscriptionUpgrades: vi.fn()},
}));

vi.mock('~/utils/siteUtils', () => ({
	getSiteURL: () => '/web/one',
}));

const ACCOUNT_ID = 7;

const USER_ID = '11';

let userId = USER_ID;

const aiHubStudioUpgrade: SubscriptionUpgrade = {
	contractEndDate: '2027-06-10',
	currentSkuExternalReferenceCode: 'PLAN-ACTIVATE',
	key: 'ai-hub-studio',
	targetProduct: 'AI Hub Studio',
	targetProductId: 4321,
	targetSkuExternalReferenceCode: 'PLAN-STUDIO',
	type: SubscriptionUpgradeType.AI_HUB_TIER,
};

const cmpAddOnUpgrade: SubscriptionUpgrade = {
	contractEndDate: '2027-06-10',
	currentSkuExternalReferenceCode: 'DXP-SUBSCRIPTION',
	key: 'liferay-platform-cmp',
	targetProduct: 'Liferay Platform CMP',
	targetProductId: 1234,
	targetSkuExternalReferenceCode: 'CMP-ADD-ON',
	type: SubscriptionUpgradeType.CMP_ADD_ON,
};

const commerceContext = Liferay.CommerceContext;
const themeDisplay = Liferay.ThemeDisplay;

function mockSignedIn(signedIn: boolean) {
	Liferay.ThemeDisplay = new Proxy(themeDisplay, {
		get: (target, property, receiver) =>
			property === 'getUserId'
				? () => userId
				: property === 'isSignedIn'
					? () => signedIn
					: Reflect.get(target, property, receiver),
	});
}

function mockAccountRoles(...roleNames: string[]) {
	vi.mocked(useOneContext).mockReturnValue({
		userAccountModel: new UserAccountModel({
			accountBriefs: [
				{
					externalReferenceCode: 'ACCNT-1',
					id: ACCOUNT_ID,
					name: 'Acme',
					roleBriefs: roleNames.map((name, index) => ({
						id: index + 1,
						name,
					})),
				},
			],
			roleBriefs: [],
		} as unknown as UserAccount),
	} as unknown as ReturnType<typeof useOneContext>);
}

function mockProjectAdminMemberships(
	...projectExternalReferenceCodes: string[]
) {
	vi.mocked(ProjectMemberships.getProjectMemberships).mockResolvedValue({
		items: projectExternalReferenceCodes.map(
			(projectExternalReferenceCode) => ({
				r_projectToProjectMembership_c_projectERC:
					projectExternalReferenceCode,
			})
		),
	} as Awaited<ReturnType<typeof ProjectMemberships.getProjectMemberships>>);
}

function mockProjects(...projectExternalReferenceCodes: string[]) {
	mockProjectsLoading(false, ...projectExternalReferenceCodes);
}

function mockProjectsLoading(
	loading: boolean,
	...projectExternalReferenceCodes: string[]
) {
	vi.mocked(useUserProjects).mockReturnValue({
		accountProjects: [],
		hasAccountProjects: !!projectExternalReferenceCodes.length,
		loading,
		projects: projectExternalReferenceCodes.map(
			(externalReferenceCode, index) => ({
				externalReferenceCode,
				id: index + 1,
				member: true,
				name: externalReferenceCode,
			})
		),
	});
}

function mockSubscriptionUpgrades(
	subscriptionUpgradesByProject: Record<string, SubscriptionUpgrade[]>
) {
	vi.mocked(Projects.getSubscriptionUpgrades).mockImplementation(
		async (projectExternalReferenceCode) => {
			const subscriptionUpgrades =
				subscriptionUpgradesByProject[projectExternalReferenceCode];

			if (!subscriptionUpgrades) {
				throw new Error('Unable to get subscription upgrades');
			}

			return subscriptionUpgrades;
		}
	);
}

function renderBanner() {
	return render(
		<SWRConfig value={{dedupingInterval: 0, provider: () => new Map()}}>
			<SubscriptionUpgradeBanner />
		</SWRConfig>
	);
}

describe('[HOOK-SUBSCRIPTIONUPGRADEBANNER-USEAIHUBSTUDIOUPGRADE] SubscriptionUpgradeBanner', () => {
	beforeEach(() => {
		localStorage.clear();

		userId = USER_ID;

		Liferay.CommerceContext = {
			...commerceContext,
			account: {accountId: ACCOUNT_ID, accountName: 'Acme'},
		};
		mockAccountRoles('Account Administrator');
		mockSignedIn(true);

		Liferay.Util.navigate = vi.fn();
	});

	afterEach(() => {
		Liferay.CommerceContext = commerceContext;
		Liferay.ThemeDisplay = themeDisplay;

		vi.clearAllMocks();
	});

	it('shows the banner when a project can move from Activate to Studio', async () => {
		mockProjects('PRJCT-1', 'PRJCT-2');
		mockSubscriptionUpgrades({
			'PRJCT-1': [],
			'PRJCT-2': [aiHubStudioUpgrade],
		});

		renderBanner();

		expect(await screen.findByText('AI Hub Studio')).toBeInTheDocument();
		expect(
			screen.getByText(
				'Your platform just got smarter. Try our new AI Hub and see how Liferay agents can supercharge your Digital Experiences.'
			)
		).toBeInTheDocument();
		expect(Projects.getSubscriptionUpgrades).toHaveBeenCalledWith(
			'PRJCT-1'
		);
		expect(Projects.getSubscriptionUpgrades).toHaveBeenCalledWith(
			'PRJCT-2'
		);
	});

	it('opens the AI Hub upgrade flow of the eligible project', async () => {
		mockProjects('PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [aiHubStudioUpgrade]});

		renderBanner();

		await userEvent.click(
			await screen.findByRole('button', {name: /Begin Trial/})
		);

		expect(Liferay.Util.navigate).toHaveBeenCalledWith(
			'/web/one/product-purchase?accountExternalReferenceCode=ACCNT-1&currentProductExternalReferenceCode=&productId=4321&projectExternalReferenceCode=PRJCT-1&subscriptionUpgradeKey=ai-hub-studio&upgradeType=ai-hub&returnTo=home#/'
		);
	});

	it('shows the banner to an Account Buyer', async () => {
		mockAccountRoles('Account Buyer');
		mockProjects('PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [aiHubStudioUpgrade]});

		renderBanner();

		expect(await screen.findByText('AI Hub Studio')).toBeInTheDocument();
	});

	it('shows the banner to the Project Admin of a project', async () => {
		mockAccountRoles('Account Member');
		mockProjectAdminMemberships('PRJCT-2');
		mockSubscriptionUpgrades({'PRJCT-2': [aiHubStudioUpgrade]});

		renderBanner();

		expect(await screen.findByText('AI Hub Studio')).toBeInTheDocument();

		const params = new URLSearchParams(
			vi.mocked(ProjectMemberships.getProjectMemberships).mock.calls[0][0]
		);

		expect(params.get('filter')).toContain(
			"roleExternalReferenceCode eq 'C_PROJECT_ADMIN'"
		);
		expect(params.get('filter')).toContain(
			`r_userToProjectMembership_userId eq '${USER_ID}'`
		);
		expect(Projects.getSubscriptionUpgrades).toHaveBeenCalledTimes(1);
		expect(Projects.getSubscriptionUpgrades).toHaveBeenCalledWith(
			'PRJCT-2'
		);
		expect(useUserProjects).not.toHaveBeenCalled();
	});

	it('asks for no upgrades and reads no account projects when the user has no upgrade role', async () => {
		mockAccountRoles('Account Member');
		mockProjectAdminMemberships();
		mockProjects('PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [aiHubStudioUpgrade]});

		const {container} = renderBanner();

		await vi.waitFor(() =>
			expect(ProjectMemberships.getProjectMemberships).toHaveBeenCalled()
		);
		await new Promise((resolve) => setTimeout(resolve, 50));

		expect(container).toBeEmptyDOMElement();
		expect(Projects.getSubscriptionUpgrades).not.toHaveBeenCalled();
		expect(useUserProjects).not.toHaveBeenCalled();
	});

	it('stops asking once a batch of projects finds an upgrade', async () => {
		mockProjects(
			'PRJCT-1',
			'PRJCT-2',
			'PRJCT-3',
			'PRJCT-4',
			'PRJCT-5',
			'PRJCT-6',
			'PRJCT-7'
		);
		mockSubscriptionUpgrades({
			'PRJCT-1': [aiHubStudioUpgrade],
			'PRJCT-2': [],
			'PRJCT-3': [],
			'PRJCT-4': [],
			'PRJCT-5': [],
			'PRJCT-6': [],
			'PRJCT-7': [],
		});

		renderBanner();

		expect(await screen.findByText('AI Hub Studio')).toBeInTheDocument();
		expect(Projects.getSubscriptionUpgrades).toHaveBeenCalledTimes(5);
		expect(Projects.getSubscriptionUpgrades).not.toHaveBeenCalledWith(
			'PRJCT-6'
		);
	});

	it('finds an upgrade in a later batch of projects', async () => {
		mockProjects(
			'PRJCT-1',
			'PRJCT-2',
			'PRJCT-3',
			'PRJCT-4',
			'PRJCT-5',
			'PRJCT-6'
		);
		mockSubscriptionUpgrades({
			'PRJCT-1': [],
			'PRJCT-2': [],
			'PRJCT-3': [],
			'PRJCT-4': [],
			'PRJCT-5': [],
			'PRJCT-6': [aiHubStudioUpgrade],
		});

		renderBanner();

		expect(await screen.findByText('AI Hub Studio')).toBeInTheDocument();
		expect(Projects.getSubscriptionUpgrades).toHaveBeenCalledTimes(6);
	});

	it('keeps the dismissal of one user from hiding the banner for another user', async () => {
		mockProjects('PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [aiHubStudioUpgrade]});

		const {unmount} = renderBanner();

		await userEvent.click(
			await screen.findByRole('button', {name: 'Close'})
		);

		unmount();

		userId = '12';

		renderBanner();

		expect(await screen.findByText('AI Hub Studio')).toBeInTheDocument();
	});

	it('asks for no upgrades while the projects load', async () => {
		mockProjectsLoading(true, 'PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [aiHubStudioUpgrade]});

		const {container} = renderBanner();

		await new Promise((resolve) => setTimeout(resolve, 50));

		expect(container).toBeEmptyDOMElement();
		expect(Projects.getSubscriptionUpgrades).not.toHaveBeenCalled();
	});

	it('stays hidden after the user closes it', async () => {
		mockProjects('PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [aiHubStudioUpgrade]});

		const {unmount} = renderBanner();

		await userEvent.click(
			await screen.findByRole('button', {name: 'Close'})
		);

		expect(screen.queryByText('AI Hub Studio')).not.toBeInTheDocument();

		unmount();

		vi.mocked(Projects.getSubscriptionUpgrades).mockClear();

		renderBanner();

		await new Promise((resolve) => setTimeout(resolve, 50));

		expect(screen.queryByText('AI Hub Studio')).not.toBeInTheDocument();
		expect(Projects.getSubscriptionUpgrades).not.toHaveBeenCalled();
	});

	it('shows the banner when another project fails to answer', async () => {
		mockProjects('PRJCT-FAILING', 'PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [aiHubStudioUpgrade]});

		renderBanner();

		expect(await screen.findByText('AI Hub Studio')).toBeInTheDocument();
	});

	it('renders nothing when no project can move to Studio', async () => {
		mockProjects('PRJCT-1');
		mockSubscriptionUpgrades({'PRJCT-1': [cmpAddOnUpgrade]});

		const {container} = renderBanner();

		await vi.waitFor(() =>
			expect(Projects.getSubscriptionUpgrades).toHaveBeenCalled()
		);

		expect(container).toBeEmptyDOMElement();
	});

	it('asks for no upgrades when the account has no projects', () => {
		mockProjects();

		const {container} = renderBanner();

		expect(container).toBeEmptyDOMElement();
		expect(Projects.getSubscriptionUpgrades).not.toHaveBeenCalled();
	});

	it('renders nothing for a guest', () => {
		mockSignedIn(false);

		mockProjects('PRJCT-1');

		const {container} = renderBanner();

		expect(container).toBeEmptyDOMElement();
		expect(useUserProjects).not.toHaveBeenCalled();
	});
});
