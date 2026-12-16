# StaffDesk

StaffDesk 0.2.0 is a free, open-source staff management plugin by XzuDev for Paper 1.21.11 on Java 21. Players can report a visible online player, and staff can review and close reports in game.

## Build and install

From the project root, run `mvn clean verify` with Maven and JDK 21 to run the tests and build `target/StaffDesk-0.2.0.jar`. Paper supplies the server API at runtime. Place the JAR in the server's `plugins` directory before starting Paper.

## Commands and permissions

| Command | Purpose | Permission | Default |
| --- | --- | --- | --- |
| `/staffdesk help` | Show command help | `staffdesk.help` | Everyone |
| `/staffdesk version` | Show the installed version | `staffdesk.version` | Everyone |
| `/staffdesk reload` | Reload settings and messages | `staffdesk.reload` | Operators |
| `/report <player> <reason>` | Submit a report with a single-line reason (players only) | `staffdesk.report` | Everyone |
| `/reports` | List open reports, newest first | `staffdesk.reports` | Operators |
| `/reports view <id>` | Inspect an open or closed report | `staffdesk.reports` | Operators |
| `/reports close <id>` | Close an open report without deleting its history | `staffdesk.reports` and `staffdesk.reports.close` | Operators |

For example, `/report Alex Repeated chat spam` returns a numeric ID. If the ID is 12, staff can inspect it with `/reports view 12` and resolve it with `/reports close 12`. Online staff with `staffdesk.reports.notify` (operators by default) receive a notification on submission. Grant `staffdesk.reports` separately if they should also be able to inspect reports.

Players cannot report themselves or file another open report against the same player. Reports are stored locally across restarts and include a persistent ID, both players' usernames and UUIDs, the reason, timestamp and status. Restrict access to the plugin data directory and its backups: report reasons may contain sensitive player information.

## Configuration

In `plugins/StaffDesk/config.yml`, set `report-cooldown-seconds` to the minimum time between successful submissions by one player (default `60`; `0` disables the cooldown). `message-prefix` controls the chat prefix. Customize command text in `plugins/StaffDesk/messages.yml`, preserving YAML keys and message placeholders. Run `/staffdesk reload` to pick up changes. If validation fails, correct the files and retry; the previous settings remain active.

## Source layout

Under `dev.xzudev.staffdesk`, `StaffDeskPlugin` owns the lifecycle, `command` handles command routing and completion, `report` manages report records and storage, and `config` loads settings. Bundled defaults and the Paper plugin descriptor live in `src/main/resources`. Tests live in `src/test/java`.

## License

GNU General Public License version 3. See [LICENSE](LICENSE).
