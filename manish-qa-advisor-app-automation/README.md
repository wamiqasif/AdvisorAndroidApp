# Advisor App Automation

Maven/TestNG/Appium automation project for the Advisor Android application.

## Requirements

- JDK 21; Maven and the IDE project compiler must both target Java 21
- Maven 3.6.3 or newer
- Appium server at `http://127.0.0.1:4723` before running tests

## Repository contents

- `src/test/java/` - page objects, tests, listeners, and utilities
- `pom.xml` - Maven dependencies and Surefire configuration
- `testng.xml` and module `*.xml` files - executable TestNG suites
- `reports/extent/` - selected final HTML report snapshot

Compile all framework and test classes without executing tests with `mvn clean test-compile`.
Run the default TestNG suite with `mvn test`, or the combined landing suite with
`mvn -DsuiteXmlFile=combined-landing.xml test`.
