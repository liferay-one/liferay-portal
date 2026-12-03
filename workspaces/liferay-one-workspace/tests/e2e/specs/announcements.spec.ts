/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {expect, oneTest as test} from '../fixtures/oneTest';
import HeadlessAPI, {HeadlessPage} from '../utils/HeadlessAPI';
import {getSiteId, sitePath, uniqueName} from '../utils/environmentUtils';

type Announcement = {
	friendlyUrlPath: string;
	id: number;
	title: string;
};

const NEWER_DATE_PUBLISHED = '2002-03-04T12:00:00Z';

const NEWER_DATE_TEXT = 'March 4, 2002';

const OLDER_DATE_PUBLISHED = '2001-02-03T12:00:00Z';

const OLDER_DATE_TEXT = 'February 3, 2001';

async function addAnnouncement(
	adminAPI: HeadlessAPI,
	datePublished: string,
	siteId: number,
	title: string,
	taxonomyCategoryIds: number[] = []
): Promise<Announcement> {
	const {items: contentStructures} = await adminAPI.get<
		HeadlessPage<{id: number; name: string}>
	>(
		`/o/headless-delivery/v1.0/sites/${siteId}/content-structures?search=Announcement`
	);

	const contentStructure = contentStructures.find(
		({name}) => name === 'Announcement'
	);

	expect(contentStructure).toBeDefined();

	return adminAPI.post<Announcement>(
		`/o/headless-delivery/v1.0/sites/${siteId}/structured-contents`,
		{
			contentFields: [
				{
					contentFieldValue: {data: `<p>${title}</p>`},
					name: 'content',
				},
			],
			contentStructureId: contentStructure!.id,
			datePublished,
			taxonomyCategoryIds,
			title,
			viewableBy: 'Anyone',
		}
	);
}

test.describe('[FLOW-ANNOUNCEMENTS] announcement dates and order', () => {
	let newerAnnouncement: Announcement;
	let olderAnnouncement: Announcement;
	let taxonomyCategory: {id: number; name: string};
	let token: string;

	test.beforeEach(async ({adminAPI}) => {
		token = uniqueName('Announcement').replace(/\s+/g, '');

		const siteId = await getSiteId(adminAPI);

		const {items: taxonomyCategories} = await adminAPI.get<
			HeadlessPage<{id: number; name: string}>
		>(
			`/o/headless-admin-taxonomy/v1.0/sites/${siteId}/taxonomy-categories?pageSize=1`
		);

		expect(taxonomyCategories).toHaveLength(1);

		taxonomyCategory = taxonomyCategories[0];

		olderAnnouncement = await addAnnouncement(
			adminAPI,
			OLDER_DATE_PUBLISHED,
			siteId,
			`${token} Older`
		);
		newerAnnouncement = await addAnnouncement(
			adminAPI,
			NEWER_DATE_PUBLISHED,
			siteId,
			`${token} Newer`,
			[taxonomyCategory.id]
		);
	});

	test.afterEach(async ({adminAPI}) => {
		for (const announcement of [newerAnnouncement, olderAnnouncement]) {
			if (announcement) {
				await adminAPI.deleteIfExists(
					`/o/headless-delivery/v1.0/structured-contents/${announcement.id}`
				);
			}
		}
	});

	test('[FLOW-ANNOUNCEMENTS] the announcements page lists the newest first with the full publish date', async ({
		page,
	}) => {
		await expect(async () => {
			await page.goto(
				sitePath(
					`/support/announcements?q=${encodeURIComponent(token)}`
				)
			);

			await expect(
				page.getByRole('heading', {level: 5, name: new RegExp(token)})
			).toHaveText([newerAnnouncement.title, olderAnnouncement.title]);
		}).toPass();

		const cards = page.getByRole('listitem').filter({hasText: token});

		await expect(cards.nth(0)).toContainText(NEWER_DATE_TEXT);
		await expect(cards.nth(1)).toContainText(OLDER_DATE_TEXT);
	});

	test('[FLOW-ANNOUNCEMENTS] the announcements page shows the category of each announcement', async ({
		page,
	}) => {
		const card = page
			.getByRole('listitem')
			.filter({hasText: newerAnnouncement.title});

		await expect(async () => {
			await page.goto(
				sitePath(
					`/support/announcements?q=${encodeURIComponent(token)}`
				)
			);

			await expect(card).toBeVisible();
		}).toPass();

		await expect(card).toContainText(taxonomyCategory.name);
	});

	test('[FLOW-ANNOUNCEMENTS] the announcements page lists the oldest first when sorted by oldest', async ({
		page,
	}) => {
		await expect(async () => {
			await page.goto(
				sitePath(
					`/support/announcements?q=${encodeURIComponent(token)}&sort=${encodeURIComponent('publishDate+')}`
				)
			);

			await expect(
				page.getByRole('heading', {level: 5, name: new RegExp(token)})
			).toHaveText([olderAnnouncement.title, newerAnnouncement.title]);
		}).toPass();

		const cards = page.getByRole('listitem').filter({hasText: token});

		await expect(cards.nth(0)).toContainText(OLDER_DATE_TEXT);
		await expect(cards.nth(1)).toContainText(NEWER_DATE_TEXT);
	});

	test('[FLOW-ANNOUNCEMENTS] the announcement page shows the full publish date', async ({
		page,
	}) => {
		await page.goto(sitePath(`/w/${olderAnnouncement.friendlyUrlPath}`));

		await expect(
			page.getByRole('heading', {name: olderAnnouncement.title})
		).toBeVisible();

		await expect(
			page.getByText(OLDER_DATE_TEXT, {exact: true})
		).toBeVisible();
	});
});

test('[FLOW-ANNOUNCEMENTS] the home page announcement cards show the full publish date', async ({
	adminAPI,
	page,
}) => {
	const datePublished = new Date(Date.now() - 60_000);

	const announcement = await addAnnouncement(
		adminAPI,
		datePublished.toISOString(),
		await getSiteId(adminAPI),
		uniqueName('Announcement')
	);

	try {
		const card = page
			.getByRole('link')
			.filter({hasText: announcement.title});

		await expect(async () => {
			await page.goto(sitePath('/home'));

			await expect(card).toBeVisible();
		}).toPass();

		await expect(card).toContainText(
			datePublished.toLocaleDateString('en-US', {
				day: 'numeric',
				month: 'long',
				timeZone: 'UTC',
				year: 'numeric',
			})
		);
	}
	finally {
		await adminAPI.deleteIfExists(
			`/o/headless-delivery/v1.0/structured-contents/${announcement.id}`
		);
	}
});
