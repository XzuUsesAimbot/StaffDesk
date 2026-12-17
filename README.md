# StaffDesk

StaffDesk 0.5.0 by XzuDev is a moderation plugin for Paper 1.21.11 and Java 21. Players report incidents; staff manage individual cases and review a player's moderation history across cases. See the [changelog](CHANGELOG.md) for release details.

## Build and upgrade

Run `mvn clean verify` from the project root with Maven and JDK 21. A successful build produces `target/StaffDesk-0.5.0.jar`. Paper provides the API at runtime. Stop the server, back up `plugins/StaffDesk`, replace the old plugin JAR in `plugins`, then start Paper. Keep the existing data directory: older reports remain readable without manual conversion. Older reports have no retroactive staff audit trail.

## Player profiles and confidential notes

Choose player search in the dashboard, then type a player's name or full UUID in chat without a slash. While the prompt is active, your answer is intercepted instead of broadcast. Type `cancel` to leave the search. Once you receive the timeout notice, normal public chat has resumed; start another search before entering a name. You can also use `/staffprofile <player|uuid>` directly. Both methods support online and previously joined players.

The profile shows the username, online status, open, closed and total report counts, and separate counts for reports submitted by and against the player. The UUID identifies the profile internally but is not printed. Staff with note-view access also see notes or an empty-state message. In game, select **View History** for individual reports, **Add Note** to prepare a note command (requires note-add access), or **Dashboard** to return.

All profile commands require `staffdesk.profile`. Grant the additional permissions independently:

| Action | Additional permission |
| --- | --- |
| `/staffprofile <player|uuid>` or `/staffprofile <player|uuid> history` | `staffdesk.reports` |
| `/staffprofile <player|uuid> notes` | `staffdesk.profile.notes.view` |
| `/staffprofile <player|uuid> addnote <text>` (in game) | `staffdesk.profile.notes.add` |

Use `/reports note` for information about one incident. Use `/staffprofile … addnote` for information staff should retain about a player across cases. Player notes record the staff author's identity and time. Report access alone does not grant access to player notes. Restrict access to plugin files, command logs and backups as well as permissions in game.

## Commands and permissions

| Command | Purpose | Permission |
| --- | --- | --- |
| `/staffdesk help` | Show help | `staffdesk.help` |
| `/staffdesk version` | Show version | `staffdesk.version` |
| `/staffdesk reload` | Reload settings and messages | `staffdesk.reload` |
| `/staffdesk gui` | Open the dashboard in game | `staffdesk.reports` |
| `/report <player> <reason>` | Report a visible online player in game | `staffdesk.report` |

Help, version and report submission are available to everyone by default. Other permissions default to operators. Every command below requires `staffdesk.reports`; the last column lists **additional** permissions. Changes must be made in game so the history can identify the responsible staff UUID.

| Command | Purpose | Additional permission |
| --- | --- | --- |
| `/reports` | List open reports, newest first | None |
| `/reports view <id>` | Inspect a report, including closed reports | None |
| `/reports history <id>` | Read timestamped staff actions and internal notes | None |
| `/reports claim <id>` | Take an unassigned report | `staffdesk.reports.claim` |
| `/reports unclaim <id>` | Release your own claim | `staffdesk.reports.claim` |
| `/reports assign <id> <moderator>` | Assign an open report or replace its current moderator | `staffdesk.reports.assign` |
| `/reports priority <id> <level>` | Set `low`, `normal`, `high` or `urgent` | `staffdesk.reports.priority` |
| `/reports note <id> <text>` | Append an internal report note | `staffdesk.reports.note` |
| `/reports close <id>` | Resolve the report and retain its history | `staffdesk.reports.close` |

For example, `/reports claim 12` takes report 12 only if available. Record the follow-up with `/reports note 12 Reviewed chat logs`, then resolve it with `/reports close 12`. Reserve `staffdesk.reports.assign` for senior staff: unlike claiming, assignment can transfer another moderator's report. The recipient must be online, visible to the sender, and have both `staffdesk.reports` and `staffdesk.reports.claim`.

Players cannot report themselves or submit a second open report against the same target. Online staff with `staffdesk.reports.notify` receive submission notifications; this alone does not grant inspection rights.

## Dashboard

Open `/staffdesk gui` and choose open or closed reports. Browse the paginated cards for status, priority and assigned moderator, then select a report for details. Use profile controls to review a participant's broader report history. Assignment and report-note controls offer command prompts so you can supply a moderator or text. To resolve a report, review the closure and confirm. Back leaves confirmation without closing the report. Refresh updates the view.

## Configuration

In `plugins/StaffDesk/config.yml`, `profile-search-timeout-seconds` controls how long the dashboard waits for search input (default `30`; must be positive). `report-cooldown-seconds` controls the interval between successful submissions by one player (default `60`; `0` disables it). `message-prefix` controls the chat prefix. Assignments, priorities and report-specific notes are saved with reports. Player notes are stored separately; neither belongs in the configuration file.

Customize `plugins/StaffDesk/messages.yml` using the bundled file as a reference. Preserve placeholders such as `{count}`, `{name}` and `{id}`. `icon-*` values are Paper item material names. For example:

```yaml
gui-dashboard: 'Moderation desk'
gui-count: 'Total: {count}'
icon-open: WRITABLE_BOOK
```

Missing new language keys use bundled defaults. Run `/staffdesk reload`, then refresh or reopen the dashboard. If validation fails, the previous settings remain active.

## Source and license

Under `dev.xzudev.staffdesk`, `command` handles commands and completion, `gui` implements dashboard views, `profile` manages player history and notes, `report` manages report records and storage, and `config` loads settings. Tests live in `src/test/java`. Licensed under the [GNU General Public License version 3](https://www.gnu.org/licenses/gpl-3.0.html).
