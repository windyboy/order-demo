# Application Layer - Handlers

> **Architecture Layer**: Application Layer (Hexagonal Architecture - Use Case Entry Points)

This document describes use case handlers that implement inbound port interfaces and serve as entry points to the application core.

## Table of Contents

- [Handler Pattern](#handler-pattern)
- [PlaceOrderHandler](#placeorderhandler)
- [ApplicationConfig](#applicationconfig)

---

## Handler Pattern

**Handlers** are thin implementations of inbound ports (use case interfaces) that delegate to application services.

**Purpose**:
- Implement inbound port interfaces
- Serve as entry point for use cases
- Delegate to application services
- Provide minimal request/response transformation

**Pattern**:
```
Adapter → UseCase Interface → Handler → Service → Domain
```

**Why Handlers?**
- **Separation of Concerns**: Port implementation separate from business logic
- **Thin Layer**: No business logic, just delegation
- **Feature Toggles**: Can conditionally enable/disable handlers
- **Flexibility**: Easy to add middleware, logging, metrics

---

## PlaceOrderHandler

**Package**: `me.windy.demo.order.core.application.handler`

**File**: `PlaceOrderHandler.kt`

### Overview

Handler for the Place Order use case. Implements the `PlaceOrderUseCase` inbound port and delegates to `PlaceOrderService` for business logic execution.

### Class Definition

```kotlin
@Singleton
@Requires(property = "features.order.enabled", notEquals = "false", defaultValue = "true")
class PlaceOrderHandler(
    private val service: PlaceOrderService
) : PlaceOrderUseCase {
    override fun execute(command: PlaceOrderCommand): Result<OrderId> {
        return service.placeOrder(command.items)
    }
}
```

### Annotations

| Annotation | Purpose |
|------------|---------|
| `@Singleton` | Single instance managed by DI container |
| `@Requires(...)` | Conditional bean creation (feature toggle) |

**Feature Toggle**: Handler is only created if `features.order.enabled` is not explicitly set to `false`. This allows disabling the order placement feature via configuration.

### Dependencies

| Dependency | Type | Purpose |
|------------|------|---------|
| `service` | `PlaceOrderService` | Business logic execution |

### Methods

#### execute

Executes the place order use case.

```kotlin
override fun execute(command: PlaceOrderCommand): Result<OrderId>
```

**Implementation**:
```kotlin
override fun execute(command: PlaceOrderCommand): Result<OrderId> {
    return service.placeOrder(command.items)
}
```

**Flow**:
1. Receive `PlaceOrderCommand` from adapter
2. Extract items from command
3. Delegate to service
4. Return result directly

**Parameters**:
- `command`: PlaceOrderCommand containing order items and request ID

**Returns**: `Result<OrderId>`
- Success: OrderId of newly created order
- Failure: OrderError (see [Domain Errors](../domain/errors.md))

### Design Notes

**Why So Thin?**

The handler is intentionally minimal:
- ✅ **Single Responsibility**: Just implements the port
- ✅ **No Business Logic**: That's in the service
- ✅ **Simple Delegation**: Easy to understand
- ✅ **Easy to Test**: Minimal moving parts

**Handler vs Service**:

| Aspect | Handler | Service |
|--------|---------|---------|
| **Purpose** | Implement port interface | Business logic orchestration |
| **Dependencies** | Service | Ports (repository, etc.) |
| **Complexity** | Minimal | Moderate |
| **Business Logic** | None | All orchestration logic |
| **Testing** | Simple delegation test | Complex business scenarios |

### Call Chain

```
OrderController (HTTP Adapter)
    ↓
PlaceOrderUseCase (Port Interface)
    ↓
PlaceOrderHandler (Port Implementation) ← You are here
    ↓
PlaceOrderService (Business Logic)
    ↓
Order.create() (Domain)
```

### Usage Example

**From HTTP Controller**:
```kotlin
@Controller("/orders")
class OrderController(
    private val placeOrderUseCase: PlaceOrderUseCase  // Handler injected here
) {
    @Post
    fun place(@Body request: PlaceOrderRequest): HttpResponse<*> {
        val command = mapper.toCommand(request)
        val result = placeOrderUseCase.execute(command)  // Calls handler
        return toHttpResponse(result)
    }
}
```

**From CLI Adapter**:
```kotlin
@Singleton
class OrderCLI(
    private val placeOrderUseCase: PlaceOrderUseCase  // Same handler!
) {
    fun runDemo() {
        val command = PlaceOrderCommand(items)
        val result = placeOrderUseCase.execute(command)  // Calls handler
        result.fold(/*...*/)
    }
}
```

**Note**: Both adapters use the **same handler**, which calls the **same service**. Zero code duplication!

### Testing

```kotlin
class PlaceOrderHandlerTest : StringSpec({
    "should delegate to service and return result" {
        // Arrange
        val mockService = mockk<PlaceOrderService>()
        val handler = PlaceOrderHandler(mockService)
        val command = PlaceOrderCommand(items = listOf(/*...*/))
        val expectedOrderId = OrderId.generate()
        
        every { mockService.placeOrder(any()) } returns Result.success(expectedOrderId)
        
        // Act
        val result = handler.execute(command)
        
        // Assert
        result.isSuccess shouldBe true
        result.getOrNull() shouldBe expectedOrderId
        verify(exactly = 1) { mockService.placeOrder(command.items) }
    }
})
```

**Test Focus**: Verify delegation, not business logic (service has those tests).

---

## ApplicationConfig

**Package**: `me.windy.demo.order.core.application.config`

**File**: `ApplicationConfig.kt`

### Overview

Application configuration factory that wires up application services with their dependencies using dependency injection.

### Class Definition

```kotlin
@Factory
class ApplicationConfig {
    @Singleton
    fun placeOrderService(
        repository: OrderRepository,
        stockChecker: StockAvailabilityChecker,
        eventPublisher: DomainEventPublisher
    ): PlaceOrderService {
        return PlaceOrderService(repository, stockChecker, eventPublisher)
    }
}
```

### Purpose

- **Dependency Injection Setup**: Creates service instances with dependencies
- **Constructor Injection**: Enables testability and immutability
- **Single Responsibility**: Configuration is separate from business logic
- **Explicit Dependencies**: Clear what each service needs

### How It Works

1. Micronaut scans for `@Factory` classes
2. Finds factory methods annotated with `@Singleton`
3. Resolves dependencies (OrderRepository, etc.)
4. Calls factory method to create instance
5. Manages singleton lifecycle

### Configuration

**Factory Method**:
```kotlin
@Singleton
fun placeOrderService(
    repository: OrderRepository,
    stockChecker: StockAvailabilityChecker,
    eventPublisher: DomainEventPublisher
): PlaceOrderService
```

**Dependency Resolution**:
- Micronaut automatically injects implementations of port interfaces
- Based on `@Singleton`, `@Requires`, and other annotations
- Adapters register themselves as implementations

**Example Resolution**:
```
PlaceOrderService needs:
  - OrderRepository → InMemoryOrderRepository (found via @Singleton)
  - StockAvailabilityChecker → DummyStockAvailabilityChecker (found)
  - DomainEventPublisher → LoggingDomainEventPublisher (found)
```

### Benefits

**Testability**:
```kotlin
// In tests, create service directly with fakes
val service = PlaceOrderService(
    repository = FakeOrderRepository(),
    stockChecker = FakeStockAvailabilityChecker(),
    eventPublisher = FakeDomainEventPublisher()
)
```

**Flexibility**:
- Swap implementations via configuration
- Override beans for different environments
- Easy to add new services

**Explicitness**:
- All dependencies visible in constructor
- No hidden dependencies
- Clear dependency graph

### Alternative Configuration Styles

**Without Factory** (direct injection):
```kotlin
@Singleton
class PlaceOrderService @Inject constructor(
    private val repository: OrderRepository,
    // ...
)
```

**Why Factory is Used**:
- Explicit creation logic
- Easier to test factory
- Clear separation of configuration
- Can add initialization logic if needed

---

## Handler Pattern Benefits

### Adapter Swapping

Both HTTP and CLI adapters depend on `PlaceOrderUseCase`, not `PlaceOrderHandler`:

```kotlin
// HTTP Adapter
class OrderController(private val placeOrderUseCase: PlaceOrderUseCase)

// CLI Adapter
class OrderCLI(private val placeOrderUseCase: PlaceOrderUseCase)
```

**Result**: If we add another handler implementation, adapters don't need to change.

### Feature Toggles

```kotlin
@Requires(property = "features.order.enabled", notEquals = "false")
class PlaceOrderHandler(/*...*/)
```

**Usage**:
```properties
# application.properties
features.order.enabled=false  # Disables order placement
```

**Benefits**:
- Runtime feature control
- A/B testing
- Gradual rollouts
- Emergency kill switch

### Cross-Cutting Concerns

Handlers are perfect places for:
- Logging entry/exit
- Metrics collection
- Request tracing
- Circuit breakers
- Rate limiting

**Example Enhancement**:
```kotlin
class PlaceOrderHandler(private val service: PlaceOrderService) : PlaceOrderUseCase {
    private val log = LoggerFactory.getLogger(javaClass)
    private val metrics = MetricsRegistry()
    
    override fun execute(command: PlaceOrderCommand): Result<OrderId> {
        log.info("Placing order: requestId={}", command.requestId)
        val startTime = System.currentTimeMillis()
        
        return service.placeOrder(command.items).also { result ->
            val duration = System.currentTimeMillis() - startTime
            metrics.recordDuration("place_order", duration)
            
            if (result.isSuccess) {
                log.info("Order placed successfully: orderId={}", result.getOrNull())
            } else {
                log.error("Order placement failed", result.exceptionOrNull())
            }
        }
    }
}
```

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Delegation** | Handler → Service | Separates concerns |
| **Dependency Injection** | Constructor injection | Testability, flexibility |
| **Factory** | ApplicationConfig | Explicit object creation |
| **Feature Toggle** | @Requires annotation | Runtime feature control |
| **Adapter** | Port implementation | Decouples interface from implementation |

---

## Related Documentation

- [PlaceOrderUseCase](../ports/incoming.md#placeorderusecase) - Inbound port interface
- [PlaceOrderService](services.md#placeorderservice) - Business logic
- [OrderController](../adapters/http.md) - HTTP adapter using this handler
- [OrderCLI](../adapters/cli.md) - CLI adapter using this handler

---

## Architecture Notes

Handlers demonstrate **hexagonal architecture** principles:

1. **Port Implementation**: Implements inbound port interface
2. **Thin Layer**: No business logic, just delegation
3. **Dependency Direction**: Handler → Service → Domain (inward)
4. **Adapter Independence**: Works with any adapter
5. **Framework Minimal**: Only uses DI annotations

**Location in Hexagon**: Application layer (implements ports, delegates to services).

### Dependency Graph

```
       Adapters
       (HTTP, CLI)
            ↓
     PlaceOrderUseCase
        (Port Interface)
            ↓
    PlaceOrderHandler ← You are here
         (Implements)
            ↓
    PlaceOrderService
      (Business Logic)
            ↓
          Domain
      (Order, Money)
```

All arrows point **INWARD** - that's hexagonal architecture!

