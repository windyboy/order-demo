# Order Service Demo

This Micronaut service demonstrates a hexagonal (ports-and-adapters) Kotlin codebase. The domain model is framework-free, use cases coordinate the workflow, and adapters handle all input/output concerns.

## What you get
- Domain layer built from aggregates, value objects, and domain events
- Application layer that composes the workflow with `Result` instead of exceptions
- Incoming adapters for HTTP and CLI, plus replaceable outbound adapters
- Tests spanning pure domain rules through HTTP integration

## Key flow in code

### Use case orchestration
The main workflow lives in `core/application/usecase/OrderPlacementHandler.kt`:

```kotlin
class OrderPlacementHandler(
    private val repository: OrderRepository,
    private val stockChecker: StockAvailabilityChecker,
    private val eventPublisher: DomainEventPublisher,
) : PlaceOrderUseCase {
    override fun execute(command: PlaceOrderCommand): Result<OrderId> {
        return validate(command)
            .flatMap(::reserveStock)
            .flatMap(::createAggregate)
            .flatMap(::persistAndPublish)
            .map { it.orderId }
    }
}
```

Each helper keeps the application layer focused on coordination instead of business rules.

### Domain aggregate
The aggregate in `core/domain/Order.kt` guards invariants and raises events:

```kotlin
data class Order private constructor(
    val id: OrderId,
    val items: List<OrderItem>,
    val status: OrderStatus = OrderStatus.NEW,
) {
    private val _domainEvents = mutableListOf<DomainEvent>()
    val domainEvents: List<DomainEvent> get() = _domainEvents.toList()

    fun total(): Money = items.fold(Money.ZERO) { acc, item -> acc + item.subtotal() }

    companion object {
        fun create(items: List<OrderItem>): Order {
            val order = Order(OrderId.generate(), items, OrderStatus.NEW)
            order._domainEvents.add(
                OrderPlacedEvent(
                    orderId = order.id,
                    totalAmount = order.total(),
                    itemCount = items.sumOf { it.quantity },
                ),
            )
            return order
        }
    }
}
```

### HTTP entry point
`adapter/incoming/http/OrderController.kt` turns requests into use-case commands:

```kotlin
@Controller("/orders")
class OrderController(
    private val placeOrderUseCase: PlaceOrderUseCase,
    private val mapper: OrderMapper,
) {
    @Post
    fun place(@Body request: PlaceOrderRequest): HttpResponse<ApiResponse<PlaceOrderResponse>> {
        val requestId = request.requestId ?: UUID.randomUUID().toString()
        val command = mapper.toCommand(request)

        return placeOrderUseCase.execute(command).fold(
            onSuccess = { orderId ->
                val response = mapper.toResponse(orderId)
                HttpResponse.status<ApiResponse<PlaceOrderResponse>>(HttpStatus.CREATED)
                    .body(ApiResponse.success(response))
            },
            onFailure = { error -> toErrorResponse(error, requestId) },
        )
    }
}
```

## Architecture overview

```mermaid
flowchart TB
    Client[HTTP Client]
    Controller[OrderController]
    UseCase[OrderPlacementHandler]
    Domain[Order Aggregate]
    Repo[OrderRepository Port]
    RepoImpl[InMemoryOrderRepository]

    Client -->|POST /orders| Controller
    Controller -->|execute()| UseCase
    UseCase -->|create()| Domain
    UseCase -->|save()| Repo
    Repo -.implements.-> RepoImpl
```

Dependencies always point inward. Controllers only know about ports, and infrastructure lives behind adapter interfaces.

## Project layout
```
src/main/kotlin/me/windy/demo/order/
├── core/
│   ├── domain/          # Aggregates, value objects, domain events, errors
│   ├── application/     # Use case orchestration
│   └── port/            # Incoming and outgoing ports
├── adapter/
│   ├── incoming/        # HTTP and CLI adapters
│   └── outgoing/        # Persistence, stock checking, event publication
└── Application.kt       # Micronaut entry point
```

## Running the service
Requirements: JDK 17+, Gradle (wrapper included).

```bash
./gradlew run
```

The server listens on `http://localhost:8080`.

### Example requests

Create an order:

```bash
curl -X POST http://localhost:8080/orders \
  -H "Content-Type: application/json" \
  -d '{
        "items": [
          {"sku": "APPLE-001", "unitPrice": 5.0, "quantity": 2},
          {"sku": "BANANA-001", "unitPrice": 3.0, "quantity": 3}
        ]
      }'
```

Health check:

```bash
curl http://localhost:8080/orders/health
```

## Testing

```bash
./gradlew clean test
```

The suite covers domain rules, application flows with fakes, HTTP integration, and architecture enforcement via ArchUnit.

## Documentation
| Document | Description |
|----------|-------------|
| [ARCHITECTURE.md](./ARCHITECTURE.md) | Detailed architecture notes and diagrams |
| [docs/ARCHITECTURE_COMPARISON.md](./docs/ARCHITECTURE_COMPARISON.md) | Layered vs. hexagonal comparison |
| [DEMO_SCRIPT.md](./DEMO_SCRIPT.md) | Walk-through for presenting the project |
| [ErrorMapping.md](./ErrorMapping.md) | Mapping between domain errors and HTTP responses |
| [CHANGELOG.md](./CHANGELOG.md) | Release history |

## Extending the system
1. Introduce a new inbound port under `core/port/incoming` for the use case.
2. Implement the orchestrator in `core/application/usecase`.
3. Add an adapter (HTTP, CLI, messaging, etc.) that implements or consumes the port.

To replace infrastructure, implement the existing outbound port under `adapter/outgoing` and wire it through Micronaut configuration.

## License
MIT License.
