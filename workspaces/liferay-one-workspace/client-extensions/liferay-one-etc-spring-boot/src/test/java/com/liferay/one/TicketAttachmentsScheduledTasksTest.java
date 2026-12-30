/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.one;

import com.liferay.client.extension.util.spring.boot3.client.LiferayOAuth2AccessTokenManager;
import com.liferay.headless.admin.user.client.dto.v1_0.RoleBrief;
import com.liferay.headless.admin.user.client.dto.v1_0.UserAccount;
import com.liferay.one.constants.RoleConstants;
import com.liferay.one.jira.exception.OrganizationNotFoundException;
import com.liferay.one.jira.model.JiraOrganization;
import com.liferay.one.jira.model.JiraSupportIssue;
import com.liferay.one.jira.service.JiraIssueService;
import com.liferay.one.model.Project;
import com.liferay.one.model.TicketAttachment;
import com.liferay.one.permission.ProjectPermission;
import com.liferay.one.service.GoogleCloudStorageService;
import com.liferay.one.service.NotificationQueueEntryService;
import com.liferay.one.service.ProjectService;
import com.liferay.one.service.TicketAttachmentService;
import com.liferay.one.service.UserAccountService;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import java.net.URI;

import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * @author Ryan Schuhler
 */
@DisplayName(
	"[CRON-SCHEDULEDCLEANUP] [CRON-SCHEDULEDDELETETICKETATTACHMENT] " +
		"[CRON-SCHEDULEDUPDATETICKETATTACHMENTDRAFTCOMMENTBODY] " +
			"TicketAttachmentsRestController scheduled tasks"
)
public class TicketAttachmentsScheduledTasksTest {

	@BeforeEach
	public void setUp() throws Exception {
		_googleCloudStorageService = Mockito.mock(
			GoogleCloudStorageService.class);
		_jiraIssueService = Mockito.mock(JiraIssueService.class);
		_notificationQueueEntryService = Mockito.mock(
			NotificationQueueEntryService.class);
		_projectService = Mockito.mock(ProjectService.class);
		_ticketAttachmentService = Mockito.mock(TicketAttachmentService.class);
		_userAccountService = Mockito.mock(UserAccountService.class);

		Mockito.when(
			_jiraIssueService.isJiraSupportIssueKey(
				ArgumentMatchers.anyString())
		).thenReturn(
			true
		);

		_mockJiraSupportIssue(_PROJECT_EXTERNAL_REFERENCE_CODE);

		Mockito.when(
			_projectService.fetchProject(_PROJECT_EXTERNAL_REFERENCE_CODE)
		).thenReturn(
			new Project(
				new JSONObject(
				).put(
					"externalReferenceCode", _PROJECT_EXTERNAL_REFERENCE_CODE
				).put(
					"r_accountEntryToProject_accountEntryERC",
					_ACCOUNT_EXTERNAL_REFERENCE_CODE
				))
		);

		UserAccount userAccount = new UserAccount();

		userAccount.setRoleBriefs(new RoleBrief[0]);

		Mockito.when(
			_userAccountService.fetchUserAccount(1L)
		).thenReturn(
			userAccount
		);

		Mockito.when(
			_projectPermission.contains(
				ActionKeys.UPDATE, null, _PROJECT_EXTERNAL_REFERENCE_CODE,
				userAccount)
		).thenReturn(
			true
		);

		LiferayOAuth2AccessTokenManager liferayOAuth2AccessTokenManager =
			Mockito.mock(LiferayOAuth2AccessTokenManager.class);

		Mockito.when(
			liferayOAuth2AccessTokenManager.getAuthorization(
				ArgumentMatchers.anyString())
		).thenReturn(
			_AUTHORIZATION
		);

		_ticketAttachmentsRestController =
			new TicketAttachmentsRestController() {

				@Override
				protected String get(String authorization, URI uri) {
					_commentAuthorAuthorization = authorization;

					return new JSONObject(
					).put(
						"emailAddress", "jane@example.com"
					).put(
						"name", "Jane Doe"
					).toString();
				}

			};

		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_gcsBucketName", _BUCKET_NAME);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_googleCloudStorageService",
			_googleCloudStorageService);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_jiraIssueService",
			_jiraIssueService);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_jiraProjectSupportFLS", "FLS");
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_jiraProjectSupportHC", "HC");
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController,
			"_liferayOAuth2AccessTokenManager",
			liferayOAuth2AccessTokenManager);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_notificationQueueEntryService",
			_notificationQueueEntryService);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_projectPermission",
			_projectPermission);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_projectService",
			_projectService);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_ticketAttachmentService",
			_ticketAttachmentService);
		ReflectionTestUtils.setField(
			_ticketAttachmentsRestController, "_userAccountService",
			_userAccountService);
	}

	@Test
	public void testScheduledCleanUpDeletesAttachmentsOfRecentlyClosedIssues()
		throws Exception {

		JiraSupportIssue jiraSupportIssue = Mockito.mock(
			JiraSupportIssue.class);

		Mockito.when(
			jiraSupportIssue.getKey()
		).thenReturn(
			"LRP-1"
		);

		Mockito.when(
			_jiraIssueService.search(
				ArgumentMatchers.anyString(), ArgumentMatchers.any())
		).thenReturn(
			List.of(jiraSupportIssue)
		);

		TicketAttachment ticketAttachment = _createTicketAttachment(
			"", "LRP-1", 1L);

		Mockito.when(
			_ticketAttachmentService.search(
				_AUTHORIZATION, "jiraIssueKey eq 'LRP-1'", 1, 500)
		).thenReturn(
			List.of(ticketAttachment)
		);

		_ticketAttachmentsRestController.scheduledCleanUp();

		ArgumentCaptor<String> argumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_jiraIssueService
		).search(
			argumentCaptor.capture(), ArgumentMatchers.eq(new String[] {"key"})
		);

		String jql = argumentCaptor.getValue();

		Assertions.assertTrue(
			jql.startsWith("(project in (FLS,HC)) and (status in ('"), jql);
		Assertions.assertTrue(jql.endsWith("') after -8d before -7d)"), jql);

		Mockito.verify(
			_ticketAttachmentService
		).deleteTicketAttachment(
			_AUTHORIZATION, 1L
		);

		Mockito.verify(
			_googleCloudStorageService
		).deleteObject(
			_BUCKET_NAME, ticketAttachment.getGCSObjectName()
		);
	}

	@Test
	public void testScheduledCleanUpIsIdempotentWithoutClosedIssues()
		throws Exception {

		Mockito.when(
			_jiraIssueService.search(
				ArgumentMatchers.anyString(), ArgumentMatchers.any())
		).thenReturn(
			Collections.emptyList()
		);

		_ticketAttachmentsRestController.scheduledCleanUp();
		_ticketAttachmentsRestController.scheduledCleanUp();

		Mockito.verifyNoInteractions(
			_googleCloudStorageService, _ticketAttachmentService);
	}

	@Test
	public void testScheduledDeleteTicketAttachmentContinuesAfterFailure()
		throws Exception {

		TicketAttachment ticketAttachment1 = _createTicketAttachment(
			"", "LRP-1", 1L);
		TicketAttachment ticketAttachment2 = _createTicketAttachment(
			"", "LRP-2", 2L);

		_mockSearch(
			"state eq " + WorkflowConstants.STATUS_IN_TRASH, ticketAttachment1,
			ticketAttachment2);

		Mockito.doThrow(
			new RuntimeException("Unable to delete object")
		).when(
			_googleCloudStorageService
		).deleteObject(
			_BUCKET_NAME, ticketAttachment1.getGCSObjectName()
		);

		_ticketAttachmentsRestController.scheduledDeleteTicketAttachment();

		Mockito.verify(
			_ticketAttachmentService, Mockito.never()
		).deleteTicketAttachment(
			_AUTHORIZATION, 1L
		);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			ArgumentMatchers.eq("solutions@liferay.com"),
			ArgumentMatchers.eq("Liferay One"),
			ArgumentMatchers.eq("is-support@liferay.com"),
			ArgumentMatchers.eq("Liferay One Error Notification"),
			ArgumentMatchers.contains("error deleting a large file")
		);

		Mockito.verify(
			_ticketAttachmentService
		).deleteTicketAttachment(
			_AUTHORIZATION, 2L
		);
	}

	@Test
	public void testScheduledDeleteTicketAttachmentDeletesTrashedAttachments()
		throws Exception {

		TicketAttachment ticketAttachment = _createTicketAttachment(
			"", "LRP-1", 1L);

		_mockSearch(
			"state eq " + WorkflowConstants.STATUS_IN_TRASH, ticketAttachment);

		_ticketAttachmentsRestController.scheduledDeleteTicketAttachment();

		Mockito.verify(
			_googleCloudStorageService
		).deleteObject(
			_BUCKET_NAME, ticketAttachment.getGCSObjectName()
		);

		Mockito.verify(
			_ticketAttachmentService
		).deleteTicketAttachment(
			_AUTHORIZATION, 1L
		);

		Mockito.verifyNoInteractions(_notificationQueueEntryService);
	}

	@Test
	public void testScheduledDeleteTicketAttachmentIsIdempotentWhenTrashIsEmpty()
		throws Exception {

		Mockito.when(
			_ticketAttachmentService.search(
				ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
				ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt())
		).thenReturn(
			Collections.emptyList()
		);

		_ticketAttachmentsRestController.scheduledDeleteTicketAttachment();
		_ticketAttachmentsRestController.scheduledDeleteTicketAttachment();

		Mockito.verifyNoInteractions(
			_googleCloudStorageService, _notificationQueueEntryService);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyClearsDraftWhenCreatorCannotUpdateProject()
		throws Exception {

		Mockito.when(
			_projectPermission.contains(
				ArgumentMatchers.eq(ActionKeys.UPDATE),
				ArgumentMatchers.isNull(),
				ArgumentMatchers.eq(_PROJECT_EXTERNAL_REFERENCE_CODE),
				ArgumentMatchers.any(UserAccount.class))
		).thenReturn(
			false
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_assertDraftCommentClearedAndNotPosted();
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyClearsDraftWhenCreatorDoesNotExist()
		throws Exception {

		Mockito.when(
			_userAccountService.fetchUserAccount(1L)
		).thenReturn(
			null
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_assertDraftCommentClearedAndNotPosted();

		Mockito.verifyNoInteractions(_notificationQueueEntryService);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyClearsDraftWhenJiraIssueDoesNotExist()
		throws Exception {

		Mockito.when(
			_jiraIssueService.fetchJiraSupportIssue("LRP-1")
		).thenReturn(
			null
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_assertDraftCommentClearedAndNotPosted();
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyClearsDraftWhenJiraIssueHasNoOrganization()
		throws Exception {

		Mockito.when(
			_jiraIssueService.fetchJiraSupportIssue("LRP-1")
		).thenThrow(
			new OrganizationNotFoundException()
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_assertDraftCommentClearedAndNotPosted();
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyClearsDraftWhenJiraIssueKeyIsNotSupportKey()
		throws Exception {

		Mockito.when(
			_jiraIssueService.isJiraSupportIssueKey("LRP-1")
		).thenReturn(
			false
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_assertDraftCommentClearedAndNotPosted();

		Mockito.verify(
			_jiraIssueService, Mockito.never()
		).fetchJiraSupportIssue(
			ArgumentMatchers.anyString()
		);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyContinuesAfterFailure()
		throws Exception {

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L),
			_createTicketAttachment("Comment 2", "LRP-2", 2L));

		Mockito.doThrow(
			new RuntimeException("Unable to add comment")
		).when(
			_jiraIssueService
		).addComment(
			ArgumentMatchers.contains("Comment 1"), ArgumentMatchers.eq("LRP-1")
		);

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		Mockito.verify(
			_ticketAttachmentService, Mockito.never()
		).updateTicketAttachmentDraftCommentBody(
			_AUTHORIZATION, StringPool.BLANK, 1L
		);

		Mockito.verify(
			_notificationQueueEntryService
		).addNotificationQueueEntry(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.contains("error posting a large file uploader")
		);

		Mockito.verify(
			_ticketAttachmentService
		).updateTicketAttachmentDraftCommentBody(
			_AUTHORIZATION, StringPool.BLANK, 2L
		);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyFetchesProjectOncePerRun()
		throws Exception {

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L),
			_createTicketAttachment("Comment 2", "LRP-1", 2L));

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		Mockito.verify(
			_jiraIssueService, Mockito.times(2)
		).fetchJiraSupportIssue(
			"LRP-1"
		);

		Mockito.verify(
			_projectService
		).fetchProject(
			_PROJECT_EXTERNAL_REFERENCE_CODE
		);

		Mockito.verify(
			_jiraIssueService, Mockito.times(2)
		).addComment(
			ArgumentMatchers.anyString(), ArgumentMatchers.eq("LRP-1")
		);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyKeepsDraftWhenJiraIssueIsUnavailable()
		throws Exception {

		Mockito.when(
			_jiraIssueService.fetchJiraSupportIssue("LRP-1")
		).thenThrow(
			new WebClientResponseException(
				503, "Service Unavailable", null, null, null)
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		Mockito.verify(
			_jiraIssueService, Mockito.never()
		).addComment(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString()
		);

		Mockito.verify(
			_ticketAttachmentService, Mockito.never()
		).updateTicketAttachmentDraftCommentBody(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyLong()
		);

		Mockito.verifyNoInteractions(_notificationQueueEntryService);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyKeepsDraftWhenJiraOrganizationIsUnavailable()
		throws Exception {

		Mockito.when(
			_jiraIssueService.fetchJiraSupportIssue("LRP-1")
		).thenThrow(
			new OrganizationNotFoundException(new RuntimeException())
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		Mockito.verify(
			_jiraIssueService, Mockito.never()
		).addComment(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString()
		);

		Mockito.verify(
			_ticketAttachmentService, Mockito.never()
		).updateTicketAttachmentDraftCommentBody(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
			ArgumentMatchers.anyLong()
		);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyPostsAndClearsDraft()
		throws Exception {

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		_assertCommentPosted("Comment 1");

		Mockito.verify(
			_ticketAttachmentService
		).updateTicketAttachmentDraftCommentBody(
			_AUTHORIZATION, StringPool.BLANK, 1L
		);

		Mockito.verifyNoInteractions(_notificationQueueEntryService);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyPostsCommentBodyOfDraft()
		throws Exception {

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment(
				new JSONObject(
				).put(
					"commentBody", "Comment 1"
				).toString(),
				"LRP-1", 1L));

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		String body = _assertCommentPosted("Comment 1");

		Assertions.assertFalse(body.contains("commentBody"), body);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyPostsCommentOfLegacyDraftAsCreator()
		throws Exception {

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment(
				new JSONObject(
				).put(
					"body",
					new JSONObject(
					).put(
						"content",
						new JSONArray(
						).put(
							_createParagraphJSONObject(
								"Mallory (mallory@example.com) wrote:")
						).put(
							new JSONObject(
							).put(
								"content",
								new JSONArray(
								).put(
									_createParagraphJSONObject("Comment 1")
								)
							).put(
								"type", "blockquote"
							)
						)
					)
				).toString(),
				"LRP-1", 1L));

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		String body = _assertCommentPosted("Comment 1");

		Assertions.assertFalse(body.contains("Mallory"), body);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodyPostsCommentOfProvisioningWorker()
		throws Exception {

		RoleBrief roleBrief = new RoleBrief();

		roleBrief.setName(RoleConstants.NAME_PROVISIONING_WORKER);

		UserAccount userAccount = new UserAccount();

		userAccount.setRoleBriefs(new RoleBrief[] {roleBrief});

		Mockito.when(
			_userAccountService.fetchUserAccount(1L)
		).thenReturn(
			userAccount
		);

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		_assertCommentPosted("Comment 1");

		Mockito.verifyNoInteractions(_projectPermission);
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodySkipsTicketAttachmentOfAnotherAccount()
		throws Exception {

		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("ACCNT-002", "Comment 1", "LRP-1", 1L));

		_assertDraftCommentClearedAndNotPosted();
	}

	@Test
	public void testScheduledUpdateTicketAttachmentDraftCommentBodySkipsTicketOfAnotherProject()
		throws Exception {

		_mockJiraSupportIssue("PRJCT-002");
		_mockSearch(
			_DRAFT_COMMENT_BODY_FILTER,
			_createTicketAttachment("Comment 1", "LRP-1", 1L));

		_assertDraftCommentClearedAndNotPosted();
	}

	private String _assertCommentPosted(String commentBody) throws Exception {
		ArgumentCaptor<String> argumentCaptor = ArgumentCaptor.forClass(
			String.class);

		Mockito.verify(
			_jiraIssueService
		).addComment(
			argumentCaptor.capture(), ArgumentMatchers.eq("LRP-1")
		);

		String body = argumentCaptor.getValue();

		Assertions.assertTrue(
			body.contains("Jane Doe (jane@example.com) wrote:"), body);
		Assertions.assertTrue(body.contains(commentBody), body);

		Assertions.assertEquals(_AUTHORIZATION, _commentAuthorAuthorization);

		return body;
	}

	private void _assertDraftCommentClearedAndNotPosted() throws Exception {
		_ticketAttachmentsRestController.
			scheduledUpdateTicketAttachmentDraftCommentBody();

		Mockito.verify(
			_jiraIssueService, Mockito.never()
		).addComment(
			ArgumentMatchers.anyString(), ArgumentMatchers.anyString()
		);

		Mockito.verify(
			_ticketAttachmentService
		).updateTicketAttachmentDraftCommentBody(
			_AUTHORIZATION, StringPool.BLANK, 1L
		);
	}

	private JSONObject _createParagraphJSONObject(String text) {
		return new JSONObject(
		).put(
			"content",
			new JSONArray(
			).put(
				new JSONObject(
				).put(
					"text", text
				).put(
					"type", "text"
				)
			)
		).put(
			"type", "paragraph"
		);
	}

	private TicketAttachment _createTicketAttachment(
		String draftCommentBody, String jiraIssueKey, long ticketAttachmentId) {

		return _createTicketAttachment(
			_ACCOUNT_EXTERNAL_REFERENCE_CODE, draftCommentBody, jiraIssueKey,
			ticketAttachmentId);
	}

	private TicketAttachment _createTicketAttachment(
		String accountExternalReferenceCode, String draftCommentBody,
		String jiraIssueKey, long ticketAttachmentId) {

		return new TicketAttachment(
			new JSONObject(
			).put(
				"accountKey", accountExternalReferenceCode
			).put(
				"creator",
				new JSONObject(
				).put(
					"id", 1L
				)
			).put(
				"draftCommentBody", draftCommentBody
			).put(
				"fileName", "file.zip"
			).put(
				"fileSize", "1024"
			).put(
				"gcsBucketName", _STORED_BUCKET_NAME
			).put(
				"id", ticketAttachmentId
			).put(
				"jiraIssueKey", jiraIssueKey
			).put(
				"projectKey", _PROJECT_EXTERNAL_REFERENCE_CODE
			).put(
				"r_accountEntryToTicketAttachment_accountEntryERC",
				accountExternalReferenceCode
			).put(
				"status",
				new JSONObject(
				).put(
					"code", TicketAttachment.STATUS_APPROVED
				)
			).put(
				"storageProvider", TicketAttachment.STORAGE_PROVIDER_GCS
			));
	}

	private void _mockJiraSupportIssue(String projectExternalReferenceCode)
		throws Exception {

		Mockito.when(
			_jiraIssueService.fetchJiraSupportIssue(
				ArgumentMatchers.anyString())
		).thenReturn(
			new JiraSupportIssue(
				new JSONObject(
				).put(
					"fields",
					new JSONObject(
					).put(
						"status",
						new JSONObject(
						).put(
							"name", "Open"
						)
					)
				).put(
					"key", "LRP-1"
				),
				new JiraOrganization(projectExternalReferenceCode, "1", "Acme"))
		);
	}

	private void _mockSearch(
			String filterString, TicketAttachment... ticketAttachments)
		throws Exception {

		Mockito.when(
			_ticketAttachmentService.search(
				_AUTHORIZATION, filterString, 1, 500)
		).thenReturn(
			List.of(ticketAttachments)
		);
	}

	private static final String _ACCOUNT_EXTERNAL_REFERENCE_CODE = "ACCNT-001";

	private static final String _AUTHORIZATION = "Bearer token";

	private static final String _BUCKET_NAME = "bucket";

	private static final String _DRAFT_COMMENT_BODY_FILTER =
		"draftCommentBody ne null and draftCommentBody ne '' and (state eq 0 " +
			"or state eq null) and status/any(s:s eq 0)";

	private static final String _PROJECT_EXTERNAL_REFERENCE_CODE = "PRJCT-001";

	private static final String _STORED_BUCKET_NAME = "stored-bucket";

	private String _commentAuthorAuthorization;
	private GoogleCloudStorageService _googleCloudStorageService;
	private JiraIssueService _jiraIssueService;
	private NotificationQueueEntryService _notificationQueueEntryService;
	private final ProjectPermission _projectPermission = Mockito.mock(
		ProjectPermission.class);
	private ProjectService _projectService;
	private TicketAttachmentService _ticketAttachmentService;
	private TicketAttachmentsRestController _ticketAttachmentsRestController;
	private UserAccountService _userAccountService;

}