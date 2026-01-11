# Betfair Integration Service (Step 1 - Login Only)

## Project Purpose

This project is a Spring Boot 2.7 / Java 11 microservice that provides an integration layer for the Betfair Exchange API.
Step 1 implements only the `login` method of the `BetFairIntegrationService` contract, exposing it via a REST endpoint
and an integration test that calls the real Betfair Identity SSO API.

## Technology

- Java 11
- Spring Boot 2.7.x
- Maven
- RestTemplate
- springdoc-openapi (Swagger UI)

## Configuration

Create or edit `src/main/resources/application.properties`:

```properties
server.port=8080

betfair.app-key=YOUR_BETFAIR_APP_KEY
betfair.username=YOUR_BETFAIR_USERNAME
betfair.password=YOUR_BETFAIR_PASSWORD

logging.level.com.betfair.integration=DEBUG
logging.level.org.springframework.web.client.RestTemplate=DEBUG
```

**Important:**

- `betfair.app-key` must be a valid Betfair application key.
- `betfair.username` and `betfair.password` must be valid Betfair account credentials.
- These are used both by the login implementation (if username/password are not provided explicitly)
  and by the integration test.

## Running the Project

From the project root, run:

```bash
mvn spring-boot:run
```

The application will start on `http://localhost:8080` by default.

## Login Endpoint

### HTTP

`POST /api/betfair/login`

Query parameters:

- `username` – Betfair username
- `password` – Betfair password

### cURL Example

```bash
curl -X POST "http://localhost:8080/api/betfair/login"   -d "username=YOUR_BETFAIR_USERNAME"   -d "password=YOUR_BETFAIR_PASSWORD"
```

On success, the response body contains the **Betfair session token** as plain text.

On error, the API returns JSON with the structure:

```json
{
  "error": "...",
  "code": "...",
  "timestamp": "...",
  "details": "..."
}
```

## Swagger UI

Once the application is running, you can explore the API via Swagger UI:

- [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

(Depending on the springdoc version, the exact path may redirect to `/swagger-ui/index.html`.)

## Integration Test

The integration test `BetFairIntegrationServiceIT` is a `@SpringBootTest` that:

1. Fails fast if `betfair.app-key`, `betfair.username` or `betfair.password` are missing or empty.
2. Calls `BetFairIntegrationService.login(...)` using the configured username and password.
3. Asserts that the returned session token is non-null and non-empty.

### Running Tests

```bash
mvn test
```

> ⚠️ **Warning:**  
> The integration test will call the **real Betfair Identity SSO API**.  
> Make sure you understand any rate limits or usage constraints before running the tests.

## Notes for Step 1

- Only `login` is implemented. All other methods of `BetFairIntegrationService` deliberately throw
  `UnsupportedOperationException` and must not be used yet.
- The contract interface `BetFairIntegrationService` is **not modified** and is used as-is.
- No DTOs are added beyond what is required for error responses (which are simple maps, not DTO classes).
