# StaffDesk

StaffDesk 0.3.0 is a free, open-source staff management plugin by XzuDev for Paper 1.21.11 on Java 21. Players can report a visible online player. Staff can review and close reports by command or inventory dashboard.

## Build and install

From the project root, run `mvn clean verify` with Maven and JDK 21 to run the tests and build `target/StaffDesk-0.3.0.jar`. Paper supplies the server API at runtime. Place the JAR in the server's `plugins` directory before starting Paper. When upgrading from 0.2.0, keep the existing plugin data directory: the dashboard reads and updates the same reports as `/reports`. No report conversion is required.

## Commands and permissions

| Command | Purpose | Permission | Default |
| --- | --- | --- | --- |
| `/staffdesk help` | Show command help | `staffdesk.help` | Everyone |
| `/staffdesk version` | Show the installed version | `staffdesk.version` | Everyone |
| `/staffdesk reload` | Reload settings and messages | `staffdesk.reload` | Operators |
| `/staffdesk gui` | Open the dashboard (players only) | `staffdesk.reports` | Operators |
| `/report <player> <reason>` | Submit a report with a single-line reason (players only) | `staffdesk.report` | Everyone |
| `/reports` | List open reports, newest first | `staffdesk.reports` | Operators |
| `/reports view <id>` | Inspect an open or closed report | `staffdesk.reports` | Operators |
| `/reports close <id>` | Close an open report without deleting its history | `staffdesk.reports` and `staffdesk.reports.close` | Operators |

For example, `/report Alex Repeated chat spam` returns a numeric ID. If the ID is 12, staff can inspect it with `/reports view 12` and resolve it with `/reports close 12`. Online staff with `staffdesk.reports.notify` (operators by default) receive a notification on submission. Grant `staffdesk.reports` separately if they should also be able to inspect reports.

Players cannot report themselves or file another open report against the same player. Reports are stored locally across restarts and include a persistent ID, both players' usernames and UUIDs, the reason, timestamp and status. Restrict access to the plugin data directory and its backups: report reasons may contain sensitive player information.

## Using the dashboard

Open `/staffdesk gui` to see the open and closed counts. Select a category to browse its reports, newest first, in pages of up to 45. Select an entry to inspect it. With `staffdesk.reports.close` as well as `staffdesk.reports`, choose **Review closure**, check the report, then select **Confirm: close report**. Back leaves confirmation without changing the report. Refresh reloads the current view; Close dashboard exits without performing a moderation action.

## Configuration

In `plugins/StaffDesk/config.yml`, set `report-cooldown-seconds` to the minimum time between successful submissions by one player (default `60`; `0` disables the cooldown). `message-prefix` controls the chat prefix.

Customize `plugins/StaffDesk/messages.yml` using the keys in `src/main/resources/messages.yml`. `gui-*` strings control menu titles, labels and detail text; preserve `{count}` in `gui-count` and `{name}` in the reporter and target lines. `icon-*` values are Paper item material names. For example:

```yaml
gui-dashboard: 'Moderation desk'
gui-count: 'Total: {count}'
icon-open: WRITABLE_BOOK
```

Missing new keys in an existing language file use bundled defaults. Run `/staffdesk reload`, then refresh or reopen the dashboard. If validation fails, correct the files and retry; the previous settings remain active.

## Source layout

Under `dev.xzudev.staffdesk`, `StaffDeskPlugin` owns the lifecycle, `command` handles command routing and completion, `gui` handles dashboard views and interactions, `report` manages report records and storage, and `config` loads settings. Bundled defaults and the Paper plugin descriptor live in `src/main/resources`. Tests live in `src/test/java`.

## License

GNU General Public License version 3. See [LICENSE](LICENSE).
