# PharmaSync architecture

## C4 context
```mermaid
flowchart LR
  P[Pharmacist] --> S[PharmaSync]
  M[Head office manager] --> S
```

## C4 containers
```mermaid
flowchart LR
  P[Pharmacist] --> B[Branch POS<br/>Spring Boot :8081]
  B --> BD[(Branch H2)]
  B -- REST sync --> H[Head office<br/>Spring Boot :8080]
  H --> HD[(Head office H2)]
  M[Manager] --> H
```

## C4 components (branch)
```mermaid
flowchart LR
  W[web controllers] --> S[BranchService]
  S --> C[core: BranchNode, OperationLog, SyncClient]
  S --> ST[store: OperationStore]
  S --> G[sync: HttpSyncGateway]
  C --> D[common-domain]
```

## Utility tree
| # | Attribute | Scenario | Priority | Checked by |
|---|---|---|---|---|
| 1 | Availability | Branch keeps selling with no connection | High | OfflineContinuityTest |
| 2 | Reliability | Lost acknowledgement causes no double count | High | OfflineContinuityTest |
| 3 | Safety | Expired or synced-recall batch is not sold | High | SafetyTest |
| 4 | Consistency | All nodes agree after random disconnects | High | ChaosConvergenceTest |
| 5 | Performance | 5-item sale under 300 ms at p95 | Medium | Not measured |
| 6 | Bandwidth | 800 sales sync within 60 s at 256 kbps | Medium | Not measured |
| 7 | Modifiability | Module boundaries cannot be broken silently | Medium | ArchitectureTest |

## Sensitivity and trade-off points
- Sync batch size (200) affects resume cost and bandwidth use.
- Availability over consistency: an offline branch can sell a batch that was just recalled. Such sales are flagged after sync.
- H2 keeps setup simple but does not show behaviour on PostgreSQL.

## Pattern justification
| Pattern | Requirement | Classes | Rejected alternative |
|---|---|---|---|
| Command | FR4 | Operation, OperationLog | Overwriting stock rows |
| Strategy | FR2 | BatchPickingStrategy, FefoStrategy | Picking rule inside the sale method |
| State | FR7 | BatchState and its four states | Flags checked with if statements |
| Composite | FR1 | PackNode, PackComposite, PackLeaf | Fixed box and strip fields |
| Repository | FR3 | OperationStore, LedgerStore | SQL in controllers |
| Adapter | FR4 | SyncGateway, HttpSyncGateway | Sync logic calling HTTP directly |

## Not done yet
Spring Security, OpenAPI, Problem Details, pagination, Actuator and metrics, PostgreSQL, Docker Compose, Testcontainers, load tests, Observer pattern, the in-transit transfer state.
