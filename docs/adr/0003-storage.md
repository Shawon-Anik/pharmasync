# ADR 3: Embedded H2 with JDBC

Status: accepted

## Context
The branch needs a database that works with no server. The project asks for PostgreSQL at head office.

## Options
(a) H2 on both sides. (b) H2 at branch, PostgreSQL at head office. (c) Spring Data JPA instead of JDBC.

## Decision
(a) with JDBC for now. PostgreSQL at head office is not done yet.

## Consequences
Simple to run. Does not meet the PostgreSQL requirement; memory and database writes are not one transaction.

## Evidence
RestoreAndReplayTest rebuilds both sides from stored operations. No load measurement yet.
