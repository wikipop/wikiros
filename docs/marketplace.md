# Marketplace listing

The name, vendor and description come from [`plugin.xml`](../src/plugin/src/main/resources/META-INF/plugin.xml), the change notes
from [`CHANGELOG.md`](../CHANGELOG.md), and the logo from `pluginIcon.svg` and `pluginIcon_dark.svg`. The fields below
are filled in on the website.

Rules: [listing best practices](https://plugins.jetbrains.com/docs/marketplace/best-practices-for-listing.html) and
[approval guidelines](https://plugins.jetbrains.com/docs/marketplace/jetbrains-marketplace-approval-guidelines.html).

## Getting started

> **Open your workspace**
>
> Open a catkin repository or a whole workspace in CLion and trust the project. You do not have to source `setup.bash` first.
>
> **Set up a workspace if there is none**
>
> Choose *Set up workspace…* in the notification, or *Tools | Catkin | Set Up Catkin Workspace…*. Confirm the directory.
>
> **Run or debug a node**
>
> Wait for *Load catkin workspace* to finish. Start `roscore` in a terminal. Select a node in the list of run
> configurations and press *Run* or *Debug*.
>
> **Using a dev container?**
>
> Install the plugin on the backend, inside the container. CLion has to run where ROS is.

## Screenshots

At least 1200 × 760 px, all in the same aspect ratio, default theme, only the IDE window. Use a public repository.

1. A node stopped at a breakpoint, with the packages in the project tree.
2. *Go to Definition* from one package to a message header of another.
3. A failed `catkin build` with a clickable error in the Build window.
4. Google Test results as a tree.
5. The *Set Up Catkin Workspace* dialog.

## Before the first release

- [x] Choose a licence and add `LICENSE`: Apache License 2.0. Select the same one on the website.
- [ ] Confirm the plugin ID `io.github.wikipop.wikiros`. It cannot be changed after publication.
- [ ] Confirm the name. See the open questions in [ADR-0005](adr/0005-platform-and-api.md).
- [x] Remove internal names from the requirements, ADRs, scripts and tests.
- [x] Publish the source: <https://github.com/wikipop/wikiros>.
- [ ] Add that address to the listing as the source code link, and `https://github.com/wikipop/wikiros/issues` as the issue tracker.
- [ ] Take the screenshots.
- [ ] Run `./gradlew check verifyPlugin buildPlugin`.

## Releasing

A tag starts [`release.yaml`](../.github/workflows/release.yaml). It runs the tests and the verifier, signs the plugin, uploads
it to Marketplace and creates a GitHub release. JetBrains then reviews the update.

1. Set `version` in `gradle.properties`. Move the notes from *Unreleased* to a section of that version in `CHANGELOG.md`.
2. Run the test in a container. CI cannot do it.
3. Merge to `main` and wait for CI.
4. Tag that commit: `git tag v1.0.1 && git push origin v1.0.1`.

The release stops before publishing if the tag differs from `version` or the changelog has no section for it. A version
can be uploaded only once, so fix a bad release with a new version.

### Secrets

They belong to the `marketplace` environment of the GitHub repository. The key and the certificate are encoded with
`base64 -w0`. [How to create them](https://plugins.jetbrains.com/docs/intellij/plugin-signing.html).

| Secret | What it is |
|---|---|
| `PUBLISH_TOKEN` | Token from [My Tokens](https://plugins.jetbrains.com/author/me/tokens) |
| `PRIVATE_KEY` | Encrypted private key |
| `PRIVATE_KEY_PASSWORD` | Password of the key |
| `CERTIFICATE_CHAIN` | Certificate |
