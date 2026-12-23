# ZERAVRIX Cataloge RS 1.0.0

This independent continuation of [Kotatsu Parsers](https://github.com/KotatsuApp/kotatsu-parsers) changes the package and artifact coordinates. Consumers must update their imports and rebuild.

- Migrate library, processor, generated factory, service registration, test utilities and support templates to the new project.
- Preserve original source keys, order, registry metadata, configured domains and saved ID inputs. Test generated factories against the archived baseline.
- Separate opt-in live checks from default tests and verify that required checks run in CI.
- Update the default product identifier and retain explicit user-agent settings.

## Parser fixes

- Separate adaptive list offsets by search criteria, order and optional session. Expire old state and cancel stale results after refresh.
- Encode Kumapage search fields once, stop repeated searches, validate title and page identities and scan chapter rows once.
- Keep ManhwaIndo image order without per-image HEAD probes. Report missing or duplicate image URLs.
- Resolve relative and lazy NetTruyenX covers and ignore unrelated URL attributes.
- Test a pinned [Phone integration](docs/phone-integration.md) with separate mirror candidates and chapter completion checks.

The [verification notes](docs/verification.md) describe synthetic test coverage. Live availability and device behavior remain unverified.
