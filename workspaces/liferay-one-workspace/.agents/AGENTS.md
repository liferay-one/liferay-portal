# Liferay One Workspace

Instructions here stack on top of the repo root instructions — when the two conflict, this file wins. `.claude/CLAUDE.md` is a symlink to this file, so Claude Code loads it for any work under this workspace.

Two further files sit beside it, each reachable through its own symlink under `.claude/`:

- [`liferay-managed-rules.md`](./liferay-managed-rules.md) (`.claude/cx.md` is a symlink to it) — the generic Liferay Workspace rules: how to establish the workspace root, the DXP version, and the bundle state. Read it when the task is about the workspace shell rather than about this product.
- [`skills/liferay-managed-initial-setup-guide/SKILL.md`](./skills/liferay-managed-initial-setup-guide/SKILL.md) (`.claude/setup.md` is a symlink to it) — first time setup.

The canonical code style for the whole repository lives in `pr-reviewer/rules`, one numbered file per rule, with the philosophy behind them in `pr-reviewer/STYLE.md`. The rules below add what is specific to this workspace and cite those numbers in brackets where the two meet.

## Architecture

Pure Liferay SaaS client-extension workspace — no OSGi modules, no Ant. Client extensions under `client-extensions/`:

- `liferay-one-batch/` — batch client extension for importing Object definitions, list types, and other headless resources.
- `liferay-one-custom-element/` — single React element serving Marketplace, Support, and Admin page groups.
- `liferay-one-etc-spring-boot/` — custom REST, Salesforce Pub/Sub subscriber, crons, integration clients.
- `liferay-one-global-css/` — shared styles.
- `liferay-one-instance-settings/` — global Liferay instance configs.
- `liferay-one-batch-products/` — the catalog data that we own: every product specification, and the Salesforce products of UAT with their entitlement definitions, SKU links, and usage definitions. The products are one per Salesforce product family, except that each Ready SKU and each pod sizing SKU is a product of its own: 63 draft products and 1 approved, with all SKUs unpublished except one. The batch files are the source of truth and are edited by hand. No script writes UAT or production data; the batch deploy is the only write. It deploys to local environments, after `liferay-one-batch`. It does not deploy to Liferay Cloud, because its product import fails for each product that already has its options (`ProductOptionUtil.addOrUpdateCPDefinitionOptionRel` passes a null option ID to `updateCPDefinitionOptionRel`), and that fails the batch job on Liferay Cloud. An environment that holds the Ready and pod sizing SKUs under Liferay Cloud Native and PaaS & SaaS Experience - Infrastructure & Sizing keeps them there after a deploy. That environment needs a reset, or the script `one/scripts/MoveSalesforceSkusToStandaloneProducts.ts` of the scripts repository, run as the release notes of LPD-115282 describe. UAT holds one product for each Ready SKU and each pod sizing SKU only after that script runs.
- `liferay-one-site-initializer/` — single site, all Object definitions + roles + fragments.

## Related Repos

The migration and ETL scripts that load this product's data live in a separate checkout of `liferay-one/scripts` on GitHub. It sits next to the main `liferay-portal` checkout, as `scripts` or `liferay-one-scripts`. A relative path from this workspace is wrong in a worktree, so find the checkout from the main checkout and confirm it by its remote:

```bash
PORTAL="$(dirname "$(git rev-parse --path-format=absolute --git-common-dir)")"

for SCRIPTS in "${PORTAL}/../scripts" "${PORTAL}/../liferay-one-scripts"
do
	git -C "${SCRIPTS}" remote -v 2> /dev/null | grep --quiet "liferay-one/scripts" && realpath "${SCRIPTS}" && break
done
```

Its `one/scripts/migration/` scripts write the objects defined in `client-extensions/liferay-one-batch/batch/`, through the headless APIs and the `liferay-one-etc-spring-boot` endpoints.

Before changing an object ERC, a field name, an endpoint path, or an enum value, grep that checkout for it and record what breaks — a rename here silently breaks a loader there. Inside this workspace, `yarn viz:check` finds the visuals that the rename makes wrong. Repair it in a companion ticket against that repo, never in a workspace PR ([`rules/pr-hygiene.md`](./rules/pr-hygiene.md) — one workspace, one PR).

The `/one-team` skill runs a four-agent team against either repo; see [`skills/one-team/SKILL.md`](./skills/one-team/SKILL.md).

## Development

Run from `workspaces/liferay-one-workspace/`.

- Start environment: Run `/one-env-up` skill.
- Stop environment: Run `/one-env-down` skill.
- Reset environment: Run `/one-env-reset` skill.
- Instance per worktree: Run `/one-worktree-instance` skill.
- Liferay MCP setup: Run `/one-mcp` skill.
- **Build:** `./gradlew build`
- **Lint:** `yarn lint`
- **Format:** Run the `/format-source` skill, then the `/one-format` skill.
- **Deploy:** Run the `/one-deploy` skill.
- **Pre-commit:** Before every commit, run the `/format-source` skill and then the `/one-format` skill, and fix each problem that they report in your files. Then build and deploy the client extensions that the commit changes, with no compile errors. Do not commit or deploy a failing build. Before the PR, run the portal reviewer and fix each finding. See the sections Format and Build Before Every Commit, and Fix Every Finding of the Portal Reviewer, in [`rules/pr-hygiene.md`](./rules/pr-hygiene.md).
- **Rebase:** Run the `/one-rebase` skill.
- PR: Run the `/one-pr` skill.
- Release to UAT: Run the `/one-uat-release` skill.
- Verify a ticket on UAT: Run the `/one-uat-test-ticket` skill.
- Visuals: Run the `/one-viz` skill to rebuild and publish the interactive pages in `tools/visuals/`. Run `yarn viz:check` to find drift.

## Rules

`.agents/rules/` contains coding standards and PR conventions derived from Brian Chan's review feedback. Read these before writing or reviewing code. Most carry a `paths:` scope in their frontmatter, so they load for the client extension they govern:

- [`rules/code-style.md`](./rules/code-style.md) — sorting, log conventions, string concatenation, FreeMarker, Java ordering
- [`rules/concurrency.md`](./rules/concurrency.md) — shared state on Spring singletons, formatter fields, React effect races
- [`rules/css-sort-order.md`](./rules/css-sort-order.md) — selector group order (`&`, elements, IDs, classes, at rules) and the cascade exceptions
- [`rules/custom-element-safety.md`](./rules/custom-element-safety.md) — CSRF, XSS, filter injection, unbounded pagination, timezone-safe dates
- [`rules/custom-element-structure.md`](./rules/custom-element-structure.md) — file location by tier, read and write separation, page and component placement
- [`rules/data-access.md`](./rules/data-access.md) — one-row reads, service calls in loops, pagination bounds
- [`rules/naming.md`](./rules/naming.md) — brand name casing, file naming, REST controller naming
- [`rules/no-comments.md`](./rules/no-comments.md) — no comments or comment blocks in Java files; only the `@author` block at the top is allowed (rare exceptions are still reported)
- [`rules/object-naming.md`](./rules/object-naming.md) — ERC patterns, Object names, field casing
- [`rules/page-folder-structure.md`](./rules/page-folder-structure.md) — one subfolder per sub-page component
- [`rules/pr-hygiene.md`](./rules/pr-hygiene.md) — PR scope, merge conflicts, formatting and building before each commit, fixing the portal reviewer findings, commit messages
- [`rules/simplified-technical-english.md`](./rules/simplified-technical-english.md) — ASD-STE100 controlled language for everything a person reads
- [`rules/spring-boot-analysis.md`](./rules/spring-boot-analysis.md) — SpotBugs coverage, its limits, and the open findings

## Specs

`specs/` records what the workspace must do and how it is built. Read [`specs/README.md`](../specs/README.md) before you make an implementation decision. It is the fastest way to find where something lives and why.

- [`specs/business/`](../specs/business/) — business requirements by feature area, `REQ-<AREA>-<NNN>`
- [`specs/technical/`](../specs/technical/) — technical requirements by quality attribute, integration contracts, the workspace layout, and the data model
- [`specs/glossary.md`](../specs/glossary.md) — the shared terms

Requirement rows are checked against the test plan by `yarn plan:check`. The interactive pages in `tools/visuals/` (Workspace Report is the one page, with a tab for each of the Model, View, and Controller layers, and the test coverage inside its Workspace tab) are built from the code by `yarn viz`, and `yarn viz:check` reports where their hand-maintained input no longer matches the code. The prose files, such as `technical/data-model.md` and `technical/workspace.md`, are not checked. The object definitions in `client-extensions/liferay-one-batch/batch/` and the `liferay-one-etc-spring-boot` controllers are the source of truth for ERCs, fields, list types, and endpoints, and a prose spec that disagrees with them is stale.

For the API surface and the page and route map, read the code directly (Spring Boot controllers in `liferay-one-etc-spring-boot`, the service layer and `src/pages/` in `liferay-one-custom-element`). These change too often for a parallel spec to stay accurate.