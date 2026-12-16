# Usage and Utilization

This area covers how the system measures what a project consumes against what its entitlements allow. It includes the usage dashboards of the Utilization tab, the proxy to the Liferay Data Platform metrics of the DataOps Metrics API, the monthly usage reports for metered products, the usage of self hosted products and cloud projects, and the purchase of AI Hub tokens. Consumption metering and consumption billing are specified but not built. The rules that create entitlements and name them belong to the entitlements area.

The actors are a project member, the account members who can see license keys, the global administrator roles, the reviewer of usage reports, and the scheduled jobs of the system.

Terms used in this file:

- **Usage dashboard**: the view of the Utilization tab that compares the consumption of one product with the limits that the entitlements of the project allow.
- **DataOps**: the data warehouse service that reports consumption. The system calls it through Google Cloud functions.
- **Allotment**: the quantity of a metric that a project may use in one month.
- **Add on bucket**: a fixed quantity of a metric that a customer buys on top of the base allotment. The usage definition of the metric sets the bucket size.
- **Consumption role**: the `consumption-role` option of a SKU. It tells if the SKU grants the allotment, add on buckets, or overage buckets.
- **Usage source**: the code that reads the consumption of one metric from one DataOps API. A usage definition names its usage source.
- **Usage report**: the record of the consumption of one project for one month, with any overage that a reviewer must handle.
- **Overage**: the consumption above the entitled quantity. The system bills it in whole buckets.

## Usage Dashboard

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-001 | A user can see the usage of a project only with permission to view that project. | P0 | LPD-88249 | `PERM-PROJECTPERMISSION`, `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE`, `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE-EVENT-SUMMARY`, `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE-EVENT-HISTORY` |
| REQ-USAGE-002 | A usage dashboard shows one product. The `project-utilization-profile` specification of that product must be `experience-dashboard`, `usage-metrics`, or `saas-plan-dashboard`, and this profile selects the dashboard. The system refuses any other product as a bad request. | P1 | LPD-91383 | `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE` |
| REQ-USAGE-003 | The limits of a dashboard come from the active entitlements of the project whose names the dashboard reads. An entitlement with a different name does not change the limits. An entitlement whose entitlement definition is not active does not change the limits. This includes the entitlements that the definition created before it stopped being active. | P0 | LPD-91383, LPD-117529 | `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE`, `CLS-SAASUSAGESTRATEGY`, `CLS-EXPERIENCEUSAGESTRATEGY`, `CLS-LDPUSAGESTRATEGY` |
| REQ-USAGE-004 | The consumption comes from DataOps. An experience dashboard reads the account usage of the current UTC month. A Liferay Data Platform dashboard reads the project usage. A SaaS plan dashboard reads the customer account usage. | P1 | LPD-91383, LPD-107346 | `SVC-DATAOPSUSAGESERVICE`, `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE` |
| REQ-USAGE-005 | DataOps identifies an account by its Koroneiki account key. When the account has no such key, the system uses the external reference code of the account. DataOps identifies a project by its Salesforce project ID. | P1 | LPD-91383 | `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE`, `SVC-DATAOPSUSAGESERVICE`, `SVC-PROPERTYSERVICE` |
| REQ-USAGE-006 | When DataOps cannot be reached or has no data, the dashboard still shows the limits from the entitlements. It marks the usage data as not available and does not fail. | P1 | LPD-91383 | `SVC-DATAOPSUSAGESERVICE`, `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE`, `CLS-BASEUSAGESTRATEGY` |
| REQ-USAGE-007 | The system keeps each DataOps answer for one hour. Each DataOps endpoint signs in with its own Google service account. | P2 | LPD-107668 | `SVC-DATAOPSUSAGESERVICE` |

## Usage Calculation

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-010 | The limit of a metric is the sum of the quantities of the matching entitlements. An entitlement with the unlimited grant type, or a negative quantity, makes the metric unlimited. | P0 | LPD-91383 | `CLS-BASEUSAGESTRATEGY`, `CLS-SAASUSAGESTRATEGY`, `CLS-EXPERIENCEUSAGESTRATEGY`, `CLS-LDPUSAGESTRATEGY` |
| REQ-USAGE-011 | The percentage of a metric is the usage divided by the limit, rounded to two decimals. An unlimited metric, a zero limit, or a metric without usage data shows zero percent. | P1 | LPD-91383 | `CLS-BASEUSAGESTRATEGY` |
| REQ-USAGE-012 | The system measures capacity in GiB. It converts an entitlement in TiB to GiB. It shows a value of 1024 GiB or more in TiB. It converts experience usage in bytes to GiB with two decimals, rounded down, as the Customer Portal does. | P1 | LPD-91383 | `CLS-BASEUSAGESTRATEGY`, `CLS-EXPERIENCEUSAGESTRATEGY` |
| REQ-USAGE-013 | The dashboard warns of overage charges when any metric is above 100 percent. It does not show this warning when the usage data is not available. It shows "Unlimited" for an unlimited limit. | P1 | — | `MOD-MYACCOUNT-PROJECTS-USAGEMETRICDISPLAYUTILS` |

## Liferay Data Platform Events

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-020 | A project member can read the event summary and the event history of a project for a date range. The dates use the format yyyy-MM-dd, and the start date is not after the end date. | P1 | LPD-107346 | `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE-EVENT-SUMMARY`, `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE-EVENT-HISTORY` |
| REQ-USAGE-021 | A date range is 10 years or less. The event history groups events by day or by month, and a daily history covers 1 year or less. The system refuses any other request as a bad request. An unknown project answers not found. | P1 | LPD-107346 | `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE-EVENT-HISTORY`, `REST-GET-PROJECTS-EXTERNALREFERENCECODE-USAGE-EVENT-SUMMARY` |
| REQ-USAGE-022 | The allotment of a project for a metric is the quantity of its allotment entitlements plus its add on buckets multiplied by the bucket size. The consumption role of the SKU of each entitlement sets its role. A SKU with an unknown consumption role adds nothing. Overage bucket entitlements do not add to the allotment. | P0 | LPD-99837, LPD-108014 | `CLS-USAGEALLOTMENT`, `SVC-COMMERCESKUSERVICE`, `CLS-LDPEVENTUSAGESTRATEGY`, `CLS-USAGEDEFINITION`, `CLS-ENTITLEMENTUTIL` |
| REQ-USAGE-023 | The used events are the total of the event summary. When only a history is present, the system adds the events of all of its periods. | P1 | LPD-107346 | `CLS-LDPEVENTUSAGESTRATEGY`, `CLS-LDPEVENTSUMMARY` |
| REQ-USAGE-024 | When DataOps has no event data, the answer still contains the allotment and marks the usage data as not available. | P1 | LPD-107346 | `CLS-LDPEVENTUSAGESTRATEGY`, `SVC-DATAOPSUSAGESERVICE` |
| REQ-USAGE-025 | The events widget shows one UTC day or one UTC month. It names the number of add on buckets above the base allotment and the days until the contract renews. | P2 | — | `HOOK-MYACCOUNT-PROJECTS-USEPROJECTEVENTUSAGE`, `HOOK-MYACCOUNT-PROJECTS-USEPROJECTEVENTHISTORY` |

## Monthly Usage Reports

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-030 | At 02:00 UTC on the fifth day of each month, the system generates the usage reports for the previous month. The run waits for the fifth because the warehouse receives usage 2 to 3 days after it occurs, so a run on the first would miss the last days of the month. It generates them for each usage definition that names a usage source. | P0 | LPD-99837, LPD-108014 | `CRON-SCHEDULEDGENERATEUSAGEREPORTS`, `CLS-USAGEREPORTGENERATOR` |
| REQ-USAGE-031 | An administrator can generate the reports for one month. Without a month, the system uses the previous month. The system refuses the current month, a future month, and a month that does not use the format yyyy-MM. | P0 | LPD-99837, LPD-107012 | `REST-POST-ADMIN-LDP-EVENT-USAGE-REPORTS-GENERATE`, `PERM-ADMINPERMISSION` |
| REQ-USAGE-032 | A report for a usage definition covers each project with an entitlement for that usage definition that is active during any part of the month. An entitlement counts toward a usage definition only through the link of its entitlement definition, not through its name. An entitlement without a project is not in any report. | P0 | LPD-99837, LPD-108014 | `CLS-USAGEREPORTGENERATOR`, `SVC-ENTITLEMENTSERVICE` |
| REQ-USAGE-033 | The system generates at most one report for each project, usage definition, and month. When the report already exists, the system does not change it. | P0 | LPD-99837, LPD-108014 | `CLS-USAGEREPORTGENERATOR`, `SVC-USAGEREPORTSERVICE`, `CRON-SCHEDULEDGENERATEUSAGEREPORTS` |
| REQ-USAGE-034 | The system makes no report for a project with an unlimited allotment or a project without usage data for the month. It makes no report and logs an error when the SKU of an entitlement of the project has no consumption role. It makes no report and logs a warning when the project has add on or overage buckets but no allotment. It makes no report when the project has add on buckets but the usage definition has no bucket size. | P0 | LPD-99837, LPD-107012, LPD-108014 | `CLS-USAGEREPORTGENERATOR`, `CLS-USAGEALLOTMENT` |
| REQ-USAGE-035 | A failure for one project does not stop the reports of the other projects. | P1 | LPD-99837 | `CLS-USAGEREPORTGENERATOR` |
| REQ-USAGE-036 | A report records the used quantity, the entitled quantity, and the overage. The overage is the used quantity minus the entitled quantity, and never less than zero. A report with overage is ready for review. A report without overage is complete. | P0 | LPD-99837 | `SVC-USAGEREPORTSERVICE`, `CLS-USAGEREPORT` |
| REQ-USAGE-037 | The system bills overage in whole buckets. The bucket count is the overage divided by the bucket size, rounded up. The amount is the bucket count multiplied by the overage rate. When the allotment has an overage SKU but no overage rate, the report records the SKU and the bucket count and leaves the amount empty. | P0 | LPD-99837, LPD-107013 | `CLS-USAGEDEFINITION`, `CLS-OVERAGEPRICING`, `SVC-USAGEREPORTSERVICE` |
| REQ-USAGE-038 | When the allotment entitlements of a project have no overage SKU or conflicting overage pricing, the report still records the overage. It leaves the SKU, the bucket count, and the amount empty for the reviewer. | P0 | LPD-99837, LPD-107013 | `CLS-USAGEREPORTGENERATOR`, `CLS-USAGEALLOTMENT`, `CLS-OVERAGEPRICING` |
| REQ-USAGE-039 | A report links to its project and its usage definition. It records the account and the contract of the project so that a later order needs no other lookup. | P1 | LPD-99837 | `SVC-USAGEREPORTSERVICE` |

## Usage Sources

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-090 | A usage definition names its usage source, the metric key that the source reads, and the unit of that metric. When the unit of the metric is not set, it is the unit of the usage definition. The system reads consumption only for a usage definition with a usage source and a metric key. | P0 | LPD-108014 | `CLS-USAGEDEFINITION`, `CLS-USAGEREPORTGENERATOR` |
| REQ-USAGE-091 | When no usage source has the key that a usage definition names, the system makes no report for that usage definition and logs an error. | P1 | LPD-108014 | `CLS-USAGESOURCEREGISTRY`, `CLS-USAGEREPORTGENERATOR` |
| REQ-USAGE-092 | The Liferay Data Platform event summary source reads the event summary of one project for the whole month and adds the metric of all data sources. When DataOps cannot be reached or has no data, the source gives no value. | P1 | LPD-108014 | `CLS-LDPEVENTSUMMARYUSAGESOURCE` |
| REQ-USAGE-093 | The system converts the consumption and the entitled quantities to the unit of the usage definition. Byte units (bytes, GB, GiB, TB, and TiB) convert. Two units that are not byte units are the same unit. A byte unit with a unit that is not a byte unit is an error, and the system makes no report for that project. | P0 | LPD-108014 | `CLS-USAGEUNITUTIL`, `CLS-USAGEALLOTMENT`, `CLS-USAGEREPORTGENERATOR` |
| REQ-USAGE-094 | A report records the product of the allotment SKU of the project. | P1 | LPD-108014 | `CLS-USAGEREPORTGENERATOR`, `SVC-USAGEREPORTSERVICE` |
| REQ-USAGE-095 | The composable account usage source reads the composable usage of the account of the project for the month. It identifies the account as REQ-USAGE-005 says, so every project of an account reads the same consumption. When more than one project of an account would be reported for the metric, the system makes no report for those projects and logs a warning, so the account is not billed once for each project. A project that the system skips for another reason, such as a project with only buckets, does not count. It reads the metric key under the usage object. A metric key that is not there gives no value, but a zero is a value. When DataOps cannot be reached or has no data, the source gives no value. | P1 | LPD-100232, LPD-101438 | `CLS-COMPOSABLEACCOUNTUSAGESOURCE`, `CLS-USAGEREPORTGENERATOR`, `SVC-PROPERTYSERVICE` |
| REQ-USAGE-096 | The system reports six metrics each month for SaaS Experience and PaaS Experience: client extension RAM, client extension vCPUs, storage, database, traffic, and logs. It reads them from the composable account usage source and converts bytes to GiB. Each metric has its own usage definition, and Experience storage does not share the usage definition of the SaaS plan storage. | P1 | LPD-100232, LPD-101438 | `CLS-COMPOSABLEACCOUNTUSAGESOURCE`, `CLS-USAGEREPORTGENERATOR`, `CLS-USAGEUNITUTIL` |
| REQ-USAGE-097 | Each Experience metric has one overage SKU for each product and no overage price. A bucket is one unit of the metric. A report with overage records the overage SKU and the bucket count, and leaves the amount empty. | P1 | LPD-100232, LPD-101438 | `CLS-USAGEREPORTGENERATOR`, `SVC-USAGEREPORTSERVICE` |

## Self Hosted Product Usage

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-040 | A user can read the usage of a self hosted product only with permission to view the license keys of the account. Only DXP, Portal, and Portal EWSA have this report. Another product, or a product that the account does not hold, answers not found. | P0 | LPD-91426 | `REST-GET-ACCOUNTS-ACCOUNTKEY-PRODUCTS-PRODUCTEXTERNALREFERENCECODE-USAGE`, `PERM-LICENSEKEYPERMISSION` |
| REQ-USAGE-041 | The report gives, for the previous, the current, and the next year, the highest number of concurrent subscriptions and of concurrent license keys. It also gives the number of license keys in use now. Only the license keys of those entitlements count. | P1 | LPD-91426 | `REST-GET-ACCOUNTS-ACCOUNTKEY-PRODUCTS-PRODUCTEXTERNALREFERENCECODE-USAGE`, `CLS-TERMCOUNTUTIL` |
| REQ-USAGE-042 | A term without a start date starts at the beginning of the previous year. A term without an end date ends at the beginning of the next year. A term that ended before the previous year does not count. | P1 | LPD-91426 | `CLS-TERMCOUNTUTIL` |

## Cloud Project Usage

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-050 | A signed in user can read the Console usage of a cloud project only when one of the Console projects of that user contains the project. Otherwise the system answers not found. | P0 | — | `REST-GET-DXP-PROJECT-USAGE` |
| REQ-USAGE-051 | A signed in user can read the Console usage of all of the Console projects of that user, and of no other projects. | P1 | — | `REST-GET-CONSOLE-PROJECTS-USAGE` |

## Utilization Tab

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-060 | The product specification for the project utilization profile selects the Utilization tab view. The six profiles are AI Hub, experience dashboard, legacy, SaaS plan dashboard, usage metrics, and none. An unknown value means none, and none hides the tab. | P1 | — | `MOD-MYACCOUNT-PROJECTS-RESOLVEUTILIZATIONPROFILE`, `MOD-MYACCOUNT-PROJECTS-RESOLVEPRODUCTTABCONFIG` |
| REQ-USAGE-061 | The AI Hub profile shows past token purchases. The legacy profile shows the legacy billing notice. The dashboard profiles show the usage dashboard. The usage metrics profile shows the Liferay Data Platform summary, events, and history. | P1 | — | `FLOW-UTILIZATION-TRACKING`, `MOD-MYACCOUNT-PROJECTS-RESOLVEUTILIZATIONPROFILE` |
| REQ-USAGE-062 | The One Time Purchases project shows no usage dashboard and sends no usage request. | P1 | — | `HOOK-MYACCOUNT-PROJECTS-USEPROJECTUSAGEDASHBOARD`, `HOOK-MYACCOUNT-PROJECTS-USEPROJECTEVENTUSAGE`, `HOOK-MYACCOUNT-PROJECTS-USEPROJECTEVENTHISTORY` |
| REQ-USAGE-063 | The usage card of any other profile sums the usage events of the project against its allowances. Add on buckets multiply by the bucket size, and overage buckets do not count. A monthly metric counts only the latest month. | P1 | — | `HOOK-USEPROJECTUSAGE`, `FLOW-UTILIZATION-TRACKING` |
| REQ-USAGE-064 | When the usage request fails, the tab shows that usage is not available. When no metric has a value, the tab shows the empty utilization card. | P2 | — | `FLOW-UTILIZATION-TRACKING` |
| REQ-USAGE-065 | The Utilization tab of a product is shown only when the project has an unexpired entitlement to a SKU of that product. Without one, the tab is hidden, whatever the utilization profile. | P1 | LPD-91383, LPD-113133 | `MOD-MYACCOUNT-PROJECTS-RESOLVEPRODUCTTABCONFIG` |
| REQ-USAGE-066 | Some Salesforce products group SKUs that need different views, and the migration fixes that grouping. A hardcoded list sets the profile of these SKUs instead of the product: the Engage, Support and Transact Site plans of Liferay SaaS show the legacy notice, and the Trial Plan, the four Liferay SaaS bundles and every Liferay PaaS - Environments SKU show no tab. When a project has several active SKUs of one product, a dashboard wins over the legacy notice, and the legacy notice wins over none. | P1 | LPD-112403, LPD-113937 | `MOD-MYACCOUNT-PROJECTS-RESOLVEUTILIZATIONPROFILE` |

## AI Hub Tokens

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-070 | A customer can buy Liferay tokens only for a project with a provisioned AI Hub environment. The token order takes its contract from that environment. The system refuses a project without one. | P0 | LPD-90605 | `CLIENT-COMMERCE-PRODUCTPURCHASEAIHUBTOKEN`, `FLOW-AI-HUB-PURCHASE`, `CLIENT-OBJECTS-ENVIRONMENTS`, `MOD-AIHUBENVIRONMENTUTILS` |
| REQ-USAGE-071 | When a token order completes, the system buys one prepaid quota block on the AI Hub of the project. The block size of each order item is the default quantity of the `aiTokenBlock` entitlement definition of its SKU, multiplied by its quantity. | P0 | LPD-90605 | `SVC-AIHUBSERVICE`, `FLOW-AI-HUB-PURCHASE`, `HOOK-USEAITOKENBLOCKSIZES` |
| REQ-USAGE-072 | The system buys the quota block of an order only once. The order ID identifies the purchase to AI Hub. A repeated completion of the same order buys nothing more. | P0 | LPD-90605 | `SVC-AIHUBSERVICE`, `FLOW-AI-HUB-PURCHASE` |
| REQ-USAGE-073 | The system does not complete a token order when the project has no AI Hub or the order has no token item. | P0 | LPD-90605 | `SVC-AIHUBSERVICE`, `FLOW-AI-HUB-PURCHASE` |
| REQ-USAGE-074 | A token order never counts as the order of the AI Hub product on the product detail page. | P1 | — | `HOOK-USEPROJECTORDERS` |
| REQ-USAGE-075 | The detail page of an AI Hub product shows the Buy Liferay Tokens action when the project has a provisioned AI Hub environment and an AI Hub order that is completed, within its term, and neither canceled nor on hold. On the unassigned project only the orders without a project and the environment of the account count. The action opens the token purchase of the AI Hub product for that project. The token blocks are the purchasable SKUs of the AI Hub product that have an active `aiTokenBlock` entitlement definition. | P1 | LPD-90603, LPD-117095 | `FLOW-PROJECT-ITEM-HEADER`, `ROUTE-PRODUCT-PURCHASE-SUMMARY` |

## Not Yet Built

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-USAGE-080 | The system meters the usage of each account and each project and adds it up into billable consumption records for each billing cycle. | P0 | LPD-88265 | `FLOW-CONSUMPTION-METERING` |
| REQ-USAGE-081 | The system turns the consumption of a billing cycle into Stripe charges or invoice lines. It bills the overage above the allowance of the plan. A second run for the same cycle bills nothing more. | P0 | LPD-88265 | `FLOW-CONSUMPTION-BILLING` |
| REQ-USAGE-082 | Each month, the system creates one pending overage order for each project and product from the usage reports that are ready for review, with one item for each report, and records the order on each report. It refuses a report without a SKU or a SKU quantity, and a group with a repeated SKU. A report of an earlier month that has no order gets one in the next run, keyed by the month of the report. The name of the order is "Usage Overage", the month of the reports, and the external reference code of the project, so an administrator can search for the order. The contract of the order is the first contract that the reports of the order have, in the order of their report IDs. When the reports have different contracts, the system logs a warning that names the project and the contracts. That contract gives the currency and the contract ID that the system sends to Salesforce. It also gives the term type, which is empty when the term of the contract is more than 12 months (TECH-SALESFORCE-050). The system reads the currency from the order of the original opportunity of the contract. When the contract, that opportunity, that order, or its currency is missing, the system logs a warning and uses the currency of the account, or the default currency when the account has none. A pending order keeps its currency when the system adds items to it. When a reviewer approves the order, the system sends it to Salesforce as an opportunity and approves its reports. When the opportunity fails, the system logs the error, and the next update of the order tries again. It does not send an order that already has an opportunity. When the opportunity is Closed Won, the system completes the order (REQ-SALES-016). When a reviewer cancels the order, the system completes its reports. | P0 | LPD-99838, LPD-122673, LPD-122674, LPD-122903 | `CLS-OVERAGEORDERGENERATOR`, `CRON-SCHEDULEDGENERATEUSAGEREPORTS`, `SVC-COMMERCEORDERSERVICE`, `REST-POST-OBJECT-ACTION-COMMERCE-ORDER-UPDATE`, `REST-POST-OBJECT-ACTION-USAGE-REPORT-APPROVED` |
| REQ-USAGE-083 | The monthly usage reports cover every metered entitlement, not only Liferay Data Platform events. | P1 | LPD-88265 | `FLOW-CONSUMPTION-METERING` |