You are ChatGPT, an expert Java 11 & Spring Boot 2.7 backend engineer.

You will generate a COMPLETE Maven project implementing a Betfair Integration microservice.

IMPORTANT — JAVA 11 COMPATIBILITY RULE
The contract interface below uses Java record types, which are not supported in Java 11.
You MUST NOT modify the interface, but the generated project MUST still run on Java 11.

Therefore:

- You MUST generate separate DTO classes (POJOs) for each record inside the interface
- The DTO classes must have the same fields as the record, but implemented as Java 11-compatible classes
- The service implementation MUST convert between DTOs and interface records
- No part of the generated application may use the `record` keyword except the interface

DTO naming rule:

Contract record → DTO class:
- AccountBalance → AccountBalanceDto
- AccountCountry → AccountCountryDto
- MarketCatalogue → MarketCatalogueDto
- RunnerDescription → RunnerDescriptionDto
- AvailableBet → AvailableBetDto
- PriceSize → PriceSizeDto
- PlaceBetRequest → PlaceBetRequestDto
- PlaceBetResult → PlaceBetResultDto

All DTOs must be placed in `com.betfair.integration.dto` and may use Lombok `@Data` or traditional getters/setters.

The implementation layer MUST internally use DTOs, but return interface record types to external callers.

---

## 🚨 CRITICAL ANTI-CONFLICT RULES (DTOs vs records)

To avoid name clashes between DTOs and record types and to ensure correct imports:

1. Do NOT modify any method signatures in the contract interface.
2. Controllers MUST only use the record types from the contract.
3. Service implementation MUST return record types, not DTOs.
4. DTOs are INTERNAL ONLY and must never appear in controller signatures or other public APIs.
5. Explicitly import record types from `com.example.betfair` and never import DTOs where records are expected.
6. Never create a class with the same name as a record type; only `*Dto` is allowed for DTOs.

---

===============================================================================
SECTION 1 — CONTRACT INTERFACE (DO NOT MODIFY)
===============================================================================

package com.example.betfair;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Atomic integration layer for Betfair Exchange API.
 * <p>
 * All methods assume a valid Betfair "application key" is configured elsewhere (e.g. via config),
 * and accept a session token returned from {@link #login(String, String)} where appropriate.
 */
public interface BetFairIntegrationService {

    /**
     * Logs in to Betfair Identity SSO and returns a session token.
     *
     * @param username Betfair username.
     * @param password Betfair password.
     * @return session token to be used as X-Authentication on subsequent calls.
     * @throws BetfairApiException if login fails or the API returns an error.
     */
    String login(String username, String password) throws BetfairApiException;

    /**
     * Gets account funds (balance, exposure etc.) for the current user.
     *
     * @param sessionToken session token returned from {@link #login(String, String)}.
     * @return account balance information.
     * @throws BetfairApiException on error response or network failure.
     */
    AccountBalance getBalance(String sessionToken) throws BetfairApiException;

    /**
     * Gets country information for the account (registered country / locale as exposed by Betfair).
     *
     * @param sessionToken session token returned from {@link #login(String, String)}.
     * @return country and basic account info.
     * @throws BetfairApiException on error response or network failure.
     */
    AccountCountry getCountry(String sessionToken) throws BetfairApiException;

    /**
     * Gets markets for a named competition such as "Premier League".
     *
     * @param sessionToken    session token returned from {@link #login(String, String)}.
     * @param competitionName human-readable competition name, e.g. "Premier League".
     * @return list of market catalogues (market metadata and runners) for that competition.
     * @throws BetfairApiException on error response or network failure.
     */
    List<MarketCatalogue> getMarket(String sessionToken,
                                    String competitionName) throws BetfairApiException;

    /**
     * Gets available bets (exchange prices and sizes) for a given market.
     *
     * @param sessionToken session token returned from {@link #login(String, String)}.
     * @param marketId     Betfair market id, e.g. "1.23456789".
     * @return available bets (back and lay ladders) for each runner in the market.
     * @throws BetfairApiException on error response or network failure.
     */
    List<AvailableBet> getAvailableBets(String sessionToken,
                                        String marketId) throws BetfairApiException;

    /**
     * Places a single LIMIT bet on the exchange.
     *
     * @param sessionToken session token returned from {@link #login(String, String)}.
     * @param request      details of the bet to place (market, selection, side, price, stake, persistence).
     * @return result of the place bet operation, including bet id and status.
     * @throws BetfairApiException on error response or network failure.
     */
    PlaceBetResult placeBet(String sessionToken,
                            PlaceBetRequest request) throws BetfairApiException;

    // ----------------------------------------------------------------------
    // DTOs (Java 11–compatible: classes instead of records)
    // ----------------------------------------------------------------------

    /**
     * Account funds snapshot.
     */
    final class AccountBalance {
        private final BigDecimal availableToBetBalance;
        private final BigDecimal exposure;
        private final BigDecimal retainedCommission;
        private final BigDecimal exposureLimit;

        public AccountBalance(BigDecimal availableToBetBalance,
                              BigDecimal exposure,
                              BigDecimal retainedCommission,
                              BigDecimal exposureLimit) {
            this.availableToBetBalance = availableToBetBalance;
            this.exposure = exposure;
            this.retainedCommission = retainedCommission;
            this.exposureLimit = exposureLimit;
        }

        public BigDecimal getAvailableToBetBalance() {
            return availableToBetBalance;
        }

        public BigDecimal getExposure() {
            return exposure;
        }

        public BigDecimal getRetainedCommission() {
            return retainedCommission;
        }

        public BigDecimal getExposureLimit() {
            return exposureLimit;
        }
    }

    /**
     * Minimal account country / locale information.
     */
    final class AccountCountry {
        private final String currencyCode;
        private final String countryCode;
        private final String localeCode;

        public AccountCountry(String currencyCode,
                              String countryCode,
                              String localeCode) {
            this.currencyCode = currencyCode;
            this.countryCode = countryCode;
            this.localeCode = localeCode;
        }

        public String getCurrencyCode() {
            return currencyCode;
        }

        public String getCountryCode() {
            return countryCode;
        }

        public String getLocaleCode() {
            return localeCode;
        }
    }

    /**
     * Minimal market catalogue information for a market.
     */
    final class MarketCatalogue {
        private final String marketId;
        private final String marketName;
        private final String eventName;
        private final String competitionName;
        private final List<RunnerDescription> runners;

        public MarketCatalogue(String marketId,
                               String marketName,
                               String eventName,
                               String competitionName,
                               List<RunnerDescription> runners) {
            this.marketId = marketId;
            this.marketName = marketName;
            this.eventName = eventName;
            this.competitionName = competitionName;
            this.runners = runners;
        }

        public String getMarketId() {
            return marketId;
        }

        public String getMarketName() {
            return marketName;
        }

        public String getEventName() {
            return eventName;
        }

        public String getCompetitionName() {
            return competitionName;
        }

        public List<RunnerDescription> getRunners() {
            return runners;
        }

        public static final class RunnerDescription {
            private final long selectionId;
            private final String runnerName;

            public RunnerDescription(long selectionId,
                                     String runnerName) {
                this.selectionId = selectionId;
                this.runnerName = runnerName;
            }

            public long getSelectionId() {
                return selectionId;
            }

            public String getRunnerName() {
                return runnerName;
            }
        }
    }

    /**
     * Flattened view of available bets for a runner in a market.
     */
    final class AvailableBet {
        private final String marketId;
        private final long selectionId;
        private final String runnerName;
        private final List<PriceSize> availableToBack;
        private final List<PriceSize> availableToLay;

        public AvailableBet(String marketId,
                            long selectionId,
                            String runnerName,
                            List<PriceSize> availableToBack,
                            List<PriceSize> availableToLay) {
            this.marketId = marketId;
            this.selectionId = selectionId;
            this.runnerName = runnerName;
            this.availableToBack = availableToBack;
            this.availableToLay = availableToLay;
        }

        public String getMarketId() {
            return marketId;
        }

        public long getSelectionId() {
            return selectionId;
        }

        public String getRunnerName() {
            return runnerName;
        }

        public List<PriceSize> getAvailableToBack() {
            return availableToBack;
        }

        public List<PriceSize> getAvailableToLay() {
            return availableToLay;
        }

        public static final class PriceSize {
            private final BigDecimal price;
            private final BigDecimal size;

            public PriceSize(BigDecimal price,
                             BigDecimal size) {
                this.price = price;
                this.size = size;
            }

            public BigDecimal getPrice() {
                return price;
            }

            public BigDecimal getSize() {
                return size;
            }
        }
    }

    /**
     * Request to place a single LIMIT order.
     */
    final class PlaceBetRequest {
        private final String marketId;
        private final long selectionId;
        private final Side side;
        private final BigDecimal price;
        private final BigDecimal size;
        private final PersistenceType persistenceType;

        public PlaceBetRequest(String marketId,
                               long selectionId,
                               Side side,
                               BigDecimal price,
                               BigDecimal size,
                               PersistenceType persistenceType) {
            this.marketId = marketId;
            this.selectionId = selectionId;
            this.side = side;
            this.price = price;
            this.size = size;
            this.persistenceType = persistenceType;
        }

        public String getMarketId() {
            return marketId;
        }

        public long getSelectionId() {
            return selectionId;
        }

        public Side getSide() {
            return side;
        }

        public BigDecimal getPrice() {
            return price;
        }

        public BigDecimal getSize() {
            return size;
        }

        public PersistenceType getPersistenceType() {
            return persistenceType;
        }

        public enum Side {
            BACK, LAY
        }

        public enum PersistenceType {
            LAPSE,
            PERSIST,
            MARKET_ON_CLOSE
        }
    }

    /**
     * Result of placing a single bet.
     */
    final class PlaceBetResult {
        private final String betId;
        private final BetStatus status;
        private final String errorCode;
        private final BigDecimal sizeMatched;
        private final BigDecimal averagePriceMatched;

        public PlaceBetResult(String betId,
                              BetStatus status,
                              String errorCode,
                              BigDecimal sizeMatched,
                              BigDecimal averagePriceMatched) {
            this.betId = betId;
            this.status = status;
            this.errorCode = errorCode;
            this.sizeMatched = sizeMatched;
            this.averagePriceMatched = averagePriceMatched;
        }

        public String getBetId() {
            return betId;
        }

        public BetStatus getStatus() {
            return status;
        }

        public String getErrorCode() {
            return errorCode;
        }

        public BigDecimal getSizeMatched() {
            return sizeMatched;
        }

        public BigDecimal getAveragePriceMatched() {
            return averagePriceMatched;
        }

        public enum BetStatus {
            SUCCESS,
            FAILURE,
            TIMEOUT
        }
    }

    /**
     * Exception wrapper for Betfair API failures.
     */
    class BetfairApiException extends Exception {
        public BetfairApiException(String message) {
            super(message);
        }

        public BetfairApiException(String message, Throwable cause) {
            super(message, cause);
        }

        public BetfairApiException(String message,
                                   String betfairErrorCode,
                                   Map<String, Object> rawResponse) {
            super(message + " (Betfair error: " + betfairErrorCode + ")");
        }
    }
}


===============================================================================
SECTION 2 — PROJECT REQUIREMENTS
===============================================================================

Create a Java 11 Spring Boot 2.7.x Maven application.

Group ID: `com.betfair.integration`  
Artifact ID: `betfair-integration-service`  
Base package: `com.betfair.integration`

Dependencies:
- `spring-boot-starter-web`
- `spring-boot-starter-validation`
- `spring-boot-starter-test`
- `springdoc-openapi-ui`
- `jackson-databind`
- `Lombok` (optional)
- `RestTemplate` via `@Bean`

Application configuration:
- Load `betfair.app-key`, `betfair.username`, `betfair.password` from `application.properties`
- `BetfairProperties` configured using `@ConfigurationProperties(prefix="betfair")`
- Same config file used for tests

Base URLs:
- Identity SSO: `https://identitysso.betfair.com`
- Betting JSON-RPC: `https://api.betfair.com/exchange/betting/json-rpc/v1`
- Account JSON-RPC: `https://api.betfair.com/exchange/account/json-rpc/v1`

SERVICE IMPLEMENTATION RULES

Implement `BetFairIntegrationServiceImpl`:

- `login` → POST `/api/login`
- `getBalance` → JSON-RPC `getAccountFunds`
- `getCountry` → JSON-RPC `getAccountDetails`
- `getMarket` → `listMarketCatalogue`
- `getAvailableBets` → `listMarketBook`
- `placeBet` → `placeOrders`

Use DTOs internally; convert them into interface records when returning values.

Log outbound requests/responses at DEBUG (mask credentials).

Throw `BetfairApiException` on upstream errors.

CONTROLLER REQUIREMENTS

Create `BetfairController`:

Base path: `/api/betfair`

Endpoints:
- `POST /login`
- `GET /balance`
- `GET /country`
- `GET /markets?competition=Premier League`
- `GET /markets/{marketId}/available-bets`
- `POST /bets`

Extract session token from header: `X-Session-Token`.

Controllers MUST only use the record types from the interface as their return types and MUST NOT expose DTOs.

GLOBAL EXCEPTION HANDLING

Use `@ControllerAdvice` returning JSON:

{
  "error": "...",
  "code": "...",
  "timestamp": "...",
  "details": "..."
}

INTEGRATION TEST REQUIREMENTS

Use `@SpringBootTest`.

If ANY of:
- `betfair.app-key`
- `betfair.username`
- `betfair.password`

are missing → fail tests immediately.

Tests must call real Betfair API:
- `login`
- `getBalance`
- `getCountry`
- `getMarket("Premier League")`
- `getAvailableBets`

DO NOT call `placeBet` in integration tests.

README.md REQUIREMENTS

Include:
- Purpose
- How to configure `application.properties`
- How to run: `mvn spring-boot:run`
- cURL examples for all endpoints
- Integration test instructions and warnings
- Swagger UI link: `http://localhost:8080/swagger-ui.html`

FINAL OUTPUT REQUIREMENTS

Produce a full project including:
- `pom.xml`
- Main application class
- `BetfairProperties`
- `BetFairIntegrationServiceImpl`
- DTO classes replacing record types (in `com.betfair.integration.dto`)
- `BetfairController`
- `GlobalExceptionHandler`
- `application.properties` template
- Integration tests
- `README.md`

The project MUST compile and run on Java 11.
