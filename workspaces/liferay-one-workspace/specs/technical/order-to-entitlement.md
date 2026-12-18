# Order to Entitlement

This file shows how a commerce order comes into existence, how each order item turns into entitlements, and what the customer can then do with those entitlements. It is the money path of Liferay One.

The code is the source of truth. On 2026-10-16 this file was checked against these sources:

- `client-extensions/liferay-one-etc-spring-boot/src/main/java/com/liferay/one/**`, mainly the Salesforce subscribers, `CommerceOrderService`, `CommerceOrderItemService`, `EntitlementService`, `EntitlementDefinitionService`, `ContractService`, `TrialRestController`, and `UsageReportGenerator`.
- `client-extensions/liferay-one-etc-spring-boot/client-extension.yaml` for the object action client extensions.
- `client-extensions/liferay-one-batch/batch/03-system-object-field.batch-engine-data.json`, `03-object-definition.batch-engine-data.json`, and `04-object-relationship.batch-engine-data.json` for the object actions, fields, and relationships.
- `client-extensions/liferay-one-site-initializer/site-initializer/expando-columns.json` and `object-actions/commerce-order.object-actions.json`.
- `client-extensions/liferay-one-custom-element/src/services/commerce/**`, `src/hooks/useProjectItems.ts`, `useProjectOrders.ts`, `useProjectCommerce.ts`, and `useProjectUsage.ts`.
- `scripts/seed/populate_orders.sh` and `scripts/seed/populate_overages.sh`.

When this file and the code disagree, the code is correct. All paths below are relative to the workspace root, and `…/one/` is short for `client-extensions/liferay-one-etc-spring-boot/src/main/java/com/liferay/one/`.

[`object-model.md`](./object-model.md) maps the objects and relationships. [`consumable-products.md`](./consumable-products.md) explains the usage report data. This file covers the runtime flow between them.

## Summary

| Count | Item |
| --- | --- |
| 4 | Ways an order is born: a Salesforce opportunity, a self service checkout, a trial or free key request, and an overage order |
| 1 | Object action that creates entitlements: `EntitlementGeneration`, `onAfterAdd` on `L_COMMERCE_ORDER_ITEM` |
| 4 | Other commerce object actions: `EntitlementUpdate`, `CommerceOrderItemUpdate`, `CommerceOrderUpdate`, `CommerceProductDefinitionUpdate` |
| 1 | Object action whose handler does not do its work yet: `UsageReportApproved` on `C_USAGE_REPORT` |
| 2 | Order custom fields that attribute an order to a project: `salesforceProjectId`, then `projectName` |
| 1 | Order item custom field that attributes an order item to a contract: `contractId` |
| 0 | Relationships from an order or an order item to a project or a contract (removed by LPD-92222) |
| 3 | Scheduled jobs on this path: contract reconcile (every 15 minutes), entitlement definition reconcile (03:00 daily), settled order completion (00:00 daily) |
| 1 | Scheduled job that makes usage reports: 02:00 UTC on day 5 of each month |
| 0 | Scheduled jobs that repair a missing entitlement |

## How To Read This File

Each source has its own section with a sequence diagram. All four sources end at the same place: an order item belongs to a completed order, and entitlement generation runs for it. Generation runs when the item is added to an order that is already completed, and again for every item when the order becomes completed. A pending or processing order is not paid or not closed yet (a bank transfer, or an `AI_HUB` order that waits for Salesforce), so it gets no entitlements. That shared step is in [The Shared Tail](#the-shared-tail). The sections after it cover what the entitlements unlock, how an order is attributed to a project and a contract, where the custom element reads each record, the state of each record, and what happens on a retry or a failure.

Three terms recur:

- **Order** is a Liferay `CommerceOrder`. Its external reference code (ERC) is the Salesforce opportunity ID or project entitlement ID when Salesforce is the source.
- **Order item** is a Liferay `CommerceOrderItem`. Its ERC is the Salesforce line item ID when Salesforce is the source. Its custom fields `startDate`, `endDate`, `effectiveEndDate`, and `customStatus` drive the entitlement dates.
- **Sidecar** is the `liferay-one-etc-spring-boot` client extension, which handles the Pub/Sub messages and the object actions.

## Source 1: Salesforce Opportunity

A closed won opportunity in Salesforce becomes one order. A closed lost renewal opportunity also gets an order, with canceled items. The handler is `SalesforceOpportunityPubsubSubscriber._processProvisioningRecord` (`…/one/salesforce/pubsub/SalesforceOpportunityPubsubSubscriber.java:275`).

```mermaid
sequenceDiagram
    autonumber
    participant SF as Salesforce
    participant PS as Pub/Sub topic
    participant SB as Sidecar opportunity subscriber
    participant LR as Liferay headless APIs
    participant OA as EntitlementGeneration action

    SF->>PS: opportunity record with line items, project, contact roles
    PS->>SB: message (records array)
    SB->>SB: skip unless Closed Won, or Closed Lost when type is Renewal
    SB->>LR: find the order by ERC = opportunity ID, and when it is an overage order, only complete it
    SB->>SB: skip unless product family has E, P, or S
    SB->>LR: upsert account, account currency, project
    SB->>LR: upsert each contract named in the contracts array of the message, with no reconcile (a failed upsert adds a warning and the next contract continues)
    SB->>LR: find the contracts named in the contracts array of the message, and the amended contract
    opt contracts found
        SB->>LR: attach each contract to account and project when missing
    end
    opt realignment line items
        SB->>LR: PATCH each affected order once, setting effectiveEndDate on its matching parent order items (the other items are sent back unchanged)
    end
    opt renewal
        SB->>LR: PATCH each affected order once, setting effectiveEndDate on its matching earlier order items of the same project (the other items are sent back unchanged)
    end
    SB->>LR: upsert order by ERC = opportunity ID (custom fields include projectName, salesforceProjectId)
    SB->>LR: PATCH order once with every order item, with contractId set to the contract whose end date matches the line (a line item that comes again replaces its item, a new line item is added with ERC = line item ID, the other items are sent back unchanged)
    LR-->>OA: onAfterUpdate (EntitlementUpdate) for each existing item
    LR-->>OA: onAfterAdd (EntitlementGeneration) for each new item
    SB->>LR: PATCH the contract of each entitlement of the order items that the message carries when it differs from the contract of its order item (a failure adds a warning)
    opt at least one item provisioned and order not completed
        SB->>LR: order status pending, then processing, then completed (payment not required)
    end
    SB->>LR: cloud native environments, Analytics Cloud project, subdomain
    SB->>LR: project entitlement orders (see below)
    SB->>LR: project contacts, welcome emails, invoiced Jira issue
```

### How the Fields Are Set

| Target | Value | Source in code |
| --- | --- | --- |
| Order ERC | Salesforce opportunity ID | `CommerceOrderService.upsertOrder` → `_upsertOrder` (`…/one/service/CommerceOrderService.java:1927`) |
| Order `projectName` | Name of the Salesforce project in the message, when there is one | `_getCustomFields` |
| Order `salesforceProjectId` | `ProjectId` of the opportunity | `_getCustomFields` |
| Order `salesforceOpportunityId` | Opportunity ID | `_getCustomFields` |
| Order `renewal`, `opportunityType`, `opportunityStageName`, `parentOpportunityId` | From the opportunity | `_getCustomFields` |
| Order type | `CMP`, `DSR`, or `LDP` when all SKUs share one `solution-type` specification, and `AI_HUB` when an AI Hub plan SKU is the only type (AI Hub token and trial SKUs add no type), otherwise none | `_getOrderTypeExternalReferenceCode` (`CommerceOrderService.java:1613`) |
| Order total | Sum of line item `TotalPrice`, or not set when the sum is negative | `_getTotal` (`CommerceOrderService.java:1505`) |
| Order item ERC | Salesforce line item ID | `CommerceOrderItemService.upsertOrderItems` (`…/one/service/CommerceOrderItemService.java`) |
| Order item SKU | `Product2Id`, which is the SKU ERC | `upsertOrderItems` |
| Order item `contractId` | ID of the contract of the message whose `EndDate` plus one day equals the end date of the line, or `0` when no contract matches. The value `0` removes an earlier link. Only the opportunity message writes `0`, and never on an order of a subscription upgrade (see Entitlement of a CMP Upgrade). A project entitlement line item message writes no value for an item that no contract matches, so the item keeps its contract. | `_getCustomFieldValues`, `ContractUtil.fetchContract` |
| Order item `startDate` | Line item `ServiceDate` | `_getCustomFieldValues` |
| Order item `endDate` | Line item end date | `_getCustomFieldValues` |
| Order item `effectiveEndDate` | End date plus 30 days (`EFFECTIVE_END_DATE_GRACE`). A `Temporary` item gets the end date, with no grace period. | `_getCustomFieldValues`, `…/one/constants/CommerceOrderItemConstants.java` |
| Order item `orderType` | Line item `Product_Type__c` | `_getCustomFieldValues` |
| Order item `customStatus` | Closed Won → Approved. Closed, Closed Lost, Disqualified, Rejected → Canceled. Any other stage → On Hold. | `_stageNameCustomStatuses` |

On reprocessing, `upsertOrderItems` keeps a Canceled status and keeps a trimmed `effectiveEndDate` unless the new end date is earlier.

`ContractUtil.fetchContract` is the only place that matches a line item or an order item to a contract. A contract matches when its `EndDate` plus one day equals the end date of the item. When several contracts match, the rule takes the one contract whose `StartDate` equals the `ServiceDate` of the line. When no contract or two or more contracts have that `StartDate`, the rule returns no contract and logs a warning. The same rule picks the contract of a cloud native environment. When no cloud native line matches and the message has exactly one found contract, the environments use that contract.

### Project Entitlements

An opportunity can split its lines across projects through Salesforce `ProjectEntitlement__c` records. Each project entitlement becomes its own order, with ERC = project entitlement ID, `salesforceProjectId` = the target project, and `projectName` patched to that project's name (`…/one/service/ProvisioningProjectEntitlementService.java:403`). The same records can also arrive one at a time through `SalesforceObjectPubsubSubscriber`, which calls `upsertProjectEntitlement` and `upsertProjectEntitlementLineItem` (`ProvisioningProjectEntitlementService.java:163`, `:219`). A deleted project entitlement or line item sets `effectiveEndDate` to now on its order items, in one order PATCH that sends the other items back unchanged.

### A Contract That Arrives Late

The contract can reach Liferay after the opportunity. `ContractService.upsertContract` then calls `reconcileOpportunityContract`, and a scheduled job runs the same method every 15 minutes for contracts modified in the lookback window (`…/one/service/ContractService.java:411`, `:263`).

```mermaid
sequenceDiagram
    autonumber
    participant SF as Salesforce
    participant SB as Sidecar
    participant LR as Liferay headless APIs

    SF->>SB: Contract record (object subscriber)
    SB->>LR: upsert C_CONTRACT by ERC
    SB->>LR: find the contracts of the opportunity and the order with ERC = opportunity ID
    SB->>LR: attach each contract to account and project when missing
    loop opportunity order and orders whose salesforceOpportunityId matches
        SB->>LR: PATCH order items without a contract: contractId of the contract whose end date matches
        loop each entitlement of the order items
            SB->>LR: set entitlement contract when empty (contract of the order item)
            SB->>LR: set entitlement project when empty (order salesforceProjectId, else contract project)
        end
    end
```

This job repairs the contract and project links of an entitlement after it exists. It fills an order item that has no contract. It never replaces or removes the contract of an order item.

### A Message That Comes Again

An opportunity message sets the contract of every line item again, and `0` removes a link when no contract of the message matches. The order of a subscription upgrade is the exception: such a line keeps its contract (see Entitlement of a CMP Upgrade). After the order items are written, `ContractService.updateEntitlementContracts` finds the order items that the message carries. It matches each line of the message to an order item by external reference code. It reads the entitlements of those order items in batches. It sets the contract of each entitlement of the order items that the message carries to the contract of its order item, with `CommerceOrderItemUtil.getContractId`. The value `0` unlinks an entitlement. An item with no contract of its own reads the `contractId` of its order. The opportunity message therefore moves that value onto the order items first. In the same order PATCH, it writes the contract of the order on each item that the message does not carry and that has no contract of its own, and it sets the `contractId` of the order to `0`. After that, `0` on an item stays unlinked. The project entitlement message does the same. The project entitlement line item message keeps the contract of the order. An order item that the message does not carry keeps its entitlements as they are. The method creates no entitlement, so a second run changes nothing. The project entitlement paths do the same after they write their order items, with the lines that their message carries. A project entitlement line item message does not unlink an order item or an entitlement. It keeps the contract of an item that no contract matches. It skips an entitlement whose item has no contract of its own and none on its order. It reads only the contracts that carry its opportunity ID, not the amended contract, so a new item gets no contract from the amended contract. Only the next opportunity message links that item. The reconcile reads the same contracts as this message.

After an unlink, the scheduled contract reconcile fills the order item again from any contract that still names the opportunity and matches the end date of the item.

## Source 2: Self Service Checkout

The custom element places marketplace and Liferay product orders through the headless delivery cart. The base flow is `ProductPurchase.createOrder` (`client-extensions/liferay-one-custom-element/src/services/commerce/ProductPurchase.ts:92`). Each product type has a subclass that sets the order type and extra custom fields.

```mermaid
sequenceDiagram
    autonumber
    actor U as Buyer
    participant CE as Custom element
    participant LR as Liferay cart and order APIs
    participant SB as Sidecar
    participant PP as PayPal
    participant OA as Object actions

    U->>CE: choose product and SKU
    CE->>LR: create cart with cartItems
    Note over OA: onAfterAdd per order item (EntitlementGeneration) skips the item, because the cart is open
    U->>CE: billing address on the Payment Method step
    CE->>SB: POST /commerce-orders/{id}/calculate-tax
    SB->>LR: PATCH order total and each order item price
    U->>CE: confirm
    CE->>LR: update cart (paymentMethod paypal-integration or money-order), then checkout
    alt Pay now
        CE->>LR: get payment method URL
        CE->>PP: redirect buyer
        PP-->>LR: payment result
        LR-->>OA: onAfterUpdate on order (CommerceOrderUpdate)
        OA->>SB: dispatchOrderUpdate
        CE->>SB: POST /commerce-orders/{id}/complete-settled from the next steps page
    else Bank transfer
        CE->>U: bank transfer page
        Note over SB: nightly completeSettledOrders completes it once payment is marked completed
    end
    SB->>LR: order status pending, then processing, then completed
    LR-->>OA: onAfterUpdate on order (CommerceOrderUpdate)
    OA->>SB: generateOrderEntitlements creates the entitlements, because the order is completed
```

| Purchase class | Order type | Extra custom fields | Follow up call |
| --- | --- | --- | --- |
| `ProductPurchaseApp` | From the `app-type` specification, or `SEO_STUDIO` | `order-metadata.salesforceProjectId` when a project is chosen | `postGetAppInformation` |
| `ProductPurchaseAIHub` | `AI_HUB` | `order-metadata` with `contractEntityId`, `salesforceContractId`, `salesforceProjectId`, `tier` | Payment URL |
| `ProductPurchaseDSR` | `DSR` | `dsrSettings` | `POST /digital-sales-room/provisioning/{id}` |
| `ProductPurchaseDXPFree` | `DXP` | None | `POST /license-keys/type-free`, then a `C_DXP_FREE_ACTIVATION_KEY_REQUEST` |
| `ProductPurchaseLDP` | `LDP` | `ldpSettings` | `POST /liferay-data-platform/provisioning/{id}` |
| `ProductPurchaseSolutionTrial` | `SOLUTIONS7` | None | `POST /trial/provisioning/{id}` |
| `ProductPurchaseSSATrial` | `SSA_SAAS` | None | Admin trial modal |

`completeSettledOrder` completes an order only when its type is in `_completableOrderTypeExternalReferenceCodes` (`AI_HUB_TOKEN`, `CLIENT_EXTENSION`, `CLOUDAPP`, `CLOUD_APP`, `COMPOSITE_APP`, `DXP_APP`, `LOW_CODE_CONFIGURATION`, `OTHER`), its payment status is completed (0) or not required (23), and its status is pending (1) or processing (10) (`CommerceOrderService.java:158`, `:1974`).

### AI Hub Orders Loop Through Salesforce

An `AI_HUB` order in pending status triggers `createAIHubOpportunity` (`CommerceOrderService.java:245`). The sidecar posts a Salesforce opportunity, renames the order ERC to the new opportunity ID, and renames each order item ERC to its Salesforce line item ID (`_createSalesforceOpportunity`, `CommerceOrderService.java:888`). When Salesforce later sends the closed won message, Source 1 finds the same order and items by ERC, completes the order, and provisions AI Hub. The ERCs are what keep this from creating a second order.

An AI Hub sale that starts in Salesforce has no order in One. Source 1 creates an `AI_HUB` order and, before it completes the order, writes into the order metadata the Salesforce opportunity ID, the project, the tier of the plan SKU, and an AI Hub form (`updateAIHubOrderMetadata`). The form takes the tenant name from `AI_Hub_Account_Name__c` of the project and the administrator from the project contact with the `AI Hub Administrator` role. The opportunity ID stops `createAIHubOpportunity` from posting a second opportunity. A renewal or an amendment gets no form, so it does not provision AI Hub again. Without the project, the tenant name, or the administrator, the order completes with no tenant and the subscriber logs a warning.

## Source 3: Trials and Free Keys

A trial or a free key is placed as an order through the Source 2 cart. The Requests folder objects are children of that order. The sidecar then moves the order through its own statuses.

```mermaid
sequenceDiagram
    autonumber
    actor U as Buyer or sales staff
    participant CE as Custom element
    participant LR as Liferay
    participant SB as Sidecar
    participant CON as Liferay Cloud Console

    U->>CE: start solution trial (SOLUTIONS7) or SSA trial (SSA_SAAS)
    CE->>LR: create cart, checkout
    CE->>SB: POST /trial/provisioning/{orderId}
    alt seat limit reached
        SB->>LR: order status on hold (20)
        Note over SB: every 6 hours, on hold SOLUTIONS7 orders retry when a seat is free
    else seat free
        SB->>LR: status pending, then processing
        SB->>CON: create portal instance and Console project
        alt success
            SB->>LR: trial-start-date, trial-end-date, trial-virtual-host, status in progress (6)
        else failure
            SB->>LR: status cancelled (8) and roll back
        end
    end
    opt extension
        CE->>LR: create C_TRIAL_EXTENSION_REQUEST child of the order
        CE->>SB: POST /trial/extend/{requestId}
        SB->>LR: move trial-end-date when dueStatus is approved or autoApproved
    end
    Note over SB: every 6 hours, in progress trials past trial-end-date expire
    SB->>LR: status pending, processing, completed (payment not required)
    Note over SB: the completed status makes CommerceOrderUpdate generate the entitlements of the trial SKU, if it has definitions
    SB->>CON: delete project and portal instance
```

| Request object | Parent order type | Writer | What happens next |
| --- | --- | --- | --- |
| `C_TRIAL_EXTENSION_REQUEST` | `SSA_SAAS`, `SOLUTIONS7` | `ExtendSSATrialModal.tsx` | Notification templates on add and on approval. `POST /trial/extend/{id}` moves the end date. |
| `C_DXP_FREE_ACTIVATION_KEY_REQUEST` | `DXP` | `ProductPurchaseDXPFree.ts` | Record only. The license key comes from `POST /license-keys/type-free`, which also completes the order (`…/one/LicenseKeysRestController.java:247`). |
| `C_DSR_REQUEST` | `DSR` | `ProductPurchaseDSR.ts` | Record only. Provisioning comes from `POST /digital-sales-room/provisioning/{id}`. |
| `C_AI_HUB_BETA_PRIVATE_ACCESS_REQUEST` | Not verified | No writer in the custom element | Not verified |
| `C_PRODUCT_FEEDBACK` | Not verified | No writer in the custom element | Not verified |

The free DXP key does not go through entitlements. `addLicenseKeyTypeFree` writes a license key with the order ID as a soft link.

## Source 4: Monthly Usage and Overage

The usage report generator measures each metered entitlement against what the project consumed. An approved report is meant to create an overage order. **That last step is not in the code.** The handler for the approved report only logs a warning.

```mermaid
sequenceDiagram
    autonumber
    participant CRON as UsageReportGenerator (day 5, 02:00 UTC)
    participant LR as Liferay
    participant SRC as Usage source (LDP event summary, composable account)
    actor R as Reviewer
    participant OA as UsageReportApproved action

    CRON->>LR: usage definitions that name a usageSource
    loop each usage definition
        CRON->>LR: entitlements from definitions linked to the metric, overlapping the month
        CRON->>CRON: group by project, compute allotment
        loop each project
            CRON->>LR: GET report by ERC, skip if it exists
            CRON->>SRC: consumed quantity for the month
            CRON->>LR: PUT C_USAGE_REPORT by ERC (readyForReview when overage, else completed)
        end
    end
    R->>LR: set reviewStatus to approved in the object UI
    LR-->>OA: onAfterUpdate
    OA->>OA: executor function#liferay-one-etc-spring-boot-object-action-usage-report-approved fetches the report, acts only when reviewStatus is approved, and logs a warning
    Note over LR: no overage order is created at runtime. Seed data creates them with populate_overages.sh.
```

The report ERC is the project ERC, the usage definition ERC, and the year and month (`UsageReportGenerator.getExternalReferenceCode`). A second run for the same month skips the report.

`scripts/seed/populate_overages.sh` shows the intended overage order: a separate order with `marketplaceOrderType` = `overage` and `salesforceProjectId`, one order item for the overage SKU with the `contractId` custom field, and the report's `commerceOrderId` set to the order ID. The shared tail creates no entitlement for an item of an overage order. When the opportunity of the order is Closed Won, Source 1 only completes the order.

## The Shared Tail

Every source ends when an order item is added or changed. The object actions are defined on the Liferay system objects in `03-system-object-field.batch-engine-data.json`, except `CommerceOrderUpdate`, which the site initializer adds (`client-extensions/liferay-one-site-initializer/site-initializer/object-actions/commerce-order.object-actions.json`).

| Action | Object | Trigger | Condition | Handler path | What it changes |
| --- | --- | --- | --- | --- | --- |
| `CommerceOrderItemUpdate` | `L_COMMERCE_ORDER_ITEM` | `onAfterUpdate` | None | `/object/action/commerce/order/item/update` | When a PaaS Experience item becomes Canceled and the account has no other active PaaS Experience item, deletes the account's Okta application and its property, and each Cloud Native Okta group of the account and its property (`…/one/ObjectActionCommerceOrderItemUpdateRestController.java`). Nothing else. |
| `CommerceOrderUpdate` | `L_COMMERCE_ORDER` | `onAfterUpdate` | None | `/object/action/commerce/order/update` | When the order is completed, generates the missing entitlements of every order item (`EntitlementService.generateOrderEntitlements`). A failure is logged and does not stop the rest. Then sets the default currency. `AI_HUB` in pending: creates the Salesforce opportunity. `SEO_STUDIO`: provisions SEO Studio. Other types: `completeSettledOrder` (`CommerceOrderService.java:331`). |
| `CommerceProductDefinitionUpdate` | `L_COMMERCE_PRODUCT_DEFINITION` | `onAfterUpdate` | `status == 0` | `/object/action/commerce/product/definition/update` | For an approved paid App product, upserts one entitlement definition per SKU that has a license usage type option (`EntitlementDefinitionService.generateEntitlementDefinition`). The definition has a default quantity and a maximum quantity of 1, so each purchased unit allows one app key. |
| `EntitlementGeneration` | `L_COMMERCE_ORDER_ITEM` | `onAfterAdd` | None | `/object/action/commerce/order/item/entitlement/generation` | When the order is completed, creates one entitlement for each active matching entitlement definition that the item does not have yet. Skips an item of an order in any other status. |
| `EntitlementUpdate` | `L_COMMERCE_ORDER_ITEM` | `onAfterUpdate` | None | `/object/action/commerce/order/item/entitlement/update` | Updates start date, end date, quantity, and max quantity of the item's existing entitlements. |
| `UsageReportApproved` | `C_USAGE_REPORT` | `onAfterUpdate` | None | `/object/action/usage/report/approved` (`ObjectActionUsageReportApprovedRestController`) | Nothing, only a warning in the log for an approved report. See Findings. |

### Entitlement Generation

```mermaid
sequenceDiagram
    autonumber
    participant LR as Liferay
    participant C as EntitlementGeneration controller
    participant ES as EntitlementService
    participant EDS as EntitlementDefinitionService

    LR->>C: POST classPK = order item ID
    C->>ES: generateEntitlements(orderItemId)
    ES->>LR: GET order item with custom fields
    alt item missing
        ES-->>C: log error, return
    end
    ES->>LR: GET order (orderStatus, accountId, salesforceProjectId)
    alt order is not completed
        ES-->>C: log info, return
    else customStatus is Canceled
        ES-->>C: log info, return
    end
    ES->>EDS: definitions for SKU and options
    EDS->>LR: GET entitlementdefinitions where entitlementDefinitionToSku/skuExternalReferenceCode eq SKU
    EDS->>EDS: keep active ones whose productOptions all match the item options
    alt none
        ES-->>C: log info, return
    end
    ES->>ES: lock the order, or the account for a self service trial
    ES->>LR: GET entitlements of the order item
    ES->>ES: keep the definitions that the item does not have yet
    loop each remaining definition
        ES->>LR: GET entitlement by order item and definition
        alt exists
            ES->>ES: DuplicateEntitlementException, logged
        else
            ES->>LR: POST /o/c/entitlements
        end
    end
```

Each new entitlement gets these values (`…/one/service/EntitlementService.java:55`, `:161`):

| Entitlement field | Value |
| --- | --- |
| `externalReferenceCode` | `<orderItemId>-<entitlementDefinitionId>` |
| `name` | Definition `name` |
| `quantity` | Definition `defaultQuantity` × order item quantity |
| `maxQuantity` | Definition `maxQuantity` × order item quantity. This sets the activations of a license entitlement. |
| `grantType`, overage pricing | From the definition |
| `startDate` | Order item `startDate`, or empty |
| `endDate` | Order item `endDate`, or empty. The `effectiveEndDate` is not used here. |
| `skuExternalReferenceCode` | Order item SKU |
| `orderType` | Order item `orderType` |
| `productOptions` | Order item options as JSON |
| `r_accountEntryToEntitlement_accountEntryId` | Order account |
| `r_contractToEntitlement_c_contractId` | Order item `contractId`, when above 0. Else the `contractId` of the order, which orders from before LPD-113729 and AI Hub orders hold. |
| `r_projectToEntitlement_c_projectERC` | Order `salesforceProjectId`, when not empty |
| `r_commerceOrderItemToEntitlement_commerceOrderItemId` | Order item |
| `r_entitlementDefinitionToEntitlement_c_entitlementDefinitionId` | Definition |

The SKU join is the `C_ENTITLEMENT_DEFINITION_SKU` object: one row per SKU, linked to its definition by the `entitlementDefinitionToSku` relationship (`04-object-relationship.batch-engine-data.json:249`). One definition can serve many SKUs. A definition has no `skuExternalReferenceCode` field of its own.

### Entitlement Update

`updateEntitlements` (`EntitlementService.java:530`) reads the item again and, for each entitlement of the item, changes only what differs:

- `startDate` from the item `startDate`.
- `endDate` from the earlier of the item `endDate` and `effectiveEndDate`, but never before the start date.
- `quantity` from definition `defaultQuantity` × item quantity.
- `maxQuantity` from definition `maxQuantity` × item quantity.
- `orderType` from the item `orderType`.

It does not look at `customStatus`. A Canceled item keeps its entitlements until its `effectiveEndDate` moves. Renewals, realignments, and deleted project entitlements use exactly that: they move `effectiveEndDate` earlier, and `EntitlementUpdate` shortens the entitlement.

### Entitlement Definition Sources

| Source | Name convention | ERC | Code |
| --- | --- | --- | --- |
| Seed and manual definitions for Liferay products | Machine key, for example `liferay-dxp-production`, `disasterRecovery`, `production-pods`. | Chosen by the author | `scripts/seed/data/15-entitlement-definition.batch-engine-data.json` |
| Generated definitions for paid App SKUs | Display label `<product name> - <SKU>`, used for both `name` and `displayName` | The SKU ERC | `EntitlementDefinitionService._syncEntitlementDefinition` (`…/one/service/EntitlementDefinitionService.java:380`) |

The sidecar checks entitlements by machine key from `EntitlementConstants` (for example `NAME_DISASTER_RECOVERY` in `CloudRestController.java:187` and `CloudActivationRequestService.java:73`, and `namesSLAs` and `NAME_PARTNER` in `ProvisioningEmailService.java:413`). So `Entitlement.name` is a key for Liferay products and a label for marketplace apps. Code that matches on `name` must know which kind it expects.

## Downstream of an Entitlement

| Record | Created by | Link to the entitlement | Notes |
| --- | --- | --- | --- |
| Activation key (`C_ACTIVATION_KEY`) | `POST /activation-keys/generate` → `LicenseKeyGenerationService.generateActivationKey` | Through its license keys | Carries `licenseKeyFamily` from the definition of the chosen entitlements. One lock per project serializes generation. |
| License key (`C_LICENSE_KEY`) | Same call, one key per server and product | `entitlementId` and `entitlementDefinitionId` soft links, `licenseKeyFamily` | Expiration comes from the entitlement end date. A production key from a leading family is permanent. Cloud Native keys always end with the entitlement (`LicenseKeyGenerateFormService.getLicenseKeyExpirationInstant`). |
| App license key | `/app-license-keys` → `AppLicenseKeyGenerationService` | Entitlement ID | Same family rules |
| Free DXP license key | `POST /license-keys/type-free` | None. Order ID soft link only. | No entitlement needed |
| Cloud native environment (`C_ENVIRONMENT`) | Source 1, `ProvisioningEnvironmentService.provisionCloudNativeEnvironments` | Contract and project, not the entitlement | One per environment type, only when the account has no cloud native environment yet and a contract was found |
| Usage event (`C_USAGE_EVENT`) | Seed only (`populate_orders.sh`) | `entitlementToUsageEvent` | No production code writes usage events. The usage report generator reads usage sources instead. |
| Usage report (`C_USAGE_REPORT`) | `UsageReportGenerator` | Through the project and usage definition | See Source 4 |

`licenseKeyFamily` comes only from the entitlement definition (`LicenseKeyGenerateFormService.getLicenseKeyFamily`). The three leading families are Cloud Native, DXP, and Portal (`…/one/constants/LicenseKeyGenerationConstants.java:53`).

### Subscription Upgrades

`GET /projects/{externalReferenceCode}/subscription-upgrades` (`ProjectRestController.getSubscriptionUpgrades`) lists the upgrades that a project can buy. It reads the entitlements of the project and creates nothing. The response is a JSON array that can be empty. Each item has `contractEndDate`, `currentSkuExternalReferenceCode`, `key`, `targetProduct`, `targetProductId`, `targetSkuExternalReferenceCode`, and `type`. `currentSkuExternalReferenceCode` is the SKU of the base entitlement that the upgrade applies to, and `contractEndDate` is the end date of its contract. `targetProductId` is the ID of the commerce product of the target SKU.

`SubscriptionUpgradeService` applies the checks in this order:

1. The controller checks `ProjectPermission` (VIEW) before it calls the service.

1. The user must have Account Administrator or Account Buyer on the account of the project, or `C_PROJECT_ADMIN` on the project. Any other user gets an empty list. A portal manager passes `AccountPermission.containsAccountRole`.

1. The service reads the unexpired entitlements of the project once (`EntitlementService.getUnexpiredEntitlements`). This list also holds the entitlements that start in the future.

1. Each `SubscriptionUpgradeChecker` in `com.liferay.one.subscription.upgrade` decides one upgrade. A checker that fails is logged, and the other upgrades are still returned.

| Upgrade (`key`) | Base entitlement | Not offered when |
| --- | --- | --- |
| AI Hub Activate to AI Hub Studio (`ai-hub-studio`) | Active, not suspended, not terminated (`Entitlement.isActive`), and `CommerceSkuService.fetchAIHubTier` is `activate` | An AI Hub Studio entitlement is not expired and not terminated (`Entitlement.isNotExpiredOrTerminated`). This includes a suspended one. |
| Add CMP to Liferay Platform (`liferay-platform-cmp`) | Active, not suspended, not terminated (`Entitlement.isActive`), and the product ERC is `salesforce-product-liferay-platform` | A CMP entitlement with a contract is not expired and not terminated (`Entitlement.isNotExpiredOrTerminated`). This includes a suspended one. A CMP trial has no contract, so it does not block the upgrade. |

A base entitlement must also pass two checks in `SubscriptionUpgradeCheckerHelper.fetchSubscriptionUpgrade`. When more than one base entitlement passes both, the helper uses the one whose contract ends last. When two contracts end on the same date, it uses the first of them:

- The `salesforcePricebookId` custom field of its order is in `liferay.one.salesforce.composable.pricebook.ids`. The Salesforce opportunity subscriber writes that field (see Source 1). An order with no price book and a contract logs a warning.
- Its contract has an end date that is in the future. The upgrade ends on that date, so the response returns it as `contractEndDate`.

The target SKU of AI Hub Studio is the SKU of the same product whose tier is `studio`. The target SKU of CMP comes from `liferay.one.subscription.upgrade.cmp.sku.external.reference.code`. When that property is empty, the CMP upgrade is not offered. When `liferay.one.salesforce.composable.pricebook.ids` is empty, no upgrade is offered. Both properties are empty by default. When the catalog has no product for the target SKU, the helper logs a warning and returns no upgrade. Trials, free tier keys, and AI Hub Enterprise are never a base, because they have no contract, no composable price book, or no `activate` tier. An order in processing does not hide an upgrade, because the checks read entitlements only. A suspended target entitlement still hides the upgrade.

#### Prorated Price of an Upgrade

`GET /projects/{externalReferenceCode}/subscription-upgrades/{key}/price` (`ProjectRestController.getSubscriptionUpgradesPrice`) returns the price of one upgrade for the rest of the contract. It creates nothing. `SubscriptionUpgradeService.getSubscriptionUpgradePrice` runs the same permission check, role check, and checker as the list. When the user has no role, the key names no checker, or the checker offers no upgrade, the endpoint answers `404`.

The checker keeps the order of the base entitlement on the `SubscriptionUpgrade`, because it reads it to find the Salesforce price book, so the price request does not read it again. Both prices come from one delivery catalog request:

- `CommerceSkuService.getPrices` reads the SKUs of the target product from the delivery catalog (`/channels/{channelId}/products/{productId}/skus`) with the account of the project and the currency of the base order, and returns the `price` of each SKU.
- The target price is the list price of the target SKU on one.liferay. This is the price that the AI Hub purchase page shows, and it is not read from Salesforce. Commerce calculates it: it uses a price list that applies to the account, or the Liferay, Inc. Base Price List when no such list has the SKU, and it converts the price to the currency with the exchange rates of the Commerce currencies. A discount or a promotion does not carry over to the target.
- The current price is the list price of the current SKU, from the same response. Only AI Hub uses it. The Activate SKU and the Studio SKU are SKUs of one product, so the response has both.

When the delivery catalog returns no price, or a price of 0, for the target SKU (Commerce answers 0 when no price list has the SKU), or refuses the request with a 4xx status other than `401` and `403`, or returns no price for the current AI Hub SKU, the code logs a warning and the endpoint answers `404`. A `401` or a `403` from the delivery catalog is not a missing price. It usually means that the OAuth2 application of the client extension does not have the `Liferay.Headless.Commerce.Delivery.Catalog.everything.read` scope yet. `CommerceSkuService.getPrices` throws the exception again, and the endpoint answers `500`.

Each checker sets the price rule of its upgrade in `SubscriptionUpgradeChecker.getSubscriptionUpgradePrice`, so a checker cannot exist without one. `SubscriptionUpgradePriceUtil` calculates the price. It follows the Salesforce CPQ rule:

- The term starts today in UTC and ends on the contract end date. Both days count. The contract end date does not change.
- A price for the term is the annual price × days in the term ÷ days in the contract year, rounded to the cent (half up). The contract year is the 12 months that end on the contract end date. It has 366 days when it holds a February 29, and 365 days when it does not, so a full year is always the full annual price.
- The AI Hub price book price is per month, and the annual price is 12 times it. The current price is the catalog price of the current SKU, from the same delivery catalog request as the Studio price, and not the `unitPrice` of the order item. An order item from a Salesforce line holds the yearly Salesforce price, and an order item from One holds the monthly catalog price, so the `unitPrice` has no single unit. A discount that the customer got in Salesforce is not in the credit. The credit is the current price for the term, as a negative amount. The target cost is the Studio price for the term. The total is the target cost plus the credit.
- The CMP price book price is per year. The total is the CMP price for the term, quantity 1. The target is the CMP Production SKU only.

The response has `contractEndDate`, `currencyCode`, `key`, `remainingDays`, `remainingMonths`, `remainingTermPercentage`, and `total`. AI Hub also has `credit`, `currentMonthlyPrice`, `targetCost`, and `targetMonthlyPrice`. CMP also has `targetAnnualPrice`. `remainingMonths` and `remainingDays` are the term in full months and the days after them: December 10, 2026 to September 30, 2027 is 9 months and 21 days. `remainingTermPercentage` is the days in the term ÷ days in the contract year × 100, rounded to 2 decimals (half up): 80.82 for that term. For that term, an AI Hub upgrade from $500 to $1,500 a month gives a credit of −$4,849.32, a target cost of $14,547.95, and a total of $9,698.63.

#### Order of an Upgrade

The customer buys an upgrade like any other product: the custom element creates a cart and checks it out through the delivery cart API (the purchase flow of LPD-109214). No Spring Boot endpoint creates the order. The cart has the target SKU with quantity 1, the order type (`CMP` for `liferay-platform-cmp`, `AI_HUB` for `ai-hub-studio`), no payment method, and `order-metadata` with `salesforceProjectId` and `subscriptionUpgradeKey`. Commerce prices the cart at the list price and makes the order Pending.

`OA_COMMERCE_ORDER_UPDATE` then runs `CommerceOrderService.dispatchOrderUpdate`. An order whose `order-metadata` has `subscriptionUpgradeKey` goes to `SubscriptionUpgradeOrderService.processSubscriptionUpgradeOrder` while it is Pending, and to nothing else: it never takes the AI Hub purchase path, it does not complete on payment, and it sends no invoice email, because this branch runs before the invoice notification. Before `dispatchOrderUpdate`, the action runs `EntitlementService.generateOrderEntitlements` for every order, and an upgrade order is no exception. That method generates nothing for an order that is not Completed, so it does nothing while the upgrade order is Pending or Processing. When Salesforce completes the order, it generates the entitlements of the target SKU (see Entitlement of a CMP Upgrade).

The project, the key, and the cart come from the customer, so the service checks each of them. It reads the order again under a lock for the account of the order and the key, because each write to the order runs the action again, and only the first run finds it Pending. The lock is keyed by the account and not by the external reference code that the customer wrote. The same project could be written in more than one way, such as in another letter case, and two orders would then take different locks. The portal sends the action from its own executor and does not wait for the answer (`PortalCatapult.launch`). A write made under the lock therefore returns while the run it caused waits for the lock, and that run then finds the order Processing or canceled. The lock (`KeyedLock`) lives in the memory of one server process, so the flow assumes one replica, which is what `LCP.json` sets (`"scale": 1`). During a rolling deploy two processes run for a short time, and each could process the same order. `createSubscriptionUpgradeOpportunity` reads the order again just before the request and skips an order that already has `salesforceOpportunityId`, so only two requests that overlap could create two opportunities. The order is canceled, with the reason in `order-metadata.subscriptionUpgradeError`, when:

| Case | Check |
| --- | --- |
| No project has the external reference code in `salesforceProjectId`, or the code has a character other than a letter, a digit, a hyphen, or an underscore (the code becomes part of a request path, so such a code is not looked up) | `_getProject` |
| The creator of the order is not a user | `_processSubscriptionUpgradeOrder` |
| The creator of the order has no Account Administrator, Account Buyer, or `C_PROJECT_ADMIN` role | `SubscriptionUpgradeService.getSubscriptionUpgrade` |
| The key names no checker, or the checker offers no upgrade for the project | `SubscriptionUpgradeService.getSubscriptionUpgrade` |
| The project does not belong to the account of the order | `_checkOrder` |
| The order has no billing address country (the opportunity request needs one, so the order is refused before it becomes Processing) | `_checkOrder` |
| The order type is not the order type of the upgrade | `_checkOrder` |
| The order has a payment method (an upgrade is paid through Salesforce) | `_checkOrder` |
| The order does not have exactly one unit of the target SKU | `_checkOrder` |
| The base entitlement has no contract | `_processSubscriptionUpgradeOrder` |
| The account has another order of the same order type that is not canceled, that is Processing or has `salesforceOpportunityId`, and whose `order-metadata` has the project, the same `subscriptionUpgradeKey`, and the same contract or no `salesforceContractId` | `_hasBlockingOrder` |
| The contract ended before the day the order is processed | `_processSubscriptionUpgradeOrder` |
| The upgrade has no price (the price endpoint would answer `404`) | `_getSubscriptionUpgradePrice` |
| The order is not in the currency of the price, which is the currency of the base order | `_processSubscriptionUpgradeOrder` |
| The price cannot be written to the item, or the contract and the Processing status cannot be written to the order | `_updateOrder` |

The customer can read the reason in the order. A project that does not exist and a creator with no role get the same reason, so an order cannot be used to find out which projects exist.

The customer sees the order received page before these checks run, so a refused order is canceled afterward. The custom element offers the upgrade only when the eligibility and the price endpoints answer, which leaves the refusal for a request made by hand or a second order placed at the same time. A customer who adds `subscriptionUpgradeKey` to the `order-metadata` of a paid purchase sends their own order down this path, where it is canceled because it has a payment method. That is accepted: only the customer can write the key, through a request made by hand, and an order with a payment method is never priced as an upgrade. A Processing order of a new purchase of the same product does not block the upgrade, because it has no `subscriptionUpgradeKey`. A second order is blocked by an order that is Processing, and by an order that has `salesforceOpportunityId` and is not canceled. Salesforce completes the order through Pending when it closes the opportunity, so an order that blocked only while Processing would let a second order through at that time, and a second opportunity would be sent. A Completed order blocks too, until its entitlement makes the checker refuse the upgrade. An order whose `salesforceContractId` is another contract does not block, so the order of an earlier contract does not stop the same upgrade of a later one. The orders of the account are found through the search index, which shows a new status only about a second after it is written. The order that the previous run just set to Processing can therefore still be indexed as Pending. `_hasBlockingOrder` therefore searches only by the account and the order type, which do not change after checkout, and reads the status from each order, which the portal loads from the database. It loads only the custom fields of each order (`getOrders(filter, "customFields")`), because it reads nothing else. After the first order completes, the project has the target entitlement (CMP with a contract, or the AI Hub Studio tier), the checker offers no upgrade, and a second order is refused for that reason.

The term of an upgrade starts on the day the order is processed, in UTC, and ends on the contract end date. The service takes the start date once and gives it to `SubscriptionUpgradeService.getSubscriptionUpgradePrice`, so the price and the opportunity have the same term. That overload takes the project and the upgrade that the service already read and checked, so one order reads the project, checks the role, and reads the entitlements once.

For an order that passes, the service account sets the unit price and the final price of the item, with and without tax, to the `total` of the prorated price, with `priceManuallyAdjusted`. An item that already has that price in all four amounts is not written again, because each write runs the action again. The service then writes `contractId`, `projectName`, `salesforceProjectId`, the order subtotal and total, with and without tax, the Processing status, and `order-metadata` in one write. The upgrade has no tax on the order (the checkout has no payment step, so `calculate-tax` never runs, and Salesforce bills the upgrade), so every amount gets the prorated price and none stays at the list price. The tax amount is written as zero, so a cart that was taxed before checkout keeps no tax. `CommerceOrderService.calculateTax` changes only an Open order (a cart), because the buyer can call `POST /commerce-orders/{id}/calculate-tax` on their own order at any time, and tax would change the total that Salesforce received without tax. It checks the status and not `subscriptionUpgradeKey`, because the customer writes `order-metadata`, and a paid cart with that key would otherwise go untaxed. The upgrade service writes `order-metadata` anew with only `salesforceContractId` (the external reference code of the contract), `salesforceProjectId`, `subscriptionUpgradeKey`, `subscriptionUpgradeStartDate`, and `subscriptionUpgradeEndDate` (both `yyyy-MM-dd` in UTC). The two dates are a record of the term that was priced, and nothing reads them back. Any other key that came with the checkout is dropped, because the customer wrote it and it would change what is sent to Salesforce: an `aiHubForm` or a `provisioningForm` would set the email address of the primary contact. A Pending order that already has `salesforceOpportunityId` is skipped before any check, with nothing written. When Salesforce closes the opportunity, the provisioning subscriber finds the order by its external reference code and completes it through Pending, Processing, and Completed, and each write runs the order update action. A run that found the order Pending then would process it again: it would rewrite `order-metadata` without the opportunity and send a second one, or cancel an order that Salesforce just won. A customer who writes `salesforceOpportunityId` at checkout leaves their own order Pending, with no price, no opportunity, and no entitlement. That order then blocks every later order of the same project and upgrade until it is canceled, which reaches only the account of that customer. When the write of the item or of the order fails, the order is canceled like a refused order.

Any other failure, such as a request to Liferay that fails or a price request that answers with a status other than `404`, leaves the order Pending. `ProvisioningIssueService.addSubscriptionUpgradeOrderErrorIssue` then opens a Jira issue with the order, the project, and the error. The same issue is opened when a refused order cannot be canceled. Nothing writes to the order after checkout, so nothing processes it again until someone updates the order.

The order stays Processing with payment status Pending until Salesforce closes the opportunity. Nothing in this flow completes it. The closed won message of the opportunity completes it (see Closed Won of an Upgrade). The lock is released when the order is Processing, before the request to Salesforce. A server that stops between the two leaves the order Processing with no opportunity and no Jira issue, and that order blocks every new order of the same upgrade. When the application starts, `SubscriptionUpgradeOrderService.onApplicationReady` reads the Processing `AI_HUB` and `CMP` orders with only their custom fields, and `ProvisioningIssueService.addSubscriptionUpgradeOrderWithoutOpportunityIssue` opens a Jira issue for each one that has `subscriptionUpgradeKey` and no `salesforceOpportunityId`. Nothing is sent again, because an opportunity may already exist. The check runs once at each start. An order that still has no opportunity is reported again at the next start, and an order that stops after the check waits for the next start. An order that another process is still sending during a rolling deploy can be reported too.

`CommerceOrderService.createSubscriptionUpgradeOpportunity` sends the order through the same request as a new purchase, with these differences. The `startDate` and the `endDate` of each line are the term that was priced, and not the creation date of the order and one year from now. The project of an upgrade has no provisioning fields, even when `order-metadata` has an `aiHubForm`, because the project is already provisioned. Each upgrade sends an empty `projectContacts`, as the `AI_HUB_TOKEN` order of an AI Hub project does, because the marketplace API answers 500 when the request has no `projectContacts`. The `contractId` of the upgrade is at the top level of the request, not in `project`. The `paymentMethodType` is `Offline`, because the order has no payment method and Salesforce bills the upgrade. The `termType` is `Single Year` when the `contractTerm` of the contract is 1 to 12 months. Salesforce refuses an upgrade whose `termType` differs from the contract, and Liferay One does not know whether a contract of more than 12 months is commit or prepaid. The `termType` of that upgrade is therefore JSON `null`, and a person enters it in Salesforce until Salesforce reads it from the contract (SFDC-2103). It is also `null` when Liferay One does not have the contract or its `contractTerm`. The `orderType` of each line is `Renewal Upgrade` for an `AI_HUB` upgrade, which moves the contract to a higher tier, and `New` for the CMP upgrade, which adds a product to the contract. Salesforce refuses the opportunity when the `orderType` is `Prorated`. Any other `AI_HUB` order must still have the form, because the tenant cannot be created without it. The service gives the term as arguments. The request never takes it from `order-metadata`, because the customer writes `order-metadata` at checkout, and a new purchase could otherwise choose its own term. The `unitPrice` of the line is the prorated price, with no tax. An `AI_HUB` upgrade also sends a second line that ends the current plan. The `productId` of this line is the current SKU, and the `quantity` is -1. The term and the `orderType` are the same as on the first line. The `unitPrice` of the second line is the prorated value of the current plan, a positive value: the credit, which `order-metadata` stores as a negative value, with its sign changed. The `unitPrice` of the first line is then the prorated cost of the target plan. The quantity -1 subtracts the second line, so the two lines give the price of the upgrade. `SubscriptionUpgradeOrderService` writes the current SKU to `order-metadata.subscriptionUpgradeCurrentSkuExternalReferenceCode` and the credit to `order-metadata.subscriptionUpgradeCredit` when it processes the order. That write replaces the `order-metadata` of the customer, so the customer cannot choose the SKU. The CMP upgrade sends no second line, because it adds a product and ends none. The purchaser is the creator of the order. On success the opportunity ID is written to `order-metadata.salesforceOpportunityId`, then becomes the external reference code of the order, and each line item ID becomes the external reference code of its order item. The metadata is written first, because a Pending order is skipped by that key alone: if a later write failed, an order with the external reference code and no key would be found and completed by Salesforce and then sent again. An order that already has `salesforceOpportunityId` is not sent again.

A request that fails is never sent again, whatever the answer. `SalesforceService.postSalesforceOpportunityOrThrow` carries the status in a `SalesforceOpportunityException`. A 4xx status would repeat, and after a 5xx status, a timeout, or a failure after the request, an opportunity may already exist. A 408 status is no different: the request goes to a Cloud Function (`liferay.one.salesforce.gcf.*`), which answers 408 when its own run times out, and that can be after it created the opportunity. A 429 status is not sent again either, because nothing here can prove that the Cloud Function never answers 429 after Salesforce created the opportunity, and a second request would then create another one. When the request fails, the order stays Processing, and `ProvisioningIssueService.addSubscriptionUpgradeOpportunityErrorIssue` opens a Jira issue with the order, the project, and the error. The issue says that an opportunity may already exist when the request reached Salesforce, and that Salesforce must be checked for the marketplace deal ID of the order before one is created by hand. Nothing sends the order again after that.

#### Closed Won of an Upgrade

An upgrade order has the upgrade `key` as `subscriptionUpgradeKey` in its `order-metadata`. Its external reference code is the ID of the Salesforce opportunity of the upgrade. Source 1 finds the order by that code when Salesforce sends the closed won message, and completes it as it completes any other order: once, and only when the order is not completed yet. A later message for the same opportunity does not complete the order again, but it still updates the contracts of the entitlements (see A Message That Comes Again). The entitlements are generated when the order is completed (see The Shared Tail).

`SalesforceOpportunityPubsubSubscriber` reads `subscriptionUpgradeKey` from the order that it found, before it updates that order. When the key is there, an `AI_HUB` upgrade order is not a purchase: `updateAIHubOrderMetadata` writes no AI Hub form, and the subscriber logs no warning about a missing tenant name or administrator. Without a form, `completeOrder` does not provision a second AI Hub for a project that already has one. The other order metadata is still written. The CMP license is the entitlement of the order (see Entitlement of a CMP Upgrade).

After `completeOrder` completes an `AI_HUB` upgrade order, it changes the tier of the existing AI Hub instead of provisioning one. It finds the AI Hub and its region through the completed AI Hub order of the project that has `aiHubForm` and `aiHubAccountEntryId`. It then sends `PATCH /o/ai-hub/v1.0/provisioning/by-external-reference-code/{project}` with `{"tier": "studio"}` (`AIHubService.patchProvisioningTier`). Like every AI Hub request, the request is sent again after a connection error or a timeout, up to three more times, 5 seconds apart. An HTTP error answer is not sent again. A response with no body is a success. A response with a `tier` that is not empty and not the tier of the order is a failure. On success, the order gets `aiHubTierChangeDate` in `order-metadata`, and an order that has `aiHubTierChangeDate` never changes the tier again. If that write fails, the error is only logged, and no Jira issue is opened, because the tier in AI Hub is correct. When the order has no `salesforceProjectId` in `order-metadata`, when the tier of the order is not `studio`, when the project has no AI Hub, or when the request fails, `ProvisioningIssueService.addSubscriptionUpgradeTierChangeErrorIssue` opens a Jira issue. The order stays Completed, and nothing tries again, so the tier must be changed in AI Hub by hand.

The tier of the upgrade order comes only from the lines that have a positive quantity. A line with a quantity of 0 or less, such as a -1 line that ends the Activate line item of an amended contract, never sets the tier. A Closed Won message without `Project__c` does not remove `salesforceProjectId` from the order metadata.

SEO Studio sends the tier of the project in its own `PATCH`. It takes the tier from the newest completed `AI_HUB` order of the project that has a `tier`, which is the upgrade order after an upgrade. If it took the tier from the order that has `aiHubForm`, an SEO Studio purchase after an upgrade would set the AI Hub back to `activate`.

#### Entitlement of a CMP Upgrade

The CMP license of an upgrade is the entitlement that the shared tail generates when the order is completed. Nothing else grants a license: the scheduled reconcile below only runs that same generation again. The target SKU must have an active entitlement definition, such as `C_ENT_DEF_CONTENT_MARKETING_PRODUCTION` and `C_ENT_DEF_CONTENT_MARKETING_DEVELOPER` for the Salesforce CMP SKU. The entitlement gets the project of the order, the term of the closed won line, and the contract of the order item. With that entitlement, the project can generate CMP keys (see `licensing.md`), and `CMPSubscriptionUpgradeChecker` offers the upgrade no more.

The contract of the entitlement is the contract of the upgrade. The upgrade writes it to the `contractId` of the order when the order becomes Processing. The closed won message then sets the contract of each line that it carries: the contract of the message whose end date matches the line, or `0`. For the order of a subscription upgrade, `CommerceOrderItemService.upsertOrderItems` does not write `0` on a line that no contract matches. That order has `subscriptionUpgradeKey`, and its external reference code is its `salesforceOpportunityId` (`CommerceOrderUtil.isSubscriptionUpgradeOrder`). A project entitlement order copies the metadata but has another external reference code, so it is handled as any other order. The item keeps its own contract, or gets the contract of the order when it has none. The message also leaves the `contractId` of such an order in place, where it sets `0` on any other order, so a line that a later message adds still finds the contract. Without this, the entitlement would have no contract, and the checker would offer the same upgrade again. A line that a contract of the message matches still gets that contract.

The closed won message finds the order item of a line by external reference code, which the upgrade sets to the line item ID after Salesforce creates the opportunity. When that write did not happen, the line is added as a second item, and `trimRemovedOrderItems` ends the item of the checkout because the message does not carry it. This is as before LPD-109216.

The entitlement is generated once for each order item. Its external reference code is `<orderItemId>-<entitlementDefinitionId>`, and generation skips a definition that the item already has. A later message for the same opportunity writes the order again, and the order update action then finds the entitlement and creates nothing.

`OA_COMMERCE_ORDER_UPDATE` runs `EntitlementService.generateOrderEntitlements` first, which logs a failure and goes on. Nothing is checked when the order completes: `dispatchOrderUpdate` sends a Completed upgrade order to nothing, and the action only generates. The scheduled reconcile below is the only check.

The reconcile asks `EntitlementService.getOrderItemsWithoutEntitlements` for the order items of the target SKU that have no entitlement yet. The target SKU is the value of `liferay.one.subscription.upgrade.cmp.sku.external.reference.code`. Any other line of the order, such as a services line with no entitlement definition, is not checked and opens no issue. The method reads the order items that are not canceled and keeps those of the target SKU. It reads their entitlements in batches and the active entitlement definitions of each item, the same ones that generation uses. An item has its entitlements when it has an entitlement for each of those definitions. A SKU with two definitions is not met by one entitlement, and an item whose SKU has no active definition never has its entitlements.

`SubscriptionUpgradeOrderService.reconcileSubscriptionUpgradeOrderEntitlements` runs on a schedule. The cron is `liferay.one.subscription.upgrade.entitlement.reconcile.cron`, and it defaults to every 15 minutes. One run reads the Completed CMP orders that were modified in the last 7 days, with one query on the modified date. A run in progress makes the next one return at once.

For each order of an upgrade, the run asks for the order items with no entitlement. When none is missing, it goes on to the next order. Otherwise it generates the entitlements once and asks again. An item that is still missing after that generation, or a failed read, opens the issue. A transient failure at completion therefore opens no issue, because the run generates again before it reports. A generation that fails does not stop the check, and its error goes in the issue when the items are still missing. An order that fails is logged, and the run goes on to the next one. The run generates again for a reported order on every run in the window, so a definition that is added later reaches it.

When items are missing, `ProvisioningIssueService.addSubscriptionUpgradeEntitlementErrorIssue` opens a Jira issue with the order, the order items, the project, and the error. The issue says that the scheduled reconcile generates the entitlements again for 7 days after the order was last modified. One issue is opened for each order. The order remembers it in `order-metadata` under `subscriptionUpgradeEntitlementIssueReported`, so a restart does not open a second one. The service also remembers the order in memory, so a failed write of that key does not open another issue on each run. Once an order is reported, a run that still finds items missing logs a warning and not an error. The key is written only after Jira accepts the issue. When Jira refuses it, the order stays unreported and the next run tries again. The alert can take up to one reconcile interval, 15 minutes by default. An `ai-hub-studio` order does nothing here: `completeOrder` changes its tier, as described above.

## Attribution to a Project and a Contract

Since LPD-92222 there is no relationship from `L_COMMERCE_ORDER` to `C_PROJECT` or `C_CONTRACT`. The batch files keep only order relationships to the Requests folder objects, AI Hub applications, license keys, and the publisher sales summary. An order points to a project through custom fields on the order. An order item points to a contract through the `contractId` custom field of the order item.

| Question | Sidecar answer | Custom element answer |
| --- | --- | --- |
| Which project owns this order? | `salesforceProjectId` only (`EntitlementService._getProjectExternalReferenceCode`, `ProvisioningOrderService._isProjectOrder`, `ContractService._getSalesforceProjectId`) | `salesforceProjectId`, else `order-metadata.salesforceProjectId`, else `projectName`, else `koroneiki-project` (`useProjectOrders.ts:110`, `:147`, `:153`) |
| Which contract owns this order item? | `contractId` of the order item, else `contractId` of the order (`CommerceOrderItemUtil.getContractId`) | `contractId` of the order item, else `contractId` of the order (`getPlacedOrderItemContractId`, `orderUtils.ts`). The order metadata is not read. |
| Which project owns this entitlement? | `r_projectToEntitlement_c_projectERC`, set at generation from the order, or later by contract reconcile | Same relationship |
| Which contract owns this entitlement? | `r_contractToEntitlement_c_contractId`, set at generation or by contract reconcile | Same relationship |

The consequences:

- **Project orders** match by `salesforceProjectId` first. `projectName` is a fallback, so a renamed project still matches when the ID is present.
- **One Time Purchases** are, on the order side, orders for which `hasProject` is false: no `salesforceProjectId`, no `order-metadata.salesforceProjectId`, no `projectName`, and no `koroneiki-project`. The Unassigned pseudo project lists them (`useProjectItems.ts:49`). On the order item side, the One Time Purchases option of a project appears when an order item of the project meets two conditions. The contract of the order item is not one of the project's contracts. No project contract entitles the product of the order item (`hasOneTimeOrders`, `useProjectCommerce.ts:392`). While a user selects the option, the row and the detail tabs of a product read every order of the product, which includes the orders of a project contract. The stakeholder accepted this behavior. On the entitlement side, the One Time Purchases pseudo contract holds the project's entitlements whose contract is not one of the project's contracts (`useProjectCommerce.ts:375`).
- **Account level contracts** have no project. When a project has no contract of its own, `useProjectCommerce` falls back to the account level contracts (`usingAccountFallback`). Their entitlements reach a project only through `r_projectToEntitlement_c_projectERC`, which comes from the order's `salesforceProjectId`, or from the contract's project during reconcile.
- **Self service orders** store the project in `order-metadata.salesforceProjectId` and have no order item `contractId`. The custom element counts the order for the project. The sidecar does not, so the entitlements of a self service order have no project and no contract. See Findings.

## Where the Custom Element Reads Each Thing

| View | Reads | Join | Code |
| --- | --- | --- | --- |
| Project Applications list | Placed orders of the account, filtered to the project, then mapped to delivery catalog products | `placedOrderItem.productId` → delivery product | `Applications.tsx` → `useProjectItems` |
| Project Products list | The same orders, then filtered by the selected contract through the project's entitlements and through the contract of each order item | `entitlement.skuExternalReferenceCode` → product of that SKU in the delivery catalog | `Products.tsx` → `useProjectContractItems` (`useProjectItems.ts:122`) |
| Project item detail | The product from `useProjectItems`, the order from `getProductOrderInfo` | `productId` | `ProjectItemDetails.tsx` |
| Detail Utilization tab | `/o/c/entitlements` by project, `/o/c/usagedefinitions`, `/o/c/usageevents` (one page of 500) | Entitlement ID | `useProjectUsage.ts` |
| Account products | Account contracts with nested entitlements | `entitlement.skuExternalReferenceCode` → product | `useAccountProducts` (`useProjectCommerce.ts`) |

The list reads orders and the detail reads orders too. The detail does not read entitlements, except in the Utilization tab. The join from an entitlement to a product goes through `Entitlement.skuExternalReferenceCode`, not through the entitlement definition.

The project views read their products from the Spring Boot endpoint `GET /accounts/{externalReferenceCode}/products` (`projectProductsQuery` in `useProjectCommerce.ts`), not from the delivery catalog. The endpoint returns the products of the account's order items and of the SKUs on its entitlements, read through the admin catalog, so a draft product and an unpublished SKU are included and there is no page cap. Placed orders are fetched in pages of 200 with no page cap (`useProjectOrders.ts:18`).

## States

### Order Status

The numbers are the Liferay order status codes in `…/one/constants/CommerceOrderConstants.java`.

| From | To | Moved by |
| --- | --- | --- |
| None | Open (2) | Cart creation in the custom element. Source 1 `postOrder`. |
| Open (2) | Pending (1) | Cart checkout (Liferay). `completeOrder`. Trial, DSR, and LDP provisioning. |
| Pending (1) | Processing (10) | `completeOrder`. `createAIHubOpportunity`. Trial, DSR, and LDP provisioning. |
| Processing (10) | Completed (0) | `completeOrder` (with payment status completed or not required) |
| Processing (10) | In Progress (6) | Trial provisioning succeeded |
| In Progress (6) | Completed (0) | Trial expiry (`postExpire`), through pending and processing |
| Open or Pending | On Hold (20) | Trial seat limit reached |
| Processing (10) | Cancelled (8) | Trial, DSR, or LDP provisioning failed |

`completeOrder` always writes pending, then processing, then completed, whatever the current status (`CommerceOrderService.java:130`). For an `AI_HUB` order it then provisions AI Hub.

### Order Item Custom Status

| Value | Set by | Effect |
| --- | --- | --- |
| Approved | Source 1, stage Closed Won | Counts as active for renewal trims, realignment trims, and the PaaS Experience check |
| Canceled | Source 1, stages Closed, Closed Lost, Disqualified, Rejected | `EntitlementGeneration` skips the item. `CommerceOrderItemUpdate` may delete the Okta application. |
| On Hold | Source 1, any other stage | Not approved, not canceled |
| Empty | Self service, trial, and free orders | Not approved, not canceled. Generation runs. Renewal and realignment trims skip the item. |

### Entitlement State

An entitlement has no status field. The sidecar derives the state from the dates (`EntitlementService._getEntitlementState`). The `terminationStatus` field exists, and no code writes it.

| State | Rule |
| --- | --- |
| Unactivated | `startDate` is in the future |
| Active | Not expired and not unactivated. An empty `endDate` never expires. |
| Expired | `endDate` is in the past |

Only `EntitlementUpdate` moves the dates, and only from the order item custom fields.

### Usage Report Review Status

| From | To | Moved by |
| --- | --- | --- |
| None | `completed` | Generator, no overage |
| None | `readyForReview` | Generator, overage above 0 |
| `readyForReview` | `approved` | A reviewer in the object UI |
| `approved` | Overage order | Not implemented |

## Idempotency and Failure

| Step | On a retry or a second run | On a failure |
| --- | --- | --- |
| Opportunity message | Upserts by ERC. The order is found by opportunity ID and items by line item ID, so a resend changes the existing records. A resend moves the existing entitlements to the contract of their item and creates none. Welcome emails go only to newly assigned contacts. | Every exception is caught and logged, and a Jira provisioning issue is filed. The message is acknowledged, so Pub/Sub does not redeliver it (`SalesforceOpportunityPubsubSubscriber.java:93`, `:104`). |
| Salesforce object message (contract, project entitlement) | Upserts by ERC | One failed record makes the message throw, so it is not acknowledged and Pub/Sub redelivers it until the dead letter topic (`SalesforceObjectPubsubSubscriber.java:121`, `BasePubsubSubscriber.java:102`, `:112`). The records that succeeded run again. |
| Order item with an unknown SKU | Skipped with a warning | The order completes without that item |
| `EntitlementGeneration` or `CommerceOrderUpdate` on the same item twice | Generation skips each definition that the item already has. A lock on the order, or on the account for a self service trial, makes concurrent runs wait. The check by order item and definition, and the unique ERC `<orderItemId>-<definitionId>`, stop a duplicate. | Each definition is in its own `try`. An error is logged, and the next update of the order tries again. |
| Entitlement of a completed CMP upgrade order | The reconcile finds the entitlement and does nothing | The reconcile generates again, and opens a Jira issue only when an item is still missing. Every later update of the order tries again. |
| `EntitlementGeneration` with no `classPK` | Not applicable | `getLong("classPK")` throws, and the controller answers 500 |
| `EntitlementGeneration` with no matching definition | Not applicable | Skipped with an info log. A definition created later does not reach the existing items. |
| `EntitlementGeneration` on a deleted item | Not applicable | Logged and skipped |
| `EntitlementUpdate` | Writes only the fields that differ | An exception answers 500. The next item update tries again. |
| Contract reconcile | Every 15 minutes. Fills empty links only. | Each opportunity is in its own `try` |
| Entitlement definition reconcile | Daily. Upserts by SKU ERC, and sets the maximum quantity of a generated definition to 1 when it is empty or 0. Deactivates generated definitions whose SKU no longer exists. | Each product and SKU is in its own `try` |
| Settled order completion | Daily, and on each order update. An in memory set stops two threads from completing the same order. | Each order is in its own `try` |
| Usage report generation | Skips a report whose ERC exists | Each project is in its own `try` |
| Self service checkout | A second click is blocked in the page. A cart that fails checkout throws. | The order stays open, so its items have no entitlements |

## Hints Checked

| Hint | Verdict | Evidence |
| --- | --- | --- |
| An order item PATCH regenerates its ERC unless the ERC is in the body | Consistent with the code, not proven by it. `patchOrderItemCustomFields` sends the whole order item, ERC included, in an order PATCH, and the seed script says so. `calculateTax` does not copy it. | `CommerceOrderItemService.patchOrderItemCustomFields`, `populate_orders.sh:513`, `CommerceOrderService.java:109` |
| Seeded orders total $0 until a PATCH | True. Commerce prices from the channel price list, so the script PATCHes item prices and the order subtotal and total. | `populate_orders.sh:896`, `:929` |
| `Entitlement.name` has two conventions | True: machine keys for seeded definitions, labels for generated App definitions | See [Entitlement Definition Sources](#entitlement-definition-sources) |
| Orders link to project and contract only through custom fields | True | LPD-92222, `04-object-relationship.batch-engine-data.json` |
| One Time Purchases are orders with no `projectName` | Partly. An order is unassigned only when all four project fields are empty, and `salesforceProjectId` wins over `projectName`. | `useProjectOrders.ts:147` |
| The DETAIL page reads entitlements | False. The detail page reads orders. Only the Products list and the Utilization tab read entitlements. | `ProjectItemDetails.tsx`, `useProjectItems.ts:123` |
| The join uses `EntitlementDefinition.skuExternalReferenceCode` | False. The UI joins on `Entitlement.skuExternalReferenceCode`, and the sidecar joins through `C_ENTITLEMENT_DEFINITION_SKU`. | `useProjectItems.ts:139`, `EntitlementDefinitionService.java:123` |
| The delivery catalog is capped at 100 | Outdated. The cap is 20 pages of 100. | `useProjectCommerce.ts:35`, `:37` |

## Findings

1. **High. An approved usage report creates no overage order.** `C_USAGE_REPORT` has the action `UsageReportApproved` with executor `function#liferay-one-etc-spring-boot-object-action-usage-report-approved` (`client-extensions/liferay-one-batch/batch/03-object-definition.batch-engine-data.json:8072`). `client-extensions/liferay-one-etc-spring-boot/client-extension.yaml:133` declares the client extension, and `ObjectActionUsageReportApprovedRestController` handles the path. The controller does nothing unless the review status of the usage report is `approved`. For an approved report it only logs the warning "Unable to create an overage order for usage report". It creates no overage order and no Salesforce opportunity. Overage orders exist only in seed data (`scripts/seed/populate_overages.sh`).

1. **Resolved by LPD-110003. Entitlement generation now checks the order status.** Generation runs only for a completed order, so an open cart, an unpaid PayPal order (in progress), and a pending bank transfer order get no entitlements. Entitlements that carts created before this change stay in place, including the ones whose order item was removed (order item ID 0).

1. **High. Self service entitlements have no dates.** Self service order items carry no `startDate` or `endDate` custom fields, and generation copies those fields as they are (`EntitlementService.java:214`). The entitlement then never expires (`EntitlementService._getActiveEntitlements`, `:608`).

1. **Medium. The sidecar and the custom element disagree on the project of a self service order.** `ProductPurchaseApp` and `ProductPurchaseAIHub` write the project to `order-metadata.salesforceProjectId`. `EntitlementService._getProjectExternalReferenceCode` (`:710`) reads only the `salesforceProjectId` custom field. The custom element shows the order under the project (`useProjectOrders.ts:110`), but its entitlements have no project, so the Products list contract filter and the Utilization tab do not see them. `createAIHubOpportunity` copies the field for `AI_HUB` orders only, and only after the items exist (`CommerceOrderService.java:320`).

1. **Medium. Nothing repairs a missing entitlement.** A failed `POST /o/c/entitlements`, a definition created after the order, or a definition that becomes active later leaves the order item without its entitlement. Contract reconcile fixes only the contract and project links (`…/one/service/ContractService.java:758`).

1. **Medium. `EntitlementUpdate` ignores cancellation.** A Salesforce item that changes to Canceled keeps its entitlements at full length unless something also moves `effectiveEndDate` (`EntitlementService.java:530`).

1. **Low. Generation and update use different end dates.** Generation uses `endDate` (`EntitlementService.java:214`). Update uses the earlier of `endDate` and `effectiveEndDate` (`CommerceOrderItemUtil.getEntitlementEndDateInstant`). An item whose `effectiveEndDate` was trimmed before its entitlements were created starts with the longer date until the next update.

1. **Low. `calculateTax` PATCHes order items without their ERC.** `CommerceOrderService.java:109` to `:120` sends a body with prices only. If the ERC hint holds, each self service order item gets a new ERC at the Payment Method step.

1. **Low. The custom element reads a custom field that does not exist.** `getProjectName` falls back to `koroneiki-project` (`useProjectOrders.ts:140`), and `expando-columns.json` defines no such column on `CommerceOrder`.

1. **Low. Usage events have readers and no runtime writer.** `useProjectUsage.ts:158` reads `/o/c/usageevents` in one page of 500. Only `scripts/seed/populate_orders.sh` writes them.

1. **Low. `terminationStatus` is read and never written.** `CloudRestController.java:1098` and `:1344` read it. No code or script sets it.

1. **Low. `object-model.md` is stale on the SKU link.** It lists a soft link `CPInstance → EntitlementDefinition` on `skuExternalReferenceCode`. Commit `5cf8a2e974a12` moved the link to `C_ENTITLEMENT_DEFINITION_SKU`.

## Open Questions

1. **Does Liferay send a payload for `onAfterAdd` on a commerce order item?** `scripts/seed/populate_orders.sh:49` says that the add of a system object sends a null payload and logs a PortalCatapult error for every order item, and the script turns the action off while it seeds. If this is true for every add, `EntitlementGeneration` never runs at runtime, and entitlements come only from the seed and from manual work. Test with one Salesforce order item on a live instance.

1. Does Liferay retry a function object action whose endpoint answers 500? The code assumes no retry for generation.

1. Does Liferay write the order item custom fields before it fires `onAfterAdd`? The Source 1 item is added through an order PATCH that carries the custom fields. If the fields come later, generation sees no dates, and only a later update fixes them.

1. Is entitlement creation for an open cart intended (Finding 2), for example so that the next steps page can show the grant before payment completes?

1. Which code writes `C_AI_HUB_BETA_PRIVATE_ACCESS_REQUEST` and `C_PRODUCT_FEEDBACK`, and do they hang off orders in practice?

1. Does an order item PATCH regenerate the ERC (Hints Checked)? The code is written as if it does. This file did not test it.

1. What is the Liferay status of an order right after cart checkout for each payment method? The code treats pending (1) as the usual next status, but this file did not test it.