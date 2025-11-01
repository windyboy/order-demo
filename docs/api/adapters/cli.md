# Adapter Layer - CLI Adapter

> **Architecture Layer**: Adapter Layer (Hexagonal Architecture - External Interface)

This document describes the Command-Line Interface (CLI) adapter that demonstrates adapter swapping by using the same use case as the HTTP adapter.

## Table of Contents

- [CLI Adapter Overview](#cli-adapter-overview)
- [OrderCLI](#ordercli)
- [Adapter Swapping Demonstration](#adapter-swapping-demonstration)

---

## CLI Adapter Overview

The **CLI adapter** is an **alternative inbound adapter** that:

- Provides command-line interface for order operations
- Demonstrates **adapter swapping** (same core, different UI)
- Uses the **same PlaceOrderUseCase** as HTTP adapter
- Proves hexagonal architecture works (zero core changes needed)
- Great for demos, testing, and scripting

**Key Principle**: The adapter changes (HTTP → CLI), but the core business logic remains unchanged.

---

## OrderCLI

**Package**: `me.windy.demo.order.adapter.incoming.cli`

**File**: `OrderCLI.kt`

### Overview

Command-line interface adapter for the order service. Uses the **same use case** as the HTTP adapter (`PlaceOrderUseCase`), demonstrating the power of hexagonal architecture's adapter swapping capability.

**Hexagonal Architecture Demonstration**:
- ✅ **Same Core Logic**: Uses `PlaceOrderUseCase` (same as OrderController)
- ✅ **Different UI**: CLI instead of HTTP REST API
- ✅ **Zero Core Changes**: Domain/Application layers unchanged
- ✅ **Proves Ports & Adapters**: This is the essence of hexagonal architecture!

### Class Definition

```kotlin
@Singleton
@Requires(property = "adapter.cli.enabled", value = "true", defaultValue = "false")
class OrderCLI(
    private val placeOrderUseCase: PlaceOrderUseCase
)
```

### Annotations

| Annotation | Purpose |
|------------|---------|
| `@Singleton` | Single instance managed by DI container |
| `@Requires(...)` | Only enabled when `adapter.cli.enabled=true` |

**Configuration**: CLI adapter is disabled by default to prevent activation in production. Enable via configuration for demos and testing.

### Dependencies

| Dependency | Type | Purpose |
|------------|------|---------|
| `placeOrderUseCase` | `PlaceOrderUseCase` (Port) | **Same use case** as HTTP adapter! |

**Critical Note**: This is the **exact same interface** used by `OrderController`. Same business logic, different UI!

---

### Methods

#### runDemo

Runs an interactive CLI demo of the order service.

```kotlin
fun runDemo()
```

**Purpose**: Demonstrates the complete order placement flow with user-friendly console output.

**Implementation Flow**:
1. Display demo banner
2. Create sample order items (domain objects)
3. Display order details
4. Execute use case via port interface
5. Display success/failure result
6. Show architecture insights

**Console Output Example**:
```
╔════════════════════════════════════════════════════════════════╗
║          Order Service - CLI Adapter Demo                     ║
║          Hexagonal Architecture in Action                     ║
╚════════════════════════════════════════════════════════════════╝

📦 Creating sample order...

🛒 Order Items:
   • APPLE-001: $5.99 × 3 = $17.97
   • BANANA-002: $2.49 × 5 = $12.45
   • ORANGE-003: $4.50 × 2 = $9.00
   ─────────────────────────────────
   💰 Total: $39.42

🚀 Placing order via PlaceOrderUseCase...

✅ SUCCESS!
   Order ID: 550e8400-e29b-41d4-a716-446655440000

🎯 Architecture Insight:
   This CLI adapter used the SAME use case as the HTTP REST API!
   - Same domain logic
   - Same validation
   - Same business rules
   - Different UI (CLI vs HTTP)

   That's hexagonal architecture - swap adapters without touching core!

╔════════════════════════════════════════════════════════════════╗
║  Try the HTTP adapter too: POST http://localhost:8080/orders  ║
║  Same logic, different adapter - that's the power of ports!   ║
╚════════════════════════════════════════════════════════════════╝
```

**Code**:
```kotlin
fun runDemo() {
    println("╔════════════════════════════════════════════╗")
    println("║    Order Service - CLI Adapter Demo       ║")
    println("╚════════════════════════════════════════════╝")
    println()
    
    val items = listOf(
        OrderItem.of("APPLE-001", Money.of(5.99), 3),
        OrderItem.of("BANANA-002", Money.of(2.49), 5),
        OrderItem.of("ORANGE-003", Money.of(4.50), 2)
    )
    
    println("🛒 Order Items:")
    items.forEach { item ->
        val subtotal = item.subtotal()
        println("   • ${item.sku}: $${item.unitPrice.amount} × ${item.quantity} = $${subtotal.amount}")
    }
    
    val total = items.fold(Money.ZERO) { acc, item -> acc + item.subtotal() }
    println("   💰 Total: $${total.amount}")
    println()
    
    val command = PlaceOrderCommand(items = items, requestId = "CLI-DEMO-${System.currentTimeMillis()}")
    
    val result = placeOrderUseCase.execute(command)
    
    result.fold(
        onSuccess = { orderId ->
            println("✅ SUCCESS!")
            println("   Order ID: ${orderId.value}")
            println("   That's hexagonal architecture - swap adapters without touching core!")
        },
        onFailure = { error ->
            println("❌ FAILED!")
            println("   Error: ${error.message}")
        }
    )
}
```

---

#### placeSimpleOrder

Places a single order with given SKU and quantity. Useful for scripting and automation.

```kotlin
fun placeSimpleOrder(sku: String, quantity: Int, unitPrice: Double): String
```

**Parameters**:
- `sku`: Product SKU
- `quantity`: Quantity to order
- `unitPrice`: Unit price as double

**Returns**: String message indicating success or failure

**Example Usage**:
```kotlin
val result = orderCLI.placeSimpleOrder("SKU-001", 5, 10.50)
println(result) // "✓ Order placed: 550e8400-..."
```

**Implementation**:
```kotlin
fun placeSimpleOrder(sku: String, quantity: Int, unitPrice: Double): String {
    val items = listOf(OrderItem.of(sku, Money.of(unitPrice), quantity))
    val command = PlaceOrderCommand(items = items)

    return placeOrderUseCase.execute(command).fold(
        onSuccess = { orderId -> "✓ Order placed: ${orderId.value}" },
        onFailure = { error -> "✗ Error: ${error.message}" }
    )
}
```

**Use Cases**:
- Bash scripts
- Automated testing
- Batch processing
- Integration with other CLI tools

---

## Adapter Swapping Demonstration

### The Power of Ports

This CLI adapter is the **proof** that hexagonal architecture works:

### Same Use Case, Different Adapter

**HTTP Adapter**:
```kotlin
@Controller("/orders")
class OrderController(
    private val placeOrderUseCase: PlaceOrderUseCase  // ← Same interface!
) {
    @Post
    fun place(@Body request: PlaceOrderRequest): HttpResponse<*> {
        val command = mapper.toCommand(request)
        return placeOrderUseCase.execute(command)  // ← Same call!
            .fold(/*...*/)
    }
}
```

**CLI Adapter**:
```kotlin
@Singleton
class OrderCLI(
    private val placeOrderUseCase: PlaceOrderUseCase  // ← Same interface!
) {
    fun runDemo() {
        val command = PlaceOrderCommand(items)
        placeOrderUseCase.execute(command)  // ← Same call!
            .fold(/*...*/)
    }
}
```

**Result**: 
- ✅ Same business logic
- ✅ Same validation rules
- ✅ Same domain model
- ✅ **Different UI** (HTTP vs CLI)
- ✅ **Zero code duplication**

### How to Run

**Enable CLI Adapter**:
```properties
# application.properties
adapter.cli.enabled=true
```

**Run Demo**:
```bash
./gradlew run --args="cli demo"
```

**Or programmatically**:
```kotlin
@Inject
lateinit var orderCLI: OrderCLI

fun main() {
    orderCLI.runDemo()
}
```

---

## Architecture Benefits

### What This Proves

1. **Core Independence**: Core doesn't know about HTTP or CLI
2. **Adapter Swapping**: Change UI without touching core
3. **Code Reuse**: Single source of truth for business logic
4. **Testability**: Can test via CLI without HTTP server
5. **Flexibility**: Easy to add new adapters (GraphQL, gRPC, etc.)

### Adding More Adapters

Want more interfaces? Just add more adapters!

**Future Adapters** (same core, different UI):
- **GraphQL Adapter**: For mobile apps
- **gRPC Adapter**: For service-to-service communication
- **Message Queue Adapter**: For async processing (Kafka, RabbitMQ)
- **WebSocket Adapter**: For real-time updates
- **Batch Adapter**: For bulk operations

**Each adapter**:
- Uses `PlaceOrderUseCase`
- Translates its protocol to domain commands
- Maps domain results to its protocol
- **Zero changes to core code**

---

## Testing Strategy

### Demo Testing

```kotlin
@MicronautTest(environments = ["cli"])
class OrderCLITest(
    private val orderCLI: OrderCLI
) : StringSpec({
    "runDemo should execute successfully" {
        shouldNotThrowAny {
            orderCLI.runDemo()
        }
    }
    
    "placeSimpleOrder should return success message" {
        val result = orderCLI.placeSimpleOrder("SKU-001", 2, 10.50)
        result shouldContain "✓ Order placed"
    }
})
```

### Integration with HTTP Adapter

```kotlin
"CLI and HTTP adapters should produce same results" {
    // Place order via CLI
    val cliResult = orderCLI.placeSimpleOrder("SKU-001", 2, 10.50)
    
    // Place order via HTTP
    val httpRequest = PlaceOrderRequest(items = listOf(/*...*/))
    val httpResponse = client.toBlocking().exchange(
        HttpRequest.POST("/orders", httpRequest),
        PlaceOrderResponse::class.java
    )
    
    // Both should succeed
    cliResult shouldContain "✓"
    httpResponse.status shouldBe HttpStatus.CREATED
    
    // Both used same core logic!
}
```

---

## Comparison: CLI vs HTTP

| Aspect | CLI Adapter | HTTP Adapter |
|--------|-------------|--------------|
| **Protocol** | Command-line | HTTP/REST |
| **Input** | Function arguments | JSON request body |
| **Output** | Console text | JSON response + status code |
| **Use Case** | Demo, scripting, testing | Web API, mobile apps |
| **Port Used** | `PlaceOrderUseCase` | `PlaceOrderUseCase` (same!) |
| **Core Logic** | Shared | Shared |
| **Activation** | `adapter.cli.enabled=true` | Always enabled |
| **Error Handling** | Console messages | HTTP status codes |

**Key Insight**: Different everything **except** the core business logic!

---

## Design Patterns Used

| Pattern | Application | Benefit |
|---------|-------------|---------|
| **Adapter** | OrderCLI | Adapts CLI to application core |
| **Dependency Inversion** | Depends on port interface | Decouples from implementation |
| **Command** | PlaceOrderCommand | Same command object as HTTP |
| **Template Method** | Demo flow | Structured demo execution |

---

## Related Documentation

- [PlaceOrderUseCase](../ports/incoming.md) - Port interface (used by both CLI and HTTP)
- [OrderController](http.md) - HTTP adapter (uses **same** use case)
- [Domain Model](../domain/aggregates.md) - Shared domain objects
- [ARCHITECTURE.md](../../../ARCHITECTURE.md) - Hexagonal architecture overview

---

## Architecture Notes

The CLI adapter is the **perfect demonstration** of hexagonal architecture:

1. **Adapter Swapping**: Change UI (HTTP → CLI) without changing core
2. **Port Interface**: Both adapters depend on `PlaceOrderUseCase`
3. **Domain Objects**: Both use same domain types (OrderItem, Money)
4. **Zero Duplication**: Business logic exists once, used by all adapters
5. **Proves the Pattern**: Shows hexagonal architecture actually works!

**Location in Hexagon**: Outer adapter layer (inbound), alternative to HTTP adapter.

### Architecture Diagram

```
┌─────────────────────────────────────────┐
│         ADAPTERS (Outer)                │
│  ┌──────────────┐   ┌──────────────┐   │
│  │OrderController│   │ OrderCLI    │   │
│  │(HTTP REST)   │   │(Command-Line)│   │
│  └──────┬───────┘   └──────┬───────┘   │
│         │                  │            │
└─────────┼──────────────────┼────────────┘
          │                  │
          └────────┬──────────┘
                   ↓
         PlaceOrderUseCase (PORT)
                   ↓
           PlaceOrderHandler
                   ↓
           PlaceOrderService
                   ↓
             Domain (Order)
```

**Both adapters** use the **same port** → That's hexagonal architecture! 🎯

---

## Try It Yourself!

1. **Enable CLI adapter**:
   ```properties
   adapter.cli.enabled=true
   ```

2. **Run the demo**:
   ```bash
   ./gradlew run --args="cli demo"
   ```

3. **Try the HTTP adapter**:
   ```bash
   curl -X POST http://localhost:8080/orders \
     -H "Content-Type: application/json" \
     -d '{"items":[{"sku":"APPLE-001","unitPrice":5.99,"quantity":3}]}'
   ```

**Same result, different adapter** - that's the power of ports and adapters! 🚀

