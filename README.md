# Viper

Viper is a Java extension for Burp Suite that runs Intruder-style HTTP fuzz tests. Send a request from Burp to a Viper draft, choose where to insert payloads, and inspect the results in Burp's native request and response editors.

## Features

- Keep multiple drafts open, each with its own request, payloads, and options.
- Configure payload sets and processing rules for Sniper, Battering Ram, Pitchfork, or Cluster Bomb.
- Set concurrency and request rate, then pause, resume, or stop a run from its results window.
- Filter responses and export result metadata for all rows or just the visible rows as CSV.

## Download and install

1. Open **Releases** on the Viper GitHub repository. Open the release you want and download its `viper-<version>.jar` from **Assets**. For version `1.1.0`, the file is `viper-1.1.0.jar`.
2. In Burp Suite, go to **Extensions → Installed → Add**. Set **Extension type** to **Java** and select the downloaded JAR.
3. Click **Next** and review **Output** and **Errors**. When the extension loads, click **Close** and open the **Viper** tab. The build version appears in Viper's **Settings**.

See [PortSwigger's manual installation guide](https://portswigger.net/burp/documentation/desktop/extend-burp/extensions/installing/manual-install).

Viper is compiled for **Java 21** against the **Montoya API 2026.7**. Burp supplies the Montoya API at runtime. Use a Burp installation running on Java 21 or newer and providing the Montoya APIs Viper uses. Minimum Burp version and edition compatibility are still to be verified with the [manual Burp checklist](docs/TESTING.md#manual-burp-verification).

## Use Viper

1. Right-click a request in **Proxy → HTTP history** or **Repeater** and choose **Send to Viper** under the extension menu. The default shortcut is **Ctrl+Alt+V**. You can change it in Viper's **Settings**.
2. Open the resulting draft in **Viper**. Mark insertion positions with `§…§`, then choose a mode, payloads, and request options.
3. Click **Start attack** to open the results window. Select a row to inspect the request and response. Use the filters to narrow visible results, or export rows to CSV.

The **Target** field sets the connection destination. The `Host` header is edited separately in the request. Retries default to zero. Enabling them can cause a request to reach the server more than once. Large runs retain result metadata and may use Burp's temporary disk storage for responses.

## Build from source

Clone the repository or extract the source ZIP. Install **JDK 21**, set `JAVA_HOME` to it, and run the included Gradle wrapper from the project root. The first build downloads Gradle 9.2.0 and the pinned dependencies.

On macOS or Linux, run

```sh
./gradlew build integrationTest shadowJar
```

On Windows PowerShell, run

```powershell
.\gradlew.bat build integrationTest shadowJar
```

Load `build/libs/viper-<version>.jar`. The unit tests run as part of `build`. The integration tests use a loopback HTTP fixture and run separately from live Burp verification. See the [testing workflow](docs/TESTING.md).

## Report a bug

Open **Issues → New issue** on the Viper GitHub repository. Include the Viper version, Burp version and edition, operating system, steps to reproduce, and relevant extension errors. Redact credentials, tokens, and private request or response data before posting.

## License

Viper is available under the [MIT License](LICENSE). The Gradle wrapper carries its original license notices.
