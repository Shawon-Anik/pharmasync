# PharmaSync

Offline-first inventory and point-of-sale for a pharmacy chain (CSE 444, Project 5).

Modules:
- common-domain: shared domain model
- head-office: central server (port 8080)
- branch-pos: branch counter app (port 8081)

Run: start HeadOfficeApplication, then BranchPosApplication. Test: mvn verify.
Architecture and decisions: docs/architecture.md, docs/adr/.
