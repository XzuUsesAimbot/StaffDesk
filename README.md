![StaffDesk banner](assets/banner.png)

# StaffDesk

![Version: 1.0.0 (unreleased)](https://img.shields.io/badge/version-1.0.0%20%28unreleased%29-blue) ![Java 21](https://img.shields.io/badge/Java-21-orange) ![Paper 1.21.11](https://img.shields.io/badge/Paper-1.21.11-blue) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-green)](https://www.gnu.org/licenses/gpl-3.0.html)

StaffDesk is an in-game moderation plugin for Paper, developed by **XzuDev**. A player can report an incident without leaving the game. Staff can then claim the case, review the players’ histories and record how the incident was resolved.

**Release status:** v1.0.0 has not yet been published. Check the [official download page](https://github.com/XzuUsesAimbot/StaffDesk/releases) for published builds or see the [changelog](CHANGELOG.md) for project changes.

## Feature overview

- **Report intake:** Players report a visible online player with a reason. A configurable cooldown limits submissions, and designated staff can receive notifications.
- **Case management:** Browse open or closed cases in the dashboard, set priorities and assign a moderator. Case notes and timestamped staff actions stay with the incident after closure.
- **Player history:** Look up a player by name or UUID to review both reports they submitted and reports filed against them.
- **Confidential player notes:** Record context that spans multiple cases on the player’s profile. Separate permissions control who can read and add these notes.

## In-game tour

![StaffDesk moderation dashboard](assets/dashboard.png)

**Dashboard** — Start here to browse cases or look up a player.

![In-game reports view](assets/reports.png)

**Reports** — Review the case queue, check priorities and see which moderator is handling an incident.

![StaffDesk player profile](assets/player-profile.png)

**Player profile** — Review a player’s report totals and open their history for individual incidents.

![Confidential staff notes view](assets/staff-notes.png)

**Staff notes** — Read attributed, timestamped notes about a player separately from the notes on a single case.

[Watch the StaffDesk demonstration (MP4)](assets/staffdesk-showcase.mp4)

## Installation and upgrade

StaffDesk targets **Java 21 and Paper API 1.21.11** and was manually tested on **Paper 1.21.11 with Java 21**. Other server implementations and versions are unverified.

1. **Build the unreleased version.** From the project root, check that `mvn -version` reports Java 21, then run `mvn clean verify`. Use `target/StaffDesk-1.0.0.jar` only after a successful build.
2. **Stop Paper before installing.** For a fresh install, place the JAR in `plugins/`. For an upgrade, first back up the existing JAR and the entire `plugins/StaffDesk/` directory. Replace the old JAR rather than installing two versions. Keep the existing data directory and customized YAML files.
3. **Verify the installation.** Start Paper, check the log and run `/staffdesk version`. After an upgrade, check a known report and player profile. Legacy reports load without manual conversion but have no retroactive audit history.

**Rollback:** Stop Paper and restore the matching JAR and data backup together.

## Commands and permissions

Help, version and report submission default to everyone; all other permissions default to operators. Grant only the actions each role needs.

| Command | Purpose | Permission |
| --- | --- | --- |
| `/staffdesk help` | Show help | `staffdesk.help` |
| `/staffdesk version` | Show installed version | `staffdesk.version` |
| `/staffdesk reload` | Reload settings and messages | `staffdesk.reload` |
| `/staffdesk gui` | Open the moderation dashboard in game | `staffdesk.reports` |
| `/report <player> <reason>` | Report a visible online player in game | `staffdesk.report` |

Players cannot report themselves or file a second open report against the same target. `staffdesk.reports.notify` delivers submission notices to online staff; it does not grant access to cases.

### Report management

Every command below requires `staffdesk.reports`. Changes require an in-game moderator and an open case; closed cases remain readable.

| Command | Purpose | Additional permission |
| --- | --- | --- |
| `/reports` | List open cases, newest first | None |
| `/reports view <id>` | Inspect case details | None |
| `/reports history <id>` | Read timestamped staff actions and case notes | None |
| `/reports claim <id>` | Take an unassigned case | `staffdesk.reports.claim` |
| `/reports unclaim <id>` | Release your own claim | `staffdesk.reports.claim` |
| `/reports assign <id> <moderator>` | Assign or transfer a case | `staffdesk.reports.assign` |
| `/reports priority <id> <level>` | Set `low`, `normal`, `high` or `urgent` | `staffdesk.reports.priority` |
| `/reports note <id> <text>` | Append an internal note about this incident | `staffdesk.reports.note` |
| `/reports close <id>` | Resolve the case and retain its history | `staffdesk.reports.close` |

Assignment can replace another moderator’s claim. The recipient must be online, visible to the sender and have both report access and claim permission.

In the dashboard, browse paginated open or closed case cards, inspect priority and assignment, open participant profiles, or use the management controls. Assignment and note controls prompt for a command; closure requires confirmation. **Back** cancels confirmation; **Refresh** updates the view.

### Player lookup, history and confidential notes

Every profile command requires `staffdesk.profile` plus the permission shown below. Replace `<player>` with a name or full UUID.

| Command | Purpose | Additional permission |
| --- | --- | --- |
| `/staffprofile <player>` | Show name, visible online status, open/closed totals and submitted/received counts | `staffdesk.reports` |
| `/staffprofile <player> history [page]` | Browse reports submitted by, then against, the player | `staffdesk.reports` |
| `/staffprofile <player> notes [page]` | Read attributed, timestamped player notes, newest first | `staffdesk.profile.notes.view` |
| `/staffprofile <player> addnote <text>` | Append a confidential cross-case note in game | `staffdesk.profile.notes.add` |

**Pagination and access:** History and notes start on page 1 and display up to **8 entries per page**. Click Previous or Next when available, or enter a positive page number. An out-of-range request reports the last page. Profiles show the first notes page only with note-view permission; in-game controls offer history, note entry (if permitted) and a return to the dashboard. Restrict access to command logs, backups and data files as well as in-game permissions.

**Name lookup:** StaffDesk checks online players and Paper’s cache before consulting a case-insensitive local index. The first cache miss can scan the server’s known offline players once; joins update the index, including name changes. Unknown players cannot be looked up as existing profiles. Try a full UUID if a name is stale. Tab completion respects access and player visibility.

**Dashboard search:** Enter a name or full UUID in chat without a slash. Input is intercepted while the prompt is active; type `cancel` to leave. **After timeout, chat is public again.** Reopen the prompt or use `/staffprofile` directly.

## Configuration

Edit `plugins/StaffDesk/config.yml`:

| Key | Default | Meaning |
| --- | --- | --- |
| `message-prefix` | `'[StaffDesk] '` | Prefix for configured chat messages; `''` disables it |
| `report-cooldown-seconds` | `60` | Seconds between successful reports by one player; use a nonnegative integer (`0` disables the cooldown) |
| `profile-search-timeout-seconds` | `30` | Seconds to answer a dashboard search; use a positive integer |

The bundled [`messages.yml`](src/main/resources/messages.yml) is the full reference for customizable messages, labels and `icon-*` material names. Edit the server copy, retaining placeholders such as `{count}`, `{name}` and `{id}`. Missing newer keys use bundled defaults. Run `/staffdesk reload` and refresh or reopen the dashboard. Reports and notes are saved separately from configuration.

## Troubleshooting and limits

- **Plugin not loaded:** Check startup errors, the Java version used by Paper and that only one StaffDesk JAR is installed.
- **Action unavailable:** Check both the base and action permissions, whether the case is open, and whether the action requires a player rather than console. Player-note view and add permissions are independent of case-note access.
- **Reload rejected:** The previous settings remain active. Check the named YAML key, value type and indentation; compare against bundled defaults.
- **Storage error:** Check the log, free space and directory write permissions. Snapshot limits are 16 MiB and 50,000 top-level records per snapshot, and 10,000 audit events per report. If loading fails, stop Paper, preserve the affected file and restore a known-good backup within the limits. Do not delete the data directory to force startup.
- **Large histories:** Profile history and notes are paginated; `/reports` and `/reports history <id>` print their full matching lists. Use dashboard case pages for browsing large queues.
