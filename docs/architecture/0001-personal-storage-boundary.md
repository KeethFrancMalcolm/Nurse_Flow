# ADR 0001 — Local ownership boundary

Status: approved direction from the NurseFlow 2.0 directive. Phase 0A records the decision. Phase 1 implements it.

A new installation needs a durable personal workspace while offline and with no Firebase configuration. Put personal records in Room, owner preferences in DataStore and deferred operations behind WorkManager. Use one application module with replaceable interfaces. Create an internal local owner ID independent of Firebase UID. Resolve that ID at the session boundary and constrain all rows, queries, file access and draft state by owner. Keep official assignments and approvals outside this repository.

Firebase Auth and Firestore remain legacy cloud adapters. Linking requires an explicit, authenticated user action and a preview. Synchronization or cloud backup of local records requires separate consent. Preserve guest records after account changes and allow access only through the permitted local workspace. Get product-owner approval for the detailed linking and device-sharing UX before committing to identity-conflict behavior. Evaluate Work-managed providers separately as specified in the master plan.

Use an explicit import protocol with deterministic source-scoped IDs, transactions, count and duration verification, and private quarantine. Keep original rows and historical times. This adds mapping and migration tests and prevents an authenticated cloud identity from automatically acquiring guest records.
