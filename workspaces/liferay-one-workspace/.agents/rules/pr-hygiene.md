# PR Hygiene

These rules come directly from Brian's PR feedback. Violations result in immediate rejection.

## Scope: One Workspace, One PR

A PR must not touch files from a workspace other than the one the ticket describes. Brian explicitly rejected a PR for including `clarity-solution-workspace` changes in what should have been a `liferay-one-workspace`-only PR.

Before sending a PR, verify:

```bash
git diff origin/master-temp --name-only
```

If any files outside the intended workspace appear, remove them before sending.

## No Merge Conflicts

Never send a PR that has merge conflicts. Brian immediately closes them with the comment "conflicts". Rebase or merge first, verify the branch is clean, then resend.

## Reference Upstream Merges

When your work depends on a PR that was already merged upstream by Brian, your PR must include or reference those merged commits. If Brian merged a dependency, rebase onto the latest `liferay-one/master-temp` before sending your PR so the upstream commits are included.

## Commit Messages Must Have a Jira Ticket

Every commit message must reference a valid Jira ticket (LPD-12345, LRSD-12345, etc.). The CI bot automatically closes PRs where any commit is missing this reference.

Valid prefixes: `BLADE`, `CLDSVCS`, `COMMERCE`, `IDE`, `ISOPS`, `ISSD`, `ISSUP`, `LCD`, `LOOP`, `LPD`, `LPS`, `LRAC`, `LRCI`, `LRDOCS`, `LRIS`, `LRQA`, `LRSD`, `OAUTH2`, `POSHI`, `RELEASE`, `SYNC`, `TR`.

## One Ticket Per PR

PRs should address a single Jira ticket. If your fix actually addresses a different problem from the stated ticket, use the correct ticket or create a new one.

## Format and Build Before Every Commit

Run the `format-source` skill and then the `one-format` skill before each commit, not only before the PR. `format-source` runs the Liferay source formatter. `one-format` also runs ESLint and Prettier, on the custom element, the site initializer JSON, and the Playwright tests. Commit the changes that they make to your files.

The formatters also list the problems that they cannot fix, such as a line over 80 columns or a string concatenation. Fix each problem in a file that your commit changes. A problem in a file that your commit does not change is not yours to fix.

The formatter changes each file in the workspace that does not pass, including files that your ticket does not change. Run `git status` before and after the formatters. Do not commit a file that the formatter changed only because `master-temp` already failed the check. Leave it out, or tell the person you work for about it.

Code that is committed without the formatter makes the formatter change those files on every later branch. Each developer then gets changes that do not belong to their ticket.

After the formatters, build each client extension that the commit changes, and deploy it to the local environment with the `one-deploy` skill. The formatters can change the code, so build after them, not before. Commit only when the build has no compile errors, the tests of that client extension pass, and the deployed client extension starts.

## Fix Every Finding of the Portal Reviewer

The portal reviewer, `pr-reviewer/review.sh` at the root of the repository, checks a change against the numbered rules in `pr-reviewer/rules`. These rules are the review checklist of the repository, and the `/pr-check` skill runs the same script. Run it after the formatters and before each PR. Before the first commit, review the staged files:

```bash
"$(git rev-parse --show-toplevel)/pr-reviewer/review.sh" --json --staged
```

After the commits, review the branch:

```bash
"$(git rev-parse --show-toplevel)/pr-reviewer/review.sh" --json "$(git merge-base HEAD liferay-one/master-temp)..HEAD"
```

Fix each finding. A fix that starts with `Verify:` is a fix that the reviewer is not sure about. Read the rule file `pr-reviewer/rules/<rule>-*.md` and the code at the line, and apply the fix when the rule applies to that code. Then run the reviewer again on the files that you changed.

Do not dismiss a finding for one of these reasons:

- The sibling methods or files do the same thing. Old code that breaks a rule is not a reason for new code to break it.
- An earlier conversation discussed the same code. A conversation about a name or a design is not a decision about a rule. Only the person you work for can decide to keep code that a rule flags.
- A part of the rule conflicts with a workspace rule. Leave out that part and apply the rest. For example, rule 614 puts a comment line such as `// Baz` before a short test case, and [`no-comments.md`](./no-comments.md) forbids that comment. Add the case to the existing test method with no comment.

A finding does not apply in two cases only: the rule file itself excludes the code, or the reviewer ends the fix with `SourceFormatter is authoritative` and the fix fails SourceFormatter. When you cannot fix a finding, or you think that it does not apply, stop and tell the person you work for. Give the rule, the file and the line, the fix that the reviewer gives, and your reason. Let that person decide. Report each finding and what you did with it. Include the findings that you fixed.

## Tests, Docs, and Agent Files Go in Their Own Commits

A branch can hold four kinds of change: code, tests, docs, and agent files. Each commit holds one kind only. A branch that changes behavior has at least two commits. The first commit holds the code. The next commit holds the tests for that code. When the branch also changes docs or agent files, each of those kinds goes in a commit of its own after the tests.

A test file is one of these:

- A Vitest file, `*.test.ts` or `*.test.tsx`, in a client extension.
- A JUnit file under `src/test/` in a client extension.
- Any file under `tests/`, which includes the Playwright specs, their utilities, and the `tests/plan/*.md` rows.

A doc file is one of these:

- Any file under `specs/`. The `specs/` files are requirements, not tests, and they are not code.
- Any other Markdown file, such as a `README.md`, that is not a test file or an agent file.

An agent file is any file under `.agents/` or `.claude/`. These include the rules, the skills and their scripts, `AGENTS.md`, and `liferay-managed-rules.md`. A skill script is an agent file, not code, so it goes in the agent commit with its `SKILL.md`.

Every other file is code.

Title each commit for what it does. Title the test commit for the behavior that it proves, for example `LPD-12345 Test that a cloud contact designation stays on its own project`. Title the docs commit for the change to the docs, for example `LPD-12345 Document the cloud contact designation rule`. A test, docs, or agent commit has no body unless the title does not explain the change.

Run this check before you send the PR. It prints each commit that mixes two or more kinds of change:

```bash
for SHA in $(git rev-list liferay-one/master-temp..HEAD); do
	KINDS=$(
		git show --format= --name-only --relative "${SHA}" | while read -r FILE; do
			if [[ ${FILE} =~ ^(\.agents|\.claude)/ ]]; then
				echo agent
			elif [[ ${FILE} =~ \.test\.tsx?$|/src/test/|^tests/ ]]; then
				echo test
			elif [[ ${FILE} =~ ^specs/|\.md$ ]]; then
				echo docs
			else
				echo code
			fi
		done | sort --unique | wc --lines
	)

	if [[ ${KINDS} -gt 1 ]]; then
		git log --format='%h %s' -1 "${SHA}"
	fi
done
```

To split a mixed commit, reset it with `git reset --soft HEAD~1`. Unstage every file that is not code, and commit the code with the original message. Then stage the test files and commit them. Do the same for the doc files, and then for the agent files. Stage files by name, not with `git add -A`, because the working tree can hold edits that do not belong to any of these commits.

A rebase can mix kinds in a commit that was clean. A `fixup` or `squash` in the todo list merges one commit into the commit above it, whatever kind each holds. On LPD-115566, a fixup merged an agent commit into the docs commit. Run the check again after every rebase that squashes a commit.

## Keep the Visuals Current

The pages in `tools/visuals/` are built from the code, and some of their input is written by hand: object domains, audit findings, the order to entitlement narrative, and the endpoints flagged by the audit. A change to the code can make that input wrong. `yarn viz:check` finds each place.

Run `yarn viz:check` before you send the PR. It must exit 0. These changes are the usual cause of a problem:

| Change | File to update |
| --- | --- |
| Add, rename, or remove an object, field, or relationship in `liferay-one-batch/batch/` | `tools/visuals/object-model/config.json` and `findings.json` |
| Fix a defect that an object model finding describes | The finding's `sev` in `tools/visuals/object-model/findings.json` |
| Change a grant in `resource-permissions.json`, or add a role | `tools/visuals/permission-matrix/config.json` |
| Change a sidecar endpoint path, or a route or service in the custom element | `tools/visuals/apis/config.json` |

A problem can also report a real defect in the code, such as an object action with no handler. Fix the defect, or add it to `tools/visuals/known-defects.json` with its ticket or audit ID. Do not change an extractor to hide a problem. When you fix a known defect, remove its entry, because the check fails on an entry that no longer matches.

Put the visual update in the same commit as the code that caused it. The check needs no running portal.