# Platform

This area covers the behavior that every feature of Liferay One shares rather than one of them. It includes exports and downloads, the product version list, the conventions that every list and form follows, and the privacy rules for data that the browser keeps. The technical rules that apply to every feature, such as query escaping, CSRF tokens, and failure handling, are in [`../technical/`](../technical/).

The actors are every user of the custom element and every service of the Spring Boot client extension.

Terms used in this file:

- **Quarterly version**: a DXP version named by year, quarter, and patch, for example `2025.Q4.3`.

## Exports and Downloads

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-003 | A CSV export quotes every cell and doubles each quote inside a cell. The file is UTF-8 with a byte order mark, so a spreadsheet opens text in every language correctly. | P1 | — | `MOD-EXPORTTOCSV`, `CLIENT-SPRING-BOOT-ORDERS`, `CLS-CSVUTIL` |
| REQ-PLATFORM-004 | A downloaded file keeps the file name that the server gives it. | P2 | — | `MOD-DOWNLOADFILEUTILS`, `MOD-FILEUTILS` |

## Product Versions

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-020 | The system keeps a list of released product versions from the Liferay releases feed. It refreshes the list on a schedule and at startup. When a refresh fails, the system keeps the last good list. | P1 | LPD-88254 | `CRON-SYNCPRODUCTVERSIONS`, `SVC-PRODUCTVERSIONSERVICE`, `LSN-PRODUCTVERSIONSERVICE-ONAPPLICATIONREADY` |
| REQ-PLATFORM-021 | Quarterly versions sort newest first, by year, then quarter, then patch. A quarterly version sorts above every other version. | P1 | — | `CLS-VERSIONCOMPARATOR`, `CLS-PRODUCTVERSION`, `HOOK-USEDXPPRODUCTVERSIONS` |
| REQ-PLATFORM-022 | A DXP version list shows only quarterly versions. | P1 | — | `HOOK-USEDXPPRODUCTVERSIONS` |
| REQ-PLATFORM-023 | The bundle list shows every quarterly DXP version from 2024.Q1 that has a bundle link, newest first. Each row links to the bundle of its version. | P2 | LPD-108730 | `HOOK-USEDXPPRODUCTVERSIONS`, `ROUTE-MY-ACCOUNT-PRODUCTERC` |
| REQ-PLATFORM-024 | Each DXP patch version links to the bundle URL in its release properties, and the link can end in .zip or .7z. When the release properties cannot be read or have no bundle URL, the refresh skips that version, its stored row stays unchanged, and a new version gets no row. A major version has no link. | P2 | LPD-108730 | `CRON-SYNCPRODUCTVERSIONS` |

## Forms and Formats

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-030 | A form checks email addresses, domains, IPv4 addresses, and MAC addresses before it sends them. Each line of a multiline field is checked alone. | P1 | — | `MOD-FORMVALIDATIONUTILS`, `MOD-SCHEMAUTILS`, `MOD-SERVERADDRESSUTILS` |
| REQ-PLATFORM-031 | A missing or invalid date shows a fallback value, not an error. A typed date that does not exist on the calendar is refused. | P1 | — | `MOD-DATEUTILS` |
| REQ-PLATFORM-032 | An address shows the street, the city, the region, the postal code, and the country name in the language of the user. An empty address shows a dash. | P2 | — | `MOD-FORMATADDRESS` |
| REQ-PLATFORM-033 | A marketing form reports success or failure within 8 seconds. | P2 | — | `HOOK-USEMARKETOFORM` |
| REQ-PLATFORM-034 | The custom element shows every date as its calendar day in UTC, and every time in UTC with the time zone named, so a date reads the same in every time zone and on every page. A new activation key starts on the current day in UTC by default. | P1 | LPD-112772 | `MOD-DATEUTILS` |
| REQ-PLATFORM-035 | A stored value, such as a filter value, a business event type, or a product name, shows through the language key that is the value in lowercase words joined by dashes. | P2 | — | `MOD-GETKEBABCASE` |

## Lists and Navigation

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-040 | The filters, the page, and the page size of a list are kept in the URL, so a shared link opens the same view. A change to the page size returns the list to page 1. | P1 | — | `HOOK-LISTVIEW-USEUPDATEURLPARAMS` |
| REQ-PLATFORM-041 | A search starts 500 milliseconds after the user stops typing. A new search starts again at the first page. | P2 | — | `HOOK-USEDEBOUNCE`, `HOOK-USEINFINITESEARCH` |
| REQ-PLATFORM-042 | A destructive action asks for confirmation and runs only after the user confirms it. The confirm button is disabled while the action runs. | P1 | — | `HOOK-USECONFIRMATIONMODAL`, `HOOK-USEMODALCONTEXT` |
| REQ-PLATFORM-043 | Each account logo and each data source keeps the same color on every visit. | P2 | — | `MOD-MYACCOUNT-PROJECTS-GETLOGOCOLOR`, `MOD-MYACCOUNT-PROJECTS-GETDATASOURCECOLOR` |
| REQ-PLATFORM-044 | Links inside the custom element stay inside the current site. | P2 | — | `MOD-SITEUTILS` |
| REQ-PLATFORM-045 | A keyword search on an object entry list in the Control Panel or over `/o/c/<objects>` returns the matching entries. The search also matches the title field of each related parent entry, so every parent object of a relationship has a title field. The batch sets the title field of each system object that is a parent. | P1 | LPD-114860 | `FLOW-OBJECT-ENTRY-SEARCH` |

## Privacy and Analytics

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-050 | Data that the browser keeps between visits uses the necessary cookie consent category unless the feature asks for another. A storage failure does not stop the page. | P1 | — | `CLIENT-LIFERAY-MARKETPLACESTORAGE`, `HOOK-USESTORAGE` |
| REQ-PLATFORM-051 | The browser sends an analytics event only when the analytics script is loaded on the page. | P2 | — | `CLIENT-LIFERAY-ANALYTICS` |

## Startup Checks

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-060 | When the connectivity check is on, the Spring Boot service checks each Google dependency one time at startup and logs the result. The dependencies are the LDP usage API, the composable and customer usage functions, the Salesforce function, Cloud Storage, and Pub/Sub. A dependency with no URL or no bucket reports that it is not configured. When a service account is set for a dependency, the check impersonates that service account. Otherwise the check uses the application default credentials. When the application default credentials do not resolve, the check logs an error and stops. A failed check does not stop the service. | P2 | LPD-108678 | `CLS-GOOGLECONNECTIVITYCHECK`, `LSN-GOOGLECONNECTIVITYCHECK-CHECKONSTARTUP` |

## Site Identity

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-070 | The title of the One home page is "Home - Liferay One". The title does not name the web ID of the instance. A user who signs in with no redirect goes to the One home page and not to /web/guest. | P2 | LPD-115068 | `FLOW-SITE-IDENTITY` |

## Impersonation

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-071 | When an administrator impersonates a user, every Liferay request from the custom element runs as the impersonated user. A request to another origin does not get the impersonated user ID. | P1 | LPD-116180 | `MOD-IMPERSONATIONUTILS`, `FLOW-IMPERSONATION` |
| REQ-PLATFORM-072 | When an administrator impersonates a user, the Spring Boot service uses the impersonated user as the current user. The service refuses the request when the real user is not an administrator. A provisioning administrator cannot impersonate. The Liferay calls that the service makes with the token of the request still run as the administrator, so a page that reads Liferay data through those calls shows the data of the administrator. | P1 | LPD-116180 | `SVC-USERACCOUNTSERVICE`, `FLOW-IMPERSONATION-SPRING-BOOT` |
| REQ-PLATFORM-073 | The data that the browser keeps between page loads belongs to one user. A page load as another user, or as an impersonated user, does not show it. | P1 | LPD-116180 | `CLIENT-FETCHER-PERSISTSWRCACHE`, `FLOW-IMPERSONATION` |
| REQ-PLATFORM-074 | While an administrator impersonates a user, the Spring Boot service accepts POST, PUT, PATCH, and DELETE requests, so that support can do what the user did, and it logs each one with the real user, the impersonated user, the method, and the path. The service refuses with status 403 the requests that act outside Liferay or that cannot be undone: provisioning, a trial change, the completion of an order, the generation of an activation key, an entitlement, or a free license key, and a cloud environment activation or manifest. When the property `liferay.one.impersonation.write.enabled` is false, the service refuses every POST, PUT, PATCH, and DELETE request while an administrator impersonates a user. | P1 | LPD-116180 | `CLS-IMPERSONATIONINTERCEPTOR`, `FLOW-IMPERSONATION-SPRING-BOOT` |

## Widget Configuration

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-080 | The links to support, to the Cloud console, and to Analytics Cloud come from the configuration of the widget, so each environment sets its own links. | P2 | — | `CTX-PROPERTIESCONTEXT` |

## Not Yet Built

| ID | Requirement | Priority | Tickets | Verified By |
| --- | --- | --- | --- | --- |
| REQ-PLATFORM-090 | The custom element shows labels, dates, and numbers in the language and format of the user on every page. | P1 | LPD-88263 | `FLOW-LOCALIZATION` |