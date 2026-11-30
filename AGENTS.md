# Agent Instructions — Extensible Choice Parameter Plugin

## Overview
`extensible-choice-parameter` provides a Jenkins build parameter (`ExtensibleChoiceParameterDefinition`) whose choices are supplied by pluggable `ChoiceListProvider` extensions (`TextareaChoiceListProvider`, `GlobalTextareaChoiceListProvider`, `SystemGroovyChoiceListProvider`, `FilenameChoiceListProvider`), with optional editable values and automatic choice addition via `ChoiceWatchQueueDecisionHandler` and `ChoiceWatchRunListener`.

## Build & Verification
Always run formatting and full Maven verification before committing:

```bash
mvn spotless:apply clean verify
```

Fast checks during iteration:
```bash
# Run a single test class
mvn test -Dtest=GlobalTextareaChoiceListProviderJenkinsTest

# Run Enforcer, SpotBugs, and Spotless without full test execution
mvn spotless:apply verify -DskipTests
```

## Coding & Quality Conventions
- **Formatting**: Spotless (`spotless.check.skip=false`) is enforced on both Java sources and `pom.xml`. Always run `mvn spotless:apply` after edits.
- **Static analysis**: SpotBugs runs during `verify` and must pass with zero warnings.
- **Maven Enforcer**: JUnit 4 imports, Apache Commons Lang 2, deprecated Stapler APIs (`StaplerRequest`/`StaplerResponse` — use `StaplerRequest2`/`StaplerResponse2`), and obsolete dependency overrides are banned.
- **Tests**: Use JUnit 5 (`org.junit.jupiter.api.*`) and `JenkinsRule` / `@WithJenkins` from `jenkins-test-harness`.
- **Releases & Permissions**: Managed via JEP-229 Continuous Delivery (`.github/workflows/cd.yaml`) and `jenkins-infra/repository-permissions-updater`. Do not add maintainer entries to `<developers>` in `pom.xml`.
- **Pull Requests**: Keep each PR focused on a single concern (avoid mixing refactors, bugfixes, tests, and documentation changes).
