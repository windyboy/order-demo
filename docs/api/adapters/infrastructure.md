# Adapter Layer - Infrastructure Adapters

> **Architecture Layer**: Adapter Layer (Hexagonal Architecture - External Systems)

This document describes outbound infrastructure adapters that implement port interfaces for persistence, messaging, and external services.

## Table of Contents

- [Infrastructure Adapter Overview](#infrastructure-adapter-overview)
- [InMemoryOrderRepository](#inmemoryorderrepository)
- [DummyStockAvailabilityChecker](#dummystockavailabilitychecker)
- [LoggingDomainEventPublisher](#loggingdomaineventpublisher)

---

## Infrastructure Adapter Overview

**Infrastructure adapters** are **outbound adapters** that:

- Implement port interfaces defined by the core
- Handle technology-specific details (databases, message brokers, HTTP clients)
- Adapt external systems to work with the core
- Can be swapped without changing core code
- Return Result types for error handling

**Key Principle**: The core defines what it needs (ports), adapters provide it (dependency inversion).

---

## InMemoryOrderRepository

**Package**: `me.windy.demo.order.adapter.outgoing.persistence.repo`

**File**: `InMemoryOrderRepository.kt`

### Overview

In-memory implementation of `OrderRepository` port. Provides fast, thread-safe storage for development and testing without requiring database setup.

**Use Cases**:
- Development (fast startup, no setup)
- Unit/integration testing (isolated, predictable)
- Demos (simple, self-contained)

**Production Alternative**: `JpaOrderRepository` (not yet implemented)

### Class Definition

```kotlin
@Singleton
@Requires(missingBeans = [OrderRepository::class])
class InMemoryOrderRepository : OrderRepository
```

### Annotations

| Annotation | Purpose |
|------------|---------|
| `@Singleton` | Single instance (shared state) |
| `@Requires(missingBeans = ...)` | Active only if no other OrderRepository exists |

**Fallback Strategy**: This implementation is the default. If a `JpaOrderRepository` is present, this one won't be created.

### Implementation

```kotlin
class InMemoryOrderRepository : OrderRepository {
    private val log = LoggerFactory.getLogger(InMemoryOrderRepository::class.java)
    private val store = ConcurrentHashMap<String, Order>()
    
    override fun save(order: Order): Result<OrderId> {
        return runCatching {
            store[order.id.value] = order
            log.debug("Order saved: id={}, items={}, status={}", order.id.value, order.items.size, order.status)
            order.id
        }
    }
    
    override fun findById(id: OrderId): Result<Order> {
        return runCatching {
            store[id.value] ?: throw NoSuchElementException("Order not found: ${id.value}")
        }
    }
    
    override fun exists(id: OrderId): Boolean {
        return store.containsKey(id.value)
    }
    
    override fun count(): Int {
        return store.size
    }
    
    fun clear() {
        store.clear()
        log.debug("All orders cleared")
    }
}
```

### Methods

#### save

Saves an order to in-memory storage.

```kotlin
override fun save(order: Order): Result<OrderId>
```

**Implementation Details**:
- Stores order in ConcurrentHashMap (thread-safe)
- Logs order details (debug level)
- Returns OrderId on success

**Thread Safety**: Uses `ConcurrentHashMap` for thread-safe operations.

---

#### findById

Finds an order by its identifier.

```kotlin
override fun findById(id: OrderId): Result<Order>
```

**Returns**:
- Success: Order if found
- Failure: `NoSuchElementException` if not found

---

#### exists

Checks if an order exists.

```kotlin
override fun exists(id: OrderId): Boolean
```

**Returns**: `true` if order exists, `false` otherwise

---

#### count

Returns total number of orders.

```kotlin
override fun count(): Int
```

**Use Cases**: Testing, monitoring, dashboards

---

#### clear (Testing Utility)

Clears all orders from storage.

```kotlin
fun clear()
```

**Use Case**: Reset state between tests

**Note**: Not part of the OrderRepository port interface. Only available on this specific implementation.

### Design Notes

**Pros**:
- ✅ Fast (no I/O)
- ✅ No setup required (no database)
- ✅ Simple implementation
- ✅ Perfect for tests
- ✅ Thread-safe

**Cons**:
- ❌ Not persistent (data lost on restart)
- ❌ No transactions
- ❌ No complex queries
- ❌ Limited capacity (memory bound)

**When to Use**:
- Development
- Unit/integration testing
- Demos
- Prototypes

**When NOT to Use**:
- Production (use JpaOrderRepository)
- Need persistence
- High volume
- Complex queries

---

## DummyStockAvailabilityChecker

**Package**: `me.windy.demo.order.adapter.outgoing.inventory`

**File**: `DummyStockAvailabilityChecker.kt`

### Overview

In-memory implementation of `StockAvailabilityChecker` port. Simulates stock levels for development and testing without requiring an external inventory service.

**Use Cases**:
- Development (fast, no external dependencies)
- Testing (controllable stock levels)
- Demos (pre-seeded with sample data)

**Production Alternative**: `RestStockChecker` (calls real inventory service via REST)

### Class Definition

```kotlin
@Singleton
@Requires(missingProperty = "inventory.service.url")
class DummyStockAvailabilityChecker : StockAvailabilityChecker
```

### Annotations

| Annotation | Purpose |
|------------|---------|
| `@Singleton` | Single instance (shared state) |
| `@Requires(missingProperty = ...)` | Active only if `inventory.service.url` is not configured |

**Fallback Strategy**: If inventory service URL is configured, this adapter is disabled in favor of the real one.

### Implementation

```kotlin
class DummyStockAvailabilityChecker : StockAvailabilityChecker {
    private val log = LoggerFactory.getLogger(DummyStockAvailabilityChecker::class.java)
    
    private val stockLevels = ConcurrentHashMap<String, Int>().apply {
        put("SKU-001", 100)
        put("SKU-002", 50)
        put("SKU-003", 0)  // Out of stock
    }
    
    override fun checkAvailability(sku: String, quantity: Int): Result<Boolean> {
        return runCatching {
            val availableStock = stockLevels.getOrDefault(sku, 100)  // Default: 100
            val isAvailable = availableStock >= quantity
            log.debug("Stock check: sku={}, requested={}, available={}, sufficient={}", 
                sku, quantity, availableStock, isAvailable)
            isAvailable
        }
    }
    
    override fun reserve(sku: String, quantity: Int): Result<Unit> {
        return runCatching {
            val currentStock = stockLevels.getOrDefault(sku, 100)
            if (currentStock >= quantity) {
                stockLevels[sku] = currentStock - quantity
                log.debug("Stock reserved: sku={}, quantity={}, remaining={}", sku, quantity, stockLevels[sku])
            } else {
                error("Insufficient stock for $sku: available=$currentStock, requested=$quantity")
            }
        }
    }
    
    fun addStock(sku: String, quantity: Int) {
        stockLevels.merge(sku, quantity) { current, add -> current + add }
        log.debug("Stock added: sku={}, added={}, total={}", sku, quantity, stockLevels[sku])
    }
    
    fun clearStock() {
        stockLevels.clear()
        log.debug("All stock cleared")
    }
}
```

### Methods

#### checkAvailability

Checks if product has sufficient stock.

```kotlin
override fun checkAvailability(sku: String, quantity: Int): Result<Boolean>
```

**Behavior**:
- Returns `true` if `availableStock >= quantity`
- Returns `false` if insufficient stock
- Defaults to 100 units for unknown SKUs

---

#### reserve

Reserves stock for a product.

```kotlin
override fun reserve(sku: String, quantity: Int): Result<Unit>
```

**Behavior**:
- Reduces stock level if sufficient
- Fails if insufficient stock
- Atomic operation (thread-safe)

---

#### addStock (Testing Utility)

Adds stock for a SKU.

```kotlin
fun addStock(sku: String, quantity: Int)
```

**Use Case**: Set up test scenarios

**Example**:
```kotlin
stockChecker.addStock("TEST-SKU", 50)
```

---

#### clearStock (Testing Utility)

Clears all stock.

```kotlin
fun clearStock()
```

**Use Case**: Reset state between tests

### Pre-seeded Stock

| SKU | Initial Stock | Purpose |
|-----|---------------|---------|
| SKU-001 | 100 | Normal stock level |
| SKU-002 | 50 | Moderate stock |
| SKU-003 | 0 | Out of stock (for testing failure scenarios) |
| Unknown SKUs | 100 (default) | Permissive for general testing |

### Design Notes

**Pros**:
- ✅ Fast (no network calls)
- ✅ Controllable (add/clear stock)
- ✅ No external dependencies
- ✅ Thread-safe
- ✅ Pre-seeded with test data

**Cons**:
- ❌ Not real inventory data
- ❌ No persistence
- ❌ Simplified logic (no reservations expiry, etc.)

**Production Alternative**:
```kotlin
@Singleton
@Requires(property = "inventory.service.url")
class RestStockChecker(
    @Value("\${inventory.service.url}") private val serviceUrl: String,
    private val httpClient: HttpClient
) : StockAvailabilityChecker {
    override fun checkAvailability(sku: String, quantity: Int): Result<Boolean> {
        // HTTP call to real inventory service
        return runCatching {
            val response = httpClient.toBlocking().retrieve(
                HttpRequest.GET("$serviceUrl/stock/$sku")
            )
            // Parse response, check availability
        }
    }
}
```

---

## LoggingDomainEventPublisher

**Package**: `me.windy.demo.order.adapter.outgoing.messaging`

**File**: `LoggingDomainEventPublisher.kt`

### Overview

Logging implementation of `DomainEventPublisher` port. Logs events to console instead of publishing to a real message broker. Perfect for development and testing.

**Use Cases**:
- Development (see events without message broker)
- Testing (verify events without infrastructure)
- Demos (visible event publishing)

**Production Alternative**: `KafkaEventPublisher`, `RabbitMQEventPublisher`, `SnsEventPublisher`

### Class Definition

```kotlin
@Singleton
@Requires(missingProperty = "messaging.broker.url")
class LoggingDomainEventPublisher : DomainEventPublisher
```

### Annotations

| Annotation | Purpose |
|------------|---------|
| `@Singleton` | Single instance |
| `@Requires(missingProperty = ...)` | Active only if `messaging.broker.url` is not configured |

**Fallback Strategy**: If message broker URL is configured, this adapter is disabled in favor of the real one.

### Implementation

```kotlin
class LoggingDomainEventPublisher : DomainEventPublisher {
    private val log = LoggerFactory.getLogger(LoggingDomainEventPublisher::class.java)
    private val publishedEvents = mutableListOf<DomainEvent>()
    
    override fun publish(event: DomainEvent): Result<Unit> {
        return runCatching {
            publishedEvents.add(event)
            
            when (event) {
                is OrderPlacedEvent -> {
                    log.info(
                        "📦 [OrderPlaced] orderId={}, total={}, items={}, eventId={}",
                        event.orderId.value,
                        event.totalAmount.amount,
                        event.itemCount,
                        event.eventId
                    )
                }
                is OrderStatusChangedEvent -> {
                    log.info(
                        "🔄 [OrderStatusChanged] orderId={}, from={}, to={}, eventId={}",
                        event.orderId.value,
                        event.previousStatus,
                        event.newStatus,
                        event.eventId
                    )
                }
                else -> {
                    log.info(
                        "📨 [{}] eventId={}, timestamp={}",
                        event.eventType,
                        event.eventId,
                        event.occurredAt
                    )
                }
            }
        }
    }
    
    fun getPublishedEvents(): List<DomainEvent> = publishedEvents.toList()
    
    fun clearEvents() {
        publishedEvents.clear()
        log.debug("All published events cleared")
    }
}
```

### Methods

#### publish

Publishes a domain event (logs it).

```kotlin
override fun publish(event: DomainEvent): Result<Unit>
```

**Behavior**:
- Stores event in memory (for testing verification)
- Logs event with emoji for visual distinction
- Different log format per event type

**Log Output Examples**:

**OrderPlacedEvent**:
```
📦 [OrderPlaced] orderId=order-123, total=59.97, items=8, eventId=evt-456
```

**OrderStatusChangedEvent**:
```
🔄 [OrderStatusChanged] orderId=order-123, from=NEW, to=CONFIRMED, eventId=evt-789
```

---

#### getPublishedEvents (Testing Utility)

Gets all published events.

```kotlin
fun getPublishedEvents(): List<DomainEvent>
```

**Use Case**: Verify events were published in tests

**Example**:
```kotlin
val events = eventPublisher.getPublishedEvents()
events.size shouldBe 1
events[0] shouldBeInstanceOf<OrderPlacedEvent>()
```

---

#### clearEvents (Testing Utility)

Clears published events.

```kotlin
fun clearEvents()
```

**Use Case**: Reset state between tests

### Design Notes

**Pros**:
- ✅ Visible events (console output)
- ✅ No infrastructure needed
- ✅ Easy to verify in tests
- ✅ Fast

**Cons**:
- ❌ Events not actually distributed
- ❌ Not persistent
- ❌ No retry logic
- ❌ Single process only

**Production Alternative**:
```kotlin
@Singleton
@Requires(property = "messaging.broker.url")
class KafkaEventPublisher(
    @Value("\${messaging.broker.url}") private val brokerUrl: String,
    private val kafkaProducer: KafkaProducer<String, DomainEvent>
) : DomainEventPublisher {
    override fun publish(event: DomainEvent): Result<Unit> {
        return runCatching {
            val record = ProducerRecord("domain-events", event.eventId, event)
            kafkaProducer.send(record).get()  // Synchronous send
        }
    }
}
```

---

## Adapter Configuration

### Environment-Based Activation

Adapters are activated based on configuration:

**Development** (no configuration):
```properties
# application.properties (empty or dev settings)
```
**Result**: In-memory adapters active

**Production**:
```properties
# application-prod.properties
inventory.service.url=https://inventory.example.com
messaging.broker.url=kafka://broker:9092
```
**Result**: Real adapters active, dummy adapters disabled

### Bean Replacement

```kotlin
// In production profile
@Singleton
@Replaces(InMemoryOrderRepository::class)
@Requires(env = ["prod"])
class JpaOrderRepository : OrderRepository {
    // Real database implementation
}
```

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Adapter** | All implementations | Adapt external systems to ports |
| **Strategy** | Multiple implementations | Swap at runtime |
| **Fallback** | @Requires annotations | Conditional activation |
| **Repository** | InMemoryOrderRepository | Persistence abstraction |
| **Stub** | Dummy implementations | Testing without infrastructure |

---

## Testing with Fakes vs Dummies

### Fakes (in test package)
```kotlin
class FakeOrderRepository : OrderRepository {
    private val orders = mutableMapOf<String, Order>()
    var shouldFail = false  // Controllable behavior
    
    override fun save(order: Order): Result<OrderId> {
        return if (shouldFail) {
            Result.failure(RuntimeException("Simulated failure"))
        } else {
            orders[order.id.value] = order
            Result.success(order.id)
        }
    }
}
```

**Use Case**: Unit tests with controllable behavior

### Dummies (in adapter package)
```kotlin
@Singleton
class DummyStockAvailabilityChecker : StockAvailabilityChecker {
    // Simple, pre-configured implementation
}
```

**Use Case**: Integration tests, demos

---

## Related Documentation

- [Outgoing Ports](../ports/outgoing.md) - Port interfaces implemented by these adapters
- [Application Services](../application/services.md) - Port consumers
- [Domain Model](../domain/aggregates.md) - Types used by adapters

---

## Architecture Notes

Infrastructure adapters demonstrate **hexagonal architecture** principles:

1. **Dependency Inversion**: Adapters implement ports defined by core
2. **Swappable**: Replace in-memory with real implementations
3. **Testing**: Dummy implementations for fast tests
4. **Configuration**: Environment-based activation
5. **Isolation**: Core doesn't know about databases, message brokers

**Location in Hexagon**: Outer adapter layer (outbound), implements ports defined by core.

### Dependency Direction

```
Domain (Order)
     ↑
Application (PlaceOrderService)
     ↑
Ports (OrderRepository interface)
     ↑
Adapters (InMemoryOrderRepository) ← You are here
     ↓
External Systems (none for in-memory)
```

Dependencies point **INWARD**: Adapters → Ports (defined in core).

