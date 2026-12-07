# LPKG Generation

**Status:** Implemented on the `lpkg-one` branch. Ticket: LPD-74817.

This document describes how Liferay One turns the package files of a DXP app into an LPKG file that a customer environment can install. It records the context, the requirements, the architecture, and the implementation.

## Context

### What a Publisher Does Today

A publisher creates an app in the Publisher Dashboard (`NewAppFlow`). On the Build step, the publisher adds one or more packages. Each package has one or more files and one or more compatible Liferay versions (REQ-PUBLISHER-033). A file is a ZIP, WAR, or JAR file of 200 MB or less (REQ-PUBLISHER-034).

When the publisher submits the app, `AppPublish.processLiferayPackages` runs `PublisherAsset.process()` for each new package. That method does three things:

1. It uploads each file to Documents and Media, in the folder `publisher_assets/app_<productId>/app_<productId>_package_<id>`.

1. It creates one `PublisherAsset` entry for the package. Its `version` field holds the names of the compatible versions from the `LIFERAY-VERSIONS` picklist, joined by commas, for example `2025 Q1,2025 Q2`.

1. It creates one `PublisherAssetAttachment` entry for each file. The `sourceCode` field links to the document, and the `processed` field is `false`.

Nothing reads these entries after the upload. The `processed` field is never set.

### What a Customer Environment Does Today

An app is a virtual product (`createVirtualProduct`), so it has `productVirtualSettings`. The Spring Boot sidecar already serves files from the virtual file entries of a product:

- `POST /cloud/environments/{environmentId}/manifest` returns the `add-ons` array. Each add on has a `downloadURL`, a `sha256Checksum`, a `version`, and a `virtualEntryId`.
- `POST /cloud/products/{externalReferenceCode}/virtual-entry/{virtualEntryId}/download` streams one file.
- `POST /cloud/environments/{environmentId}/offline-activation-bundle` puts each file in a ZIP file at `add-ons/<fileName>`.

`CommerceProductVirtualSettingsService.fetchProductVirtualSettingsFileEntry(productId, version)` selects the file. It looks for an entry whose `version` is equal to the requested version. When no entry matches, it returns the entry with the highest `version` string (REQ-CATALOG-083). The manifest asks for `ProductVersion.extractQuarterlyPatchRelease(dxpVersion)`, for example `2025.Q1.5`.

The consumer of the manifest is the cloud operator in `cloud/operator/resources`. It downloads each add on by `virtualEntryId`, and it checks the file with `sha256Checksum`. It reads the `version` field but does not use it. For the offline bundle, `addon/extract.go` opens exactly `add-ons/<productId>.lpkg`, where `productId` is the external reference code of the product.

### The Gap

Nothing turns the uploaded package files into an LPKG file, and nothing adds a virtual file entry to the product. Today a DXP app has no file that a customer environment can download, unless an administrator adds one by hand.

A One administrator reviews each app before it is published. The LPKG files are not made when the publisher submits the app. The administrator approves the app first, and then generates the LPKG files from the page of the app in the Admin (`/admin/#/mp-apps/<productId>`).

### The Marketplace Reference

The Liferay Marketplace workspace had the same flow. `MarketplaceRestController.processPublisherAssetLinks` downloads the attachments, adds `liferay-marketplace.properties` to each file, and posts the result as a virtual file entry. It skips DXP apps.

PR 7186 of `is-solutions-delivery/liferay-portal` ("LPKG service migration", not merged) adds DXP apps. It groups the attachments by version. It sorts each JAR into API, Impl, or other by its `Bundle-SymbolicName`. It builds an API LPKG and an Impl LPKG, and it puts them in a parent LPKG with the other JARs.

This design reuses the flow of the PR, but it does not reuse these parts, because they do not work with the LPKG deployer of the portal (`modules/apps/static/portal-lpkg-deployer`):

| Part of the PR | Problem |
| --- | --- |
| A parent LPKG that holds nested LPKG files and JAR files | `ContainerLPKGUtil.deploy` treats a file as a container only when every entry is an LPKG file. At the first other entry, it stops and treats the file as a plain LPKG. The deployer then installs only the JAR and WAR entries, so it never installs the nested LPKG files. The PR builds the entries from a `HashMap`, so the result also changes from one run to the next. |
| `version` in `liferay-marketplace.properties` is the publisher asset version | `DefaultLPKGVerifier` runs `new Version(version)`. A value such as `2025 Q1,2025 Q2` is not an OSGi version, so the verifier rejects the file. |
| The file name `<app>-<version>.lpkg` | The version string holds spaces and commas. The deployer makes the symbolic name of the container from the file name, and a comma splits the `Bundle-SymbolicName` header. |
| The API and Impl split by `Bundle-SymbolicName` text | A name that contains `.api` or `-api` by accident goes in the wrong LPKG. The split has no use for a marketplace app. |

## Terms

- **Package**: a set of files and compatible versions that a publisher adds on the Build step. One package is one `PublisherAsset`.
- **Attachment**: one file of a package. One attachment is one `PublisherAssetAttachment`.
- **LPKG file**: a ZIP file with the extension `.lpkg`. It holds JAR and WAR files and a `liferay-marketplace.properties` file at the root.
- **Virtual file entry**: a `ProductVirtualSettingsFileEntry` of a product. It has a file (`src`) and a `version` string.
- **Version key**: the `key` of an entry of the `LIFERAY-VERSIONS` picklist, such as `2025Q1` or `74`. The picklist name of the same entry is `2025 Q1` or `7.4`.
- **Version list**: the value of `version` on a virtual file entry. It holds version keys and ranges of version keys, joined by commas, such as `71-74,2023Q3-2026Q3`.

## Requirements

These rows use the area code `LPKG` and the row schema of [`../README.md`](../README.md). `yarn plan:check` checks them.

### Generation

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| TECH-LPKG-010 | After an administrator approves a DXP app, the administrator generates its LPKG files with the Generate LPKG Files button on the page of the app in the Admin. The system makes one LPKG file for each package that has unprocessed attachments, and it does not make LPKG files when the publisher submits the app. | P1 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG`, `CLIENT-SPRING-BOOT-PRODUCTS`, `ROUTE-ADMIN-MP-APPS-PRODUCTID` |
| TECH-LPKG-011 | The system does not make an LPKG file for an app of any other type. The button shows only for an approved DXP app. | P1 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG`, `ROUTE-ADMIN-MP-APPS-PRODUCTID` |
| TECH-LPKG-012 | The LPKG file holds every JAR and WAR file of the package. Only attachments of the type `package`, or with no type, count. An attachment of the type `sourceCode` or `lpkg`, which the migration copies from the Marketplace, is ignored and stays unprocessed. A JAR or WAR attachment goes in under the last part of its name. For a ZIP attachment, the system takes each JAR and WAR file at any depth in the ZIP file and ignores the other entries. It also ignores an entry whose name starts with `._`, such as `__MACOSX/._app.jar`, because macOS adds that file to a ZIP file and it is not an archive. | P1 | — | `CLS-LPKGUTIL` |
| TECH-LPKG-013 | The LPKG file holds one `liferay-marketplace.properties` file at its root, with the values in [The LPKG Format](#the-lpkg-format). The file holds no nested LPKG file. | P0 | — | `CLS-LPKGUTIL`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-014 | The name of the LPKG file is `<app name> - <versionList> - <publisherAssetId>.lpkg`. The app name keeps only letters, digits, spaces, parentheses, `.`, `_`, and `-`, and it has a maximum of 100 characters. When nothing is left, the product ERC takes its place with the same rule, and then the product ID. Each comma of the version list becomes an underscore. | P0 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-015 | The `version` property of the LPKG file is a valid OSGi version, and it is higher for each new package of the same app. | P0 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-016 | The system adds the LPKG file to the product as one virtual file entry. The `version` of the entry is the version list of the package. | P0 | — | `SVC-COMMERCEPRODUCTVIRTUALSETTINGSSERVICE`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-017 | After the system adds the virtual file entry, it sets `processed` to `true` on each attachment of the package. | P1 | — | `SVC-PUBLISHERASSETSERVICE`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-018 | The system skips each package whose attachments are all processed. When no package is left, it does nothing, returns a count of 0, and the page says that every package already has an LPKG file. | P1 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-019 | Two requests for the same package at the same time make one virtual file entry, not two. | P1 | — | — |
| TECH-LPKG-020 | The `bundles` and `context-names` properties list each module of the package, so that App Manager shows the modules of the app after a deploy. | P1 | — | `CLS-LPKGUTIL`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |

### Refusals

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| TECH-LPKG-030 | The system refuses a request from a user who is not an Administrator or a Provisioning Administrator. | P0 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-031 | The system refuses a package whose version list is longer than 75 characters. | P1 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-032 | The system refuses a package with a version name that is not in the `LIFERAY-VERSIONS` picklist. | P1 | — | `SVC-LIFERAYVERSIONSERVICE`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-033 | The system refuses a package that holds no JAR or WAR file, an attachment with no file, a ZIP file with two entries of the same name, or a JAR, WAR, or ZIP file that is not a valid archive. When two attachments give a file with the same name, the file of the newer attachment (the higher ID) is used, so a publisher can upload a file again. | P1 | — | `CLS-LPKGUTIL`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-034 | When the system refuses or fails, it adds no virtual file entry and leaves `processed` as `false`, so the request can run again. It deletes every temporary file. The LPKG file holds every attachment of the package, processed or not, so a package that failed after its upload is built complete again on the next request. | P0 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-035 | When a package fails, the packages before it keep their LPKG files, and the page of the app shows the error message of the server. A new click continues with the packages that are left. | P1 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG`, `ROUTE-ADMIN-MP-APPS-PRODUCTID` |
| TECH-LPKG-036 | The system refuses an app that is not approved. | P0 | — | `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-037 | The system refuses an app that has no virtual settings, before it reads a package. | P1 | — | `SVC-COMMERCEPRODUCTVIRTUALSETTINGSSERVICE`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |
| TECH-LPKG-038 | For a paid app, each JAR and WAR file in the LPKG file holds `META-INF/marketplace.properties` with the values in [The App License File](#the-app-license-file), so that DXP starts the app only with a valid app license. A free app gets no such file, and the system removes a file of that name that the publisher uploaded. | P0 | — | `CLS-LPKGUTIL`, `REST-POST-PRODUCTS-PRODUCTID-LPKG` |

### Version Lists

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| TECH-LPKG-050 | The version list holds version keys, not picklist names. | P1 | — | `SVC-LIFERAYVERSIONSERVICE` |
| TECH-LPKG-051 | The version list writes each run of two or more consecutive versions as a range `<first>-<last>`, and each other version as a key alone. The order is the order of the versions, oldest first. | P1 | — | `CLS-LIFERAYVERSIONUTIL` |
| TECH-LPKG-052 | A product download serves the newest file whose version list holds the quarterly release or the 7.x version of the environment, as a key or inside a range. | P0 | — | `CLS-LIFERAYVERSIONUTIL`, `SVC-COMMERCEPRODUCTVIRTUALSETTINGSSERVICE` |
| TECH-LPKG-053 | A virtual file entry whose `version` is equal to the requested version matches first, so the entries from before this change still match as they do today. | P0 | — | `SVC-COMMERCEPRODUCTVIRTUALSETTINGSSERVICE` |
| TECH-LPKG-054 | When no version matches, a product download serves the file with the latest version, as REQ-CATALOG-083 states: for an environment newer than every version list of its family, the version list entry with the newest version; otherwise the entry with the latest `version` string; and when there is no such entry, the version list entry with the newest version of the same family, then of any family (D12). | P1 | — | `SVC-COMMERCEPRODUCTVIRTUALSETTINGSSERVICE` |

## Architecture

### Components

| Component | Where | Role |
| --- | --- | --- |
| `GenerateLPKGButton` | Custom element, `src/pages/Admin/Apps/AppDetail/components/GenerateLPKGButton` (new) | The button on the page of the app in the Admin. It shows for an approved DXP app, calls the new endpoint, and shows the result. |
| `Products` | Custom element, `src/services/spring-boot/Products.ts` (new) | The client of the new endpoint. |
| `ProductsRestController` | Spring Boot (new) | `POST /products/{productId}/lpkg`. Checks the permission and the app, then locks and runs the generation for each pending package. |
| `PublisherAssetService` | Spring Boot (new) | Reads the packages of a product and their attachments. Downloads the files. Sets `processed`. |
| `LiferayVersionService` | Spring Boot (new) | Reads the `LIFERAY-VERSIONS` picklist and converts the picklist names to version keys. |
| `LPKGUtil` | Spring Boot (new) | Builds the LPKG file and its properties. It makes no network call. |
| `LiferayVersionUtil` | Spring Boot (new) | Compacts version keys into a version list. Converts a DXP version to a version key. Matches a version key against a version list. It makes no network call. |
| `CommerceProductVirtualSettingsService` | Spring Boot (changed) | Adds a virtual file entry. Its lookup understands version lists. |

### Sequence

```mermaid
sequenceDiagram
    participant Pub as Publisher
    participant Adm as Administrator
    participant DXP as Liferay DXP
    participant SB as Spring Boot sidecar

    Pub->>DXP: Submit the app: files, PublisherAsset (version = "2025 Q1,2025 Q2"), PublisherAssetAttachment entries
    Adm->>DXP: Approve the app (workflow)
    Adm->>SB: Generate LPKG Files: POST /products/{productId}/lpkg
    SB->>SB: Check that the user is an administrator
    SB->>DXP: GET the product (no cache)
    SB->>SB: Check that the app is approved and is a DXP app
    SB->>DXP: GET the packages of the product with their attachments
    loop Each package with unprocessed attachments, in ID order
        SB->>DXP: GET the LIFERAY-VERSIONS picklist
        SB->>SB: Make the version list ("2025Q1-2025Q2")
        SB->>DXP: GET each attachment file
        SB->>SB: Build <app name> - <versionList> - <publisherAssetId>.lpkg
        SB->>DXP: POST the virtual file entry (file, version list)
        SB->>DXP: PATCH processed = true on each attachment
    end
    SB-->>Adm: {"count": 1}
```

The download side does not change, except for the lookup:

```mermaid
sequenceDiagram
    participant Op as Cloud operator
    participant SB as Spring Boot sidecar

    Op->>SB: POST /cloud/environments/{id}/manifest (dxpVersion 2025.Q2.3)
    SB->>SB: Convert 2025.Q2.3 to 2025Q2 and find the entry whose version list holds it
    SB-->>Op: add-ons [{downloadURL, sha256Checksum, version, virtualEntryId}]
    Op->>SB: POST /cloud/products/{erc}/virtual-entry/{virtualEntryId}/download
    SB-->>Op: <productERC>.lpkg
```

## Design Decisions

| # | Decision | Reason |
| --- | --- | --- |
| D1 | An administrator starts the generation with a button on the page of the app in the Admin, after the approval. Neither the publish nor an object action starts it. | An administrator reviews and approves each app before One serves its files, and then decides when to generate them. An action on `PublisherAsset` runs before the attachments exist. An action on `PublisherAssetAttachment` runs one time for each file, so two runs can start at the same time for one package. |
| D2 | One LPKG file for each `PublisherAsset`. | In One, one package is one `PublisherAsset`. The PR groups by version string because a Marketplace product can have several assets with the same versions. |
| D3 | A flat LPKG file, with no API and Impl split and no nested LPKG file. | The deployer installs a flat LPKG file correctly. See [The Marketplace Reference](#the-marketplace-reference). The Marketplace does not exist anymore, and One is the only source of apps, so the LPKG files do not need the Marketplace names to replace earlier installs. |
| D4 | The file name is `<app name> - <versionList> - <publisherAssetId>.lpkg`, for example `LPKG Healthchecks Info - 2026Q1 - 153537.lpkg`. In the app name, each run of other characters becomes one space, and the name has a maximum of 100 characters. When no character is left, the name is the product ERC with the same rule, and when that is empty too, the product ID. Each comma of the version list becomes an underscore, for example `74_2025Q1-2026Q2`. | The portal keeps the LPKG files of a catalog in one folder, and each file in the folder must have a different name. With one name for every file of a product, the portal adds ` (1)` to ` (50)` to the name, and then it refuses the next file. The app then gets no more LPKG files. The package ID makes each name different. The app name and the versions tell the customer what the file is. The deployer makes the `Bundle-SymbolicName` of the container from the file name with no change. Liferay LPKG files such as `Liferay Foundation - API.lpkg` show that spaces and hyphens are correct, but a comma, a semicolon, a quotation mark, or `=` splits the header. The offline bundles and the cloud operator do not use this name. Both offline bundles write `add-ons/<productERC>.lpkg`, and the operator keeps each file as `<virtualEntryId>.lpkg`. Each file has its own symbolic name, so a customer who deploys a file by hand removes the earlier file of the app first. |
| D5 | The LPKG `version` property is `<major>.<minor>.<micro>.<qualifier>`. The first three parts come from the app version of the Version step. The qualifier is the publisher asset ID with zeros in front to 12 digits. | The sidecar reads the app version from the `latest-version` specification of the product, which the Version step writes before the approval. `LPKGArtifactInstaller` updates an installed LPKG file only when the new version is higher. OSGi compares the qualifier as text, so without the zeros `99` is higher than `100`. A new package of the same app version therefore has a higher version. |
| D6 | One virtual file entry for each LPKG file. Its `version` is a version list with ranges. | A virtual file entry can hold more than one compatible version. Ranges keep the list short: all 17 versions of today fit in `71-74,2023Q3-2026Q3`. |
| D7 | The version list uses picklist keys. `PublisherAsset.version` keeps the picklist names. | Keys are short, and a DXP version converts to a key with no lookup. The object model does not change. |
| D8 | For a paid app (`price-model` is `Paid`), the system adds `META-INF/marketplace.properties` to each JAR and WAR file. It replaces a file of that name that the publisher uploaded. For a free app, it adds nothing and removes a file of that name that the publisher uploaded. | DXP reads the file and starts the bundles only when an installed app license matches these values. The values match the app license keys of `AppLicenseKeyGenerationService`: the product ID is the `app-entry-uuid` specification, or the product ERC, and the product version is `1` (`AppLicenseConstants`). Verified on DXP 2026.Q1.2: with no app license, the deploy fails with "This application does not have a valid license" and DXP rolls back the bundles. With a production key that the customer made with Create License Key in My Account, DXP logs "license validation passed", and every bundle of the LPKG file starts. A JAR file from the Marketplace can still hold this file, and DXP would then ask for a license for a free app. |
| D9 | The endpoint reads the packages of the product with a filter on `r_productEntryToPublisherAsset_CProductId` and the product ID. When the portal returns 400, the endpoint reads them again with a filter on `r_productEntryToPublisherAsset_CPDefinitionId` and the product definition ID. | The relationship field has one of two names, and the name depends on the `product-versioning-new-primary-key` feature. The custom element reads the feature in the browser, but the sidecar cannot read it. A filter on a field that does not exist makes the portal return 400, so the endpoint cannot filter on both fields in one query. |
| D10 | Only an Administrator or a Provisioning Administrator can send the request (`AdminPermission`). | The generation is a step of the review of an app, and the publisher does not start it. |
| D11 | The controller holds its own `KeyedLock`, not the shared bean. | The shared bean has 64 lock slots, and `CloudRestController` uses it for environment activation. A download of large files that holds a slot can block an activation that hashes to the same slot. |
| D12 | When no version list holds the requested key, the lookup serves the version list entry with the newest version of the same family (7.x or quarterly) only when the environment is newer than that version. A blank requested version uses the newest version of any family. An older environment, or a version with no key, gets the current fallback to the latest `version` string, and a version list entry only when there is no older entry: the newest of the same family, then the newest of any family. | A version list does not sort as a string: `73-74` comes after `2023Q3-2026Q3`, so the string fallback sends a 7.x file to a quarterly environment. A new quarterly release that no publisher has selected yet gets the newest quarterly file. An older release does not get a file built for later releases while an entry from before this change exists. The string fallback applies only to the entries from before this change. A change to the newest entry ID changes which file a product with old entries serves, and REQ-CATALOG-083 states the current rule. |
| D13 | One request generates every pending package of the app, in the order of the package IDs, and returns the count. | The administrator does one action for the app. The ID order gives an older package a lower LPKG version. A package that is already processed is skipped, so a second click continues after a failure. The unprocessed attachments decide only whether a package runs. The LPKG file holds every attachment of the package, because a failure while the attachments are marked can leave some of them processed, and an LPKG file of the rest would replace the complete one in the lookup. |
| D14 | The endpoint reads the product with `CommerceProductService.getProduct`, not `fetchProduct`. | `fetchProduct` uses the `product` cache, which keeps an entry for one hour. An app that the administrator approved in that hour still shows as pending in the cache. |
| D15 | The icon URL uses the product image with the `app-icon` tag, or the image with the lowest priority when no image has the tag. The URL is `<portal URL>/o/commerce-media/accounts/-1/images/<imageId>?download=false`. | The server of the customer reads the icon with no session. The thumbnail of the admin catalog API uses the account `-9223372036854775808`, and a guest gets 404 for that URL. A guest gets the image for the account `-1`. The storefront uses the same image and the same account (`marketplace-apps-icon/ddm-template.ftl`). |
| D16 | When the app has no virtual settings, the endpoint returns 409 with the message "The app has no virtual settings". It does not create the settings. `CommerceProductVirtualSettingsService.fetchProductVirtualSettings` reads the settings from the HTTP response, and it returns `null` when the portal returns 204 with no content. | The publisher dashboard creates the settings with each app, so only an app that a script or an import created can have none. The admin catalog API creates settings only through a PATCH of the product, and that PATCH sends an approved app back to the workflow as pending. The generated client method `getProductIdProductVirtualSettings` does not return `null` for the 204 response. It throws `StringIndexOutOfBoundsException` when it parses the empty content, so the request failed with 500. |
| D17 | The endpoint marks each attachment with its own PATCH, not with the batch endpoint of the object. | The batch endpoint runs as an asynchronous import task, so `processed` would not be set when the request returns, and a second request could build the same package again. A package has few attachments. |

## The LPKG Format

The LPKG file is a ZIP file. It holds the JAR and WAR files at its root, with their own file names, and `liferay-marketplace.properties`.

| Property | Value |
| --- | --- |
| `bundles` | One entry for each JAR or WAR file whose manifest has `Bundle-SymbolicName`, in file name order: `<Bundle-SymbolicName>#<Bundle-Version>#<Web-ContextPath with no leading slash>#`. The format is the format that `LPKGDeployerRegistrar` reads. |
| `category` | The name of the category of the product in the `marketplace-category` vocabulary, in title case (`payment-methods` becomes `Payment Methods`). The category names are language keys, and the custom element holds their labels. When the product has no such category, its first category. When it has no category, empty. |
| `context-names` | The name without `.war` of each WAR file that has no `Bundle-SymbolicName` |
| `description` | The `en_US` description of the product, with the HTML removed (`HtmlUtil.stripHtml`) |
| `icon-url` | The absolute URL of the app icon that a guest can read, so that the icon shows on the server of the customer (D15) |
| `remote-app-id` | The product ID |
| `required` | `false` |
| `restart-required` | `false` |
| `title` | The `en_US` name of the product |
| `version` | See D5. The app version `2.1` and the package `135670` give `2.1.0.000000135670`. An app version that does not start with a number gives `1.0.0`. |

### The App License File

For a paid app, each JAR and WAR file holds `META-INF/marketplace.properties` (D8).

| Property | Value |
| --- | --- |
| `license-version` | `1.0.0`, the version of the license file that DXP 2026 reads |
| `product-id` | The `app-entry-uuid` specification of the product, or the product ERC when the specification is empty |
| `product-version-id` | `1`, the product version of the app license keys |

These values follow `MarketplaceUtil.createProductProperties` in the Marketplace workspace. The `marketplace-category` vocabulary is `ProductVocabulary.APP_CATEGORY` in the custom element.

## The Version List

### Version Keys

Each entry of the `LIFERAY-VERSIONS` picklist has a key and a name:

| Key | Name |
| --- | --- |
| `71`, `72`, `73`, `74` | `7.1`, `7.2`, `7.3`, `7.4` |
| `2023Q3` through `2026Q3` | `2023 Q3` through `2026 Q3` |

The sidecar reads the picklist to convert each name of `PublisherAsset.version` to its key. `ProductVersionService` already reads a picklist this way (`LT_PORTAL_VERSION`). The code does not derive the key from the name with a text rule, because a new picklist entry can break that rule.

### Order

Each key has a family and a number:

- A quarterly key `yyyyQn` is in the quarterly family, with the number `yyyy * 4 + (n - 1)`.
- A 7.x key `7m` is in the 7.x family, with the number `m`.

Two keys are consecutive when they are in the same family and their numbers differ by one. A range never crosses families.

### Compacting

1. Convert the names to keys, and remove duplicates.

1. Sort the keys by family (7.x first) and then by number.

1. Group consecutive keys into runs.

1. Write a run of one key as the key, and a run of two or more keys as `<first>-<last>`.

1. Join the runs with commas.

| Selected | Version List |
| --- | --- |
| `2025 Q1`, `2025 Q2`, `2025 Q3`, `2025 Q4` | `2025Q1-2025Q4` |
| `2024 Q3`, `2024 Q4`, `2025 Q1`, `2025 Q2` | `2024Q3-2025Q2` |
| `2024 Q1`, `2025 Q1`, `2025 Q2`, `2025 Q3` | `2024Q1,2025Q1-2025Q3` |
| `7.3`, `7.4`, `2023 Q3` | `73-74,2023Q3` |
| All 17 | `71-74,2023Q3-2026Q3` |

The longest list of today comes from every second version, 54 characters. The column holds 75 characters, so TECH-LPKG-031 cannot fail with the current picklist. It can fail after some more years of new versions.

### Matching

`fetchProductVirtualSettingsFileEntry(productId, version)` uses this order:

1. **Exact match.** Return the entry whose `version` is equal to the requested version. This keeps the entries from before this change (TECH-LPKG-053).

1. **Version list match.** Convert the requested version to a key. For a quarterly release, use `ProductVersion.extractQuarterlyRelease`, then remove the dot: `2025.Q2.3` becomes `2025.Q2`, then `2025Q2`. For a 7.x version, use `7` and the minor number: `7.4.13-u102` becomes `74`. Return the entry with the highest ID whose version list holds that key, as a key alone or between the two ends of a range.

1. **Newest version list.** Find the version list entry whose newest key in the family of the requested key is the newest. When two entries have the same newest key, take the one with the higher ID. Return it when the requested key is newer than that key, or when the requested version is blank, as `_hasAddOn` sends; a blank version uses the keys of both families.

1. **Fallback.** Return the entry with the latest `version` string from the entries that are not version lists, as before (D12). A requested version that converts to no key, such as `8.0`, skips step 3 and comes here.

1. **Last resort.** When there is no such entry, return the entry that step 3 found, even for an older environment. When step 3 found none, because every version list is in the other family or the version has no key, return the version list entry with the newest key of any family. The lookup returns `null` only for a product with no file entry.

An entry is a version list when each part between commas is one key or a range of two keys in the same family. `7.4` and `2025.Q1.5` are not version lists.

The `version` field of the manifest returns the version list as it is stored. The cloud operator does not read it.

## Implementation

### Spring Boot

All paths are under `client-extensions/liferay-one-etc-spring-boot/src/main/java/com/liferay/one`.

| File | Contents |
| --- | --- |
| `util/LiferayVersionUtil.java` (new) | `compact(Collection<String>)` follows [Compacting](#compacting) and throws `IllegalArgumentException` for a key in neither family. `contains(String, String)` splits on commas and returns `false` for a value that is not a key, such as `7.4` or `2025.Q1.5`. `getLatestOrdinal(String, String)` returns the position of the newest key of the list in the family of the second key, or in both families when that key is blank, and `-1` when there is none. `isVersionList(String)` tells a version list from an old `version` value. `toVersionKey(String)` returns the quarterly key, the 7.x key, or blank. |
| `util/LPKGUtil.java` (new) | `createLPKGFile(Properties, Path, String, Map<String, File>, Properties)` writes the files in name order, then `liferay-marketplace.properties`. When the first argument is not `null`, it writes each file again with those properties as `META-INF/marketplace.properties` (D8). When it is `null`, it writes again only a file that holds `META-INF/marketplace.properties`, without that file. `createAppLicenseProperties(String)` builds [The App License File](#the-app-license-file). `createMarketplaceProperties(Map<String, File>, String, Product, String)` builds [The LPKG Format](#the-lpkg-format) from the files, the icon URL, the product, and the version, and throws `IllegalArgumentException` for a file that is not a valid archive. `createLPKGFile` throws it too when a JAR or WAR file cannot be written again. `getVersion(String, long)` builds the version of D5. `getDeployableFiles(Path, File, String)` returns a JAR or WAR file under the last part of its name, writes each JAR and WAR entry of a ZIP file to the directory under the last part of its name, so that an entry such as `../../x.jar` cannot write outside the directory, ignores an entry whose name starts with `._`, and throws `IllegalArgumentException` for two entries with the same name or for a ZIP file that is not a valid archive. |
| `service/LiferayVersionService.java` (new) | `getVersionKeys()` reads the `LIFERAY-VERSIONS` entries once per request and maps each name to its key. `getVersionList(Map<String, String>, String)` converts the names of a package to keys with that map, and returns the compact version list. An unknown name or an empty list throws `IllegalArgumentException`. |
| `service/PublisherAssetService.java` (new) | `fetchPublisherAsset(long)` reads `/o/c/publisherassets/{id}?nestedFields=publisherAssetToAttachment` and returns `null` for a missing entry. `downloadPublisherAssetAttachment(Path, JSONObject)` downloads `sourceCode.link.href` into the directory. `getPublisherAssetJSONObjects(long, long)` reads every package of a product, with its attachments (D9). `patchPublisherAssetAttachmentProcessed(long)` sets `processed`. |
| `service/CommerceProductVirtualSettingsService.java` (changed) | `addProductVirtualSettingsFileEntry(File, long, String)` posts the file with its version list to the virtual settings ID that the controller already read. `fetchProductVirtualSettingsFileEntry(long, String)` follows [Matching](#matching). The `productVirtualSettingsFileEntryChecksum` cache uses `src` as the key, so a new entry gets its own checksum. |
| `service/CommerceProductService.java` (changed) | `getIconURL(Product)` reads the product images and returns the absolute guest URL of the app icon (D15), or `null` when the product has no image. |
| `ProductsRestController.java` (new) | `POST /products/{productId}/lpkg`, method `postProductsLPKG`. Returns `{"count": <number of LPKG files>}`. |

The controller does these steps:

1. Call `AdminPermission.check(jwt)` (D10).

1. Read the product (D14). Return 404 when it does not exist, 409 when it is not approved, and 400 when its `type` specification is not `dxp`. Return 409 when it has no virtual settings (D16).

1. Read the packages of the product (D9), keep each package that has an unprocessed `package` attachment, and sort them by ID (D13). Return a count of 0 when none is left.

1. Read, once for the request, the app license properties (D8), the `latest-version` specification for the version of D5, the icon URL (D15), and the `LIFERAY-VERSIONS` keys.

1. For each package that is left, run the next steps inside its own `KeyedLock` on the package ID (D11). Read the package again inside the lock, so that a second request sees the attachments that the first request processed. Select the attachments where `processed` is `false`.

1. Make the version list. Return 400 for an unknown version or a list longer than 75 characters.

1. Create a temporary directory. Return 400 for an attachment with no file. Download each `package` attachment in ID order, and collect the deployable files; a file of a newer attachment replaces a file with the same name. Return 400 when there is no file.

1. Build `<app name> - <versionList> - <publisherAssetId>.lpkg` (D4) with the version of D5. Return 400 when a file is not a valid archive.

1. Add the virtual file entry, then set `processed` on each attachment with its own PATCH (D17).

1. In a `finally` block, delete the temporary directory.

1. Return 200 with the count of LPKG files.

A refusal stops the request at that package. The packages before it keep their LPKG files. Each message names the package ID.

An unexpected failure logs `Unable to generate LPKG for publisher asset <id>`, and the handler of `OneBaseRestController` returns 500.

### Custom Element

All paths are under `client-extensions/liferay-one-custom-element/src`.

- `services/spring-boot/Products.ts` (new): `postLPKG(productId)` with `new OneSpringBootOAuth2('/products')`.
- `pages/Admin/Apps/AppDetail/components/GenerateLPKGButton/GenerateLPKGButton.tsx` (new): renders only when `workflowStatusInfo.code` is approved and the `type` specification is `dxp`. A click calls `Products.postLPKG`, and a toast shows the count, the message that every package already has an LPKG file, or the error detail of the server.
- `pages/Admin/Apps/AppDetail/AppDetail.tsx`: shows the button next to the name of the app. `TagsSection` moves to `components/TagsSection`, so that the page stays under 400 lines.
- `i18n/en_US.ts`: the new language keys. The other language files fall back to `en_US`.
- The publish flow (`AppPublish.ts`, `PublisherAsset.ts`) does not change.

### Visuals

`yarn viz:check` exits 0. The `apis` extractor reads the controllers and the spring-boot services directly. `tools/visuals/apis/config.json` holds only audit flags and public endpoints, so it needs no change.

## Tests

| Test | Covers |
| --- | --- |
| `LiferayVersionUtilTest` | A run in one year, a run across years, gaps, every second version, a 7.x run next to a quarterly key, all 17 versions, duplicates and order, an unknown key. `contains` at the first end of a range, at the last end, in the middle, one before, one after, on a single key, and on values that are not keys. `toVersionKey` for `2025.Q2.3`, `2025.q2`, 7.x versions, `6.2`, `7.10`, blank, and `null`. `getLatestOrdinal` in one family, in both families, and with no match. `isVersionList` for lists, single keys, old values, a range across families, and a range of three keys. `getOrdinal` across a year and across families. |
| `LPKGUtilTest` | The LPKG file is flat and in a fixed order, with the properties file last. The properties take the bundles and context names from the manifests, the app category in title case, a description with no HTML, the absolute icon URL, and the version. A file that is not a valid archive throws, in the properties and in the rewrite. The version takes the first three numbers of the app version, falls back to `1.0.0`, and a higher package ID gives a higher version. A ZIP file gives each JAR and WAR entry, an entry name with `..` stays in the directory, other files and `._` entries are ignored, and two entries with the same name or an invalid ZIP file throw. The app license file replaces the file of the publisher and keeps the other entries. With no app license, the file of the publisher is removed and a JAR file without it goes in unchanged. |
| `LiferayVersionServiceTest` | Names become a compact version list from the keys of one picklist read. An unknown name and an empty list throw. |
| `PublisherAssetServiceTest` | The read asks for the attachments and returns `null` for a missing asset. The list filters by the product ID and asks for the attachments. When the portal returns 400, the list filters by the product definition ID. The download writes the file into the directory. The patch sets `processed`. |
| `CommerceProductVirtualSettingsServiceTest` | The current tests, and: the add method posts the version list to the given virtual settings ID, the settings are `null` for a response with no content, an error status throws, the newest entry whose version list holds the key, an exact match before a version list match, the newest version list of the same family when no list holds the key, the old entries before a newer version list for an older version, the newest version list when no old entry exists, the newest version list of the other family for a 7.x version or a version with no key, and the old fallback for a version with no key. |
| `ProductsRestControllerTest` | One virtual file entry named `<app name> - <versionList> - <publisherAssetId>.lpkg` with the version list, `2.1.0.000000000042`, the bundle, and the absolute icon URL in the properties, only the unprocessed attachment marked, and a count of 1. Two pending packages in ID order and a processed package skipped. The newer of two attachments with the same file name. 400 for an attachment with no file. Refused without the admin permission. 404 for an unknown product. 409 for a pending app. 409 for an app with no virtual settings, before a package is read. Only attachments of the type `package` are read and marked, and the LPKG file holds the processed attachments of a pending package too. 400 for a cloud app, a long version list, an unknown version, no deployable file, and a file that is not a valid archive. A count of 0 when every attachment is processed. An underscore in the file name for each comma of the version list. A space for each run of characters that a file name cannot hold, the product ERC with the same replacement when no character is left, the product ID when the ERC is blank, and an app name of 100 characters or less. No `processed` change and no temporary directory after a failed post. The app license file in the JAR file of a paid app, with the `app-entry-uuid` or the ERC as the product ID, and no such file for a free app. |
| `CommerceProductServiceTest` | The current tests, and: the icon URL uses the image with the `app-icon` tag, uses the image with the lowest priority when no image has the tag, is absolute for the account `-1`, and is `null` without images. |
| `Products.test.ts` | The client posts to `/products/{productId}/lpkg` and returns the count. |
| `GenerateLPKGButton.test.tsx` | No button for a pending app or for a cloud app. The count toast, the toast for no pending package, and the error detail toast. |

The plan rows are `CLS-LIFERAYVERSIONUTIL`, `CLS-LPKGUTIL`, `SVC-LIFERAYVERSIONSERVICE`, `SVC-PUBLISHERASSETSERVICE`, `SVC-COMMERCEPRODUCTSERVICE`, `REST-POST-PRODUCTS-PRODUCTID-LPKG`, and `CLIENT-SPRING-BOOT-PRODUCTS`. The button test carries `ROUTE-ADMIN-MP-APPS-PRODUCTID`.

[`lpkg-generation-testing.md`](./lpkg-generation-testing.md) gives every command for the automated tests, the local test, and the deploy test. In short, to check by hand:

1. Start the local environment, and deploy the custom element and the sidecar.

1. Publish a DXP app with one JAR file and one ZIP file, and select 2025 Q1 through 2025 Q4.

1. Approve the app. Open it in Admin → Apps, and click Generate LPKG Files.

1. Confirm that the product has one virtual file entry with the version `2025Q1-2025Q4`, and that each attachment shows `processed` as `true`.

1. Download the file, and copy it to `<bundles>/deploy`. The log must show the bundles start, with no `LPKGVerifyException`.

## Commits and Pull Request

Follow `rules/pr-hygiene.md`:

1. `LPD-74817 Generate LPKG files for approved DXP apps from the admin page` holds the Spring Boot code, the custom element code, and the language keys.

1. `LPD-74817 Test the LPKG generation of approved DXP apps` holds the tests and the plan rows.

1. `LPD-74817 Document the LPKG generation of approved DXP apps` holds this file and its row in `specs/technical/README.md`.

Run `/format-source`, `./gradlew build`, `yarn lint`, the tests, `yarn plan:check`, and `yarn viz:check` before you send the pull request.

## Out of Scope

These are separate tickets:

- When a publisher deletes a package (`BaseAppPublish`), delete its virtual file entry.
- Generation for every app that is already published. The button works for one app at a time, because the attachments of those apps are not processed. A run over every app needs a script.
- A test for two requests at the same time (TECH-LPKG-019).

## Risks

| Risk | Effect | Action |
| --- | --- | --- |
| The request is synchronous, and an app can have several packages with files of 200 MB. | The browser request can time out while the sidecar still works. The sidecar finishes, so the result is correct, but the administrator sees an error. A second click returns the count of the packages that are left. | Measure with a large package. If necessary, return 202 and run the work in the background. `processed` already shows the result. |
| More versions are added to the picklist each year. | A publisher who selects every second version can go over 75 characters in some years. | TECH-LPKG-031 refuses the package with a clear message. Split the list across entries if this happens. |

## References

- Marketplace: `workspaces/liferay-marketplace-workspace/client-extensions/liferay-marketplace-etc-spring-boot`, `MarketplaceRestController.processPublisherAssetLinks` and `MarketplaceUtil`.
- PR 7186 of `is-solutions-delivery/liferay-portal`, "LPKG service migration".
- LPKG deployer: `modules/apps/static/portal-lpkg-deployer/portal-lpkg-deployer-impl`, `ContainerLPKGUtil`, `DefaultLPKGVerifier`, `LPKGBundleTrackerCustomizer`.
- Cloud operator: `cloud/operator/resources/internal/provisioning/client.go`, `internal/addon/extract.go`, `internal/addon/sync.go`.
- One: `CloudRestController`, `CommerceProductVirtualSettingsService`, `ProductVersion`, `PublisherAsset.ts`, `NewAppPackagesModal.tsx`, `AppDetail.tsx`, `ObjectActionCommerceProductDefinitionUpdateRestController` (the approval).
- Requirements: REQ-PUBLISHER-033, REQ-PUBLISHER-034, REQ-PUBLISHER-055, REQ-CATALOG-083.