# Testing the LPKG Generation

This guide tells you how to test the LPKG generation of [`lpkg-generation.md`](./lpkg-generation.md). It has three parts:

1. Run the automated tests. They need no running portal.

1. Publish a DXP app on a local environment, approve it, generate the LPKG files from the Admin, and check the LPKG file that the sidecar makes.

1. Deploy that LPKG file on a Liferay DXP bundle, and check that the bundles start.

Run every command from `workspaces/liferay-one-workspace`, unless a step says otherwise.

## Part 1. The Automated Tests

### Spring Boot

Run the tests for the classes that the change adds or changes:

```bash
./gradlew :client-extensions:liferay-one-etc-spring-boot:test \
	--tests "com.liferay.one.ProductsRestControllerTest" \
	--tests "com.liferay.one.service.CommerceProductServiceTest" \
	--tests "com.liferay.one.service.CommerceProductVirtualSettingsServiceTest" \
	--tests "com.liferay.one.service.LiferayVersionServiceTest" \
	--tests "com.liferay.one.service.PublisherAssetServiceTest" \
	--tests "com.liferay.one.util.LPKGUtilTest" \
	--tests "com.liferay.one.util.LiferayVersionUtilTest"
```

Gradle prints nothing for a test that passes. Read the totals in the reports:

```bash
grep \
	--no-filename \
	--only-matching \
	'testsuite name="[^"]*" tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' \
	client-extensions/liferay-one-etc-spring-boot/build/test-results/test/TEST-com.liferay.one.*{ProductsRestController,PublisherAsset,LPKG,LiferayVersion,CommerceProductServiceTest,CommerceProductVirtualSettings}*.xml
```

The expected result is 110 tests with 0 failures and 0 errors:

| Test Class | Tests | What It Proves |
| --- | --- | --- |
| `ProductsRestControllerTest` | 24 | The endpoint builds one `<app name> - <versionList> - <publisherAssetId>.lpkg` file for each pending package in ID order, posts it with the version list, marks only the unprocessed attachments, and returns the count. It refuses a user who is not an administrator, and it returns 404, 409, and 400 for the other refusals. It returns 409 for an app with no virtual settings. Each JAR file of a paid app holds the app license file, and a free app has none. It deletes the temporary directory after a failure. It reads only attachments of the type `package`, the LPKG file holds the processed attachments of a pending package too, a newer attachment replaces a file with the same name, and an attachment with no file gets 400. |
| `CommerceProductServiceTest` | 32 | The icon URL uses the `app-icon` image, falls back to the image with the lowest priority, and uses the guest account `-1`. The other tests cover the current product methods. |
| `CommerceProductVirtualSettingsServiceTest` | 15 | The lookup finds a version inside a range, prefers an exact match, serves the newest version list of the same family for a newer version, keeps the old fallback, prefers the old entries for an older version, and falls back to a version list of any family before it returns nothing. The add method posts the version list. The settings are `null` when the portal returns no content, and an error status throws. |
| `LiferayVersionUtilTest` | 16 | The compacting, the range match, the newest key of a list, the check for a version list, and the conversion of a quarterly or 7.x version to a version key. |
| `LPKGUtilTest` | 14 | The LPKG file is flat, the properties are correct, the app license file replaces the file of the publisher, a free app loses the file of the publisher, an invalid archive throws, the version comes from the app version and the package ID, and a ZIP file gives its JAR and WAR files but not the `._` files of macOS. |
| `LiferayVersionServiceTest` | 3 | The picklist names become a version list. |
| `PublisherAssetServiceTest` | 6 | The reads and the writes of the publisher asset objects. The list of packages uses the product definition ID when the portal does not have the product ID field. |

Run the full suite before you send the pull request. The lookup change affects `CloudRestController`, so its tests must pass too:

```bash
./gradlew :client-extensions:liferay-one-etc-spring-boot:test
```

### Custom Element

```bash
cd client-extensions/liferay-one-custom-element

yarn test \
	src/pages/Admin/Apps/AppDetail \
	src/services/spring-boot/Products.test.ts
```

The expected result is 6 tests that pass:

- The button does not show for a pending app or for a cloud app.
- A click shows the count of LPKG files, the message that every package already has an LPKG file, or the error detail of the server.
- The client posts to `/products/{productId}/lpkg`.

### Checks

```bash
yarn plan:check
yarn viz:check
```

`yarn viz:check` must exit 0. `yarn plan:check` must report no gap and no requirement error for the `LPKG` rows. A stale row for `class:BaseService` exists on `master-temp` before this change. It does not come from this change.

## Part 2. Publish a DXP App Locally

### Prepare the Environment

Data loss warning. The local Docker stack is shared by every checkout and worktree on your machine. A deploy from this branch replaces the custom element and the sidecar that the other checkouts use. To keep them apart, give this worktree its own instance with the `/one-worktree-instance` skill.

1. Start the environment with the `/one-env-up` skill. Liferay is ready when `http://localhost:8080/c/portal/status` returns 200, and the sidecar is ready when `http://localhost:58081/ready` returns 200.

1. Deploy the custom element:

	```bash
	./gradlew \
		:client-extensions:liferay-one-custom-element:clean \
		:client-extensions:liferay-one-custom-element:deploy \
		-Ddeploy.docker.container.id=$(docker ps --filter "name=^liferay$" --quiet)
	```

1. Rebuild the sidecar image, and recreate its container. A plain `deploy` does not change the code that the sidecar runs:

	```bash
	./gradlew :client-extensions:liferay-one-etc-spring-boot:buildDockerImage

	docker compose up --detach --force-recreate liferay-one-etc-spring-boot
	```

1. Wait until `curl --fail --silent http://localhost:58081/ready` succeeds.

1. Confirm that the sidecar can read the package objects. The `liferay-one-etc-spring-boot-oahs` application in `client-extension.yaml` must have the scopes `c_publisherasset.everything.read` and `c_publisherassetattachment.everything`. Without them, the sidecar gets 403 from `/o/c/publisherassets`, and the button shows an unexpected error.

1. Confirm that the tax category "General - Electronically Supplied Services" exists in Commerce → Tax Categories. The Pricing step of the publish needs it, and a new local environment does not always have it. When it is missing, the submit fails. Add it in Commerce → Tax Categories with that name.

1. Follow the sidecar log in a second terminal. Keep it open for the rest of the test:

	```bash
	docker compose logs --follow liferay-one-etc-spring-boot | grep --line-buffered "LPKG"
	```

### Prepare the Package Files

Make two small files to upload. A JAR file needs no real code for this test, because the test checks the LPKG file and not the module:

```bash
mkdir -p /tmp/lpkg-test/zip

cd /tmp/lpkg-test

echo "Bundle-SymbolicName: com.example.lpkg.api" > MANIFEST.MF

jar --create --file com.example.lpkg.api.jar --manifest MANIFEST.MF

cp com.example.lpkg.api.jar zip/com.example.lpkg.impl.jar

echo "Read me" > zip/README.md

(cd zip && zip --quiet --recurse-paths ../package.zip .)
```

You now have `com.example.lpkg.api.jar` and `package.zip`. The ZIP file holds one more JAR file and one file that the LPKG file must not contain.

To check that a real module starts in Part 3, upload a real module JAR file instead of the test JAR files.

### Publish the App

1. Open `http://one.localhost:8080`, and sign in as `apppublisher@publisher.com` with the password `test`. This user is a member of the publisher account `ACCNT-021`.

1. Open `http://one.localhost:8080/my-account/publisher-dashboard#/newapp/publisher`. On an instance of the `/one-worktree-instance` skill, the site is under `/web/one`, for example `http://<instance>.localhost/web/one/my-account/publisher-dashboard#/newapp/publisher`.

1. Complete the Profile step with any values.

1. On the Build step, select **DXP App** as the app type.

1. Add a package. Upload `com.example.lpkg.api.jar` and `package.zip`. Select the compatible versions 2025 Q1, 2025 Q2, 2025 Q3, and 2025 Q4.

1. Complete the other steps, and submit the app.

The publish must complete with no error toast. The sidecar log must show no `LPKG` line, because the publish does not generate the LPKG files.

### Approve the App and Generate the LPKG Files

1. Sign in as `test@liferay.com`. Open the user menu, then My Workflow Tasks. Assign the `review` task of the app (workflow "One Product Review") to yourself, and choose Approve.

1. Open the Admin page of the app, `http://one.localhost:8080/admin/#/mp-apps/<productId>`. The Generate LPKG Files button shows next to the name of the app. It does not show while the app is pending, and it does not show for an app that is not a DXP app.

1. Click Generate LPKG Files.

The toast must say "The number of generated LPKG files is 1." The sidecar log must show one line:

```text
POST LPKG for product <productId>
```

Click the button again. The toast must say "Every package of the app already has an LPKG file."

## Part 2a. Check the Result

The commands below use the administrator account, `test@liferay.com` with the password `test`.

### Find the Product

Search for the product by the name that you gave the app:

```bash
curl \
	--get \
	--data-urlencode "search=<App Name>" \
	--silent \
	--url "http://localhost:8080/o/headless-commerce-admin-catalog/v1.0/products" \
	--user "test@liferay.com:test" \
	| jq '.items[] | {externalReferenceCode, id, productId}'
```

Write down the three values. `id` is the product definition ID, and `productId` is the product ID.

### Check the Package

Read the package and its attachments. The filter uses the product ID:

```bash
curl \
	--get \
	--data-urlencode "filter=r_productEntryToPublisherAsset_CProductId eq '<productId>'" \
	--data-urlencode "nestedFields=publisherAssetToAttachment" \
	--silent \
	--url "http://localhost:8080/o/c/publisherassets" \
	--user "test@liferay.com:test" \
	| jq '.items[] | {id, version, attachments: [.publisherAssetToAttachment[] | {name, processed}]}'
```

Expected:

- `version` is `2025 Q1,2025 Q2,2025 Q3,2025 Q4`. This field keeps the picklist names.
- Each attachment shows `processed: true`.

When the `product-versioning-new-primary-key` feature is off, the package uses the field `r_productEntryToPublisherAsset_CPDefinitionId` and the product definition ID (`<id>`) instead. The portal returns 400 for the first query in that case. The endpoint does the same retry (D9 in the design document).

### Check the Virtual File Entry

The new entry also shows on the Virtual tab of the product in Commerce, Products. Open it to download the LPKG file.

Read the virtual settings of the product with the product ID:

```bash
curl \
	--silent \
	--url "http://localhost:8080/o/headless-commerce-admin-catalog/v1.0/products/<productId>/product-virtual-settings" \
	--user "test@liferay.com:test" \
	| jq '{id}'
```

Read the file entries with the ID from that response:

```bash
curl \
	--silent \
	--url "http://localhost:8080/o/headless-commerce-admin-catalog/v1.0/product-virtual-settings/<virtualSettingsId>/product-virtual-settings-file-entries" \
	--user "test@liferay.com:test" \
	| jq '.items[] | {id, src, version}'
```

Expected:

- One new entry.
- `version` is `2025Q1-2025Q4`. The version list holds the picklist keys as one range.
- A download of `src` gets the file name `<app name> - <versionList> - <publisherAssetId>.lpkg`, for example `LPKG Test App - 2025Q1-2025Q4 - 135670.lpkg`.

### Check the LPKG File

Download the file. `src` is a path on the portal:

```bash
curl \
	--output /tmp/lpkg-test/product.lpkg \
	--silent \
	--url "http://localhost:8080<src>" \
	--user "test@liferay.com:test"

unzip -l /tmp/lpkg-test/product.lpkg

unzip -p /tmp/lpkg-test/product.lpkg liferay-marketplace.properties
```

Expected entries, in this order:

```text
com.example.lpkg.api.jar
com.example.lpkg.impl.jar
liferay-marketplace.properties
```

`README.md` must not be in the file. No entry is in a folder, and no entry is an LPKG file.

Expected properties:

| Property | Value |
| --- | --- |
| `bundles` | One `<Bundle-SymbolicName>#<Bundle-Version>#<context>#` entry for each JAR or WAR file that is an OSGi bundle, in file name order. `<context>` is the `Web-ContextPath` with no leading slash, or empty. |
| `category` | The label of the category that you selected on the Profile step, such as `Payment Methods` |
| `context-names` | The name without `.war` of each WAR file that is not an OSGi bundle, or empty |
| `description` | The description of the app, with no HTML tags |
| `icon-url` | An absolute URL with the account `-1`, such as `http://admin.lpkg.localhost:8080/o/commerce-media/accounts/-1/images/<imageId>?download=false`. A request with no session must return the image. |
| `remote-app-id` | The product ID |
| `required` | `false` |
| `restart-required` | `false` |
| `title` | The name of the app |
| `version` | The app version of the Version step with three numbers, then the publisher asset ID with zeros in front to 12 digits. The app version `1.0.0` and the package `135670` give `1.0.0.000000135670`. |

After a deploy of the file, Control Panel → Apps → App Manager shows the app with one module for each `bundles` entry.

## Part 2b. Negative Tests

Do each test as a new package or a new app, so that the attachments are not processed yet.

| Test | Steps | Expected Result |
| --- | --- | --- |
| Pending app | Open the Admin page of a DXP app before you approve it. | The page shows no Generate LPKG Files button. |
| Cloud app | Publish and approve an app with the app type **Cloud App** and one package. | The page shows no Generate LPKG Files button. The product has no new virtual file entry. |
| No deployable file | Publish and approve a DXP app whose package holds only a ZIP file with `README.md` in it, and click the button. | The toast shows "The package <id> has no JAR or WAR file". The attachments keep `processed: false`. No virtual file entry is added. |
| File that is not an archive | Publish and approve a DXP app whose package holds a text file renamed to `broken.jar`, and click the button. | The toast says that the package is not valid. Nothing else changes, as in the test above. |
| Same file name twice | Publish and approve a DXP app whose package holds a ZIP file with `com.example.lpkg.api.jar` in two folders, and click the button. | The toast says that the package is not valid. Nothing else changes, as in the test above. |
| Second package | Edit the app from the first test, and add a second package with the versions 2026 Q1 and 2026 Q2. Approve the app again, and click the button. | One new virtual file entry with the version `2026Q1-2026Q2` and an LPKG version that ends with the new publisher asset ID, so it is higher than the version of the first file. The first entry does not change. |
| Range with a gap | Publish and approve an app with a package with the versions 2024 Q1, 2025 Q1, 2025 Q2, and 2025 Q3, and click the button. | The version of the entry is `2024Q1,2025Q1-2025Q3`. |

## Part 3. Deploy the LPKG File

This part proves that Liferay DXP accepts the file. Use a real module JAR file in Part 2 for this part, because the test JAR files hold no bundle.

1. Copy the file into the deploy folder of the Liferay container:

	```bash
	docker cp /tmp/lpkg-test/product.lpkg liferay:/opt/liferay/deploy/
	```

1. Read the log:

	```bash
	docker logs --since 2m liferay 2>&1 | grep --extended-regexp "lpkg|LPKG|STARTED|LPKGVerifyException"
	```

Expected:

- The log shows that the LPKG file is processed, and that each module in it starts.
- The log shows no `LPKGVerifyException`. That exception means that the properties are wrong, most often the `version`.

To test on a separate DXP bundle, copy the file into `<bundles>/deploy` instead, and read `<bundles>/logs/liferay.<yyyy-MM-dd>.log`.

## What This Guide Does Not Test

- **The download by a cloud environment.** The manifest and download endpoints of `CloudRestController` need a JWT that a registered environment key signs. `CommerceProductVirtualSettingsServiceTest` proves the lookup that those endpoints use. Test the full download on UAT with an environment that holds the app as an add on.
- **Two requests at the same time.** No test covers TECH-LPKG-019.
- **A 7.x environment.** `CommerceProductVirtualSettingsServiceTest` proves that a 7.4 version matches a 7.x version list. No step in this guide downloads a file to a 7.x environment.

## Clean Up

```bash
rm -rf /tmp/lpkg-test
```

When you used the shared Docker stack, deploy the custom element and rebuild the sidecar from your main checkout again. Then the other checkouts use their own code.