# ADR 2: Two applications and one shared domain module

Status: accepted

## Context
Branch and head office deploy separately but share batch and sync rules.

## Options
(a) One application. (b) Two applications that share code by copying. (c) Multi-module build with common-domain.

## Decision
(c). common-domain has no Spring dependency.

## Consequences
Rules are written once; a change in the shared module affects both sides.

## Evidence
ArchitectureTest enforces the boundaries and runs in CI.
