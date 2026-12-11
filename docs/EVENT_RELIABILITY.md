# Event reliability

How CareVoice modules exchange events, what is guaranteed, and what every event handler must do.
Applies from Phase 0 (Spring Modulith 1.4.14, JDBC event publication registry).

## How an event travels

1. A use case runs in one local transaction (`TransactionRunner`): load the aggregate, call the domain, save, then publish the events the aggregate raised (`DomainEventPublisher`).
2. `SpringDomainEventPublisher` hands each event to Spring's event bus. For every transactional listener of that event, including `@ApplicationModuleListener`, Spring Modulith writes one row to `event_publication` **in the same transaction**. If the use case rolls back, the state change and the publication rows are both discarded.
3. After commit, each listener runs in its own new transaction. With `@EnableAsync` (switched on in the phase that adds the first listener) it runs on a separate thread, so a slow or failing consumer never blocks or undoes the publisher.
4. When a listener returns normally, its row gets a `completion_date`. If it throws, the row stays incomplete.
5. On startup, `spring.modulith.events.republish-outstanding-events-on-restart=true` re-delivers every incomplete row.

## Guarantees

| Property | Guarantee |
|---|---|
| Event lost if the publisher's transaction commits | No. The publication row commits with the state change. |
| Event delivered if the publisher's transaction rolls back | No. |
| Delivery count | **At least once.** A listener can see the same event more than once (for example after a crash between the handler's commit and the completion update, or on restart re-delivery). |
| Exactly-once processing | **Not provided.** Handlers must make duplicates harmless (see below). |
| Order between different events | Not guaranteed, especially once listeners are asynchronous or re-delivered. |
| Automatic retry while the app is running | No. Failed publications are retried on restart, or explicitly through `IncompleteEventPublications` (a scheduled resubmission can be added when a module needs it). |

## Rules for every event handler

1. **Idempotent.** Processing the same event twice must leave the same state as processing it once. Use a business key enforced by the consumer's own tables, for example:
   - escalation: one task per `flagId` (unique constraint; a second delivery finds the task and does nothing);
   - risk: a visit counts only once per client profile (`visitId` already recorded → skip);
   - family: a visit counts only once per daily digest.
   When there is no natural key, record the processed `eventId` in a module-owned table.
2. **Own transaction, own tables.** A handler writes only its own module's tables. It never joins the publisher's transaction.
3. **No reliance on order.** If a handler needs a previous fact, it checks its own state and tolerates the fact arriving later or not at all.
4. **Fail by throwing.** Throwing leaves the publication incomplete so it can be retried; swallowing an error loses the event.
5. **Data minimisation.** Events carry IDs and plain values only, never names, transcripts or document text. Logs about events contain the event type and IDs only.

## Contracts and versioning

- Integration events are immutable records in the owning module's `contract` package. Consumers depend on the contract, never on the publisher's domain.
- Events are serialized to JSON in `event_publication.serialized_event`. Changing a record changes what incomplete rows deserialize into, so changes must be additive (new optional fields). A breaking change gets a new event type, for example `TaskResolvedV2`, published alongside the old one until no consumer needs it.

## Known limitations

- No retry with backoff while the app runs; recovery happens on restart unless a module adds scheduled resubmission.
- Completed rows are kept (completion mode `UPDATE`). A cleanup job (for example `CompletedEventPublications.deletePublicationsOlderThan`) is needed before production volumes.
- The registry is in the monolith's database. When a module becomes its own service, `DomainEventPublisher` is re-implemented as an outbox-to-broker publisher; the idempotency rules above stay the same.
