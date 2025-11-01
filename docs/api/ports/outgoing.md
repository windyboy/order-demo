# Port Layer - Outgoing Ports

> **Architecture Layer**: Port Layer (Hexagonal Architecture - Interface Boundary)

This document describes outbound ports (driven ports) that define how the application core interacts with external systems and infrastructure.

## Table of Contents

- [Outgoing Port Pattern](#outgoing-port-pattern)
- [OrderRepository](#orderrepository)
- [OrderQueryRepository](#orderqueryrepository)
- [StockAvailabilityChecker](#stockavailabilitychecker)
- [DomainEventPublisher](#domaineventpublisher)

---

## Outgoing Port Pattern

**Outgoing ports** (also called "driven ports") are interfaces that define the application's dependencies on external systems. They:

- Define **what the application needs** from external systems
- Are **defined by** the core (domain perspective)
- Are **implemented by** outbound adapters (infrastructure)
- Use **business semantics**, not technical terms
- Return **Result types** for explicit error handling

**Key Principle**: The core defines the interface it needs; infrastructure adapts to implement it (dependency inversion).

```
PlaceOrderService ──needs──> OrderRepository (Port)
                                    ↑
                               implemented by
                                    │
                         InMemoryOrderRepository (Adapter)
                         JpaOrderRepository (Adapter)
```

---

## OrderRepository

**Package**: `me.windy.demo.order.core.port.outgoing`

**File**: `OrderRepository.kt`

### Overview

Port for Order persistence operations. Provides create/read operations for Order aggregates using business semantics.

**Key Design Points**:
- ✅ **Dependency Inversion**: Domain defines what it needs
- ✅ **Framework Agnostic**: No JPA, JDBC, or database-specific types
- ✅ **Business Semantics**: Named from domain perspective ("OrderRepository")
- ✅ **Result Types**: Explicit error handling, no checked exceptions

### Interface Definition

```kotlin
interface OrderRepository {
    fun save(order: Order): Result<OrderId>
    fun findById(id: OrderId): Result<Order>
    fun exists(id: OrderId): Boolean
    fun count(): Int
}
```

### Methods

#### save

Saves an order to persistent storage.

```kotlin
fun save(order: Order): Result<OrderId>
```

**Parameters**:
- `order`: The Order aggregate to persist

**Returns**: `Result<OrderId>`
- Success: The OrderId of the saved order
- Failure: Error if persistence fails (database error, constraint violation, etc.)

**Example**:
```kotlin
val order = Order.create(items)
repository.save(order).fold(
    onSuccess = { orderId -> println("Saved: $orderId") },
    onFailure = { error -> println("Failed: ${error.message}") }
)
```

---

#### findById

Finds an order by its unique identifier.

```kotlin
fun findById(id: OrderId): Result<Order>
```

**Parameters**:
- `id`: The order identifier to search for

**Returns**: `Result<Order>`
- Success: The Order aggregate if found
- Failure: Error if not found or lookup fails

**Example**:
```kotlin
repository.findById(OrderId.of("order-123")).fold(
    onSuccess = { order -> processOrder(order) },
    onFailure = { error -> handleNotFound() }
)
```

---

#### exists

Checks if an order exists without loading it.

```kotlin
fun exists(id: OrderId): Boolean
```

**Parameters**:
- `id`: The order identifier to check

**Returns**: `true` if order exists, `false` otherwise

**Example**:
```kotlin
if (repository.exists(orderId)) {
    // Order exists
}
```

---

#### count

Returns the total count of orders in the repository.

```kotlin
fun count(): Int
```

**Returns**: Total number of orders

**Use Cases**: Testing, monitoring, dashboard statistics

---

### Implementations

| Implementation | Package | Purpose | Environment |
|----------------|---------|---------|-------------|
| `InMemoryOrderRepository` | `adapter.outgoing.persistence.repo` | Fast in-memory storage | dev/test |
| `JpaOrderRepository` | (not yet implemented) | Persistent SQL database | prod |
| `FakeOrderRepository` | `test.core.fakes` | Controllable test double | test |

**See**:
- [InMemoryOrderRepository](../adapters/infrastructure.md#inmemoryorderrepository)
- [FakeOrderRepository](#) (in test package)

### Called By

| Caller | Purpose |
|--------|---------|
| `PlaceOrderService` | Save newly created orders |
| Query services (future) | Load orders for display |

---

## OrderQueryRepository

**Package**: `me.windy.demo.order.core.port.outgoing`

**File**: `OrderQueryRepository.kt`

### Overview

Query repository for read-only Order operations. Implements the **CQRS pattern** by separating read operations from write operations, allowing different optimization strategies.

### Interface Definition

```kotlin
interface OrderQueryRepository {
    fun findById(id: OrderId): Result<Order>
    fun findByStatus(status: OrderStatus): Result<List<Order>>
    fun findAll(limit: Int = 100, offset: Int = 0): Result<List<Order>>
    fun exists(id: OrderId): Boolean
    fun count(): Int
    fun countByStatus(status: OrderStatus): Int
}
```

### Methods

#### findById

```kotlin
fun findById(id: OrderId): Result<Order>
```

Finds an order by its unique identifier.

---

#### findByStatus

```kotlin
fun findByStatus(status: OrderStatus): Result<List<Order>>
```

Finds all orders with a specific status.

**Parameters**:
- `status`: The order status to filter by

**Returns**: `Result<List<Order>>` - List of orders (empty if none found)

**Example**:
```kotlin
repository.findByStatus(OrderStatus.NEW).fold(
    onSuccess = { orders -> displayNewOrders(orders) },
    onFailure = { error -> handleError() }
)
```

---

#### findAll

```kotlin
fun findAll(limit: Int = 100, offset: Int = 0): Result<List<Order>>
```

Finds all orders with pagination support.

**Parameters**:
- `limit`: Maximum number of orders to return (default: 100)
- `offset`: Starting position for pagination (default: 0)

**Returns**: `Result<List<Order>>`

---

#### countByStatus

```kotlin
fun countByStatus(status: OrderStatus): Int
```

Counts orders by status.

**Example**:
```kotlin
val pendingCount = repository.countByStatus(OrderStatus.NEW)
```

### CQRS Pattern

**Command-Query Responsibility Segregation**:
- **OrderRepository**: Write operations (save)
- **OrderQueryRepository**: Read operations (find, count)

**Benefits**:
- Different data models (normalized vs denormalized)
- Different databases (OLTP vs OLAP)
- Independent scaling
- Optimized for specific use cases

**Note**: Current implementation may use the same adapter for both ports.

---

## StockAvailabilityChecker

**Package**: `me.windy.demo.order.core.port.outgoing`

**File**: `StockAvailabilityChecker.kt`

### Overview

Port for checking product stock availability. Provides business-oriented interface for inventory operations.

**Business Semantics**: Named from the domain perspective - "checking stock availability", not "calling inventory service".

### Interface Definition

```kotlin
interface StockAvailabilityChecker {
    fun checkAvailability(sku: String, quantity: Int): Result<Boolean>
    fun reserve(sku: String, quantity: Int): Result<Unit>
    fun checkAndReserve(sku: String, quantity: Int): Result<Unit>
}
```

### Methods

#### checkAvailability

Checks if the specified product has sufficient stock.

```kotlin
fun checkAvailability(sku: String, quantity: Int): Result<Boolean>
```

**Parameters**:
- `sku`: Product identifier
- `quantity`: Required quantity

**Returns**: `Result<Boolean>`
- Success: `true` if sufficient stock available, `false` otherwise
- Failure: Error if stock check fails (service unavailable, etc.)

---

#### reserve

Reserves stock for the specified product.

```kotlin
fun reserve(sku: String, quantity: Int): Result<Unit>
```

**Parameters**:
- `sku`: Product identifier
- `quantity`: Quantity to reserve

**Returns**: `Result<Unit>`
- Success: Stock reserved
- Failure: Insufficient stock or reservation failure

---

#### checkAndReserve

Checks and reserves in a single operation (convenience method).

```kotlin
fun checkAndReserve(sku: String, quantity: Int): Result<Unit>
```

**Default Implementation**:
```kotlin
fun checkAndReserve(sku: String, quantity: Int): Result<Unit> {
    return checkAvailability(sku, quantity).fold(
        onSuccess = { available ->
            if (available) {
                reserve(sku, quantity)
            } else {
                Result.failure(RuntimeException("Insufficient stock for $sku"))
            }
        },
        onFailure = { throwable -> Result.failure(throwable) }
    )
}
```

**Example Usage**:
```kotlin
// In PlaceOrderService
items.forEach { item ->
    stockChecker.checkAndReserve(item.sku, item.quantity).fold(
        onSuccess = { /* continue */ },
        onFailure = { error ->
            return Result.failure(
                OrderError.InsufficientStock(
                    message = "Out of stock: ${item.sku}"
                )
            )
        }
    )
}
```

### Implementations

| Implementation | Package | Purpose | Environment |
|----------------|---------|---------|-------------|
| `DummyStockAvailabilityChecker` | `adapter.outgoing.inventory` | Simulated stock levels | dev/test |
| `RestStockChecker` | (not yet implemented) | Real inventory service via REST | prod |
| `FakeStockAvailabilityChecker` | `test.core.fakes` | Controllable test double | test |

**See**:
- [DummyStockAvailabilityChecker](../adapters/infrastructure.md#dummystockavailabilitychecker)
- [FakeStockAvailabilityChecker](#) (in test package)

---

## DomainEventPublisher

**Package**: `me.windy.demo.order.core.port.outgoing`

**File**: `DomainEventPublisher.kt`

### Overview

Port for publishing domain events. Allows the domain to communicate changes to the outside world without depending on specific messaging infrastructure (Kafka, RabbitMQ, AWS SNS, etc.).

### Interface Definition

```kotlin
interface DomainEventPublisher {
    fun publish(event: DomainEvent): Result<Unit>
    fun publishAll(events: List<DomainEvent>): Result<Unit>
}
```

### Methods

#### publish

Publishes a single domain event.

```kotlin
fun publish(event: DomainEvent): Result<Unit>
```

**Parameters**:
- `event`: The domain event to publish

**Returns**: `Result<Unit>`
- Success: Event published successfully
- Failure: Publishing failed (broker unavailable, serialization error, etc.)

**Example**:
```kotlin
val event = OrderPlacedEvent(orderId, total, itemCount)
eventPublisher.publish(event).fold(
    onSuccess = { println("Event published") },
    onFailure = { error -> println("Publishing failed: ${error.message}") }
)
```

---

#### publishAll

Publishes multiple domain events.

```kotlin
fun publishAll(events: List<DomainEvent>): Result<Unit>
```

**Parameters**:
- `events`: List of domain events to publish

**Returns**: `Result<Unit>`
- Success: All events published successfully
- Failure: One or more events failed to publish

**Default Implementation**:
```kotlin
fun publishAll(events: List<DomainEvent>): Result<Unit> {
    return runCatching {
        events.forEach { event ->
            publish(event).getOrThrow()
        }
    }
}
```

**Example Usage**:
```kotlin
// In PlaceOrderService
val order = Order.create(items)
repository.save(order)

val events = order.pullDomainEvents()
eventPublisher.publishAll(events).fold(
    onSuccess = { /* events published */ },
    onFailure = { error -> /* handle error */ }
)
```

### Implementations

| Implementation | Package | Purpose | Environment |
|----------------|---------|---------|-------------|
| `LoggingDomainEventPublisher` | `adapter.outgoing.messaging` | Logs events to console | dev/test |
| `KafkaEventPublisher` | (not yet implemented) | Publishes to Kafka | prod |
| `FakeDomainEventPublisher` | `test.core.fakes` | Controllable test double | test |

**See**:
- [LoggingDomainEventPublisher](../adapters/infrastructure.md#loggingdomaineventpublisher)
- [Domain Events](../domain/events.md)

### Event Publishing Pattern

**Current Pattern** (acceptable for dev/test):
1. Create order (events collected in aggregate)
2. Save order to repository
3. Pull events from aggregate
4. Publish events

**Production Pattern** (Transactional Outbox):
1. Save order AND events in same transaction (atomic)
2. Separate process reads events from outbox table
3. Publishes to message broker
4. Marks as published

**See**: [Event Publishing Pattern](../domain/events.md#event-publishing-pattern)

---

## Port Design Principles

### Business Semantics

Ports use **business language**, not technical terms:

✅ **Good**:
- `StockAvailabilityChecker` - What it does for the business
- `OrderRepository` - Business concept
- `DomainEventPublisher` - Domain perspective

❌ **Bad**:
- `InventoryServiceGateway` - Technical implementation detail
- `OrderDAO` - Technology-specific (Data Access Object)
- `KafkaProducer` - Tied to specific technology

### Framework Independence

Ports have **zero infrastructure dependencies**:

✅ **Good**:
```kotlin
interface OrderRepository {
    fun save(order: Order): Result<OrderId>
}
```

❌ **Bad**:
```kotlin
interface OrderRepository : JpaRepository<OrderEntity, Long> {
    // Tied to JPA framework
}
```

### Result Types

Ports use **Result types** for explicit error handling:

✅ **Good**:
```kotlin
fun save(order: Order): Result<OrderId>
```

❌ **Bad**:
```kotlin
@Throws(SQLException::class, IOException::class)
fun save(order: Order): OrderId
```

---

## Adapter Swapping Example

The power of ports: **swap implementations without changing core code**.

### Development Environment

```kotlin
// Use fast in-memory implementations
@Singleton
class InMemoryOrderRepository : OrderRepository { /**/ }

@Singleton
class DummyStockAvailabilityChecker : StockAvailabilityChecker { /**/ }
```

### Production Environment

```kotlin
// Use real infrastructure
@Singleton
@Requires(env = ["prod"])
class JpaOrderRepository : OrderRepository { /**/ }

@Singleton
@Requires(env = ["prod"])
class RestStockChecker : StockAvailabilityChecker { /**/ }
```

**Result**: `PlaceOrderService` code doesn't change! It depends on the **port interface**, not concrete implementations.

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Dependency Inversion** | Core defines interfaces | Core independent of infrastructure |
| **Repository** | OrderRepository | Persistence abstraction |
| **Adapter** | Implementations | Technology-specific details hidden |
| **Strategy** | Multiple implementations | Runtime swapping |
| **Result Type** | Error handling | Explicit, type-safe errors |

---

## Related Documentation

- [Domain Model](../domain/aggregates.md) - Types used by ports
- [Application Services](../application/services.md) - Port consumers
- [Infrastructure Adapters](../adapters/infrastructure.md) - Port implementations
- [Domain Events](../domain/events.md) - Published by DomainEventPublisher

---

## Architecture Notes

Outgoing ports are **essential** to hexagonal architecture:

1. **Core Defines Needs**: Domain says "I need to save orders", not "I need JPA"
2. **Dependency Inversion**: Infrastructure implements what core needs
3. **Testability**: Easy to provide fakes in tests
4. **Technology Independence**: Swap databases, message brokers without changing core
5. **Business Semantics**: Ports speak the language of the domain

**Location in Hexagon**: Port layer (interfaces defined in core), implemented by outer adapters.

### Architecture Diagram

```
┌────────────────────────────────────────────┐
│            CORE (Inner)                    │
│  ┌─────────────────────────────────┐      │
│  │  PlaceOrderService              │      │
│  │                                 │      │
│  │  needs: OrderRepository ────────┼─┐    │
│  │  needs: StockAvailabilityChecker│ │    │
│  │  needs: DomainEventPublisher    │ │    │
│  └─────────────────────────────────┘ │    │
└────────────────────────────────────────┼───┘
                                         │
                            implemented by
                                         ↓
┌────────────────────────────────────────────┐
│         ADAPTERS (Outer)                   │
│  ┌──────────────────────────────────┐     │
│  │ InMemoryOrderRepository          │     │
│  │ DummyStockAvailabilityChecker    │     │
│  │ LoggingDomainEventPublisher      │     │
│  └──────────────────────────────────┘     │
└────────────────────────────────────────────┘
```

**Dependencies point INWARD**: Adapters → Ports (defined in core).

