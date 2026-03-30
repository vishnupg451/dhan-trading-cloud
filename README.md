# Dhan Trading Cloud

An algorithmic trading framework built with Java Spring Boot, integrating with the [Dhan API](https://dhanhq.co/docs/v2/) for automated strategy execution on Indian stock exchanges (NSE, BSE, MCX).

## What It Does

- Define trading strategies as JSON using 40+ ta4j indicators and configurable entry/exit rules
- Run multiple strategies per client simultaneously with independent lifecycles
- Backtest strategies against real historical market data from Dhan
- Auto-restore strategies on application restart via AWS Parameter Store persistence
- Real-time market data ingestion via Dhan WebSocket (ticker, quote, depth)
- Automated daily token renewal, EC2 start/stop via AWS Lambda + EventBridge

## Architecture

### AWS Infrastructure
```mermaid
graph TB
    User[Admin / API Client] -->|HTTPS :8080| EC2

    subgraph AWS["AWS Cloud (ap-south-1)"]
        subgraph VPC["VPC (IPv6 Enabled)"]
            EC2["🖥️ EC2 t3.small<br/>Spring Boot + Java 21"]
        end

        subgraph Services["AWS Managed Services"]
            SSM["📋 Parameter Store<br/>/dhan-trading/prod/"]
            S3["📦 S3 Bucket<br/>Logs, Backtests, Strategies"]
        end

        subgraph Lambda["Serverless Automation"]
            EB["⏰ EventBridge<br/>Scheduled Rules"]
            L1["λ Token Renewal"]
            L2["λ EC2 Start"]
            L3["λ EC2 Stop"]
            L4["λ Security Master"]
        end
    end

    Dhan["🌐 Dhan API<br/>REST + WebSocket"]

    EC2 -->|IPv6| Dhan
    EC2 --> SSM
    EC2 --> S3
    EB --> L1 & L2 & L3 & L4
    L1 --> SSM
    L2 --> EC2
    L3 --> EC2
    L4 --> S3
```

### Strategy Engine Flow
```mermaid
graph LR
    subgraph Input["Market Data"]
        WS["WebSocket<br/>Ticker/Quote/Depth"]
    end

    subgraph Engine["ta4j Strategy Engine"]
        BA["BarAggregator<br/>1m/5m/15m"]
        BS["BarSeries"]
        IND["Indicators<br/>SMA, RSI, VWAP..."]
        RULES["Entry/Exit Rules<br/>Composition Parser"]
    end

    subgraph Output["Order Execution"]
        OMS["Order Management<br/>Service"]
        DHAN["Dhan Order API"]
    end

    WS --> BA --> BS --> IND --> RULES
    RULES -->|Entry Signal| OMS --> DHAN
    RULES -->|Exit Signal| OMS
```

### Multi-Strategy Lifecycle
```mermaid
sequenceDiagram
    participant Client as REST Client
    participant SC as StrategyController
    participant Store as Parameter Store
    participant Engine as Ta4jStrategyEngine

    Note over Client,Engine: Assign Multiple Strategies
    Client->>SC: POST /{clientId}/assign {strategyId: "vwap-v1"}
    SC->>Store: save(assignment)
    SC->>Engine: create + initialize
    Client->>SC: POST /{clientId}/assign {strategyId: "sma-v1"}
    SC->>Store: save(assignment)
    SC->>Engine: create + initialize

    Note over Client,Engine: Independent Lifecycle
    Client->>SC: POST /{clientId}/vwap-v1/start
    SC->>Engine: start (subscribes to WebSocket)
    Client->>SC: POST /{clientId}/sma-v1/pause
    SC->>Engine: pause (stops rule eval, keeps data)

    Note over Client,Engine: Startup Auto-Restore
    SC->>Store: loadAll(clientId)
    Store-->>SC: [vwap-v1, sma-v1]
    SC->>Engine: assign + start each
```

### Application Component Overview
```mermaid
graph TB
    subgraph Controllers["REST Controllers"]
        STRAT["StrategyController<br/>Assign/Start/Stop/Pause"]
        DEFN["StrategyDefinitionController<br/>CRUD Definitions"]
        BT["BacktestController<br/>Manual + Historical"]
        MON["MonitoringController<br/>Orders/Positions/Funds"]
        CFG["ConfigurationController<br/>Client Management"]
    end

    subgraph Core["Strategy Engine Core"]
        REG["StrategyRegistry<br/>Class + Instance based"]
        IR["IndicatorRegistry<br/>40+ ta4j indicators"]
        RR["RuleRegistry<br/>Comparison + Risk rules"]
        VAL["Validator<br/>Circular deps, refs, params"]
        ENG["Ta4jStrategyEngine<br/>Rule eval + Order exec"]
    end

    subgraph Data["Data Layer"]
        MDB["MarketDataBridge<br/>WebSocket → BarSeries"]
        OMS["OrderManagementService<br/>Place/Modify/Cancel"]
        SAS["StrategyAssignmentStore<br/>SSM Persistence"]
        SDS["StrategyDefinitionStore<br/>SSM + S3"]
    end

    subgraph External["External"]
        DHAN_REST["Dhan REST API"]
        DHAN_WS["Dhan WebSocket"]
        SSM["Parameter Store"]
        S3["S3"]
    end

    STRAT --> REG --> ENG
    DEFN --> VAL --> IR & RR
    DEFN --> SDS
    BT --> SDS
    ENG --> MDB & OMS
    MDB --> DHAN_WS
    OMS --> DHAN_REST
    SAS --> SSM
    SDS --> SSM & S3
```

## Tech Stack

- Java 21, Spring Boot 3.5, Maven
- ta4j 0.22.3 (technical analysis library)
- AWS SDK v2 (SSM, S3, EC2)
- OkHttp (WebSocket), RestTemplate (REST API)
- jqwik 1.9.2 (property-based testing), JUnit 5, Mockito

## Project Structure

```
src/main/java/vpg/cloudtrading/dhan/
├── client/          # Dhan API client (REST + WebSocket)
├── config/          # Spring config, security, resilience
├── controller/      # REST endpoints (strategy, backtest, orders, monitor)
├── filter/          # Auth filter, client context interceptor
├── initializer/     # Startup: account, strategy, assignment restore
├── model/           # Data models and DTOs
├── service/         # Business logic (accounts, orders, audit, S3 upload)
├── strategy/        # Strategy framework + ta4j engine
│   └── ta4j/        # Indicators, rules, validation, market data bridge
├── validation/      # WebSocket message validation
├── websocket/       # Dhan WebSocket handler + message router
└── exception/       # Custom exceptions

lambda-token-renewal/   # Daily access token renewal
lambda-ec2-start/       # Market-hours EC2 start
lambda-ec2-stop/        # Market-hours EC2 stop
lambda-security-master/ # Security master CSV download
```

## Key Features

### Strategy Engine
- 40+ indicators: SMA, EMA, RSI, MACD, VWAP, Bollinger Bands, ATR, ADX, OBV, and more
- Custom indicators: Order Book Imbalance, Bid-Ask Spread (from depth data)
- Rule composition with AND/OR/NOT and parentheses
- Configurable bar periods: 1m, 5m, 15m, 25m, 60m
- Risk management: stop-loss, trailing stop, scheduled square-off

### Multi-Strategy Per Client
- Assign multiple strategies to the same client account
- Independent lifecycle per strategy (start/stop/pause/resume)
- Instrument universe limit enforcement with deduplication
- Strategy-specific status and metrics endpoints

### Historical Backtesting
- Backtest against real Dhan historical data (daily + intraday)
- Results: total trades, win rate, P&L, Sharpe ratio, max drawdown, profit factor
- Results auto-saved to S3

### Persistence & Auto-Restore
- Strategy assignments persisted to AWS Parameter Store
- On startup: auto-restore and auto-start all persisted strategies
- Stop preserves assignment (survives restarts), unassign removes it

### Automation (AWS Lambda)
- Daily token renewal before market open
- EC2 auto-start/stop based on trading calendar
- Security master CSV download to S3

## Build & Run

### Prerequisites
- Java 21+
- Maven 3.6+
- AWS account with Parameter Store, S3, and EC2 configured

### Build
```bash
mvn clean package
```

### Run Locally
```bash
java -Djava.net.preferIPv6Addresses=true \
  -jar target/tradingcloud-1.0-SNAPSHOT.jar \
  --spring.profiles.active=prod
```

### Run Tests
```bash
mvn clean test
```

## API Endpoints

### Strategy Definitions
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/strategy-definitions` | Create strategy definition |
| GET | `/api/strategy-definitions` | List all definitions |
| GET | `/api/strategy-definitions/{id}` | Get definition |
| PUT | `/api/strategy-definitions/{id}` | Update definition |
| DELETE | `/api/strategy-definitions/{id}` | Delete (if not active) |

### Strategy Lifecycle
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/strategies/{clientId}/assign` | Assign strategy |
| GET | `/api/strategies/{clientId}/active` | List active strategies |
| POST | `/api/strategies/{clientId}/{strategyId}/start` | Start |
| POST | `/api/strategies/{clientId}/{strategyId}/stop` | Stop |
| POST | `/api/strategies/{clientId}/{strategyId}/pause` | Pause |
| POST | `/api/strategies/{clientId}/{strategyId}/resume` | Resume |
| GET | `/api/strategies/{clientId}/{strategyId}/status` | Status |
| GET | `/api/strategies/{clientId}/{strategyId}/metrics` | Metrics |
| POST | `/api/strategies/{clientId}/{strategyId}/unassign` | Unassign |

### Backtesting
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/backtests` | Backtest with provided bars |
| POST | `/api/backtests/historical` | Backtest with Dhan historical data |

### Registries
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/indicators` | List available indicators |
| GET | `/api/rules` | List available rules |

## Testing

The project uses property-based testing (jqwik) for correctness properties and JUnit 5 + Mockito for unit tests.

Key test areas:
- JSON round-trip serialization for all data models
- SSM path construction conventions
- Save/load/delete round-trips for persistence
- Strategy lifecycle isolation (multi-strategy)
- Duplicate assignment rejection
- Instrument universe limit with deduplication
- Bar aggregation OHLCV correctness
- Circular dependency detection in indicator chains
- Rule composition parsing
- Backtest result validity

## Configuration

All configuration is externalized via `application.yml` and AWS Parameter Store. No secrets in code.

```yaml
# Key configuration properties
aws:
  parameter-store:
    prefix: /dhan-trading/prod
strategy:
  limits:
    max-instruments-per-client: 5000
```

## License

This project is for educational and personal use. Use at your own risk for live trading.

## Engineering Approach & Development Workflow

This project was developed using an AI-assisted workflow (via [Kiro IDE](https://kiro.dev)) to accelerate implementation, while focusing on system design, architecture, and validation. All key architectural decisions, trade-offs, and system behavior were designed and verified manually.

### Key Engineering Decisions

#### Infrastructure & Cost Optimization

| Decision | Why | Trade-off |
|----------|-----|-----------|
| ⭐ IPv6-only for Dhan API | Avoid Elastic IP costs ($3.60/mo) and NAT Gateway ($32/mo) | Needed JVM flag `preferIPv6Addresses=true`; only works because Dhan supports IPv6 |
| Egress-Only IGW over NAT Gateway | $0/mo vs $32/mo for IPv6 outbound | IPv4 fallback not available — validated Dhan AAAA records before committing |
| No CI/CD initially | Ship fast, iterate on EC2 directly | Manual SCP deploys — acceptable for single-instance personal project |

#### Data & Persistence

| Decision | Why | Trade-off |
|----------|-----|-----------|
| ⭐ Parameter Store over RDS | No database to manage, pay-per-use, encrypted at rest | 4KB limit per parameter — routed large strategy definitions to S3 automatically |
| Stop preserves assignment, unassign removes | Strategies auto-restart after daily EC2 reboot | Must explicitly unassign to fully remove a strategy |
| Parallel arrays → Bar conversion for backtest | Dhan returns OHLCV as parallel arrays, ta4j needs Bar objects | Extra conversion step, but keeps BacktestService clean and reusable |

#### Concurrency & Execution

| Decision | Why | Trade-off |
|----------|-----|-----------|
| ⭐ ConcurrentHashMap for active strategies | Thread-safe multi-strategy without external state or locking | In-memory only — persistence via SSM for restart recovery |
| Unassign-then-reassign over update endpoint | Simpler state machine, avoids mid-trade universe changes | Two API calls instead of one for strategy updates |

#### Libraries & Testing

| Decision | Why | Trade-off |
|----------|-----|-----------|
| ta4j over custom indicators | Battle-tested library, 100+ indicators, active community | Learning curve for custom indicator integration (OrderBookImbalance, BidAskSpread) |
| ⭐ Property-based testing (jqwik) | Finds edge cases random unit tests miss — validated 20 correctness properties | Slower test execution, harder to write generators, but caught real bugs |

### Development Process

Followed a spec-driven development approach:
- Defined requirements → designed architecture → implemented → validated with tests
- Iteratively evolved across 5 specs: infrastructure, strategy engine, persistence, multi-strategy, and historical backtesting
- 20 correctness properties validated via jqwik across the strategy engine
- 150+ REST API tests for end-to-end validation

### What I'd Improve

- Introduce paper trading mode (simulated OMS) before live execution
- Move to non-blocking architecture (Spring WebFlux) for better WebSocket scalability
- Add parameter optimization engine that sweeps ranges using the backtest endpoint
- Replace Parameter Store with DynamoDB for higher throughput if scaling to many clients
