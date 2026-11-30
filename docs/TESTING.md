# Testing workflow

Use JDK 21 (`JAVA_HOME`), then:

```sh
./gradlew test                      # unit tests, no real HTTP transport
./gradlew integrationTest           # local loopback fixture tests
./gradlew performanceProbe uiPerformanceProbe  # diagnostic measurements, 128 MiB heaps
./gradlew shadowJar                 # build/libs/viper-<version>.jar
```

The local integration client is Java HttpClient, **not Montoya**. It validates fixture behavior and generated payloads over loopback. Tests exercise exact mode ordering, copy payloads, processing, markers, content lengths, retries on missing responses, construction errors, queue bounds, large combination spaces, stop accounting, pause/resume, per-run state, shared rate limiting, filtering/export data retention, and batched table events. Latches control blocked sends/delays; rate tests measure a lower elapsed-time bound rather than relying on arbitrary sleeps.

`./gradlew localFixture -PfixturePort=19090` provides:

| Endpoint | Behavior |
|---|---|
| `/echo`, `/record` | Echo method, path, headers and raw body; record each receipt |
| `/records` | Recorded method/path and Base64 bodies; includes the inspection request itself |
| `/status?code=418&size=123&type=application%2Fjson` | Controlled status, body length and media type |
| `/delay?ms=2000` | Delay by chosen duration; `/delay` without ms is latch-controlled in automated tests |
| `/disconnect` | Close without an HTTP response |
| `/429` | 429 with `Retry-After: 2` |
| `/unicode` | UTF-8 multilingual text |
| `/binary` | Every byte value, 0–255 |
| `/large` | 2 MiB body |
| `/redirect` | 302 to local `/unicode` |

Fixture request recording is intentionally in memory; restart it between large manual workloads. It is a test server, not production hosting.

## Manual Burp verification

1. Load `build/libs/viper-<version>.jar` in Burp. Check the extension output and errors, confirm the version in Viper Settings, and verify the suite tab, theme support, native editors, and Send to Viper context menu.
2. Use the loopback fixture. Send two marked parameters and two/three payloads. Check exact order/count: Sniper 4, Battering Ram 2, Pitchfork 2, Cluster Bomb 6. Compare `/records` against generated preview, method, headers and bytes.
3. Change destination between two loopback fixture ports while retaining the same Host header. Verify only the chosen port receives traffic. Test HTTP/TLS service switching separately with a local TLS fixture (this fixture serves HTTP only).
4. Send a body containing byte values 0–255, change its length with payloads, and compare received Base64 and Content-Length. Verify explicit encoding for Unicode payloads. Verify native inspector display of Unicode/binary/large responses.
5. With `/delay?ms=2000`, concurrency 3 and rate 2/s, Pause and confirm already-sent requests finish while new sends stop. Resume. Stop with in-flight requests and confirm outcomes remain visible and the run does not say done early. Close the window and unload the extension; check production stops and no further UI updates occur.
6. Exercise disconnects and Burp timeouts. Verify request inspectors and error details, including selection after a successful row. Default attempts must be one. Opt into one retry and compare exact fixture receipts (network stacks may make transport-level attempts of their own).
7. Verify 429 remains visible and is not automatically retried. Check whether Burp follows `/redirect` with the current single-argument sendRequest API; do not infer this from the fixture client's behavior.
8. Apply/edit a hide rule; check preview, boundary lengths, content-type normalization, incoming rows, individual removal, reset, and all-hidden message. Compare Export all versus Export visible. Confirm selection survives live updates and inspectors clear when selection disappears.
9. Start a large Cartesian space. Measure time to first request, heap, temp-file disk usage, EDT responsiveness during live results and filter changes; record Burp/JDK version, hardware, payload size, concurrency, response size and retained-result count. Automated headless probes do not cover native editor rendering.

Record the Viper version, Burp version and edition, and the result of each check.
