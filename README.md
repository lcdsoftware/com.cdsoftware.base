# com.cdsoftware.base

- Copyright: 2026 https://www.casadelsoftware.com
- Repository: https://github.com/lcdsoftware/com.cdsoftware.base
- License: GPL 2

## Description

Foundational iDempiere extension for administrative processes and Application Dictionary customizations. It provides IMAP email-to-request processing, PostgreSQL materialized-view refresh, payment reporting data, and Lirion and Primware landing pages for the native iDempiere 13 home screen. Dictionary packages also extend SQL-expression fields and add legal paper formats.

## Contributors

- 2023–2026 Ángel Lara <angel@casadelsoftware.com>.
- 2025 Carlo Gonzalez <carlogonzalez@casadelsoftware.com>.
- 2025–2026 Eduardo Gil <eduardo@casadelsoftware.com>.

## Components

- iDempiere Plugin [com.cdsoftware.base](com.cdsoftware.base)
- iDempiere Unit Test Fragment [com.cdsoftware.base.test](com.cdsoftware.base.test)

## Prerequisites

- Java 17, commands `java` and `javac`.
- iDempiere 13.
- PostgreSQL for `RefreshMaterializedView`, with a registered materialized view and the necessary database privileges.
- An accessible IMAP mailbox for `RequestEMailProcessor`, with credentials and configured source/destination folders.

## Features/Documentation

### Source Structure

```text
com.cdsoftware.base/src
└── com
    └── cdsoftware
        └── lirionizer
            ├── base
            │   ├── BundleInfo.java
            │   ├── CustomCallout.java
            │   ├── CustomEvent.java
            │   ├── CustomForm.java
            │   └── CustomProcess.java
            ├── component
            │   ├── CalloutFactory.java
            │   ├── EventFactory.java
            │   ├── FormFactory.java
            │   ├── ModelFactory.java
            │   └── ProcessFactory.java
            ├── process
            │   ├── HomeTheme.java
            │   ├── Lirionizer.java
            │   ├── RefreshMaterializedView.java
            │   ├── RequestEMailProcessor.java
            │   └── UnallocatedPayments.java
            └── util
                ├── FileTemplateBuilder.java
                ├── KeyValueLogger.java
                ├── SqlBuilder.java
                └── TimestampUtil.java
com.cdsoftware.base.test/src
└── com
    └── cdsoftware
        └── lirionizer
            ├── base
            │   ├── BundleInfoTest.java
            │   ├── CustomCalloutTest.java
            │   ├── CustomEventTest.java
            │   └── CustomProcessTest.java
            ├── component
            │   └── ComponentFactoriesTest.java
            ├── process
            │   └── HomeThemeTest.java
            ├── test
            │   ├── assertion
            │   │   └── Annotations.java
            │   └── util
            │       ├── RandomTestUtil.java
            │       └── ReflectionTestUtil.java
            └── util
                ├── FileTemplateBuilderBehaviorTest.java
                ├── FileTemplateBuilderTest.java
                ├── KeyValueLoggerTest.java
                ├── SqlBuilderBehaviorTest.java
                ├── SqlBuilderTest.java
                ├── TimestampUtilBehaviorTest.java
                └── TimestampUtilTest.java
```

### Processes

Java parameters below must match the installed Application Dictionary. Runtime configuration and required fields must be verified for the selected process.

| Class | Purpose | Main parameters and requirements | Key logic and results |
| --- | --- | --- | --- |
| `Lirionizer` | Install the public landing pages and set the fallback brand before WebUI login. | Required `Prefix` accepts `lirion` or `primware`. The legacy `jettyPath` parameter remains unused. | Locates the server bundle through Equinox, installs branded resources and selects `cds-home.jsp` to render the native `idempiere-13.jsp`. Existing JSPs, the WebUI login and process attachments remain untouched. |
| `RefreshMaterializedView` | Refresh a PostgreSQL materialized view. | Required `AD_Table_ID`; optional `IsConcurrent` defaults to false. | Resolves an active dictionary table, permits an alphanumeric/underscore identifier, checks `pg_matviews`, and checks for a unique index when concurrent mode is requested. Executes `REFRESH MATERIALIZED VIEW` and reports the mode and elapsed time. PostgreSQL enforces the complete concurrent-refresh and privilege requirements. |
| `RequestEMailProcessor` | Create or update requests from IMAP messages. | Required usable `p_IMAPHost`, `p_IMAPUser`, `p_IMAPPwd` and folder settings `p_InboxFolder`, `p_RequestFolder`, `p_ErrorFolder`. Uses `R_RequestType_ID` or a default request type. Also reads `C_BPartner_ID`, `AD_User_ID`, `AD_Role_ID`, `SalesRep_ID`, `p_DefaultPriority`, `p_DefaultConfidentiality`, `p_NestInbox`, `HTMLAttachmentType`. | Processes messages in date order, checks duplicate Message-ID/sender/sent-date records, resolves senders, handles body/attachments and matches replies by normalized subject. Successful messages are copied to the request folder and deleted/expunged from the inbox. Messages without a sender are copied to the error folder; other exceptions follow the error path and must not be assumed archived successfully. |
| `UnallocatedPayments` | Populate payment reporting data. | Optional `DateAcct` range, `IsReceipt` (`Y`/`N`) and `C_BPartner_ID`. When a start date is supplied, provide a usable end date. | Inserts client payment data from `C_Payment_v` into `T_CDS_C_Payment`, tagged by `AD_PInstance_ID`. Computes `allocatedamttodate` and `openamttodate` from active allocation headers. With a range, both payments and allocations are restricted to that range; this is not a cumulative historical balance as of the end date. The Java query does not restrict results to nonzero open amounts. Database errors are logged and the method returns an empty result. |

### Events, Callouts, Models and Forms

Factories scan their respective annotation packages, but the current plugin source tree contains no concrete event handlers, callouts, custom PO models or forms. `OSGI-INF/*.xml` files register OSGi components; they are not Application Dictionary packages. The test fragment's `resources/xml/xml-invoice.xml` is a test resource.

### Application Dictionary Metadata (2Pack)

Nine packages are included under `com.cdsoftware.base/META-INF`. Package versions represent dictionary updates and differ from the bundle's `13.0.0` version.

| Package | Purpose and dictionary content |
| --- | --- |
| `2Pack_2.0.0.zip` | Base customizations: Lirionizer and IMAP request processes/parameters, theme resources, browser-title configuration, legal paper formats, and text SQL-expression fields in `AD_ViewComponent` and `AD_ChartDatasource`. |
| `2Pack_2.0.1.zip` | Base customizations plus request email sender and Message-ID tracking columns. |
| `2Pack_2.0.2.zip` | Base/request updates including the `CDS_EmailSubject` tracking column. |
| `2Pack_2.0.3.zip` | Updates the `SQLStatement` dictionary column to a text reference, with database synchronization. |
| `2Pack_2.0.4.zip` | Installs payment reporting table `T_CDS_C_Payment` and `UnallocatedPayments` process/report metadata. |
| `2Pack_2.0.5.zip` | Further payment-report dictionary and related process/menu updates. |
| `2Pack_2.0.6.zip` | Combined updates for Lirionizer, email processing, request tracking and payment reporting. |
| `2Pack_2.0.7.zip` | Combined dictionary content including `RefreshMaterializedView` and its parameters. |
| `2Pack_2.0.8.zip` | Included dictionary snapshot: all four processes, request email fields, theme/configuration resources and payment reporting metadata. |
| `2Pack_2.0.9.zip` | Panama Spanish (`es_PA`) translations for the Lirionizer process, menu, parameters and theme list. Updates only translation rows; preserves process IDs, menu tree, role access and attachments. |

All four Java process classes have matching class entries in the included PackOut files. These files being present does not establish that they are installed in a runtime. Some packages include SQL that replaces existing process attachments or resets browser-title configuration; review import results and target settings.

### Configuration and Operational Notes

#### Lirionizer on iDempiere 13

1. Verify the original `idempiere.jsp` dispatcher and `idempiere-13.jsp` are in the expanded `org.adempiere.server` bundle. If a previous installer replaced the dispatcher, the process can safely recover recognized legacy pages on iDempiere 13.0.0, regardless of the daily build qualifier. Otherwise restore them from the matching server release first. The server account needs write access to the expanded bundle root, `resources/templates/` and the configuration directory.
2. Run **Lirionizer** with **Lirion** or **Primware**. The existing dictionary list supplies both values. The plugin ships the original brand logos from the 2.0.8 attachments and new styles under `home/`. It installs a shared `cds-home.jsp` adapter and `resources/templates/cds-home-mode.js`, plus both sets of static assets under `cds-lirion/` and `cds-primware/`. The 12.x ZIP and JSP attachments are ignored.
3. Open the root URL in a fresh browser session. Verify the mobile menu, five resource links, console, monitor and **Iniciar sesión**. The default login route is `/webui/index.zul`. The original Bootstrap page still handles escaped labels, optional social links and the current year.
4. Edit `home.properties` in the iDempiere home directory or the file specified by `-DPropertyHomeFile` to customize URLs, client text and social links. Set an optional social link to `NONE` to hide it. Provide matching `img_soc5.png` through `img_soc7.png` in the active theme or use `CustomImagePath` for extra networks. Switching brands retains custom values and replaces known defaults. The process manages `Homepage`, `TemplatePath` and `TemplateName`.
5. Reapply after replacing the server bundle and on each application node. The first change to an existing configuration saves a sibling file ending in `.pre-lirionizer`. Restore it to revert, or remove the generated configuration if none existed before installation. Filesystem changes are independent of database rollback.

##### System brand

Run Lirionizer once per application node after installing this version. It publishes both brands in one operation. The existing `Prefix` parameter sets the fallback for installations without a valid System brand.

Set the global `ZK_THEME` in System Configurator (System, organization `*`) to `prim` for Primware or `lirion` for Lirion. The public adapter follows the same JVM override and System setting as WebUI. After the configuration cache refreshes, reload the landing page and sign in again. Both identities ship in one optional [theme fragment](https://github.com/lcdsoftware/com.cdsoftware.theme/tree/master), whose split login and desktop use the same System theme setting. Base does not require the fragment or a second brand setting. For any other value or an unavailable configuration, the brand installed by Lirionizer remains the fallback.

The adapter changes the bundled logo paths, illustration, colors, default title, brand label, site and support links in the current response. It leaves custom links and labels, shared native properties and login routing intact.

##### Landing page color mode

The native dispatcher reads `Homepage=cds-home.jsp`. The adapter includes the installed `idempiere-13.jsp` and adds a synchronous, same-origin script before the closing head tag. The script applies the mode before the body renders. Both original JSPs and the login remain unchanged. Allow same-origin scripts and styles. The optional Prim fragment is not a bundle requirement.

Keep the portal and WebUI on the **same scheme, hostname and port**. Only the desktop selector shared by Primware and Lirion writes `localStorage['prim.theme.mode']`. The landing page reads it on load, on return from browser history (`pageshow`) and when a different tab updates or clears it. The unified fragment also applies the same preference to the split login, including after sign-out. No additional mode setting or cookie is required.

| Browser preference | Landing page |
| --- | --- |
| `light` or `dark` | Use that mode regardless of system or administrator defaults. |
| `auto` | Follow `prefers-color-scheme: dark` and respond to changes. Use light if the media query is unavailable. |
| Missing, invalid or blocked | Use the public System default below, otherwise light. |

The adapter checks the JVM `ZK_THEME` override first, then System `ZK_THEME`. For `prim` or `lirion` with its dark stylesheet available on the active WebUI bundle, it checks only the active `AD_UserDef_Theme` row for the selected theme, System client and organization zero, with both role and user null or zero. Only `/css/modern-dark.css.dsp` selects dark. The browser receives one Boolean. There is no lookup by session, tenant, role or user. A missing resource or failed lookup falls back to light. After changing the System default, reload the portal without a saved preference. Existing explicit choices still take precedence.

The shared palette and layout live in `home/template.css`. Each brand supplies its accents, logo treatment and illustration target in its own stylesheet. Reapply Lirionizer after upgrading from a static-only installation. To bypass the adapter, set `Homepage=idempiere-13.jsp` in the active home properties file. The next Lirionizer run reselects the adapter.

Optional JavaScript regression tests run from the repository root with `node com.cdsoftware.base.test/web/mode.test.cjs`. They use only built-in Node modules and are separate from the Java build.

#### Other processes

- **Email processing:** The host supports `imap://host:port` or `imaps://host:port`. The plugin imports the runtime `javax.mail` APIs; verify the bundle resolves those packages. Configure the request type, mailbox folders, sender/default contact and optional role/representative settings. Reply matching is subject-based; it must not be treated as strict Message-ID threading.
- **Materialized views:** Register the view in `AD_Table`. Schema-qualified names are not accepted by this implementation, and catalog checks do not qualify the schema. Verify the database search path and PostgreSQL prerequisites when enabling concurrent mode.
- **Payment reporting:** Consume the generated rows using the current `AD_PInstance_ID`. The implementation does not clean prior rows before inserting. Review server logs if output is empty, and confirm whether the selected range matches the desired business interpretation.

## Instructions

### Release artifacts (Jenkins 13.0.0)

Use **Last Successful Artifacts** in the Base `13.0.0` Jenkins job. The pipeline publishes only the installable `com.cdsoftware.base-13.0.0.<build>.jar`, its `SHA256SUMS`, and `readme.html`. Download the JAR and its checksum to the same directory on the installation workstation and verify it with `sha256sum -c SHA256SUMS` before installing. The test fragment is built and tested but is not published for installation. Prior artifact copies are discarded automatically; build history and test results remain available. Both `13.0.0` and `master` are iDempiere 13 build-only branches. The separate `13.0.0-Deploy` branch builds and deploys exclusively to `demo.primware.net`, using the established SSH gateway and OSGi update verification. Promote changes by merging `13.0.0` into that branch. The deployment branch uses a dedicated numeric qualifier (900000000 + its Jenkins build number as text) to avoid reusing previous bundle filenames. Only the latest successful artifact set is retained per Jenkins branch (JAR, SHA256SUMS and README); protected builds retain their artifacts. Remote rollback releases are not purged by Jenkins.

### Installation

1. Deploy `com.cdsoftware.base` for iDempiere 13 using Java 17 and verify that its OSGi dependencies resolve.
2. Refresh or restart the runtime. The bundle uses `Incremental2PackActivator`; verify the import log for the packaged dictionary updates rather than assuming that importing only the most recent ZIP is sufficient.
3. Review installed process class names, parameters, report tables, role access and affected configuration records.
4. Configure the selected feature using the settings above. For Lirionizer, check the server-wide configuration and selected brand. For IMAP, confirm the source/archive folders and request type before enabling scheduled processing.
5. Run each required feature in the target environment and verify its output and logs before operational use.

### New installation with the unified Primware and LiriON theme

Base and the [unified theme fragment](https://github.com/lcdsoftware/com.cdsoftware.theme/tree/master) remain separate OSGi artifacts. To configure the complete visual experience on a new iDempiere 13 installation:

1. Install the Base JAR from the `13.0.0` branch and the `com.cdsoftware.theme.prim` fragment JAR from `master`. Do not install separate legacy Primware or Lirion fragments. Restart or refresh the runtime as needed; verify Base is ACTIVE, the fragment is RESOLVED and attached to the active WebUI host, and all Base incremental dictionary imports succeed.
2. As System Administrator, import the [current standalone theme 2Pack](https://github.com/lcdsoftware/com.cdsoftware.theme/tree/master/2pack) using Pack In. Version 1.0.6 is cumulative and configures both split login mappings, the configuration form and its menu and translations. Install **only the latest ZIP**; preceding theme packages are retained in Git history. This is separate from Base's embedded incremental 2Packs, which remain unchanged. On an existing installation, reconcile any manually created theme mappings and preserve customized text and settings before importing. Review form access for the intended administrators.
3. Open System Configurator and set the active global `ZK_THEME` record (System, organization `*`) to `prim` for Primware or `lirion` for LiriON. Remove any temporary JVM theme override. Configure the public System default dark stylesheet for the selected theme only if desired, via the theme configuration form. Explicit user browser choices (light/dark/automatic) take precedence.
4. Run **Lirionizer** once per application node, choosing the desired fallback brand. The process publishes both public landing pages and the shared adapter without modifying the original JSPs. It is not executed automatically at bundle startup. Repeat only after replacing the server bundle or when an updated Base release changes the landing resources; switching the brand itself does not require another run or another Pack In. For iDempiere `13.0.0` (any daily build qualifier), the process detects the OSGi server release and can also recover byte-for-byte legacy Lirionizer dispatchers from the previous release, after backing up the original JSPs outside the public web bundle. Both archived native JSPs have identical SHA-256 in official upstream release-13 through commit c4fceddbd2 (2026-12-20) and the inspected October, November and December distributions. Unrecognized custom pages, native pages with different contents, and other releases require manual recovery from their matching distribution; this safeguard intentionally does not overwrite arbitrary custom pages.
5. Reset the configuration cache if needed, sign out and open the server root URL and `/webui/index.zul` on the same origin. Verify the public landing page, split login, and authenticated desktop share the selected brand, and that their light/dark/automatic modes stay consistent. See the [theme README](https://github.com/lcdsoftware/com.cdsoftware.theme/blob/master/README.md) for login mapping details, the package checksum, and rollback instructions.

## Extra Links

- [iDempiere](https://www.idempiere.org/)
- [Casa del Software](https://www.casadelsoftware.com/)
