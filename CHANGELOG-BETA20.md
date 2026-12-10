# NEXOS 2.0.0-beta.20

## Release signing
- Release build is configured for a private owner-controlled signing keystore.
- Version code: 30.
- Version name: 2.0.0-beta.20.
- The private keystore and passwords are deliberately excluded from the repository/archive.
- Added `scripts/generate_nexos_release_key.sh` to create the owner key locally.
- Added `SIGNING-BETA20.md` with signing and verification steps.

## Build verification
- Gradle build could not be executed in this environment because the Gradle 8.9 wrapper distribution is not cached and external network access is unavailable.
