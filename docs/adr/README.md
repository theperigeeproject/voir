# Decision Records

Voir records significant decisions as structured text files so the codebase
evolves less chaotically. These records describe *why* and *how* the system is
shaped; the source code describes the records, not the other way round.

## Record types

| Type | Purpose |
|---|---|
| **ADR** | Architectural decision — structure, boundaries, outlines. Hard to reverse. |
| **TDD** | Technical decision — libraries, algorithms, data structures. Subordinate to ADRs. |
| **IDR** | Infrastructure decision — non-software concerns (hardware, runtime, environment). |
| **FR**  | Functional requirement — *what* the system does, verifiable. |
| **NFR** | Non-functional requirement — *how well*, cross-cutting quality attributes. |
| **PRD** | Product requirement — who it's for, the problem, the "why and what" from outside. |

## File convention

`<TYPE>-<NNNN>.md`, zero-padded to four digits. Numbering is **per type**,
independent sequences: `ADR-0001.md`, `TDD-0003.md`, `FR-0007.md`, …

## Format

ADR / TDD / IDR share a four-section body:

```
Status
Context
Decision
Consequences
```

FR / NFR carry a `Requirement` statement (and, for FR, how to verify it).
The PRD is a narrative document.

## Statuses

`Proposed` — under consideration, not yet binding.
`Accepted` — in force, describes the current system.
`Superseded` — replaced by a later record (which must be cited).
