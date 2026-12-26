# ADR 4: Deterministic conflict rules

Status: accepted

## Context
Price changes and recalls can happen while a branch is offline.

## Options
(a) Reject late sales. (b) Keep every sale that happened and report the conflict.

## Decision
(b). Old-price sales stand and the difference is reported; negative stock creates a count task; sales after a recall are flagged.

## Consequences
Records match what happened at the counter; staff must act on reports.

## Evidence
ConflictRulesTest and ChaosConvergenceTest pass.
