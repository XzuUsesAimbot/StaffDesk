# StaffDesk

StaffDesk is a free, open-source staff management plugin by XzuDev for Paper 1.21.11 on Java 21. Version 0.1.0 provides the command and configuration foundation; it does not collect staff or player records. Reports, dashboards, duty tracking, investigation history, staff notes and database storage are outside this release.

## Build and install

From the project root, run `mvn clean verify` with Maven and JDK 21. Maven runs the JUnit tests and packages `target/StaffDesk-0.1.0.jar`. Paper supplies the server API at runtime. To install, place the JAR in the server's `plugins` directory and start Paper.

## Commands and permissions

| Command | Purpose | Permission | Default |
| --- | --- | --- | --- |
| `/staffdesk help` | Show available commands | `staffdesk.help` | Everyone |
| `/staffdesk version` | Show the installed version | `staffdesk.version` | Everyone |
| `/staffdesk reload` | Reload settings and messages | `staffdesk.reload` | Operators |

Subcommand completion respects the sender's permissions. Grant `staffdesk.reload` only to staff responsible for server configuration.

## Configuration

Edit `plugins/StaffDesk/config.yml` for settings and `plugins/StaffDesk/messages.yml` for command text. Preserve the YAML keys and message placeholders. Run `/staffdesk reload` to pick up changes. If validation fails, correct the files and retry; the previous settings remain active.

## Source layout

Under `dev.xzudev.staffdesk`, `StaffDeskPlugin` owns the lifecycle, `command` handles command routing and completion, and `config` loads and validates settings. Bundled YAML defaults and the Paper plugin descriptor live in `src/main/resources`. Unit tests live in `src/test/java`.

## License

GNU General Public License version 3. See [LICENSE](LICENSE).
