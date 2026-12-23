# ZERAVRIX Cataloge RS 1.0.0 · compatibility milestone

This independent continuation of [Kotatsu Parsers](https://github.com/KotatsuApp/kotatsu-parsers) changes the package and artifact coordinates. Consumers must update their imports and rebuild.

- Migrate library, processor, generated factory, service registration, test utilities and support templates to the new project.
- Preserve original source keys, order, registry metadata, configured domains and saved ID inputs. Test generated factories against the archived baseline.
- Separate opt-in live checks from default tests and verify that required checks run in CI.
- Update the default product identifier and retain explicit user-agent settings.

Shared pagination, adapter repairs, live validation and Phone integration remain open. See the [verification notes](docs/verification.md).
