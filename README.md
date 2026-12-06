# Grok Error Lens

[简体中文](README.zh-CN.md)

Grok Error Lens streams Chinese explanations and repair suggestions for developer errors and code in a Java CLI and a local web app.

![The local web app before sending an analysis](docs/media/web.png)

## Quick start

### Web with Docker

Requires Docker Compose. Copy `.env.example` to `.env` and fill in an API key from the [Grok API Console](https://console.x.ai/). Your API team needs available credits for live analysis. You can open the app and check its interface with an empty key.

```sh
docker compose up --build
```

Open [localhost:8080](http://localhost:8080), paste a stack trace and submit. Select a saved conversation in the sidebar to ask a follow-up. Completed messages persist across restarts in the Compose volume.

### Java CLI

Requires JDK 17 and Maven 3.6.3 or later. The project targets Java 17. You can point the current terminal at a standalone JDK without changing your system Java. Build with:

```sh
mvn verify
```

Set `XAI_API_KEY` in your shell environment and run either example:

```sh
java -jar cli/target/grok-error-lens.jar --file examples/null-pointer.log
cat examples/null-pointer.log | java -jar cli/target/grok-error-lens.jar -
```

PowerShell input can be piped with `Get-Content -Raw examples/null-pointer.log`. The terminal input and output use UTF-8. The CLI reads environment variables from the process. Docker Compose reads `.env` and passes the values into the container.

For a Maven installation with custom mirrors, run `mvn -s .mvn/central-settings.xml -gs .mvn/central-settings.xml verify` to use the included Maven Central settings.

## Configuration

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `XAI_API_KEY` | empty | API credential, passed as a Bearer token |
| `XAI_MODEL` | `grok-4.7` | Model sent with the request |
| `XAI_TIMEOUT_SECONDS` | `180` | Deadline for the upstream request and stream |
| `HISTORY_PATH` | `./data/history` | Web server H2 database path, set to a mounted path by Compose |
| `BIND_ADDRESS` | `127.0.0.1` | Spring Boot bind address. Compose publishes only to the host loopback |

Submitted text and recent context are sent to Grok. Remove credentials and sensitive data before submitting. The app requests `store: false` from Grok and keeps successful Web turns in the local database. Self-hosted Web access is intended for one local user.

## How it works

- `grok-client` sends requests to the [Grok Responses API](https://docs.grok.com/developers/rest-api-reference/inference/responses) and reads text deltas from its [SSE stream](https://docs.grok.com/developers/model-capabilities/text/streaming).
- `cli` streams UTF-8 deltas directly to the terminal and returns a nonzero status for errors.
- `server` serves the browser UI and streams analysis events from Spring Boot. It stores completed turns in H2 and sends up to four recent turns with a follow-up.
- Tests exercise SSE parsing, HTTP authentication, rate limits, stream timeouts, and the Web follow-up flow with mocked upstream responses. GitHub Actions builds with Java 17 and uploads the CLI JAR.

## Roadmap

- Export and delete individual conversations.
- Add optional review and redaction of sensitive fields before submission.

MIT licensed. See [LICENSE](LICENSE).

