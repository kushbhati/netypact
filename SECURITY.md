# Security policy

## Supported versions

Netypact is pre-1.0. Security fixes go into the latest release only.

## Reporting a vulnerability

Please don't report security issues in public issues, discussions or pull requests.

Report them privately through GitHub instead: open the repository's **Security** tab and choose **Report a vulnerability**. Only the maintainer sees the report.

Please include:

- the affected module and version
- what an attacker can do, and under what conditions
- a contract or request that reproduces it, if you have one

You'll get an acknowledgement within a week. Once a fix is released, the issue will be disclosed in a GitHub security advisory, with credit to you unless you'd rather stay anonymous.

## Scope

Netypact parses requests and maps errors for Ktor servers. These are in scope:

- a crafted request that gets past `configureRejections` and returns internal detail
- a crafted request that reaches an implementation with a value that doesn't match its declared type
- generated code that sends a client request somewhere other than where its contract says
