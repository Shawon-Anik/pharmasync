# ADR 1: Sync operations, not rows

Status: accepted

## Context
Branches work offline; no sale may be lost or counted twice.

## Options
(a) Copy stock rows, last write wins. (b) Send an ordered log of immutable operations.

## Decision
(b). Each operation has a unique opId and a per-branch sequence; head office ignores duplicates and acknowledges a sequence.

## Consequences
Resumable and idempotent sync. The log grows and needs compaction later.

## Evidence
OfflineContinuityTest: 5,000 offline sales, lost acknowledgement, interrupted sync. All pass.
