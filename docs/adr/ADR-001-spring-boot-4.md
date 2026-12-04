# ADR-001: Start the backend on Spring Boot 4.x instead of 3.x

- Status: Accepted
- Date: 4 Dec 2026
- Decided by: Surekha Jagtap (owner)

## Context

The TRD (section 2, decision D4) and CLAUDE.md name Spring Boot 3.x. The last 3.x line, Spring Boot 3.5,
reached the end of open-source support on 30 Jun 2026. An app that goes live on 1 Jan 2027 on 3.x would get
no free security patches for its framework or for the Spring libraries it pulls in.

## Decision

Build the backend on the current Spring Boot 4.x release, with the matching Spring Modulith 2.x line.
Java 21, Maven and all other TRD choices stay the same.

## Consequences

- Spring Framework 7, Jakarta EE 11 and Hibernate 7 come with Boot 4. Library versions are chosen to match
  (springdoc-openapi, ShedLock, Bucket4j, MapStruct, Testcontainers).
- Some third-party libraries may lag behind Boot 4. Any one that does not support it is raised before use.
- TRD section 2 and the decision log (D11), and the CLAUDE.md tech stack line, are updated to say Spring Boot 4.
