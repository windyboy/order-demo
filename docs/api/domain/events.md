# Domain Layer - Domain Events

> **Architecture Layer**: Core Domain (Hexagonal Architecture - Innermost Circle)

This document describes domain events in the order service. Domain events represent something significant that happened in the domain that domain experts care about.

## Table of Contents

- [Domain Event Pattern](#domain-event-pattern)
- [Base Interfaces](#base-interfaces)
- [OrderPlacedEvent](#orderplacedevent)
- [OrderStatusChangedEvent](#orderstatuschangedevent)
- [Event Publishing Pattern](#event-publishing-pattern)

---

## Domain Event Pattern

Domain events are a fundamental pattern in Domain-Driven Design that:

- Capture something that happened in the domain
- Are **immutable** once created
- Are named in **past tense** (OrderPlaced, not PlaceOrder)
- Contain **facts** about what happened, not commands
- Enable **loose coupling** between bounded contexts
- Support **eventual consistency** across aggregates

**Use Cases**:
- Triggering workflows (send email after order placed)
- Updating read models (CQRS pattern)
- Inter-service communication (microservices)
- Audit logging
- Analytics and monitoring

---

## Base Interfaces

### DomainEvent

**Package**: `me.windy.demo.order.core.domain.event`

**File**: `DomainEvent.kt`

Base interface for all domain events.

```kotlin
interface DomainEvent {
    val eventId: String           // Unique identifier for this event instance
    val occurredAt: Instant       // When this event occurred
    val eventType: String          // Type of the event (for routing/filtering)
}
```

### BaseDomainEvent

Abstract base implementation providing common event metadata.

```kotlin
abstract class BaseDomainEvent(
    override val eventId: String = UUID.randomUUID().toString(),
    override val occurredAt: Instant = Instant.now()
) : DomainEvent
```

**Features**:
- Automatic event ID generation
- Automatic timestamp
- Convenient base class for concrete events

---

## OrderPlacedEvent

**Package**: `me.windy.demo.order.core.domain.event`

**File**: `OrderPlacedEvent.kt`

### Overview

Domain event published when an order is successfully placed.

**Triggers**: When `Order.create()` is called

**Potential Reactions**:
- Send order confirmation email to customer
- Reserve inventory in warehouse system
- Create shipment request in logistics system
- Track analytics (order volume, revenue)
- Update customer lifetime value
- Notify customer service dashboard

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `orderId` | `OrderId` | The ID of the newly placed order |
| `totalAmount` | `Money` | Total order amount |
| `itemCount` | `Int` | Total number of items across all line items |
| `eventId` | `String` | Unique event identifier (inherited) |
| `occurredAt` | `Instant` | Event timestamp (inherited) |
| `eventType` | `String` | Always "OrderPlaced" |

### Example

```kotlin
data class OrderPlacedEvent(
    val orderId: OrderId,
    val totalAmount: Money,
    val itemCount: Int,
    override val eventId: String = UUID.randomUUID().toString(),
    override val occurredAt: Instant = Instant.now()
) : BaseDomainEvent(eventId, occurredAt) {
    override val eventType: String = "OrderPlaced"
}
```

### Event Payload Example

```json
{
  "eventId": "550e8400-e29b-41d4-a716-446655440000",
  "eventType": "OrderPlaced",
  "occurredAt": "2025-11-01T10:15:30Z",
  "orderId": "order-12345",
  "totalAmount": 59.97,
  "itemCount": 8
}
```

### When It's Raised

```kotlin
companion object {
    fun create(items: List<OrderItem>): Order {
        val order = Order(OrderId.generate(), items, OrderStatus.NEW)
        order._domainEvents.add(
            OrderPlacedEvent(
                orderId = order.id,
                totalAmount = order.total(),
                itemCount = items.sumOf { it.quantity }
            )
        )
        return order
    }
}
```

---

## OrderStatusChangedEvent

**Package**: `me.windy.demo.order.core.domain.event`

**File**: `OrderStatusChangedEvent.kt`

### Overview

Domain event published when an order status changes.

**Triggers**: When `Order.transitionTo()` succeeds

**Potential Reactions**:
- Update order tracking dashboard
- Notify customer of status change
- Trigger next workflow step
- Update metrics/analytics
- Sync with external systems
- Audit trail logging

### Properties

| Property | Type | Description |
|----------|------|-------------|
| `orderId` | `OrderId` | The ID of the order whose status changed |
| `previousStatus` | `OrderStatus` | The status before the change |
| `newStatus` | `OrderStatus` | The status after the change |
| `eventId` | `String` | Unique event identifier (inherited) |
| `occurredAt` | `Instant` | Event timestamp (inherited) |
| `eventType` | `String` | Always "OrderStatusChanged" |

### Example

```kotlin
data class OrderStatusChangedEvent(
    val orderId: OrderId,
    val previousStatus: OrderStatus,
    val newStatus: OrderStatus,
    override val eventId: String = UUID.randomUUID().toString(),
    override val occurredAt: Instant = Instant.now()
) : BaseDomainEvent(eventId, occurredAt) {
    override val eventType: String = "OrderStatusChanged"
}
```

### Event Payload Example

```json
{
  "eventId": "660e9500-f39c-52e5-b827-557766551111",
  "eventType": "OrderStatusChanged",
  "occurredAt": "2025-11-01T10:20:45Z",
  "orderId": "order-12345",
  "previousStatus": "NEW",
  "newStatus": "CONFIRMED"
}
```

### When It's Raised

```kotlin
fun transitionTo(newStatus: OrderStatus): Result<Order> {
    if (!status.canTransitionTo(newStatus)) {
        return Result.failure(OrderError.InvalidState(...))
    }
    
    val updatedOrder = copy(status = newStatus)
    updatedOrder._domainEvents.add(
        OrderStatusChangedEvent(
            orderId = id,
            previousStatus = status,
            newStatus = newStatus
        )
    )
    return Result.success(updatedOrder)
}
```

---

## Event Publishing Pattern

### Collection in Aggregate

Events are collected within the aggregate as they occur:

```kotlin
class Order {
    private val _domainEvents = mutableListOf<DomainEvent>()
    val domainEvents: List<DomainEvent> get() = _domainEvents.toList()
    
    // Business methods add events
    fun confirm(): Result<Order> {
        // ... validation ...
        _domainEvents.add(OrderStatusChangedEvent(...))
        return Result.success(this)
    }
}
```

### Publishing After Persistence

Events are published **after** successful persistence to maintain consistency:

```kotlin
@Transactional
fun placeOrder(items: List<OrderItem>): Result<OrderId> {
    // 1. Create order (events collected)
    val order = Order.create(items)
    
    // 2. Persist order
    repository.save(order).getOrThrow()
    
    // 3. Pull events and publish AFTER persistence
    val events = order.pullDomainEvents()
    eventPublisher.publishAll(events)
    
    return Result.success(order.id)
}
```

**Important**: The `pullDomainEvents()` method returns events and clears the internal list to prevent duplicate publishing.

### Production Pattern: Transactional Outbox

For production systems requiring guaranteed event delivery, use the **Transactional Outbox Pattern**:

1. Save order AND events in the same database transaction (atomic)
2. Separate process reads events from outbox table
3. Publishes events to message broker
4. Marks events as published

This ensures exactly-once delivery and maintains consistency.

**See**: [Transactional Outbox Pattern](https://microservices.io/patterns/data/transactional-outbox.html)

---

## Event Flow Diagram

```
┌─────────────┐
│   Domain    │
│  (Order)    │
│             │
│ 1. create() │──┐
│ 2. confirm()│  │ Events collected
└─────────────┘  │ in aggregate
                 ↓
         _domainEvents[]
                 │
                 │ 3. save()
                 ↓
         ┌──────────────┐
         │  Repository  │
         │    (Port)    │
         └──────────────┘
                 │
                 │ 4. pullDomainEvents()
                 ↓
         [OrderPlacedEvent,
          OrderStatusChangedEvent]
                 │
                 │ 5. publishAll()
                 ↓
         ┌──────────────┐
         │Event Publisher│
         │    (Port)    │
         └──────────────┘
                 │
                 ↓
         Message Broker
         (Kafka, RabbitMQ, etc.)
```

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Domain Events** | Order lifecycle changes | Decouples domain from side effects |
| **Event Sourcing** | Event history tracking | Audit trail, temporal queries |
| **CQRS** | Separate read/write models | Optimized for different use cases |
| **Transactional Outbox** | Guaranteed delivery | Exactly-once semantics |
| **Publish-Subscribe** | Event distribution | Loose coupling between services |

---

## Related Documentation

- [Order Aggregate](aggregates.md) - Raises domain events
- [DomainEventPublisher Port](../ports/outgoing.md#domaineventpublisher) - Publishing interface
- [PlaceOrderService](../application/services.md) - Event publishing orchestration
- [LoggingDomainEventPublisher](../adapters/infrastructure.md#loggingdomaineventpublisher) - Dev/test adapter

---

## Architecture Notes

Domain events are a **core pattern** in hexagonal architecture:

1. **Domain Layer**: Events are defined and raised here
2. **Port Layer**: `DomainEventPublisher` interface abstracts publishing
3. **Adapter Layer**: Concrete implementations (logging, Kafka, etc.)
4. **No Coupling**: Domain doesn't know how/where events are published

**Benefits**:
- Swap adapters (logging → Kafka) without changing domain
- Test with fake publisher
- Domain remains framework-independent
- Supports microservices architecture

**Location in Hexagon**: Core domain (events) + Outbound port (publisher interface).

